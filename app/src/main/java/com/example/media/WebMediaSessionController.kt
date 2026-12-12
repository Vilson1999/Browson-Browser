package com.example.media

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import java.lang.ref.WeakReference

class WebMediaSessionController(
    context: Context,
    private val onTogglePlayPause: () -> Unit,
    private val onEnterPip: () -> Unit,
    private val onDismiss: () -> Unit
) {
    private val appContext = context.applicationContext
    private var mediaSession: MediaSession? = null
    private var isCurrentlyShowing: Boolean = false
    private var lastTitle: String = ""
    private var lastSubtitle: String = ""
    private var isPausedState: Boolean = false

    init {
        activeControllerRef = WeakReference(this)
    }

    fun updatePlayback(
        isPlayingWebVideo: Boolean,
        title: String,
        subtitle: String
    ) {
        if (!isPlayingWebVideo) {
            hide()
            return
        }
        isPausedState = false
        val cleanTitle = title.trim().ifBlank { "Web Video" }
        val cleanSubtitle = subtitle.trim().ifBlank { "Playing in Browson" }
        ensureSession()
        updateSessionMetadataAndState(cleanTitle, cleanSubtitle, isPlaying = true)
        postNotification(cleanTitle, cleanSubtitle, isPlaying = true)
        lastTitle = cleanTitle
        lastSubtitle = cleanSubtitle
        isCurrentlyShowing = true
    }

    fun setPausedDisplay() {
        if (!isCurrentlyShowing) return
        isPausedState = true
        updateSessionMetadataAndState(
            lastTitle.ifBlank { "Web Video" },
            lastSubtitle.ifBlank { "Paused in Browson" },
            isPlaying = false
        )
        postNotification(
            lastTitle.ifBlank { "Web Video" },
            lastSubtitle.ifBlank { "Paused in Browson" },
            isPlaying = false
        )
    }

    fun hide() {
        if (isCurrentlyShowing) {
            runCatching { NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID) }
        }
        isCurrentlyShowing = false
        mediaSession?.isActive = false
    }

    fun release() {
        hide()
        runCatching { mediaSession?.release() }
        mediaSession = null
        if (activeControllerRef?.get() === this) {
            activeControllerRef = null
        }
    }

    private fun ensureSession() {
        if (mediaSession != null) {
            mediaSession?.isActive = true
            return
        }
        val session = runCatching {
            MediaSession(appContext, "BrowsonWebMediaSession").apply {
                setCallback(object : MediaSession.Callback() {
                    override fun onPlay() {
                        onTogglePlayPause()
                    }

                    override fun onPause() {
                        onTogglePlayPause()
                    }

                    override fun onStop() {
                        hide()
                        onDismiss()
                    }
                })
                isActive = true
            }
        }.getOrNull()
        mediaSession = session
    }

    private fun updateSessionMetadataAndState(title: String, subtitle: String, isPlaying: Boolean) {
        val session = mediaSession ?: return
        runCatching {
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
                    .build()
            )
            val state = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP
                )
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    if (isPlaying) 1f else 0f
                )
                .build()
            session.setPlaybackState(state)
        }
    }

    @SuppressLint("MissingPermission", "NotificationPermission")
    private fun postNotification(title: String, subtitle: String, isPlaying: Boolean) {
        if (!canPostNotifications(appContext)) return
        ensureChannel(appContext)

        val openIntent = PendingIntent.getActivity(
            appContext,
            REQ_OPEN,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleIntent = buildActionPendingIntent(ACTION_TOGGLE_PLAY, REQ_TOGGLE)
        val pipIntent = buildActionPendingIntent(ACTION_PIP, REQ_PIP)
        val dismissIntent = buildActionPendingIntent(ACTION_DISMISS, REQ_DISMISS)

        val builder = NotificationCompat.Builder(appContext, CHANNEL_MEDIA_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setContentIntent(openIntent)
            .addAction(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                toggleIntent
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.addAction(
                android.R.drawable.ic_menu_crop,
                "PiP",
                pipIntent
            )
        }
        builder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Dismiss",
            dismissIntent
        )

        runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, builder.build())
        }
    }

    private fun buildActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(appContext, WebMediaActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            appContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val CHANNEL_MEDIA_ID = "browson_media_playback"
        const val ACTION_TOGGLE_PLAY = "com.example.MEDIA_ACTION_TOGGLE_PLAY"
        const val ACTION_PIP = "com.example.MEDIA_ACTION_PIP"
        const val ACTION_DISMISS = "com.example.MEDIA_ACTION_DISMISS"
        private const val NOTIFICATION_ID = 42081
        private const val REQ_OPEN = 4201
        private const val REQ_TOGGLE = 4202
        private const val REQ_PIP = 4203
        private const val REQ_DISMISS = 4204

        @Volatile
        private var activeControllerRef: WeakReference<WebMediaSessionController>? = null

        fun dispatchBroadcastAction(action: String) {
            val controller = activeControllerRef?.get() ?: return
            when (action) {
                ACTION_TOGGLE_PLAY -> controller.onTogglePlayPause()
                ACTION_PIP -> controller.onEnterPip()
                ACTION_DISMISS -> {
                    controller.hide()
                    controller.onDismiss()
                }
            }
        }

        private fun canPostNotifications(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_MEDIA_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_MEDIA_ID,
                    "Media Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Controls active audio or video playing inside Browson tabs"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }
}
