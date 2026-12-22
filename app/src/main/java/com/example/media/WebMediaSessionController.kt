package com.example.media

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.lang.ref.WeakReference

class WebMediaSessionController(
    context: Context,
    private val onTogglePlayPause: () -> Unit,
    private val onDismiss: () -> Unit,
    private val onPrevious: () -> Unit = {},
    private val onNext: () -> Unit = {},
    private val onPlayExplicit: () -> Unit = onTogglePlayPause,
    private val onPauseExplicit: () -> Unit = onTogglePlayPause
) {
    private val appContext = context.applicationContext
    private var mediaSession: MediaSession? = null
    private var isCurrentlyShowing: Boolean = false
    private var lastTitle: String = ""
    private var lastSubtitle: String = ""
    private var lastPosterBitmap: Bitmap? = null
    private var lastSiteIconBitmap: Bitmap? = null
    private var lastArtworkSourceRef: WeakReference<Bitmap>? = null
    private var lastScaledArtwork: Bitmap? = null
    private var lastIsYouTube: Boolean = false
    private var isPausedState: Boolean = false
    private var lastPositionMs: Long = 0L
    private var lastDurationMs: Long = 0L
    private var lastProgressPermille: Int = -1
    @Volatile
    private var isReleased: Boolean = false

    init {
        activeControllerRef = WeakReference(this)
    }

    fun updatePlayback(
        isPlayingWebVideo: Boolean,
        title: String,
        subtitle: String,
        posterBitmap: Bitmap? = null,
        siteIconBitmap: Bitmap? = null,
        isYouTube: Boolean = false,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        if (isReleased) return
        if (!isPlayingWebVideo) {
            hide()
            return
        }
        val cleanSubtitle = subtitle.trim().ifBlank { "Browson" }
        val cleanTitle = title.trim().ifBlank { cleanSubtitle }
        val nextPoster = posterBitmap?.takeIf { !it.isRecycled }
        val nextSiteIcon = siteIconBitmap?.takeIf { !it.isRecycled }
        val isSameTrack = cleanTitle == lastTitle && cleanSubtitle == lastSubtitle && isYouTube == lastIsYouTube
        val resolvedDurationMs = if (durationMs > 0L) durationMs else if (isSameTrack) lastDurationMs else 0L
        val resolvedPositionMs = if (durationMs > 0L || positionMs > 0L) {
            positionMs.coerceAtLeast(0L)
        } else if (isSameTrack) {
            lastPositionMs
        } else {
            0L
        }
        val nextPermille = computeProgressPermille(resolvedPositionMs, resolvedDurationMs)
        val artworkUnchanged = nextPoster === lastPosterBitmap && nextSiteIcon === lastSiteIconBitmap
        val progressUnchanged = nextPermille == lastProgressPermille && resolvedDurationMs == lastDurationMs
        if (isCurrentlyShowing && !isPausedState && isSameTrack && artworkUnchanged && progressUnchanged) {
            return
        }
        isPausedState = false
        lastPosterBitmap = nextPoster
        lastSiteIconBitmap = nextSiteIcon
        lastIsYouTube = isYouTube
        lastPositionMs = resolvedPositionMs
        lastDurationMs = resolvedDurationMs
        lastProgressPermille = nextPermille
        val resolvedArtwork = lastPosterBitmap ?: lastSiteIconBitmap
        ensureSession()
        updateSessionMetadataAndState(
            title = cleanTitle,
            subtitle = cleanSubtitle,
            isPlaying = true,
            artworkBitmap = resolvedArtwork,
            positionMs = resolvedPositionMs,
            durationMs = resolvedDurationMs
        )
        postNotification(
            title = cleanTitle,
            subtitle = cleanSubtitle,
            isPlaying = true,
            posterBitmap = lastPosterBitmap,
            siteIconBitmap = lastSiteIconBitmap,
            isYouTube = isYouTube,
            progressPermille = nextPermille
        )
        lastTitle = cleanTitle
        lastSubtitle = cleanSubtitle
        isCurrentlyShowing = true
    }

    fun updateProgress(positionMs: Long, durationMs: Long) {
        if (isReleased || !isCurrentlyShowing || isPausedState) return
        val safePos = positionMs.coerceAtLeast(0L)
        val safeDur = durationMs.coerceAtLeast(0L)
        val nextPermille = computeProgressPermille(safePos, safeDur)
        if (nextPermille == lastProgressPermille && safeDur == lastDurationMs) return
        val durationChanged = safeDur != lastDurationMs
        lastPositionMs = safePos
        lastDurationMs = safeDur
        lastProgressPermille = nextPermille
        val resolvedArtwork = lastPosterBitmap?.takeIf { !it.isRecycled }
            ?: lastSiteIconBitmap?.takeIf { !it.isRecycled }
        val resolvedSubtitle = lastSubtitle.ifBlank { "Browson" }
        val resolvedTitle = lastTitle.ifBlank { resolvedSubtitle }
        if (durationChanged) {
            updateSessionMetadataAndState(
                title = resolvedTitle,
                subtitle = resolvedSubtitle,
                isPlaying = true,
                artworkBitmap = resolvedArtwork,
                positionMs = safePos,
                durationMs = safeDur
            )
        } else {
            updateSessionPlaybackPosition(isPlaying = true, positionMs = safePos, durationMs = safeDur)
        }
        postNotification(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            isPlaying = true,
            posterBitmap = lastPosterBitmap?.takeIf { !it.isRecycled },
            siteIconBitmap = lastSiteIconBitmap?.takeIf { !it.isRecycled },
            isYouTube = lastIsYouTube,
            progressPermille = nextPermille
        )
    }

    fun setPausedDisplay() {
        if (isReleased || !isCurrentlyShowing) return
        isPausedState = true
        val resolvedArtwork = lastPosterBitmap?.takeIf { !it.isRecycled }
            ?: lastSiteIconBitmap?.takeIf { !it.isRecycled }
        val resolvedSubtitle = lastSubtitle.ifBlank { "Paused in Browson" }
        val resolvedTitle = lastTitle.ifBlank { resolvedSubtitle }
        updateSessionMetadataAndState(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            isPlaying = false,
            artworkBitmap = resolvedArtwork,
            positionMs = lastPositionMs,
            durationMs = lastDurationMs
        )
        postNotification(
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            isPlaying = false,
            posterBitmap = lastPosterBitmap?.takeIf { !it.isRecycled },
            siteIconBitmap = lastSiteIconBitmap?.takeIf { !it.isRecycled },
            isYouTube = lastIsYouTube,
            progressPermille = lastProgressPermille.coerceAtLeast(0)
        )
    }

    fun hide() {
        MediaPlaybackForegroundService.stop(appContext, clearNotificationState = true)
        runCatching { NotificationManagerCompat.from(appContext).cancel(NOTIFICATION_ID) }
        isCurrentlyShowing = false
        lastPositionMs = 0L
        lastDurationMs = 0L
        lastProgressPermille = -1
        mediaSession?.isActive = false
    }

    fun release() {
        isReleased = true
        hide()
        lastPosterBitmap = null
        lastSiteIconBitmap = null
        lastArtworkSourceRef = null
        lastScaledArtwork = null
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
                        onPlayExplicit()
                    }

                    override fun onPause() {
                        onPauseExplicit()
                    }

                    override fun onStop() {
                        hide()
                        onDismiss()
                    }

                    override fun onSkipToPrevious() {
                        onPrevious()
                    }

                    override fun onSkipToNext() {
                        onNext()
                    }
                })
                isActive = true
            }
        }.getOrNull()
        mediaSession = session
    }

    private fun computeProgressPermille(positionMs: Long, durationMs: Long): Int {
        if (durationMs <= 0L) return 0
        return ((positionMs.coerceIn(0L, durationMs).toDouble() / durationMs.toDouble()) * PROGRESS_MAX)
            .toInt()
            .coerceIn(0, PROGRESS_MAX)
    }

    private fun updateSessionMetadataAndState(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        artworkBitmap: Bitmap? = null,
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        val session = mediaSession ?: return
        runCatching {
            val metadataBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, subtitle)
            if (durationMs > 0L) {
                metadataBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
            }
            if (artworkBitmap != null && !artworkBitmap.isRecycled) {
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artworkBitmap)
                metadataBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artworkBitmap)
            }
            session.setMetadata(metadataBuilder.build())
            updateSessionPlaybackPosition(isPlaying, positionMs, durationMs)
        }
    }

    private fun updateSessionPlaybackPosition(
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    ) {
        val session = mediaSession ?: return
        runCatching {
            val statePosition = if (durationMs > 0L) {
                positionMs.coerceIn(0L, durationMs)
            } else {
                PlaybackState.PLAYBACK_POSITION_UNKNOWN
            }
            val state = PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackState.ACTION_SKIP_TO_NEXT or
                        PlaybackState.ACTION_STOP
                )
                .setState(
                    if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    statePosition,
                    if (isPlaying) 1f else 0f
                )
                .build()
            session.setPlaybackState(state)
        }
    }

    @SuppressLint("MissingPermission", "NotificationPermission")
    private fun postNotification(
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        posterBitmap: Bitmap? = null,
        siteIconBitmap: Bitmap? = null,
        isYouTube: Boolean = false,
        progressPermille: Int = 0
    ) {
        val hasNotifPerm = canPostNotifications(appContext)
        ensureChannel(appContext)

        val openIntent = PendingIntent.getActivity(
            appContext,
            REQ_OPEN,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevIntent = buildActionPendingIntent(ACTION_PREVIOUS, REQ_PREV)
        val toggleIntent = buildActionPendingIntent(ACTION_TOGGLE_PLAY, REQ_TOGGLE)
        val nextIntent = buildActionPendingIntent(ACTION_NEXT, REQ_NEXT)
        val dismissIntent = buildActionPendingIntent(ACTION_DISMISS, REQ_DISMISS)

        val resolvedArtwork = scaleBitmapForRemoteViews(
            posterBitmap?.takeIf { !it.isRecycled } ?: siteIconBitmap?.takeIf { !it.isRecycled }
        )
        val safeProgress = progressPermille.coerceIn(0, PROGRESS_MAX)

        val remoteViews = RemoteViews(appContext.packageName, R.layout.notification_media_player).apply {
            setTextViewText(R.id.media_notif_title, title)
            setViewVisibility(
                R.id.media_notif_youtube_logo,
                if (isYouTube) View.VISIBLE else View.GONE
            )
            if (resolvedArtwork != null) {
                setImageViewBitmap(R.id.media_notif_poster, resolvedArtwork)
            } else {
                setImageViewResource(
                    R.id.media_notif_poster,
                    if (isYouTube) R.drawable.ic_youtube_logo else R.drawable.ic_web_media_logo
                )
            }
            setImageViewResource(
                R.id.media_notif_play_pause,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
            setProgressBar(R.id.media_notif_progress, PROGRESS_MAX, safeProgress, false)
            setOnClickPendingIntent(R.id.media_notif_poster, openIntent)
            setOnClickPendingIntent(R.id.media_notif_youtube_logo, openIntent)
            setOnClickPendingIntent(R.id.media_notif_title, openIntent)
            setOnClickPendingIntent(R.id.media_notif_prev, prevIntent)
            setOnClickPendingIntent(R.id.media_notif_play_pause, toggleIntent)
            setOnClickPendingIntent(R.id.media_notif_next, nextIntent)
            setOnClickPendingIntent(R.id.media_notif_close, dismissIntent)
        }

        val builder = NotificationCompat.Builder(appContext, CHANNEL_MEDIA_ID)
            .setSmallIcon(
                if (isYouTube) R.drawable.ic_youtube_small_icon else android.R.drawable.ic_media_play
            )
            .setContentTitle(title)
            .setContentText(subtitle)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setContentIntent(openIntent)
            .setCustomContentView(remoteViews)
            .setCustomBigContentView(remoteViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
        val builtNotification = builder.build()

        if (isPlaying) {
            MediaPlaybackForegroundService.startOrUpdate(
                context = appContext,
                notification = builtNotification,
                title = title,
                subtitle = subtitle,
                isPlaying = true,
                isYouTube = isYouTube,
                postNotificationUpdate = hasNotifPerm
            )
        } else {
            MediaPlaybackForegroundService.stop(appContext, clearNotificationState = false)
            if (hasNotifPerm) {
                runCatching {
                    NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, builtNotification)
                }
            }
        }
    }

    private fun scaleBitmapForRemoteViews(source: Bitmap?, maxDimPx: Int = 256): Bitmap? {
        if (source == null || source.isRecycled) {
            lastArtworkSourceRef = null
            lastScaledArtwork = null
            return null
        }
        val cachedScaled = lastScaledArtwork
        if (lastArtworkSourceRef?.get() === source && cachedScaled != null && !cachedScaled.isRecycled) {
            return cachedScaled
        }
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val result = if (w <= maxDimPx && h <= maxDimPx) {
            source
        } else {
            val scale = maxDimPx.toFloat() / maxOf(w, h).toFloat()
            val dstW = (w * scale).toInt().coerceAtLeast(1)
            val dstH = (h * scale).toInt().coerceAtLeast(1)
            runCatching { Bitmap.createScaledBitmap(source, dstW, dstH, true) }.getOrNull()
        }
        if (result != null) {
            lastArtworkSourceRef = WeakReference(source)
            lastScaledArtwork = result
        }
        return result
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
        const val ACTION_PREVIOUS = "com.example.MEDIA_ACTION_PREVIOUS"
        const val ACTION_TOGGLE_PLAY = "com.example.MEDIA_ACTION_TOGGLE_PLAY"
        const val ACTION_NEXT = "com.example.MEDIA_ACTION_NEXT"
        const val ACTION_DISMISS = "com.example.MEDIA_ACTION_DISMISS"
        const val NOTIFICATION_ID = 42081
        const val PROGRESS_MAX = 1000
        private const val REQ_OPEN = 4201
        private const val REQ_TOGGLE = 4202
        private const val REQ_PREV = 4203
        private const val REQ_DISMISS = 4204
        private const val REQ_NEXT = 4206

        internal fun buildFallbackForegroundNotification(
            context: Context,
            title: String,
            subtitle: String,
            isPlaying: Boolean,
            isYouTube: Boolean = false
        ): android.app.Notification {
            ensureChannel(context)
            return NotificationCompat.Builder(context, CHANNEL_MEDIA_ID)
                .setSmallIcon(
                    if (isYouTube) R.drawable.ic_youtube_small_icon else android.R.drawable.ic_media_play
                )
                .setContentTitle(title)
                .setContentText(subtitle)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .build()
        }

        @Volatile
        private var activeControllerRef: WeakReference<WebMediaSessionController>? = null

        fun dispatchBroadcastAction(action: String) {
            val controller = activeControllerRef?.get() ?: return
            when (action) {
                ACTION_PREVIOUS -> controller.onPrevious()
                ACTION_TOGGLE_PLAY -> controller.onTogglePlayPause()
                ACTION_NEXT -> controller.onNext()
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
