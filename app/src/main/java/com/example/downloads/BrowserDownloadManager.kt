package com.example.downloads

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import com.example.R
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.MainActivity
import com.example.data.downloads.DownloadRepository
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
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
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.PushbackInputStream
import java.lang.ref.WeakReference
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

class BrowserDownloadManager(
    private val context: Context,
    private val repository: DownloadRepository,
    private val onStatusNotice: (String) -> Unit = {},
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val hlsMuxerEngine: HlsMp4MuxerEngine = AndroidMediaMuxerEngine
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
    private data class MultiThreadMeta(val totalBytes: Long, val segments: List<DownloadSegment>)
    private class FallbackToSingleThreadException : Exception()
    private class PauseForWifiException : Exception()

    private class ActiveDownloadHandle(
        val id: String,
        val token: String = UUID.randomUUID().toString(),
        val cancelledByControl: AtomicBoolean = AtomicBoolean(false),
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
    private val destinationsById = ConcurrentHashMap<String, DownloadDestination>()
    private val activeHandles = ConcurrentHashMap<String, ActiveDownloadHandle>()
    private val waitingQueue = ArrayDeque<QueuedDownloadRequest>()
    private val controlMutexes = ConcurrentHashMap<String, Mutex>()
    private val progressMutexes = ConcurrentHashMap<String, Mutex>()
    private val jobLock = Any()
    private val userTouchedIds = ConcurrentHashMap.newKeySet<String>()
    private val wifiWaiters = ConcurrentHashMap.newKeySet<() -> Unit>()

    private fun controlMutexFor(id: String): Mutex = controlMutexes.getOrPut(id) { Mutex() }
    private fun progressMutexFor(id: String): Mutex = progressMutexes.getOrPut(id) { Mutex() }

    @Volatile
    var wifiOnlyDownloads: Boolean = false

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
        isReleased.set(true)
        val handlesSnapshot = synchronized(jobLock) {
            waitingQueue.clear()
            activeHandles.values.toList()
        }
        handlesSnapshot.forEach { handle ->
            abortHandleAsync(handle)
            cancelProgressNotification(handle.id)
        }
        runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(800L) {
                    pauseAll()
                }
            }
        }
        release()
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
        destinationsById.clear()
        wifiWaiters.clear()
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
            foregroundServiceRunning = true
            DownloadForegroundService.syncState(
                context = appContext,
                activeDownloadCount = activeCount,
                currentFileName = latestItem?.fileName.orEmpty(),
                downloadedBytes = latestItem?.downloadedBytes ?: 0L,
                totalBytes = latestItem?.totalBytes ?: 0L
            )
        } else if (foregroundServiceRunning) {
            foregroundServiceRunning = false
            DownloadForegroundService.stop(appContext)
        }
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
        val jobsToStart: List<Pair<ActiveDownloadHandle?, Job>>
        synchronized(jobLock) {
            waitingQueue.removeAll { it.item.id == id }
            handle = activeHandles.remove(id)
            jobsToStart = if (dispatchNext && handle != null) dispatchQueuedLocked() else emptyList()
        }
        if (handle != null) {
            handle.cancelledByControl.set(true)
            handle.cancelAllResources()
            val activeJob = handle.job
            activeJob?.cancel()
            if (awaitCompletionMs > 0L && activeJob != null && currentCoroutineContext()[Job] !== activeJob) {
                withTimeoutOrNull(awaitCompletionMs) { activeJob.join() }
            }
        }
        if (jobsToStart.isNotEmpty()) {
            startPreparedJobs(jobsToStart)
        } else {
            syncForegroundDownloadService()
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
                    enqueueOrStartHttpDownload(
                        item = item.copy(systemDownloadId = -1L, status = DownloadStatus.QUEUED, isDownloading = true),
                        userAgent = "",
                        contentDisposition = null,
                        referer = null,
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
            val builder = Request.Builder()
                .url(trimmed)
                .head()
                .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })
                .header("Accept", "*/*")
            if (!referer.isNullOrBlank()) builder.header("Referer", referer)
            val cookies = runCatching { CookieManager.getInstance().getCookie(trimmed) }.getOrNull()
            if (!cookies.isNullOrBlank()) builder.header("Cookie", cookies)
            httpClient.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use -1L to null
                val len = resp.header("Content-Length")?.trim()?.toLongOrNull() ?: -1L
                val cd = resp.header("Content-Disposition")
                len to cd
            }
        }.getOrDefault(-1L to null)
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
        targetTreeUri: String? = null
    ): DownloadItem {
        val trimmedUrl = url.trim()
        val initialMime = resolveMimeType(trimmedUrl, mimeType)
        val isStreamTarget = DownloadMetadataUtils.isConvertibleStream(trimmedUrl, initialMime)
        val resolvedMime = if (isStreamTarget) "video/mp4" else initialMime
        val sanitizedOverride = overrideFileName?.trim()?.takeIf { it.isNotBlank() }?.let(DownloadMetadataUtils::sanitizeDownloadFileName)
        val baseFileName = sanitizedOverride?.takeIf { it.isNotBlank() }
            ?: guessSafeFileName(trimmedUrl, contentDisposition, initialMime)
        val rawFileName = if (isStreamTarget) {
            DownloadMetadataUtils.ensureMp4FileName(baseFileName)
        } else {
            baseFileName
        }
        val resolvedDir = getDownloadsDirectoryForType(appContext, targetDirectoryType)
        val reservedNames = buildSet {
            runCatching { repository.getAllOnce() }.getOrDefault(emptyList())
                .filter { !it.isCompleted }
                .forEach { add(it.fileName) }
            synchronized(jobLock) {
                waitingQueue.forEach { add(it.item.fileName) }
            }
        }
        val uniqueFileName = deduplicateFileName(appContext, rawFileName, resolvedDir, reservedNames)
        val ext = extractDownloadExtension(uniqueFileName)
        val id = UUID.randomUUID().toString()
        val expectedBytes = contentLength.coerceAtLeast(0L)

        destinationsById[id] = DownloadDestination(targetDirectoryType, targetTreeUri)
        synchronized(jobLock) {
            userTouchedIds.add(id)
        }

        if (trimmedUrl.startsWith("data:", ignoreCase = true)) {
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
            errorReason = null
        )

        if (!trimmedUrl.startsWith("http://", ignoreCase = true) &&
            !trimmedUrl.startsWith("https://", ignoreCase = true)
        ) {
            destinationsById.remove(id)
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
            activeHandles.remove(id, handle)
            dispatchQueuedLocked()
        }
        startPreparedJobs(jobsToStart)
    }

    private suspend fun executeHttpDownload(
        handle: ActiveDownloadHandle,
        initialItem: DownloadItem,
        userAgent: String,
        contentDisposition: String?,
        referer: String?
    ) {
        var currentItem = initialItem
        val destination = destinationsById[currentItem.id]
        val downloadsDir = getDownloadsDirectoryForType(appContext, destination?.directoryType).apply { mkdirs() }

        while (true) {
            if (wifiOnlyDownloads && !isUnmeteredWifiConnected(appContext)) {
                currentCoroutineContext().ensureActive()
                if (!isHandleStillValid(handle)) return
                val waiting = currentItem.copy(
                    isDownloading = true,
                    status = DownloadStatus.QUEUED,
                    speedBytesPerSec = 0L,
                    errorReason = "Waiting for Wi-Fi"
                )
                currentItem = waiting
                if (!runIfHandleActive(handle) {
                        repository.upsert(waiting)
                        postProgressNotification(waiting)
                    }
                ) return
                awaitUnmeteredWifiConnected(
                    context = appContext,
                    isWifiOnlyStillEnabled = { wifiOnlyDownloads && isHandleStillValid(handle) },
                    onRegisterWaiter = { wifiWaiters.add(it) },
                    onUnregisterWaiter = { wifiWaiters.remove(it) }
                )
            }

            if (!isHandleStillValid(handle)) return
            if (currentItem.errorReason == "Waiting for Wi-Fi") {
                currentItem = currentItem.copy(errorReason = null)
                if (!runIfHandleActive(handle) { repository.upsert(currentItem) }) return
            }

            val preHls = DownloadMetadataUtils.isHlsUrl(currentItem.url) ||
                DownloadMetadataUtils.isHlsMimeType(currentItem.mimeType)
            val preDash = !preHls && (
                DownloadMetadataUtils.isDashUrl(currentItem.url) ||
                    DownloadMetadataUtils.isDashMimeType(currentItem.mimeType)
                )
            val preMpegTs = !preHls && !preDash &&
                DownloadMetadataUtils.isMpegTsStream(currentItem.url, currentItem.mimeType)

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
                    awaitUnmeteredWifiConnected(
                        context = appContext,
                        isWifiOnlyStillEnabled = { wifiOnlyDownloads && isHandleStillValid(handle) },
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

            val initialPartFile = partFileFor(downloadsDir, currentItem.fileName)
            var existingBytes = if (initialPartFile.exists()) initialPartFile.length() else 0L
            if (existingBytes == 0L) {
                val completedCandidate = File(downloadsDir, currentItem.fileName)
                if (completedCandidate.exists() && currentItem.downloadedBytes > 0L && currentItem.status != DownloadStatus.COMPLETED) {
                    completedCandidate.renameTo(initialPartFile)
                    existingBytes = if (initialPartFile.exists()) initialPartFile.length() else 0L
                }
            }

            val targetThreads = if (multiThreadEnabled) {
                sanitizeMultiThreadCount(multiThreadCount)
            } else {
                MIN_MULTI_THREAD_COUNT
            }
            var existingMeta = if (existingBytes == 0L) {
                readMultiThreadMetadata(multiThreadMetaFileFor(downloadsDir, currentItem.fileName))
            } else {
                null
            }
            if (existingMeta != null && !multiThreadEnabled) {
                cleanupMultiThreadTempFiles(downloadsDir, currentItem.fileName)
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
                val resumedBytes = existingMeta.segments.sumOf { seg ->
                    segmentFileFor(downloadsDir, resolvedFileName, seg.index)
                        .takeIf { it.exists() }?.length()?.coerceAtMost(seg.expectedLength) ?: 0L
                }
                currentItem = currentItem.copy(
                    totalBytes = resolvedTotalBytes,
                    downloadedBytes = resumedBytes,
                    isDownloading = true,
                    status = DownloadStatus.RUNNING,
                    errorReason = null
                )
                if (!runIfHandleActive(handle) {
                        repository.upsert(currentItem)
                        postProgressNotification(currentItem)
                    }
                ) return

                val completedMulti = executeMultiThreadSegments(
                    handle = handle,
                    item = currentItem,
                    downloadUrl = currentItem.url,
                    userAgent = userAgent,
                    referer = referer,
                    downloadsDir = downloadsDir,
                    fileName = resolvedFileName,
                    totalBytes = resolvedTotalBytes,
                    segments = existingMeta.segments
                )
                if (!isHandleStillValid(handle)) return
                if (completedMulti) {
                    val mergedPart = partFileFor(downloadsDir, resolvedFileName)
                    mergeSegmentsToPartFile(downloadsDir, resolvedFileName, existingMeta.segments, mergedPart)
                    downloaded = mergedPart.length().coerceAtLeast(resolvedTotalBytes)
                    // Proceed directly to SAF / MediaStore / File finalization below
                    finalizeDownloadedPartFile(
                        handle = handle,
                        currentItem = currentItem,
                        downloadsDir = downloadsDir,
                        destination = destination,
                        resolvedFileNameInitial = resolvedFileName,
                        resolvedExt = resolvedExt,
                        finalMime = finalMime,
                        resolvedTotalBytes = resolvedTotalBytes,
                        downloaded = downloaded
                    )
                    return
                } else {
                    cleanupMultiThreadTempFiles(downloadsDir, resolvedFileName)
                }
            }

            if (existingBytes == 0L && targetThreads > 1) {
                debugStage = "multiThreadProbe"
                val probeResp = openHttpCall(
                    handle = handle,
                    url = currentItem.url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = 0L,
                    rangeEnd = 0L
                )
                response = probeResp
                handle.registerResponse(probeResp)
                if (!isHandleStillValid(handle)) return

                val probeMimeHeader = probeResp.header("Content-Type")?.substringBefore(';')?.trim()
                val probeEffectiveUrl = probeResp.request.url.toString()
                val probeIsHls = DownloadMetadataUtils.isHlsMimeType(probeMimeHeader) ||
                    DownloadMetadataUtils.isHlsUrl(probeEffectiveUrl)
                val probeIsDash = !probeIsHls && (
                    DownloadMetadataUtils.isDashMimeType(probeMimeHeader) ||
                        DownloadMetadataUtils.isDashUrl(probeEffectiveUrl)
                    )
                val probeIsMpegTs = !probeIsHls && !probeIsDash && (
                    DownloadMetadataUtils.isMpegTsMimeType(probeMimeHeader) ||
                        DownloadMetadataUtils.isMpegTsUrl(probeEffectiveUrl)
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
                    finalMime = resolveMimeType(currentItem.fileName, probeMimeHeader ?: currentItem.mimeType)

                    if (supportsMulti) {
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

                        val segments = buildSegments(totalFromRange, targetThreads)
                        writeMultiThreadMetadata(
                            multiThreadMetaFileFor(downloadsDir, resolvedFileName),
                            MultiThreadMeta(totalFromRange, segments)
                        )
                        if (probeFirstByte != null) {
                            segmentFileFor(downloadsDir, resolvedFileName, 0).writeBytes(probeFirstByte)
                        }

                        resolvedTotalBytes = totalFromRange
                        val initialDownloaded = probeFirstByte?.size?.toLong() ?: 0L
                        currentItem = currentItem.copy(
                            fileName = resolvedFileName,
                            extension = resolvedExt,
                            mimeType = finalMime,
                            totalBytes = resolvedTotalBytes,
                            downloadedBytes = initialDownloaded,
                            isDownloading = true,
                            status = DownloadStatus.RUNNING,
                            errorReason = null
                        )
                        if (!runIfHandleActive(handle) {
                                repository.upsert(currentItem)
                                postProgressNotification(currentItem)
                            }
                        ) return

                        val multiSucceeded = executeMultiThreadSegments(
                            handle = handle,
                            item = currentItem,
                            downloadUrl = effectiveUrl,
                            userAgent = userAgent,
                            referer = referer,
                            downloadsDir = downloadsDir,
                            fileName = resolvedFileName,
                            totalBytes = resolvedTotalBytes,
                            segments = segments
                        )
                        if (!isHandleStillValid(handle)) return
                        if (multiSucceeded) {
                            val mergedPart = partFileFor(downloadsDir, resolvedFileName)
                            mergeSegmentsToPartFile(downloadsDir, resolvedFileName, segments, mergedPart)
                            downloaded = mergedPart.length().coerceAtLeast(resolvedTotalBytes)
                            finalizeDownloadedPartFile(
                                handle = handle,
                                currentItem = currentItem,
                                downloadsDir = downloadsDir,
                                destination = destination,
                                resolvedFileNameInitial = resolvedFileName,
                                resolvedExt = resolvedExt,
                                finalMime = finalMime,
                                resolvedTotalBytes = resolvedTotalBytes,
                                downloaded = downloaded
                            )
                            return
                        } else {
                            cleanupMultiThreadTempFiles(downloadsDir, resolvedFileName)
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
                } else if (probeResp.code in listOf(405, 416, 501, 400)) {
                    // Server rejected Range probe; retry plain single-thread GET without Range
                    probeResp.close()
                    handle.unregisterResponse(probeResp)
                    response = null
                }
                // Note: if probeResp.code == 200 (server ignores Range), we reuse probeResp directly below!
            }

            if (response == null) {
                debugStage = "openHttpCall"
                response = openHttpCall(handle, currentItem.url, userAgent, referer, existingBytes)
                handle.registerResponse(response)
            }
            if (!isHandleStillValid(handle)) return
            debugStage = "gotResponse:${response.code}"
            var alreadyCompleteOnDisk = false
            if (response.code == 416 && existingBytes > 0L) {
                response.close()
                handle.unregisterResponse(response)
                response = null
                if (currentItem.totalBytes > 0L && existingBytes == currentItem.totalBytes && initialPartFile.exists()) {
                    alreadyCompleteOnDisk = true
                } else {
                    initialPartFile.delete()
                    existingBytes = 0L
                    response = openHttpCall(handle, currentItem.url, userAgent, referer, 0L)
                    handle.registerResponse(response)
                    if (!isHandleStillValid(handle)) return
                }
            }

            if (!alreadyCompleteOnDisk) {
                val activeResp = response!!
                if (!activeResp.isSuccessful && activeResp.code != 206) {
                    val msg = when (activeResp.code) {
                        401, 403 -> "Access denied (HTTP ${activeResp.code})"
                        404 -> "File not found (HTTP 404)"
                        else -> "HTTP ${activeResp.code}"
                    }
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

                val respIsHls = !isResumed && (
                    DownloadMetadataUtils.isHlsMimeType(respMimeHeader) ||
                        DownloadMetadataUtils.isHlsUrl(effectiveUrl)
                    )
                val respIsDash = !isResumed && !respIsHls && (
                    DownloadMetadataUtils.isDashMimeType(respMimeHeader) ||
                        DownloadMetadataUtils.isDashUrl(effectiveUrl)
                    )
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
                            val oldPart = partFileFor(downloadsDir, resolvedFileName)
                            resolvedFileName = uniqueRefined
                            resolvedExt = uniqueRefined.substringAfterLast('.', "").lowercase(Locale.US)
                            val newPart = partFileFor(downloadsDir, resolvedFileName)
                            if (oldPart.exists()) oldPart.renameTo(newPart)
                        }
                    }
                }

                val body = activeResp.body ?: run {
                    markFailedIfActive(handle, currentItem, existingBytes, "Empty server response")
                    return
                }

                val rawByteStream = body.byteStream()
                val sourceStream = if (!isResumed) {
                    val pushback = PushbackInputStream(rawByteStream, 768)
                    val peekBuf = ByteArray(768)
                    var peekRead = 0
                    while (peekRead < 768) {
                        val n = runCatching {
                            pushback.read(peekBuf, peekRead, peekBuf.size - peekRead)
                        }.getOrDefault(-1)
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
                        when {
                            HlsToMp4Downloader.isManifestBytes(peekBuf, peekRead) -> {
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
                            DashToMp4Downloader.isDashManifestBytes(peekBuf, peekRead) -> {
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
                            DownloadMetadataUtils.isMpegTsStream(effectiveUrl, respMimeHeader) ||
                                (
                                    !HlsToMp4Downloader.startsWithIsoBmffBytes(peekBuf, peekRead) &&
                                        HlsToMp4Downloader.findMpegTsSyncOffset(peekBuf, peekRead).let { off ->
                                            off == 0 || (off > 0 && peekRead >= off + 377)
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
                resolvedTotalBytes = when {
                    totalFromRange > 0L -> totalFromRange
                    contentLength > 0L -> existingBytes + contentLength
                    currentItem.totalBytes > 0L -> currentItem.totalBytes
                    else -> 0L
                }

                val partFile = partFileFor(downloadsDir, resolvedFileName)
                currentItem = currentItem.copy(
                    fileName = resolvedFileName,
                    extension = resolvedExt,
                    mimeType = finalMime,
                    totalBytes = resolvedTotalBytes,
                    downloadedBytes = existingBytes,
                    isDownloading = true,
                    status = DownloadStatus.RUNNING,
                    errorReason = null
                )
                debugStage = "upsertRunning"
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
                    debugStage = "openFileOutputStream:${partFile.absolutePath}"
                    FileOutputStream(partFile, isResumed).use { output ->
                        debugStage = "readingLoop"
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            if (!isHandleStillValid(handle)) return
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (!isHandleStillValid(handle)) return
                            if (read > 0) {
                                output.write(buffer, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastReportTimeMs >= 300L || downloaded - lastReportedBytes >= 256 * 1024L) {
                                    output.flush()
                                    val updatedTotal = if (resolvedTotalBytes > 0L) maxOf(resolvedTotalBytes, downloaded) else 0L
                                    val wrote = runIfHandleActive(handle) {
                                        val speed = computeSpeed(currentItem.id, downloaded, now)
                                        repository.updateProgress(
                                            id = currentItem.id,
                                            downloadedBytes = downloaded,
                                            totalBytes = updatedTotal,
                                            speedBytesPerSec = speed,
                                            isDownloading = true,
                                            status = DownloadStatus.RUNNING,
                                            localUri = null,
                                            errorReason = null
                                        )
                                        postProgressNotification(
                                            currentItem.copy(
                                                downloadedBytes = downloaded,
                                                totalBytes = updatedTotal,
                                                speedBytesPerSec = speed,
                                                isDownloading = true,
                                                status = DownloadStatus.RUNNING
                                            )
                                        )
                                    }
                                    if (!wrote) return
                                    if (wifiOnlyDownloads && !isUnmeteredWifiConnected(appContext)) {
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
            }

            finalizeDownloadedPartFile(
                handle = handle,
                currentItem = currentItem,
                downloadsDir = downloadsDir,
                destination = destination,
                resolvedFileNameInitial = resolvedFileName,
                resolvedExt = resolvedExt,
                finalMime = finalMime,
                resolvedTotalBytes = resolvedTotalBytes,
                downloaded = downloaded
            )
            return
        } catch (_: PauseForWifiException) {
            handle.cancelAllResources()
            runCatching { response?.close() }
            response = null
            if (!isHandleStillValid(handle)) return
            val diskBytes = downloadedBytesOnDisk(downloadsDir, currentItem.fileName).coerceAtLeast(currentItem.downloadedBytes)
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
            awaitUnmeteredWifiConnected(
                context = appContext,
                isWifiOnlyStillEnabled = { wifiOnlyDownloads && isHandleStillValid(handle) },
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
            debugStage = "error:$debugStage:${t::class.simpleName}:${t.message}"
            val err = (t as? Exception) ?: IOException(t.message ?: t::class.simpleName ?: "Download error", t)
            markFailedIfActive(
                handle,
                currentItem,
                downloadedBytesOnDisk(downloadsDir, currentItem.fileName).coerceAtLeast(existingBytes),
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
        executeStreamConversionDownload(
            handle = handle,
            initialItem = initialItem,
            downloadsDir = downloadsDir,
            destination = destination,
            stageLabel = "hlsStart"
        ) { currentItem, workDir, muxedTempMp4, reportProgress ->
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
                onProgress = reportProgress
            )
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
        executeStreamConversionDownload(
            handle = handle,
            initialItem = initialItem,
            downloadsDir = downloadsDir,
            destination = destination,
            stageLabel = "dashStart"
        ) { _, workDir, muxedTempMp4, reportProgress ->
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
        var streamResp: Response? = null
        try {
            streamResp = openHttpCall(
                handle = handle,
                url = streamUrlOverride,
                userAgent = userAgent,
                referer = referer,
                rangeStart = 0L
            )
            handle.registerResponse(streamResp)
            if (!isHandleStillValid(handle)) return
            if (!streamResp.isSuccessful && streamResp.code != 206) {
                val msg = when (streamResp.code) {
                    401, 403 -> "Access denied (HTTP ${streamResp.code})"
                    404 -> "File not found (HTTP 404)"
                    else -> "HTTP ${streamResp.code}"
                }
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
                    val n = inputStream.read(buf)
                    if (n == -1) break
                    if (n > 0) {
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
        converter: suspend (
            currentItem: DownloadItem,
            workDir: File,
            muxedTempMp4: File,
            reportProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
        ) -> HlsToMp4Downloader.ConversionResult
    ) {
        if (!isHandleStillValid(handle)) return
        val desiredMp4Name = if (initialItem.fileName.endsWith(".mp4", ignoreCase = true)) {
            initialItem.fileName
        } else {
            val mp4Candidate = DownloadMetadataUtils.ensureMp4FileName(initialItem.fileName)
            deduplicateFileName(appContext, mp4Candidate, downloadsDir)
        }

        val currentItem = initialItem.copy(
            fileName = desiredMp4Name,
            extension = "mp4",
            mimeType = "video/mp4",
            isDownloading = true,
            status = DownloadStatus.RUNNING,
            errorReason = null
        )
        debugStage = stageLabel
        if (!runIfHandleActive(handle) {
                repository.upsert(currentItem)
                postProgressNotification(currentItem)
            }
        ) return

        val workDir = hlsWorkDirFor(downloadsDir, currentItem.id).apply { mkdirs() }
        val muxedTempMp4 = File(workDir, "muxed_output.mp4")
        speedTracker[currentItem.id] = SpeedSample(currentItem.downloadedBytes, System.currentTimeMillis(), 0L)

        val reportProgress: suspend (Long, Long) -> Unit = { downloadedBytes, estimatedTotalBytes ->
            val now = System.currentTimeMillis()
            val speed = computeSpeed(currentItem.id, downloadedBytes, now)
            val wrote = runIfHandleActive(handle) {
                repository.updateProgress(
                    id = currentItem.id,
                    downloadedBytes = downloadedBytes,
                    totalBytes = estimatedTotalBytes,
                    speedBytesPerSec = speed,
                    isDownloading = true,
                    status = DownloadStatus.RUNNING,
                    localUri = null,
                    errorReason = null
                )
                postProgressNotification(
                    currentItem.copy(
                        downloadedBytes = downloadedBytes,
                        totalBytes = estimatedTotalBytes,
                        speedBytesPerSec = speed,
                        isDownloading = true,
                        status = DownloadStatus.RUNNING
                    )
                )
            }
            if (!wrote) throw CancellationException("Download paused or cancelled")
            if (wifiOnlyDownloads && !isUnmeteredWifiConnected(appContext)) {
                throw PauseForWifiException()
            }
        }

        val result = converter(currentItem, workDir, muxedTempMp4, reportProgress)

        if (!isHandleStillValid(handle)) return
        val partFile = partFileFor(downloadsDir, desiredMp4Name)
        if (partFile.exists()) partFile.delete()
        if (!result.outputFile.renameTo(partFile)) {
            result.outputFile.copyTo(partFile, overwrite = true)
            result.outputFile.delete()
        }
        runCatching { workDir.deleteRecursively() }

        finalizeDownloadedPartFile(
            handle = handle,
            currentItem = currentItem,
            downloadsDir = downloadsDir,
            destination = destination,
            resolvedFileNameInitial = desiredMp4Name,
            resolvedExt = "mp4",
            finalMime = "video/mp4",
            resolvedTotalBytes = result.outputBytes,
            downloaded = result.outputBytes
        )
    }

    private suspend fun executeMultiThreadSegments(
        handle: ActiveDownloadHandle,
        item: DownloadItem,
        downloadUrl: String,
        userAgent: String,
        referer: String?,
        downloadsDir: File,
        fileName: String,
        totalBytes: Long,
        segments: List<DownloadSegment>
    ): Boolean {
        val initialSum = segments.sumOf { seg ->
            segmentFileFor(downloadsDir, fileName, seg.index)
                .takeIf { it.exists() }?.length()?.coerceAtMost(seg.expectedLength) ?: 0L
        }
        val totalDownloaded = AtomicLong(initialSum)
        val lastReportTimeMs = AtomicLong(System.currentTimeMillis())
        val lastReportedBytes = AtomicLong(initialSum)
        speedTracker[item.id] = SpeedSample(initialSum, lastReportTimeMs.get(), 0L)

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
                            downloadsDir = downloadsDir,
                            fileName = fileName,
                            totalBytes = totalBytes,
                            segment = seg,
                            totalDownloaded = totalDownloaded,
                            lastReportTimeMs = lastReportTimeMs,
                            lastReportedBytes = lastReportedBytes
                        )
                    }
                }.awaitAll()
            }
            true
        } catch (_: FallbackToSingleThreadException) {
            false
        }
    }

    private suspend fun downloadSingleSegment(
        handle: ActiveDownloadHandle,
        item: DownloadItem,
        url: String,
        userAgent: String,
        referer: String?,
        downloadsDir: File,
        fileName: String,
        totalBytes: Long,
        segment: DownloadSegment,
        totalDownloaded: AtomicLong,
        lastReportTimeMs: AtomicLong,
        lastReportedBytes: AtomicLong
    ) {
        val segFile = segmentFileFor(downloadsDir, fileName, segment.index)
        val expectedLen = segment.expectedLength
        var existingSegLen = if (segFile.exists()) segFile.length().coerceAtMost(expectedLen) else 0L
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
                rangeEnd = reqEnd
            )
            handle.registerResponse(segResp)
            if (!isHandleStillValid(handle)) {
                throw CancellationException("Download paused or cancelled")
            }
            if (segResp.code != 206) {
                throw FallbackToSingleThreadException()
            }
            val body = segResp.body ?: throw IOException("Empty segment response")
            var writtenInSeg = existingSegLen
            body.byteStream().use { input ->
                FileOutputStream(segFile, existingSegLen > 0L).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (writtenInSeg < expectedLen) {
                        currentCoroutineContext().ensureActive()
                        if (!isHandleStillValid(handle)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        val remaining = (expectedLen - writtenInSeg).coerceAtMost(buffer.size.toLong()).toInt()
                        val read = input.read(buffer, 0, remaining)
                        if (read == -1) break
                        if (!isHandleStillValid(handle)) {
                            throw CancellationException("Download paused or cancelled")
                        }
                        if (read > 0) {
                            output.write(buffer, 0, read)
                            writtenInSeg += read
                            val combined = totalDownloaded.addAndGet(read.toLong())
                            val now = System.currentTimeMillis()
                            val prevTime = lastReportTimeMs.get()
                            val prevBytes = lastReportedBytes.get()
                            if (now - prevTime >= 250L || combined - prevBytes >= 128 * 1024L) {
                                if (lastReportTimeMs.compareAndSet(prevTime, now)) {
                                    lastReportedBytes.set(combined)
                                    output.flush()
                                    val wrote = runIfHandleActive(handle) {
                                        val speed = computeSpeed(item.id, combined, now)
                                        repository.updateProgress(
                                            id = item.id,
                                            downloadedBytes = combined,
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = speed,
                                            isDownloading = true,
                                            status = DownloadStatus.RUNNING,
                                            localUri = null,
                                            errorReason = null
                                        )
                                        postProgressNotification(
                                            item.copy(
                                                downloadedBytes = combined,
                                                totalBytes = totalBytes,
                                                speedBytesPerSec = speed,
                                                isDownloading = true,
                                                status = DownloadStatus.RUNNING
                                            )
                                        )
                                    }
                                    if (!wrote) throw CancellationException("Download paused or cancelled")
                                    if (wifiOnlyDownloads && !isUnmeteredWifiConnected(appContext)) {
                                        throw PauseForWifiException()
                                    }
                                }
                            }
                        }
                    }
                    output.flush()
                }
            }
            if (writtenInSeg < expectedLen) {
                throw IOException("Segment ${segment.index} ended early ($writtenInSeg/$expectedLen)")
            }
        } finally {
            segResp?.let {
                handle.unregisterResponse(it)
                runCatching { it.close() }
            }
        }
    }

    private suspend fun finalizeDownloadedPartFile(
        handle: ActiveDownloadHandle,
        currentItem: DownloadItem,
        downloadsDir: File,
        destination: DownloadDestination?,
        resolvedFileNameInitial: String,
        resolvedExt: String,
        finalMime: String,
        resolvedTotalBytes: Long,
        downloaded: Long
    ) {
        currentCoroutineContext().ensureActive()
        if (!isHandleStillValid(handle)) return
        var resolvedFileName = resolvedFileNameInitial
        val partFile = partFileFor(downloadsDir, resolvedFileName)
        val targetFile = File(downloadsDir, resolvedFileName)
        val safTreeUri = destination?.treeUri?.takeIf { it.isNotBlank() }
        var finalSize = partFile.length().coerceAtLeast(downloaded)
        val localUri: String = if (safTreeUri != null) {
            val createdUri = writeFileToSafTree(appContext, safTreeUri, resolvedFileName, finalMime, partFile)
            if (createdUri != null) {
                partFile.delete()
                createdUri.toString()
            } else {
                val safeName = if (targetFile.exists() && targetFile != partFile) deduplicateFileName(appContext, resolvedFileName, downloadsDir) else resolvedFileName
                resolvedFileName = safeName
                val fallbackFile = File(downloadsDir, safeName)
                if (!partFile.renameTo(fallbackFile)) {
                    partFile.copyTo(fallbackFile, overwrite = true)
                    partFile.delete()
                }
                finalSize = fallbackFile.length().coerceAtLeast(downloaded)
                Uri.fromFile(fallbackFile).toString()
            }
        } else {
            val effectiveDirType = destination?.directoryType?.takeIf { it.isNotBlank() }
                ?: Environment.DIRECTORY_DOWNLOADS
            val mediaUri = if (effectiveDirType == Environment.DIRECTORY_DOWNLOADS) {
                writeFileToMediaStoreDownloads(appContext, resolvedFileName, finalMime, partFile)
            } else {
                null
            }
            if (mediaUri != null) {
                partFile.delete()
                mediaUri.toString()
            } else {
                val finalOutputFile = if (targetFile.exists() && targetFile != partFile) {
                    val safeName = deduplicateFileName(appContext, resolvedFileName, downloadsDir)
                    File(downloadsDir, safeName).also { resolvedFileName = safeName }
                } else {
                    targetFile
                }
                if (!partFile.renameTo(finalOutputFile)) {
                    partFile.copyTo(finalOutputFile, overwrite = true)
                    partFile.delete()
                }
                finalSize = finalOutputFile.length().coerceAtLeast(downloaded)
                Uri.fromFile(finalOutputFile).toString()
            }
        }

        val finalTotal = maxOf(resolvedTotalBytes, finalSize)
        val completed = currentItem.copy(
            fileName = resolvedFileName,
            extension = resolvedFileName.substringAfterLast('.', resolvedExt).lowercase(Locale.US),
            downloadedBytes = finalSize,
            totalBytes = finalTotal,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.COMPLETED,
            localUri = localUri,
            errorReason = null
        )
        debugStage = "upsertCompleted"
        val completedOk = runIfHandleActive(handle) {
            destinationsById.remove(currentItem.id)
            speedTracker.remove(currentItem.id)
            repository.upsert(completed)
            cancelProgressNotification(completed.id)
            postCompletionNotification(completed)
        }
        if (completedOk) {
            cleanupIdleMutexes()
            notifyUser("Downloaded ${completed.fileName}")
            debugStage = "done"
        }
    }

    private suspend fun openHttpCall(
        handle: ActiveDownloadHandle,
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long,
        rangeEnd: Long? = null
    ): Response {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })
            .header("Accept", "*/*")
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
            deriveOriginHeader(referer)?.let { origin ->
                builder.header("Origin", origin)
            }
        }
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (!cookies.isNullOrBlank()) {
            builder.header("Cookie", cookies)
        }
        if (rangeEnd != null && rangeEnd >= rangeStart) {
            builder.header("Range", "bytes=$rangeStart-$rangeEnd")
            builder.header("Accept-Encoding", "identity")
        } else if (rangeStart > 0L) {
            builder.header("Range", "bytes=$rangeStart-")
            builder.header("Accept-Encoding", "identity")
        }
        val call = httpClient.newCall(builder.build())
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
        val wrote = runIfHandleActive(handle) {
            speedTracker.remove(item.id)
            val failed = item.copy(
                downloadedBytes = downloadedBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.FAILED,
                errorReason = reason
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
            cancelProgressNotification(item.id)
            postCompletionNotification(failed)
        }
        if (wrote) {
            notifyUser("Download failed: $reason")
        }
    }

    private suspend fun markFailed(item: DownloadItem, downloadedBytes: Long, reason: String) {
        speedTracker.remove(item.id)
        val failed = item.copy(
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = 0L,
            isDownloading = false,
            status = DownloadStatus.FAILED,
            errorReason = reason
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
            val effectiveDirType = targetDirectoryType?.takeIf { it.isNotBlank() } ?: Environment.DIRECTORY_DOWNLOADS
            val localUri = if (!targetTreeUri.isNullOrBlank()) {
                val created = writeBytesToSafTree(appContext, targetTreeUri, fileName, mimeType, bytes)
                if (created != null) {
                    created.toString()
                } else {
                    targetFile.writeBytes(bytes)
                    Uri.fromFile(targetFile).toString()
                }
            } else {
                val mediaUri = if (effectiveDirType == Environment.DIRECTORY_DOWNLOADS) {
                    writeBytesToMediaStoreDownloads(appContext, fileName, mimeType, bytes)
                } else {
                    null
                }
                if (mediaUri != null) {
                    mediaUri.toString()
                } else {
                    targetFile.writeBytes(bytes)
                    Uri.fromFile(targetFile).toString()
                }
            }
            destinationsById.remove(id)
            val completed = DownloadItem(
                id = id,
                fileName = fileName,
                url = dataUrl.take(256),
                totalBytes = bytes.size.toLong(),
                downloadedBytes = bytes.size.toLong(),
                speedBytesPerSec = 0L,
                isDownloading = false,
                extension = extension,
                timestamp = System.currentTimeMillis(),
                systemDownloadId = -1L,
                localUri = localUri,
                mimeType = mimeType,
                status = DownloadStatus.COMPLETED
            )
            repository.upsert(completed)
            postCompletionNotification(completed)
            notifyUser("Downloaded $fileName")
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
        val partLen = downloadedBytesOnDisk(dir, item.fileName)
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
            val partLen = downloadedBytesOnDisk(dir, baseItem.fileName)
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
                userAgent = queuedReq?.userAgent ?: "",
                contentDisposition = queuedReq?.contentDisposition,
                referer = queuedReq?.referer,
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

        val dir = getDownloadsDirectoryForType(appContext, destinationsById[item.id]?.directoryType)
        val partLen = downloadedBytesOnDisk(dir, item.fileName)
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
            postProgressNotification(queued)
        }
        enqueueOrStartHttpDownload(queued, "", null, null)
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
        activeIds.forEach { pauseByIdInternal(it, dispatchNext = false) }
    }

    suspend fun resumeAll() {
        val items = repository.getAllOnce()
            .filter { !it.isCompleted && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) }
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
            speedTracker.remove(item.id)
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
        }
        repository.deleteCompleted()
        cleanupIdleMutexes()
    }

    suspend fun clearAll() {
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
                speedTracker.remove(item.id)
                cancelAllNotificationsForItem(item.id)
                if (!item.isCompleted) {
                    deleteLocalFileIfOwned(item)
                }
            }
        }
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
            cleanupMultiThreadTempFiles(dir, item.fileName)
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
        val statusText = if (etaText.isNotEmpty()) "$sizeText • $etaText" else sizeText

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
            setTextViewText(R.id.dl_notif_size, sizeText)
            setTextViewText(R.id.dl_notif_eta, etaText)
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(statusText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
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
        runCatching {
            NotificationManagerCompat.from(appContext).cancel(progressNotificationId(id))
        }
    }

    private fun cancelAllNotificationsForItem(id: String) {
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

        const val CHANNEL_PROGRESS_ID = "browson_downloads_progress"
        const val CHANNEL_COMPLETE_ID = "browson_downloads_complete"
        const val EXTRA_OPEN_DOWNLOADS = "com.example.EXTRA_OPEN_DOWNLOADS"
        const val EXTRA_DOWNLOAD_ID = "com.example.EXTRA_DOWNLOAD_ID"
        const val ACTION_NOTIFICATION_PAUSE = "com.example.DOWNLOAD_ACTION_PAUSE"
        const val ACTION_NOTIFICATION_CANCEL = "com.example.DOWNLOAD_ACTION_CANCEL"

        @Volatile
        private var activeManagerRef: WeakReference<BrowserDownloadManager>? = null

        fun dispatchNotificationAction(action: String, downloadId: String) {
            val mgr = activeManagerRef?.get() ?: return
            mgr.scope.launch {
                when (action) {
                    ACTION_NOTIFICATION_PAUSE -> mgr.pauseById(downloadId)
                    ACTION_NOTIFICATION_CANCEL -> mgr.cancelDownloadById(downloadId)
                }
            }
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
                    val buffer = ByteArray(16 * 1024)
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
            OkHttpClient.Builder()
                .connectionPool(okhttp3.ConnectionPool(5, 60L, TimeUnit.SECONDS))
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .followRedirects(true)
                .followSslRedirects(true)
                .retryOnConnectionFailure(true)
                .build()
        }

        fun defaultHttpClient(): OkHttpClient = sharedDefaultHttpClient

        private fun partFileFor(dir: File, fileName: String): File = File(dir, "$fileName.part")
        private fun multiThreadMetaFileFor(dir: File, fileName: String): File = File(dir, "$fileName.mt")
        private fun segmentFileFor(dir: File, fileName: String, index: Int): File = File(dir, "$fileName.part.seg$index")
        private fun hlsWorkDirFor(dir: File, downloadId: String): File = File(dir, ".hls_work_$downloadId")

        private fun downloadedBytesOnDisk(dir: File, fileName: String): Long {
            val partLen = partFileFor(dir, fileName).takeIf { it.exists() }?.length() ?: 0L
            if (partLen > 0L) return partLen
            val metaFile = multiThreadMetaFileFor(dir, fileName)
            val meta = readMultiThreadMetadata(metaFile) ?: return 0L
            return meta.segments.sumOf { seg ->
                segmentFileFor(dir, fileName, seg.index).takeIf { it.exists() }?.length() ?: 0L
            }
        }

        private fun cleanupMultiThreadTempFiles(dir: File, fileName: String) {
            runCatching {
                multiThreadMetaFileFor(dir, fileName).delete()
                dir.listFiles { f -> f.name.startsWith("$fileName.part.seg") }
                    ?.forEach { runCatching { it.delete() } }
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
            val arr = JSONArray()
            meta.segments.forEach { seg ->
                arr.put(
                    JSONObject()
                        .put("index", seg.index)
                        .put("start", seg.start)
                        .put("end", seg.end)
                )
            }
            val root = JSONObject()
                .put("totalBytes", meta.totalBytes)
                .put("segments", arr)
            file.writeText(root.toString())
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
                if (total > 0L && segs.isNotEmpty()) MultiThreadMeta(total, segs) else null
            }.getOrNull()
        }

        private fun mergeSegmentsToPartFile(
            downloadsDir: File,
            fileName: String,
            segments: List<DownloadSegment>,
            partFile: File
        ) {
            if (partFile.exists()) partFile.delete()
            FileOutputStream(partFile, false).use { out ->
                val buffer = ByteArray(32 * 1024)
                segments.sortedBy { it.index }.forEach { seg ->
                    val segFile = segmentFileFor(downloadsDir, fileName, seg.index)
                    segFile.inputStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                        }
                    }
                }
                out.flush()
            }
            cleanupMultiThreadTempFiles(downloadsDir, fileName)
        }

        private fun parseContentRangeTotal(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx + 1 >= header.length) return -1L
            return header.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
        }

        private fun parseContentRangeEnd(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val rangePart = header.substringAfter(' ', "").substringBefore('/').trim()
            val dashIdx = rangePart.indexOf('-')
            if (dashIdx < 0 || dashIdx + 1 >= rangePart.length) return -1L
            return rangePart.substring(dashIdx + 1).trim().toLongOrNull() ?: -1L
        }

        private fun friendlyNetworkError(e: Exception): String = when (e) {
            is UnknownHostException -> "No internet connection"
            is SocketTimeoutException -> "Connection timed out"
            is IOException -> e.message?.takeIf { it.isNotBlank() }?.take(60) ?: "Network error"
            else -> e.message?.takeIf { it.isNotBlank() }?.take(60) ?: "Download failed"
        }

        private fun isUnmeteredWifiConnected(context: Context): Boolean {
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
            val subFolder = when (cleanType) {
                Environment.DIRECTORY_DOWNLOADS -> "download/${BROWSON_FOLDER_NAME.lowercase(Locale.US)}"
                Environment.DIRECTORY_DOCUMENTS -> "documents"
                Environment.DIRECTORY_PICTURES -> "pictures"
                Environment.DIRECTORY_MUSIC -> "music"
                Environment.DIRECTORY_MOVIES -> "movies"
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
            context.contentResolver.openOutputStream(docUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
                out.flush()
            } ?: return@runCatching null
            docUri
        }.getOrNull()

        private fun writeFileToMediaStoreDownloads(
            context: Context,
            fileName: String,
            mimeType: String,
            sourceFile: File
        ): Uri? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            return runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$BROWSON_FOLDER_NAME")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val copied = resolver.openOutputStream(itemUri)?.use { out ->
                    sourceFile.inputStream().use { input -> input.copyTo(out) }
                    out.flush()
                    true
                } ?: false
                if (!copied) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    return@runCatching null
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                runCatching { resolver.update(itemUri, doneValues, null, null) }
                itemUri
            }.getOrNull()
        }

        private fun writeBytesToMediaStoreDownloads(
            context: Context,
            fileName: String,
            mimeType: String,
            bytes: ByteArray
        ): Uri? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            return runCatching {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$BROWSON_FOLDER_NAME")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching null
                val written = resolver.openOutputStream(itemUri)?.use { out ->
                    out.write(bytes)
                    out.flush()
                    true
                } ?: false
                if (!written) {
                    runCatching { resolver.delete(itemUri, null, null) }
                    return@runCatching null
                }
                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                runCatching { resolver.update(itemUri, doneValues, null, null) }
                itemUri
            }.getOrNull()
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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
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

        private fun deriveOriginHeader(url: String?): String? {
            val trimmed = url?.trim().orEmpty()
            val schemeEnd = trimmed.indexOf("://")
            if (schemeEnd <= 0) return null
            val scheme = trimmed.substring(0, schemeEnd).lowercase(Locale.US)
            val rest = trimmed.substring(schemeEnd + 3)
            val authority = rest.substringBefore('/').substringBefore('?').substringBefore('#')
            if (authority.isBlank()) return null
            return "$scheme://$authority"
        }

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

        fun formatSpeed(bytesPerSec: Long): String =
            DownloadMetadataUtils.formatSpeed(bytesPerSec)
    }
}
