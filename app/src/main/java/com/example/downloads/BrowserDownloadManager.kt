package com.example.downloads

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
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
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.UnknownHostException
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class BrowserDownloadManager(
    private val context: Context,
    private val repository: DownloadRepository,
    private val onStatusNotice: (String) -> Unit = {},
    private val httpClient: OkHttpClient = defaultHttpClient()
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class SpeedSample(val bytes: Long, val timestampMs: Long, val speedBytesPerSec: Long)
    private val speedTracker = ConcurrentHashMap<String, SpeedSample>()
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val jobLock = Any()
    private val userTouchedIds = HashSet<String>()

    @Volatile
    var wifiOnlyDownloads: Boolean = false

    @Volatile
    internal var debugStage: String = "init"

    init {
        ensureNotificationChannels(appContext)
        resumeTrackingIfNeeded()
    }

    fun release() {
        synchronized(jobLock) {
            activeJobs.values.forEach { it.cancel() }
            activeJobs.clear()
            userTouchedIds.clear()
        }
        speedTracker.clear()
        scope.cancel()
    }

    private fun resumeTrackingIfNeeded() {
        scope.launch {
            val active = runCatching { repository.getActiveOnce() }.getOrDefault(emptyList())
            for (item in active) {
                val alreadyManaged = synchronized(jobLock) {
                    item.id in userTouchedIds || activeJobs.containsKey(item.id)
                }
                if (alreadyManaged) continue

                if (item.url.startsWith("http://", ignoreCase = true) ||
                    item.url.startsWith("https://", ignoreCase = true)
                ) {
                    if (item.systemDownloadId > 0L) {
                        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                        runCatching { dm?.remove(item.systemDownloadId) }
                    }
                    startHttpDownloadJob(
                        item = item.copy(systemDownloadId = -1L, status = DownloadStatus.QUEUED, isDownloading = true),
                        userAgent = "",
                        contentDisposition = null,
                        referer = null,
                        onlyIfNotUserTouched = true
                    )
                } else {
                    val stillUnmanaged = synchronized(jobLock) {
                        item.id !in userTouchedIds && !activeJobs.containsKey(item.id)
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

    suspend fun enqueueWebDownload(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L,
        referer: String? = null
    ): DownloadItem {
        val trimmedUrl = url.trim()
        val resolvedMime = resolveMimeType(trimmedUrl, mimeType)
        val rawFileName = guessSafeFileName(trimmedUrl, contentDisposition, resolvedMime)
        val uniqueFileName = deduplicateFileName(appContext, rawFileName)
        val ext = uniqueFileName.substringAfterLast('.', "").lowercase(Locale.US)
        val id = UUID.randomUUID().toString()
        val expectedBytes = contentLength.coerceAtLeast(0L)

        synchronized(jobLock) {
            userTouchedIds.add(id)
        }

        if (trimmedUrl.startsWith("data:", ignoreCase = true)) {
            return handleDataUriDownload(id, uniqueFileName, trimmedUrl, resolvedMime, ext)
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
        postProgressNotification(initialItem)
        startHttpDownloadJob(initialItem, userAgent, contentDisposition, referer)
        notifyUser("Downloading $uniqueFileName")
        return initialItem
    }

    private fun startHttpDownloadJob(
        item: DownloadItem,
        userAgent: String,
        contentDisposition: String?,
        referer: String?,
        onlyIfNotUserTouched: Boolean = false
    ) {
        synchronized(jobLock) {
            if (onlyIfNotUserTouched) {
                if (item.id in userTouchedIds || activeJobs.containsKey(item.id)) return
            } else {
                userTouchedIds.add(item.id)
                activeJobs.remove(item.id)?.cancel()
            }
            lateinit var job: Job
            job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    executeHttpDownload(item, userAgent, contentDisposition, referer)
                } finally {
                    synchronized(jobLock) {
                        activeJobs.remove(item.id, job)
                    }
                }
            }
            activeJobs[item.id] = job
            job.start()
        }
    }

    private suspend fun executeHttpDownload(
        initialItem: DownloadItem,
        userAgent: String,
        contentDisposition: String?,
        referer: String?
    ) {
        var currentItem = initialItem
        val downloadsDir = getDownloadsDirectory(appContext).apply { mkdirs() }

        while (wifiOnlyDownloads && !isUnmeteredWifiConnected(appContext)) {
            currentCoroutineContext().ensureActive()
            val waiting = currentItem.copy(
                isDownloading = true,
                status = DownloadStatus.QUEUED,
                speedBytesPerSec = 0L,
                errorReason = "Waiting for Wi-Fi"
            )
            currentItem = waiting
            repository.upsert(waiting)
            postProgressNotification(waiting)
            delay(1500L)
        }

        if (currentItem.errorReason == "Waiting for Wi-Fi") {
            currentItem = currentItem.copy(errorReason = null)
            repository.upsert(currentItem)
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

        var response: Response? = null
        try {
            debugStage = "openHttpCall"
            response = openHttpCall(currentItem.url, userAgent, referer, existingBytes)
            debugStage = "gotResponse:${response.code}"
            if (response.code == 416 && existingBytes > 0L) {
                response.close()
                initialPartFile.delete()
                existingBytes = 0L
                response = openHttpCall(currentItem.url, userAgent, referer, 0L)
            }

            if (!response.isSuccessful && response.code != 206) {
                val msg = when (response.code) {
                    401, 403 -> "Access denied (HTTP ${response.code})"
                    404 -> "File not found (HTTP 404)"
                    else -> "HTTP ${response.code}"
                }
                markFailed(currentItem, existingBytes, msg)
                return
            }

            val isResumed = response.code == 206 && existingBytes > 0L
            if (!isResumed) {
                existingBytes = 0L
            }

            val respDisposition = response.header("Content-Disposition") ?: contentDisposition
            val respMimeHeader = response.header("Content-Type")?.substringBefore(';')?.trim()
            val finalMime = resolveMimeType(currentItem.fileName, respMimeHeader ?: currentItem.mimeType)

            var resolvedFileName = currentItem.fileName
            var resolvedExt = currentItem.extension
            if (!isResumed && (resolvedFileName.startsWith("download_") || resolvedFileName.endsWith(".bin"))) {
                val refinedRaw = guessSafeFileName(
                    response.request.url.toString(),
                    respDisposition,
                    finalMime
                )
                if (refinedRaw.isNotBlank() && !refinedRaw.endsWith(".bin")) {
                    val uniqueRefined = deduplicateFileName(appContext, refinedRaw)
                    if (uniqueRefined != resolvedFileName) {
                        val oldPart = partFileFor(downloadsDir, resolvedFileName)
                        resolvedFileName = uniqueRefined
                        resolvedExt = uniqueRefined.substringAfterLast('.', "").lowercase(Locale.US)
                        val newPart = partFileFor(downloadsDir, resolvedFileName)
                        if (oldPart.exists()) oldPart.renameTo(newPart)
                    }
                }
            }

            val body = response.body ?: run {
                markFailed(currentItem, existingBytes, "Empty server response")
                return
            }

            val contentLength = body.contentLength()
            val totalFromRange = parseContentRangeTotal(response.header("Content-Range"))
            val resolvedTotalBytes = when {
                totalFromRange > 0L -> totalFromRange
                contentLength > 0L -> existingBytes + contentLength
                currentItem.totalBytes > 0L -> currentItem.totalBytes
                else -> 0L
            }

            val partFile = partFileFor(downloadsDir, resolvedFileName)
            val targetFile = File(downloadsDir, resolvedFileName)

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
            repository.upsert(currentItem)
            debugStage = "postProgressNotification"
            postProgressNotification(currentItem)

            var downloaded = existingBytes
            var lastReportTimeMs = System.currentTimeMillis()
            var lastReportedBytes = downloaded

            debugStage = "openStreams"
            body.byteStream().use { input ->
                debugStage = "openFileOutputStream:${partFile.absolutePath}"
                FileOutputStream(partFile, isResumed).use { output ->
                    debugStage = "readingLoop"
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        if (read > 0) {
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportTimeMs >= 300L || downloaded - lastReportedBytes >= 256 * 1024L) {
                                val speed = computeSpeed(currentItem.id, downloaded, now)
                                val updatedTotal = if (resolvedTotalBytes > 0L) maxOf(resolvedTotalBytes, downloaded) else 0L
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
                                lastReportTimeMs = now
                                lastReportedBytes = downloaded
                            }
                        }
                    }
                    output.flush()
                }
            }

            currentCoroutineContext().ensureActive()
            val finalOutputFile = if (targetFile.exists() && targetFile != partFile) {
                val safeName = deduplicateFileName(appContext, resolvedFileName)
                File(downloadsDir, safeName).also { resolvedFileName = safeName }
            } else {
                targetFile
            }
            if (!partFile.renameTo(finalOutputFile)) {
                partFile.copyTo(finalOutputFile, overwrite = true)
                partFile.delete()
            }

            speedTracker.remove(currentItem.id)
            val finalSize = finalOutputFile.length().coerceAtLeast(downloaded)
            val finalTotal = maxOf(resolvedTotalBytes, finalSize)
            val localUri = Uri.fromFile(finalOutputFile).toString()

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
            repository.upsert(completed)
            cancelProgressNotification(completed.id)
            postCompletionNotification(completed)
            notifyUser("Downloaded ${completed.fileName}")
            debugStage = "done"
        } catch (ce: CancellationException) {
            debugStage = "cancelled:$debugStage:${ce.message}"
            throw ce
        } catch (t: Throwable) {
            debugStage = "error:$debugStage:${t::class.simpleName}:${t.message}"
            val err = (t as? Exception) ?: IOException(t.message ?: t::class.simpleName ?: "Download error", t)
            markFailed(currentItem, partFileFor(downloadsDir, currentItem.fileName).takeIf { it.exists() }?.length() ?: existingBytes, friendlyNetworkError(err))
        } finally {
            runCatching { response?.close() }
        }
    }

    private suspend fun openHttpCall(
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long
    ): Response {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent.ifBlank { DEFAULT_MOBILE_UA })
            .header("Accept", "*/*")
        if (!referer.isNullOrBlank()) {
            builder.header("Referer", referer)
        }
        val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
        if (!cookies.isNullOrBlank()) {
            builder.header("Cookie", cookies)
        }
        if (rangeStart > 0L) {
            builder.header("Range", "bytes=$rangeStart-")
        }
        val call = httpClient.newCall(builder.build())
        val job = currentCoroutineContext()[Job]
        val handle = job?.invokeOnCompletion { cause ->
            if (cause != null) runCatching { call.cancel() }
        }
        return try {
            call.execute()
        } finally {
            handle?.dispose()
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
        extension: String
    ): DownloadItem = withContext(Dispatchers.IO) {
        val dir = getDownloadsDirectory(appContext)
        dir.mkdirs()
        val targetFile = File(dir, fileName)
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
            targetFile.writeBytes(bytes)
            val localUri = Uri.fromFile(targetFile).toString()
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
        return active.isNotEmpty() || activeJobs.isNotEmpty()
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
        if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
            synchronized(jobLock) {
                userTouchedIds.add(item.id)
                activeJobs.remove(item.id)?.cancel()
            }
            if (item.systemDownloadId > 0L) {
                val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                runCatching { dm?.remove(item.systemDownloadId) }
            }
            speedTracker.remove(item.id)
            cancelProgressNotification(item.id)
            val partLen = partFileFor(getDownloadsDirectory(appContext), item.fileName)
                .takeIf { it.exists() }?.length() ?: 0L
            val savedBytes = maxOf(item.downloadedBytes, partLen)
            repository.updateProgress(
                id = item.id,
                downloadedBytes = savedBytes,
                totalBytes = item.totalBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.PAUSED,
                localUri = item.localUri,
                errorReason = null
            )
            repository.updateSystemDownloadId(item.id, -1L, DownloadStatus.PAUSED, false)
        } else if (!item.isCompleted) {
            retryOrResume(item)
        }
    }

    suspend fun retryOrResume(item: DownloadItem) {
        if (item.isCompleted) return
        synchronized(jobLock) {
            userTouchedIds.add(item.id)
            activeJobs.remove(item.id)?.cancel()
        }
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

        val queued = item.copy(
            systemDownloadId = -1L,
            isDownloading = true,
            status = DownloadStatus.QUEUED,
            speedBytesPerSec = 0L,
            errorReason = null
        )
        repository.upsert(queued)
        postProgressNotification(queued)
        startHttpDownloadJob(queued, "", null, null)
    }

    suspend fun pauseAll() {
        val items = repository.getActiveOnce()
        items.forEach { pauseOrResume(it) }
    }

    suspend fun resumeAll() {
        val items = repository.getAllOnce()
            .filter { !it.isCompleted && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED) }
        items.forEach { retryOrResume(it) }
    }

    suspend fun deleteDownload(item: DownloadItem) {
        synchronized(jobLock) {
            userTouchedIds.add(item.id)
            activeJobs.remove(item.id)?.cancel()
        }
        if (item.systemDownloadId > 0L) {
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            runCatching { dm?.remove(item.systemDownloadId) }
        }
        speedTracker.remove(item.id)
        cancelAllNotificationsForItem(item.id)
        deleteLocalFileIfOwned(item)
        repository.deleteById(item.id)
    }

    suspend fun clearCompleted() {
        val completed = repository.getAllOnce().filter { it.isCompleted }
        completed.forEach { cancelAllNotificationsForItem(it.id) }
        repository.deleteCompleted()
    }

    suspend fun clearAll() {
        val all = repository.getAllOnce()
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        all.forEach { item ->
            synchronized(jobLock) {
                userTouchedIds.add(item.id)
                activeJobs.remove(item.id)?.cancel()
            }
            if (item.systemDownloadId > 0L) {
                runCatching { dm?.remove(item.systemDownloadId) }
            }
            speedTracker.remove(item.id)
            cancelAllNotificationsForItem(item.id)
            if (!item.isCompleted) {
                deleteLocalFileIfOwned(item)
            }
        }
        repository.deleteAll()
    }

    private fun deleteLocalFileIfOwned(item: DownloadItem) {
        runCatching {
            val dir = getDownloadsDirectory(appContext)
            val uriString = item.localUri
            if (!uriString.isNullOrBlank()) {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "file" && parsed.path != null) {
                    File(parsed.path!!).delete()
                }
            }
            val fallback = File(dir, item.fileName)
            if (fallback.exists()) fallback.delete()
            val part = partFileFor(dir, item.fileName)
            if (part.exists()) part.delete()
        }
    }

    @SuppressLint("MissingPermission")
    fun postProgressNotification(item: DownloadItem) {
        if (!canPostNotifications(appContext)) return
        ensureNotificationChannels(appContext)
        val percent = if (item.totalBytes > 0L) {
            ((item.downloadedBytes * 100L) / item.totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }
        val indeterminate = item.totalBytes <= 0L
        val statusText = buildString {
            if (!indeterminate) {
                append("$percent% • ")
                append("${formatBytes(item.downloadedBytes)} / ${formatBytes(item.totalBytes)}")
            } else {
                append("Downloading • ${formatBytes(item.downloadedBytes)}")
            }
            if (item.speedBytesPerSec > 0L) {
                append(" • ${formatSpeed(item.speedBytesPerSec)}")
            }
        }

        val notification = NotificationCompat.Builder(appContext, CHANNEL_PROGRESS_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(item.fileName)
            .setContentText(statusText)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, indeterminate)
            .setContentIntent(buildOpenDownloadsPendingIntent(appContext, item.id.hashCode()))
            .build()

        runCatching {
            NotificationManagerCompat.from(appContext)
                .notify(progressNotificationId(item.id), notification)
        }
    }

    @SuppressLint("MissingPermission")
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
        const val CHANNEL_PROGRESS_ID = "browson_downloads_progress"
        const val CHANNEL_COMPLETE_ID = "browson_downloads_complete"
        const val EXTRA_OPEN_DOWNLOADS = "com.example.EXTRA_OPEN_DOWNLOADS"

        private const val DEFAULT_MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()

        private fun partFileFor(dir: File, fileName: String): File = File(dir, "$fileName.part")

        private fun parseContentRangeTotal(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val slashIdx = header.lastIndexOf('/')
            if (slashIdx < 0 || slashIdx + 1 >= header.length) return -1L
            return header.substring(slashIdx + 1).trim().toLongOrNull() ?: -1L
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

        fun progressNotificationId(id: String): Int = (id.hashCode() and 0x7FFFFFFF)
        fun completionNotificationId(id: String): Int = ((id.hashCode() xor 0x5A5A5A5A) and 0x7FFFFFFF)

        fun getDownloadsDirectory(context: Context): File =
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: File(context.filesDir, "Download")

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

        fun guessSafeFileName(
            url: String,
            contentDisposition: String?,
            mimeType: String?
        ): String {
            val guessed = runCatching {
                URLUtil.guessFileName(url, contentDisposition, mimeType)
            }.getOrNull().orEmpty()
            val cleaned = guessed.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
            return if (cleaned.isNotBlank() && cleaned != ".bin") {
                cleaned
            } else {
                val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)?.let { ".$it" } ?: ".bin"
                "download_${System.currentTimeMillis()}$ext"
            }
        }

        fun resolveMimeType(urlOrName: String, rawMime: String?): String {
            val trimmed = rawMime?.substringBefore(';')?.trim()
            if (!trimmed.isNullOrBlank() && trimmed != "application/octet-stream" && trimmed != "*/*") {
                return trimmed
            }
            val ext = urlOrName.substringBefore('?').substringBefore('#')
                .substringAfterLast('.', "")
                .lowercase(Locale.US)
            val fromMap = if (ext.isNotBlank()) {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            } else {
                null
            }
            return fromMap ?: trimmed?.ifBlank { "*/*" } ?: "*/*"
        }

        fun deduplicateFileName(context: Context, baseName: String): String {
            val dir = getDownloadsDirectory(context)
            var candidate = baseName
            if (!File(dir, candidate).exists() && !partFileFor(dir, candidate).exists()) return candidate
            val dotIdx = baseName.lastIndexOf('.')
            val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
            val suffix = if (dotIdx > 0) baseName.substring(dotIdx) else ""
            var index = 1
            while ((File(dir, candidate).exists() || partFileFor(dir, candidate).exists()) && index < 1000) {
                candidate = "$stem ($index)$suffix"
                index++
            }
            return candidate
        }

        fun mapDownloadErrorReason(reason: Int): String = when (reason) {
            DownloadManager.ERROR_CANNOT_RESUME -> "Cannot resume download"
            DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage unavailable"
            DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "File already exists"
            DownloadManager.ERROR_FILE_ERROR -> "File write error"
            DownloadManager.ERROR_HTTP_DATA_ERROR -> "Network data error"
            DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Insufficient storage"
            DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Too many redirects"
            DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "Server rejected download"
            else -> if (reason in 400..599) "HTTP $reason" else "Download interrupted"
        }

        fun mapPausedReason(reason: Int): String = when (reason) {
            DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
            DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for network"
            DownloadManager.PAUSED_WAITING_TO_RETRY -> "Retrying..."
            else -> "Paused"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
                mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
                kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
                else -> "$bytes B"
            }
        }

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "0 KB/s"
            val kb = bytesPerSec / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) {
                String.format(Locale.US, "%.1f MB/s", mb)
            } else {
                String.format(Locale.US, "%.0f KB/s", kb)
            }
        }
    }
}
