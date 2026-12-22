package com.example.downloads

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.BrowserPreferencesStore

/**
 * Play-Policy-compliant dataSync Foreground Service keeping active file downloads alive
 * when Browson moves to the background or is swiped from Recents.
 * Holds a finite-timeout PARTIAL_WAKE_LOCK and WifiLock only while downloads run,
 * throttles notification updates to avoid binder spam, and hands off to expedited
 * WorkManager on Android 15+ onTimeout.
 */
class DownloadForegroundService : Service() {

    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseLocks()
            stopForegroundSafely()
            isForegroundActive = false
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val activeManager = BrowserDownloadManager.activeInstance()
        val managerCount = activeManager?.let { it.activeExecutionCount() + it.waitingQueueCount() } ?: 0
        val activeCount = (intent?.getIntExtra(EXTRA_ACTIVE_COUNT, managerCount) ?: managerCount)
            .coerceAtLeast(managerCount)
            .coerceAtLeast(if (intent == null) 0 else 1)
        val currentFileName = intent?.getStringExtra(EXTRA_CURRENT_FILE_NAME).orEmpty()
        val downloadedBytes = intent?.getLongExtra(EXTRA_DOWNLOADED_BYTES, 0L)?.coerceAtLeast(0L) ?: 0L
        val totalBytes = intent?.getLongExtra(EXTRA_TOTAL_BYTES, 0L)?.coerceAtLeast(0L) ?: 0L

        BrowserDownloadManager.ensureNotificationChannels(applicationContext)
        val notification = buildForegroundNotification(
            context = applicationContext,
            activeCount = activeCount.coerceAtLeast(1),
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

        if (!started || activeCount <= 0) {
            releaseLocks()
            isForegroundActive = false
            if (started) stopForegroundSafely()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        isForegroundActive = true
        lastNotificationSignature = notificationSignature(activeCount, currentFileName, downloadedBytes, totalBytes)
        lastNotificationUpdateMs = System.currentTimeMillis()
        acquireOrRenewLocks()
        return START_REDELIVER_INTENT
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        // Required on Android 15+ for dataSync foreground services to avoid RemoteServiceException.
        // Hand off promptly to expedited WorkManager so active downloads resume automatically.
        val wifiOnly = runCatching {
            BrowserPreferencesStore.isWifiOnlyDownloadsEnabled(applicationContext)
        }.getOrDefault(false)
        DownloadResumeWorker.schedule(applicationContext, wifiOnly = wifiOnly, replace = true)
        releaseLocks()
        isForegroundActive = false
        stopForegroundSafely()
        stopSelf(startId)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val manager = BrowserDownloadManager.activeInstance()
        val activeCount = manager?.let { it.activeExecutionCount() + it.waitingQueueCount() } ?: 0
        if (shouldKeepAliveOnTaskRemoved(activeCount)) {
            val wifiOnly = runCatching {
                BrowserPreferencesStore.isWifiOnlyDownloadsEnabled(applicationContext)
            }.getOrDefault(false)
            DownloadResumeWorker.schedule(applicationContext, wifiOnly = wifiOnly, replace = false)
            acquireOrRenewLocks()
        } else {
            releaseLocks()
            isForegroundActive = false
            stopForegroundSafely()
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        isForegroundActive = false
        releaseLocks()
        stopForegroundSafely()
        super.onDestroy()
    }

    private fun acquireOrRenewLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val wl = cpuWakeLock ?: pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Browson:ActiveDownloads"
            )?.apply {
                setReferenceCounted(false)
                cpuWakeLock = this
            }
            if (wl != null) {
                wl.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            @Suppress("DEPRECATION")
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val lock = wifiLock ?: wm?.createWifiLock(lockMode, "Browson:ActiveDownloadsWifi")?.apply {
                setReferenceCounted(false)
                wifiLock = this
            }
            if (lock != null && !lock.isHeld) {
                lock.acquire()
            }
        }
        lastLockRenewMs = System.currentTimeMillis()
    }

    private fun releaseLocks() {
        runCatching {
            cpuWakeLock?.let { if (it.isHeld) it.release() }
        }
        cpuWakeLock = null
        runCatching {
            wifiLock?.let { if (it.isHeld) it.release() }
        }
        wifiLock = null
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
        private const val WAKE_LOCK_TIMEOUT_MS = 30L * 60L * 1000L // Renewed while downloads stay active
        private const val MIN_NOTIFY_INTERVAL_MS = 750L

        @Volatile
        private var isForegroundActive: Boolean = false

        @Volatile
        private var lastNotificationUpdateMs: Long = 0L

        @Volatile
        private var lastNotificationSignature: String = ""

        @Volatile
        private var lastLockRenewMs: Long = 0L

        fun shouldRunForegroundService(activeDownloadCount: Int): Boolean = activeDownloadCount > 0

        internal fun shouldKeepAliveOnTaskRemoved(activeDownloadCount: Int): Boolean =
            activeDownloadCount > 0

        internal fun shouldThrottleNotificationUpdate(
            lastUpdateMs: Long,
            nowMs: Long,
            lastSignature: String,
            newSignature: String,
            minIntervalMs: Long = MIN_NOTIFY_INTERVAL_MS
        ): Boolean {
            if (lastSignature != newSignature && lastUpdateMs == 0L) return false
            val elapsed = (nowMs - lastUpdateMs).coerceAtLeast(0L)
            return elapsed < minIntervalMs && lastSignature == newSignature
        }

        private fun notificationSignature(
            activeCount: Int,
            currentFileName: String,
            downloadedBytes: Long,
            totalBytes: Long
        ): String {
            val pct = if (totalBytes > 0L) ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
            return "$activeCount|$currentFileName|$pct"
        }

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
            val safeDownloaded = downloadedBytes.coerceAtLeast(0L)
            val safeTotal = totalBytes.coerceAtLeast(0L)
            val nowMs = System.currentTimeMillis()
            val sig = notificationSignature(activeDownloadCount, currentFileName, safeDownloaded, safeTotal)

            // If the FGS is already running, update the notification directly without spamming
            // startForegroundService() IPC; only send a service intent periodically to renew the WakeLock.
            val needsLockRenewal = (nowMs - lastLockRenewMs) >= (WAKE_LOCK_TIMEOUT_MS / 2L)
            if (isForegroundActive && !needsLockRenewal) {
                if (!shouldThrottleNotificationUpdate(lastNotificationUpdateMs, nowMs, lastNotificationSignature, sig)) {
                    BrowserDownloadManager.ensureNotificationChannels(appCtx)
                    val notification = buildForegroundNotification(
                        context = appCtx,
                        activeCount = activeDownloadCount,
                        currentFileName = currentFileName,
                        downloadedBytes = safeDownloaded,
                        totalBytes = safeTotal
                    )
                    runCatching {
                        NotificationManagerCompat.from(appCtx).notify(FOREGROUND_NOTIFICATION_ID, notification)
                    }
                    lastNotificationSignature = sig
                    lastNotificationUpdateMs = nowMs
                }
                return
            }

            val intent = Intent(appCtx, DownloadForegroundService::class.java).apply {
                action = ACTION_SYNC
                putExtra(EXTRA_ACTIVE_COUNT, activeDownloadCount)
                putExtra(EXTRA_CURRENT_FILE_NAME, currentFileName)
                putExtra(EXTRA_DOWNLOADED_BYTES, safeDownloaded)
                putExtra(EXTRA_TOTAL_BYTES, safeTotal)
            }
            val started = runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
            if (started) {
                lastLockRenewMs = nowMs
                lastNotificationSignature = sig
                lastNotificationUpdateMs = nowMs
            } else {
                // Background FGS launch blocked by OS (e.g. Android 12+); fall back to expedited WorkManager.
                val wifiOnly = runCatching {
                    BrowserPreferencesStore.isWifiOnlyDownloadsEnabled(appCtx)
                }.getOrDefault(false)
                DownloadResumeWorker.schedule(appCtx, wifiOnly = wifiOnly, replace = false)
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext ?: context
            isForegroundActive = false
            lastNotificationSignature = ""
            lastNotificationUpdateMs = 0L
            lastLockRenewMs = 0L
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
