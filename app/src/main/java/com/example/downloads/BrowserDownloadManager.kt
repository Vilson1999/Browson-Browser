package com.example.downloads

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.CookieManager
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.R
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.data.BrowserPreferencesStore
import com.example.data.downloads.DownloadRepository
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DownloadStreamHint
import com.example.model.DuplicateResolutionMode
import com.example.model.ExistingDownloadMatch
import com.example.model.StreamQualityOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PushbackInputStream
import java.io.RandomAccessFile
import java.lang.ref.WeakReference
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray
import java.util.concurrent.atomic.AtomicReference

class BrowserDownloadManager(
    private val context: Context,
    private val repository: DownloadRepository,
    private val onStatusNotice: (String) -> Unit = {},
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val hlsMuxerEngine: HlsMp4MuxerEngine = AndroidMediaMuxerEngine
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, _ -> }
    )
    private val hlsDownloader = HlsToMp4Downloader(
        httpClient = httpClient,
        muxerEngine = hlsMuxerEngine
    )
    private val dashDownloader = DashToMp4Downloader(
        httpClient = httpClient,
        muxerEngine = hlsMuxerEngine
    )

    private data class SpeedSample(val bytes: Long, val timestampMs: Long, val speedBytesPerSec: Long)
    private data class DownloadDestination(val directoryType: String? = null, val treeUri: String? = null)
    private data class DirectDestination(
        val uri: Uri?,
        val localUriString: String,
        val fallbackFile: File?,
        val resolvedName: String
    )
    private data class QueuedDownloadRequest(
        val item: DownloadItem,
        val userAgent: String,
        val contentDisposition: String?,
        val referer: String?,
        val onlyIfNotUserTouched: Boolean
    )
    private data class DownloadSegment(val index: Int, val start: Long, val end: Long) {
        val expectedLength: Long get() = (end - start + 1L).coerceAtLeast(0L)
    }
    private data class MultiThreadMeta(
        val totalBytes: Long,
        val segments: List<DownloadSegment>,
        val targetLocalUri: String? = null,
        val progress: List<Long> = List(segments.size) { 0L },
        val etag: String? = null,
        val lastModified: String? = null
    )
    private class FallbackToSingleThreadException : Exception()
    private class PauseForWifiException : Exception()
    private class PauseForConnectionException : Exception()

    private class MultiThreadChannelSession(
        val channel: FileChannel,
        private val closeables: List<Closeable>
    ) : Closeable {
        override fun close() {
            runCatching { channel.force(false) }
            runCatching { channel.close() }
            closeables.forEach { runCatching { it.close() } }
        }
    }

    private class DirectOutputSink(
        private val writeBlock: (ByteArray, Int) -> Unit,
        private val flushBlock: () -> Unit,
        private val closeables: List<Closeable>,
        private val onCloseSync: (() -> Unit)? = null
    ) : Closeable {
        fun write(buf: ByteArray, len: Int) = writeBlock(buf, len)
        fun flush() = flushBlock()
        override fun close() {
            runCatching { flushBlock() }
            runCatching { onCloseSync?.invoke() }
            closeables.forEach { runCatching { it.close() } }
        }
    }

    private class ActiveDownloadHandle(
        val id: String,
        val token: String = UUID.randomUUID().toString(),
        val cancelledByControl: AtomicBoolean = AtomicBoolean(false),
        val stopAndSaveLive: AtomicBoolean = AtomicBoolean(false),
        val activeCall: AtomicReference<Call?> = AtomicReference(null),
        val activeResponse: AtomicReference<Response?> = AtomicReference(null),
        val activeCalls: MutableSet<Call> = ConcurrentHashMap.newKeySet(),
        val activeResponses: MutableSet<Response> = ConcurrentHashMap.newKeySet()
    ) {
        @Volatile
        var job: Job? = null

        fun registerCall(call: Call) {
            activeCall.set(call)
            activeCalls.add(call)
        }

        fun unregisterCall(call: Call) {
            activeCalls.remove(call)
            activeCall.compareAndSet(call, null)
        }

        fun registerResponse(resp: Response) {
            activeResponse.set(resp)
            activeResponses.add(resp)
        }

        fun unregisterResponse(resp: Response) {
            activeResponses.remove(resp)
            activeResponse.compareAndSet(resp, null)
        }

        fun cancelAllResources() {
            runCatching { activeCall.getAndSet(null)?.cancel() }
            activeCalls.toList().forEach { call ->
                runCatching { call.cancel() }
                activeCalls.remove(call)
            }
            runCatching { activeResponse.getAndSet(null)?.close() }
            activeResponses.toList().forEach { resp ->
                runCatching { resp.close() }
                activeResponses.remove(resp)
            }
        }
    }

    private val speedTracker = ConcurrentHashMap<String, SpeedSample>()
    private val lastProgressNotifyTimeMs = ConcurrentHashMap<String, Long>()
    private val lastProgressNotifySignature = ConcurrentHashMap<String, String>()
    private val destinationsById = ConcurrentHashMap<String, DownloadDestination>()
    private val streamSelectionsById = ConcurrentHashMap<String, StreamQualityOption>()
    private val streamHintMimesById = ConcurrentHashMap<String, String>()
    private val streamHintsById = ConcurrentHashMap<String, DownloadStreamHint>()
    private val bandwidthLimiter = DownloadBandwidthLimiter(UNLIMITED_SPEED_LIMIT_KBPS)
    private val perFileTurtleLimiters = ConcurrentHashMap<String, DownloadBandwidthLimiter>()
    private val perFileSpeedLimiters = ConcurrentHashMap<String, DownloadBandwidthLimiter>()
    private val perFileSpeedLimitsKbps = ConcurrentHashMap<String, Int>()
    private val turtlePrefs by lazy {
        runCatching { appContext.getSharedPreferences(TURTLE_PREFS_NAME, Context.MODE_PRIVATE) }.getOrNull()
    }
    private val turtleModeIds: MutableSet<String> = ConcurrentHashMap.newKeySet<String>()
    private val turtleExcludedIds: MutableSet<String> = ConcurrentHashMap.newKeySet<String>()
    private val waitForWifiIds: MutableSet<String> = ConcurrentHashMap.newKeySet<String>()
    private val _turtleModeDownloadIdsFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val turtleModeDownloadIdsFlow: kotlinx.coroutines.flow.StateFlow<Set<String>> = _turtleModeDownloadIdsFlow
    private val _liveRecordingIdsFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val liveRecordingIdsFlow: kotlinx.coroutines.flow.StateFlow<Set<String>> = _liveRecordingIdsFlow
    val phasesFlow: kotlinx.coroutines.flow.StateFlow<Map<String, DownloadPhaseState>> = DownloadPhaseTracker.phases
    private val _turtleExcludedDownloadIdsFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val turtleExcludedDownloadIdsFlow: kotlinx.coroutines.flow.StateFlow<Set<String>> = _turtleExcludedDownloadIdsFlow
    private val _waitForWifiDownloadIdsFlow = kotlinx.coroutines.flow.MutableStateFlow<Set<String>>(emptySet())
    val waitForWifiDownloadIdsFlow: kotlinx.coroutines.flow.StateFlow<Set<String>> = _waitForWifiDownloadIdsFlow
    private val _perFileSpeedLimitsFlow = kotlinx.coroutines.flow.MutableStateFlow<Map<String, Int>>(emptyMap())
    val perFileSpeedLimitsFlow: kotlinx.coroutines.flow.StateFlow<Map<String, Int>> = _perFileSpeedLimitsFlow
    private val activeHandles = ConcurrentHashMap<String, ActiveDownloadHandle>()
    private val waitingQueue = ArrayDeque<QueuedDownloadRequest>()
    private val controlMutexes = ConcurrentHashMap<String, Mutex>()
    private val progressMutexes = ConcurrentHashMap<String, Mutex>()
    private val jobLock = Any()

    init {
        loadTurtlePrefs()
    }
    private val userTouchedIds = ConcurrentHashMap.newKeySet<String>()
    private val wifiWaiters = ConcurrentHashMap.newKeySet<() -> Unit>()
    private val connectionWaiters = ConcurrentHashMap.newKeySet<() -> Unit>()
    @Volatile
    private var networkMonitorRegistered = false
    private val networkMonitorCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLost(network: Network) {
            if (isReleased.get()) return
            scope.launch {
                // Brief debounce so seamless Wi-Fi <-> cellular handoffs don't interrupt active downloads.
                delay(250L)
                if (isReleased.get()) return@launch
                if (!isNetworkConnected(appContext)) {
                    val handles = synchronized(jobLock) { activeHandles.values.toList() }
                    handles.forEach { handle ->
                        if (!handle.cancelledByControl.get()) {
                            handle.cancelAllResources()
                        }
                    }
                }
            }
        }

        override fun onAvailable(network: Network) {
            val waiters = connectionWaiters.toList()
            waiters.forEach { waiter -> runCatching { waiter.invoke() } }
            wakeWifiWaitingItemsIfUnmetered()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                val waiters = connectionWaiters.toList()
                waiters.forEach { waiter -> runCatching { waiter.invoke() } }
                wakeWifiWaitingItemsIfUnmetered()
            }
        }
    }

    private fun ensureNetworkMonitorRegistered() {
        if (networkMonitorRegistered || isReleased.get()) return
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val registered = runCatching {
            cm.registerDefaultNetworkCallback(networkMonitorCallback)
            true
        }.getOrDefault(false)
        if (registered) {
            networkMonitorRegistered = true
        }
    }

    private fun unregisterNetworkMonitor() {
        if (!networkMonitorRegistered) return
        networkMonitorRegistered = false
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(networkMonitorCallback) }
    }

    private fun controlMutexFor(id: String): Mutex = controlMutexes.getOrPut(id) { Mutex() }
    private fun progressMutexFor(id: String): Mutex = progressMutexes.getOrPut(id) { Mutex() }

    @Volatile
    var wifiOnlyDownloads: Boolean = false

    @Volatile
    var mediaGrabberEnabled: Boolean = true

    @Volatile
    var detectHlsStreamsEnabled: Boolean = true

    private val allowStreamInterceptForNormalDownloads: Boolean
        get() = mediaGrabberEnabled && detectHlsStreamsEnabled

    @Volatile
    var expiredLinkRefresher: (suspend (DownloadItem) -> String?)? = null

    private val autoRefreshedLinkIds: MutableSet<String> = ConcurrentHashMap.newKeySet<String>()

    fun setWifiOnlyEnabled(enabled: Boolean) {
        wifiOnlyDownloads = enabled
        if (!enabled) {
            val waiters = wifiWaiters.toList()
            wifiWaiters.clear()
            waiters.forEach { waiter -> runCatching { waiter.invoke() } }
        }
    }

    @Volatile
    var maxConcurrentDownloads: Int = DEFAULT_MAX_CONCURRENT_DOWNLOADS
        private set

    @Volatile
    var multiThreadEnabled: Boolean = DEFAULT_MULTI_THREAD_ENABLED

    @Volatile
    var multiThreadCount: Int = DEFAULT_MULTI_THREAD_COUNT
        private set

    @Volatile
    var downloadSpeedLimitKbps: Int = UNLIMITED_SPEED_LIMIT_KBPS
        private set

    fun setMaxConcurrentDownloads(limit: Int) {
        val sanitized = sanitizeConcurrentDownloadsLimit(limit)
        maxConcurrentDownloads = sanitized
        val jobsToStart = synchronized(jobLock) {
            dispatchQueuedLocked()
        }
        startPreparedJobs(jobsToStart)
    }

    fun setMultiThreadCount(count: Int) {
        multiThreadCount = sanitizeMultiThreadCount(count)
    }

    fun setDownloadSpeedLimitKbps(kbps: Int) {
        val sanitized = sanitizeDownloadSpeedLimitKbps(kbps)
        downloadSpeedLimitKbps = sanitized
        // Global Turtle Mode applies a SEPARATE 20 KB/s limiter to every file,
        // so the shared global limiter is set to unlimited to avoid dividing 20 KB/s across files.
        turtleExcludedIds.clear()
        if (sanitized == TURTLE_MODE_SPEED_LIMIT_KBPS) {
            bandwidthLimiter.setLimitKbps(UNLIMITED_SPEED_LIMIT_KBPS)
        } else {
            bandwidthLimiter.setLimitKbps(sanitized)
            // Release per-file limiters for files not explicitly pinned to Turtle Mode.
            perFileTurtleLimiters.keys.filter { it !in turtleModeIds }.forEach {
                perFileTurtleLimiters.remove(it)
            }
        }
        persistAndPublishTurtleState()
    }

    fun isGlobalTurtleModeEnabled(): Boolean = downloadSpeedLimitKbps == TURTLE_MODE_SPEED_LIMIT_KBPS

    fun isTurtleModeEnabledFor(downloadId: String): Boolean =
        (isGlobalTurtleModeEnabled() && downloadId !in turtleExcludedIds) || downloadId in turtleModeIds

    fun shouldWaitForWifi(downloadId: String): Boolean =
        wifiOnlyDownloads || downloadId in waitForWifiIds

    fun isWaitForWifiPinnedFor(downloadId: String): Boolean =
        downloadId in waitForWifiIds

    private fun wakeWifiWaitingItemsIfUnmetered() {
        if (isReleased.get()) return
        if (!isUnmeteredWifiConnected(appContext)) return
        val waiters = wifiWaiters.toList()
        waiters.forEach { waiter -> runCatching { waiter.invoke() } }
        if (waitForWifiIds.isNotEmpty() || wifiOnlyDownloads) {
            scope.launch {
                val waiting = runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
                    .filter {
                        !it.isCompleted &&
                            it.errorReason == WAIT_FOR_WIFI_REASON &&
                            !activeHandles.containsKey(it.id)
                    }
                waiting.forEach { item ->
                    runCatching { retryOrResume(item) }
                }
            }
        }
    }

    suspend fun setDownloadWaitForWifi(downloadId: String, enabled: Boolean) {
        if (downloadId.isBlank()) return
        applyWaitForWifiSingle(downloadId, enabled, persist = true)
    }

    private suspend fun applyWaitForWifiSingle(downloadId: String, enabled: Boolean, persist: Boolean) {
        if (enabled) {
            val added = waitForWifiIds.add(downloadId)
            if (persist && added) persistAndPublishTurtleState()
            val current = repository.getById(downloadId) ?: return
            if (current.isCompleted) return
            if (!isUnmeteredWifiConnected(appContext)) {
                controlMutexFor(downloadId).withLock {
                    val latest = repository.getById(downloadId) ?: return@withLock
                    if (latest.isCompleted) return@withLock
                    stopActiveHandle(downloadId, awaitCompletionMs = 500L, dispatchNext = true)
                    speedTracker.remove(downloadId)
                    val dir = getDownloadsDirectoryForType(appContext, destinationsById[downloadId]?.directoryType)
                    val diskBytes = downloadedBytesOnTarget(appContext, latest, dir)
                        .coerceAtLeast(latest.downloadedBytes)
                    val waiting = latest.copy(
                        downloadedBytes = diskBytes,
                        isDownloading = true,
                        status = DownloadStatus.QUEUED,
                        speedBytesPerSec = 0L,
                        errorReason = WAIT_FOR_WIFI_REASON
                    )
                    progressMutexFor(downloadId).withLock {
                        repository.upsert(waiting)
                        postProgressNotification(waiting)
                    }
                }
                ensureNetworkMonitorRegistered()
                DownloadResumeWorker.schedule(appContext, wifiOnly = true)
            }
        } else {
            val removed = waitForWifiIds.remove(downloadId)
            if (persist && removed) persistAndPublishTurtleState()
            val waiters = wifiWaiters.toList()
            waiters.forEach { waiter -> runCatching { waiter.invoke() } }
            val current = repository.getById(downloadId) ?: return
            if (!current.isCompleted &&
                current.errorReason == WAIT_FOR_WIFI_REASON &&
                !activeHandles.containsKey(downloadId) &&
                (!wifiOnlyDownloads || isUnmeteredWifiConnected(appContext))
            ) {
                retryOrResume(current)
            }
        }
    }

    suspend fun waitForWifiAll(enable: Boolean) {
        val incomplete = repository.getAllOnce().filter { !it.isCompleted }
        if (incomplete.isEmpty()) return
        if (enable) {
            incomplete.forEach { waitForWifiIds.add(it.id) }
            persistAndPublishTurtleState()
            incomplete.forEach { applyWaitForWifiSingle(it.id, enabled = true, persist = false) }
            notifyUser("Waiting for Wi-Fi for all downloads")
        } else {
            incomplete.forEach { waitForWifiIds.remove(it.id) }
            persistAndPublishTurtleState()
            incomplete.forEach { applyWaitForWifiSingle(it.id, enabled = false, persist = false) }
            notifyUser("Wait for Wi-Fi turned off for all downloads")
        }
    }

    fun setDownloadTurtleMode(downloadId: String, enabled: Boolean) {
        if (downloadId.isBlank()) return
        if (isGlobalTurtleModeEnabled()) {
            if (enabled) {
                turtleExcludedIds.remove(downloadId)
                perFileSpeedLimitsKbps.remove(downloadId)
                perFileSpeedLimiters.remove(downloadId)
                perFileTurtleLimiters.getOrPut(downloadId) {
                    DownloadBandwidthLimiter(TURTLE_MODE_SPEED_LIMIT_KBPS)
                }
            } else {
                turtleExcludedIds.add(downloadId)
                turtleModeIds.remove(downloadId)
                perFileTurtleLimiters.remove(downloadId)
            }
        } else {
            if (enabled) {
                turtleModeIds.add(downloadId)
                perFileSpeedLimitsKbps.remove(downloadId)
                perFileSpeedLimiters.remove(downloadId)
                perFileTurtleLimiters.getOrPut(downloadId) {
                    DownloadBandwidthLimiter(TURTLE_MODE_SPEED_LIMIT_KBPS)
                }
            } else {
                turtleModeIds.remove(downloadId)
                perFileTurtleLimiters.remove(downloadId)
            }
        }
        persistAndPublishTurtleState()
    }

    fun setDownloadSpeedLimitForFile(downloadId: String, kbps: Int) {
        if (downloadId.isBlank()) return
        val sanitized = if (kbps <= 0) UNLIMITED_SPEED_LIMIT_KBPS else sanitizeDownloadSpeedLimitKbps(kbps)
        if (sanitized <= 0) {
            perFileSpeedLimitsKbps.remove(downloadId)
            perFileSpeedLimiters.remove(downloadId)
            if (isGlobalTurtleModeEnabled()) {
                turtleExcludedIds.add(downloadId)
                turtleModeIds.remove(downloadId)
                perFileTurtleLimiters.remove(downloadId)
            }
            persistAndPublishTurtleState()
            return
        }
        if (sanitized == TURTLE_MODE_SPEED_LIMIT_KBPS) {
            setDownloadTurtleMode(downloadId, true)
            return
        }
        // Explicitly setting a per-file speed limit overrides Turtle Mode for that file.
        if (isGlobalTurtleModeEnabled()) {
            turtleExcludedIds.add(downloadId)
        }
        turtleModeIds.remove(downloadId)
        perFileTurtleLimiters.remove(downloadId)
        perFileSpeedLimitsKbps[downloadId] = sanitized
        perFileSpeedLimiters.getOrPut(downloadId) {
            DownloadBandwidthLimiter(sanitized)
        }.setLimitKbps(sanitized)
        persistAndPublishTurtleState()
    }

    private suspend fun acquireDownloadBandwidth(downloadId: String, bytes: Int) {
        if (bytes <= 0) return
        if (isTurtleModeEnabledFor(downloadId)) {
            val fileLimiter = perFileTurtleLimiters.getOrPut(downloadId) {
                DownloadBandwidthLimiter(TURTLE_MODE_SPEED_LIMIT_KBPS)
            }
            fileLimiter.acquire(bytes)
        } else {
            val customKbps = perFileSpeedLimitsKbps[downloadId]
            if (customKbps != null && customKbps > 0) {
                val fileLimiter = perFileSpeedLimiters.getOrPut(downloadId) {
                    DownloadBandwidthLimiter(customKbps)
                }
                fileLimiter.acquire(bytes)
            } else {
                bandwidthLimiter.acquire(bytes)
            }
        }
    }

    private fun readChunkSizeFor(downloadId: String): Int {
        val turtle = isTurtleModeEnabledFor(downloadId)
        val customLimit = perFileSpeedLimitsKbps[downloadId] ?: 0
        val rateLimited = customLimit > 0 || (downloadSpeedLimitKbps > 0 && !isGlobalTurtleModeEnabled())
        return DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = turtle, rateLimited = rateLimited)
    }

    private fun loadTurtlePrefs() {
        runCatching {
            val p = turtlePrefs ?: return
            val savedIds = p.getStringSet(KEY_TURTLE_IDS, emptySet()).orEmpty()
            val savedExcluded = p.getStringSet(KEY_TURTLE_EXCLUDED_IDS, emptySet()).orEmpty()
            val savedWifiIds = p.getStringSet(KEY_WAIT_FOR_WIFI_IDS, emptySet()).orEmpty()
            val savedLimitsJson = p.getString(KEY_PER_FILE_SPEED_LIMITS, null)
            turtleModeIds.clear()
            turtleModeIds.addAll(savedIds.filter { it.isNotBlank() })
            turtleExcludedIds.clear()
            turtleExcludedIds.addAll(savedExcluded.filter { it.isNotBlank() })
            waitForWifiIds.clear()
            waitForWifiIds.addAll(savedWifiIds.filter { it.isNotBlank() })
            perFileSpeedLimitsKbps.clear()
            perFileSpeedLimiters.clear()
            if (!savedLimitsJson.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(savedLimitsJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val rawKbps = obj.optInt(key, 0)
                        val clean = sanitizeDownloadSpeedLimitKbps(rawKbps)
                        if (key.isNotBlank() && clean > 0 && clean != TURTLE_MODE_SPEED_LIMIT_KBPS) {
                            perFileSpeedLimitsKbps[key] = clean
                            perFileSpeedLimiters[key] = DownloadBandwidthLimiter(clean)
                        }
                    }
                }
            }
            val savedStreamHintsJson = p.getString(KEY_DOWNLOAD_STREAM_HINTS, null)
            streamHintsById.clear()
            if (!savedStreamHintsJson.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(savedStreamHintsJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        val hint = DownloadStreamHint.fromWireValue(obj.optString(key))
                        if (key.isNotBlank() && hint.isFromMediaGrabber) {
                            streamHintsById[key] = hint
                        }
                    }
                }
            }
            _turtleModeDownloadIdsFlow.value = turtleModeIds.toSet()
            _turtleExcludedDownloadIdsFlow.value = turtleExcludedIds.toSet()
            _waitForWifiDownloadIdsFlow.value = waitForWifiIds.toSet()
            _perFileSpeedLimitsFlow.value = perFileSpeedLimitsKbps.toMap()
        }
    }

    private fun persistStreamHints() {
        val snapshot = streamHintsById.toMap()
        runCatching {
            val obj = JSONObject()
            snapshot.forEach { (id, hint) ->
                if (hint.isFromMediaGrabber) {
                    obj.put(id, hint.wireValue)
                }
            }
            turtlePrefs?.edit()?.putString(KEY_DOWNLOAD_STREAM_HINTS, obj.toString())?.apply()
        }
    }

    private fun setStreamHintFor(downloadId: String, hint: DownloadStreamHint, persist: Boolean = true) {
        if (hint.isFromMediaGrabber) {
            streamHintsById[downloadId] = hint
            if (persist) persistStreamHints()
        } else if (streamHintsById.remove(downloadId) != null && persist) {
            persistStreamHints()
        }
    }

    private fun clearStreamHintFor(downloadId: String, persist: Boolean = true) {
        streamHintMimesById.remove(downloadId)
        val removed = streamHintsById.remove(downloadId) != null
        if (removed && persist) {
            persistStreamHints()
        }
    }

    private fun persistAndPublishTurtleState() {
        val idsSnapshot = turtleModeIds.toSet()
        val excludedSnapshot = turtleExcludedIds.toSet()
        val wifiSnapshot = waitForWifiIds.toSet()
        val limitsSnapshot = perFileSpeedLimitsKbps.toMap()
        _turtleModeDownloadIdsFlow.value = idsSnapshot
        _turtleExcludedDownloadIdsFlow.value = excludedSnapshot
        _waitForWifiDownloadIdsFlow.value = wifiSnapshot
        _perFileSpeedLimitsFlow.value = limitsSnapshot
        runCatching {
            val limitsObj = JSONObject()
            limitsSnapshot.forEach { (id, kbps) -> limitsObj.put(id, kbps) }
            turtlePrefs?.edit()
                ?.putStringSet(KEY_TURTLE_IDS, idsSnapshot)
                ?.putStringSet(KEY_TURTLE_EXCLUDED_IDS, excludedSnapshot)
                ?.putStringSet(KEY_WAIT_FOR_WIFI_IDS, wifiSnapshot)
                ?.putString(KEY_PER_FILE_SPEED_LIMITS, limitsObj.toString())
                ?.apply()
        }
    }

    private fun clearTurtleStateFor(downloadId: String, persist: Boolean = true) {
        perFileTurtleLimiters.remove(downloadId)
        perFileSpeedLimiters.remove(downloadId)
        val removedId = turtleModeIds.remove(downloadId)
        val removedExcluded = turtleExcludedIds.remove(downloadId)
        val removedWifi = waitForWifiIds.remove(downloadId)
        val removedLimit = perFileSpeedLimitsKbps.remove(downloadId) != null
        if (persist && (removedId || removedExcluded || removedWifi || removedLimit)) {
            persistAndPublishTurtleState()
        }
    }

    internal fun activeExecutionCount(): Int = synchronized(jobLock) { activeHandles.size }
    internal fun waitingQueueCount(): Int = synchronized(jobLock) { waitingQueue.size }

    @Volatile
    internal var debugStage: String = "init"

    init {
        activeManagerRef = WeakReference(this)
        ensureNotificationChannels(appContext)
        resumeTrackingIfNeeded()
    }

    @Volatile
    private var foregroundServiceRunning: Boolean = false
    private val isReleased = AtomicBoolean(false)

    fun shutdownForAppExit() {
        runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1500L) {
                    shutdownForAppExitSuspend()
                }
            }
        }
        release()
    }

    internal suspend fun shutdownForAppExitSuspend() {
        isReleased.set(true)
        val handlesSnapshot = synchronized(jobLock) {
            waitingQueue.clear()
            activeHandles.values.toList()
        }
        handlesSnapshot.forEach { handle ->
            abortHandleAsync(handle)
            cancelProgressNotification(handle.id)
        }
        if (handlesSnapshot.isNotEmpty()) {
            pauseAll()
        }
    }

    fun release() {
        isReleased.set(true)
        if (activeManagerRef?.get() === this) {
            activeManagerRef = null
        }
        val handlesToCancel = synchronized(jobLock) {
            userTouchedIds.clear()
            waitingQueue.clear()
            activeHandles.values.toList().also { activeHandles.clear() }
        }
        handlesToCancel.forEach {
            abortHandleAsync(it)
            cancelProgressNotification(it.id)
        }
        speedTracker.clear()
        DownloadPhaseTracker.clearAll()
        destinationsById.clear()
        streamSelectionsById.clear()
        streamHintMimesById.clear()
        streamHintsById.clear()
        wifiWaiters.clear()
        connectionWaiters.clear()
        unregisterNetworkMonitor()
        controlMutexes.clear()
        progressMutexes.clear()
        foregroundServiceRunning = false
        DownloadForegroundService.stop(appContext)
        scope.cancel()
    }

    private fun cleanupIdleMutexes() {
        if (controlMutexes.size <= 32 && progressMutexes.size <= 32) return
        val protectedIds = synchronized(jobLock) {
            buildSet(activeHandles.size + waitingQueue.size) {
                addAll(activeHandles.keys)
                waitingQueue.forEach { add(it.item.id) }
            }
        }
        controlMutexes.entries.removeIf { (id, mutex) ->
            id !in protectedIds && !mutex.isLocked
        }
        progressMutexes.entries.removeIf { (id, mutex) ->
            id !in protectedIds && !mutex.isLocked
        }
    }

    private fun syncForegroundDownloadService(latestItem: DownloadItem? = null) {
        if (isReleased.get()) {
            foregroundServiceRunning = false
            DownloadForegroundService.stop(appContext)
            return
        }
        val activeCount = synchronized(jobLock) {
            activeHandles.size + waitingQueue.size
        }
        if (activeCount > 0) {
            ensureNetworkMonitorRegistered()
            val wasRunning = foregroundServiceRunning
            foregroundServiceRunning = true
            DownloadForegroundService.syncState(
                context = appContext,
                activeDownloadCount = activeCount,
                currentFileName = latestItem?.fileName.orEmpty(),
                downloadedBytes = latestItem?.downloadedBytes ?: 0L,
                totalBytes = latestItem?.totalBytes ?: 0L
            )
            if (!wasRunning) {
                DownloadResumeWorker.schedule(appContext, wifiOnly = wifiOnlyDownloads, replace = false)
            }
        } else if (foregroundServiceRunning) {
            foregroundServiceRunning = false
            unregisterNetworkMonitor()
            DownloadForegroundService.stop(appContext)
            DownloadResumeWorker.cancel(appContext)
        } else {
            unregisterNetworkMonitor()
            DownloadResumeWorker.cancel(appContext)
        }
    }

    fun wakeOrResumeWaitingDownloads() {
        val waiters = wifiWaiters.toList()
        wifiWaiters.clear()
        waiters.forEach { waiter -> runCatching { waiter.invoke() } }
        val connWaiters = connectionWaiters.toList()
        connectionWaiters.clear()
        connWaiters.forEach { waiter -> runCatching { waiter.invoke() } }
        resumeTrackingIfNeeded()
    }

    private fun abortHandleAsync(handle: ActiveDownloadHandle) {
        handle.cancelledByControl.set(true)
        handle.cancelAllResources()
        runCatching { handle.job?.cancel() }
    }

    private suspend fun stopActiveHandle(
        id: String,
        awaitCompletionMs: Long = 500L,
        dispatchNext: Boolean = true
    ) {
        val handle: ActiveDownloadHandle?
        val removedFromQueue: Boolean
        val jobsToStart: List<Pair<ActiveDownloadHandle?, Job>>
        synchronized(jobLock) {
            removedFromQueue = waitingQueue.removeAll { it.item.id == id }
            handle = activeHandles.remove(id)
            if (handle != null) {
                handle.cancelledByControl.set(true)
            }
            jobsToStart = if (dispatchNext && handle != null) dispatchQueuedLocked() else emptyList()
        }
        val activeJob = handle?.job
        activeJob?.cancel()
        if (jobsToStart.isNotEmpty()) {
            startPreparedJobs(jobsToStart)
        } else if (handle != null || removedFromQueue) {
            syncForegroundDownloadService()
        }
        if (handle != null) {
            // Close sockets/streams asynchronously so pausing never stalls the next queued download
            // behind network teardown or activeJob.join() waits.
            scope.launch(Dispatchers.IO) {
                handle.cancelAllResources()
            }
            if (awaitCompletionMs > 0L && activeJob != null && currentCoroutineContext()[Job] !== activeJob) {
                withTimeoutOrNull(awaitCompletionMs) { activeJob.join() }
            }
        }
    }

    private fun isHandleStillValid(handle: ActiveDownloadHandle): Boolean {
        return !handle.cancelledByControl.get() && activeHandles[handle.id] === handle
    }

    private suspend inline fun runIfHandleActive(
        handle: ActiveDownloadHandle,
        crossinline block: suspend () -> Unit
    ): Boolean {
        if (!isHandleStillValid(handle)) return false
        return progressMutexFor(handle.id).withLock {
            if (!isHandleStillValid(handle)) return@withLock false
            block()
            true
        }
    }

    private fun resumeTrackingIfNeeded() {
        scope.launch {
            val active = runCatching { repository.getActiveOnce() }.getOrDefault(emptyList())
            for (item in active) {
                val alreadyManaged = synchronized(jobLock) {
                    item.id in userTouchedIds || activeHandles.containsKey(item.id)
                }
                if (alreadyManaged) continue

                if (item.url.startsWith("http://", ignoreCase = true) ||
                    item.url.startsWith("https://", ignoreCase = true)
                ) {
                    if (item.systemDownloadId > 0L) {
                        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                        runCatching { dm?.remove(item.systemDownloadId) }
                    }
                    if (!item.directoryType.isNullOrBlank() || !item.treeUri.isNullOrBlank()) {
                        destinationsById[item.id] = DownloadDestination(item.directoryType, item.treeUri)
                    }
                    enqueueOrStartHttpDownload(
                        item = item.copy(systemDownloadId = -1L, status = DownloadStatus.QUEUED, isDownloading = true),
                        userAgent = item.userAgent,
                        contentDisposition = null,
                        referer = item.referer,
                        onlyIfNotUserTouched = true
                    )
                } else {
                    val stillUnmanaged = synchronized(jobLock) {
                        item.id !in userTouchedIds &&
                            !activeHandles.containsKey(item.id) &&
                            waitingQueue.none { it.item.id == item.id }
                    }
                    if (!stillUnmanaged) continue
                    repository.updateProgress(
                        id = item.id,
                        downloadedBytes = item.downloadedBytes,
                        totalBytes = item.totalBytes,
                        speedBytesPerSec = 0L,
                        isDownloading = false,
                        status = DownloadStatus.FAILED,
                        localUri = item.localUri,
                        errorReason = "Download interrupted"
                    )
                }
            }
        }
    }

    suspend fun probeContentLength(
        url: String,
        userAgent: String = "",
        referer: String? = null
    ): Pair<Long, String?> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext -1L to null
        }
        runCatching {
            val cookies = runCatching { CookieManager.getInstance().getCookie(trimmed) }.getOrNull()
            val initialHost = runCatching { java.net.URI(trimmed).host.orEmpty() }.getOrDefault("")
            val redirectState = if (initialHost.isNotBlank()) {
                DownloadRedirectState(
                    initialHost = initialHost,
                    includeCookies = !cookies.isNullOrBlank(),
                    crossHostRedirectRefererMode = CrossHostRedirectRefererMode.KEEP,
                    allowRedirectCookies = true
                )
            } else null
            val headBuilder = Request.Builder()
                .url(trimmed)
                .head()
                .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })
                .header("Accept", "*/*")
            DownloadHttpCompat.applyAcceptLanguageAndClientHints(headBuilder, userAgent, includeClientHints = false)
            if (!referer.isNullOrBlank()) headBuilder.header("Referer", referer)
            if (!cookies.isNullOrBlank()) headBuilder.header("Cookie", cookies)
            if (redirectState != null) headBuilder.tag(DownloadRedirectState::class.java, redirectState)
            var skipRangeProbe = false
            val headResult = runCatching {
                com.example.proxy.ProxyManager.getOkHttpClient(httpClient, forDownloads = true)
                    .newCall(headBuilder.build()).execute().use { resp ->
                        if (resp.code == 403 || resp.code == 410 || DownloadHttpCompat.isRetryableHttpCode(resp.code)) {
                            // Do not double-hit rate-limited, WAF-protected, or single-use download links
                            skipRangeProbe = true
                            -1L to null
                        } else if (!resp.isSuccessful) {
                            -1L to null
                        } else {
                            val len = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                            val cd = resp.header("Content-Disposition")
                            len to cd
                        }
                    }
            }.getOrDefault(-1L to null)
            if (headResult.first > 0L || skipRangeProbe) return@withContext headResult

            val rangeBuilder = Request.Builder()
                .url(trimmed)
                .get()
                .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })
                .header("Accept", "*/*")
                .header("Range", "bytes=0-0")
                .header("Accept-Encoding", "identity")
            DownloadHttpCompat.applyAcceptLanguageAndClientHints(rangeBuilder, userAgent, includeClientHints = false)
            if (!referer.isNullOrBlank()) rangeBuilder.header("Referer", referer)
            if (!cookies.isNullOrBlank()) rangeBuilder.header("Cookie", cookies)
            if (redirectState != null) rangeBuilder.tag(DownloadRedirectState::class.java, redirectState)
            com.example.proxy.ProxyManager.getOkHttpClient(httpClient, forDownloads = true)
                .newCall(rangeBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) return@use headResult
                    val totalFromRange = parseContentRangeTotal(resp.header("Content-Range"))
                    val len = if (totalFromRange > 0L) {
                        totalFromRange
                    } else {
                        resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                    }
                    val cd = resp.header("Content-Disposition") ?: headResult.second
                    len to cd
                }
        }.getOrDefault(-1L to null)
    }

    suspend fun probeStreamQualities(
        url: String,
        userAgent: String = "",
        referer: String? = null,
        mimeType: String? = null
    ): List<StreamQualityOption> = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext emptyList()
        }
        when {
            DownloadMetadataUtils.isHlsStream(trimmed, mimeType) ->
                hlsDownloader.probeMasterQualities(trimmed, userAgent, referer)
            DownloadMetadataUtils.isDashStream(trimmed, mimeType) ->
                dashDownloader.probeDashQualities(trimmed, userAgent, referer)
            else -> {
                // Opaque stream URL (no .m3u8/.mpd extension or MIME hint): peek manifest with 403 fallback
                val cookies = runCatching { CookieManager.getInstance().getCookie(trimmed) }.getOrNull()
                val profiles = DownloadHttpCompat.buildStreamHeaderFallbackOrder(referer, !cookies.isNullOrBlank())
                val baseClient = com.example.proxy.ProxyManager.getOkHttpClient(httpClient, forDownloads = true)
                var idx = 0
                var transientRetries = 0
                val maxTransientRetries = 3
                while (idx < profiles.size) {
                    val profile = profiles[idx]
                    val reqBuilder = Request.Builder().url(trimmed).get()
                    DownloadHttpCompat.applyStreamHeaderProfile(reqBuilder, trimmed, userAgent, referer, cookies, profile)
                    val client = if (profile.forceHttp1) DownloadHttpCompat.http1ClientFor(baseClient) else baseClient
                    var jumpToHttp1 = false
                    var retryDelayMs: Long? = null
                    val probed = try {
                        client.newCall(reqBuilder.build()).execute().use { resp ->
                            if (resp.code == 403) return@use null to true
                            if (DownloadHttpCompat.isRetryableHttpCode(resp.code)) {
                                if (transientRetries < maxTransientRetries) {
                                    retryDelayMs = DownloadHttpCompat.parseRetryAfterMillis(
                                        resp.header("Retry-After"),
                                        maxMs = 2_000L
                                    ) ?: 400L
                                    if (resp.code == 502 || resp.code == 504 || resp.code in 520..526) {
                                        jumpToHttp1 = true
                                    }
                                    transientRetries++
                                    return@use null to true
                                }
                                return@use emptyList<StreamQualityOption>() to false
                            }
                            if (!resp.isSuccessful) return@use emptyList<StreamQualityOption>() to false
                            val ct = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US)
                            val finalUrl = resp.request.url.toString()
                            val bodyPrefix = resp.body?.source()?.let { src ->
                                src.request(262_144L)
                                src.buffer.clone().readUtf8()
                            }.orEmpty()
                            val isHls = DownloadMetadataUtils.isHlsMimeType(ct) ||
                                HlsToMp4Downloader.isManifestContent(bodyPrefix)
                            val isDash = !isHls && (DownloadMetadataUtils.isDashMimeType(ct) ||
                                DashToMp4Downloader.isDashManifestContent(bodyPrefix))
                            val options = when {
                                isHls -> hlsDownloader.probeMasterQualities(
                                    playlistUrl = finalUrl,
                                    userAgent = userAgent,
                                    referer = referer,
                                    initialManifestBody = bodyPrefix
                                )
                                isDash -> dashDownloader.probeDashQualities(
                                    mpdUrl = finalUrl,
                                    userAgent = userAgent,
                                    referer = referer,
                                    initialManifestBody = bodyPrefix
                                )
                                else -> emptyList()
                            }
                            options to false
                        }
                    } catch (t: Throwable) {
                        if (!profile.forceHttp1 && DownloadHttpCompat.shouldRetryWithHttp1OnFailure(t)) {
                            jumpToHttp1 = true
                            null to true
                        } else {
                            return@withContext emptyList()
                        }
                    }
                    if (probed.second) {
                        retryDelayMs?.let { delay(it) }
                        idx = if (jumpToHttp1) {
                            val http1Idx = profiles.indexOfFirst { it.forceHttp1 }
                            if (http1Idx >= 0 && http1Idx > idx) http1Idx else idx + 1
                        } else {
                            idx + 1
                        }
                        continue
                    }
                    return@withContext probed.first ?: emptyList()
                }
                emptyList()
            }
        }
    }

    suspend fun findExistingDownloadMatch(
        fileName: String,
        url: String,
        targetDirectoryType: String? = null,
        targetTreeUri: String? = null
    ): ExistingDownloadMatch? = withContext(Dispatchers.IO) {
        val cleanName = DownloadMetadataUtils.sanitizeDownloadFileName(fileName).trim()
        val cleanUrl = url.trim()
        if (cleanName.isBlank() && cleanUrl.isBlank()) return@withContext null

        val allItems = runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
        val completedItems = allItems.filter { it.isCompleted }
        val isHttpUrl = cleanUrl.startsWith("http://", ignoreCase = true) ||
            cleanUrl.startsWith("https://", ignoreCase = true)

        val matchedByName = if (cleanName.isNotBlank()) {
            completedItems.firstOrNull {
                it.fileName.equals(cleanName, ignoreCase = true) && doesDownloadItemFileExist(it)
            }
        } else null

        val matchedByUrl = if (matchedByName == null && isHttpUrl) {
            completedItems.firstOrNull {
                it.url.trim() == cleanUrl && doesDownloadItemFileExist(it)
            }
        } else null

        val resolvedDir = getDownloadsDirectoryForType(appContext, targetDirectoryType)
        val diskFile = if (cleanName.isNotBlank()) File(resolvedDir, cleanName) else null
        val diskExists = diskFile != null && diskFile.exists() && diskFile.isFile && diskFile.length() > 0L

        val safUri = if (!targetTreeUri.isNullOrBlank() && cleanName.isNotBlank()) {
            findSafDocumentByName(appContext, targetTreeUri, cleanName)
        } else null

        val existingItem = matchedByName ?: matchedByUrl
        if (existingItem == null && !diskExists && safUri == null) {
            return@withContext null
        }

        val itemExists = existingItem != null && doesDownloadItemFileExist(existingItem)
        val uriStr = existingItem?.localUri
            ?: diskFile?.takeIf { diskExists }?.let { Uri.fromFile(it).toString() }
            ?: safUri?.toString()
        val existingBytes = existingItem?.downloadedBytes?.takeIf { it > 0L }
            ?: existingItem?.totalBytes?.takeIf { it > 0L }
            ?: diskFile?.takeIf { diskExists }?.length()
            ?: safUri?.let { queryUriSize(appContext, it) }
            ?: 0L

        ExistingDownloadMatch(
            existingItem = existingItem,
            fileExistsOnDisk = diskExists || itemExists || safUri != null,
            existingUriString = uriStr,
            existingBytes = existingBytes
        )
    }

    private fun doesDownloadItemFileExist(item: DownloadItem): Boolean {
        val uriStr = item.localUri?.takeIf { it.isNotBlank() }
        if (uriStr != null) {
            val parsed = runCatching { Uri.parse(uriStr) }.getOrNull()
            when (parsed?.scheme) {
                "file" -> {
                    val f = parsed.path?.let(::File)
                    if (f != null && f.exists() && f.isFile && f.length() > 0L) return true
                }
                "content" -> {
                    val size = queryUriSize(appContext, parsed)
                    if (size > 0L) return true
                }
            }
        }
        val dir = getDownloadsDirectoryForType(appContext, item.directoryType)
        val fallback = File(dir, item.fileName)
        return fallback.exists() && fallback.isFile && fallback.length() > 0L
    }

    suspend fun enqueueWebDownload(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L,
        referer: String? = null,
        overrideFileName: String? = null,
        targetDirectoryType: String? = null,
        targetTreeUri: String? = null,
        selectedStreamOption: StreamQualityOption? = null,
        duplicateMode: DuplicateResolutionMode = DuplicateResolutionMode.KEEP_BOTH,
        streamHint: DownloadStreamHint = DownloadStreamHint.NORMAL
    ): DownloadItem {
        val trimmedUrl = url.trim()
        val isExplicitStreamMime = DownloadMetadataUtils.isHlsMimeType(mimeType) ||
            DownloadMetadataUtils.isDashMimeType(mimeType) ||
            DownloadMetadataUtils.isMpegTsMimeType(mimeType)
        val isStreamTarget = when (streamHint) {
            DownloadStreamHint.MEDIA_GRABBER_HLS,
            DownloadStreamHint.MEDIA_GRABBER_DASH,
            DownloadStreamHint.MEDIA_GRABBER_MPEG_TS -> true
            DownloadStreamHint.MEDIA_GRABBER_DIRECT -> isExplicitStreamMime && mediaGrabberEnabled
            DownloadStreamHint.NORMAL -> isExplicitStreamMime && allowStreamInterceptForNormalDownloads
        }
        val rawResolvedMime = resolveMimeType(trimmedUrl, mimeType)
        val initialMime = if (
            !isStreamTarget &&
            streamHint == DownloadStreamHint.NORMAL &&
            (DownloadMetadataUtils.isHlsMimeType(rawResolvedMime) ||
                DownloadMetadataUtils.isDashMimeType(rawResolvedMime) ||
                DownloadMetadataUtils.isMpegTsMimeType(rawResolvedMime))
        ) {
            mimeType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        } else {
            rawResolvedMime
        }
        val isAudioOnly = isStreamTarget && selectedStreamOption?.isAudioOnly == true
        val prefersWebmOutput = isStreamTarget && MediaRemuxPreflight.shouldUseWebmContainer(
            url = trimmedUrl,
            videoCodec = selectedStreamOption?.codecLabel.orEmpty(),
            audioCodec = selectedStreamOption?.selectedAudioOption?.codecLabel
                ?: selectedStreamOption?.audioLabel.orEmpty(),
            isAudioOnly = isAudioOnly
        )
        val resolvedMime = when {
            prefersWebmOutput && isAudioOnly -> "audio/webm"
            prefersWebmOutput -> "video/webm"
            isAudioOnly -> "audio/mp4"
            isStreamTarget -> "video/mp4"
            else -> initialMime
        }
        val sanitizedOverride = overrideFileName?.trim()?.takeIf { it.isNotBlank() }?.let(DownloadMetadataUtils::sanitizeDownloadFileName)
        val baseFileName = sanitizedOverride?.takeIf { it.isNotBlank() }
            ?: guessSafeFileName(trimmedUrl, contentDisposition, initialMime)
        val rawFileName = when {
            prefersWebmOutput -> {
                val baseNoExt = baseFileName.substringBeforeLast('.').ifBlank { baseFileName }
                "$baseNoExt.webm"
            }
            isAudioOnly -> DownloadMetadataUtils.ensureM4aFileName(baseFileName)
            isStreamTarget -> DownloadMetadataUtils.ensureMp4FileName(baseFileName)
            else -> baseFileName
        }
        val resolvedDir = getDownloadsDirectoryForType(appContext, targetDirectoryType)

        if (duplicateMode == DuplicateResolutionMode.OVERWRITE) {
            val allDb = runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
            val staleCompleted = allDb.filter {
                it.isCompleted && it.fileName.equals(rawFileName, ignoreCase = true)
            }
            staleCompleted.forEach { old ->
                cancelAllNotificationsForItem(old.id)
                destinationsById.remove(old.id)
                streamSelectionsById.remove(old.id)
                clearStreamHintFor(old.id)
                speedTracker.remove(old.id)
                deleteLocalFileIfOwned(old)
                repository.deleteById(old.id)
            }
            runCatching { File(resolvedDir, rawFileName).delete() }
            runCatching { partFileFor(resolvedDir, rawFileName).delete() }
            if (!targetTreeUri.isNullOrBlank()) {
                findSafDocumentByName(appContext, targetTreeUri, rawFileName)?.let { safUri ->
                    runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, safUri) }
                }
            }
        }

        val reservedNames = buildSet {
            runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
                .filter { !it.isCompleted }
                .forEach { add(it.fileName) }
            synchronized(jobLock) {
                waitingQueue.forEach { add(it.item.fileName) }
            }
        }
        val uniqueFileName = if (duplicateMode == DuplicateResolutionMode.OVERWRITE && rawFileName !in reservedNames) {
            rawFileName
        } else {
            deduplicateFileName(appContext, rawFileName, resolvedDir, reservedNames)
        }
        val ext = extractDownloadExtension(uniqueFileName)
        val id = UUID.randomUUID().toString()
        val expectedBytes = contentLength.coerceAtLeast(0L)

        destinationsById[id] = DownloadDestination(targetDirectoryType, targetTreeUri)
        if (selectedStreamOption != null) {
            streamSelectionsById[id] = selectedStreamOption
        }
        setStreamHintFor(id, streamHint)
        if (isStreamTarget && isExplicitStreamMime) {
            streamHintMimesById[id] = mimeType!!.substringBefore(';').trim()
        }
        synchronized(jobLock) {
            userTouchedIds.add(id)
        }

        if (trimmedUrl.startsWith("data:", ignoreCase = true)) {
            streamSelectionsById.remove(id)
            clearStreamHintFor(id)
            return handleDataUriDownload(
                id = id,
                fileName = uniqueFileName,
                dataUrl = trimmedUrl,
                mimeType = resolvedMime,
                extension = ext,
                targetDir = resolvedDir,
                targetDirectoryType = targetDirectoryType,
                targetTreeUri = targetTreeUri
            )
        }

        val initialItem = DownloadItem(
            id = id,
            fileName = uniqueFileName,
            url = trimmedUrl,
            totalBytes = expectedBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 0L,
            isDownloading = true,
            extension = ext,
            timestamp = System.currentTimeMillis(),
            systemDownloadId = -1L,
            localUri = null,
            mimeType = resolvedMime,
            status = DownloadStatus.QUEUED,
            errorReason = null,
            userAgent = userAgent,
            referer = referer,
            directoryType = targetDirectoryType,
            treeUri = targetTreeUri
        )

        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            destinationsById.remove(id)
            streamSelectionsById.remove(id)
            clearStreamHintFor(id)
            val failed = initialItem.copy(
                isDownloading = false,
                status = DownloadStatus.FAILED,
                errorReason = "Unsupported or invalid URL"
            )
            repository.upsert(failed)
            postCompletionNotification(failed)
            notifyUser("Download failed: ${failed.errorReason}")
            return failed
        }

        repository.upsert(initialItem)
        val startedImmediately = enqueueOrStartHttpDownload(initialItem, userAgent, contentDisposition, referer)
        postProgressNotification(initialItem)
        notifyUser(
            if (startedImmediately) "Downloading $uniqueFileName"
            else "Queued $uniqueFileName"
        )
        return initialItem
    }

    suspend fun enqueueLocalFileDownload(
        tempFile: File,
        fileName: String,
        mimeType: String? = null,
        sourceUrl: String = "",
        targetDirectoryType: String? = null,
        targetTreeUri: String? = null,
        duplicateMode: DuplicateResolutionMode = DuplicateResolutionMode.KEEP_BOTH
    ): DownloadItem = withContext(Dispatchers.IO) {
        val id = UUID.randomUUID().toString()
        val effectiveDirType = targetDirectoryType?.takeIf { it.isNotBlank() } ?: Environment.DIRECTORY_DOWNLOADS
        val resolvedDir = getDownloadsDirectoryForType(appContext, targetDirectoryType)
        val detectedMime = com.example.webview.BlobDownloadHelper.detectMimeTypeFromFile(tempFile)
        val (resolvedMime, refinedName) = com.example.webview.BlobDownloadHelper.resolveBlobMimeAndFileName(
            rawFileName = fileName,
            declaredMime = mimeType,
            detectedMagicMime = detectedMime
        )
        val safeUrl = sourceUrl.trim().take(512)
        try {
            if (!tempFile.exists() || !tempFile.isFile || tempFile.length() <= 0L) {
                val failed = DownloadItem(
                    id = id,
                    fileName = refinedName,
                    url = safeUrl,
                    totalBytes = 0L,
                    downloadedBytes = 0L,
                    speedBytesPerSec = 0L,
                    isDownloading = false,
                    extension = extractDownloadExtension(refinedName),
                    timestamp = System.currentTimeMillis(),
                    systemDownloadId = -1L,
                    mimeType = resolvedMime,
                    status = DownloadStatus.FAILED,
                    errorReason = "Downloaded file was empty",
                    directoryType = targetDirectoryType,
                    treeUri = targetTreeUri
                )
                repository.upsert(failed)
                postCompletionNotification(failed)
                notifyUser("Download failed: ${failed.errorReason}")
                return@withContext failed
            }

            if (duplicateMode == DuplicateResolutionMode.OVERWRITE) {
                val allDb = runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
                val staleCompleted = allDb.filter {
                    it.isCompleted && it.fileName.equals(refinedName, ignoreCase = true)
                }
                staleCompleted.forEach { old ->
                    cancelAllNotificationsForItem(old.id)
                    destinationsById.remove(old.id)
                    streamSelectionsById.remove(old.id)
                    clearStreamHintFor(old.id)
                    speedTracker.remove(old.id)
                    deleteLocalFileIfOwned(old)
                    repository.deleteById(old.id)
                }
                runCatching { File(resolvedDir, refinedName).delete() }
                runCatching { partFileFor(resolvedDir, refinedName).delete() }
                if (!targetTreeUri.isNullOrBlank()) {
                    findSafDocumentByName(appContext, targetTreeUri, refinedName)?.let { safUri ->
                        runCatching { DocumentsContract.deleteDocument(appContext.contentResolver, safUri) }
                    }
                }
            }

            val reservedNames = buildSet {
                runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
                    .filter { !it.isCompleted }
                    .forEach { add(it.fileName) }
                synchronized(jobLock) {
                    waitingQueue.forEach { add(it.item.fileName) }
                }
            }
            val uniqueFileName = if (duplicateMode == DuplicateResolutionMode.OVERWRITE && refinedName !in reservedNames) {
                refinedName
            } else {
                deduplicateFileName(appContext, refinedName, resolvedDir, reservedNames)
            }
            val ext = extractDownloadExtension(uniqueFileName)
            val fileSize = tempFile.length()
            resolvedDir.mkdirs()
            val targetFile = File(resolvedDir, uniqueFileName)

            val localUri = if (!targetTreeUri.isNullOrBlank()) {
                val created = writeFileToSafTree(appContext, targetTreeUri, uniqueFileName, resolvedMime, tempFile)
                if (created != null) {
                    created.toString()
                } else {
                    tempFile.copyTo(targetFile, overwrite = true)
                    Uri.fromFile(targetFile).toString()
                }
            } else {
                val mediaUri = writeFileToVisibleMediaStoreEntry(
                    appContext,
                    effectiveDirType,
                    uniqueFileName,
                    resolvedMime,
                    tempFile
                )
                if (mediaUri != null) {
                    mediaUri.toString()
                } else {
                    tempFile.copyTo(targetFile, overwrite = true)
                    Uri.fromFile(targetFile).toString()
                }
            }

            val completed = DownloadItem(
                id = id,
                fileName = uniqueFileName,
                url = safeUrl,
                totalBytes = fileSize,
                downloadedBytes = fileSize,
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = ext,
                timestamp = System.currentTimeMillis(),
                systemDownloadId = -1L,
                localUri = localUri,
                mimeType = resolvedMime,
                status = DownloadStatus.COMPLETED,
                directoryType = targetDirectoryType,
                treeUri = targetTreeUri
            )
            repository.upsert(completed)
            postCompletionNotification(completed)
            notifyUser("Downloaded $uniqueFileName")
            completed
        } catch (err: Throwable) {
            val failed = DownloadItem(
                id = id,
                fileName = refinedName,
                url = safeUrl,
                totalBytes = 0L,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = extractDownloadExtension(refinedName),
                timestamp = System.currentTimeMillis(),
                systemDownloadId = -1L,
                mimeType = resolvedMime,
                status = DownloadStatus.FAILED,
                errorReason = err.message ?: "Failed to save file",
                directoryType = targetDirectoryType,
                treeUri = targetTreeUri
            )
            repository.upsert(failed)
            postCompletionNotification(failed)
            notifyUser("Download failed: ${failed.errorReason}")
            failed
        } finally {
            com.example.webview.BlobDownloadHelper.safeDeleteTempFile(appContext.cacheDir, tempFile.absolutePath)
        }
    }

    private fun hasAvailableSlotLocked(): Boolean {
        val limit = maxConcurrentDownloads
        return limit <= UNLIMITED_CONCURRENT_DOWNLOADS || activeHandles.size < limit
    }

    private fun enqueueOrStartHttpDownload(
        item: DownloadItem,
        userAgent: String,
        contentDisposition: String?,
        referer: String?,
        onlyIfNotUserTouched: Boolean = false
    ): Boolean {
        var jobsToStart: List<Pair<ActiveDownloadHandle?, Job>> = emptyList()
        var started = false
        synchronized(jobLock) {
            if (onlyIfNotUserTouched) {
                if (item.id in userTouchedIds ||
                    activeHandles.containsKey(item.id) ||
                    waitingQueue.any { it.item.id == item.id }
                ) {
                    return false
                }
            } else {
                userTouchedIds.add(item.id)
            }
            waitingQueue.removeAll { it.item.id == item.id }
            waitingQueue.addLast(
                QueuedDownloadRequest(
                    item = item,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    referer = referer,
                    onlyIfNotUserTouched = onlyIfNotUserTouched
                )
            )
            jobsToStart = dispatchQueuedLocked()
            started = activeHandles.containsKey(item.id)
        }
        startPreparedJobs(jobsToStart)
        return started
    }

    private fun dispatchQueuedLocked(): List<Pair<ActiveDownloadHandle?, Job>> {
        if (waitingQueue.isEmpty() || !hasAvailableSlotLocked()) return emptyList()
        val toStart = mutableListOf<Pair<ActiveDownloadHandle?, Job>>()
        while (waitingQueue.isNotEmpty() && hasAvailableSlotLocked()) {
            val req = waitingQueue.removeFirst()
            if (req.onlyIfNotUserTouched &&
                (req.item.id in userTouchedIds || activeHandles.containsKey(req.item.id))
            ) {
                continue
            }
            val newHandle = ActiveDownloadHandle(id = req.item.id)
            val handleToAbort = activeHandles.put(req.item.id, newHandle)
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    executeHttpDownload(newHandle, req.item, req.userAgent, req.contentDisposition, req.referer)
                } finally {
                    onDownloadSlotReleased(req.item.id, newHandle)
                }
            }
            newHandle.job = job
            toStart += handleToAbort to job
        }
        return toStart
    }

    private fun startPreparedJobs(jobsToStart: List<Pair<ActiveDownloadHandle?, Job>>) {
        jobsToStart.forEach { (oldHandle, job) ->
            oldHandle?.let { abortHandleAsync(it) }
            job.start()
        }
        syncForegroundDownloadService()
    }

    private fun onDownloadSlotReleased(id: String, handle: ActiveDownloadHandle) {
        val jobsToStart = synchronized(jobLock) {
            if (!activeHandles.remove(id, handle)) return
            dispatchQueuedLocked()
        }
        startPreparedJobs(jobsToStart)
    }

    private fun resolveDestination(id: String, item: DownloadItem? = null): DownloadDestination {
        destinationsById[id]?.let { return it }
        if (item != null && (!item.directoryType.isNullOrBlank() || !item.treeUri.isNullOrBlank())) {
            return DownloadDestination(directoryType = item.directoryType, treeUri = item.treeUri)
        }
        val (dirType, treeUri) = BrowserPreferencesStore.loadDownloadDestination(appContext)
        return DownloadDestination(directoryType = dirType, treeUri = treeUri)
    }

    private fun prepareDirectDestination(
        currentItem: DownloadItem,
        destination: DownloadDestination,
        downloadsDir: File,
        fileName: String,
        mimeType: String
    ): DirectDestination {
        val existingUriStr = currentItem.localUri?.takeIf { it.isNotBlank() }
        if (existingUriStr != null) {
            val parsed = runCatching { Uri.parse(existingUriStr) }.getOrNull()
            if (parsed?.scheme == "content") {
                val writable = runCatching {
                    appContext.contentResolver.openFileDescriptor(parsed, "rw")?.use { true }
                        ?: appContext.contentResolver.openOutputStream(parsed, "wa")?.use { true }
                        ?: false
                }.getOrDefault(false)
                if (writable) {
                    val actualName = queryUriDisplayName(appContext, parsed) ?: fileName
                    return DirectDestination(parsed, existingUriStr, null, actualName)
                }
            } else if (parsed?.scheme == "file" && !parsed.path.isNullOrBlank()) {
                val f = File(parsed.path!!)
                f.parentFile?.mkdirs()
                return DirectDestination(null, existingUriStr, f, f.name)
            }
        }

        val safTreeUri = destination.treeUri?.takeIf { it.isNotBlank() }
        val createdContentUri = if (safTreeUri != null) {
            createSafDocument(appContext, safTreeUri, fileName, mimeType)
        } else {
            val effectiveDirType = destination.directoryType?.takeIf { it.isNotBlank() }
                ?: Environment.DIRECTORY_DOWNLOADS
            createVisibleMediaStoreEntry(appContext, effectiveDirType, fileName, mimeType)
        }
        if (createdContentUri != null) {
            val actualName = queryUriDisplayName(appContext, createdContentUri) ?: fileName
            return DirectDestination(createdContentUri, createdContentUri.toString(), null, actualName)
        }

        downloadsDir.mkdirs()
        val directFile = File(downloadsDir, fileName)
        return DirectDestination(null, Uri.fromFile(directFile).toString(), directFile, fileName)
    }

    private fun openMultiThreadChannel(dest: DirectDestination): MultiThreadChannelSession? {
        return runCatching {
            if (dest.uri != null) {
                val pfd = appContext.contentResolver.openFileDescriptor(dest.uri, "rw") ?: return@runCatching null
                val fos = FileOutputStream(pfd.fileDescriptor)
                val channel = fos.channel
                try {
                    channel.write(ByteBuffer.allocate(0), 0L)
                } catch (t: Throwable) {
                    runCatching { fos.close() }
                    runCatching { pfd.close() }
                    throw t
                }
                MultiThreadChannelSession(channel, listOf(fos, pfd))
            } else {
                val file = dest.fallbackFile ?: return@runCatching null
                file.parentFile?.mkdirs()
                val raf = RandomAccessFile(file, "rw")
                MultiThreadChannelSession(raf.channel, listOf(raf))
            }
        }.getOrNull()
    }

    private fun openDirectOutputSink(dest: DirectDestination, resumeAtBytes: Long): DirectOutputSink {
        if (dest.uri != null) {
            val rwPfd = runCatching { appContext.contentResolver.openFileDescriptor(dest.uri, "rw") }.getOrNull()
            if (rwPfd != null) {
                val fos = FileOutputStream(rwPfd.fileDescriptor)
                val channel = fos.channel
                if (resumeAtBytes > 0L) {
                    channel.position(resumeAtBytes)
                } else {
                    channel.truncate(0L)
                    channel.position(0L)
                }
                val bos = java.io.BufferedOutputStream(fos, DIRECT_WRITE_BUFFER_BYTES)
                return DirectOutputSink(
                    writeBlock = { buf, len -> bos.write(buf, 0, len) },
                    flushBlock = { bos.flush() },
                    closeables = listOf(bos, fos, rwPfd)
                )
            }
            val mode = if (resumeAtBytes > 0L) "wa" else "w"
            val os = appContext.contentResolver.openOutputStream(dest.uri, mode)
                ?: throw IOException("Unable to open destination file stream")
            val bos = java.io.BufferedOutputStream(os, DIRECT_WRITE_BUFFER_BYTES)
            return DirectOutputSink(
                writeBlock = { buf, len -> bos.write(buf, 0, len) },
                flushBlock = { bos.flush() },
                closeables = listOf(bos, os)
            )
        }
        val targetFile = dest.fallbackFile ?: throw IOException("Missing destination file")
        targetFile.parentFile?.mkdirs()
        if (resumeAtBytes > 0L) {
            val raf = RandomAccessFile(targetFile, "rw")
            raf.seek(resumeAtBytes)
            return DirectOutputSink(
                writeBlock = { buf, len -> raf.write(buf, 0, len) },
                flushBlock = { /* Avoid mid-download fsync thrashing; sync once on close. */ },
                closeables = listOf(raf),
                onCloseSync = { runCatching { raf.fd.sync() } }
            )
        }
        val fos = FileOutputStream(targetFile, false)
        val bos = java.io.BufferedOutputStream(fos, DIRECT_WRITE_BUFFER_BYTES)
        return DirectOutputSink(
            writeBlock = { buf, len -> bos.write(buf, 0, len) },
            flushBlock = { bos.flush() },
            closeables = listOf(bos, fos)
        )
    }

    private suspend fun pauseAndWaitForConnection(
        handle: ActiveDownloadHandle,
        currentItem: DownloadItem,
        downloadsDir: File,
        existingBytesFallback: Long = currentItem.downloadedBytes
    ): DownloadItem? {
        handle.cancelAllResources()
        if (!isHandleStillValid(handle)) return null
        val diskBytes = downloadedBytesOnTarget(appContext, currentItem, downloadsDir)
            .coerceAtLeast(maxOf(currentItem.downloadedBytes, existingBytesFallback))
        val paused = currentItem.copy(
            downloadedBytes = diskBytes,
            isDownloading = true,
            status = DownloadStatus.PAUSED,
            speedBytesPerSec = 0L,
            errorReason = CONNECTION_WAIT_REASON
        )
        if (!runIfHandleActive(handle) {
                repository.upsert(paused)
                postProgressNotification(paused)
            }
        ) return null
        DownloadResumeWorker.schedule(appContext, wifiOnly = wifiOnlyDownloads)
        awaitNetworkConnected(
            context = appContext,
            isStillActive = { isHandleStillValid(handle) },
            onRegisterWaiter = { connectionWaiters.add(it) },
            onUnregisterWaiter = { connectionWaiters.remove(it) }
        )
        return if (isHandleStillValid(handle)) paused else null
    }

    private suspend fun executeHttpDownload(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        userAgent: String,
        contentDisposition: String?,
        referer: String?
    ) {
        var currentItem = initialItem
        val destination = resolveDestination(currentItem.id, currentItem)
        val downloadsDir = getDownloadsDirectoryForType(appContext, destination.directoryType)

        while (true) {
            if (!isNetworkConnected(appContext)) {
                currentCoroutineContext().ensureActive()
                currentItem = pauseAndWaitForConnection(handle, currentItem, downloadsDir) ?: return
                continue
            }
            if (shouldWaitForWifi(currentItem.id) && !isUnmeteredWifiConnected(appContext)) {
                currentCoroutineContext().ensureActive()
                if (!isHandleStillValid(handle)) return
                val waiting = currentItem.copy(
                    isDownloading = true,
                    status = DownloadStatus.QUEUED,
                    speedBytesPerSec = 0L,
                    errorReason = WAIT_FOR_WIFI_REASON
                )
                currentItem = waiting
                if (!runIfHandleActive(handle) {
                        repository.upsert(waiting)
                        postProgressNotification(waiting)
                    }
                ) return
                DownloadResumeWorker.schedule(appContext, wifiOnly = true)
                awaitUnmeteredWifiConnected(
                    context = appContext,
                    isWifiOnlyStillEnabled = { shouldWaitForWifi(currentItem.id) && isHandleStillValid(handle) },
                    onRegisterWaiter = { wifiWaiters.add(it) },
                    onUnregisterWaiter = { wifiWaiters.remove(it) }
                )
            }

            if (!isHandleStillValid(handle)) return
            if (currentItem.errorReason == "Waiting for Wi-Fi" || currentItem.errorReason == CONNECTION_WAIT_REASON) {
                currentItem = currentItem.copy(errorReason = null)
                if (!runIfHandleActive(handle) { repository.upsert(currentItem) }) return
            }

            val streamHint = streamHintsById[currentItem.id] ?: DownloadStreamHint.NORMAL
            val allowNormalIntercept = streamHint == DownloadStreamHint.NORMAL && allowStreamInterceptForNormalDownloads
            val streamHintMime = if (streamHint.isFromMediaGrabber || allowNormalIntercept) {
                streamHintMimesById[currentItem.id]
                    ?: currentItem.mimeType.takeIf {
                        DownloadMetadataUtils.isHlsMimeType(it) ||
                            DownloadMetadataUtils.isDashMimeType(it) ||
                            DownloadMetadataUtils.isMpegTsMimeType(it)
                    }
            } else null
            val preHls = streamHint == DownloadStreamHint.MEDIA_GRABBER_HLS ||
                ((streamHint.isFromMediaGrabber || allowNormalIntercept) && DownloadMetadataUtils.isHlsMimeType(streamHintMime))
            val preDash = !preHls && (
                streamHint == DownloadStreamHint.MEDIA_GRABBER_DASH ||
                    ((streamHint.isFromMediaGrabber || allowNormalIntercept) && DownloadMetadataUtils.isDashMimeType(streamHintMime))
                )
            val preMpegTs = !preHls && !preDash && (
                streamHint == DownloadStreamHint.MEDIA_GRABBER_MPEG_TS ||
                    ((streamHint.isFromMediaGrabber || allowNormalIntercept) && DownloadMetadataUtils.isMpegTsMimeType(streamHintMime))
                )

            if (preHls || preDash || preMpegTs) {
                try {
                    when {
                        preHls -> executeHlsToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            playlistUrlOverride = currentItem.url,
                            initialManifestBody = null
                        )
                        preDash -> executeDashToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            mpdUrlOverride = currentItem.url,
                            initialManifestBody = null
                        )
                        else -> executeMpegTsToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            streamUrlOverride = currentItem.url
                        )
                    }
                    return
                } catch (_: PauseForConnectionException) {
                    currentItem = pauseAndWaitForConnection(handle, currentItem, downloadsDir) ?: return
                    continue
                } catch (_: PauseForWifiException) {
                    handle.cancelAllResources()
                    if (!isHandleStillValid(handle)) return
                    currentItem = currentItem.copy(
                        isDownloading = true,
                        status = DownloadStatus.QUEUED,
                        speedBytesPerSec = 0L,
                        errorReason = "Waiting for Wi-Fi"
                    )
                    if (!runIfHandleActive(handle) {
                            repository.upsert(currentItem)
                            postProgressNotification(currentItem)
                        }
                    ) return
                    DownloadResumeWorker.schedule(appContext, wifiOnly = true)
                    awaitUnmeteredWifiConnected(
                        context = appContext,
                        isWifiOnlyStillEnabled = { shouldWaitForWifi(currentItem.id) && isHandleStillValid(handle) },
                        onRegisterWaiter = { wifiWaiters.add(it) },
                        onUnregisterWaiter = { wifiWaiters.remove(it) }
                    )
                    if (!isHandleStillValid(handle)) return
                    continue
                } catch (ce: CancellationException) {
                    debugStage = "cancelled:stream:${ce.message}"
                    throw ce
                } catch (t: Throwable) {
                    if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) return
                    if (!isNetworkConnected(appContext)) {
                        currentItem = pauseAndWaitForConnection(handle, currentItem, downloadsDir) ?: return
                        continue
                    }
                    val err = (t as? Exception) ?: IOException(t.message ?: "Stream conversion failed", t)
                    markFailedIfActive(
                        handle,
                        currentItem,
                        currentItem.downloadedBytes,
                        friendlyNetworkError(err)
                    )
                    return
                } finally {
                    handle.cancelAllResources()
                }
            }

            var existingBytes = downloadedBytesOnTarget(appContext, currentItem, downloadsDir)
            val targetThreads = if (multiThreadEnabled) {
                sanitizeMultiThreadCount(multiThreadCount)
            } else {
                MIN_MULTI_THREAD_COUNT
            }
            var existingMeta = readMultiThreadMetadata(multiThreadStateFileFor(appContext, currentItem.id))
            if (existingMeta != null && !multiThreadEnabled) {
                cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, currentItem.fileName)
                existingMeta = null
            }

            var response: Response? = null
            try {
                if (!isHandleStillValid(handle)) return
            var resolvedFileName = currentItem.fileName
            var resolvedExt = currentItem.extension
            var finalMime = currentItem.mimeType
            var resolvedTotalBytes = currentItem.totalBytes
            var downloaded = existingBytes

            if (existingMeta != null && existingMeta.totalBytes > 0L && existingMeta.segments.isNotEmpty()) {
                resolvedTotalBytes = existingMeta.totalBytes
                val directDest = prepareDirectDestination(
                    currentItem = currentItem.copy(localUri = existingMeta.targetLocalUri ?: currentItem.localUri),
                    destination = destination,
                    downloadsDir = downloadsDir,
                    fileName = resolvedFileName,
                    mimeType = finalMime
                )
                resolvedFileName = directDest.resolvedName
                resolvedExt = resolvedFileName.substringAfterLast('.', resolvedExt).lowercase(Locale.US)
                val resumedBytes = existingMeta.progress.sum().coerceAtMost(resolvedTotalBytes)
                val actualOnDisk = queryDirectDestinationSize(appContext, directDest)
                if (resumedBytes > 0L && actualOnDisk <= 0L) {
                    // Partial file was deleted or truncated externally; discard stale metadata and restart cleanly
                    cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, resolvedFileName)
                    existingMeta = null
                    existingBytes = 0L
                } else {
                    val remainingNeeded = (resolvedTotalBytes - resumedBytes).coerceAtLeast(0L)
                    if (remainingNeeded > 0L && !hasEnoughStorageSpace(downloadsDir, remainingNeeded)) {
                        markFailedIfActive(handle, currentItem, resumedBytes, "Insufficient storage space")
                        return
                    }
                    currentItem = currentItem.copy(
                        fileName = resolvedFileName,
                        extension = resolvedExt,
                        totalBytes = resolvedTotalBytes,
                        downloadedBytes = resumedBytes,
                        localUri = directDest.localUriString,
                        isDownloading = true,
                        status = DownloadStatus.RUNNING,
                        errorReason = null,
                        etag = existingMeta.etag ?: currentItem.etag,
                        lastModified = existingMeta.lastModified ?: currentItem.lastModified
                    )
                    if (!runIfHandleActive(handle) {
                            repository.upsert(currentItem)
                            postProgressNotification(currentItem)
                        }
                    ) return

                    val channelSession = openMultiThreadChannel(directDest)
                    val completedMulti = if (channelSession != null) {
                        channelSession.use { session ->
                            val ok = executeMultiThreadSegments(
                                handle = handle,
                                item = currentItem,
                                downloadUrl = currentItem.url,
                                userAgent = userAgent,
                                referer = referer,
                                directDest = directDest,
                                channel = session.channel,
                                totalBytes = resolvedTotalBytes,
                                segments = existingMeta!!.segments,
                                initialSegmentProgress = existingMeta!!.progress
                            )
                            if (!ok && isHandleStillValid(handle)) {
                                runCatching { session.channel.truncate(0L) }
                            }
                            ok
                        }
                    } else {
                        false
                    }
                    if (!isHandleStillValid(handle)) return
                    if (completedMulti) {
                        cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, resolvedFileName)
                        finalizeDirectDownload(
                            handle = handle,
                            currentItem = currentItem,
                            directDest = directDest,
                            resolvedExt = resolvedExt,
                            finalMime = finalMime,
                            resolvedTotalBytes = resolvedTotalBytes,
                            downloaded = resolvedTotalBytes
                        )
                        return
                    } else {
                        cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, resolvedFileName)
                        existingBytes = 0L
                    }
                }
            }

            var winningHeaderProfile = DownloadHeaderProfile(
                includeReferer = !referer.isNullOrBlank(),
                includeOrigin = false,
                includeCookies = true,
                useBrowserNavigationHeaders = false
            )
            var preferHttp1OnFallback = false
            var probeBackoffMs = 0L
            if (existingBytes == 0L && targetThreads > 1) {
                debugStage = "multiThreadProbe"
                val (probeResp, probeProfile) = openHttpCallWith403Fallback(
                    handle = handle,
                    url = currentItem.url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = 0L,
                    rangeEnd = 0L,
                    stopAfterFirst403 = true
                )
                winningHeaderProfile = probeProfile
                response = probeResp
                handle.registerResponse(probeResp)
                if (!isHandleStillValid(handle)) return

                val probeMimeHeader = probeResp.header("Content-Type")?.substringBefore(';')?.trim()
                val probeDisposition = probeResp.header("Content-Disposition") ?: contentDisposition
                val probeEffectiveUrl = probeResp.request.url.toString()
                val probeDefiniteNonStream = DownloadMetadataUtils.isDefiniteNonStreamFile(
                    probeMimeHeader,
                    currentItem.fileName,
                    probeDisposition
                )
                val allowProbeStreamIntercept = streamHint.isFromMediaGrabber || allowStreamInterceptForNormalDownloads
                val probeIsHls = allowProbeStreamIntercept && DownloadMetadataUtils.isHlsMimeType(probeMimeHeader)
                val probeIsDash = !probeIsHls && allowProbeStreamIntercept && DownloadMetadataUtils.isDashMimeType(probeMimeHeader)
                val probeIsMpegTs = !probeIsHls && !probeIsDash && (
                    streamHint == DownloadStreamHint.MEDIA_GRABBER_MPEG_TS ||
                        (streamHint.isFromMediaGrabber && !probeDefiniteNonStream && DownloadMetadataUtils.isMpegTsMimeType(probeMimeHeader))
                    )
                if (probeIsHls || probeIsDash || probeIsMpegTs) {
                    probeResp.close()
                    handle.unregisterResponse(probeResp)
                    response = null
                    when {
                        probeIsHls -> executeHlsToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            playlistUrlOverride = probeEffectiveUrl,
                            initialManifestBody = null
                        )
                        probeIsDash -> executeDashToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            mpdUrlOverride = probeEffectiveUrl,
                            initialManifestBody = null
                        )
                        else -> executeMpegTsToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            streamUrlOverride = probeEffectiveUrl
                        )
                    }
                    return
                }

                if (probeResp.code == 206) {
                    val contentRangeHeader = probeResp.header("Content-Range")
                    val totalFromRange = parseContentRangeTotal(contentRangeHeader)
                    val rangeWindowEnd = parseContentRangeEnd(contentRangeHeader)
                    val acceptRanges = probeResp.header("Accept-Ranges")
                    val contentEncoding = probeResp.header("Content-Encoding")
                    val supportsMulti = totalFromRange >= MULTI_THREAD_MIN_SIZE_BYTES &&
                        !acceptRanges.equals("none", ignoreCase = true) &&
                        !contentEncoding.equals("gzip", ignoreCase = true)

                    val respDisposition = probeResp.header("Content-Disposition") ?: contentDisposition
                    val probeEtag = probeResp.header("ETag")?.trim()?.takeIf { it.isNotBlank() }
                    val probeLastMod = probeResp.header("Last-Modified")?.trim()?.takeIf { it.isNotBlank() }
                    finalMime = resolveMimeType(currentItem.fileName, probeMimeHeader ?: currentItem.mimeType)

                    if (supportsMulti) {
                        if (!hasEnoughStorageSpace(downloadsDir, totalFromRange)) {
                            probeResp.close()
                            handle.unregisterResponse(probeResp)
                            response = null
                            markFailedIfActive(handle, currentItem, 0L, "Insufficient storage space")
                            return
                        }
                        val effectiveUrl = probeEffectiveUrl
                        val probeFirstByte: ByteArray? = runCatching {
                            if (rangeWindowEnd == 0L) {
                                val buf = ByteArray(1)
                                val r = probeResp.body?.byteStream()?.read(buf) ?: -1
                                if (r == 1) buf else null
                            } else {
                                null
                            }
                        }.getOrNull()
                        probeResp.close()
                        handle.unregisterResponse(probeResp)
                        response = null

                        if (resolvedFileName.startsWith("download_") || resolvedFileName.endsWith(".bin")) {
                            val refinedRaw = guessSafeFileName(effectiveUrl, respDisposition, finalMime)
                            if (refinedRaw.isNotBlank() && !refinedRaw.endsWith(".bin")) {
                                val uniqueRefined = deduplicateFileName(appContext, refinedRaw, downloadsDir)
                                if (uniqueRefined != resolvedFileName) {
                                    resolvedFileName = uniqueRefined
                                    resolvedExt = uniqueRefined.substringAfterLast('.', "").lowercase(Locale.US)
                                }
                            }
                        }

                        val directDest = prepareDirectDestination(
                            currentItem = currentItem,
                            destination = destination,
                            downloadsDir = downloadsDir,
                            fileName = resolvedFileName,
                            mimeType = finalMime
                        )
                        resolvedFileName = directDest.resolvedName
                        resolvedExt = resolvedFileName.substringAfterLast('.', resolvedExt).lowercase(Locale.US)

                        val channelSession = openMultiThreadChannel(directDest)
                        if (channelSession != null) {
                            val segments = buildSegments(totalFromRange, targetThreads)
                            val initProgress = LongArray(segments.size)
                            if (probeFirstByte != null && probeFirstByte.isNotEmpty()) {
                                writeBufferAtOffset(channelSession.channel, probeFirstByte, probeFirstByte.size, 0L)
                                initProgress[0] = probeFirstByte.size.toLong()
                            }
                            writeMultiThreadMetadata(
                                multiThreadStateFileFor(appContext, currentItem.id),
                                MultiThreadMeta(
                                    totalBytes = totalFromRange,
                                    segments = segments,
                                    targetLocalUri = directDest.localUriString,
                                    progress = initProgress.toList(),
                                    etag = probeEtag,
                                    lastModified = probeLastMod
                                )
                            )

                            resolvedTotalBytes = totalFromRange
                            val initialDownloaded = probeFirstByte?.size?.toLong() ?: 0L
                            currentItem = currentItem.copy(
                                fileName = resolvedFileName,
                                extension = resolvedExt,
                                mimeType = finalMime,
                                totalBytes = resolvedTotalBytes,
                                downloadedBytes = initialDownloaded,
                                localUri = directDest.localUriString,
                                isDownloading = true,
                                status = DownloadStatus.RUNNING,
                                errorReason = null,
                                etag = probeEtag ?: currentItem.etag,
                                lastModified = probeLastMod ?: currentItem.lastModified
                            )
                            if (!runIfHandleActive(handle) {
                                    repository.upsert(currentItem)
                                    postProgressNotification(currentItem)
                                }
                            ) {
                                channelSession.close()
                                return
                            }

                            val gatewayFallbackSignal = AtomicBoolean(false)
                            val segmentAuthOrRateLimitSignal = AtomicBoolean(false)
                            val multiSucceeded = channelSession.use { session ->
                                val ok = executeMultiThreadSegments(
                                    handle = handle,
                                    item = currentItem,
                                    downloadUrl = effectiveUrl,
                                    userAgent = userAgent,
                                    referer = referer,
                                    directDest = directDest,
                                    channel = session.channel,
                                    totalBytes = resolvedTotalBytes,
                                    segments = segments,
                                    initialSegmentProgress = initProgress.toList(),
                                    headerProfile = winningHeaderProfile,
                                    gatewayFallbackSignal = gatewayFallbackSignal,
                                    authOrRateLimitSignal = segmentAuthOrRateLimitSignal
                                )
                                if (!ok && isHandleStillValid(handle)) {
                                    runCatching { session.channel.truncate(0L) }
                                }
                                ok
                            }
                            if (!isHandleStillValid(handle)) return
                            if (multiSucceeded) {
                                cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, resolvedFileName)
                                finalizeDirectDownload(
                                    handle = handle,
                                    currentItem = currentItem,
                                    directDest = directDest,
                                    resolvedExt = resolvedExt,
                                    finalMime = finalMime,
                                    resolvedTotalBytes = resolvedTotalBytes,
                                    downloaded = resolvedTotalBytes
                                )
                                return
                            } else {
                                if (gatewayFallbackSignal.get()) {
                                    preferHttp1OnFallback = true
                                    probeBackoffMs = maxOf(probeBackoffMs, 400L)
                                }
                                if (segmentAuthOrRateLimitSignal.get()) {
                                    probeBackoffMs = maxOf(probeBackoffMs, 500L)
                                }
                                cleanupMultiThreadTempFiles(appContext, currentItem.id, downloadsDir, resolvedFileName)
                                existingBytes = 0L
                                currentItem = currentItem.copy(localUri = directDest.localUriString)
                            }
                        } else {
                            currentItem = currentItem.copy(localUri = directDest.localUriString)
                        }
                    } else if (totalFromRange in 1L until MULTI_THREAD_MIN_SIZE_BYTES &&
                        rangeWindowEnd in 0L until totalFromRange
                    ) {
                        // Small range-capable file (< threshold): close 1-byte probe and download cleanly in 1 thread
                        probeResp.close()
                        handle.unregisterResponse(probeResp)
                        response = null
                    } else if (probeResp.isSuccessful && rangeWindowEnd > 0L) {
                        // Server ignored end=0 and streamed full content -> stream this response single-threaded
                    } else {
                        probeResp.close()
                        handle.unregisterResponse(probeResp)
                        response = null
                    }
                } else if (probeResp.code in listOf(403, 405, 416, 501, 400) ||
                    DownloadHttpCompat.isRetryableHttpCode(probeResp.code)
                ) {
                    // Server rejected Range probe or hit a gateway error (e.g. 403/502 on Range: bytes=0-0); retry plain GET without Range
                    if (probeResp.code == 502 || probeResp.code == 504 || probeResp.code in 520..526) {
                        preferHttp1OnFallback = true
                    }
                    if (DownloadHttpCompat.isRetryableHttpCode(probeResp.code)) {
                        probeBackoffMs = DownloadHttpCompat.parseRetryAfterMillis(probeResp.header("Retry-After")) ?: 350L
                    }
                    probeResp.close()
                    handle.unregisterResponse(probeResp)
                    response = null
                }
                // Note: if probeResp.code == 200 (server ignores Range), we reuse probeResp directly below!
            }

            if (response == null) {
                debugStage = "openHttpCall"
                if (probeBackoffMs > 0L) {
                    delay(probeBackoffMs)
                    if (!isHandleStillValid(handle)) return
                }
                val resumeValidator = if (existingBytes > 0L) {
                    currentItem.etag ?: currentItem.lastModified
                } else null
                val (getResp, getProfile) = openHttpCallWith403Fallback(
                    handle = handle,
                    url = currentItem.url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = existingBytes,
                    ifRange = resumeValidator,
                    initialForceHttp1 = preferHttp1OnFallback,
                    initialForceNewConnection = preferHttp1OnFallback
                )
                winningHeaderProfile = getProfile
                response = getResp
                handle.registerResponse(response)
            }
            if (!isHandleStillValid(handle)) return
            debugStage = "gotResponse:${response.code}"
            var alreadyCompleteOnDisk = false
            if (response.code == 416 && existingBytes > 0L) {
                response.close()
                handle.unregisterResponse(response)
                response = null
                if (currentItem.totalBytes > 0L && existingBytes == currentItem.totalBytes &&
                    downloadedBytesOnTarget(appContext, currentItem, downloadsDir) == currentItem.totalBytes
                ) {
                    alreadyCompleteOnDisk = true
                } else {
                    existingBytes = 0L
                    val (retryResp, retryProfile) = openHttpCallWith403Fallback(
                        handle = handle,
                        url = currentItem.url,
                        userAgent = userAgent,
                        referer = referer,
                        rangeStart = 0L
                    )
                    winningHeaderProfile = retryProfile
                    response = retryResp
                    handle.registerResponse(response)
                    if (!isHandleStillValid(handle)) return
                }
            }

            if (!alreadyCompleteOnDisk) {
                val activeResp = response!!
                if (!activeResp.isSuccessful && activeResp.code != 206) {
                    val isExpiredAuthCode = activeResp.code in listOf(401, 403, 410)
                    val refresher = expiredLinkRefresher
                    if (isExpiredAuthCode && refresher != null && autoRefreshedLinkIds.add(currentItem.id)) {
                        DownloadPhaseTracker.update(currentItem.id, DownloadPhase.PREPARING, detail = "Refreshing expired link")
                        val refreshedUrl = runCatching { refresher(currentItem) }.getOrNull()?.trim()
                        if (!refreshedUrl.isNullOrBlank() &&
                            !refreshedUrl.equals(currentItem.url, ignoreCase = true) &&
                            (refreshedUrl.startsWith("http://", ignoreCase = true) ||
                                refreshedUrl.startsWith("https://", ignoreCase = true))
                        ) {
                            activeResp.close()
                            handle.unregisterResponse(activeResp)
                            response = null
                            currentItem = currentItem.copy(url = refreshedUrl, errorReason = null)
                            runIfHandleActive(handle) { repository.upsert(currentItem) }
                            continue
                        }
                    }
                    val msg = DownloadHttpCompat.formatHttpErrorMessage(activeResp.code)
                    markFailedIfActive(handle, currentItem, existingBytes, msg)
                    return
                }

                val isResumed = activeResp.code == 206 && existingBytes > 0L
                if (!isResumed) {
                    existingBytes = 0L
                }

                val respDisposition = activeResp.header("Content-Disposition") ?: contentDisposition
                val respMimeHeader = activeResp.header("Content-Type")?.substringBefore(';')?.trim()
                val effectiveUrl = activeResp.request.url.toString()

                val allowRespStreamIntercept = streamHint.isFromMediaGrabber || allowStreamInterceptForNormalDownloads
                val respIsHls = !isResumed && allowRespStreamIntercept && DownloadMetadataUtils.isHlsMimeType(respMimeHeader)
                val respIsDash = !isResumed && !respIsHls && allowRespStreamIntercept && DownloadMetadataUtils.isDashMimeType(respMimeHeader)
                if (respIsHls || respIsDash) {
                    activeResp.close()
                    handle.unregisterResponse(activeResp)
                    response = null
                    if (respIsHls) {
                        executeHlsToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            playlistUrlOverride = effectiveUrl,
                            initialManifestBody = null
                        )
                    } else {
                        executeDashToMp4Download(
                            handle = handle,
                            initialItem = currentItem,
                            downloadsDir = downloadsDir,
                            destination = destination,
                            userAgent = userAgent,
                            referer = referer,
                            mpdUrlOverride = effectiveUrl,
                            initialManifestBody = null
                        )
                    }
                    return
                }

                finalMime = resolveMimeType(currentItem.fileName, respMimeHeader ?: currentItem.mimeType)

                if (!isResumed && (resolvedFileName.startsWith("download_") || resolvedFileName.endsWith(".bin"))) {
                    val refinedRaw = guessSafeFileName(
                        effectiveUrl,
                        respDisposition,
                        finalMime
                    )
                    if (refinedRaw.isNotBlank() && !refinedRaw.endsWith(".bin")) {
                        val uniqueRefined = deduplicateFileName(appContext, refinedRaw, downloadsDir)
                        if (uniqueRefined != resolvedFileName) {
                            resolvedFileName = uniqueRefined
                            resolvedExt = uniqueRefined.substringAfterLast('.', "").lowercase(Locale.US)
                        }
                    }
                }

                val body = activeResp.body ?: run {
                    markFailedIfActive(handle, currentItem, existingBytes, "Empty server response")
                    return
                }

                val rawByteStream = body.byteStream()
                val explicitMpegTs = !isResumed && (
                    streamHint == DownloadStreamHint.MEDIA_GRABBER_MPEG_TS ||
                        (streamHint.isFromMediaGrabber && DownloadMetadataUtils.isMpegTsMimeType(respMimeHeader))
                    )
                val allowManifestSniff = !isResumed &&
                    streamHint.isFromMediaGrabber &&
                    DownloadMetadataUtils.canSniffDisguisedManifest(respMimeHeader, resolvedFileName, respDisposition)
                val allowMpegTsSniff = !isResumed &&
                    streamHint == DownloadStreamHint.MEDIA_GRABBER_MPEG_TS &&
                    !DownloadMetadataUtils.isNonMpegTsFile(respMimeHeader, resolvedFileName, respDisposition)
                val shouldSniffStream = explicitMpegTs || allowManifestSniff || allowMpegTsSniff
                val sourceStream = if (shouldSniffStream) {
                    val pushback = PushbackInputStream(rawByteStream, 768)
                    val peekBuf = ByteArray(768)
                    var peekRead = 0
                    while (peekRead < 768) {
                        val n = runCatching {
                            pushback.read(peekBuf, peekRead, peekBuf.size - peekRead)
                        }.getOrDefault(-1)
                        if (n <= 0) break
                        peekRead += n
                        if (allowManifestSniff && peekRead >= 128 && (
                                HlsToMp4Downloader.isManifestBytes(peekBuf, peekRead) ||
                                    DashToMp4Downloader.isDashManifestBytes(peekBuf, peekRead)
                                )
                        ) {
                            break
                        }
                    }
                    if (peekRead > 0) {
                        when {
                            allowManifestSniff && HlsToMp4Downloader.isManifestBytes(peekBuf, peekRead) -> {
                                pushback.unread(peekBuf, 0, peekRead)
                                val manifestText = pushback.bufferedReader(Charsets.UTF_8).readText()
                                activeResp.close()
                                handle.unregisterResponse(activeResp)
                                response = null
                                executeHlsToMp4Download(
                                    handle = handle,
                                    initialItem = currentItem,
                                    downloadsDir = downloadsDir,
                                    destination = destination,
                                    userAgent = userAgent,
                                    referer = referer,
                                    playlistUrlOverride = effectiveUrl,
                                    initialManifestBody = manifestText
                                )
                                return
                            }
                            allowManifestSniff && DashToMp4Downloader.isDashManifestBytes(peekBuf, peekRead) -> {
                                pushback.unread(peekBuf, 0, peekRead)
                                val manifestText = pushback.bufferedReader(Charsets.UTF_8).readText()
                                activeResp.close()
                                handle.unregisterResponse(activeResp)
                                response = null
                                executeDashToMp4Download(
                                    handle = handle,
                                    initialItem = currentItem,
                                    downloadsDir = downloadsDir,
                                    destination = destination,
                                    userAgent = userAgent,
                                    referer = referer,
                                    mpdUrlOverride = effectiveUrl,
                                    initialManifestBody = manifestText
                                )
                                return
                            }
                            explicitMpegTs ||
                                (
                                    allowMpegTsSniff &&
                                        !HlsToMp4Downloader.startsWithIsoBmffBytes(peekBuf, peekRead) &&
                                        HlsToMp4Downloader.findMpegTsSyncOffset(peekBuf, peekRead).let { off ->
                                            off >= 0 && peekRead >= off + 377
                                        }
                                    ) -> {
                                pushback.unread(peekBuf, 0, peekRead)
                                executeMpegTsFromStreamDownload(
                                    handle = handle,
                                    initialItem = currentItem,
                                    downloadsDir = downloadsDir,
                                    destination = destination,
                                    inputStream = pushback,
                                    expectedTotalBytes = body.contentLength()
                                )
                                return
                            }
                        }
                        pushback.unread(peekBuf, 0, peekRead)
                    }
                    pushback
                } else {
                    rawByteStream
                }

                val contentLength = body.contentLength()
                val totalFromRange = parseContentRangeTotal(activeResp.header("Content-Range"))
                val respEtag = activeResp.header("ETag")?.trim()?.takeIf { it.isNotBlank() }
                val respLastMod = activeResp.header("Last-Modified")?.trim()?.takeIf { it.isNotBlank() }
                resolvedTotalBytes = when {
                    totalFromRange > 0L -> totalFromRange
                    contentLength > 0L -> existingBytes + contentLength
                    currentItem.totalBytes > 0L -> currentItem.totalBytes
                    else -> 0L
                }
                val remainingNeeded = (resolvedTotalBytes - existingBytes).coerceAtLeast(0L)
                if (remainingNeeded > 0L && !hasEnoughStorageSpace(downloadsDir, remainingNeeded)) {
                    markFailedIfActive(handle, currentItem, existingBytes, "Insufficient storage space")
                    return
                }

                val directDest = prepareDirectDestination(
                    currentItem = currentItem,
                    destination = destination,
                    downloadsDir = downloadsDir,
                    fileName = resolvedFileName,
                    mimeType = finalMime
                )
                resolvedFileName = directDest.resolvedName
                resolvedExt = resolvedFileName.substringAfterLast('.', resolvedExt).lowercase(Locale.US)
                currentItem = currentItem.copy(
                    fileName = resolvedFileName,
                    extension = resolvedExt,
                    mimeType = finalMime,
                    totalBytes = resolvedTotalBytes,
                    downloadedBytes = existingBytes,
                    localUri = directDest.localUriString,
                    isDownloading = true,
                    status = DownloadStatus.RUNNING,
                    errorReason = null,
                    etag = respEtag ?: currentItem.etag,
                    lastModified = respLastMod ?: currentItem.lastModified
                )
                debugStage = "upsertRunning"
                DownloadPhaseTracker.update(currentItem.id, DownloadPhase.DOWNLOADING)
                if (!runIfHandleActive(handle) {
                        repository.upsert(currentItem)
                        debugStage = "postProgressNotification"
                        postProgressNotification(currentItem)
                    }
                ) return

                downloaded = existingBytes
                var lastReportTimeMs = System.currentTimeMillis()
                var lastReportedBytes = downloaded
                speedTracker[currentItem.id] = SpeedSample(downloaded, lastReportTimeMs, 0L)

                debugStage = "openStreams"
                sourceStream.use { input ->
                    debugStage = "openDirectSink:${directDest.localUriString}"
                    openDirectOutputSink(directDest, if (isResumed) existingBytes else 0L).use { output ->
                        debugStage = "readingLoop"
                        val buffer = ByteArray(DownloadBandwidthLimiter.FAST_READ_CHUNK_BYTES)
                        var lastFlushTimeMs = lastReportTimeMs
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (!isHandleStillValid(handle)) return
                            val readSize = readChunkSizeFor(currentItem.id).coerceAtMost(buffer.size)
                            val read = input.read(buffer, 0, readSize)
                            if (read == -1) break
                            if (!isHandleStillValid(handle)) return
                            if (read > 0) {
                                acquireDownloadBandwidth(currentItem.id, read)
                                if (!isHandleStillValid(handle)) return
                                output.write(buffer, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                val isFirstChunk = lastReportedBytes == 0L
                                if (isFirstChunk ||
                                    now - lastReportTimeMs >= 350L ||
                                    (downloaded - lastReportedBytes >= 2L * 1024L * 1024L && now - lastReportTimeMs >= 200L)
                                ) {
                                    val updatedTotal = if (resolvedTotalBytes > 0L) maxOf(resolvedTotalBytes, downloaded) else 0L
                                    if (isFirstChunk || now - lastFlushTimeMs >= DIRECT_FLUSH_INTERVAL_MS) {
                                        output.flush()
                                        lastFlushTimeMs = now
                                    }
                                    val wrote = runIfHandleActive(handle) {
                                        val speed = computeSpeed(currentItem.id, downloaded, now)
                                        repository.updateProgress(
                                            id = currentItem.id,
                                            downloadedBytes = downloaded,
                                            totalBytes = updatedTotal,
                                            speedBytesPerSec = speed,
                                            isDownloading = true,
                                            status = DownloadStatus.RUNNING,
                                            localUri = directDest.localUriString,
                                            errorReason = null
                                        )
                                        postProgressNotification(
                                            currentItem.copy(
                                                downloadedBytes = downloaded,
                                                totalBytes = updatedTotal,
                                                speedBytesPerSec = speed,
                                                localUri = directDest.localUriString,
                                                isDownloading = true,
                                                status = DownloadStatus.RUNNING
                                            )
                                        )
                                    }
                                    if (!wrote) return
                                    if (!isNetworkConnected(appContext)) {
                                        throw PauseForConnectionException()
                                    }
                                    if (shouldWaitForWifi(currentItem.id) && !isUnmeteredWifiConnected(appContext)) {
                                        throw PauseForWifiException()
                                    }
                                    lastReportTimeMs = now
                                    lastReportedBytes = downloaded
                                }
                            }
                        }
                        output.flush()
                    }
                }

                finalizeDirectDownload(
                    handle = handle,
                    currentItem = currentItem,
                    directDest = directDest,
                    resolvedExt = resolvedExt,
                    finalMime = finalMime,
                    resolvedTotalBytes = resolvedTotalBytes,
                    downloaded = downloaded
                )
                return
            }

            val completedDest = prepareDirectDestination(
                currentItem = currentItem,
                destination = destination,
                downloadsDir = downloadsDir,
                fileName = resolvedFileName,
                mimeType = finalMime
            )
            finalizeDirectDownload(
                handle = handle,
                currentItem = currentItem,
                directDest = completedDest,
                resolvedExt = resolvedExt,
                finalMime = finalMime,
                resolvedTotalBytes = resolvedTotalBytes,
                downloaded = downloaded
            )
            return
        } catch (_: PauseForConnectionException) {
            runCatching { response?.close() }
            response = null
            currentItem = pauseAndWaitForConnection(handle, currentItem, downloadsDir, existingBytes) ?: return
            continue
        } catch (_: PauseForWifiException) {
            handle.cancelAllResources()
            runCatching { response?.close() }
            response = null
            if (!isHandleStillValid(handle)) return
            val diskBytes = downloadedBytesOnTarget(appContext, currentItem, downloadsDir)
                .coerceAtLeast(currentItem.downloadedBytes)
            currentItem = currentItem.copy(
                downloadedBytes = diskBytes,
                isDownloading = true,
                status = DownloadStatus.QUEUED,
                speedBytesPerSec = 0L,
                errorReason = "Waiting for Wi-Fi"
            )
            if (!runIfHandleActive(handle) {
                    repository.upsert(currentItem)
                    postProgressNotification(currentItem)
                }
            ) return
            DownloadResumeWorker.schedule(appContext, wifiOnly = true)
            awaitUnmeteredWifiConnected(
                context = appContext,
                isWifiOnlyStillEnabled = { shouldWaitForWifi(currentItem.id) && isHandleStillValid(handle) },
                onRegisterWaiter = { wifiWaiters.add(it) },
                onUnregisterWaiter = { wifiWaiters.remove(it) }
            )
            if (!isHandleStillValid(handle)) return
            continue
        } catch (ce: CancellationException) {
            debugStage = "cancelled:$debugStage:${ce.message}"
            throw ce
        } catch (t: Throwable) {
            if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) {
                debugStage = "cancelledByControl:$debugStage:${t::class.simpleName}:${t.message}"
                return
            }
            if (!isNetworkConnected(appContext)) {
                runCatching { response?.close() }
                response = null
                currentItem = pauseAndWaitForConnection(handle, currentItem, downloadsDir, existingBytes) ?: return
                continue
            }
            debugStage = "error:$debugStage:${t::class.simpleName}:${t.message}"
            val err = (t as? Exception) ?: IOException(t.message ?: t::class.simpleName ?: "Download error", t)
            markFailedIfActive(
                handle,
                currentItem,
                downloadedBytesOnTarget(appContext, currentItem, downloadsDir).coerceAtLeast(existingBytes),
                friendlyNetworkError(err)
            )
            return
        } finally {
            handle.cancelAllResources()
            runCatching { response?.close() }
        }
        }
    }

    private suspend fun executeHlsToMp4Download(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        userAgent: String,
        referer: String?,
        playlistUrlOverride: String,
        initialManifestBody: String?
    ) {
        if (!mediaGrabberEnabled) {
            markFailedIfActive(handle, initialItem, 0L, "Media Grabber is disabled in Settings")
            return
        }
        val streamChoice = streamSelectionsById[initialItem.id]
        val isAudioOnly = streamChoice?.isAudioOnly == true ||
            initialItem.fileName.endsWith(".m4a", ignoreCase = true) ||
            initialItem.mimeType.equals("audio/mp4", ignoreCase = true) ||
            initialItem.mimeType.equals("audio/webm", ignoreCase = true)
        val preferWebm = initialItem.fileName.endsWith(".webm", ignoreCase = true) ||
            MediaRemuxPreflight.shouldUseWebmContainer(
                url = playlistUrlOverride,
                videoCodec = streamChoice?.codecLabel.orEmpty(),
                audioCodec = streamChoice?.selectedAudioOption?.codecLabel
                    ?: streamChoice?.audioLabel.orEmpty(),
                isAudioOnly = isAudioOnly
            )
        executeStreamConversionDownload(
            handle = handle,
            initialItem = initialItem,
            downloadsDir = downloadsDir,
            destination = destination,
            stageLabel = "hlsStart",
            audioOnly = isAudioOnly,
            preferWebm = preferWebm
        ) { currentItem, workDir, muxedTempMp4, reportProgress ->
            val subtitleTempFile = if (!isAudioOnly) File(workDir, "subtitles.vtt") else null
            try {
                hlsDownloader.downloadAndConvertToMp4(
                    playlistUrl = playlistUrlOverride,
                    initialManifestBody = initialManifestBody,
                    userAgent = userAgent,
                    referer = referer,
                    workDir = workDir,
                    outputPartMp4File = muxedTempMp4,
                    isStillActive = { isHandleStillValid(handle) },
                    registerCall = { call -> handle.registerCall(call) },
                    unregisterCall = { call -> handle.unregisterCall(call) },
                    preferredVariantUrl = streamChoice?.variantUrl,
                    preferredAudioRenditionUrl = streamChoice?.selectedAudioOption?.renditionUrl,
                    preferredAudioLanguage = streamChoice?.selectedAudioOption?.languageCode?.ifBlank {
                        streamChoice.selectedAudioOption.label
                    },
                    audioOnly = isAudioOnly,
                    subtitleOutputFile = subtitleTempFile,
                    shouldStopLive = { handle.stopAndSaveLive.get() },
                    onLiveRecordingStateChanged = { recording ->
                        _liveRecordingIdsFlow.value = if (recording) {
                            _liveRecordingIdsFlow.value + initialItem.id
                        } else {
                            _liveRecordingIdsFlow.value - initialItem.id
                        }
                    },
                    onThrottleBytes = { bytes -> acquireDownloadBandwidth(initialItem.id, bytes) },
                    onPhaseChanged = { phase, fraction ->
                        DownloadPhaseTracker.update(currentItem.id, phase, progressFraction = fraction)
                    },
                    onProgress = reportProgress
                )
            } catch (redirect: DashManifestRedirectException) {
                dashDownloader.downloadAndConvertToMp4(
                    mpdUrl = redirect.mpdUrl,
                    initialManifestBody = redirect.manifestBody,
                    userAgent = userAgent,
                    referer = referer,
                    workDir = workDir,
                    outputPartMp4File = muxedTempMp4,
                    isStillActive = { isHandleStillValid(handle) },
                    registerCall = { call -> handle.registerCall(call) },
                    unregisterCall = { call -> handle.unregisterCall(call) },
                    preferredVideoTrackId = streamChoice?.trackId,
                    preferredAudioTrackId = streamChoice?.selectedAudioOption?.trackId,
                    audioOnly = isAudioOnly,
                    onThrottleBytes = { bytes -> acquireDownloadBandwidth(initialItem.id, bytes) },
                    onPhaseChanged = { phase, fraction ->
                        DownloadPhaseTracker.update(currentItem.id, phase, progressFraction = fraction)
                    },
                    onProgress = reportProgress
                )
            }
        }
    }

    private suspend fun executeDashToMp4Download(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        userAgent: String,
        referer: String?,
        mpdUrlOverride: String,
        initialManifestBody: String?
    ) {
        if (!mediaGrabberEnabled) {
            markFailedIfActive(handle, initialItem, 0L, "Media Grabber is disabled in Settings")
            return
        }
        val streamChoice = streamSelectionsById[initialItem.id]
        val isAudioOnly = streamChoice?.isAudioOnly == true ||
            initialItem.fileName.endsWith(".m4a", ignoreCase = true) ||
            initialItem.mimeType.equals("audio/mp4", ignoreCase = true) ||
            initialItem.mimeType.equals("audio/webm", ignoreCase = true)
        val preferWebm = initialItem.fileName.endsWith(".webm", ignoreCase = true) ||
            MediaRemuxPreflight.shouldUseWebmContainer(
                url = mpdUrlOverride,
                videoCodec = streamChoice?.codecLabel.orEmpty(),
                audioCodec = streamChoice?.selectedAudioOption?.codecLabel
                    ?: streamChoice?.audioLabel.orEmpty(),
                isAudioOnly = isAudioOnly
            )
        executeStreamConversionDownload(
            handle = handle,
            initialItem = initialItem,
            downloadsDir = downloadsDir,
            destination = destination,
            stageLabel = "dashStart",
            audioOnly = isAudioOnly,
            preferWebm = preferWebm
        ) { currentItem, workDir, muxedTempMp4, reportProgress ->
            dashDownloader.downloadAndConvertToMp4(
                mpdUrl = mpdUrlOverride,
                initialManifestBody = initialManifestBody,
                userAgent = userAgent,
                referer = referer,
                workDir = workDir,
                outputPartMp4File = muxedTempMp4,
                isStillActive = { isHandleStillValid(handle) },
                registerCall = { call -> handle.registerCall(call) },
                unregisterCall = { call -> handle.unregisterCall(call) },
                preferredVideoTrackId = streamChoice?.trackId,
                preferredAudioTrackId = streamChoice?.selectedAudioOption?.trackId,
                audioOnly = isAudioOnly,
                onThrottleBytes = { bytes -> acquireDownloadBandwidth(initialItem.id, bytes) },
                onPhaseChanged = { phase, fraction ->
                    DownloadPhaseTracker.update(currentItem.id, phase, progressFraction = fraction)
                },
                onProgress = reportProgress
            )
        }
    }

    private suspend fun executeMpegTsToMp4Download(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        userAgent: String,
        referer: String?,
        streamUrlOverride: String
    ) {
        if (!mediaGrabberEnabled) {
            markFailedIfActive(handle, initialItem, 0L, "Media Grabber is disabled in Settings")
            return
        }
        var streamResp: Response? = null
        try {
            val (resp, _) = openHttpCallWith403Fallback(
                handle = handle,
                url = streamUrlOverride,
                userAgent = userAgent,
                referer = referer,
                rangeStart = 0L
            )
            streamResp = resp
            handle.registerResponse(streamResp)
            if (!isHandleStillValid(handle)) return
            if (!streamResp.isSuccessful && streamResp.code != 206) {
                val msg = DownloadHttpCompat.formatHttpErrorMessage(streamResp.code)
                throw IOException(msg)
            }
            val body = streamResp.body ?: throw IOException("Empty stream response")
            val effectiveUrl = streamResp.request.url.toString()
            val pushback = PushbackInputStream(body.byteStream(), 768)
            val peekBuf = ByteArray(768)
            var peekRead = 0
            while (peekRead < 768) {
                val n = runCatching { pushback.read(peekBuf, peekRead, peekBuf.size - peekRead) }.getOrDefault(-1)
                if (n <= 0) break
                peekRead += n
                if (peekRead >= 128 && (
                        HlsToMp4Downloader.isManifestBytes(peekBuf, peekRead) ||
                            DashToMp4Downloader.isDashManifestBytes(peekBuf, peekRead)
                        )
                ) {
                    break
                }
            }
            if (peekRead > 0) {
                if (HlsToMp4Downloader.isManifestBytes(peekBuf, peekRead)) {
                    pushback.unread(peekBuf, 0, peekRead)
                    val manifestText = pushback.bufferedReader(Charsets.UTF_8).readText()
                    streamResp.close()
                    handle.unregisterResponse(streamResp)
                    streamResp = null
                    executeHlsToMp4Download(
                        handle = handle,
                        initialItem = initialItem,
                        downloadsDir = downloadsDir,
                        destination = destination,
                        userAgent = userAgent,
                        referer = referer,
                        playlistUrlOverride = effectiveUrl,
                        initialManifestBody = manifestText
                    )
                    return
                }
                if (DashToMp4Downloader.isDashManifestBytes(peekBuf, peekRead)) {
                    pushback.unread(peekBuf, 0, peekRead)
                    val manifestText = pushback.bufferedReader(Charsets.UTF_8).readText()
                    streamResp.close()
                    handle.unregisterResponse(streamResp)
                    streamResp = null
                    executeDashToMp4Download(
                        handle = handle,
                        initialItem = initialItem,
                        downloadsDir = downloadsDir,
                        destination = destination,
                        userAgent = userAgent,
                        referer = referer,
                        mpdUrlOverride = effectiveUrl,
                        initialManifestBody = manifestText
                    )
                    return
                }
                pushback.unread(peekBuf, 0, peekRead)
            }
            executeMpegTsFromStreamDownload(
                handle = handle,
                initialItem = initialItem,
                downloadsDir = downloadsDir,
                destination = destination,
                inputStream = pushback,
                expectedTotalBytes = body.contentLength()
            )
        } finally {
            streamResp?.let {
                handle.unregisterResponse(it)
                runCatching { it.close() }
            }
        }
    }

    private suspend fun executeMpegTsFromStreamDownload(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        inputStream: java.io.InputStream,
        expectedTotalBytes: Long
    ) {
        if (!mediaGrabberEnabled) {
            markFailedIfActive(handle, initialItem, 0L, "Media Grabber is disabled in Settings")
            return
        }
        executeStreamConversionDownload(
            handle = handle,
            initialItem = initialItem,
            downloadsDir = downloadsDir,
            destination = destination,
            stageLabel = "mpegTsStart"
        ) { _, workDir, muxedTempMp4, reportProgress ->
            val rawRunFile = File(workDir, "video_run_0.ts")
            val headBuf = ByteArray(4096)
            var headRead = 0
            while (headRead < headBuf.size) {
                currentCoroutineContext().ensureActive()
                if (!isHandleStillValid(handle)) throw CancellationException("Download paused or cancelled")
                val n = inputStream.read(headBuf, headRead, headBuf.size - headRead)
                if (n <= 0) break
                headRead += n
            }
            if (headRead <= 0) {
                throw HlsConversionException("Stream returned no video data")
            }

            val isFmp4 = HlsToMp4Downloader.startsWithIsoBmffBytes(headBuf, headRead)
            val syncOffset = if (isFmp4) 0 else HlsToMp4Downloader.findMpegTsSyncOffset(headBuf, headRead).coerceAtLeast(0)
            var totalDownloaded = 0L

            FileOutputStream(rawRunFile, false).use { out ->
                val cleanHeadLen = (headRead - syncOffset).coerceAtLeast(0)
                if (cleanHeadLen > 0) {
                    out.write(headBuf, syncOffset, cleanHeadLen)
                    totalDownloaded += cleanHeadLen.toLong()
                }
                val buf = ByteArray(16 * 1024)
                var lastReportMs = System.currentTimeMillis()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    if (!isHandleStillValid(handle)) throw CancellationException("Download paused or cancelled")
                    val readSize = readChunkSizeFor(initialItem.id).coerceAtMost(buf.size)
                    val n = inputStream.read(buf, 0, readSize)
                    if (n == -1) break
                    if (n > 0) {
                        acquireDownloadBandwidth(initialItem.id, n)
                        if (!isHandleStillValid(handle)) throw CancellationException("Download paused or cancelled")
                        out.write(buf, 0, n)
                        totalDownloaded += n.toLong()
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 250L) {
                            lastReportMs = now
                            reportProgress(totalDownloaded, maxOf(expectedTotalBytes, totalDownloaded))
                        }
                    }
                }
                out.flush()
            }

            reportProgress(totalDownloaded, maxOf(expectedTotalBytes, totalDownloaded))
            hlsMuxerEngine.muxRunsToMp4(
                videoRuns = listOf(HlsTrackRun(file = rawRunFile, isFmp4 = isFmp4)),
                audioRuns = emptyList(),
                outputMp4File = muxedTempMp4,
                onProgress = { _ -> }
            )
            val finalSize = muxedTempMp4.length().coerceAtLeast(1L)
            if (!muxedTempMp4.exists() || finalSize <= 0L) {
                throw HlsConversionException("Converted MP4 file is empty")
            }
            HlsToMp4Downloader.ConversionResult(
                outputFile = muxedTempMp4,
                outputBytes = finalSize,
                segmentCount = 1
            )
        }
    }

    private suspend fun executeStreamConversionDownload(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        stageLabel: String,
        audioOnly: Boolean = false,
        preferWebm: Boolean = false,
        converter: suspend (
            currentItem: DownloadItem,
            workDir: File,
            muxedTempMp4: File,
            reportProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
        ) -> HlsToMp4Downloader.ConversionResult
    ) {
        if (!isHandleStillValid(handle)) return
        if (!mediaGrabberEnabled) {
            markFailedIfActive(handle, initialItem, 0L, "Media Grabber is disabled in Settings")
            return
        }
        val targetExt = when {
            preferWebm -> "webm"
            audioOnly -> "m4a"
            else -> "mp4"
        }
        val targetMime = when {
            preferWebm && audioOnly -> "audio/webm"
            preferWebm -> "video/webm"
            audioOnly -> "audio/mp4"
            else -> "video/mp4"
        }
        val desiredOutName = when {
            preferWebm -> {
                if (initialItem.fileName.endsWith(".webm", ignoreCase = true)) {
                    initialItem.fileName
                } else {
                    val base = initialItem.fileName.substringBeforeLast('.').ifBlank { initialItem.fileName }
                    deduplicateFileName(appContext, "$base.webm", downloadsDir)
                }
            }
            audioOnly -> {
                if (initialItem.fileName.endsWith(".m4a", ignoreCase = true)) {
                    initialItem.fileName
                } else {
                    val m4aCandidate = DownloadMetadataUtils.ensureM4aFileName(initialItem.fileName)
                    deduplicateFileName(appContext, m4aCandidate, downloadsDir)
                }
            }
            else -> {
                if (initialItem.fileName.endsWith(".mp4", ignoreCase = true)) {
                    initialItem.fileName
                } else {
                    val mp4Candidate = DownloadMetadataUtils.ensureMp4FileName(initialItem.fileName)
                    deduplicateFileName(appContext, mp4Candidate, downloadsDir)
                }
            }
        }
        val resolvedDest = destination ?: resolveDestination(initialItem.id)
        val workDir = hlsWorkDirFor(downloadsDir, initialItem.id).apply { mkdirs() }
        val muxedTempMp4 = File(workDir, "muxed_output.$targetExt")
        var cleanupWorkDir = false

        try {
            val directDest = prepareDirectDestination(
                currentItem = initialItem,
                destination = resolvedDest,
                downloadsDir = downloadsDir,
                fileName = desiredOutName,
                mimeType = targetMime
            )
            val currentItem = initialItem.copy(
                fileName = directDest.resolvedName,
                extension = targetExt,
                mimeType = targetMime,
                localUri = directDest.localUriString,
                isDownloading = true,
                status = DownloadStatus.RUNNING,
                errorReason = null
            )
            debugStage = stageLabel
            DownloadPhaseTracker.update(currentItem.id, DownloadPhase.PREPARING)
            if (initialItem.totalBytes > 0L &&
                !StorageSpaceGuard.hasEnoughSpace(downloadsDir, initialItem.totalBytes)
            ) {
                markFailedIfActive(handle, currentItem, 0L, "Not enough storage space")
                return
            }
            if (!runIfHandleActive(handle) {
                    repository.upsert(currentItem)
                    postProgressNotification(currentItem)
                }
            ) return

            speedTracker[currentItem.id] = SpeedSample(currentItem.downloadedBytes, System.currentTimeMillis(), 0L)

            val reportProgress: suspend (Long, Long) -> Unit = { downloadedBytes, estimatedTotalBytes ->
                val now = System.currentTimeMillis()
                val speed = computeSpeed(currentItem.id, downloadedBytes, now)
                val existingPhase = DownloadPhaseTracker.get(currentItem.id)?.phase
                if (existingPhase == null || existingPhase == DownloadPhase.PREPARING || existingPhase == DownloadPhase.DOWNLOADING) {
                    val frac = if (estimatedTotalBytes > 0L) {
                        (downloadedBytes.toFloat() / estimatedTotalBytes.toFloat()).coerceIn(0f, 1f)
                    } else null
                    DownloadPhaseTracker.update(currentItem.id, DownloadPhase.DOWNLOADING, progressFraction = frac)
                }
                val wrote = runIfHandleActive(handle) {
                    repository.updateProgress(
                        id = currentItem.id,
                        downloadedBytes = downloadedBytes,
                        totalBytes = estimatedTotalBytes,
                        speedBytesPerSec = speed,
                        isDownloading = true,
                        status = DownloadStatus.RUNNING,
                        localUri = directDest.localUriString,
                        errorReason = null
                    )
                    postProgressNotification(
                        currentItem.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = estimatedTotalBytes,
                            speedBytesPerSec = speed,
                            localUri = directDest.localUriString,
                            isDownloading = true,
                            status = DownloadStatus.RUNNING
                        )
                    )
                }
                if (!wrote) throw CancellationException("Download paused or cancelled")
                if (!isNetworkConnected(appContext)) {
                    throw PauseForConnectionException()
                }
                if (shouldWaitForWifi(currentItem.id) && !isUnmeteredWifiConnected(appContext)) {
                    throw PauseForWifiException()
                }
            }

            val result = converter(currentItem, workDir, muxedTempMp4, reportProgress)
            if (!isHandleStillValid(handle)) return

            // Verify finalized temp output before promoting it to the destination.
            DownloadPhaseTracker.update(currentItem.id, DownloadPhase.VERIFYING)
            val prePromoteVerification = OutputFileVerifier.verifyFile(
                file = result.outputFile,
                expectedMinBytes = 1L,
                expectedExtension = targetExt
            )
            if (prePromoteVerification is VerificationResult.Invalid) {
                runCatching { result.outputFile.delete() }
                cleanupPendingMediaStoreEntry(appContext, directDest)
                markFailedIfActive(handle, currentItem, result.outputBytes, prePromoteVerification.reason)
                return
            }

            DownloadPhaseTracker.update(currentItem.id, DownloadPhase.SAVING)
            if (directDest.fallbackFile != null) {
                val promoted = OutputFileVerifier.promoteTempToFinal(result.outputFile, directDest.fallbackFile)
                if (!promoted) {
                    cleanupPendingMediaStoreEntry(appContext, directDest)
                    markFailedIfActive(handle, currentItem, result.outputBytes, "Failed to save finalized file")
                    return
                }
            } else {
                openDirectOutputSink(directDest, 0L).use { sink ->
                    val buffer = ByteArray(128 * 1024)
                    result.outputFile.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            sink.write(buffer, read)
                        }
                    }
                    sink.flush()
                }
                runCatching { result.outputFile.delete() }
            }

            // Copy extracted sidecar WebVTT subtitles next to the saved MP4 when present.
            val sidecarVtt = File(workDir, "subtitles.vtt")
            if (sidecarVtt.exists() && sidecarVtt.length() > 0L) {
                runCatching {
                    val baseName = directDest.resolvedName.substringBeforeLast('.')
                    val targetParent = directDest.fallbackFile?.parentFile ?: downloadsDir
                    if (!targetParent.exists()) targetParent.mkdirs()
                    sidecarVtt.copyTo(File(targetParent, "$baseName.vtt"), overwrite = true)
                }
            }

            finalizeDirectDownload(
                handle = handle,
                currentItem = currentItem,
                directDest = directDest,
                resolvedExt = targetExt,
                finalMime = targetMime,
                resolvedTotalBytes = result.outputBytes,
                downloaded = result.outputBytes
            )
            cleanupWorkDir = true
        } finally {
            _liveRecordingIdsFlow.value = _liveRecordingIdsFlow.value - initialItem.id
            DownloadPhaseTracker.clear(initialItem.id)
            if (cleanupWorkDir) {
                runCatching { workDir.deleteRecursively() }
            }
        }
    }

    private suspend fun executeMultiThreadSegments(
        handle: ActiveDownloadHandle,
        item: DownloadItem,
        downloadUrl: String,
        userAgent: String,
        referer: String?,
        directDest: DirectDestination,
        channel: FileChannel,
        totalBytes: Long,
        segments: List<DownloadSegment>,
        initialSegmentProgress: List<Long>,
        headerProfile: DownloadHeaderProfile = DownloadHeaderProfile(
            includeReferer = !referer.isNullOrBlank(),
            includeOrigin = false,
            includeCookies = true,
            useBrowserNavigationHeaders = false
        ),
        gatewayFallbackSignal: AtomicBoolean? = null,
        authOrRateLimitSignal: AtomicBoolean? = null
    ): Boolean {
        val progressArray = AtomicLongArray(segments.size)
        var initialSum = 0L
        segments.forEachIndexed { idx, seg ->
            val p = initialSegmentProgress.getOrElse(idx) { 0L }.coerceIn(0L, seg.expectedLength)
            progressArray.set(idx, p)
            initialSum += p
        }
        val snapshotProgress: () -> List<Long> = {
            List(segments.size) { i -> progressArray.get(i) }
        }
        val totalDownloaded = AtomicLong(initialSum)
        val lastReportTimeMs = AtomicLong(System.currentTimeMillis())
        val lastReportedBytes = AtomicLong(initialSum)
        val lastMetaPersistTimeMs = AtomicLong(System.currentTimeMillis())
        speedTracker[item.id] = SpeedSample(initialSum, lastReportTimeMs.get(), 0L)

        var completedAll = false
        return try {
            coroutineScope {
                segments.map { seg ->
                    async(Dispatchers.IO) {
                        downloadSingleSegment(
                            handle = handle,
                            item = item,
                            url = downloadUrl,
                            userAgent = userAgent,
                            referer = referer,
                            directDest = directDest,
                            channel = channel,
                            totalBytes = totalBytes,
                            segment = seg,
                            segments = segments,
                            progressArray = progressArray,
                            totalDownloaded = totalDownloaded,
                            lastReportTimeMs = lastReportTimeMs,
                            lastReportedBytes = lastReportedBytes,
                            lastMetaPersistTimeMs = lastMetaPersistTimeMs,
                            headerProfile = headerProfile,
                            gatewayFallbackSignal = gatewayFallbackSignal,
                            authOrRateLimitSignal = authOrRateLimitSignal
                        )
                    }
                }.awaitAll()
            }
            runCatching { channel.force(false) }
            completedAll = segments.indices.all { idx -> progressArray.get(idx) >= segments[idx].expectedLength }
            completedAll
        } catch (_: FallbackToSingleThreadException) {
            false
        } finally {
            if (!completedAll) {
                runCatching { channel.force(false) }
                runCatching {
                    writeMultiThreadMetadata(
                        multiThreadStateFileFor(appContext, item.id),
                        MultiThreadMeta(
                            totalBytes = totalBytes,
                            segments = segments,
                            targetLocalUri = directDest.localUriString,
                            progress = snapshotProgress(),
                            etag = item.etag,
                            lastModified = item.lastModified
                        )
                    )
                }
            }
        }
    }

    private suspend fun downloadSingleSegment(
        handle: ActiveDownloadHandle,
        item: DownloadItem,
        url: String,
        userAgent: String,
        referer: String?,
        directDest: DirectDestination,
        channel: FileChannel,
        totalBytes: Long,
        segment: DownloadSegment,
        segments: List<DownloadSegment>,
        progressArray: AtomicLongArray,
        totalDownloaded: AtomicLong,
        lastReportTimeMs: AtomicLong,
        lastReportedBytes: AtomicLong,
        lastMetaPersistTimeMs: AtomicLong,
        headerProfile: DownloadHeaderProfile,
        gatewayFallbackSignal: AtomicBoolean? = null,
        authOrRateLimitSignal: AtomicBoolean? = null
    ) {
        val expectedLen = segment.expectedLength
        val segmentValidator = item.etag ?: item.lastModified
        val maxAttempts = MULTI_THREAD_MAX_SEGMENT_RETRIES
        var forceHttp1ForRetry = headerProfile.forceHttp1
        var forceNewConnectionForRetry = headerProfile.forceNewConnection
        for (attempt in 0 until maxAttempts) {
            val existingSegLen = progressArray.get(segment.index).coerceIn(0L, expectedLen)
            if (existingSegLen >= expectedLen) return

            val reqStart = segment.start + existingSegLen
            val reqEnd = segment.end
            var segResp: Response? = null
            try {
                segResp = openHttpCall(
                    handle = handle,
                    url = url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = reqStart,
                    rangeEnd = reqEnd,
                    ifRange = if (reqStart > segment.start || segment.index > 0) segmentValidator else null,
                    headerProfile = if (
                        (forceHttp1ForRetry && !headerProfile.forceHttp1) ||
                            (forceNewConnectionForRetry && !headerProfile.forceNewConnection)
                    ) {
                        headerProfile.copy(
                            forceHttp1 = forceHttp1ForRetry,
                            forceNewConnection = forceNewConnectionForRetry
                        )
                    } else {
                        headerProfile
                    }
                )
                handle.registerResponse(segResp)
                if (!isHandleStillValid(handle)) {
                    throw CancellationException("Download paused or cancelled")
                }
                val code = segResp.code
                if (code == 403 || code == 429) {
                    // Fail fast to single-threaded GET when parallel Range requests hit auth or rate limits
                    authOrRateLimitSignal?.set(true)
                    throw FallbackToSingleThreadException()
                }
                if (DownloadHttpCompat.isRetryableHttpCode(code)) {
                    if (code == 502 || code == 504 || code in 520..526) {
                        forceHttp1ForRetry = true
                        forceNewConnectionForRetry = true
                        gatewayFallbackSignal?.set(true)
                    }
                    if (code == 503) {
                        authOrRateLimitSignal?.set(true)
                    }
                    if (attempt >= maxAttempts - 1) {
                        // Fall back to a single-threaded GET if the server rejects parallel Range requests
                        throw FallbackToSingleThreadException()
                    }
                    val retryAfterMs = DownloadHttpCompat.parseRetryAfterMillis(segResp.header("Retry-After"))
                    val backoffMs = retryAfterMs ?: (300L * (1 shl attempt.coerceAtMost(4)))
                    delay(backoffMs.coerceIn(200L, 4_000L))
                    continue
                }
                if (code != 206) {
                    throw FallbackToSingleThreadException()
                }
                val contentRange = segResp.header("Content-Range")
                if (!contentRange.isNullOrBlank()) {
                    val respStart = parseContentRangeStart(contentRange)
                    val respTotal = parseContentRangeTotal(contentRange)
                    if (respStart >= 0L && respStart != reqStart) {
                        throw FallbackToSingleThreadException()
                    }
                    if (respTotal > 0L && respTotal != totalBytes) {
                        throw FallbackToSingleThreadException()
                    }
                }
                val body = segResp.body ?: throw IOException("Empty segment response")
                var writtenInSeg = existingSegLen
                body.byteStream().use { input ->
                    val buffer = ByteArray(DownloadBandwidthLimiter.FAST_READ_CHUNK_BYTES)
                    while (writtenInSeg < expectedLen) {
                        currentCoroutineContext().ensureActive()
                        if (!isHandleStillValid(handle)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        val readSize = readChunkSizeFor(handle.id).coerceAtMost(buffer.size)
                        val remaining = (expectedLen - writtenInSeg).coerceAtMost(readSize.toLong()).toInt()
                        val read = input.read(buffer, 0, remaining)
                        if (read == -1) break
                        if (!isHandleStillValid(handle)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        if (read > 0) {
                            acquireDownloadBandwidth(handle.id, read)
                            if (!isHandleStillValid(handle)) {
                                throw CancellationException("Download paused or cancelled")
                            }
                            writeBufferAtOffset(channel, buffer, read, segment.start + writtenInSeg)
                            writtenInSeg += read
                            progressArray.set(segment.index, writtenInSeg)
                            val combined = totalDownloaded.addAndGet(read.toLong())
                            val now = System.currentTimeMillis()
                            val prevTime = lastReportTimeMs.get()
                            val prevBytes = lastReportedBytes.get()
                            val segmentJustFinished = writtenInSeg >= expectedLen
                            if (segmentJustFinished ||
                                now - prevTime >= 350L ||
                                (combined - prevBytes >= 2L * 1024L * 1024L && now - prevTime >= 200L)
                            ) {
                                if (segmentJustFinished || lastReportTimeMs.compareAndSet(prevTime, now)) {
                                    lastReportTimeMs.set(now)
                                    lastReportedBytes.set(combined)
                                    val prevMetaTime = lastMetaPersistTimeMs.get()
                                    if (segmentJustFinished ||
                                        (now - prevMetaTime >= MULTI_THREAD_META_PERSIST_INTERVAL_MS &&
                                            lastMetaPersistTimeMs.compareAndSet(prevMetaTime, now))
                                    ) {
                                        lastMetaPersistTimeMs.set(now)
                                        runCatching {
                                            writeMultiThreadMetadata(
                                                multiThreadStateFileFor(appContext, item.id),
                                                MultiThreadMeta(
                                                    totalBytes = totalBytes,
                                                    segments = segments,
                                                    targetLocalUri = directDest.localUriString,
                                                    progress = List(segments.size) { i -> progressArray.get(i) },
                                                    etag = item.etag,
                                                    lastModified = item.lastModified
                                                )
                                            )
                                        }
                                    }
                                    val wrote = runIfHandleActive(handle) {
                                        val speed = computeSpeed(item.id, combined, now)
                                        repository.updateProgress(
                                            id = item.id,
                                            downloadedBytes = combined,
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = speed,
                                            isDownloading = true,
                                            status = DownloadStatus.RUNNING,
                                            localUri = directDest.localUriString,
                                            errorReason = null
                                        )
                                        postProgressNotification(
                                            item.copy(
                                                downloadedBytes = combined,
                                                totalBytes = totalBytes,
                                                speedBytesPerSec = speed,
                                                localUri = directDest.localUriString,
                                                isDownloading = true,
                                                status = DownloadStatus.RUNNING
                                            )
                                        )
                                    }
                                    if (!wrote) throw CancellationException("Download paused or cancelled")
                                    if (!isNetworkConnected(appContext)) {
                                        throw PauseForConnectionException()
                                    }
                                    if (shouldWaitForWifi(item.id) && !isUnmeteredWifiConnected(appContext)) {
                                        throw PauseForWifiException()
                                    }
                                }
                            }
                        }
                    }
                }
                if (writtenInSeg < expectedLen) {
                    throw IOException("Segment ${segment.index} ended early ($writtenInSeg/$expectedLen)")
                }
                return
            } catch (e: FallbackToSingleThreadException) {
                throw e
            } catch (e: PauseForConnectionException) {
                throw e
            } catch (e: PauseForWifiException) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (ioe: IOException) {
                if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) {
                    throw CancellationException("Download paused or cancelled")
                }
                if (!isNetworkConnected(appContext)) {
                    throw PauseForConnectionException()
                }
                if (attempt >= maxAttempts - 1) {
                    throw ioe
                }
                if (DownloadHttpCompat.shouldRetryWithHttp1OnFailure(ioe)) {
                    forceHttp1ForRetry = true
                }
                val jitterMs = (segment.index * 50L)
                delay((400L * (1 shl attempt.coerceAtMost(4)) + jitterMs).coerceAtMost(5_000L))
            } finally {
                segResp?.let {
                    handle.unregisterResponse(it)
                    runCatching { it.close() }
                }
            }
        }
    }

    private suspend fun finalizeDirectDownload(
        handle: ActiveDownloadHandle,
        currentItem: DownloadItem,
        directDest: DirectDestination,
        resolvedExt: String,
        finalMime: String,
        resolvedTotalBytes: Long,
        downloaded: Long
    ) {
        currentCoroutineContext().ensureActive()
        if (!isHandleStillValid(handle)) return
        DownloadPhaseTracker.update(currentItem.id, DownloadPhase.VERIFYING)
        val fallbackFile = directDest.fallbackFile
        if (fallbackFile != null) {
            val verification = OutputFileVerifier.verifyFile(
                file = fallbackFile,
                expectedMinBytes = 1L,
                expectedExtension = resolvedExt,
                expectedTotalBytes = if (resolvedTotalBytes > 0L && downloaded == resolvedTotalBytes) resolvedTotalBytes else -1L,
                verifyContainerStructure = false
            )
            if (verification is VerificationResult.Invalid) {
                cleanupPendingMediaStoreEntry(appContext, directDest)
                markFailedIfActive(handle, currentItem, downloaded, verification.reason)
                return
            }
        }
        DownloadPhaseTracker.update(currentItem.id, DownloadPhase.SAVING)
        val actualSize = queryDirectDestinationSize(appContext, directDest)
        val finalSize = maxOf(actualSize, downloaded)
        refreshPublicVisibility(appContext, directDest, finalSize)

        val finalTotal = maxOf(resolvedTotalBytes, finalSize)
        val completed = currentItem.copy(
            fileName = directDest.resolvedName,
            extension = directDest.resolvedName.substringAfterLast('.', resolvedExt).lowercase(Locale.US),
            mimeType = finalMime,
            downloadedBytes = finalSize,
            totalBytes = finalTotal,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.COMPLETED,
            localUri = directDest.localUriString,
            errorReason = null,
            lastPhase = null,
            failureCategory = null,
            recoveryHint = null
        )
        debugStage = "upsertCompleted"
        val completedOk = runIfHandleActive(handle) {
            destinationsById.remove(currentItem.id)
            streamSelectionsById.remove(currentItem.id)
            clearStreamHintFor(currentItem.id)
            speedTracker.remove(currentItem.id)
            autoRefreshedLinkIds.remove(currentItem.id)
            DownloadPhaseTracker.clear(currentItem.id)
            if (waitForWifiIds.remove(currentItem.id)) {
                persistAndPublishTurtleState()
            }
            repository.upsert(completed)
        }
        if (completedOk) {
            // Release the slot immediately after persisting COMPLETED so queued downloads start right away.
            onDownloadSlotReleased(currentItem.id, handle)
            cancelProgressNotification(completed.id)
            postCompletionNotification(completed)
            cleanupIdleMutexes()
            notifyUser("Downloaded ${completed.fileName}")
            debugStage = "done"
        }
    }

    private suspend fun openHttpCallWith403Fallback(
        handle: ActiveDownloadHandle,
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long,
        rangeEnd: Long? = null,
        ifRange: String? = null,
        stopAfterFirst403: Boolean = false,
        initialForceHttp1: Boolean = false,
        initialForceNewConnection: Boolean = false
    ): Pair<Response, DownloadHeaderProfile> {
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        val profiles = buildDownloadHeaderFallbackOrder(
            referer = referer,
            hasCookies = !cookies.isNullOrBlank()
        )
        val maxTransientRetries = 5
        var transientRetries = 0
        var seenGatewayError = initialForceHttp1
        var lastResp: Response? = null
        var lastProfile = profiles.first().let { base ->
            if (initialForceHttp1 || initialForceNewConnection) {
                base.copy(
                    forceHttp1 = initialForceHttp1 || base.forceHttp1,
                    forceNewConnection = initialForceNewConnection || base.forceNewConnection
                )
            } else base
        }
        var index = 0
        var currentProfile = lastProfile
        while (index < profiles.size) {
            val resp = openHttpCall(
                handle = handle,
                url = url,
                userAgent = userAgent,
                referer = referer,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                ifRange = ifRange,
                headerProfile = currentProfile,
                preloadedCookies = cookies
            )
            lastResp = resp
            lastProfile = currentProfile
            val code = resp.code
            val isRetryable = DownloadHttpCompat.isRetryableHttpCode(code)
            if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) {
                return resp to currentProfile
            }
            if (code == 403) {
                if (stopAfterFirst403 || index == profiles.lastIndex) {
                    return resp to currentProfile
                }
                runCatching { resp.close() }
                index++
                val next = profiles[index]
                currentProfile = if (seenGatewayError) {
                    next.copy(forceHttp1 = true, forceNewConnection = true)
                } else {
                    next
                }
                continue
            }
            if (isRetryable) {
                if (stopAfterFirst403 || transientRetries >= maxTransientRetries) {
                    return resp to currentProfile
                }
                if (code == 502 || code == 504 || code in 520..526) {
                    seenGatewayError = true
                }
                val retryAfterMs = DownloadHttpCompat.parseRetryAfterMillis(resp.header("Retry-After"))
                val backoffMs = retryAfterMs ?: when (transientRetries) {
                    0 -> 450L
                    1 -> 1_000L
                    2 -> 1_800L
                    else -> 2_800L
                }
                runCatching { resp.close() }
                transientRetries++
                delay(backoffMs)
                if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) {
                    throw CancellationException("Download paused or cancelled")
                }
                // Rotate to HTTP/1.1 with a fresh socket and progressively cleaner headers on gateway/proxy errors (e.g. 502/504)
                currentProfile = when (transientRetries) {
                    1 -> currentProfile.copy(
                        forceHttp1 = true,
                        forceNewConnection = true,
                        includeOrigin = false
                    )
                    2 -> currentProfile.copy(
                        forceHttp1 = true,
                        forceNewConnection = true,
                        includeOrigin = false,
                        crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP,
                        useBrowserNavigationHeaders = !currentProfile.useBrowserNavigationHeaders,
                        useVideoFetchHeaders = false
                    )
                    3 -> currentProfile.copy(
                        includeReferer = false,
                        includeOrigin = false,
                        useOriginOnlyReferer = false,
                        useTargetOriginReferer = true,
                        useBrowserNavigationHeaders = true,
                        useVideoFetchHeaders = false,
                        forceHttp1 = true,
                        forceNewConnection = true,
                        crossHostRedirectRefererMode = CrossHostRedirectRefererMode.TARGET_ORIGIN
                    )
                    4 -> currentProfile.copy(
                        includeReferer = false,
                        includeOrigin = false,
                        useOriginOnlyReferer = false,
                        useTargetOriginReferer = false,
                        useBrowserNavigationHeaders = false,
                        useVideoFetchHeaders = true,
                        forceHttp1 = true,
                        forceNewConnection = true,
                        crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                    )
                    else -> DownloadHeaderProfile(
                        includeReferer = false,
                        includeOrigin = false,
                        includeCookies = false,
                        allowRedirectCookies = false,
                        useBrowserNavigationHeaders = false,
                        useVideoFetchHeaders = false,
                        forceHttp1 = true,
                        forceNewConnection = true,
                        crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                    )
                }
                continue
            }
            return resp to currentProfile
        }
        return lastResp!! to lastProfile
    }

    private suspend fun openHttpCall(
        handle: ActiveDownloadHandle,
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long,
        rangeEnd: Long? = null,
        ifRange: String? = null,
        headerProfile: DownloadHeaderProfile = DownloadHeaderProfile(
            includeReferer = !referer.isNullOrBlank(),
            includeOrigin = false,
            includeCookies = true,
            useBrowserNavigationHeaders = false
        ),
        preloadedCookies: String? = null
    ): Response {
        val cookies = if (headerProfile.includeCookies) {
            preloadedCookies ?: runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        } else {
            null
        }
        val request = buildDownloadHttpRequest(
            url = url,
            userAgent = userAgent,
            referer = referer,
            cookies = cookies,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd,
            ifRange = ifRange,
            headerProfile = headerProfile
        )
        val baseClient = com.example.proxy.ProxyManager.getOkHttpClient(httpClient, forDownloads = true)
        val activeClient = when {
            headerProfile.forceHttp1 && headerProfile.forceNewConnection ->
                DownloadHttpCompat.http1FreshClientFor(baseClient)
            headerProfile.forceHttp1 ->
                DownloadHttpCompat.http1ClientFor(baseClient)
            else -> baseClient
        }
        val call = activeClient.newCall(request)
        handle.registerCall(call)
        if (!isHandleStillValid(handle) || !currentCoroutineContext().isActive) {
            runCatching { call.cancel() }
            handle.unregisterCall(call)
            throw CancellationException("Download paused or cancelled")
        }
        val job = currentCoroutineContext()[Job]
        val cancelWatcher = job?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { call.cancel() }
        }
        return try {
            call.execute()
        } catch (t: Throwable) {
            if (!headerProfile.forceHttp1 &&
                isHandleStillValid(handle) &&
                currentCoroutineContext().isActive &&
                DownloadHttpCompat.shouldRetryWithHttp1OnFailure(t)
            ) {
                cancelWatcher?.dispose()
                handle.unregisterCall(call)
                return openHttpCall(
                    handle = handle,
                    url = url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = rangeStart,
                    rangeEnd = rangeEnd,
                    ifRange = ifRange,
                    headerProfile = headerProfile.copy(forceHttp1 = true),
                    preloadedCookies = preloadedCookies
                )
            }
            throw t
        } finally {
            cancelWatcher?.dispose()
            handle.unregisterCall(call)
        }
    }

    private suspend fun markFailedIfActive(
        handle: ActiveDownloadHandle,
        item: DownloadItem,
        downloadedBytes: Long,
        reason: String
    ) {
        val lastPhaseLabel = DownloadPhaseTracker.get(item.id)?.phase?.label
        val classified = DownloadErrorClassifier.classifyException(RuntimeException(reason))
        val failed = item.copy(
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.FAILED,
            errorReason = reason,
            lastPhase = lastPhaseLabel,
            failureCategory = classified.category.name,
            recoveryHint = classified.recoveryHint
        )
        val wrote = runIfHandleActive(handle) {
            speedTracker.remove(item.id)
            DownloadPhaseTracker.clear(item.id)
            repository.updateProgress(
                id = item.id,
                downloadedBytes = downloadedBytes,
                totalBytes = item.totalBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.FAILED,
                localUri = item.localUri,
                errorReason = reason
            )
            repository.updateFailureMetadata(
                id = item.id,
                lastPhase = lastPhaseLabel,
                failureCategory = classified.category.name,
                recoveryHint = classified.recoveryHint
            )
        }
        if (wrote) {
            // Release the slot immediately after persisting FAILED so queued downloads start right away
            // without waiting for notifications, Main-thread toasts, or socket teardown.
            onDownloadSlotReleased(item.id, handle)
            cancelProgressNotification(item.id)
            postCompletionNotification(failed)
            notifyUser("Download failed: $reason")
        }
    }

    private suspend fun markFailed(item: DownloadItem, downloadedBytes: Long, reason: String) {
        val lastPhaseLabel = DownloadPhaseTracker.get(item.id)?.phase?.label
        val classified = DownloadErrorClassifier.classifyException(RuntimeException(reason))
        speedTracker.remove(item.id)
        DownloadPhaseTracker.clear(item.id)
        val failed = item.copy(
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.FAILED,
            errorReason = reason,
            lastPhase = lastPhaseLabel,
            failureCategory = classified.category.name,
            recoveryHint = classified.recoveryHint
        )
        repository.updateProgress(
            id = item.id,
            downloadedBytes = downloadedBytes,
            totalBytes = item.totalBytes,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.FAILED,
            localUri = item.localUri,
            errorReason = reason
        )
        repository.updateFailureMetadata(
            id = item.id,
            lastPhase = lastPhaseLabel,
            failureCategory = classified.category.name,
            recoveryHint = classified.recoveryHint
        )
        cancelProgressNotification(item.id)
        postCompletionNotification(failed)
        destinationsById.remove(item.id)
        cleanupIdleMutexes()
        notifyUser("Download failed: $reason")
    }

    private suspend fun notifyUser(message: String) {
        runCatching {
            withContext(Dispatchers.Main) {
                onStatusNotice(message)
            }
        }
    }

    private suspend fun handleDataUriDownload(
        id: String,
        fileName: String,
        dataUrl: String,
        mimeType: String,
        extension: String,
        targetDir: File = getDownloadsDirectory(appContext),
        targetDirectoryType: String? = Environment.DIRECTORY_DOWNLOADS,
        targetTreeUri: String? = null
    ): DownloadItem = withContext(Dispatchers.IO) {
        targetDir.mkdirs()
        val targetFile = File(targetDir, fileName)
        return@withContext runCatching {
            val commaIndex = dataUrl.indexOf(',')
            require(commaIndex > 0) { "Malformed data URI" }
            val meta = dataUrl.substring(5, commaIndex)
            val payload = dataUrl.substring(commaIndex + 1)
            val bytes = if (meta.contains(";base64", ignoreCase = true)) {
                Base64.decode(payload, Base64.DEFAULT)
            } else {
                URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8)
            }
            require(bytes.isNotEmpty()) { "Downloaded file was empty" }
            val detectedMime = com.example.webview.BlobDownloadHelper.detectMimeTypeFromMagicBytes(
                bytes,
                bytes.size.coerceAtMost(16)
            )
            val (resolvedMime, refinedName) = com.example.webview.BlobDownloadHelper.resolveBlobMimeAndFileName(
                rawFileName = fileName,
                declaredMime = mimeType,
                detectedMagicMime = detectedMime
            )
            val refinedExt = extractDownloadExtension(refinedName).ifBlank { extension }
            val refinedTargetFile = File(targetDir, refinedName)
            val effectiveDirType = targetDirectoryType?.takeIf { it.isNotBlank() } ?: Environment.DIRECTORY_DOWNLOADS
            val localUri = if (!targetTreeUri.isNullOrBlank()) {
                val created = writeBytesToSafTree(appContext, targetTreeUri, refinedName, resolvedMime, bytes)
                if (created != null) {
                    created.toString()
                } else {
                    refinedTargetFile.writeBytes(bytes)
                    Uri.fromFile(refinedTargetFile).toString()
                }
            } else {
                val mediaUri = writeBytesToVisibleMediaStoreEntry(
                    appContext,
                    effectiveDirType,
                    refinedName,
                    resolvedMime,
                    bytes
                )
                if (mediaUri != null) {
                    mediaUri.toString()
                } else {
                    refinedTargetFile.writeBytes(bytes)
                    Uri.fromFile(refinedTargetFile).toString()
                }
            }
            destinationsById.remove(id)
            val completed = DownloadItem(
                id = id,
                fileName = refinedName,
                url = dataUrl.take(256),
                totalBytes = bytes.size.toLong(),
                downloadedBytes = bytes.size.toLong(),
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = refinedExt,
                timestamp = System.currentTimeMillis(),
                systemDownloadId = -1L,
                localUri = localUri,
                mimeType = resolvedMime,
                status = DownloadStatus.COMPLETED
            )
            repository.upsert(completed)
            postCompletionNotification(completed)
            notifyUser("Downloaded $refinedName")
            completed
        }.getOrElse { err ->
            destinationsById.remove(id)
            val failed = DownloadItem(
                id = id,
                fileName = fileName,
                url = dataUrl.take(256),
                totalBytes = 0L,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = extension,
                timestamp = System.currentTimeMillis(),
                systemDownloadId = -1L,
                mimeType = mimeType,
                status = DownloadStatus.FAILED,
                errorReason = err.message ?: "Failed to decode file"
            )
            repository.upsert(failed)
            postCompletionNotification(failed)
            notifyUser("Download failed: ${failed.errorReason}")
            failed
        }
    }

    suspend fun syncActiveDownloads(): Boolean {
        val active = repository.getActiveOnce()
        val hasWaiting = synchronized(jobLock) { waitingQueue.isNotEmpty() }
        return active.isNotEmpty() || activeHandles.isNotEmpty() || hasWaiting
    }

    private fun computeSpeed(id: String, downloadedBytes: Long, nowMs: Long): Long {
        val prev = speedTracker[id]
        if (prev == null) {
            speedTracker[id] = SpeedSample(downloadedBytes, nowMs, 0L)
            return 0L
        }
        val elapsedMs = nowMs - prev.timestampMs
        if (elapsedMs < 200L) return prev.speedBytesPerSec
        val deltaBytes = (downloadedBytes - prev.bytes).coerceAtLeast(0L)
        if (deltaBytes == 0L && elapsedMs >= 2_500L) {
            speedTracker[id] = SpeedSample(downloadedBytes, nowMs, 0L)
            return 0L
        }
        val instantSpeed = (deltaBytes * 1000L) / elapsedMs
        val smoothed = if (prev.speedBytesPerSec > 0L) {
            ((prev.speedBytesPerSec * 3L) + instantSpeed) / 4L
        } else {
            instantSpeed
        }
        speedTracker[id] = SpeedSample(downloadedBytes, nowMs, smoothed)
        return smoothed
    }

    suspend fun pauseOrResume(item: DownloadItem) {
        pauseOrResumeById(item.id, item)
    }

    /**
     * Signals an active live HLS recording to stop polling and finalize a playable MP4
     * without aborting the muxer.
     */
    suspend fun stopAndSaveLiveDownload(downloadId: String) {
        val handle = synchronized(jobLock) { activeHandles[downloadId] } ?: return
        handle.stopAndSaveLive.set(true)
        _liveRecordingIdsFlow.value = _liveRecordingIdsFlow.value - downloadId
    }

    suspend fun pauseOrResumeById(downloadId: String, fallbackItem: DownloadItem? = null) {
        userTouchedIds.add(downloadId)
        controlMutexFor(downloadId).withLock {
            val current = repository.getById(downloadId) ?: fallbackItem ?: return
            if (current.isCompleted) return
        val hasActiveOrQueued = synchronized(jobLock) {
            activeHandles.containsKey(downloadId) || waitingQueue.any { it.item.id == downloadId }
        }
        val shouldPause = hasActiveOrQueued ||
            current.status == DownloadStatus.RUNNING ||
            current.status == DownloadStatus.QUEUED ||
            current.isDownloading
        if (shouldPause) {
            pauseLocked(current)
        } else {
            resumeLocked(current)
        }
        }
    }

    private suspend fun pauseLocked(item: DownloadItem, dispatchNext: Boolean = true) {
        userTouchedIds.add(item.id)
        stopActiveHandle(item.id, awaitCompletionMs = 600L, dispatchNext = dispatchNext)
        if (item.systemDownloadId > 0L) {
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            runCatching { dm?.remove(item.systemDownloadId) }
        }
        speedTracker.remove(item.id)
        cancelProgressNotification(item.id)
        val dir = getDownloadsDirectoryForType(appContext, destinationsById[item.id]?.directoryType)
        val latestSnapshot = repository.getById(item.id) ?: item
        val partLen = downloadedBytesOnTarget(appContext, latestSnapshot, dir)
        progressMutexFor(item.id).withLock {
            val latest = repository.getById(item.id) ?: item
            if (latest.isCompleted) return
            val savedBytes = maxOf(latest.downloadedBytes, item.downloadedBytes, partLen)
            val savedTotal = maxOf(latest.totalBytes, item.totalBytes)
            repository.updateProgress(
                id = item.id,
                downloadedBytes = savedBytes,
                totalBytes = savedTotal,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.PAUSED,
                localUri = latest.localUri,
                errorReason = null
            )
            repository.updateSystemDownloadId(item.id, -1L, DownloadStatus.PAUSED, false)
        }
    }

    suspend fun retryOrResume(item: DownloadItem) {
        userTouchedIds.add(item.id)
        controlMutexFor(item.id).withLock {
            val current = repository.getById(item.id) ?: item
            if (current.isCompleted) return
            resumeLocked(current)
        }
    }

    suspend fun startNowById(downloadId: String, fallbackItem: DownloadItem? = null) {
        userTouchedIds.add(downloadId)
        if (waitForWifiIds.remove(downloadId)) {
            persistAndPublishTurtleState()
        }
        controlMutexFor(downloadId).withLock {
            val current = repository.getById(downloadId) ?: fallbackItem ?: return
            if (current.isCompleted) return

            if (current.url.startsWith("data:", ignoreCase = true)) {
                handleDataUriDownload(current.id, current.fileName, current.url, current.mimeType, current.extension)
                return
            }
            if (!current.url.startsWith("http://", ignoreCase = true) &&
                !current.url.startsWith("https://", ignoreCase = true)
            ) {
                markFailed(current, current.downloadedBytes, "Unable to start download")
                return
            }

            var queuedReq: QueuedDownloadRequest? = null
            var alreadyRunning = false
            synchronized(jobLock) {
                val iter = waitingQueue.iterator()
                while (iter.hasNext()) {
                    val req = iter.next()
                    if (req.item.id == downloadId) {
                        queuedReq = req
                        iter.remove()
                    }
                }
                alreadyRunning = activeHandles.containsKey(downloadId) && current.status == DownloadStatus.RUNNING
            }
            if (alreadyRunning) return

            val baseItem = queuedReq?.item ?: current
            val dir = getDownloadsDirectoryForType(appContext, destinationsById[downloadId]?.directoryType)
            val partLen = downloadedBytesOnTarget(appContext, baseItem, dir)
            val resumedBytes = maxOf(baseItem.downloadedBytes, partLen)
            val updatedItem = baseItem.copy(
                downloadedBytes = resumedBytes,
                systemDownloadId = -1L,
                isDownloading = true,
                status = DownloadStatus.QUEUED,
                speedBytesPerSec = 0L,
                errorReason = null
            )
            speedTracker.remove(downloadId)
            progressMutexFor(downloadId).withLock {
                repository.upsert(updatedItem)
                postProgressNotification(updatedItem)
            }

            val reqToRun = QueuedDownloadRequest(
                item = updatedItem,
                userAgent = queuedReq?.userAgent ?: updatedItem.userAgent,
                contentDisposition = queuedReq?.contentDisposition,
                referer = queuedReq?.referer ?: updatedItem.referer,
                onlyIfNotUserTouched = false
            )
            var handleToAbort: ActiveDownloadHandle? = null
            val newHandle = ActiveDownloadHandle(id = downloadId)
            val job: Job
            synchronized(jobLock) {
                handleToAbort = activeHandles.put(downloadId, newHandle)
                job = scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        executeHttpDownload(
                            handle = newHandle,
                            initialItem = reqToRun.item,
                            userAgent = reqToRun.userAgent,
                            contentDisposition = reqToRun.contentDisposition,
                            referer = reqToRun.referer
                        )
                    } finally {
                        onDownloadSlotReleased(downloadId, newHandle)
                    }
                }
                newHandle.job = job
            }
            handleToAbort?.let { abortHandleAsync(it) }
            job.start()
            syncForegroundDownloadService(updatedItem)
            notifyUser("Downloading ${updatedItem.fileName}")
        }
    }

    suspend fun prioritizeQueuedDownload(downloadId: String): Boolean {
        var prioritizedReq: QueuedDownloadRequest? = null
        var topTimestamp = System.currentTimeMillis()
        synchronized(jobLock) {
            val idx = waitingQueue.indexOfFirst { it.item.id == downloadId }
            if (idx >= 0) {
                val list = waitingQueue.toMutableList()
                val req = list.removeAt(idx)
                val maxExistingTs = list.maxOfOrNull { it.item.timestamp } ?: 0L
                topTimestamp = maxOf(System.currentTimeMillis(), maxExistingTs + 1L)
                val updatedReq = req.copy(
                    item = req.item.copy(
                        timestamp = topTimestamp,
                        errorReason = "Next in queue"
                    )
                )
                waitingQueue.clear()
                waitingQueue.addLast(updatedReq)
                list.forEach { waitingQueue.addLast(it) }
                prioritizedReq = updatedReq
            }
        }
        val moved = prioritizedReq ?: return false
        progressMutexFor(downloadId).withLock {
            val latest = repository.getById(downloadId)
            if (latest != null && !latest.isCompleted && latest.status == DownloadStatus.QUEUED) {
                repository.upsert(
                    latest.copy(
                        timestamp = topTimestamp,
                        errorReason = "Next in queue"
                    )
                )
            } else {
                repository.upsert(moved.item)
            }
        }
        return true
    }

    suspend fun updateUrlAndRetry(downloadId: String, newUrl: String) {
        val trimmed = newUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            notifyUser("Please enter a valid http or https link")
            return
        }
        userTouchedIds.add(downloadId)
        autoRefreshedLinkIds.remove(downloadId)
        controlMutexFor(downloadId).withLock {
            val current = repository.getById(downloadId) ?: return
            if (current.isCompleted) return
            val updated = current.copy(
                url = trimmed,
                errorReason = null,
                lastPhase = null,
                failureCategory = null,
                recoveryHint = null
            )
            repository.upsert(updated)
            resumeLocked(updated)
        }
    }

    private suspend fun resumeLocked(item: DownloadItem) {
        if (item.isCompleted) return
        userTouchedIds.add(item.id)
        stopActiveHandle(item.id, awaitCompletionMs = 600L, dispatchNext = false)
        speedTracker.remove(item.id)

        if (item.url.startsWith("data:", ignoreCase = true)) {
            handleDataUriDownload(item.id, item.fileName, item.url, item.mimeType, item.extension)
            return
        }
        if (!item.url.startsWith("http://", ignoreCase = true) &&
            !item.url.startsWith("https://", ignoreCase = true)
        ) {
            markFailed(item, item.downloadedBytes, "Unable to restart download")
            return
        }

        if (!item.directoryType.isNullOrBlank() || !item.treeUri.isNullOrBlank()) {
            destinationsById[item.id] = DownloadDestination(item.directoryType, item.treeUri)
        }
        val dest = resolveDestination(item.id, item)
        val dir = getDownloadsDirectoryForType(appContext, dest.directoryType)
        val partLen = downloadedBytesOnTarget(appContext, item, dir)
        val resumedBytes = maxOf(item.downloadedBytes, partLen)
        val queued = item.copy(
            downloadedBytes = resumedBytes,
            systemDownloadId = -1L,
            isDownloading = true,
            status = DownloadStatus.QUEUED,
            speedBytesPerSec = 0L,
            errorReason = null
        )
        progressMutexFor(item.id).withLock {
            repository.upsert(queued)
        }
        val startedImmediately = enqueueOrStartHttpDownload(queued, item.userAgent, null, item.referer)
        if (!startedImmediately) {
            postProgressNotification(queued)
        }
        notifyUser(
            if (startedImmediately) "Downloading ${queued.fileName}"
            else "Queued ${queued.fileName}"
        )
    }

    suspend fun pauseAll() {
        val activeIds = buildSet {
            repository.getAllOnce()
                .filter {
                    !it.isCompleted && (
                        it.status == DownloadStatus.RUNNING ||
                            it.status == DownloadStatus.QUEUED ||
                            it.isDownloading
                        )
                }
                .forEach { add(it.id) }
            synchronized(jobLock) {
                addAll(activeHandles.keys)
                waitingQueue.forEach { add(it.item.id) }
                waitingQueue.clear()
            }
        }
        if (activeIds.isNotEmpty()) {
            coroutineScope {
                activeIds.map { id ->
                    async { pauseByIdInternal(id, dispatchNext = false) }
                }.awaitAll()
            }
        }
    }

    suspend fun resumeAll() {
        val items = repository.getAllOnce()
            .filter { !it.isCompleted && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) }
        items.forEach { retryOrResume(it) }
    }

    suspend fun retryAllFailed() {
        val items = repository.getAllOnce()
            .filter { !it.isCompleted && it.status == DownloadStatus.FAILED }
        items.forEach { retryOrResume(it) }
    }

    suspend fun pauseById(downloadId: String) {
        pauseByIdInternal(downloadId, dispatchNext = true)
    }

    private suspend fun pauseByIdInternal(downloadId: String, dispatchNext: Boolean) {
        userTouchedIds.add(downloadId)
        controlMutexFor(downloadId).withLock {
            val current = repository.getById(downloadId) ?: return
            if (current.isCompleted) return
            val hasActiveOrQueued = synchronized(jobLock) {
                activeHandles.containsKey(downloadId) || waitingQueue.any { it.item.id == downloadId }
            }
            if (hasActiveOrQueued || current.isDownloading || current.status == DownloadStatus.RUNNING || current.status == DownloadStatus.QUEUED) {
                pauseLocked(current, dispatchNext = dispatchNext)
            }
        }
    }

    suspend fun cancelDownloadById(downloadId: String) {
        val current = repository.getById(downloadId) ?: return
        deleteDownload(current)
    }

    suspend fun deleteDownload(item: DownloadItem) {
        userTouchedIds.add(item.id)
        controlMutexFor(item.id).withLock {
            stopActiveHandle(item.id, awaitCompletionMs = 600L, dispatchNext = true)
            if (item.systemDownloadId > 0L) {
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                runCatching { dm?.remove(item.systemDownloadId) }
            }
            speedTracker.remove(item.id)
            clearStreamHintFor(item.id)
            clearTurtleStateFor(item.id)
            cancelAllNotificationsForItem(item.id)
            deleteLocalFileIfOwned(item)
            progressMutexFor(item.id).withLock {
                repository.deleteById(item.id)
            }
        }
        cleanupIdleMutexes()
    }

    suspend fun removeFromList(item: DownloadItem) {
        userTouchedIds.add(item.id)
        controlMutexFor(item.id).withLock {
            if (!item.isCompleted) {
                stopActiveHandle(item.id, awaitCompletionMs = 600L, dispatchNext = true)
            }
            destinationsById.remove(item.id)
            streamSelectionsById.remove(item.id)
            clearStreamHintFor(item.id)
            speedTracker.remove(item.id)
            clearTurtleStateFor(item.id)
            cancelAllNotificationsForItem(item.id)
            progressMutexFor(item.id).withLock {
                repository.deleteById(item.id)
            }
        }
        cleanupIdleMutexes()
    }

    suspend fun clearCompleted() {
        val completed = repository.getAllOnce().filter { it.isCompleted }
        completed.forEach {
            cancelAllNotificationsForItem(it.id)
            speedTracker.remove(it.id)
            destinationsById.remove(it.id)
            streamSelectionsById.remove(it.id)
            clearStreamHintFor(it.id, persist = false)
            clearTurtleStateFor(it.id, persist = false)
        }
        persistStreamHints()
        persistAndPublishTurtleState()
        repository.deleteCompleted()
        cleanupIdleMutexes()
    }

    suspend fun clearAll(deleteCompletedFiles: Boolean = false) {
        synchronized(jobLock) {
            waitingQueue.clear()
        }
        val all = repository.getAllOnce()
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        all.forEach { item ->
            userTouchedIds.add(item.id)
            controlMutexFor(item.id).withLock {
                stopActiveHandle(item.id, awaitCompletionMs = 300L, dispatchNext = false)
                if (item.systemDownloadId > 0L) {
                    runCatching { dm?.remove(item.systemDownloadId) }
                }
                destinationsById.remove(item.id)
                streamSelectionsById.remove(item.id)
                clearStreamHintFor(item.id, persist = false)
                speedTracker.remove(item.id)
                clearTurtleStateFor(item.id, persist = false)
                cancelAllNotificationsForItem(item.id)
                if (!item.isCompleted || deleteCompletedFiles) {
                    deleteLocalFileIfOwned(item)
                }
            }
        }
        persistStreamHints()
        persistAndPublishTurtleState()
        repository.deleteAll()
        cleanupIdleMutexes()
    }

    private fun deleteLocalFileIfOwned(item: DownloadItem) {
        val dest = destinationsById.remove(item.id)
        runCatching {
            val dir = getDownloadsDirectoryForType(appContext, dest?.directoryType)
            val uriString = item.localUri
            if (!uriString.isNullOrBlank()) {
                val parsed = Uri.parse(uriString)
                when {
                    parsed.scheme == "file" && parsed.path != null -> File(parsed.path!!).delete()
                    parsed.scheme == "content" -> runCatching {
                        val deletedDoc = runCatching {
                            DocumentsContract.deleteDocument(appContext.contentResolver, parsed)
                        }.getOrDefault(false)
                        if (!deletedDoc) {
                            appContext.contentResolver.delete(parsed, null, null)
                        }
                    }
                }
            }
            val fallback = File(dir, item.fileName)
            if (fallback.exists()) fallback.delete()
            val part = partFileFor(dir, item.fileName)
            if (part.exists()) part.delete()
            cleanupMultiThreadTempFiles(appContext, item.id, dir, item.fileName)
            hlsWorkDirFor(dir, item.id).deleteRecursively()
        }
    }

    @SuppressLint("MissingPermission", "NotificationPermission")
    fun postProgressNotification(item: DownloadItem) {
        if (!canPostNotifications(appContext)) return
        ensureNotificationChannels(appContext)
        val percent = if (item.totalBytes > 0L) {
            ((item.downloadedBytes * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val waitReasonCheck = item.errorReason?.takeIf {
            it == CONNECTION_WAIT_REASON || it == "Waiting for Wi-Fi"
        }
        val notifyNow = System.currentTimeMillis()
        val notifySig = "$percent|${waitReasonCheck.orEmpty()}|${item.totalBytes > 0L}"
        val prevNotifyTime = lastProgressNotifyTimeMs[item.id] ?: 0L
        val prevNotifySig = lastProgressNotifySignature[item.id]
        val isBoundaryUpdate = prevNotifyTime == 0L || percent >= 100 || waitReasonCheck != null && prevNotifySig != notifySig
        if (!isBoundaryUpdate && (notifyNow - prevNotifyTime) < 750L) {
            return
        }
        lastProgressNotifyTimeMs[item.id] = notifyNow
        lastProgressNotifySignature[item.id] = notifySig
        val indeterminate = item.totalBytes <= 0L
        val sizeText = if (!indeterminate) {
            "${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}"
        } else {
            formatBytes(item.downloadedBytes)
        }
        val etaSeconds = if (!indeterminate && item.speedBytesPerSec > 0L) {
            (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L) / item.speedBytesPerSec
        } else {
            0L
        }
        val etaText = if (etaSeconds > 0L) {
            val hours = etaSeconds / 3600L
            val minutes = (etaSeconds % 3600L) / 60L
            val seconds = etaSeconds % 60L
            when {
                hours > 0L -> "${hours}h ${minutes}m"
                minutes > 0L -> "${minutes}m ${seconds}s"
                else -> "${seconds}s"
            }
        } else {
            ""
        }
        val waitReason = item.errorReason?.takeIf {
            it == CONNECTION_WAIT_REASON || it == "Waiting for Wi-Fi"
        }
        val statusText = when {
            waitReason != null && item.downloadedBytes > 0L -> "$waitReason • $sizeText"
            waitReason != null -> waitReason
            etaText.isNotEmpty() -> "$sizeText • $etaText"
            else -> sizeText
        }

        val pauseIntent = buildNotificationActionPendingIntent(
            context = appContext,
            action = ACTION_NOTIFICATION_PAUSE,
            downloadId = item.id,
            requestCode = progressNotificationId(item.id) xor 0x1111
        )
        val cancelIntent = buildNotificationActionPendingIntent(
            context = appContext,
            action = ACTION_NOTIFICATION_CANCEL,
            downloadId = item.id,
            requestCode = progressNotificationId(item.id) xor 0x2222
        )

        val remoteViews = RemoteViews(appContext.packageName, R.layout.notification_download_progress).apply {
            setTextViewText(R.id.dl_notif_filename, item.fileName)
            setTextViewText(R.id.dl_notif_size, if (waitReason != null) statusText else sizeText)
            setTextViewText(R.id.dl_notif_eta, if (waitReason != null) "" else etaText)
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(statusText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setGroup(GROUP_KEY_DOWNLOADS)
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setContentIntent(buildOpenDownloadsPendingIntent(appContext, item.id.hashCode()))
            .addAction(android.R.drawable.ic_media_pause, "Pause", pauseIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
            .build()

        if (!isReleased.get()) {
            runCatching {
                NotificationManagerCompat.from(appContext)
                    .notify(progressNotificationId(item.id), notification)
            }
            syncForegroundDownloadService(item)
        }
    }

    @SuppressLint("MissingPermission", "NotificationPermission")
    fun postCompletionNotification(item: DownloadItem) {
        if (!canPostNotifications(appContext)) return
        ensureNotificationChannels(appContext)
        val isSuccess = item.status == DownloadStatus.COMPLETED || item.isCompleted
        val title = if (isSuccess) "Download complete" else "Download failed"
        val sizeText = formatBytes(maxOf(item.totalBytes, item.downloadedBytes))
        val text = if (isSuccess) {
            "${item.fileName} ($sizeText)"
        } else {
            "${item.fileName}${item.errorReason?.let { " • $it" } ?: ""}"
        }
        val intent = if (isSuccess) {
            buildOpenFilePendingIntent(appContext, item) ?: buildOpenDownloadsPendingIntent(appContext, item.id.hashCode())
        } else {
            buildOpenDownloadsPendingIntent(appContext, item.id.hashCode())
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_COMPLETE_ID)
            .setSmallIcon(
                if (isSuccess) android.R.drawable.stat_sys_download_done
                else android.R.drawable.stat_notify_error
            )
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOngoing(false)
            .setProgress(0, 0, false)
            .setContentIntent(intent)
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(completionNotificationId(item.id), notification)
        }
    }

    private fun cancelProgressNotification(id: String) {
        lastProgressNotifyTimeMs.remove(id)
        lastProgressNotifySignature.remove(id)
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(progressNotificationId(id))
        }
    }

    private fun cancelAllNotificationsForItem(id: String) {
        lastProgressNotifyTimeMs.remove(id)
        lastProgressNotifySignature.remove(id)
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(progressNotificationId(id))
            NotificationManagerCompat.from(appContext).cancel(completionNotificationId(id))
        }
    }

    companion object {
        const val BROWSON_FOLDER_NAME = "Browson"
        const val UNLIMITED_CONCURRENT_DOWNLOADS = 0
        const val DEFAULT_MAX_CONCURRENT_DOWNLOADS = 3
        val CONCURRENT_DOWNLOAD_OPTIONS: List<Int> = listOf(1, 2, 3, 4, 6, 8, 10, UNLIMITED_CONCURRENT_DOWNLOADS)

        const val MIN_MULTI_THREAD_COUNT = 1
        const val MAX_MULTI_THREAD_COUNT = 4
        const val DEFAULT_MULTI_THREAD_ENABLED = true
        const val DEFAULT_MULTI_THREAD_COUNT = 4
        const val MULTI_THREAD_MIN_SIZE_BYTES = 64L * 1024L
        private const val MULTI_THREAD_MAX_SEGMENT_RETRIES = 5
        private const val MULTI_THREAD_META_PERSIST_INTERVAL_MS = 3_000L
        private const val DIRECT_WRITE_BUFFER_BYTES = 256 * 1024
        private const val DIRECT_FLUSH_INTERVAL_MS = 1_000L
        private val multiThreadMetaLock = Any()

        const val UNLIMITED_SPEED_LIMIT_KBPS = DownloadBandwidthLimiter.UNLIMITED_KBPS
        const val TURTLE_MODE_SPEED_LIMIT_KBPS = DownloadBandwidthLimiter.TURTLE_MODE_KBPS
        const val MIN_SLIDER_SPEED_LIMIT_KBPS = DownloadBandwidthLimiter.MIN_SLIDER_LIMIT_KBPS
        const val MAX_SLIDER_SPEED_LIMIT_KBPS = DownloadBandwidthLimiter.MAX_SLIDER_LIMIT_KBPS
        const val SLIDER_STEP_SPEED_LIMIT_KBPS = DownloadBandwidthLimiter.SLIDER_STEP_KBPS
        private const val TURTLE_PREFS_NAME = "browson_download_turtle_prefs"
        private const val KEY_TURTLE_IDS = "turtle_mode_ids"
        private const val KEY_TURTLE_EXCLUDED_IDS = "turtle_excluded_ids"
        private const val KEY_WAIT_FOR_WIFI_IDS = "wait_for_wifi_ids"
        private const val KEY_PER_FILE_SPEED_LIMITS = "per_file_speed_limits_kbps"
        private const val KEY_DOWNLOAD_STREAM_HINTS = "download_stream_hints"
        const val WAIT_FOR_WIFI_REASON = "Waiting for Wi-Fi"
        val SPEED_LIMIT_OPTIONS_KBPS: List<Int> = DownloadBandwidthLimiter.SPEED_LIMIT_OPTIONS_KBPS
        val SETTINGS_SPEED_LIMIT_OPTIONS_KBPS: List<Int> = DownloadBandwidthLimiter.SETTINGS_SPEED_LIMIT_OPTIONS_KBPS

        fun sanitizeConcurrentDownloadsLimit(limit: Int): Int {
            if (limit <= 0) return UNLIMITED_CONCURRENT_DOWNLOADS
            return if (limit in CONCURRENT_DOWNLOAD_OPTIONS) limit else limit.coerceIn(1, 10)
        }

        fun formatConcurrentDownloadsLabel(limit: Int): String {
            val sanitized = sanitizeConcurrentDownloadsLimit(limit)
            return if (sanitized == UNLIMITED_CONCURRENT_DOWNLOADS) "Unlimited" else sanitized.toString()
        }

        fun sanitizeMultiThreadCount(count: Int): Int =
            count.coerceIn(MIN_MULTI_THREAD_COUNT, MAX_MULTI_THREAD_COUNT)

        fun sanitizeDownloadSpeedLimitKbps(kbps: Int): Int =
            DownloadBandwidthLimiter.sanitizeKbps(kbps)

        fun formatSpeedLimitLabel(kbps: Int): String =
            DownloadBandwidthLimiter.formatLimitLabel(kbps)

        const val CHANNEL_PROGRESS_ID = "browson_downloads_progress"
        const val CHANNEL_COMPLETE_ID = "browson_downloads_complete"
        const val GROUP_KEY_DOWNLOADS = "com.example.downloads.GROUP_DOWNLOADS"
        const val EXTRA_OPEN_DOWNLOADS = "com.example.EXTRA_OPEN_DOWNLOADS"
        const val EXTRA_DOWNLOAD_ID = "com.example.EXTRA_DOWNLOAD_ID"
        const val ACTION_NOTIFICATION_PAUSE = "com.example.DOWNLOAD_ACTION_PAUSE"
        const val ACTION_NOTIFICATION_CANCEL = "com.example.DOWNLOAD_ACTION_CANCEL"
        const val CONNECTION_WAIT_REASON = "Waiting for connection"

        @Volatile
        private var activeManagerRef: WeakReference<BrowserDownloadManager>? = null

        internal fun activeInstance(): BrowserDownloadManager? = activeManagerRef?.get()

        fun dispatchNotificationAction(action: String, downloadId: String): Boolean {
            val mgr = activeManagerRef?.get() ?: return false
            if (mgr.isReleased.get()) return false
            mgr.scope.launch {
                runCatching {
                    when (action) {
                        ACTION_NOTIFICATION_PAUSE -> mgr.pauseById(downloadId)
                        ACTION_NOTIFICATION_CANCEL -> mgr.cancelDownloadById(downloadId)
                    }
                }
            }
            return true
        }

        fun availableStorageBytes(dir: File): Long {
            return runCatching {
                val target = if (dir.exists()) dir else (dir.parentFile ?: dir)
                StatFs(target.absolutePath).availableBytes
            }.getOrDefault(-1L)
        }

        fun hasEnoughStorageSpace(dir: File, requiredBytes: Long): Boolean {
            if (requiredBytes <= 0L) return true
            val available = availableStorageBytes(dir)
            if (available <= 0L) return true
            return requiredBytes <= available
        }

        private fun buildNotificationActionPendingIntent(
            context: Context,
            action: String,
            downloadId: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, DownloadNotificationActionReceiver::class.java).apply {
                this.action = action
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        suspend fun computeFileSha256(context: Context, item: DownloadItem): String? =
            withContext(Dispatchers.IO) {
                runCatching {
                    val digest = MessageDigest.getInstance("SHA-256")
                    val buffer = ByteArray(64 * 1024)
                    val parsed = item.localUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it.trim()) }
                    val fileCandidate = when {
                        parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
                        else -> File(getDownloadsDirectory(context), item.fileName)
                    }
                    when {
                        parsed?.scheme == "content" -> {
                            context.contentResolver.openInputStream(parsed)?.use { input ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    digest.update(buffer, 0, read)
                                }
                            } ?: return@runCatching null
                        }
                        fileCandidate.exists() && fileCandidate.isFile -> {
                            fileCandidate.inputStream().use { input ->
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read <= 0) break
                                    digest.update(buffer, 0, read)
                                }
                            }
                        }
                        else -> return@runCatching null
                    }
                    digest.digest().joinToString("") { "%02x".format(it) }
                }.getOrNull()
            }

        private const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val sharedDefaultHttpClient: OkHttpClient by lazy {
            val dispatcher = okhttp3.Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            }
            OkHttpClient.Builder()
                .dispatcher(dispatcher)
                .connectionPool(okhttp3.ConnectionPool(24, 3L, TimeUnit.MINUTES))
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .pingInterval(25, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .dns(com.example.network.WebViewDnsResolver.okHttpDns)
                .addNetworkInterceptor(DownloadHttpCompat.redirectCookieInterceptor)
                .build()
        }

        fun defaultHttpClient(): OkHttpClient = sharedDefaultHttpClient

        private fun partFileFor(dir: File, fileName: String): File = File(dir, "$fileName.part")
        private fun multiThreadStateFileFor(context: Context, downloadId: String): File {
            val stateDir = File(context.noBackupFilesDir, "mt_state").apply { mkdirs() }
            return File(stateDir, "$downloadId.mt")
        }
        private fun hlsWorkDirFor(dir: File, downloadId: String): File = File(dir, ".hls_work_$downloadId")

        private fun downloadedBytesOnTarget(context: Context, item: DownloadItem, dir: File): Long {
            val mtMeta = readMultiThreadMetadata(multiThreadStateFileFor(context, item.id))
            if (mtMeta != null && mtMeta.progress.isNotEmpty()) {
                return mtMeta.progress.sum()
            }
            val uriStr = item.localUri?.takeIf { it.isNotBlank() }
            if (uriStr != null) {
                val uriSize = queryUriSize(context, Uri.parse(uriStr))
                if (uriSize > 0L) return uriSize
            }
            val directFile = File(dir, item.fileName)
            if (directFile.exists() && directFile.isFile && directFile.length() > 0L) {
                return directFile.length()
            }
            return partFileFor(dir, item.fileName).takeIf { it.exists() }?.length() ?: 0L
        }

        private fun cleanupMultiThreadTempFiles(
            context: Context,
            downloadId: String,
            dir: File,
            fileName: String
        ) {
            runCatching {
                val stateFile = multiThreadStateFileFor(context, downloadId)
                stateFile.delete()
                File(stateFile.parentFile, "${stateFile.name}.tmp").delete()
                File(dir, "$fileName.mt").delete()
                dir.listFiles { f -> f.name.startsWith("$fileName.part.seg") }
                    ?.forEach { runCatching { it.delete() } }
            }
        }

        private fun writeBufferAtOffset(
            channel: FileChannel,
            buffer: ByteArray,
            length: Int,
            startPos: Long
        ) {
            val byteBuf = ByteBuffer.wrap(buffer, 0, length)
            var offset = startPos
            while (byteBuf.hasRemaining()) {
                val written = channel.write(byteBuf, offset)
                if (written <= 0) throw IOException("Failed to write segment chunk")
                offset += written
            }
        }

        private fun buildSegments(totalBytes: Long, threadCount: Int): List<DownloadSegment> {
            val effectiveThreads = sanitizeMultiThreadCount(threadCount)
                .coerceAtMost(totalBytes.coerceAtLeast(1L).toInt())
                .coerceAtLeast(1)
            val baseSize = totalBytes / effectiveThreads
            val segments = ArrayList<DownloadSegment>(effectiveThreads)
            var cursor = 0L
            for (i in 0 until effectiveThreads) {
                val end = if (i == effectiveThreads - 1) totalBytes - 1L else (cursor + baseSize - 1L)
                segments.add(DownloadSegment(index = i, start = cursor, end = end))
                cursor = end + 1L
            }
            return segments
        }

        private fun writeMultiThreadMetadata(file: File, meta: MultiThreadMeta) {
            synchronized(multiThreadMetaLock) {
                file.parentFile?.mkdirs()
                val arr = JSONArray()
                meta.segments.forEach { seg ->
                    arr.put(
                        JSONObject()
                            .put("index", seg.index)
                            .put("start", seg.start)
                            .put("end", seg.end)
                    )
                }
                val progressArr = JSONArray()
                meta.progress.forEach { progressArr.put(it) }
                val root = JSONObject()
                    .put("totalBytes", meta.totalBytes)
                    .put("segments", arr)
                    .put("progress", progressArr)
                meta.targetLocalUri?.let { root.put("targetLocalUri", it) }
                meta.etag?.let { root.put("etag", it) }
                meta.lastModified?.let { root.put("lastModified", it) }
                val payload = root.toString().toByteArray(Charsets.UTF_8)
                val tmpFile = File(file.parentFile, "${file.name}.tmp")
                try {
                    java.io.FileOutputStream(tmpFile).use { fos ->
                        fos.write(payload)
                        fos.flush()
                        runCatching { fos.fd.sync() }
                    }
                    if (!tmpFile.renameTo(file)) {
                        file.delete()
                        if (!tmpFile.renameTo(file)) {
                            file.writeBytes(payload)
                            tmpFile.delete()
                        }
                    }
                } catch (_: IOException) {
                    runCatching { tmpFile.delete() }
                    file.writeBytes(payload)
                }
            }
        }

        private fun readMultiThreadMetadata(file: File): MultiThreadMeta? {
            if (!file.exists()) return null
            return runCatching {
                val root = JSONObject(file.readText())
                val total = root.optLong("totalBytes", -1L)
                val arr = root.optJSONArray("segments") ?: return@runCatching null
                val segs = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val idx = obj.optInt("index", -1)
                        val start = obj.optLong("start", -1L)
                        val end = obj.optLong("end", -1L)
                        if (idx >= 0 && start >= 0L && end >= start) {
                            add(DownloadSegment(idx, start, end))
                        }
                    }
                }
                val progressArr = root.optJSONArray("progress")
                val progress = if (progressArr != null) {
                    List(segs.size) { i ->
                        progressArr.optLong(i, 0L).coerceIn(0L, segs[i].expectedLength)
                    }
                } else {
                    List(segs.size) { 0L }
                }
                val targetUri = root.optString("targetLocalUri", "").takeIf { it.isNotBlank() }
                val etag = root.optString("etag", "").takeIf { it.isNotBlank() }
                val lastMod = root.optString("lastModified", "").takeIf { it.isNotBlank() }
                if (total > 0L && segs.isNotEmpty()) {
                    MultiThreadMeta(total, segs, targetUri, progress, etag, lastMod)
                } else {
                    null
                }
            }.getOrNull()
        }

        private fun parseContentRangeTotal(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx + 1 >= header.length) return -1L
            return header.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
        }

        private fun parseContentRangeStart(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val rangePart = header.substringAfter(' ', "").substringBefore('/').trim()
            val dashIdx = rangePart.indexOf('-')
            if (dashIdx <= 0) return -1L
            return rangePart.substring(0, dashIdx).trim().toLongOrNull() ?: -1L
        }

        private fun parseContentRangeEnd(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val rangePart = header.substringAfter(' ', "").substringBefore('/').trim()
            val dashIdx = rangePart.indexOf('-')
            if (dashIdx < 0 || dashIdx + 1 >= rangePart.length) return -1L
            return rangePart.substring(dashIdx + 1).trim().toLongOrNull() ?: -1L
        }

        private fun parseRetryAfterMillis(header: String?): Long? {
            val raw = header?.trim().orEmpty()
            if (raw.isEmpty()) return null
            val seconds = raw.toLongOrNull() ?: return null
            return if (seconds > 0L) seconds * 1000L else null
        }

        private fun friendlyNetworkError(e: Exception): String = when (e) {
            is UnknownHostException -> "No internet connection"
            is SocketTimeoutException -> "Connection timed out"
            is IOException -> e.message?.takeIf { it.isNotBlank() }?.take(60) ?: "Network error"
            else -> e.message?.takeIf { it.isNotBlank() }?.take(60) ?: "Download failed"
        }

        internal fun isNetworkConnected(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }.getOrDefault(true)
        }

        private suspend fun awaitNetworkConnected(
            context: Context,
            isStillActive: () -> Boolean,
            onRegisterWaiter: ((() -> Unit) -> Unit)? = null,
            onUnregisterWaiter: ((() -> Unit) -> Unit)? = null
        ) {
            if (!isStillActive() || isNetworkConnected(context)) return
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            suspendCancellableCoroutine { continuation ->
                var wakeAction: (() -> Unit)? = null
                val callback = object : ConnectivityManager.NetworkCallback() {
                    fun checkAndResume() {
                        if (!isStillActive() || isNetworkConnected(context)) {
                            if (continuation.isActive) {
                                wakeAction?.let { onUnregisterWaiter?.invoke(it) }
                                runCatching { cm.unregisterNetworkCallback(this) }
                                continuation.resume(Unit)
                            }
                        }
                    }

                    override fun onAvailable(network: Network) = checkAndResume()
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = checkAndResume()
                }
                val action = { callback.checkAndResume() }
                wakeAction = action
                onRegisterWaiter?.invoke(action)
                val registered = runCatching {
                    cm.registerDefaultNetworkCallback(callback)
                    true
                }.getOrDefault(false)
                if (!registered) {
                    onUnregisterWaiter?.invoke(action)
                    if (continuation.isActive) continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                if (!isStillActive() || isNetworkConnected(context)) {
                    onUnregisterWaiter?.invoke(action)
                    runCatching { cm.unregisterNetworkCallback(callback) }
                    if (continuation.isActive) continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation {
                    onUnregisterWaiter?.invoke(action)
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }

        internal fun isUnmeteredWifiConnected(context: Context): Boolean {
            return runCatching {
                val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    ?: return true
                val network = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(network) ?: return false
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }.getOrDefault(true)
        }

        private suspend fun awaitUnmeteredWifiConnected(
            context: Context,
            isWifiOnlyStillEnabled: () -> Boolean,
            onRegisterWaiter: ((() -> Unit) -> Unit)? = null,
            onUnregisterWaiter: ((() -> Unit) -> Unit)? = null
        ) {
            if (!isWifiOnlyStillEnabled() || isUnmeteredWifiConnected(context)) return
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            suspendCancellableCoroutine { continuation ->
                var wakeAction: (() -> Unit)? = null
                val callback = object : ConnectivityManager.NetworkCallback() {
                    fun checkAndResume() {
                        if (!isWifiOnlyStillEnabled() || isUnmeteredWifiConnected(context)) {
                            if (continuation.isActive) {
                                wakeAction?.let { onUnregisterWaiter?.invoke(it) }
                                runCatching { cm.unregisterNetworkCallback(this) }
                                continuation.resume(Unit)
                            }
                        }
                    }

                    override fun onAvailable(network: Network) = checkAndResume()
                    override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = checkAndResume()
                }
                val action = { callback.checkAndResume() }
                wakeAction = action
                onRegisterWaiter?.invoke(action)
                val registered = runCatching {
                    cm.registerDefaultNetworkCallback(callback)
                    true
                }.getOrDefault(false)
                if (!registered) {
                    onUnregisterWaiter?.invoke(action)
                    if (continuation.isActive) continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                if (!isWifiOnlyStillEnabled() || isUnmeteredWifiConnected(context)) {
                    onUnregisterWaiter?.invoke(action)
                    runCatching { cm.unregisterNetworkCallback(callback) }
                    if (continuation.isActive) continuation.resume(Unit)
                    return@suspendCancellableCoroutine
                }
                continuation.invokeOnCancellation {
                    onUnregisterWaiter?.invoke(action)
                    runCatching { cm.unregisterNetworkCallback(callback) }
                }
            }
        }

        fun progressNotificationId(id: String): Int = (id.hashCode() and 0x7FFFFFFF)
        fun completionNotificationId(id: String): Int = ((id.hashCode() xor 0x5A5A5A5A) and 0x7FFFFFFF)

        fun getDownloadsDirectory(context: Context): File =
            getDownloadsDirectoryForType(context, Environment.DIRECTORY_DOWNLOADS)

        fun getDownloadsDirectoryForType(context: Context, directoryType: String?): File {
            val dirType = directoryType?.takeIf { it.isNotBlank() } ?: Environment.DIRECTORY_DOWNLOADS
            val baseDir = context.getExternalFilesDir(dirType)
                ?: File(context.filesDir, dirType)
            return if (dirType == Environment.DIRECTORY_DOWNLOADS) {
                File(baseDir, BROWSON_FOLDER_NAME).apply { mkdirs() }
            } else {
                baseDir.apply { mkdirs() }
            }
        }

        fun formatStorageLocationPreview(
            directoryType: String,
            treeUri: String?,
            locationLabel: String
        ): String {
            if (!treeUri.isNullOrBlank()) {
                return formatSafTreeLocationDisplay(context = null, treeUriString = treeUri, fallbackLabel = locationLabel)
            }
            return formatPresetLocationPath(directoryType = directoryType, root = "internal")
        }

        fun formatStorageLocationDisplay(
            context: Context,
            directoryType: String,
            treeUri: String?,
            locationLabel: String
        ): String {
            if (!treeUri.isNullOrBlank()) {
                return formatSafTreeLocationDisplay(context = context, treeUriString = treeUri, fallbackLabel = locationLabel)
            }
            val cleanType = directoryType.ifBlank { Environment.DIRECTORY_DOWNLOADS }
            val removable = runCatching {
                val dir = getDownloadsDirectoryForType(context, cleanType)
                Environment.isExternalStorageRemovable(dir)
            }.getOrDefault(false)
            val root = if (removable) "external" else "internal"
            return formatPresetLocationPath(directoryType = cleanType, root = root)
        }

        private fun formatPresetLocationPath(directoryType: String, root: String): String {
            val cleanType = directoryType.ifBlank { Environment.DIRECTORY_DOWNLOADS }
            val subFolder = when {
                cleanType == Environment.DIRECTORY_DOWNLOADS || cleanType.equals("Download", ignoreCase = true) ->
                    "download/${BROWSON_FOLDER_NAME.lowercase(Locale.US)}"
                cleanType == Environment.DIRECTORY_DOCUMENTS || cleanType.equals("Documents", ignoreCase = true) -> "documents"
                cleanType == Environment.DIRECTORY_PICTURES || cleanType.equals("Pictures", ignoreCase = true) -> "pictures"
                cleanType == Environment.DIRECTORY_MUSIC || cleanType.equals("Music", ignoreCase = true) -> "music"
                cleanType == Environment.DIRECTORY_MOVIES || cleanType.equals("Movies", ignoreCase = true) -> "movies"
                else -> cleanType.trim().lowercase(Locale.US)
            }
            return "$root/$subFolder"
        }

        private fun formatSafTreeLocationDisplay(
            context: Context?,
            treeUriString: String,
            fallbackLabel: String
        ): String {
            val parsed = runCatching { Uri.parse(treeUriString) }.getOrNull()
            val docId = parsed?.let { runCatching { DocumentsContract.getTreeDocumentId(it) }.getOrNull() }
            if (!docId.isNullOrBlank() && docId.contains(':')) {
                val volume = docId.substringBefore(':').trim().lowercase(Locale.US)
                val cleanSub = docId.substringAfter(':')
                    .trim('/')
                    .replace(Regex("/+"), "/")
                    .lowercase(Locale.US)
                return when (volume) {
                    "primary" -> if (cleanSub.isBlank()) "internal" else "internal/$cleanSub"
                    "home" -> if (cleanSub.isBlank()) "internal/documents" else "internal/documents/$cleanSub"
                    else -> if (cleanSub.isBlank()) "external" else "external/$cleanSub"
                }
            }
            val folderName = (
                if (context != null) resolveSafFolderName(context, treeUriString) else fallbackLabel
                ).trim('/').lowercase(Locale.US).replace(Regex("/+"), "/")
            val isInternalProvider = parsed?.authority?.contains("downloads.documents", ignoreCase = true) == true
            val root = if (isInternalProvider) "internal" else "external"
            return if (folderName.isBlank() || folderName == "custom folder") {
                root
            } else {
                "$root/$folderName"
            }
        }

        fun resolveSafFolderName(context: Context, treeUriString: String): String {
            return runCatching {
                val treeUri = Uri.parse(treeUriString)
                val docId = DocumentsContract.getTreeDocumentId(treeUri)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        cursor.getString(0)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
                docId.substringAfter(':', docId).substringAfterLast('/').ifBlank { "Custom folder" }
            }.getOrDefault("Custom folder")
        }

        fun decodeDataUriByteLength(dataUrl: String): Long {
            val trimmed = dataUrl.trim()
            if (!trimmed.startsWith("data:", ignoreCase = true)) return -1L
            return runCatching {
                val commaIdx = trimmed.indexOf(',')
                if (commaIdx <= 0) return -1L
                val meta = trimmed.substring(5, commaIdx)
                val payload = trimmed.substring(commaIdx + 1)
                if (meta.contains(";base64", ignoreCase = true)) {
                    Base64.decode(payload, Base64.DEFAULT).size.toLong()
                } else {
                    URLDecoder.decode(payload, "UTF-8").toByteArray(Charsets.UTF_8).size.toLong()
                }
            }.getOrDefault(-1L)
        }

        private fun findSafDocumentByName(
            context: Context,
            treeUriString: String,
            fileName: String
        ): Uri? = runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                    if (name != null && name.equals(fileName, ignoreCase = true) && idCol >= 0) {
                        val docId = cursor.getString(idCol)
                        if (!docId.isNullOrBlank()) {
                            return@runCatching DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        }
                    }
                }
            }
            null
        }.getOrNull()

        private fun createSafDocument(
            context: Context,
            treeUriString: String,
            fileName: String,
            mimeType: String
        ): Uri? = runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType.ifBlank { "application/octet-stream" },
                fileName
            )
        }.getOrNull()

        private fun createVisibleMediaStoreEntry(
            context: Context,
            directoryType: String,
            fileName: String,
            mimeType: String
        ): Uri? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            return runCatching {
                val safeMime = mimeType.ifBlank { "application/octet-stream" }
                val lowerMime = safeMime.lowercase(Locale.US)
                val (collectionUri, relativePath) = when (directoryType) {
                    Environment.DIRECTORY_DOCUMENTS -> {
                        MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                            Environment.DIRECTORY_DOCUMENTS
                    }
                    Environment.DIRECTORY_PICTURES -> {
                        val col = if (lowerMime.startsWith("image/")) {
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        }
                        col to Environment.DIRECTORY_PICTURES
                    }
                    Environment.DIRECTORY_MOVIES -> {
                        val col = if (lowerMime.startsWith("video/")) {
                            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        }
                        col to Environment.DIRECTORY_MOVIES
                    }
                    Environment.DIRECTORY_MUSIC -> {
                        val col = if (lowerMime.startsWith("audio/")) {
                            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                        } else {
                            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                        }
                        col to Environment.DIRECTORY_MUSIC
                    }
                    else -> {
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI to
                            "${Environment.DIRECTORY_DOWNLOADS}/$BROWSON_FOLDER_NAME"
                    }
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, safeMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                context.contentResolver.insert(collectionUri, values)
            }.getOrNull()
        }

        private fun queryUriDisplayName(context: Context, uri: Uri): String? = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.takeIf { it.isNotBlank() }
                } else {
                    null
                }
            }
        }.getOrNull()

        private fun queryUriSize(context: Context, uri: Uri): Long {
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                val f = File(uri.path!!)
                return if (f.exists() && f.isFile) f.length() else 0L
            }
            if (uri.scheme != "content") return 0L
            val statSize = runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    pfd.statSize.takeIf { it >= 0L }
                }
            }.getOrNull()
            if (statSize != null) return statSize
            return runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.SIZE),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getLong(0).coerceAtLeast(0L) else 0L
                } ?: 0L
            }.getOrDefault(0L)
        }

        private fun queryDirectDestinationSize(context: Context, dest: DirectDestination): Long {
            dest.fallbackFile?.let { file ->
                if (file.exists() && file.isFile) return file.length()
            }
            return dest.uri?.let { queryUriSize(context, it) } ?: 0L
        }

        private fun refreshPublicVisibility(
            context: Context,
            dest: DirectDestination,
            finalSize: Long
        ) {
            if (dest.uri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.SIZE, finalSize)
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    context.contentResolver.update(dest.uri, values, null, null)
                }
            }
        }

        private fun cleanupPendingMediaStoreEntry(
            context: Context,
            dest: DirectDestination
        ) {
            val uri = dest.uri ?: return
            if (uri.scheme == "content" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
        }

        private fun writeBytesToVisibleMediaStoreEntry(
            context: Context,
            directoryType: String,
            fileName: String,
            mimeType: String,
            bytes: ByteArray
        ): Uri? {
            val itemUri = createVisibleMediaStoreEntry(context, directoryType, fileName, mimeType)
                ?: return null
            val written = runCatching {
                context.contentResolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                    true
                } ?: false
            }.getOrDefault(false)
            if (!written) {
                runCatching { context.contentResolver.delete(itemUri, null, null) }
                return null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.SIZE, bytes.size.toLong())
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    context.contentResolver.update(itemUri, values, null, null)
                }
            }
            return itemUri
        }

        private fun writeBytesToSafTree(
            context: Context,
            treeUriString: String,
            fileName: String,
            mimeType: String,
            bytes: ByteArray
        ): Uri? = runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType.ifBlank { "application/octet-stream" },
                fileName
            ) ?: return@runCatching null
            context.contentResolver.openOutputStream(docUri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: return@runCatching null
            docUri
        }.getOrNull()

        private fun writeFileToVisibleMediaStoreEntry(
            context: Context,
            directoryType: String,
            fileName: String,
            mimeType: String,
            sourceFile: File
        ): Uri? {
            val itemUri = createVisibleMediaStoreEntry(context, directoryType, fileName, mimeType)
                ?: return null
            val totalWritten = runCatching {
                sourceFile.inputStream().use { input ->
                    context.contentResolver.openOutputStream(itemUri)?.use { out ->
                        val copied = input.copyTo(out, bufferSize = 64 * 1024)
                        out.flush()
                        copied
                    } ?: -1L
                }
            }.getOrDefault(-1L)
            if (totalWritten <= 0L) {
                runCatching { context.contentResolver.delete(itemUri, null, null) }
                return null
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.SIZE, totalWritten)
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    context.contentResolver.update(itemUri, values, null, null)
                }
            }
            return itemUri
        }

        private fun writeFileToSafTree(
            context: Context,
            treeUriString: String,
            fileName: String,
            mimeType: String,
            sourceFile: File
        ): Uri? = runCatching {
            val treeUri = Uri.parse(treeUriString)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType.ifBlank { "application/octet-stream" },
                fileName
            ) ?: return@runCatching null
            val copied = sourceFile.inputStream().use { input ->
                context.contentResolver.openOutputStream(docUri)?.use { out ->
                    val n = input.copyTo(out, bufferSize = 64 * 1024)
                    out.flush()
                    n
                } ?: -1L
            }
            if (copied <= 0L) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, docUri) }
                return@runCatching null
            }
            docUri
        }.getOrNull()

        fun canPostNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun ensureNotificationChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
                val progressChannel = NotificationChannel(
                    CHANNEL_PROGRESS_ID,
                    "Active Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Shows real-time progress for files downloading in Browson"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(progressChannel)
            }
            if (nm.getNotificationChannel(CHANNEL_COMPLETE_ID) == null) {
                val completeChannel = NotificationChannel(
                    CHANNEL_COMPLETE_ID,
                    "Download Alerts",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies when file downloads complete or fail"
                }
                nm.createNotificationChannel(completeChannel)
            }
        }

        fun buildOpenDownloadsPendingIntent(context: Context, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_DOWNLOADS, true)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun resolveShareableUri(context: Context, item: DownloadItem): Uri? {
            val fileFromUri = item.localUri?.let { uriStr ->
                val parsed = Uri.parse(uriStringFix(uriStr))
                if (parsed.scheme == "file" && parsed.path != null) {
                    File(parsed.path!!)
                } else {
                    null
                }
            }
            val candidate = when {
                fileFromUri != null && fileFromUri.exists() -> fileFromUri
                else -> File(getDownloadsDirectory(context), item.fileName).takeIf { it.exists() }
            }
            if (candidate != null) {
                return runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        candidate
                    )
                }.getOrNull()
            }
            val parsed = item.localUri?.let { Uri.parse(it) }
            return if (parsed?.scheme == "content") parsed else null
        }

        private fun uriStringFix(raw: String): String = raw.trim()

        fun buildOpenFileIntent(context: Context, item: DownloadItem): Intent? {
            val uri = resolveShareableUri(context, item) ?: return null
            val mime = resolveMimeType(item.fileName, item.mimeType)
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun buildOpenFilePendingIntent(context: Context, item: DownloadItem): PendingIntent? {
            val viewIntent = buildOpenFileIntent(context, item) ?: return null
            return PendingIntent.getActivity(
                context,
                completionNotificationId(item.id),
                viewIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun openDownloadedFile(context: Context, item: DownloadItem): Boolean {
            val intent = buildOpenFileIntent(context, item) ?: return false
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrElse {
                runCatching {
                    val generic = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(intent.data, "*/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(generic)
                    true
                }.getOrDefault(false)
            }
        }

        fun buildShareFileIntent(context: Context, item: DownloadItem): Intent? {
            val uri = resolveShareableUri(context, item) ?: return null
            val mime = resolveMimeType(item.fileName, item.mimeType)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                putExtra(Intent.EXTRA_TITLE, item.fileName)
                clipData = ClipData.newRawUri(item.fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return Intent.createChooser(sendIntent, "Share file").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        fun shareDownloadedFile(context: Context, item: DownloadItem): Boolean {
            val intent = buildShareFileIntent(context, item) ?: return false
            return runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }

        val EXTRA_EXT_TO_MIME: Map<String, String>
            get() = DownloadMetadataUtils.EXTRA_EXT_TO_MIME

        val EXTRA_MIME_TO_EXT: Map<String, String>
            get() = DownloadMetadataUtils.EXTRA_MIME_TO_EXT

        fun extractDownloadExtension(fileName: String): String =
            DownloadMetadataUtils.extractDownloadExtension(fileName)

        fun parseContentDispositionFileName(contentDisposition: String?): String? =
            DownloadMetadataUtils.parseContentDispositionFileName(contentDisposition)

        fun parseMimeFromDataUri(url: String): String? =
            DownloadMetadataUtils.parseMimeFromDataUri(url)

        fun extensionForMimeType(mimeType: String?): String? =
            DownloadMetadataUtils.extensionForMimeType(mimeType)

        fun guessSafeFileName(
            url: String,
            contentDisposition: String?,
            mimeType: String?
        ): String = DownloadMetadataUtils.guessSafeFileName(url, contentDisposition, mimeType)

        fun guessStreamSafeFileName(
            url: String,
            contentDisposition: String?,
            mimeType: String?,
            preferredTitle: String? = null
        ): String = DownloadMetadataUtils.guessStreamSafeFileName(url, contentDisposition, mimeType, preferredTitle)

        fun isHlsStream(url: String?, mimeType: String?): Boolean =
            DownloadMetadataUtils.isHlsStream(url, mimeType)

        fun isDashStream(url: String?, mimeType: String?): Boolean =
            DownloadMetadataUtils.isDashStream(url, mimeType)

        fun isMpegTsStream(url: String?, mimeType: String?): Boolean =
            DownloadMetadataUtils.isMpegTsStream(url, mimeType)

        fun isConvertibleStream(url: String?, mimeType: String?): Boolean =
            DownloadMetadataUtils.isConvertibleStream(url, mimeType)

        fun ensureMp4FileName(rawFileName: String): String =
            DownloadMetadataUtils.ensureMp4FileName(rawFileName)

        internal data class DownloadHeaderProfile(
            val includeReferer: Boolean = true,
            val includeOrigin: Boolean = false,
            val includeCookies: Boolean = true,
            val useBrowserNavigationHeaders: Boolean = false,
            val useOriginOnlyReferer: Boolean = false,
            val useTargetOriginReferer: Boolean = false,
            val forceHttp1: Boolean = false,
            val crossHostRedirectRefererMode: CrossHostRedirectRefererMode = CrossHostRedirectRefererMode.KEEP,
            val allowRedirectCookies: Boolean = true,
            val forceNewConnection: Boolean = false,
            val useVideoFetchHeaders: Boolean = false
        )

        internal fun buildDownloadHeaderFallbackOrder(
            referer: String?,
            hasCookies: Boolean
        ): List<DownloadHeaderProfile> {
            val hasReferer = !referer.isNullOrBlank()
            val hasDeepReferer = hasReferer && DownloadHttpCompat.hasNonRootPath(referer)
            val candidates = buildList {
                // 1. Standard browser file download GET (no unexpected Origin header)
                add(DownloadHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = false))
                // 2. Full browser navigation headers (matches WebView DownloadListener request + client hints)
                add(DownloadHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true))
                // 2a. Media fetch headers (many streaming CDNs allow video/no-cors while blocking document/navigate)
                add(DownloadHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = hasCookies, useVideoFetchHeaders = true))
                // 2b. Keep Referer on initial redirector (e.g. ?trdownload=), strip/rewrite after cross-host redirect to CDN
                if (hasReferer) {
                    add(
                        DownloadHeaderProfile(
                            includeReferer = true,
                            includeOrigin = false,
                            includeCookies = hasCookies,
                            useBrowserNavigationHeaders = true,
                            crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                        )
                    )
                    add(
                        DownloadHeaderProfile(
                            includeReferer = true,
                            includeOrigin = false,
                            includeCookies = hasCookies,
                            useVideoFetchHeaders = true,
                            crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                        )
                    )
                    add(
                        DownloadHeaderProfile(
                            includeReferer = true,
                            includeOrigin = false,
                            includeCookies = hasCookies,
                            useBrowserNavigationHeaders = false,
                            crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                        )
                    )
                    add(
                        DownloadHeaderProfile(
                            includeReferer = true,
                            includeOrigin = false,
                            includeCookies = hasCookies,
                            useBrowserNavigationHeaders = true,
                            crossHostRedirectRefererMode = CrossHostRedirectRefererMode.TARGET_ORIGIN
                        )
                    )
                }
                // 3. Origin-only Referer (many CDNs block deep-path cross-site Referer but accept site origin)
                if (hasDeepReferer) {
                    add(DownloadHeaderProfile(includeReferer = true, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true, useOriginOnlyReferer = true))
                }
                // 4. Target-origin Referer (self-hosted file endpoints expecting their own origin)
                add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true, useTargetOriginReferer = true))
                // 5. Drop cross-origin Referer (many signed file hosts block foreign Referers with 403)
                if (hasReferer) {
                    add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = false))
                    add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true))
                    add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useVideoFetchHeaders = true))
                    // 6. Rare proxies/CDNs that require Origin paired with Referer
                    add(DownloadHeaderProfile(includeReferer = true, includeOrigin = true, includeCookies = hasCookies, useBrowserNavigationHeaders = false))
                }
                // 7. Drop cookies in case unrelated/stale cookies cause 403 on signed CDN URLs
                if (hasCookies) {
                    add(DownloadHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = false, allowRedirectCookies = false, useBrowserNavigationHeaders = false))
                    if (hasReferer) {
                        add(
                            DownloadHeaderProfile(
                                includeReferer = true,
                                includeOrigin = false,
                                includeCookies = false,
                                allowRedirectCookies = false,
                                useBrowserNavigationHeaders = true,
                                crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                            )
                        )
                        add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = false, allowRedirectCookies = false, useBrowserNavigationHeaders = true))
                    }
                }
                // 8. Final HTTP/1.1 fallbacks (avoids HTTP/2 WAF fingerprint 403s & gateway 502s)
                add(DownloadHeaderProfile(includeReferer = hasReferer, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true, forceHttp1 = true))
                if (hasReferer) {
                    add(
                        DownloadHeaderProfile(
                            includeReferer = true,
                            includeOrigin = false,
                            includeCookies = hasCookies,
                            useBrowserNavigationHeaders = true,
                            forceHttp1 = true,
                            crossHostRedirectRefererMode = CrossHostRedirectRefererMode.STRIP
                        )
                    )
                    add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useVideoFetchHeaders = true, forceHttp1 = true))
                    add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = hasCookies, useBrowserNavigationHeaders = true, forceHttp1 = true))
                }
                add(DownloadHeaderProfile(includeReferer = false, includeOrigin = false, includeCookies = false, allowRedirectCookies = false, useBrowserNavigationHeaders = false, forceHttp1 = true, forceNewConnection = true))
            }
            return candidates.distinct()
        }

        internal fun buildDownloadHttpRequest(
            url: String,
            userAgent: String,
            referer: String?,
            cookies: String?,
            rangeStart: Long = 0L,
            rangeEnd: Long? = null,
            ifRange: String? = null,
            headerProfile: DownloadHeaderProfile = DownloadHeaderProfile(
                includeReferer = !referer.isNullOrBlank(),
                includeOrigin = false,
                includeCookies = !cookies.isNullOrBlank(),
                useBrowserNavigationHeaders = false
            )
        ): Request {
            val cleanReferer = referer?.trim()?.takeIf { it.isNotBlank() }
            val resolvedReferer = when {
                headerProfile.useTargetOriginReferer -> deriveOriginHeader(url)?.let { "$it/" }
                headerProfile.includeReferer && cleanReferer != null -> {
                    if (headerProfile.useOriginOnlyReferer) deriveOriginHeader(cleanReferer)?.let { "$it/" } ?: cleanReferer
                    else cleanReferer
                }
                else -> null
            }
            val sendReferer = !resolvedReferer.isNullOrBlank()
            val hasRange = (rangeEnd != null && rangeEnd >= rangeStart) || rangeStart > 0L
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })

            if (headerProfile.useBrowserNavigationHeaders) {
                builder.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                DownloadHttpCompat.applyAcceptLanguageAndClientHints(builder, userAgent, includeClientHints = true)
                val fetchSite = DownloadHttpCompat.deriveSecFetchSite(url, resolvedReferer)
                builder.header("Sec-Fetch-Dest", "document")
                builder.header("Sec-Fetch-Mode", "navigate")
                builder.header("Sec-Fetch-Site", fetchSite)
                if (!hasRange) {
                    builder.header("Sec-Fetch-User", "?1")
                    builder.header("Upgrade-Insecure-Requests", "1")
                }
            } else if (headerProfile.useVideoFetchHeaders) {
                builder.header("Accept", "video/webm,video/ogg,video/*;q=0.9,application/ogg;q=0.7,audio/*;q=0.6,*/*;q=0.5")
                DownloadHttpCompat.applyAcceptLanguageAndClientHints(builder, userAgent, includeClientHints = true)
                val fetchSite = DownloadHttpCompat.deriveSecFetchSite(url, resolvedReferer)
                builder.header("Sec-Fetch-Dest", "video")
                builder.header("Sec-Fetch-Mode", "no-cors")
                builder.header("Sec-Fetch-Site", fetchSite)
            } else {
                builder.header("Accept", "*/*")
                DownloadHttpCompat.applyAcceptLanguageAndClientHints(builder, userAgent, includeClientHints = false)
            }

            if (sendReferer && resolvedReferer != null) {
                builder.header("Referer", resolvedReferer)
                if (headerProfile.includeOrigin) {
                    deriveOriginHeader(resolvedReferer)?.let { origin ->
                        builder.header("Origin", origin)
                    }
                }
            }
            if (headerProfile.includeCookies && !cookies.isNullOrBlank()) {
                builder.header("Cookie", cookies)
            }
            if (headerProfile.forceHttp1 && headerProfile.forceNewConnection) {
                builder.header("Connection", "close")
            }
            val initialHost = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
            if (initialHost.isNotBlank()) {
                builder.tag(
                    DownloadRedirectState::class.java,
                    DownloadRedirectState(
                        initialHost = initialHost,
                        includeCookies = headerProfile.includeCookies,
                        crossHostRedirectRefererMode = headerProfile.crossHostRedirectRefererMode,
                        allowRedirectCookies = headerProfile.allowRedirectCookies
                    )
                )
            }
            if (rangeEnd != null && rangeEnd >= rangeStart) {
                builder.header("Range", "bytes=$rangeStart-$rangeEnd")
                builder.header("Accept-Encoding", "identity")
                if (!ifRange.isNullOrBlank() && rangeStart > 0L) {
                    builder.header("If-Range", ifRange)
                }
            } else if (rangeStart > 0L) {
                builder.header("Range", "bytes=$rangeStart-")
                builder.header("Accept-Encoding", "identity")
                if (!ifRange.isNullOrBlank()) {
                    builder.header("If-Range", ifRange)
                }
            }
            return builder.build()
        }

        private fun deriveOriginHeader(url: String?): String? =
            DownloadHttpCompat.deriveOriginHeader(url)

        fun resolveMimeType(urlOrName: String, rawMime: String?): String =
            DownloadMetadataUtils.resolveMimeType(urlOrName, rawMime)

        fun deduplicateFileName(
            context: Context,
            baseName: String,
            dir: File = getDownloadsDirectory(context),
            reservedFileNames: Set<String> = emptySet()
        ): String = DownloadMetadataUtils.deduplicateFileName(
            baseName = baseName,
            dir = dir,
            partFileProvider = ::partFileFor,
            reservedFileNames = reservedFileNames
        )

        fun mapDownloadErrorReason(reason: Int): String =
            DownloadMetadataUtils.mapDownloadErrorReason(reason)

        fun mapPausedReason(reason: Int): String =
            DownloadMetadataUtils.mapPausedReason(reason)

        fun formatBytes(bytes: Long): String =
            DownloadMetadataUtils.formatBytes(bytes)

        fun formatSummaryBytes(bytes: Long): String =
            DownloadMetadataUtils.formatSummaryBytes(bytes)

        fun formatSpeed(bytesPerSec: Long): String =
            DownloadMetadataUtils.formatSpeed(bytesPerSec)
    }
}
