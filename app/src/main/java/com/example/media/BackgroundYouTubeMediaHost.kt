package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class TabMediaPlaybackState(
    val tabId: String,
    val url: String,
    val title: String,
    val isShorts: Boolean,
    val mediaTitle: String = "",
    val artist: String = "",
    val artworkUrl: String = "",
    val siteIconUrl: String = ""
)

/**
 * Application-scoped media playback host so YouTube background audio, its WebView session,
 * and the media notification + controls remain alive across tab switches and direct app close.
 */
object BackgroundYouTubeMediaHost {

    const val KEEP_ALIVE_HOST_TAG = "browson_keep_alive_host"

    val webViewPool: TabWebViewPool = TabWebViewPool()

    private val playingTabs = ConcurrentHashMap<String, TabMediaPlaybackState>()
    private val mediaProgressByTab = ConcurrentHashMap<String, Pair<Long, Long>>()
    private val posterCache = ConcurrentHashMap<String, Bitmap>()
    private val artworkUrlBitmapCache = ConcurrentHashMap<String, Bitmap>()
    private val inFlightArtworkUrls: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val failedArtworkUrls: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val imageScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val imageHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
    private val _keepAliveTabIds = MutableStateFlow<Set<String>>(emptySet())
    val keepAliveTabIds: StateFlow<Set<String>> = _keepAliveTabIds.asStateFlow()

    @Volatile
    private var lastControlledTabId: String? = null

    @Volatile
    private var currentForegroundActiveTabId: String? = null

    @Volatile
    private var currentIsViewingWeb: Boolean = false

    @Volatile
    private var currentForegroundVideoPlaying: Boolean = false

    @Volatile
    private var currentForegroundUrl: String = ""

    @Volatile
    private var currentForegroundTitle: String = ""

    @Volatile
    private var currentBackgroundMediaPlaybackEnabled: Boolean = true

    @Volatile
    private var allowedTabIdsSnapshot: Set<String> = emptySet()

    @Volatile
    private var mediaSessionController: WebMediaSessionController? = null

    @Volatile
    private var activeAppContext: Context? = null

    @Volatile
    private var lastNotificationSignature: String? = null

    @Volatile
    private var lastDisplayedTabId: String? = null

    interface HostEventListener {
        fun onHostMediaPlaybackChanged(
            tabId: String,
            playing: Boolean,
            pageUrl: String,
            pageTitle: String,
            isShorts: Boolean,
            mediaTitle: String = "",
            artist: String = "",
            artworkUrl: String = "",
            siteIconUrl: String = ""
        )

        fun onHostMediaDismissed()
    }

    @Volatile
    private var hostListenerRef: WeakReference<HostEventListener>? = null

    fun setHostListener(listener: HostEventListener?) {
        hostListenerRef = listener?.let { WeakReference(it) }
    }

    fun clearListenerIfMatches(listener: HostEventListener?) {
        if (listener != null && hostListenerRef?.get() === listener) {
            hostListenerRef = null
        }
    }

    fun hasActiveBackgroundPlayback(): Boolean =
        _keepAliveTabIds.value.isNotEmpty() ||
            (currentBackgroundMediaPlaybackEnabled && playingTabs.values.any {
                !it.isShorts &&
                    !SystemWebViewEngine.isYouTubeShortsUrl(it.url) &&
                    !SystemWebViewEngine.isYouTubeNonWatchPageUrl(it.url)
            })

    fun currentKeepAliveTabIds(): Set<String> = _keepAliveTabIds.value

    fun snapshotPlayingTabs(): Map<String, TabMediaPlaybackState> = playingTabs.toMap()

    fun cacheTabPoster(tabId: String, bitmap: Bitmap?) {
        if (tabId.isBlank() || bitmap == null || bitmap.isRecycled) return
        if (posterCache.size >= 12 && !posterCache.containsKey(tabId)) {
            val evictKey = posterCache.keys.firstOrNull { it !in playingTabs.keys }
            if (evictKey != null) posterCache.remove(evictKey)
        }
        posterCache[tabId] = bitmap
    }

    fun onSessionSiteIconUpdated(tabId: String, icon: Bitmap?) {
        if (tabId.isBlank() || icon == null || icon.isRecycled) return
        if (playingTabs.containsKey(tabId) ||
            (currentIsViewingWeb && currentForegroundVideoPlaying && currentForegroundActiveTabId == tabId) ||
            tabId in _keepAliveTabIds.value
        ) {
            recomputeHostKeepAliveAndNotification()
        }
    }

    fun removeTabState(tabId: String) {
        if (tabId.isBlank()) return
        playingTabs.remove(tabId)
        posterCache.remove(tabId)
        if (lastControlledTabId == tabId) {
            lastControlledTabId = null
        }
        recomputeHostKeepAliveAndNotification()
    }

    fun syncFromViewModel(
        appContext: Context?,
        activeTabId: String?,
        isViewingWeb: Boolean,
        isPlayingWebVideo: Boolean,
        currentUrl: String,
        webPageTitle: String,
        backgroundMediaPlaybackEnabled: Boolean,
        eligibleBackgroundTabIds: Set<String>,
        playingMediaByTab: Map<String, TabMediaPlaybackState>,
        tabPreviews: Map<String, Bitmap>
    ) {
        appContext?.applicationContext?.let { activeAppContext = it }
        currentForegroundActiveTabId = activeTabId
        currentIsViewingWeb = isViewingWeb
        currentForegroundVideoPlaying = isPlayingWebVideo
        currentForegroundUrl = currentUrl
        currentForegroundTitle = webPageTitle
        currentBackgroundMediaPlaybackEnabled = backgroundMediaPlaybackEnabled
        allowedTabIdsSnapshot = eligibleBackgroundTabIds

        val prevSnapshot = playingTabs.toMap()
        playingTabs.clear()
        playingMediaByTab.forEach { (id, state) ->
            val prev = prevSnapshot[id]
            val merged = if (prev != null && prev.url == state.url) {
                state.copy(
                    mediaTitle = state.mediaTitle.ifBlank { prev.mediaTitle },
                    artist = state.artist.ifBlank { prev.artist },
                    artworkUrl = state.artworkUrl.ifBlank { prev.artworkUrl },
                    siteIconUrl = state.siteIconUrl.ifBlank { prev.siteIconUrl }
                )
            } else {
                state
            }
            playingTabs[id] = merged
        }
        tabPreviews.forEach { (id, bmp) ->
            if (!bmp.isRecycled) {
                posterCache[id] = bmp
            }
        }
        posterCache.keys.retainAll(
            (playingTabs.keys + eligibleBackgroundTabIds + listOfNotNull(activeTabId)).toSet()
        )
        _keepAliveTabIds.value = eligibleBackgroundTabIds

        val activeHasOwnMedia = !activeTabId.isNullOrBlank() && isViewingWeb && (
            playingTabs.containsKey(activeTabId) ||
                webViewPool.peek(activeTabId)?.let { it.lastKnownMediaPlaying } ?: isPlayingWebVideo
            )
        if (activeHasOwnMedia) {
            lastControlledTabId = activeTabId
        } else {
            val preferredBg = eligibleBackgroundTabIds.firstOrNull { it == lastControlledTabId }
                ?: eligibleBackgroundTabIds.firstOrNull()
            if (preferredBg != null) {
                lastControlledTabId = preferredBg
            } else if (!isPlayingWebVideo && playingTabs.isEmpty()) {
                lastControlledTabId = null
            }
        }

        recomputeHostKeepAliveAndNotification()
    }

    fun onSessionMediaStateReported(
        context: Context?,
        tabId: String,
        playing: Boolean,
        pageUrl: String,
        pageTitle: String,
        isShortsHint: Boolean = false,
        mediaTitle: String = "",
        artist: String = "",
        artworkUrl: String = "",
        siteIconUrl: String = "",
        positionMs: Long = 0L,
        durationMs: Long = 0L
    ) {
        context?.applicationContext?.let { activeAppContext = it }
        if (tabId.isBlank()) return
        val resolvedShorts = isShortsHint || SystemWebViewEngine.isYouTubeShortsUrl(pageUrl)
        val effectivePlaying = playing && !SystemWebViewEngine.isYouTubeNonWatchPageUrl(pageUrl)
        if (effectivePlaying) {
            val prev = playingTabs[tabId]?.takeIf { it.url == pageUrl }
            playingTabs[tabId] = TabMediaPlaybackState(
                tabId = tabId,
                url = pageUrl,
                title = pageTitle,
                isShorts = resolvedShorts,
                mediaTitle = mediaTitle.ifBlank { prev?.mediaTitle.orEmpty() },
                artist = artist.ifBlank { prev?.artist.orEmpty() },
                artworkUrl = artworkUrl.ifBlank { prev?.artworkUrl.orEmpty() },
                siteIconUrl = siteIconUrl.ifBlank { prev?.siteIconUrl.orEmpty() }
            )
            if (durationMs > 0L) {
                mediaProgressByTab[tabId] = positionMs.coerceAtLeast(0L) to durationMs
            } else if (prev == null) {
                mediaProgressByTab.remove(tabId)
            }
            lastControlledTabId = tabId
        } else {
            playingTabs.remove(tabId)
            mediaProgressByTab.remove(tabId)
            if (lastControlledTabId == tabId) {
                lastControlledTabId = null
            }
        }

        val listener = hostListenerRef?.get()
        if (listener != null) {
            listener.onHostMediaPlaybackChanged(
                tabId = tabId,
                playing = effectivePlaying,
                pageUrl = pageUrl,
                pageTitle = pageTitle,
                isShorts = resolvedShorts,
                mediaTitle = mediaTitle,
                artist = artist,
                artworkUrl = artworkUrl,
                siteIconUrl = siteIconUrl
            )
        } else {
            // Activity/ViewModel detached (direct close): enforce rules directly on the pool.
            if (effectivePlaying && resolvedShorts) {
                webViewPool.pauseSessionMedia(tabId)
                playingTabs.remove(tabId)
            }
            recomputeDetachedKeepAlive()
            recomputeHostKeepAliveAndNotification()
        }
    }

    fun onSessionMediaProgress(
        tabId: String,
        positionMs: Long,
        durationMs: Long
    ) {
        if (tabId.isBlank() || durationMs < 0L || positionMs < 0L) return
        if (durationMs > 0L) {
            mediaProgressByTab[tabId] = positionMs to durationMs
        }
        val activeDisplayId = lastDisplayedTabId
        if (tabId == activeDisplayId) {
            runCatching {
                mediaSessionController?.updateProgress(positionMs, durationMs)
            }
        }
    }

    fun detachActivityAndRetainBackgroundAudio(
        context: Context,
        keepAliveIds: Set<String>
    ) {
        val appCtx = context.applicationContext ?: context
        activeAppContext = appCtx
        if (keepAliveIds.isNotEmpty()) {
            currentBackgroundMediaPlaybackEnabled = true
        }
        _keepAliveTabIds.value = keepAliveIds
        allowedTabIdsSnapshot = keepAliveIds
        webViewPool.detachActivityAndRetainBackgroundAudio(appCtx, keepAliveIds)
        recomputeHostKeepAliveAndNotification()
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        val activeIds = playingTabs.keys.toSet()
        posterCache.keys.retainAll(activeIds)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            artworkUrlBitmapCache.clear()
            failedArtworkUrls.clear()
            if (activeIds.isEmpty()) {
                posterCache.clear()
            }
        }
    }

    fun shutdownEverything(context: Context?) {
        val appCtx = context?.applicationContext ?: activeAppContext
        playingTabs.clear()
        posterCache.clear()
        artworkUrlBitmapCache.clear()
        inFlightArtworkUrls.clear()
        failedArtworkUrls.clear()
        _keepAliveTabIds.value = emptySet()
        allowedTabIdsSnapshot = emptySet()
        lastControlledTabId = null
        lastNotificationSignature = null
        currentForegroundVideoPlaying = false
        mediaSessionController?.release()
        mediaSessionController = null
        webViewPool.destroyAll()
        if (appCtx != null) {
            MediaPlaybackForegroundService.stop(appCtx, clearNotificationState = true)
        }
    }

    private fun recomputeDetachedKeepAlive() {
        val filtered = if (!currentBackgroundMediaPlaybackEnabled) {
            emptySet()
        } else {
            playingTabs.entries
                .filter { (id, media) ->
                    id in allowedTabIdsSnapshot &&
                        !media.isShorts &&
                        !SystemWebViewEngine.isYouTubeShortsUrl(media.url) &&
                        !SystemWebViewEngine.isYouTubeNonWatchPageUrl(media.url)
                }
                .map { it.key }
                .toSet()
        }
        _keepAliveTabIds.value = filtered
        val appCtx = activeAppContext
        if (filtered.isEmpty() && appCtx != null) {
            webViewPool.detachActivityAndRetainBackgroundAudio(appCtx, emptySet())
        }
    }

    private fun ensureController(appContext: Context): WebMediaSessionController {
        mediaSessionController?.let { return it }
        return synchronized(this) {
            mediaSessionController ?: WebMediaSessionController(
                context = appContext,
                onTogglePlayPause = { dispatchTogglePlayPause() },
                onDismiss = { dispatchDismiss() },
                onPrevious = { dispatchPrevious() },
                onNext = { dispatchNext() },
                onPlayExplicit = { dispatchPlay() },
                onPauseExplicit = { dispatchPause() }
            ).also { mediaSessionController = it }
        }
    }

    private fun resolveControlTargetTabId(): String? {
        val fgTab = currentForegroundActiveTabId
        val fgHasOwnMedia = !fgTab.isNullOrBlank() && (
            playingTabs.containsKey(fgTab) ||
                (webViewPool.peek(fgTab)?.lastKnownMediaPlaying ?: currentForegroundVideoPlaying)
            )
        if (currentIsViewingWeb && fgHasOwnMedia) {
            return fgTab
        }
        val controlled = lastControlledTabId
        if (!controlled.isNullOrBlank() && (controlled in _keepAliveTabIds.value || playingTabs.containsKey(controlled))) {
            return controlled
        }
        return _keepAliveTabIds.value.firstOrNull() ?: playingTabs.keys.firstOrNull()
    }

    fun dispatchTogglePlayPause(): Boolean {
        val targetId = resolveControlTargetTabId() ?: return false
        return webViewPool.evaluateJavascriptOnTab(
            targetId,
            SystemWebViewEngine.buildTogglePlayPauseMediaJs()
        )
    }

    fun dispatchPlay(): Boolean {
        val targetId = resolveControlTargetTabId() ?: return false
        return webViewPool.evaluateJavascriptOnTab(
            targetId,
            SystemWebViewEngine.buildPlayMediaJs()
        )
    }

    fun dispatchPause(): Boolean {
        val targetId = resolveControlTargetTabId() ?: return false
        return webViewPool.evaluateJavascriptOnTab(
            targetId,
            SystemWebViewEngine.buildForcePauseMediaJs()
        )
    }

    fun dispatchPrevious(): Boolean {
        val targetId = resolveControlTargetTabId() ?: return false
        return webViewPool.evaluateJavascriptOnTab(
            targetId,
            SystemWebViewEngine.buildPreviousMediaJs()
        )
    }

    fun dispatchNext(): Boolean {
        val targetId = resolveControlTargetTabId() ?: return false
        return webViewPool.evaluateJavascriptOnTab(
            targetId,
            SystemWebViewEngine.buildNextMediaJs()
        )
    }

    fun dispatchDismiss() {
        val idsToPause = (playingTabs.keys + _keepAliveTabIds.value + listOfNotNull(currentForegroundActiveTabId)).toSet()
        idsToPause.forEach { tabId ->
            webViewPool.pauseSessionMedia(tabId)
        }
        playingTabs.clear()
        mediaProgressByTab.clear()
        _keepAliveTabIds.value = emptySet()
        lastControlledTabId = null
        lastDisplayedTabId = null
        currentForegroundVideoPlaying = false
        lastNotificationSignature = null
        mediaSessionController?.hide()
        hostListenerRef?.get()?.onHostMediaDismissed()
    }

    private fun recomputeHostKeepAliveAndNotification() {
        val appCtx = activeAppContext ?: return
        val fgActiveTab = currentForegroundActiveTabId
        val fgSession = fgActiveTab?.let { webViewPool.peek(it) }
        val fgHasOwnMedia = !fgActiveTab.isNullOrBlank() && (
            playingTabs.containsKey(fgActiveTab) ||
                (fgSession?.lastKnownMediaPlaying ?: currentForegroundVideoPlaying)
            )
        val fgPlaying = currentIsViewingWeb && fgHasOwnMedia

        val displayMedia: TabMediaPlaybackState? = when {
            fgPlaying -> {
                val activeId = fgActiveTab!!
                playingTabs[activeId] ?: TabMediaPlaybackState(
                    tabId = activeId,
                    url = currentForegroundUrl,
                    title = currentForegroundTitle,
                    isShorts = SystemWebViewEngine.isYouTubeShortsUrl(currentForegroundUrl)
                )
            }
            _keepAliveTabIds.value.isNotEmpty() -> {
                val bgId = _keepAliveTabIds.value.firstOrNull { it == lastControlledTabId }
                    ?: _keepAliveTabIds.value.firstOrNull()
                bgId?.let { id ->
                    playingTabs[id] ?: webViewPool.peek(id)?.let { s ->
                        TabMediaPlaybackState(
                            tabId = id,
                            url = s.currentDisplayUrl.ifBlank { s.loadedUrl },
                            title = s.pageTitle,
                            isShorts = false
                        )
                    }
                }
            }
            else -> null
        }

        if (displayMedia != null) {
            val session = webViewPool.peek(displayMedia.tabId)
            val resolvedUrl = displayMedia.url.ifBlank {
                session?.currentDisplayUrl?.ifBlank { session.loadedUrl }.orEmpty()
            }
            val cleanDomain = SystemWebViewEngine.extractCleanDomain(resolvedUrl)
            val resolvedTitle = SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = displayMedia.mediaTitle,
                pageTitle = displayMedia.title.ifBlank { session?.pageTitle },
                pageUrl = resolvedUrl
            )
            val resolvedSubtitle = displayMedia.artist.trim()
                .ifBlank { cleanDomain }
                .ifBlank { "Playing in Browson" }
            val isYouTube = SystemWebViewEngine.isYouTubeUrl(resolvedUrl)

            val posterUrl = displayMedia.artworkUrl.trim().ifBlank {
                SystemWebViewEngine.extractYouTubeVideoThumbnailUrl(resolvedUrl).orEmpty()
            }
            val fallbackSiteIconUrl = displayMedia.siteIconUrl.trim().ifBlank {
                if (resolvedUrl.startsWith("http://", ignoreCase = true) ||
                    resolvedUrl.startsWith("https://", ignoreCase = true)
                ) {
                    "https://www.google.com/s2/favicons?sz=128&domain_url=${Uri.encode(resolvedUrl)}"
                } else {
                    ""
                }
            }

            val posterBitmap = posterUrl.takeIf { it.isNotBlank() }
                ?.let { artworkUrlBitmapCache[it] }
                ?.takeIf { !it.isRecycled }
            val siteIconBitmap = session?.siteIconBitmap?.takeIf { !it.isRecycled }
                ?: fallbackSiteIconUrl.takeIf { it.isNotBlank() }
                    ?.let { artworkUrlBitmapCache[it] }
                    ?.takeIf { !it.isRecycled }

            if (posterBitmap == null && posterUrl.isNotBlank()) {
                fetchArtworkBitmapAsync(posterUrl)
            }
            if (posterBitmap == null && siteIconBitmap == null && fallbackSiteIconUrl.isNotBlank()) {
                fetchArtworkBitmapAsync(fallbackSiteIconUrl)
            }

            lastDisplayedTabId = displayMedia.tabId
            val progressPair = mediaProgressByTab[displayMedia.tabId]
            val signature = "${displayMedia.tabId}|$resolvedTitle|$resolvedSubtitle|$isYouTube|${posterBitmap?.hashCode() ?: 0}|${siteIconBitmap?.hashCode() ?: 0}"
            if (signature != lastNotificationSignature) {
                lastNotificationSignature = signature
                runCatching {
                    ensureController(appCtx).updatePlayback(
                        isPlayingWebVideo = true,
                        title = resolvedTitle,
                        subtitle = resolvedSubtitle,
                        posterBitmap = posterBitmap,
                        siteIconBitmap = siteIconBitmap,
                        isYouTube = isYouTube,
                        positionMs = progressPair?.first ?: 0L,
                        durationMs = progressPair?.second ?: 0L
                    )
                }
            }
        } else {
            lastDisplayedTabId = null
            if (lastNotificationSignature != null) {
                lastNotificationSignature = null
                runCatching {
                    mediaSessionController?.hide()
                }
            }
            if (!currentForegroundVideoPlaying) {
                MediaPlaybackForegroundService.stop(appCtx, clearNotificationState = true)
            }
        }
    }

    private fun fetchArtworkBitmapAsync(url: String) {
        if (url.isBlank()) return
        if (artworkUrlBitmapCache[url]?.takeIf { !it.isRecycled } != null) return
        if (url in failedArtworkUrls || !inFlightArtworkUrls.add(url)) return
        imageScope.launch {
            val loaded = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120.0.0.0 Mobile Safari/537.36")
                    .build()
                imageHttpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body?.bytes() ?: return@use null
                    if (bytes.isEmpty() || bytes.size > 4 * 1024 * 1024) return@use null
                    decodeScaledNotificationBitmap(bytes)
                }
            }.getOrNull()
            inFlightArtworkUrls.remove(url)
            if (loaded != null && !loaded.isRecycled) {
                if (artworkUrlBitmapCache.size >= 16) {
                    artworkUrlBitmapCache.keys.firstOrNull()?.let { artworkUrlBitmapCache.remove(it) }
                }
                artworkUrlBitmapCache[url] = loaded
                Handler(Looper.getMainLooper()).post {
                    recomputeHostKeepAliveAndNotification()
                }
            } else {
                failedArtworkUrls.add(url)
                if (failedArtworkUrls.size > 64) {
                    failedArtworkUrls.clear()
                }
            }
        }
    }

    private fun decodeScaledNotificationBitmap(bytes: ByteArray, maxDimPx: Int = 384): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return null
        var sampleSize = 1
        while ((w / sampleSize) > maxDimPx * 2 || (h / sampleSize) > maxDimPx * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
