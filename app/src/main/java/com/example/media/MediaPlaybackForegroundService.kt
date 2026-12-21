package com.example.media

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Play-Policy-compliant mediaPlayback Foreground Service allowing active web audio/video
 * playback and notification controls to stay alive reliably in the background.
 */
class MediaPlaybackForegroundService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            releaseWakeLockSafely()
            stopForegroundSafely(removeNotification = true)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val notification = latestNotification ?: WebMediaSessionController.buildFallbackForegroundNotification(
            context = applicationContext,
            title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Browson" },
            subtitle = intent?.getStringExtra(EXTRA_SUBTITLE).orEmpty().ifBlank { "Playing in Browson" },
            isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true,
            isYouTube = intent?.getBooleanExtra(EXTRA_IS_YOUTUBE, false) ?: false
        )

        val started = runCatching {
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
            true
        }.getOrDefault(false)

        if (!started) {
            releaseWakeLockSafely()
            stopSelf(startId)
            return START_NOT_STICKY
        }
        val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true
        if (isPlaying || BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
            acquireWakeLockSafely()
        } else {
            releaseWakeLockSafely()
        }
        return if (isPlaying || BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
            START_STICKY
        } else {
            START_NOT_STICKY
        }
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (BackgroundYouTubeMediaHost.hasActiveBackgroundPlayback()) {
            acquireWakeLockSafely()
            super.onTaskRemoved(rootIntent)
            return
        }
        releaseWakeLockSafely()
        latestNotification = null
        stopForegroundSafely(removeNotification = true)
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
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

        @Volatile
        private var latestNotification: Notification? = null

        fun startOrUpdate(
            context: Context,
            notification: Notification,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            isYouTube: Boolean = false
        ): Boolean {
            latestNotification = notification
            val appCtx = context.applicationContext ?: context
            val intent = Intent(appCtx, MediaPlaybackForegroundService::class.java).apply {
                action = ACTION_START_OR_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_YOUTUBE, isYouTube)
            }
            return runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context, clearNotificationState: Boolean = false) {
            if (clearNotificationState) {
                latestNotification = null
            }
            val appCtx = context.applicationContext ?: context
            runCatching {
                appCtx.stopService(Intent(appCtx, MediaPlaybackForegroundService::class.java))
            }
            if (clearNotificationState) {
                runCatching {
                    NotificationManagerCompat.from(appCtx).cancel(WebMediaSessionController.NOTIFICATION_ID)
                }
            }
        }
    }
}
