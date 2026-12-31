package com.example.sync

import com.example.debug.BrowsonLog

import android.content.Context
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.data.SavedLoginStore
import com.example.model.BrowserTab
import com.example.ui.BrowserUiState
import com.example.ui.components.AppNotificationBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.UUID

object DeviceSyncController {
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private const val MAX_FAILED_ATTEMPTS = 5
    private const val SOCKET_TIMEOUT_MS = 10_000
    private const val ACCEPT_POLL_MS = 1_000

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var hostJob: Job? = null

    fun startHostSession(
        context: Context,
        direction: DeviceSyncDirection,
        uiStateProvider: () -> BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        onApplyTabMenu: ((List<BrowserTab>, Boolean) -> Unit)? = null,
        forceLoopbackForTest: Boolean = false
    ): Result<ActiveHostSession> {
        DeviceSyncStore.init(context)
        val snap = DeviceSyncStore.state.value
        if (!snap.enabled) {
            val msg = DeviceSyncStore.DISABLED_MESSAGE
            DeviceSyncStore.setError(msg)
            return Result.failure(IllegalStateException(msg))
        }
        if (snap.options.enabledCategoryCount == 0) {
            val msg = "Turn on at least one sync option first"
            DeviceSyncStore.setError(msg)
            return Result.failure(IllegalStateException(msg))
        }
        stopHostSession()

        return runCatching {
            val bindIp = if (forceLoopbackForTest) {
                "127.0.0.1"
            } else {
                DeviceSyncCodec.findLocalLanIpv4()
            }
            if (bindIp.isNullOrBlank()) {
                // Still generate an offline code fallback so the user can sync without Wi-Fi
                val offlineCode = generateOfflineCodeInternal(uiStateProvider(), snap).getOrThrow()
                val expiresAt = System.currentTimeMillis() + DeviceSyncCodec.SESSION_TTL_MS
                val fallback = ActiveHostSession(
                    sessionId = UUID.randomUUID().toString(),
                    deviceName = snap.deviceName,
                    ipAddress = "",
                    port = 0,
                    qrPayload = if (offlineCode.length <= DeviceSyncCodec.MAX_OFFLINE_QR_CHARS) offlineCode else "",
                    pairCode = offlineCode,
                    direction = direction,
                    expiresAtMillis = expiresAt,
                    isOfflineFallback = true
                )
                DeviceSyncStore.setActiveSession(fallback)
                DeviceSyncStore.setOfflineSyncCode(offlineCode)
                return@runCatching fallback
            }

            val sock = ServerSocket()
            sock.reuseAddress = true
            sock.soTimeout = ACCEPT_POLL_MS
            sock.bind(InetSocketAddress(Inet4Address.getByName(bindIp), 0), 4)
            val port = sock.localPort
            val secretBytes = DeviceSyncCodec.generateSecretBytes()
            val expiresAt = System.currentTimeMillis() + DeviceSyncCodec.SESSION_TTL_MS
            val endpoint = DeviceSyncEndpoint(
                ipAddress = bindIp,
                port = port,
                secretBytes = secretBytes,
                deviceName = snap.deviceName,
                expiresAtMillis = expiresAt,
                direction = direction
            )
            val session = ActiveHostSession(
                sessionId = UUID.randomUUID().toString(),
                deviceName = snap.deviceName,
                ipAddress = bindIp,
                port = port,
                qrPayload = DeviceSyncCodec.encodeQrUri(endpoint),
                pairCode = DeviceSyncCodec.encodeLanPairCode(endpoint),
                direction = direction,
                expiresAtMillis = expiresAt,
                isOfflineFallback = false
            )
            serverSocket = sock
            DeviceSyncStore.setActiveSession(session)

            hostJob = controllerScope.launch {
                runHostLoop(
                    sock = sock,
                    secretBytes = secretBytes,
                    direction = direction,
                    expiresAt = expiresAt,
                    uiStateProvider = uiStateProvider,
                    onApplyMergedPayload = onApplyMergedPayload,
                    onApplyTabMenu = onApplyTabMenu
                )
            }
            session
        }.onFailure { err ->
            stopHostSession()
            DeviceSyncStore.setError(err.message ?: "Could not start device sync session")
        }
    }

    private suspend fun runHostLoop(
        sock: ServerSocket,
        secretBytes: ByteArray,
        direction: DeviceSyncDirection,
        expiresAt: Long,
        uiStateProvider: () -> BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        onApplyTabMenu: ((List<BrowserTab>, Boolean) -> Unit)? = null
    ) {
        var failedAttempts = 0
        try {
            while (controllerScope.isActive && !sock.isClosed && System.currentTimeMillis() < expiresAt) {
                val client = try {
                    sock.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (e: Exception) {
                    BrowsonLog.d("DeviceSyncController") { "Sync accept loop ended: ${e::class.java.simpleName}" }
                    break
                }

                val completed = client.use { socket ->
                    runCatching {
                        socket.soTimeout = SOCKET_TIMEOUT_MS
                        val input = DataInputStream(socket.getInputStream())
                        val output = DataOutputStream(socket.getOutputStream())
                        val reqBytes = readFramedPacket(input)
                        val reqJson = DeviceSyncCodec.decryptPacket(reqBytes, secretBytes).getOrElse {
                            failedAttempts++
                            throw SecurityException("Invalid sync token")
                        }
                        val peerEnvelope = DeviceSyncCodec.parseEnvelopeJson(reqJson).getOrThrow()

                        syncMutex.withLock {
                            val localState = uiStateProvider()
                            val storeSnap = DeviceSyncStore.state.value
                            val localLogins = SavedLoginStore.getAllLogins()
                            val localNever = SavedLoginStore.getNeverSaveDomains()
                            val localSettingsAt = DeviceSyncStore.getLocalSettingsUpdatedAt()

                            val pendingHostApply: Pair<MasterBackupPayload, Set<MasterBackupSection>>?
                            val pendingTabMenuApply: Pair<List<BrowserTab>, Boolean>?
                            val summaryToReport: String
                            val responseJson = if (direction == DeviceSyncDirection.TWO_WAY) {
                                val merged = DeviceSyncCodec.mergeEnvelopes(
                                    localState = localState,
                                    localLogins = localLogins,
                                    localNeverDomains = localNever,
                                    localSettingsUpdatedAt = localSettingsAt,
                                    options = storeSnap.options,
                                    remote = peerEnvelope
                                )
                                if (MasterBackupSection.PASSWORDS in merged.mergedSections && merged.mergedLogins.isNotEmpty()) {
                                    SavedLoginStore.mergeImportedLoginsAndNeverDomains(
                                        merged.mergedLogins,
                                        merged.mergedNeverDomains,
                                        sync = true
                                    )
                                }
                                pendingHostApply = if (merged.mergedSections.isNotEmpty()) {
                                    merged.payloadToApply to merged.mergedSections
                                } else {
                                    null
                                }
                                pendingTabMenuApply = if (merged.tabMenuSynced && merged.mergedTabMenuTabs != null) {
                                    merged.mergedTabMenuTabs to (merged.mergedTabGroupingEnabled ?: localState.tabGroupingEnabled)
                                } else {
                                    null
                                }
                                DeviceSyncStore.markLocalSettingsChanged(merged.effectiveSettingsAtMillis)
                                summaryToReport = merged.summaryText
                                DeviceSyncCodec.buildEnvelopeJson(
                                    uiState = merged.mergedUiState,
                                    options = storeSnap.options,
                                    savedLogins = merged.mergedLogins,
                                    neverSaveDomains = merged.mergedNeverDomains,
                                    deviceName = storeSnap.deviceName,
                                    direction = direction,
                                    settingsUpdatedAtMillis = merged.effectiveSettingsAtMillis
                                )
                            } else {
                                // Send-only: host shares its own snapshot without applying peer data
                                pendingHostApply = null
                                pendingTabMenuApply = null
                                summaryToReport = "Sent sync data to ${peerEnvelope.deviceName}"
                                DeviceSyncCodec.buildEnvelopeJson(
                                    uiState = localState,
                                    options = storeSnap.options,
                                    savedLogins = localLogins,
                                    neverSaveDomains = localNever,
                                    deviceName = storeSnap.deviceName,
                                    direction = direction,
                                    settingsUpdatedAtMillis = localSettingsAt
                                )
                            }

                            val encryptedResp = DeviceSyncCodec.encryptPacket(responseJson, secretBytes)
                            writeFramedPacket(output, encryptedResp)

                            if (pendingHostApply != null || pendingTabMenuApply != null) {
                                controllerScope.launch(Dispatchers.Main) {
                                    if (pendingHostApply != null) {
                                        onApplyMergedPayload(pendingHostApply.first, pendingHostApply.second)
                                    }
                                    if (pendingTabMenuApply != null) {
                                        onApplyTabMenu?.invoke(pendingTabMenuApply.first, pendingTabMenuApply.second)
                                    }
                                }
                            }
                            DeviceSyncStore.recordSyncResult(
                                succeeded = true,
                                status = summaryToReport,
                                peerName = peerEnvelope.deviceName
                            )
                            AppNotificationBus.show(summaryToReport)
                        }
                        true
                    }.getOrElse { err ->
                        if (err is CancellationException) throw err
                        false
                    }
                }

                if (completed) {
                    break
                }
                if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                    DeviceSyncStore.setError("Session closed after too many invalid attempts")
                    break
                }
            }
        } finally {
            runCatching { sock.close() }
            if (serverSocket === sock) {
                serverSocket = null
                DeviceSyncStore.setActiveSession(null)
            }
        }
    }

    fun stopHostSession() {
        hostJob?.cancel()
        hostJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        if (DeviceSyncStore.state.value.activeSession != null) {
            DeviceSyncStore.setActiveSession(null)
        }
    }

    suspend fun generateOfflineSyncCode(
        context: Context,
        localState: BrowserUiState
    ): Result<String> = withContext(Dispatchers.IO) {
        DeviceSyncStore.init(context)
        val snap = DeviceSyncStore.state.value
        if (!snap.enabled) {
            val msg = DeviceSyncStore.DISABLED_MESSAGE
            DeviceSyncStore.setError(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        if (snap.options.enabledCategoryCount == 0) {
            val msg = "Turn on at least one sync option first"
            DeviceSyncStore.setError(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        DeviceSyncStore.setBusy(true, "Creating offline sync code...")
        generateOfflineCodeInternal(localState, snap)
            .onSuccess { code ->
                DeviceSyncStore.setOfflineSyncCode(code)
                DeviceSyncStore.setBusy(false)
            }
            .onFailure { err ->
                DeviceSyncStore.setError(err.message ?: "Could not generate sync code")
            }
    }

    private fun generateOfflineCodeInternal(
        localState: BrowserUiState,
        snap: DeviceSyncState
    ): Result<String> {
        val envelopeJson = DeviceSyncCodec.buildEnvelopeJson(
            uiState = localState,
            options = snap.options,
            savedLogins = SavedLoginStore.getAllLogins(),
            neverSaveDomains = SavedLoginStore.getNeverSaveDomains(),
            deviceName = snap.deviceName,
            direction = DeviceSyncDirection.SEND_ONLY,
            settingsUpdatedAtMillis = DeviceSyncStore.getLocalSettingsUpdatedAt()
        )
        return DeviceSyncCodec.encodeOfflineSyncCode(envelopeJson, DeviceSyncStore.loadPassphrase())
    }

    suspend fun syncFromInput(
        context: Context,
        rawInput: String,
        localState: BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        onApplyTabMenu: ((List<BrowserTab>, Boolean) -> Unit)? = null,
        overridePassphrase: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        DeviceSyncStore.init(context)
        if (!DeviceSyncStore.state.value.enabled) {
            val msg = DeviceSyncStore.DISABLED_MESSAGE
            DeviceSyncStore.setError(msg)
            return@withContext Result.failure(IllegalStateException(msg))
        }
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            val msg = "Scan a QR code or paste a sync code first"
            DeviceSyncStore.setError(msg)
            return@withContext Result.failure(IllegalArgumentException(msg))
        }
        if (DeviceSyncCodec.isOfflineSyncCode(trimmed)) {
            applyOfflineCode(context, trimmed, localState, onApplyMergedPayload, onApplyTabMenu, overridePassphrase)
        } else {
            val endpoint = DeviceSyncCodec.parseEndpointInput(trimmed).getOrElse { err ->
                val msg = err.message ?: "Invalid sync code"
                DeviceSyncStore.setError(msg)
                return@withContext Result.failure(err)
            }
            connectAndSyncWithEndpoint(endpoint, localState, onApplyMergedPayload, onApplyTabMenu)
        }
    }

    private suspend fun applyOfflineCode(
        context: Context,
        code: String,
        localState: BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        onApplyTabMenu: ((List<BrowserTab>, Boolean) -> Unit)? = null,
        overridePassphrase: String?
    ): Result<String> = syncMutex.withLock {
        DeviceSyncStore.init(context)
        DeviceSyncStore.setBusy(true, "Importing offline sync code...")
        val passphrase = overridePassphrase?.takeIf { it.isNotBlank() } ?: DeviceSyncStore.loadPassphrase()
        val remoteEnvelope = DeviceSyncCodec.decodeOfflineSyncCode(code, passphrase).getOrElse { err ->
            val msg = err.message ?: "Could not decode offline sync code"
            DeviceSyncStore.recordSyncResult(false, msg)
            AppNotificationBus.show(msg, isError = true)
            return@withLock Result.failure(err)
        }
        val merged = DeviceSyncCodec.mergeEnvelopes(
            localState = localState,
            localLogins = SavedLoginStore.getAllLogins(),
            localNeverDomains = SavedLoginStore.getNeverSaveDomains(),
            localSettingsUpdatedAt = DeviceSyncStore.getLocalSettingsUpdatedAt(),
            options = DeviceSyncStore.state.value.options,
            remote = remoteEnvelope
        )
        if (MasterBackupSection.PASSWORDS in merged.mergedSections && merged.mergedLogins.isNotEmpty()) {
            SavedLoginStore.mergeImportedLoginsAndNeverDomains(
                merged.mergedLogins,
                merged.mergedNeverDomains,
                sync = true
            )
        }
        val applyTabMenu = merged.tabMenuSynced && merged.mergedTabMenuTabs != null && onApplyTabMenu != null
        if (merged.mergedSections.isNotEmpty() || applyTabMenu) {
            withContext(Dispatchers.Main) {
                if (merged.mergedSections.isNotEmpty()) {
                    onApplyMergedPayload(merged.payloadToApply, merged.mergedSections)
                }
                if (applyTabMenu) {
                    onApplyTabMenu?.invoke(
                        merged.mergedTabMenuTabs!!,
                        merged.mergedTabGroupingEnabled ?: localState.tabGroupingEnabled
                    )
                }
            }
        }
        DeviceSyncStore.markLocalSettingsChanged(merged.effectiveSettingsAtMillis)
        DeviceSyncStore.recordSyncResult(
            succeeded = true,
            status = merged.summaryText,
            peerName = remoteEnvelope.deviceName
        )
        AppNotificationBus.show(merged.summaryText)
        Result.success(merged.summaryText)
    }

    suspend fun connectAndSyncWithEndpoint(
        endpoint: DeviceSyncEndpoint,
        localState: BrowserUiState,
        onApplyMergedPayload: (MasterBackupPayload, Set<MasterBackupSection>) -> Unit,
        onApplyTabMenu: ((List<BrowserTab>, Boolean) -> Unit)? = null
    ): Result<String> {
        if (endpoint.expiresAtMillis > 0L && System.currentTimeMillis() > endpoint.expiresAtMillis) {
            val msg = "This sync QR code has expired. Generate a fresh code on the other device."
            DeviceSyncStore.setError(msg)
            AppNotificationBus.show(msg, isError = true)
            return Result.failure(IllegalStateException(msg))
        }
        if (!DeviceSyncCodec.isAllowedLanIp(endpoint.ipAddress)) {
            val msg = "Sync code address is not on a local network"
            DeviceSyncStore.setError(msg)
            return Result.failure(SecurityException(msg))
        }

        val storeSnap = DeviceSyncStore.state.value
        DeviceSyncStore.setBusy(true, "Connecting to ${endpoint.deviceName}...")

        return runCatching {
            val remoteEnvelope = Socket().use { sock ->
                sock.connect(InetSocketAddress(endpoint.ipAddress, endpoint.port), SOCKET_TIMEOUT_MS)
                sock.soTimeout = SOCKET_TIMEOUT_MS

                val localEnvelopeJson = DeviceSyncCodec.buildEnvelopeJson(
                    uiState = localState,
                    options = storeSnap.options,
                    savedLogins = SavedLoginStore.getAllLogins(),
                    neverSaveDomains = SavedLoginStore.getNeverSaveDomains(),
                    deviceName = storeSnap.deviceName,
                    direction = endpoint.direction,
                    settingsUpdatedAtMillis = DeviceSyncStore.getLocalSettingsUpdatedAt()
                )
                val encryptedReq = DeviceSyncCodec.encryptPacket(localEnvelopeJson, endpoint.secretBytes)
                val output = DataOutputStream(sock.getOutputStream())
                val input = DataInputStream(sock.getInputStream())
                writeFramedPacket(output, encryptedReq)

                val respBytes = readFramedPacket(input)
                val respJson = DeviceSyncCodec.decryptPacket(respBytes, endpoint.secretBytes).getOrThrow()
                DeviceSyncCodec.parseEnvelopeJson(respJson).getOrThrow()
            }

            syncMutex.withLock {
                val merged = DeviceSyncCodec.mergeEnvelopes(
                    localState = localState,
                    localLogins = SavedLoginStore.getAllLogins(),
                    localNeverDomains = SavedLoginStore.getNeverSaveDomains(),
                    localSettingsUpdatedAt = DeviceSyncStore.getLocalSettingsUpdatedAt(),
                    options = DeviceSyncStore.state.value.options,
                    remote = remoteEnvelope
                )
                if (MasterBackupSection.PASSWORDS in merged.mergedSections && merged.mergedLogins.isNotEmpty()) {
                    SavedLoginStore.mergeImportedLoginsAndNeverDomains(
                        merged.mergedLogins,
                        merged.mergedNeverDomains,
                        sync = true
                    )
                }
                val applyTabMenu = merged.tabMenuSynced && merged.mergedTabMenuTabs != null && onApplyTabMenu != null
                if (merged.mergedSections.isNotEmpty() || applyTabMenu) {
                    withContext(Dispatchers.Main) {
                        if (merged.mergedSections.isNotEmpty()) {
                            onApplyMergedPayload(merged.payloadToApply, merged.mergedSections)
                        }
                        if (applyTabMenu) {
                            onApplyTabMenu?.invoke(
                                merged.mergedTabMenuTabs!!,
                                merged.mergedTabGroupingEnabled ?: localState.tabGroupingEnabled
                            )
                        }
                    }
                }
                DeviceSyncStore.markLocalSettingsChanged(merged.effectiveSettingsAtMillis)
                DeviceSyncStore.recordSyncResult(
                    succeeded = true,
                    status = merged.summaryText,
                    peerName = remoteEnvelope.deviceName
                )
                AppNotificationBus.show(merged.summaryText)
                merged.summaryText
            }
        }.onFailure { err ->
            val msg = when (err) {
                is SocketTimeoutException ->
                    "Connection timed out. Make sure both devices are on the same Wi-Fi and the code is open."
                else ->
                    err.message ?: "Could not connect to the other device"
            }
            DeviceSyncStore.recordSyncResult(false, msg)
            AppNotificationBus.show(msg, isError = true)
        }
    }

    private fun writeFramedPacket(output: DataOutputStream, bytes: ByteArray) {
        require(bytes.size in 1..DeviceSyncCodec.MAX_PACKET_BYTES) { "Sync packet size out of range" }
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun readFramedPacket(input: DataInputStream): ByteArray {
        val len = input.readInt()
        require(len in 1..DeviceSyncCodec.MAX_PACKET_BYTES) { "Invalid sync packet length" }
        val buf = ByteArray(len)
        input.readFully(buf)
        return buf
    }
}
