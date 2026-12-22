package com.example.media

import android.Manifest
import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Play-Policy-compliant mediaPlayback Foreground Service allowing active web audio/video
 * playback and notification controls to stay alive reliably in the background.
 *
 * Tracks foreground start/stop handshakes carefully to avoid Android 12–15
 * ForegroundServiceDidNotStartInTimeException and background start crashes.
 */
class MediaPlaybackForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeInstanceRef = WeakReference(this)
        val action = intent?.action
        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Browson" }
        val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE).orEmpty().ifBlank { "Playing in Browson" }
        val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true
        val isYouTube = intent?.getBooleanExtra(EXTRA_IS_YOUTUBE, false) ?: false

        val fallbackNotification = WebMediaSessionController.buildFallbackForegroundNotification(
            context = applicationContext,
            title = title,
            subtitle = subtitle,
            isPlaying = false,
            isYouTube = isYouTube
        )

        val removeNotification = intent?.getBooleanExtra(EXTRA_REMOVE_NOTIFICATION, latestNotification == null) ?: (latestNotification == null)
        if (action == ACTION_STOP || pendingStopAfterStart.getAndSet(false)) {
            if (!isRunningInForeground.get() && pendingStartRequested.get()) {
                // Fulfill any pending startForegroundService() contract before stopping to prevent
                // ForegroundServiceDidNotStartInTimeException on Android 12+.
                promoteToForeground(fallbackNotification, fallbackNotification)
            }
            pendingStartRequested.set(false)
            isRunningInForeground.set(false)
            releaseWakeLockSafely()
            stopForegroundSafely(removeNotification = removeNotification || latestNotification == null)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = latestNotification ?: fallbackNotification
        val started = promoteToForeground(notification, fallbackNotification)
        pendingStartRequested.set(false)

        if (!started) {
            isRunningInForeground.set(false)
            releaseWakeLockSafely()
            stopSelf(startId)
            return START_NOT_STICKY
        }

        isRunningInForeground.set(true)
        if (pendingStopAfterStart.getAndSet(false)) {
            isRunningInForeground.set(false)
            releaseWakeLockSafely()
            stopForegroundSafely(removeNotification = true)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        if (isPlaying || BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
            acquireWakeLockSafely()
        } else {
            releaseWakeLockSafely()
        }
        return START_NOT_STICKY
    }

    private fun promoteToForeground(
        primary: Notification,
        fallback: Notification
    ): Boolean {
        val primaryOk = runCatching {
            callStartForeground(primary)
            true
        }.getOrDefault(false)
        if (primaryOk) return true
        return runCatching {
            callStartForeground(fallback)
            true
        }.getOrDefault(false)
    }

    private fun callStartForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                WebMediaSessionController.NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(WebMediaSessionController.NOTIFICATION_ID, notification)
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
            acquireWakeLockSafely()
            super.onTaskRemoved(rootIntent)
            return
        }
        isRunningInForeground.set(false)
        pendingStartRequested.set(false)
        pendingStopAfterStart.set(false)
        releaseWakeLockSafely()
        latestNotification = null
        stopForegroundSafely(removeNotification = true)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        isRunningInForeground.set(false)
        pendingStartRequested.set(false)
        pendingStopAfterStart.set(false)
        releaseWakeLockSafely()
        stopForegroundSafely(removeNotification = latestNotification == null)
        super.onDestroy()
    }

    private fun acquireWakeLockSafely() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            val wl = wakeLock ?: pm.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "Browson:MediaPlaybackWakeLock"
            ).apply {
                setReferenceCounted(false)
            }.also { wakeLock = it }
            if (!wl.isHeld) {
                // 4-hour safety timeout avoids permanent wake lock leaks if process hangs.
                wl.acquire(4L * 60L * 60L * 1000L)
            }
        }
    }

    private fun releaseWakeLockSafely() {
        runCatching {
            wakeLock?.let { wl ->
                if (wl.isHeld) {
                    wl.release()
                }
            }
        }
        wakeLock = null
    }

    private fun stopForegroundSafely(removeNotification: Boolean) {
        runCatching {
            ServiceCompat.stopForeground(
                this,
                if (removeNotification) ServiceCompat.STOP_FOREGROUND_REMOVE
                else ServiceCompat.STOP_FOREGROUND_DETACH
            )
        }
    }

    companion object {
        private const val ACTION_START_OR_UPDATE = "com.example.media.ACTION_START_OR_UPDATE_FGS"
        private const val ACTION_STOP = "com.example.media.ACTION_STOP_FGS"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_SUBTITLE = "extra_subtitle"
        private const val EXTRA_IS_PLAYING = "extra_is_playing"
        private const val EXTRA_IS_YOUTUBE = "extra_is_youtube"
        private const val EXTRA_REMOVE_NOTIFICATION = "extra_remove_notification"

        @Volatile
        private var latestNotification: Notification? = null

        @Volatile
        private var activeInstanceRef: WeakReference<MediaPlaybackForegroundService>? = null

        private val isRunningInForeground = AtomicBoolean(false)
        private val pendingStartRequested = AtomicBoolean(false)
        private val pendingStopAfterStart = AtomicBoolean(false)

        private fun canPostNotifications(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED

        @android.annotation.SuppressLint("MissingPermission")
        private fun notifyIfPermitted(context: Context, notification: Notification) {
            if (!canPostNotifications(context)) return
            try {
                NotificationManagerCompat.from(context)
                    .notify(WebMediaSessionController.NOTIFICATION_ID, notification)
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }

        fun startOrUpdate(
            context: Context,
            notification: Notification,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            isYouTube: Boolean = false,
            postNotificationUpdate: Boolean = true
        ): Boolean {
            latestNotification = notification
            pendingStopAfterStart.set(false)
            val appCtx = context.applicationContext ?: context
            if (isRunningInForeground.get()) {
                activeInstanceRef?.get()?.let { svc ->
                    if (isPlaying || BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
                        svc.acquireWakeLockSafely()
                    } else {
                        svc.releaseWakeLockSafely()
                    }
                }
                if (postNotificationUpdate) {
                    notifyIfPermitted(appCtx, notification)
                }
                return true
            }
            val intent = Intent(appCtx, MediaPlaybackForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_YOUTUBE, isYouTube)
            }
            pendingStartRequested.set(true)
            val started = runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
            if (!started) {
                pendingStartRequested.set(false)
            }
            if (postNotificationUpdate) {
                notifyIfPermitted(appCtx, notification)
            }
            return started
        }

        fun stop(context: Context, clearNotificationState: Boolean = false) {
            if (clearNotificationState) {
                latestNotification = null
            }
            val appCtx = context.applicationContext ?: context
            if (pendingStartRequested.get() && !isRunningInForeground.get()) {
                // Defer actual stop until onStartCommand fulfills startForeground().
                pendingStopAfterStart.set(true)
                if (clearNotificationState) {
                    runCatching {
                        NotificationManagerCompat.from(appCtx).cancel(WebMediaSessionController.NOTIFICATION_ID)
                    }
                }
                return
            }
            if (isRunningInForeground.get()) {
                val stopIntent = Intent(appCtx, MediaPlaybackForegroundService::class.java).apply {
                    action = ACTION_STOP
                    putExtra(EXTRA_REMOVE_NOTIFICATION, clearNotificationState)
                }
                val sent = runCatching {
                    appCtx.startService(stopIntent)
                    true
                }.getOrDefault(false)
                if (!sent) {
                    runCatching {
                        appCtx.stopService(Intent(appCtx, MediaPlaybackForegroundService::class.java))
                    }
                    isRunningInForeground.set(false)
                }
            } else {
                runCatching {
                    appCtx.stopService(Intent(appCtx, MediaPlaybackForegroundService::class.java))
                }
            }
            if (clearNotificationState) {
                runCatching {
                    NotificationManagerCompat.from(appCtx).cancel(WebMediaSessionController.NOTIFICATION_ID)
                }
            }
        }
    }
}
