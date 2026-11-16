package com.example.downloads

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.Cursor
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BrowserDownloadManager(
    private val context: Context,
    private val repository: DownloadRepository,
    private val onStatusNotice: (String) -> Unit = {}
) {
    private val appContext: Context = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private data class SpeedSample(val bytes: Long, val timestampMs: Long, val speedBytesPerSec: Long)
    private val speedTracker = ConcurrentHashMap<String, SpeedSample>()

    private var pollingJob: Job? = null
    private var receiverRegistered = false

    @Volatile
    var wifiOnlyDownloads: Boolean = false

    private val completeReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                val systemId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                scope.launch {
                    if (systemId > 0L) {
                        syncSingleSystemDownload(systemId)
                    } else {
                        syncActiveDownloads()
                    }
                }
            }
        }
    }

    init {
        ensureNotificationChannels(appContext)
        registerDownloadCompleteReceiver()
        resumeTrackingIfNeeded()
    }

    private fun registerDownloadCompleteReceiver() {
        if (receiverRegistered) return
        runCatching {
            val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
            ContextCompat.registerReceiver(
                appContext,
                completeReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
    }

    fun release() {
        pollingJob?.cancel()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(completeReceiver) }
            receiverRegistered = false
        }
    }

    private fun resumeTrackingIfNeeded() {
        scope.launch {
            val active = repository.getActiveOnce()
            if (active.isNotEmpty()) {
                syncActiveDownloads()
                ensurePollingLoop()
            }
        }
    }

    suspend fun enqueueWebDownload(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L
    ): DownloadItem {
        val resolvedMime = resolveMimeType(url, mimeType)
        val rawFileName = guessSafeFileName(url, contentDisposition, resolvedMime)
        val uniqueFileName = deduplicateFileName(appContext, rawFileName)
        val ext = uniqueFileName.substringAfterLast('.', "").lowercase(Locale.US)
        val id = UUID.randomUUID().toString()
        val expectedBytes = contentLength.coerceAtLeast(0L)

        // Handle inline data: URIs directly without needing DownloadManager HTTP/HTTPS support
        if (url.startsWith("data:", ignoreCase = true)) {
            return handleDataUriDownload(id, uniqueFileName, url, resolvedMime, ext)
        }

        val initialItem = DownloadItem(
            id = id,
            fileName = uniqueFileName,
            url = url,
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
        repository.upsert(initialItem)
        postProgressNotification(initialItem)

        val systemId = enqueueSystemDownload(url, userAgent, uniqueFileName, resolvedMime)
        return if (systemId > 0L) {
            val updated = initialItem.copy(systemDownloadId = systemId)
            repository.updateSystemDownloadId(
                id = id,
                systemId = systemId,
                status = DownloadStatus.QUEUED,
                isDownloading = true
            )
            ensurePollingLoop()
            withContext(Dispatchers.Main) {
                onStatusNotice("Downloading $uniqueFileName")
            }
            updated
        } else {
            val failed = initialItem.copy(
                isDownloading = false,
                status = DownloadStatus.FAILED,
                errorReason = "Unsupported or invalid URL"
            )
            repository.updateProgress(
                id = id,
                downloadedBytes = 0L,
                totalBytes = expectedBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.FAILED,
                errorReason = failed.errorReason
            )
            postCompletionNotification(failed)
            withContext(Dispatchers.Main) {
                onStatusNotice("Download failed: ${failed.errorReason}")
            }
            failed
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
            withContext(Dispatchers.Main) {
                onStatusNotice("Downloaded $fileName")
            }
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

    private fun enqueueSystemDownload(
        url: String,
        userAgent: String,
        fileName: String,
        mimeType: String
    ): Long {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return -1L
        }
        return runCatching {
            val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: return -1L
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                if (mimeType.isNotBlank() && mimeType != "*/*") {
                    setMimeType(mimeType)
                }
                if (userAgent.isNotBlank()) {
                    addRequestHeader("User-Agent", userAgent)
                }
                val cookies = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
                if (!cookies.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookies)
                }
                setTitle(fileName)
                setDescription("Downloading via Browson")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                setAllowedOverMetered(!wifiOnlyDownloads)
                setAllowedOverRoaming(!wifiOnlyDownloads)
                setDestinationInExternalFilesDir(
                    appContext,
                    Environment.DIRECTORY_DOWNLOADS,
                    fileName
                )
            }
            dm.enqueue(request)
        }.getOrDefault(-1L)
    }

    private fun ensurePollingLoop() {
        if (pollingJob?.isActive == true) return
        pollingJob = scope.launch {
            while (isActive) {
                val hasActive = syncActiveDownloads()
                if (!hasActive) break
                delay(500L)
            }
        }
    }

    suspend fun syncActiveDownloads(): Boolean {
        val active = repository.getActiveOnce()
        if (active.isEmpty()) return false
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
            ?: return false

        var anyStillActive = false
        for (item in active) {
            if (item.systemDownloadId <= 0L) continue
            val stillRunning = queryAndUpdateDownload(dm, item)
            if (stillRunning) anyStillActive = true
        }
        return anyStillActive
    }

    private suspend fun syncSingleSystemDownload(systemId: Long) {
        val item = repository.getBySystemDownloadId(systemId) ?: return
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
        queryAndUpdateDownload(dm, item)
    }

    private suspend fun queryAndUpdateDownload(
        dm: DownloadManager,
        item: DownloadItem
    ): Boolean {
        val query = DownloadManager.Query().setFilterById(item.systemDownloadId)
        var cursor: Cursor? = null
        return try {
            cursor = dm.query(query)
            if (cursor != null && cursor.moveToFirst()) {
                val statusCol = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val downloadedCol = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val totalCol = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val uriCol = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                val reasonCol = cursor.getColumnIndex(DownloadManager.COLUMN_REASON)

                val dmStatus = if (statusCol >= 0) cursor.getInt(statusCol) else DownloadManager.STATUS_PENDING
                val downloadedBytes = if (downloadedCol >= 0) cursor.getLong(downloadedCol).coerceAtLeast(0L) else item.downloadedBytes
                val rawTotal = if (totalCol >= 0) cursor.getLong(totalCol) else -1L
                val totalBytes = if (rawTotal > 0L) rawTotal else item.totalBytes
                val localUri = if (uriCol >= 0) cursor.getString(uriCol) else item.localUri
                val reasonCode = if (reasonCol >= 0) cursor.getInt(reasonCol) else 0

                val now = System.currentTimeMillis()
                val speed = computeSpeed(item.id, downloadedBytes, now)

                when (dmStatus) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        speedTracker.remove(item.id)
                        val finalTotal = if (totalBytes > 0L) totalBytes else downloadedBytes
                        val updated = item.copy(
                            downloadedBytes = finalTotal,
                            totalBytes = finalTotal,
                            speedBytesPerSec = 0L,
                            isDownloading = false,
                            status = DownloadStatus.COMPLETED,
                            localUri = localUri,
                            errorReason = null
                        )
                        repository.updateProgress(
                            id = item.id,
                            downloadedBytes = updated.downloadedBytes,
                            totalBytes = updated.totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = false,
                            status = DownloadStatus.COMPLETED,
                            localUri = localUri,
                            errorReason = null
                        )
                        cancelProgressNotification(item.id)
                        postCompletionNotification(updated)
                        false
                    }
                    DownloadManager.STATUS_FAILED -> {
                        speedTracker.remove(item.id)
                        val reasonText = mapDownloadErrorReason(reasonCode)
                        val failed = item.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = false,
                            status = DownloadStatus.FAILED,
                            localUri = localUri,
                            errorReason = reasonText
                        )
                        repository.updateProgress(
                            id = item.id,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = false,
                            status = DownloadStatus.FAILED,
                            localUri = localUri,
                            errorReason = reasonText
                        )
                        cancelProgressNotification(item.id)
                        postCompletionNotification(failed)
                        false
                    }
                    DownloadManager.STATUS_PAUSED -> {
                        val paused = item.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            errorReason = mapPausedReason(reasonCode)
                        )
                        repository.updateProgress(
                            id = item.id,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            localUri = localUri,
                            errorReason = paused.errorReason
                        )
                        postProgressNotification(paused)
                        true
                    }
                    DownloadManager.STATUS_RUNNING -> {
                        val running = item.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = speed,
                            isDownloading = true,
                            status = DownloadStatus.RUNNING,
                            errorReason = null
                        )
                        repository.updateProgress(
                            id = item.id,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = speed,
                            isDownloading = true,
                            status = DownloadStatus.RUNNING,
                            localUri = localUri,
                            errorReason = null
                        )
                        postProgressNotification(running)
                        true
                    }
                    else -> {
                        val queued = item.copy(
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes,
                            speedBytesPerSec = 0L,
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            errorReason = null
                        )
                        postProgressNotification(queued)
                        true
                    }
                }
            } else {
                false
            }
        } catch (_: Exception) {
            false
        } finally {
            cursor?.close()
        }
    }

    private fun computeSpeed(id: String, downloadedBytes: Long, nowMs: Long): Long {
        val prev = speedTracker[id]
        if (prev == null) {
            speedTracker[id] = SpeedSample(downloadedBytes, nowMs, 0L)
            return 0L
        }
        val elapsedMs = nowMs - prev.timestampMs
        if (elapsedMs < 250L) return prev.speedBytesPerSec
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
        val dm = appContext.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        if (item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED) {
            if (item.systemDownloadId > 0L) {
                runCatching { dm?.remove(item.systemDownloadId) }
            }
            speedTracker.remove(item.id)
            cancelProgressNotification(item.id)
            repository.updateProgress(
                id = item.id,
                downloadedBytes = item.downloadedBytes,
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
        val newSystemId = enqueueSystemDownload(item.url, "", item.fileName, item.mimeType)
        if (newSystemId > 0L) {
            repository.updateSystemDownloadId(item.id, newSystemId, DownloadStatus.QUEUED, true)
            postProgressNotification(item.copy(systemDownloadId = newSystemId, isDownloading = true, status = DownloadStatus.QUEUED))
            ensurePollingLoop()
        } else {
            repository.updateProgress(
                id = item.id,
                downloadedBytes = item.downloadedBytes,
                totalBytes = item.totalBytes,
                speedBytesPerSec = 0L,
                isDownloading = false,
                status = DownloadStatus.FAILED,
                localUri = item.localUri,
                errorReason = "Unable to restart download"
            )
        }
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
            if (item.systemDownloadId > 0L) {
                runCatching { dm?.remove(item.systemDownloadId) }
            }
            speedTracker.remove(item.id)
            cancelAllNotificationsForItem(item.id)
        }
        repository.deleteAll()
    }

    private fun deleteLocalFileIfOwned(item: DownloadItem) {
        runCatching {
            val uriString = item.localUri
            if (!uriString.isNullOrBlank()) {
                val parsed = Uri.parse(uriString)
                if (parsed.scheme == "file" && parsed.path != null) {
                    File(parsed.path!!).delete()
                }
            }
            val fallback = File(getDownloadsDirectory(appContext), item.fileName)
            if (fallback.exists()) fallback.delete()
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
                val parsed = Uri.parse(uriStr)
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
            if (!File(dir, candidate).exists()) return candidate
            val dotIdx = baseName.lastIndexOf('.')
            val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
            val suffix = if (dotIdx > 0) baseName.substring(dotIdx) else ""
            var index = 1
            while (File(dir, candidate).exists() && index < 1000) {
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
