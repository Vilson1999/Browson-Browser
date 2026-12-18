package com.example.downloads

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Play-Policy-compliant dataSync Foreground Service keeping active file downloads alive
 * when Browson moves to the background. Implements onTimeout for Android 15+ compliance.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForegroundSafely()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1)?.coerceAtLeast(1) ?: 1
        val currentFileName = intent?.getStringExtra(EXTRA_CURRENT_FILE_NAME).orEmpty()
        val downloadedBytes = intent?.getLongExtra(EXTRA_DOWNLOADED_BYTES, 0L)?.coerceAtLeast(0L) ?: 0L
        val totalBytes = intent?.getLongExtra(EXTRA_TOTAL_BYTES, 0L)?.coerceAtLeast(0L) ?: 0L

        BrowserDownloadManager.ensureNotificationChannels(applicationContext)
        val notification = buildForegroundNotification(
            context = applicationContext,
            activeCount = activeCount,
            currentFileName = currentFileName,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes
        )

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Required on Android 15+ for dataSync foreground services to avoid RemoteServiceException.
        stopForegroundSafely()
        stopSelf(startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopForegroundSafely()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        stopForegroundSafely()
        super.onDestroy()
    }

    private fun stopForegroundSafely() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        const val FOREGROUND_NOTIFICATION_ID = 43090
        private const val ACTION_SYNC = "com.example.downloads.ACTION_SYNC_FGS"
        private const val ACTION_STOP = "com.example.downloads.ACTION_STOP_FGS"
        private const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        private const val EXTRA_CURRENT_FILE_NAME = "extra_current_file_name"
        private const val EXTRA_DOWNLOADED_BYTES = "extra_downloaded_bytes"
        private const val EXTRA_TOTAL_BYTES = "extra_total_bytes"

        fun shouldRunForegroundService(activeDownloadCount: Int): Boolean = activeDownloadCount > 0

        fun syncState(
            context: Context,
            activeDownloadCount: Int,
            currentFileName: String = "",
            downloadedBytes: Long = 0L,
            totalBytes: Long = 0L
        ) {
            val appCtx = context.applicationContext ?: context
            if (!shouldRunForegroundService(activeDownloadCount)) {
                stop(appCtx)
                return
            }
            val intent = Intent(appCtx, DownloadForegroundService::class.java).apply {
                action = ACTION_SYNC
                putExtra(EXTRA_ACTIVE_COUNT, activeDownloadCount)
                putExtra(EXTRA_CURRENT_FILE_NAME, currentFileName)
                putExtra(EXTRA_DOWNLOADED_BYTES, downloadedBytes.coerceAtLeast(0L))
                putExtra(EXTRA_TOTAL_BYTES, totalBytes.coerceAtLeast(0L))
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext ?: context
            runCatching {
                appCtx.stopService(Intent(appCtx, DownloadForegroundService::class.java))
            }
            runCatching {
                NotificationManagerCompat.from(appCtx).cancel(FOREGROUND_NOTIFICATION_ID)
            }
        }

        internal fun buildForegroundNotification(
            context: Context,
            activeCount: Int,
            currentFileName: String,
            downloadedBytes: Long,
            totalBytes: Long
        ): Notification {
            val title = if (activeCount <= 1 && currentFileName.isNotBlank()) {
                "Downloading $currentFileName"
            } else {
                "Downloading $activeCount ${if (activeCount == 1) "file" else "files"}"
            }
            val progressText = when {
                totalBytes > 0L -> {
                    val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                    "${BrowserDownloadManager.formatBytes(downloadedBytes)} / ${BrowserDownloadManager.formatBytes(totalBytes)} ($pct%)"
                }
                downloadedBytes > 0L -> BrowserDownloadManager.formatBytes(downloadedBytes)
                else -> "Transfer in progress"
            }
            val builder = NotificationCompat.Builder(context, BrowserDownloadManager.CHANNEL_PROGRESS_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(progressText)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setGroup(BrowserDownloadManager.GROUP_KEY_DOWNLOADS)
                .setGroupSummary(true)
                .setContentIntent(
                    BrowserDownloadManager.buildOpenDownloadsPendingIntent(
                        context,
                        FOREGROUND_NOTIFICATION_ID
                    )
                )
            if (totalBytes > 0L) {
                val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                builder.setProgress(100, pct, false)
            } else {
                builder.setProgress(0, 0, true)
            }
            return builder.build()
        }
    }
}
