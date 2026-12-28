package com.example.sync

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.util.Base64
import com.example.data.BackupRestoreManager
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.HistoryItem
import com.example.model.HomeIconFolder
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.ui.BrowserUiState
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class DeviceSyncEndpoint(
    val ipAddress: String,
    val port: Int,
    val secretBytes: ByteArray,
    val deviceName: String = "Nearby Device",
    val expiresAtMillis: Long = 0L,
    val direction: DeviceSyncDirection = DeviceSyncDirection.TWO_WAY
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DeviceSyncEndpoint) return false
        return ipAddress == other.ipAddress &&
            port == other.port &&
            secretBytes.contentEquals(other.secretBytes) &&
            deviceName == other.deviceName &&
            expiresAtMillis == other.expiresAtMillis &&
            direction == other.direction
    }

    override fun hashCode(): Int {
        var result = ipAddress.hashCode()
        result = 31 * result + port
        result = 31 * result + secretBytes.contentHashCode()
        result = 31 * result + deviceName.hashCode()
        result = 31 * result + expiresAtMillis.hashCode()
        result = 31 * result + direction.hashCode()
        return result
    }
}

data class DeviceSyncEnvelope(
    val version: Int = 1,
    val deviceName: String,
    val direction: DeviceSyncDirection,
    val createdAtMillis: Long,
    val settingsUpdatedAtMillis: Long,
    val sectionsJson: String?,
    val passwordsJson: String? = null,
    val tabMenuJson: String? = null
)

data class MergedSyncResult(
    val payloadToApply: MasterBackupPayload,
    val mergedSections: Set<MasterBackupSection>,
    val mergedUiState: BrowserUiState,
    val mergedLogins: List<SavedLoginEntry>,
    val mergedNeverDomains: Set<String>,
    val effectiveSettingsAtMillis: Long,
    val summaryText: String,
    val mergedTabMenuTabs: List<BrowserTab>? = null,
    val mergedTabGroupingEnabled: Boolean? = null,
    val tabMenuSynced: Boolean = false
)

object DeviceSyncCodec {
    const val QR_SCHEME = "browson-sync"
    const val QR_HOST = "v1"
    const val LAN_CODE_PREFIX = "BWS1-"
    const val OFFLINE_CODE_PREFIX = "BWSO1:"
    const val ENVELOPE_FORMAT = "browson-device-sync-v1"
    const val ENCRYPTED_OFFLINE_FORMAT = "browson-device-sync-offline-v1"
    const val MAX_PACKET_BYTES = 16 * 1024 * 1024
    const val SESSION_TTL_MS = 5L * 60L * 1000L
    const val SECRET_BYTES_LEN = 8
    const val MAX_OFFLINE_QR_CHARS = 2200

    private const val CODE_VERSION_BYTE: Byte = 1
    private const val BASE32_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    fun generateSecretBytes(): ByteArray = ByteArray(SECRET_BYTES_LEN).also {
        secureRandom.nextBytes(it)
    }

    fun findLocalLanIpv4(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
        val candidates = mutableListOf<Pair<Int, String>>()
        for (ni in interfaces) {
            if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
            val addrs = ni.inetAddresses ?: continue
            for (addr in addrs) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress ?: continue
                    val score = when {
                        ni.name.startsWith("wlan", ignoreCase = true) -> 0
                        ni.name.startsWith("eth", ignoreCase = true) -> 1
                        ni.name.startsWith("ap", ignoreCase = true) || ni.name.startsWith("swlan", ignoreCase = true) -> 2
                        else -> 3
                    }
                    candidates.add(score to ip)
                }
            }
        }
        candidates.minByOrNull { it.first }?.second
    }.getOrNull()

    fun isAllowedLanIp(ip: String): Boolean {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val a = octets[0]
        val b = octets[1]
        return a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            (a == 127 && b == 0 && octets[2] == 0 && octets[3] == 1)
    }

    fun encodeQrUri(endpoint: DeviceSyncEndpoint): String {
        val tokenB64 = Base64.encodeToString(
            endpoint.secretBytes,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return Uri.Builder()
            .scheme(QR_SCHEME)
            .authority(QR_HOST)
            .appendQueryParameter("ip", endpoint.ipAddress)
            .appendQueryParameter("port", endpoint.port.toString())
            .appendQueryParameter("tok", tokenB64)
            .appendQueryParameter("name", endpoint.deviceName.take(32))
            .appendQueryParameter("exp", endpoint.expiresAtMillis.toString())
            .appendQueryParameter("dir", endpoint.direction.wireValue)
            .build()
            .toString()
    }

    fun decodeQrUri(raw: String): Result<DeviceSyncEndpoint> = runCatching {
        val uri = Uri.parse(raw.trim())
        require(uri.scheme.equals(QR_SCHEME, ignoreCase = true)) { "Not a Browson Sync QR code" }
        require(uri.host.equals(QR_HOST, ignoreCase = true)) { "Unsupported Browson Sync version" }
        val ip = uri.getQueryParameter("ip")?.trim().orEmpty()
        require(isAllowedLanIp(ip)) { "Invalid local network address in sync code" }
        val port = uri.getQueryParameter("port")?.toIntOrNull()
        require(port != null && port in 1024..65535) { "Invalid sync port" }
        val tokStr = uri.getQueryParameter("tok")?.trim().orEmpty()
        val secret = Base64.decode(tokStr, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        require(secret.size >= SECRET_BYTES_LEN) { "Invalid sync security token" }
        val exp = uri.getQueryParameter("exp")?.toLongOrNull() ?: 0L
        val name = uri.getQueryParameter("name")?.trim()?.take(32).orEmpty().ifBlank { "Nearby Device" }
        val dir = DeviceSyncDirection.fromWire(uri.getQueryParameter("dir"))
        DeviceSyncEndpoint(
            ipAddress = ip,
            port = port,
            secretBytes = secret,
            deviceName = name,
            expiresAtMillis = exp,
            direction = dir
        )
    }

    fun encodeLanPairCode(endpoint: DeviceSyncEndpoint): String {
        require(isAllowedLanIp(endpoint.ipAddress)) { "Invalid local IPv4 address" }
        require(endpoint.port in 1024..65535) { "Invalid port" }
        require(endpoint.secretBytes.size >= SECRET_BYTES_LEN) { "Secret too short" }
        val ipBytes = endpoint.ipAddress.split('.').map { it.toInt().toByte() }.toByteArray()
        val raw = ByteArray(16)
        raw[0] = CODE_VERSION_BYTE
        System.arraycopy(ipBytes, 0, raw, 1, 4)
        raw[5] = ((endpoint.port ushr 8) and 0xFF).toByte()
        raw[6] = (endpoint.port and 0xFF).toByte()
        System.arraycopy(endpoint.secretBytes, 0, raw, 7, SECRET_BYTES_LEN)
        raw[15] = computeCrc8(raw, 0, 15)
        val encoded = base32Encode(raw)
        val grouped = encoded.chunked(5).joinToString("-")
        return "$LAN_CODE_PREFIX$grouped"
    }

    fun decodeLanPairCode(rawInput: String): Result<DeviceSyncEndpoint> = runCatching {
        val compact = rawInput.trim().uppercase(Locale.US)
            .replace("-", "")
            .replace(" ", "")
            .replace("\n", "")
            .removePrefix("BWS1")
        require(compact.isNotEmpty()) { "Sync code is empty" }
        val raw = base32Decode(compact)
        require(raw.size == 16) { "Sync code length is invalid" }
        require(raw[0] == CODE_VERSION_BYTE) { "Unsupported sync code version" }
        val expectedCrc = computeCrc8(raw, 0, 15)
        require(raw[15] == expectedCrc) { "Sync code checksum failed — double-check characters" }
        val ip = (1..4).joinToString(".") { (raw[it].toInt() and 0xFF).toString() }
        require(isAllowedLanIp(ip)) { "Sync code does not point to a local network address" }
        val port = ((raw[5].toInt() and 0xFF) shl 8) or (raw[6].toInt() and 0xFF)
        require(port in 1024..65535) { "Invalid port in sync code" }
        val secret = raw.copyOfRange(7, 15)
        DeviceSyncEndpoint(
            ipAddress = ip,
            port = port,
            secretBytes = secret,
            deviceName = "Nearby Device",
            expiresAtMillis = 0L,
            direction = DeviceSyncDirection.TWO_WAY
        )
    }

    fun parseEndpointInput(rawInput: String): Result<DeviceSyncEndpoint> {
        val trimmed = rawInput.trim()
        return if (trimmed.startsWith("$QR_SCHEME://", ignoreCase = true)) {
            decodeQrUri(trimmed)
        } else {
            decodeLanPairCode(trimmed)
        }
    }

    fun isOfflineSyncCode(rawInput: String): Boolean =
        rawInput.trim().startsWith(OFFLINE_CODE_PREFIX, ignoreCase = false)

    fun deriveAesKey(secretBytes: ByteArray): SecretKeySpec {
        val md = MessageDigest.getInstance("SHA-256")
        md.update("browson-device-sync-aes-v1".toByteArray(Charsets.UTF_8))
        md.update(secretBytes)
        return SecretKeySpec(md.digest(), "AES")
    }

    fun encryptPacket(plainJson: String, secretBytes: ByteArray): ByteArray {
        val key = deriveAesKey(secretBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainJson.toByteArray(Charsets.UTF_8))
        return ByteBuffer.allocate(iv.size + ciphertext.size)
            .put(iv)
            .put(ciphertext)
            .array()
    }

    fun decryptPacket(packet: ByteArray, secretBytes: ByteArray): Result<String> = runCatching {
        require(packet.size > GCM_IV_BYTES) { "Encrypted sync packet is truncated" }
        require(packet.size <= MAX_PACKET_BYTES) { "Encrypted sync packet exceeds size limit" }
        val iv = packet.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = packet.copyOfRange(GCM_IV_BYTES, packet.size)
        val key = deriveAesKey(secretBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    fun encodeOfflineSyncCode(
        envelopeJson: String,
        passphrase: String?
    ): Result<String> = runCatching {
        val payloadToCompress = if (!passphrase.isNullOrBlank()) {
            BackupRestoreManager.encryptJsonWithPassphrase(
                plainJson = envelopeJson,
                formatId = ENCRYPTED_OFFLINE_FORMAT,
                passphrase = passphrase
            ).getOrThrow()
        } else {
            envelopeJson
        }
        val compressed = gzipCompress(payloadToCompress.toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(
            compressed,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        "$OFFLINE_CODE_PREFIX$encoded"
    }

    fun isOfflineCodeEncrypted(rawCode: String): Boolean {
        val plain = decompressOfflineCode(rawCode).getOrNull() ?: return false
        return runCatching {
            JSONObject(plain).optString("format") == ENCRYPTED_OFFLINE_FORMAT
        }.getOrDefault(false)
    }

    fun decodeOfflineSyncCode(
        rawCode: String,
        passphrase: String?
    ): Result<DeviceSyncEnvelope> = runCatching {
        val text = decompressOfflineCode(rawCode).getOrThrow()
        val root = JSONObject(text)
        val json = if (root.optString("format") == ENCRYPTED_OFFLINE_FORMAT) {
            require(!passphrase.isNullOrBlank()) {
                "This sync code is password-protected. Set your Sync Password first."
            }
            BackupRestoreManager.decryptJsonWithPassphrase(
                rawPayload = text,
                expectedFormatId = ENCRYPTED_OFFLINE_FORMAT,
                passphrase = passphrase
            ).getOrThrow()
        } else {
            text
        }
        parseEnvelopeJson(json).getOrThrow()
    }

    private fun decompressOfflineCode(rawCode: String): Result<String> = runCatching {
        val trimmed = rawCode.trim()
        require(trimmed.startsWith(OFFLINE_CODE_PREFIX)) { "Not an offline Browson sync code" }
        val b64 = trimmed.removePrefix(OFFLINE_CODE_PREFIX).replace(Regex("\\s+"), "")
        val compressed = Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val bytes = gzipDecompress(compressed, MAX_PACKET_BYTES)
        String(bytes, Charsets.UTF_8)
    }

    fun buildEnvelopeJson(
        uiState: BrowserUiState,
        options: DeviceSyncOptions,
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>,
        deviceName: String,
        direction: DeviceSyncDirection,
        settingsUpdatedAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val sections = buildSet {
            if (options.syncBookmarks) add(MasterBackupSection.BOOKMARKS)
            if (options.syncHomeBookmarks) add(MasterBackupSection.HOME_BOOKMARKS)
            if (options.syncSpeedDials) add(MasterBackupSection.SPEED_DIALS)
            if (options.syncSettings) add(MasterBackupSection.BROWSER)
            if (options.syncHistory) add(MasterBackupSection.HISTORY)
        }
        val sectionsJson = if (sections.isNotEmpty()) {
            MasterBackupManager.exportMasterBackupJson(
                uiState = uiState,
                sections = sections,
                savedLogins = emptyList(),
                neverSaveDomains = emptySet(),
                passphrase = null
            ).getOrNull()?.first
        } else {
            null
        }
        val passwordsJson = if (options.syncPasswords) {
            encodePasswordsPayload(savedLogins, neverSaveDomains)
        } else {
            null
        }
        val tabMenuJson = if (options.syncTabMenu) {
            encodeTabMenuPayload(uiState.tabs, uiState.tabGroupingEnabled)
        } else {
            null
        }

        return JSONObject()
            .put("format", ENVELOPE_FORMAT)
            .put("version", 1)
            .put("deviceName", deviceName.take(32).ifBlank { "Browson Device" })
            .put("direction", direction.wireValue)
            .put("createdAtMillis", nowMillis)
            .put("settingsUpdatedAtMillis", settingsUpdatedAtMillis)
            .apply {
                if (!sectionsJson.isNullOrBlank()) put("sectionsPayload", sectionsJson)
                if (!passwordsJson.isNullOrBlank()) put("passwordsPayload", passwordsJson)
                if (!tabMenuJson.isNullOrBlank()) put("tabMenuPayload", tabMenuJson)
            }
            .toString()
    }

    fun parseEnvelopeJson(rawJson: String): Result<DeviceSyncEnvelope> = runCatching {
        val obj = JSONObject(rawJson.trim())
        require(obj.optString("format") == ENVELOPE_FORMAT) { "Unrecognized device sync data" }
        DeviceSyncEnvelope(
            version = obj.optInt("version", 1),
            deviceName = obj.optString("deviceName").trim().take(32).ifBlank { "Nearby Device" },
            direction = DeviceSyncDirection.fromWire(obj.optString("direction")),
            createdAtMillis = obj.optLong("createdAtMillis", 0L),
            settingsUpdatedAtMillis = obj.optLong("settingsUpdatedAtMillis", 0L),
            sectionsJson = obj.optString("sectionsPayload").takeIf { it.isNotBlank() },
            passwordsJson = obj.optString("passwordsPayload").takeIf { it.isNotBlank() },
            tabMenuJson = obj.optString("tabMenuPayload").takeIf { it.isNotBlank() }
        )
    }

    fun mergeEnvelopes(
        localState: BrowserUiState,
        localLogins: List<SavedLoginEntry>,
        localNeverDomains: Set<String>,
        localSettingsUpdatedAt: Long,
        options: DeviceSyncOptions,
        remote: DeviceSyncEnvelope
    ): MergedSyncResult {
        val remotePayload = remote.sectionsJson?.let {
            MasterBackupManager.parseMasterBackupJson(it).getOrNull()
        }
        val applyRemoteSettings = options.syncSettings &&
            remotePayload?.browserPayload != null &&
            remote.settingsUpdatedAtMillis > localSettingsUpdatedAt

        val mergedSections = mutableSetOf<MasterBackupSection>()
        var addedBookmarks = 0
        var addedSpeedDials = 0
        var addedHistory = 0
        var addedLogins = 0
        var addedTabs = 0
        var tabMenuSynced = false
        var mergedTabMenuTabs: List<BrowserTab>? = null
        var mergedTabGroupingEnabled: Boolean? = null

        var mergedBookmarks = if (options.syncBookmarks && remotePayload?.bookmarks != null) {
            mergedSections.add(MasterBackupSection.BOOKMARKS)
            val res = mergeBookmarks(localState.bookmarks, remotePayload.bookmarks)
            addedBookmarks = (res.size - localState.bookmarks.size).coerceAtLeast(0)
            res
        } else {
            localState.bookmarks
        }
        val mergedBookmarkFolders = if (options.syncBookmarks && remotePayload?.bookmarkFolders != null) {
            mergeBookmarkFolders(localState.bookmarkFolders, remotePayload.bookmarkFolders)
        } else {
            localState.bookmarkFolders
        }

        val hasRemoteHomeBookmarks = remotePayload?.homeBookmarks != null ||
            remotePayload?.homeBookmarkFolders != null ||
            remotePayload?.homeBookmarkOrder != null
        if (options.syncHomeBookmarks && hasRemoteHomeBookmarks) {
            mergedSections.add(MasterBackupSection.HOME_BOOKMARKS)
            if (remotePayload?.homeBookmarks != null) {
                mergedBookmarks = mergeHomeBookmarks(mergedBookmarks, remotePayload.homeBookmarks)
            }
        }
        val mergedHomeBookmarkFolders = if (options.syncHomeBookmarks && remotePayload?.homeBookmarkFolders != null) {
            mergeHomeFolders(localState.homeBookmarkFolders, remotePayload.homeBookmarkFolders)
        } else {
            localState.homeBookmarkFolders
        }
        val mergedHomeBookmarkOrder = if (options.syncHomeBookmarks && remotePayload?.homeBookmarkOrder != null) {
            mergeHomeBookmarkOrder(localState.homeBookmarkOrder, remotePayload.homeBookmarkOrder)
        } else {
            localState.homeBookmarkOrder
        }

        val mergedSpeedDials = if (options.syncSpeedDials && remotePayload?.speedDials != null) {
            mergedSections.add(MasterBackupSection.SPEED_DIALS)
            val res = mergeSpeedDials(localState.speedDials, remotePayload.speedDials)
            addedSpeedDials = (res.size - localState.speedDials.size).coerceAtLeast(0)
            res
        } else {
            localState.speedDials
        }

        val mergedHistory = if (options.syncHistory && remotePayload?.historyItems != null) {
            mergedSections.add(MasterBackupSection.HISTORY)
            val res = mergeHistory(localState.historyItems, remotePayload.historyItems)
            addedHistory = (res.size - localState.historyItems.size).coerceAtLeast(0)
            res
        } else {
            localState.historyItems
        }
        val mergedRecentSearches = if (options.syncHistory && remotePayload?.recentSearches != null) {
            mergeRecentSearches(localState.recentSearches, remotePayload.recentSearches)
        } else {
            localState.recentSearches
        }

        if (applyRemoteSettings) {
            mergedSections.add(MasterBackupSection.BROWSER)
        }

        var mergedLogins = localLogins
        var mergedNever = localNeverDomains
        if (options.syncPasswords && !remote.passwordsJson.isNullOrBlank()) {
            parsePasswordsPayload(remote.passwordsJson).onSuccess { (remLogins, remNever) ->
                val loginMap = LinkedHashMap<String, SavedLoginEntry>()
                localLogins.forEach { loginMap["${it.domain.lowercase(Locale.US)}|${it.username}"] = it }
                remLogins.forEach { entry ->
                    val k = "${entry.domain.lowercase(Locale.US)}|${entry.username}"
                    val existing = loginMap[k]
                    if (existing == null || entry.updatedAtMillis > existing.updatedAtMillis) {
                        if (existing == null) addedLogins++
                        loginMap[k] = entry
                    }
                }
                mergedLogins = loginMap.values.toList()
                mergedNever = (localNeverDomains + remNever).map { it.lowercase(Locale.US) }.toSet()
                mergedSections.add(MasterBackupSection.PASSWORDS)
            }
        }

        if (options.syncTabMenu && !remote.tabMenuJson.isNullOrBlank()) {
            parseTabMenuPayload(remote.tabMenuJson).onSuccess { (remTabs, remGroupingEnabled) ->
                val localRegular = localState.tabs.filter { !it.isIncognito }
                val res = mergeTabMenuTabs(localRegular, remTabs)
                addedTabs = (res.size - localRegular.size).coerceAtLeast(0)
                mergedTabMenuTabs = res
                mergedTabGroupingEnabled = localState.tabGroupingEnabled || remGroupingEnabled
                tabMenuSynced = true
            }
        }

        val applyHomeBookmarks = MasterBackupSection.HOME_BOOKMARKS in mergedSections
        val payloadToApply = MasterBackupPayload(
            version = 1,
            exportedAtMillis = System.currentTimeMillis(),
            includedSections = mergedSections,
            browserPayload = if (applyRemoteSettings) remotePayload?.browserPayload else null,
            activeToolMenuIds = if (applyRemoteSettings) remotePayload?.activeToolMenuIds else null,
            availableToolMenuIds = if (applyRemoteSettings) remotePayload?.availableToolMenuIds else null,
            activeToolbarToolIds = if (applyRemoteSettings) remotePayload?.activeToolbarToolIds else null,
            availableToolbarToolIds = if (applyRemoteSettings) remotePayload?.availableToolbarToolIds else null,
            customPrimaryHex = if (applyRemoteSettings) remotePayload?.customPrimaryHex else null,
            reduceAnimations = if (applyRemoteSettings) remotePayload?.reduceAnimations else null,
            animationScale = if (applyRemoteSettings) remotePayload?.animationScale else null,
            showSpeedDialsOnHome = if (applyRemoteSettings || options.syncSpeedDials) remotePayload?.showSpeedDialsOnHome else null,
            showBookmarksOnHome = if (applyRemoteSettings || options.syncHomeBookmarks) remotePayload?.showBookmarksOnHome else null,
            showRecentOnHome = if (applyRemoteSettings) remotePayload?.showRecentOnHome else null,
            speedDials = if (MasterBackupSection.SPEED_DIALS in mergedSections) mergedSpeedDials else null,
            speedDialFolders = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.speedDialFolders else null,
            homeRecentFolders = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.homeRecentFolders else null,
            homeBookmarkOrder = if (applyHomeBookmarks) mergedHomeBookmarkOrder else null,
            homeRecentOrder = if (MasterBackupSection.SPEED_DIALS in mergedSections) remotePayload?.homeRecentOrder else null,
            bookmarks = if (MasterBackupSection.BOOKMARKS in mergedSections) mergedBookmarks else null,
            bookmarkFolders = if (MasterBackupSection.BOOKMARKS in mergedSections) mergedBookmarkFolders else null,
            homeBookmarks = if (applyHomeBookmarks) mergedBookmarks.filter { it.showOnHomeScreen } else null,
            homeBookmarkFolders = if (applyHomeBookmarks) mergedHomeBookmarkFolders else null,
            savedLogins = if (MasterBackupSection.PASSWORDS in mergedSections) mergedLogins else null,
            neverSaveDomains = if (MasterBackupSection.PASSWORDS in mergedSections) mergedNever else null,
            historyItems = if (MasterBackupSection.HISTORY in mergedSections) mergedHistory else null,
            recentSearches = if (MasterBackupSection.HISTORY in mergedSections) mergedRecentSearches else null
        )

        val mergedUiState = localState.copy(
            bookmarks = mergedBookmarks,
            bookmarkFolders = mergedBookmarkFolders,
            homeBookmarkFolders = mergedHomeBookmarkFolders,
            homeBookmarkOrder = mergedHomeBookmarkOrder,
            speedDials = mergedSpeedDials,
            historyItems = mergedHistory,
            recentSearches = mergedRecentSearches,
            tabs = mergedTabMenuTabs ?: localState.tabs,
            tabGroupingEnabled = mergedTabGroupingEnabled ?: localState.tabGroupingEnabled
        )

        val summaryParts = buildList {
            if (MasterBackupSection.BOOKMARKS in mergedSections) add("+$addedBookmarks bookmarks")
            if (MasterBackupSection.SPEED_DIALS in mergedSections) add("+$addedSpeedDials dials")
            if (MasterBackupSection.HISTORY in mergedSections) add("+$addedHistory history")
            if (MasterBackupSection.PASSWORDS in mergedSections && addedLogins > 0) add("+$addedLogins logins")
            if (tabMenuSynced) add(if (addedTabs > 0) "+$addedTabs tabs" else "tab menu updated")
            if (applyRemoteSettings) add("settings updated")
        }
        val summary = if (summaryParts.isEmpty()) {
            "Synced with ${remote.deviceName}"
        } else {
            "Synced with ${remote.deviceName} (${summaryParts.joinToString(", ")})"
        }

        val effectiveSettingsAt = if (applyRemoteSettings) {
            remote.settingsUpdatedAtMillis
        } else {
            maxOf(localSettingsUpdatedAt, System.currentTimeMillis())
        }

        return MergedSyncResult(
            payloadToApply = payloadToApply,
            mergedSections = mergedSections,
            mergedUiState = mergedUiState,
            mergedLogins = mergedLogins,
            mergedNeverDomains = mergedNever,
            effectiveSettingsAtMillis = effectiveSettingsAt,
            summaryText = summary,
            mergedTabMenuTabs = mergedTabMenuTabs,
            mergedTabGroupingEnabled = mergedTabGroupingEnabled,
            tabMenuSynced = tabMenuSynced
        )
    }

    fun generateQrBitmap(content: String, sizePx: Int = 640): Bitmap? = runCatching {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = matrix.width
        val height = matrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }.getOrNull()

    fun parsePasswordsPayload(rawJson: String): Result<Pair<List<SavedLoginEntry>, Set<String>>> = runCatching {
        val obj = JSONObject(rawJson)
        val entriesArr = obj.optJSONArray("entries") ?: JSONArray()
        val entries = buildList {
            for (i in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(i) ?: continue
                val domain = e.optString("domain").trim()
                val username = e.optString("username")
                val password = e.optString("password")
                if (domain.isBlank() || password.isEmpty()) continue
                add(
                    SavedLoginEntry(
                        id = e.optString("id").ifBlank { "${domain}_${username}" },
                        domain = domain,
                        originUrl = e.optString("originUrl").ifBlank { "https://$domain" },
                        username = username,
                        password = password,
                        updatedAtMillis = e.optLong("updatedAtMillis", 0L)
                    )
                )
            }
        }
        val neverArr = obj.optJSONArray("neverSaveDomains") ?: JSONArray()
        val neverDomains = buildSet {
            for (i in 0 until neverArr.length()) {
                neverArr.optString(i).trim().lowercase(Locale.US).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        entries to neverDomains
    }

    private fun encodePasswordsPayload(
        savedLogins: List<SavedLoginEntry>,
        neverSaveDomains: Set<String>
    ): String = JSONObject()
        .put(
            "entries",
            JSONArray().apply {
                savedLogins.forEach { e ->
                    put(
                        JSONObject()
                            .put("id", e.id)
                            .put("domain", e.domain)
                            .put("originUrl", e.originUrl)
                            .put("username", e.username)
                            .put("password", e.password)
                            .put("updatedAtMillis", e.updatedAtMillis)
                    )
                }
            }
        )
        .put("neverSaveDomains", JSONArray(neverSaveDomains.sorted()))
        .toString()

    fun parseTabMenuPayload(rawJson: String): Result<Pair<List<BrowserTab>, Boolean>> = runCatching {
        val obj = JSONObject(rawJson)
        val groupingEnabled = obj.optBoolean("tabGroupingEnabled", true)
        val tabsArr = obj.optJSONArray("tabs") ?: JSONArray()
        val tabs = buildList {
            for (i in 0 until tabsArr.length()) {
                val t = tabsArr.optJSONObject(i) ?: continue
                if (t.optBoolean("isIncognito", false)) continue
                val id = t.optString("id").trim()
                val rawUrl = t.optString("url").trim()
                val isHome = t.optBoolean("isHome", rawUrl.isBlank())
                if (!isHome && rawUrl.isBlank()) continue
                val title = t.optString("title").trim().ifBlank { if (isHome) "Home" else rawUrl }
                val groupName = t.optString("groupName").trim().takeIf { it.isNotEmpty() }
                val groupColorHex = if (t.has("groupColorHex") && !t.isNull("groupColorHex")) {
                    t.optLong("groupColorHex")
                } else {
                    null
                }
                add(
                    BrowserTab(
                        id = id.ifBlank { "sync-tab-$i" },
                        title = title,
                        url = rawUrl,
                        isHome = isHome,
                        isIncognito = false,
                        groupName = groupName,
                        groupColorHex = groupColorHex,
                        isPinned = t.optBoolean("isPinned", false)
                    )
                )
            }
        }
        tabs to groupingEnabled
    }

    private fun encodeTabMenuPayload(
        tabs: List<BrowserTab>,
        tabGroupingEnabled: Boolean
    ): String {
        val regularTabs = tabs.filter { !it.isIncognito }
        return JSONObject()
            .put("tabGroupingEnabled", tabGroupingEnabled)
            .put(
                "tabs",
                JSONArray().apply {
                    regularTabs.forEach { tab ->
                        put(
                            JSONObject()
                                .put("id", tab.id)
                                .put("title", tab.title)
                                .put("url", tab.url)
                                .put("isHome", tab.isHome)
                                .put("isIncognito", false)
                                .put("isPinned", tab.isPinned)
                                .apply {
                                    if (!tab.groupName.isNullOrBlank()) {
                                        put("groupName", tab.groupName.trim())
                                    }
                                    if (tab.groupColorHex != null) {
                                        put("groupColorHex", tab.groupColorHex)
                                    }
                                }
                        )
                    }
                }
            )
            .toString()
    }

    fun mergeTabMenuTabs(
        local: List<BrowserTab>,
        remote: List<BrowserTab>,
        maxTabs: Int = 100
    ): List<BrowserTab> {
        val result = mutableListOf<BrowserTab>()
        val usedIds = HashSet<String>()
        val urlToIndex = HashMap<String, Int>()
        val idToIndex = HashMap<String, Int>()

        fun normalizeUrl(tab: BrowserTab): String? =
            if (tab.isHome || tab.url.isBlank()) null else tab.url.trim().trimEnd('/').lowercase(Locale.US)

        local.filter { !it.isIncognito }.forEach { tab ->
            val idx = result.size
            result.add(tab)
            usedIds.add(tab.id)
            idToIndex[tab.id] = idx
            normalizeUrl(tab)?.let { urlToIndex.putIfAbsent(it, idx) }
        }

        var synthCounter = 1
        remote.filter { !it.isIncognito }.forEach { rem ->
            val normUrl = normalizeUrl(rem)
            val matchIdx = if (normUrl != null) {
                urlToIndex[normUrl]
            } else {
                idToIndex[rem.id]
            }
            if (matchIdx != null) {
                val existing = result[matchIdx]
                val mergedGroup = existing.groupName?.takeIf { it.isNotBlank() } ?: rem.groupName?.takeIf { it.isNotBlank() }
                val mergedColor = if (!mergedGroup.isNullOrBlank()) {
                    existing.groupColorHex ?: rem.groupColorHex ?: 0xFF6366F1L
                } else {
                    null
                }
                result[matchIdx] = existing.copy(
                    isPinned = existing.isPinned || rem.isPinned,
                    groupName = mergedGroup,
                    groupColorHex = mergedColor
                )
            } else if (result.size < maxTabs && !rem.isHome && rem.url.isNotBlank()) {
                var candidateId = rem.id.ifBlank { "sync-tab-$synthCounter" }
                while (candidateId in usedIds || candidateId.startsWith("incog-", ignoreCase = true)) {
                    candidateId = "sync-tab-${synthCounter++}"
                }
                val newIdx = result.size
                val added = rem.copy(id = candidateId, isIncognito = false)
                result.add(added)
                usedIds.add(candidateId)
                idToIndex[candidateId] = newIdx
                normUrl?.let { urlToIndex[it] = newIdx }
            }
        }
        return result
    }

    fun mergeBookmarks(local: List<BookmarkItem>, remote: List<BookmarkItem>): List<BookmarkItem> {
        val map = LinkedHashMap<String, BookmarkItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            if (existing == null) {
                map[key] = item
            } else if (item.showOnHomeScreen && !existing.showOnHomeScreen) {
                map[key] = existing.copy(showOnHomeScreen = true)
            }
        }
        return map.values.toList()
    }

    fun mergeHomeBookmarks(localBookmarks: List<BookmarkItem>, remoteHomeBookmarks: List<BookmarkItem>): List<BookmarkItem> {
        val map = LinkedHashMap<String, BookmarkItem>()
        localBookmarks.forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            if (!map.containsKey(key)) map[key] = item
        }
        remoteHomeBookmarks.forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            map[key] = existing?.copy(showOnHomeScreen = true) ?: item.copy(showOnHomeScreen = true)
        }
        return map.values.toList()
    }

    fun mergeHomeFolders(local: List<HomeIconFolder>, remote: List<HomeIconFolder>): List<HomeIconFolder> {
        val map = LinkedHashMap<String, HomeIconFolder>()
        local.forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            if (!map.containsKey(key)) map[key] = folder
        }
        remote.forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            val existing = map[key]
            map[key] = if (existing == null) {
                folder
            } else {
                existing.copy(itemIds = (existing.itemIds + folder.itemIds).distinct())
            }
        }
        return map.values.toList()
    }

    fun mergeHomeBookmarkOrder(local: List<String>, remote: List<String>): List<String> =
        (local + remote).filter { it.isNotBlank() }.distinct()

    fun mergeBookmarkFolders(local: List<BookmarkFolder>, remote: List<BookmarkFolder>): List<BookmarkFolder> {
        val map = LinkedHashMap<String, BookmarkFolder>()
        (local + remote).forEach { folder ->
            val key = folder.id.ifBlank { folder.name.lowercase(Locale.US) }
            if (!map.containsKey(key)) map[key] = folder
        }
        return map.values.toList()
    }

    fun mergeSpeedDials(local: List<SpeedDialItem>, remote: List<SpeedDialItem>): List<SpeedDialItem> {
        val map = LinkedHashMap<String, SpeedDialItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            if (!map.containsKey(key)) map[key] = item
        }
        return map.values.toList()
    }

    fun mergeHistory(local: List<HistoryItem>, remote: List<HistoryItem>, maxItems: Int = 500): List<HistoryItem> {
        val map = LinkedHashMap<String, HistoryItem>()
        (local + remote).forEach { item ->
            val key = item.url.trim().lowercase(Locale.US).ifBlank { item.id }
            val existing = map[key]
            if (existing == null || item.timestamp > existing.timestamp) {
                map[key] = item
            }
        }
        return map.values.sortedByDescending { it.timestamp }.take(maxItems)
    }

    fun mergeRecentSearches(local: List<String>, remote: List<String>, maxItems: Int = 40): List<String> {
        val seen = LinkedHashSet<String>()
        (local + remote).forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotEmpty()) seen.add(clean)
        }
        return seen.toList().take(maxItems)
    }

    private fun computeCrc8(data: ByteArray, offset: Int, length: Int): Byte {
        var crc = 0
        for (i in offset until offset + length) {
            crc = crc xor (data[i].toInt() and 0xFF)
            for (bit in 0 until 8) {
                crc = if ((crc and 0x80) != 0) ((crc shl 1) xor 0x07) and 0xFF else (crc shl 1) and 0xFF
            }
        }
        return crc.toByte()
    }

    private fun base32Encode(data: ByteArray): String {
        val out = StringBuilder((data.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in data) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                val idx = (buffer ushr bitsLeft) and 0x1F
                out.append(BASE32_ALPHABET[idx])
            }
        }
        if (bitsLeft > 0) {
            val idx = (buffer shl (5 - bitsLeft)) and 0x1F
            out.append(BASE32_ALPHABET[idx])
        }
        return out.toString()
    }

    private fun base32Decode(encoded: String): ByteArray {
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bitsLeft = 0
        for (ch in encoded) {
            val idx = BASE32_ALPHABET.indexOf(ch)
            require(idx >= 0) { "Invalid character '$ch' in sync code" }
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer ushr bitsLeft) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun gzipCompress(raw: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { it.write(raw) }
        return baos.toByteArray()
    }

    private fun gzipDecompress(compressed: ByteArray, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        var total = 0
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
            while (true) {
                val n = gzip.read(buf)
                if (n <= 0) break
                total += n
                require(total <= maxBytes) { "Sync code payload exceeds safe limit" }
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
    }
}
