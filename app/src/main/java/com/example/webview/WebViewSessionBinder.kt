package com.example.webview

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.blocker.AdultContentBlocker
import com.example.blocker.BlockDecision
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.ElementZapper
import com.example.blocker.FilterListParser
import com.example.blocker.YouTubeAdBlocker
import com.example.data.SiteSettingsStore
import com.example.downloads.BrowserDownloadManager
import com.example.model.ExternalAppLinkMode
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.extractDomain
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.abs

object WebViewSessionBinder {
    private val DEFAULT_VIDEO_POSTER_BITMAP: Bitmap
        get() = WebViewBinderHelpers.DEFAULT_VIDEO_POSTER_BITMAP

    internal const val VIDEO_PLAYBACK_OBSERVER_JS = WebViewBinderHelpers.VIDEO_PLAYBACK_OBSERVER_JS
    private const val MAX_BRIDGE_PAYLOAD_BYTES = 8 * 1024 * 1024
    private val blobTransferExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "browson-blob-io").apply { isDaemon = true }
    }

    fun isBlankOrAboutBlank(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        return trimmed.isEmpty() || trimmed.equals("about:blank", ignoreCase = true)
    }

    private fun isInternalErrorUrl(url: String?): Boolean =
        WebViewBinderHelpers.isInternalErrorUrl(url)

    private fun formatSslErrorDescription(error: SslError?): String =
        WebViewBinderHelpers.formatSslErrorDescription(error)

    private fun resolvePopupDisplayDomain(urlOrHost: String?, fallbackHost: String? = null): String =
        WebViewBinderHelpers.resolvePopupDisplayDomain(urlOrHost, fallbackHost)

    internal fun hasSpaRouteOrEpisodeChanged(previousUrl: String?, currentUrl: String?): Boolean =
        PageMediaSniffer.hasRouteOrEpisodeChanged(previousUrl, currentUrl)

    fun bindSession(
        session: TabWebViewSession,
        tabKey: String,
        pool: TabWebViewPool,
        fallbackContext: Context
    ) {
        if (session.isDestroyed || session.isClientBound) return
        session.isClientBound = true
        val appContext = fallbackContext.applicationContext ?: fallbackContext
        val blobTransferStore = BlobTransferStore(appContext.cacheDir)

        fun bridge(): TabWebViewHostBridge? = if (session.isDestroyed) null else session.hostBridge
        fun cfg(): TabWebViewHostConfig? = bridge()?.config
        fun persistent(): TabWebViewPersistentCallbacks? = bridge()?.persistent
        fun ui(): TabWebViewUiCallbacks? = bridge()?.ui
        fun activeCtx(): Context = ui()?.currentContext() ?: session.contextWrapper ?: appContext
        fun isCurrentTab(): Boolean = cfg()?.let { it.activeTabId.ifBlank { "default-single-tab" } == tabKey } == true

        fun dispatchCompletedBlobTransfer(completed: CompletedBlobTransfer) {
            session.webView.post {
                if (session.isDestroyed) {
                    BlobDownloadHelper.safeDeleteTempFile(appContext.cacheDir, completed.tempFile.absolutePath)
                    return@post
                }
                val p = persistent()
                if (p != null) {
                    val handled = p.onEnqueueLocalFileDownload(
                        tempFilePath = completed.tempFile.absolutePath,
                        fileName = completed.fileName,
                        mimeType = completed.mimeType,
                        sourceUrl = completed.sourceUrl,
                        fileSizeBytes = completed.sizeBytes
                    )
                    if (!handled) {
                        val fallbackUrl = completed.sourceUrl.ifBlank { session.pageUrlRef.get().orEmpty() }
                        val ext = BrowserDownloadManager.extractDownloadExtension(completed.fileName).ifBlank { "bin" }
                        p.onDownloadStarted(completed.fileName, fallbackUrl, completed.sizeBytes, ext)
                        ui()?.onNotifyDownloadFallback("Downloading ${completed.fileName}")
                        BlobDownloadHelper.safeDeleteTempFile(appContext.cacheDir, completed.tempFile.absolutePath)
                    }
                } else {
                    BlobDownloadHelper.safeDeleteTempFile(appContext.cacheDir, completed.tempFile.absolutePath)
                }
            }
        }

        fun isMediaGrabberBlacklisted(targetUrl: String?, config: TabWebViewHostConfig?): Boolean =
            PageMediaSniffer.matchesSiteDomain(targetUrl, config?.mediaGrabberBlacklist.orEmpty())

        fun isMediaGrabberWishlisted(targetUrl: String?, config: TabWebViewHostConfig?): Boolean =
            !isMediaGrabberBlacklisted(targetUrl, config) &&
                PageMediaSniffer.matchesSiteDomain(targetUrl, config?.mediaGrabberWishlist.orEmpty())

        fun applyCustomHiddenCssNow(wv: WebView?, targetUrl: String?, forceWhenEmpty: Boolean = false) {
            if (wv == null || session.isDestroyed) return
            val selectors = SiteSettingsStore.getRule(targetUrl)?.hiddenSelectors.orEmpty()
            if (selectors.isEmpty() && !forceWhenEmpty) return
            runCatching {
                wv.evaluateJavascript(ElementZapper.buildApplyCustomHideCssJs(selectors), null)
            }
        }

        fun resolvePreferredColorScheme(config: TabWebViewHostConfig?): String? =
            SystemWebViewEngine.resolvePreferredColorScheme(
                override = config?.webpageThemeOverride ?: com.example.model.WebpageThemeOverride.AUTO,
                forceDarkWeb = config?.forceDarkWeb == true,
                browserIsDark = config?.browserIsDark
            )

        fun resolveDesiredCssTheme(config: TabWebViewHostConfig?): ResolvedWebpageTheme =
            SystemWebViewEngine.resolveWebpageTheme(
                override = config?.webpageThemeOverride ?: com.example.model.WebpageThemeOverride.AUTO,
                forceDarkWeb = config?.forceDarkWeb == true,
                browserIsDark = config?.browserIsDark
            )

        fun extractAndApplySiteThemeColor(wv: WebView?, allowOverwriteOnScroll: Boolean = true) {
            val config = cfg()
            if (config?.siteThemeColorBarEnabled != true || wv == null || session.isDestroyed) {
                session.siteThemeColorArgb = null
                session.pageBackgroundColorArgb = null
                if (isCurrentTab()) {
                    ui()?.onSiteThemeColorExtractedUi(null, null)
                }
                return
            }
            val scrollYAtCall = runCatching { wv.scrollY }.getOrDefault(0)
            if (!allowOverwriteOnScroll && scrollYAtCall > 16 && session.siteThemeColorArgb != null) {
                return
            }
            val expectedNavGen = session.navigationGeneration.get()
            runCatching {
                wv.evaluateJavascript(SiteThemeColorExtractor.buildExtractPageColorsJs()) { rawColors ->
                    if (session.isDestroyed || session.navigationGeneration.get() != expectedNavGen) {
                        return@evaluateJavascript
                    }
                    val (parsedSite, parsedPageBg) = SiteThemeColorExtractor.parseExtractedPageColors(rawColors)
                    val isScrolled = scrollYAtCall > 8 || runCatching { wv.scrollY }.getOrDefault(0) > 8
                    val prevSite = session.siteThemeColorArgb
                    val prevPageBg = session.pageBackgroundColorArgb
                    val nextSite = if (parsedSite == null && prevSite != null && isScrolled) prevSite else parsedSite
                    val nextPageBg = if (parsedPageBg == null && prevPageBg != null && isScrolled) prevPageBg else parsedPageBg
                    session.siteThemeColorArgb = nextSite
                    session.pageBackgroundColorArgb = nextPageBg
                    if (isCurrentTab() && (nextSite != prevSite || nextPageBg != prevPageBg)) {
                        ui()?.onSiteThemeColorExtractedUi(nextSite, nextPageBg)
                    }
                }
            }
        }

        fun scanAndApplyWebpageTheme(wv: WebView?, applyCss: Boolean = true) {
            if (wv == null || session.isDestroyed) return
            val config = cfg()
            val resolvedTheme = resolveDesiredCssTheme(config)
            val shouldApplyCss = applyCss && (resolvedTheme.cssMode != WebpageCssThemeMode.NONE || session.hasInjectedThemeCss)
            runCatching {
                wv.evaluateJavascript(SystemWebViewEngine.buildScanWebpageThemeJs()) { rawTheme ->
                    if (session.isDestroyed) return@evaluateJavascript
                    val isNativeDark = SystemWebViewEngine.parseScannedWebpageIsDark(rawTheme)
                    persistent()?.onWebpageNativeThemeDetected(tabKey, isNativeDark)
                }
                if (shouldApplyCss) {
                    session.hasInjectedThemeCss = resolvedTheme.cssMode != WebpageCssThemeMode.NONE
                    wv.evaluateJavascript(
                        SystemWebViewEngine.buildWebpageThemeCssJs(
                            mode = resolvedTheme.cssMode,
                            skipDarkIfAlreadyDark = resolvedTheme.skipDarkIfAlreadyDark,
                            useInvertFallback = resolvedTheme.useInvertFallback
                        ),
                        null
                    )
                }
            }
        }

        fun mergeAndNotifyMediaItems(
            rawItems: List<SniffedMediaItem>,
            pageContextUrl: String,
            notifyIfWishlistFound: Boolean,
            manualTrigger: Boolean = false
        ) {
            val liveCfg = cfg() ?: return
            if (!liveCfg.mediaGrabberEnabled ||
                (!manualTrigger && !liveCfg.pageMediaSniffingEnabled) ||
                isMediaGrabberBlacklisted(pageContextUrl, liveCfg)
            ) {
                return
            }
            val filtered = rawItems.filter { item ->
                !isMediaGrabberBlacklisted(item.url, liveCfg) &&
                    !isMediaGrabberBlacklisted(item.refererUrl, liveCfg) &&
                    !PageMediaSniffer.isBlockedByContentBlocker(item.url, pageContextUrl) &&
                    when (item.kind) {
                        SniffedMediaKind.STREAM -> liveCfg.detectHlsStreamsEnabled
                        SniffedMediaKind.AUDIO -> liveCfg.detectAudioMediaEnabled
                        SniffedMediaKind.VIDEO -> true
                    }
            }
            if (filtered.isEmpty() || session.isDestroyed) return
            val merged = pool.sniffedMediaByTab.compute(tabKey) { _, existing ->
                PageMediaSniffer.mergeMediaLists(
                    existing.orEmpty(),
                    filtered,
                    minVisibleSizeBytes = PageMediaSniffer.minVisibleBytesForFilter(liveCfg.mediaFilterConfig)
                )
            }.orEmpty()
            val curTab = isCurrentTab()
            if (curTab) {
                session.webView.post {
                    if (!session.isDestroyed && isCurrentTab()) {
                        ui()?.onPageMediaSheetItemsUpdatedUi(merged)
                    }
                }
            }
            if (notifyIfWishlistFound &&
                merged.isNotEmpty() &&
                isMediaGrabberWishlisted(pageContextUrl, liveCfg) &&
                merged.any { !it.isMseBlob }
            ) {
                val normalizedPageKey = PageMediaSniffer.normalizeMediaPageKey(pageContextUrl)
                if (normalizedPageKey.isNotBlank() && session.lastAutoMediaScanUrl != normalizedPageKey) {
                    session.lastAutoMediaScanUrl = normalizedPageKey
                    if (curTab) {
                        session.webView.post {
                            if (!session.isDestroyed && isCurrentTab()) {
                                AppNotificationBus.show("Scan Media: ${merged.size} media detected")
                            }
                        }
                    }
                }
            }
        }

        fun runDomMediaScanForSession(
            wv: WebView?,
            pageTitleSnapshot: String,
            targetUrlSnapshot: String?,
            notifyIfWishlistFound: Boolean = false,
            manualTrigger: Boolean = false
        ) {
            if (wv == null || session.isDestroyed) return
            val config = cfg() ?: return
            if (!config.mediaGrabberEnabled ||
                (!manualTrigger && !config.pageMediaSniffingEnabled) ||
                isMediaGrabberBlacklisted(targetUrlSnapshot, config)
            ) {
                if (!config.mediaGrabberEnabled || isMediaGrabberBlacklisted(targetUrlSnapshot, config)) {
                    pool.sniffedMediaByTab.remove(tabKey)
                    if (isCurrentTab()) {
                        ui()?.onPageMediaSheetItemsUpdatedUi(emptyList())
                    }
                }
                return
            }
            runCatching {
                wv.evaluateJavascript(PageMediaSniffer.buildDomMediaExtractJs()) { rawJson ->
                    if (session.isDestroyed) return@evaluateJavascript
                    val liveCfg = cfg() ?: return@evaluateJavascript
                    if (!liveCfg.mediaGrabberEnabled ||
                        (!manualTrigger && !liveCfg.pageMediaSniffingEnabled) ||
                        isMediaGrabberBlacklisted(targetUrlSnapshot, liveCfg)
                    ) {
                        if (!liveCfg.mediaGrabberEnabled || isMediaGrabberBlacklisted(targetUrlSnapshot, liveCfg)) {
                            pool.sniffedMediaByTab.remove(tabKey)
                        }
                        return@evaluateJavascript
                    }
                    val pageContext = targetUrlSnapshot.orEmpty().ifBlank {
                        session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                    }
                    val domItems = PageMediaSniffer.parseDomMediaJson(rawJson, pageTitleSnapshot)
                    mergeAndNotifyMediaItems(
                        rawItems = domItems,
                        pageContextUrl = pageContext,
                        notifyIfWishlistFound = notifyIfWishlistFound,
                        manualTrigger = manualTrigger
                    )
                }
            }
        }

        fun scheduleStaggeredMediaScans(wv: WebView?, targetUrl: String, delaysMs: LongArray) {
            if (wv == null || session.isDestroyed) return
            val liveCfg = cfg() ?: return
            if (!liveCfg.mediaGrabberEnabled ||
                !liveCfg.pageMediaSniffingEnabled ||
                isMediaGrabberBlacklisted(targetUrl, liveCfg) ||
                SystemWebViewEngine.isPureBenchmarkHost(targetUrl)
            ) {
                return
            }
            val scanGen = session.navigationGeneration.get()
            delaysMs.forEach { delayMs ->
                wv.postDelayed({
                    if (!session.isDestroyed && session.navigationGeneration.get() == scanGen) {
                        runDomMediaScanForSession(
                            wv = wv,
                            pageTitleSnapshot = session.pageTitle.ifBlank { wv.title ?: targetUrl },
                            targetUrlSnapshot = targetUrl,
                            notifyIfWishlistFound = true
                        )
                    }
                }, delayMs)
            }
        }

        SystemWebViewEngine.installMediaSnifferHooks(session.webView)
        SystemWebViewEngine.setMediaBridgeHandler(session.webView) { rawJson ->
            if (session.isDestroyed) return@setMediaBridgeHandler
            val parsedEvent = runCatching { JSONObject(rawJson) }.getOrNull()
            if (parsedEvent?.optString("type") == "spa_route_changed") {
                val nextUrl = parsedEvent.optString("url").trim()
                val prevUrl = parsedEvent.optString("previousUrl").trim()
                    .ifBlank { session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() } }
                if (nextUrl.isNotBlank() &&
                    (nextUrl.startsWith("http://", ignoreCase = true) ||
                        nextUrl.startsWith("https://", ignoreCase = true)) &&
                    hasSpaRouteOrEpisodeChanged(prevUrl, nextUrl)
                ) {
                    val prevHost = FilterListParser.extractHost(prevUrl)
                    val nextHost = FilterListParser.extractHost(nextUrl)
                    if (prevHost.isEmpty() || nextHost.isEmpty() || prevHost == nextHost) {
                        session.webView.post {
                            if (session.isDestroyed) return@post
                            session.lastAutoMediaScanUrl = null
                            session.lastHistoryUrlRef.set(nextUrl)
                            session.currentDisplayUrl = nextUrl
                            session.pageUrlRef.set(nextUrl)
                            session.pageHostRef.set(runCatching { Uri.parse(nextUrl).host }.getOrNull())
                            session.navigationGeneration.incrementAndGet()
                            pool.sniffedMediaByTab.remove(tabKey)
                            if (isCurrentTab()) {
                                ui()?.onPageMediaSheetItemsUpdatedUi(emptyList())
                            }
                            scheduleStaggeredMediaScans(
                                wv = session.webView,
                                targetUrl = nextUrl,
                                delaysMs = longArrayOf(350L, 1100L, 2200L, 3800L)
                            )
                        }
                    }
                }
                return@setMediaBridgeHandler
            }
            val pageContextUrl = session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
            val titleSnapshot = session.pageTitle.ifBlank { session.webView.title.orEmpty() }
                .takeUnless { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
                .orEmpty()
            val bridgeItems = PageMediaSniffer.parseFrameBridgeMediaJson(rawJson, titleSnapshot)
            mergeAndNotifyMediaItems(
                rawItems = bridgeItems,
                pageContextUrl = pageContextUrl,
                notifyIfWishlistFound = true
            )
        }

        fun executeSinglePreviewCapture(
            view: WebView?,
            resolvedUrl: String,
            pageKey: String,
            captureGen: Long,
            targetProgress: Int,
            attempt: Int = 0,
            stage: Int = 1,
            fromScrollStop: Boolean = false
        ) {
            val wv = view ?: return
            if (session.isDestroyed || tabKey.isBlank()) return
            val poolSession = pool.peek(tabKey) ?: return
            if (poolSession !== session || poolSession.isDestroyed || poolSession.webView !== wv) return
            if (poolSession.previewCaptureGeneration != captureGen) return
            if (poolSession.pageError != null) return

            if (stage == 1 && poolSession.previewFirstSnapshotTaken) return
            if (stage == 2) {
                if (poolSession.previewSecondSnapshotTaken) return
                if (SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                        scrolledSinceLoad100 = poolSession.previewScrolledSinceLoad100,
                        isCurrentlyScrolling = poolSession.previewIsCurrentlyScrolling,
                        secondSnapshotCancelledByScroll = poolSession.previewSecondSnapshotCancelledByScroll
                    )
                ) {
                    poolSession.previewSecondSnapshotCancelledByScroll = true
                    if (poolSession.previewFirstSnapshotTaken) {
                        poolSession.previewLockedForCurrentPage = true
                        poolSession.lastPreviewProgressCaptured = 100
                        poolSession.previewPendingProgress = 0
                        poolSession.previewLoad100Active = false
                    }
                    return
                }
            }
            if (stage == 1 && !fromScrollStop &&
                SystemWebViewEngine.shouldDeferFirstPreviewSnapshot(poolSession.previewIsCurrentlyScrolling)
            ) {
                poolSession.previewFirstSnapshotWaitingForScrollStop = true
                return
            }

            val actualWebViewKey = SystemWebViewEngine.normalizePreviewPageKey(wv.url)
            val effectivePageKey = when {
                actualWebViewKey.isNotBlank() -> actualWebViewKey
                pageKey.isNotBlank() -> pageKey
                else -> return
            }
            if (!poolSession.hasPageCommitted && actualWebViewKey.isBlank()) return

            fun scheduleRetryIfAllowed() {
                if (attempt >= SystemWebViewEngine.PREVIEW_CAPTURE_MAX_RETRIES) return
                if (session.isDestroyed || poolSession.isDestroyed || poolSession.webView !== wv) return
                if (poolSession.previewCaptureGeneration != captureGen) return
                if (stage == 1 && poolSession.previewFirstSnapshotTaken) return
                if (stage == 2 && (poolSession.previewSecondSnapshotTaken || poolSession.previewSecondSnapshotCancelledByScroll)) return
                poolSession.previewRetryCount = attempt + 1
                wv.postDelayed({
                    if (session.isDestroyed || poolSession.isDestroyed || poolSession.webView !== wv) return@postDelayed
                    if (poolSession.previewCaptureGeneration != captureGen) return@postDelayed
                    executeSinglePreviewCapture(
                        view = wv,
                        resolvedUrl = wv.url?.takeUnless { isBlankOrAboutBlank(it) } ?: resolvedUrl,
                        pageKey = effectivePageKey,
                        captureGen = captureGen,
                        targetProgress = targetProgress,
                        attempt = attempt + 1,
                        stage = stage,
                        fromScrollStop = fromScrollStop
                    )
                }, SystemWebViewEngine.PREVIEW_CAPTURE_RETRY_DELAY_MS)
            }

            if (wv.width <= 0 || wv.height <= 0) {
                scheduleRetryIfAllowed()
                return
            }

            val liveUi = ui()
            if (liveUi != null && !liveUi.isCurrentCommittedTab(tabKey)) {
                scheduleRetryIfAllowed()
                return
            }

            val config = cfg()
            val allowPixelCopy = config != null &&
                config.isScreenActive &&
                !config.capturePreviewSignal &&
                !config.showMenu &&
                !config.showProtectionDialog &&
                !config.hasLongPressTarget &&
                !config.hasBlockedSecurityTarget

            val requireAtTopForShot = if (stage == 1) {
                !fromScrollStop && !poolSession.previewScrolledSinceLoad100
            } else {
                true
            }

            SystemWebViewEngine.captureTopTabPreviewBitmap(
                webView = wv,
                maxWidthPx = SystemWebViewEngine.PREVIEW_MAX_WIDTH_PX,
                jpegQuality = SystemWebViewEngine.PREVIEW_JPEG_QUALITY,
                backgroundColor = config?.webViewBgArgb ?: android.graphics.Color.WHITE,
                allowPixelCopy = allowPixelCopy,
                requireAtTop = requireAtTopForShot,
                shouldCancel = {
                    session.isDestroyed ||
                        poolSession.isDestroyed ||
                        poolSession.webView !== wv ||
                        poolSession.previewCaptureGeneration != captureGen ||
                        (stage == 2 && SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                            scrolledSinceLoad100 = poolSession.previewScrolledSinceLoad100,
                            isCurrentlyScrolling = poolSession.previewIsCurrentlyScrolling,
                            secondSnapshotCancelledByScroll = poolSession.previewSecondSnapshotCancelledByScroll
                        )) ||
                        (ui()?.isCurrentCommittedTab(tabKey) == false)
                }
            ) { preview ->
                if (session.isDestroyed || poolSession.isDestroyed ||
                    poolSession.previewCaptureGeneration != captureGen
                ) {
                    return@captureTopTabPreviewBitmap
                }
                if (stage == 2 && SystemWebViewEngine.shouldSkipSecondPreviewSnapshot(
                        scrolledSinceLoad100 = poolSession.previewScrolledSinceLoad100,
                        isCurrentlyScrolling = poolSession.previewIsCurrentlyScrolling,
                        secondSnapshotCancelledByScroll = poolSession.previewSecondSnapshotCancelledByScroll
                    )
                ) {
                    poolSession.previewSecondSnapshotCancelledByScroll = true
                    return@captureTopTabPreviewBitmap
                }
                if (preview == null || preview.isRecycled) {
                    // Do not lock the page when capture fails or returns a blank frame; retry cleanly.
                    if (config?.isScreenActive != false) {
                        scheduleRetryIfAllowed()
                    }
                    return@captureTopTabPreviewBitmap
                }
                if (ui()?.isCurrentCommittedTab(tabKey) == false) {
                    scheduleRetryIfAllowed()
                    return@captureTopTabPreviewBitmap
                }
                val finishedKey = SystemWebViewEngine.normalizePreviewPageKey(wv.url)
                val deliveryKey = when {
                    finishedKey.isNotBlank() && SystemWebViewEngine.areSamePreviewHost(effectivePageKey, finishedKey) -> finishedKey
                    finishedKey.isBlank() -> effectivePageKey
                    else -> {
                        // Navigated to a completely different host mid-capture; discard and let the new page capture.
                        return@captureTopTabPreviewBitmap
                    }
                }
                session.previewCapturedPageKey = deliveryKey
                session.previewRetryCount = 0
                if (stage == 1) {
                    session.previewFirstSnapshotTaken = true
                    session.previewFirstSnapshotWaitingForScrollStop = false
                    session.previewSecondSnapshotCancelledByScroll = true
                    session.previewLockedForCurrentPage = true
                    session.lastPreviewProgressCaptured = 100
                    session.previewPendingProgress = 0
                    session.previewLoad100Active = false
                } else {
                    session.previewFirstSnapshotTaken = true
                    session.previewSecondSnapshotTaken = true
                    session.previewLockedForCurrentPage = true
                    session.lastPreviewProgressCaptured = 100
                    session.previewPendingProgress = 0
                    session.previewLoad100Active = false
                }
                persistent()?.onTabPreviewCapturedForPage(tabKey, deliveryKey, preview)
            }
        }

        fun scheduleSinglePreviewSnapshot(
            view: WebView?,
            rawUrl: String?,
            progressOverride: Int? = null,
            isPageFinished: Boolean = false,
            forceDynamicDelay: Boolean = false
        ) {
            val wv = view ?: return
            if (session.isDestroyed || tabKey.isBlank()) return
            if (session.pageError != null) return
            val progressPercent = (progressOverride ?: (session.progress * 100f).toInt()).coerceIn(0, 100)
            if (!SystemWebViewEngine.shouldCapturePreviewAtProgress(
                    progressPercent = progressPercent,
                    lastCapturedProgress = session.lastPreviewProgressCaptured
                )
            ) {
                return
            }

            // Prefer the WebView's live URL so redirects (e.g. pinterest.com -> in.pinterest.com) do not mismatch.
            val resolvedUrl = wv.url?.takeUnless { isBlankOrAboutBlank(it) }
                ?: rawUrl?.takeUnless { isBlankOrAboutBlank(it) }
                ?: session.currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) }
                ?: session.pageUrlRef.get().takeUnless { isBlankOrAboutBlank(it) }
                ?: return
            val pageKey = SystemWebViewEngine.normalizePreviewPageKey(resolvedUrl)
            if (pageKey.isBlank()) return

            val samePageAsCaptured = session.previewCapturedPageKey != null &&
                (session.previewCapturedPageKey == pageKey ||
                    SystemWebViewEngine.areSamePreviewPageIgnoreQuery(session.previewCapturedPageKey, pageKey))
            if (session.previewLockedForCurrentPage &&
                samePageAsCaptured &&
                !session.pendingBackForwardPreviewUpdate
            ) {
                return
            }

            // Avoid resetting the running 1s / 4s timers on duplicate 100% progress or onPageFinished callbacks.
            val alreadyActiveForSamePage = !session.pendingBackForwardPreviewUpdate &&
                samePageAsCaptured &&
                session.previewLoad100Active
            if (alreadyActiveForSamePage) {
                return
            }

            val pageChanged = session.pendingBackForwardPreviewUpdate ||
                (session.previewCapturedPageKey != null && !samePageAsCaptured)
            if (pageChanged) {
                persistent()?.onInvalidateTabPreview(tabKey)
                session.lastPreviewProgressCaptured = 0
                session.previewLockedForCurrentPage = false
            }

            session.resetPreviewSnapshotCycle()
            session.previewCapturedPageKey = pageKey
            session.pendingBackForwardPreviewUpdate = false
            session.previewPendingProgress = 100
            session.previewLoad100Active = true
            session.previewRetryCount = 0
            val gen = ++session.previewCaptureGeneration

            // Static pages capture after 1s; dynamic or still-loading pages wait 3s.
            fun scheduleCaptureWithDelay(delayMs: Long) {
                wv.postDelayed({
                    if (session.isDestroyed || session.previewCaptureGeneration != gen) return@postDelayed
                    if (session.previewFirstSnapshotTaken) return@postDelayed
                    if (session.previewIsCurrentlyScrolling) {
                        session.previewFirstSnapshotWaitingForScrollStop = true
                        return@postDelayed
                    }
                    executeSinglePreviewCapture(
                        view = wv,
                        resolvedUrl = wv.url?.takeUnless { isBlankOrAboutBlank(it) } ?: resolvedUrl,
                        pageKey = pageKey,
                        captureGen = gen,
                        targetProgress = 100,
                        attempt = 0,
                        stage = 1,
                        fromScrollStop = false
                    )
                }, delayMs)
            }
            val probeResult = runCatching {
                wv.evaluateJavascript(SystemWebViewEngine.buildPreviewDynamicPageProbeJs()) { raw ->
                    if (session.isDestroyed || session.previewCaptureGeneration != gen) return@evaluateJavascript
                    val isDynamic = raw?.trim()?.removeSurrounding("\"") == "1"
                    scheduleCaptureWithDelay(SystemWebViewEngine.resolvePreviewCaptureDelayMs(isDynamic))
                }
            }
            if (probeResult.isFailure) {
                scheduleCaptureWithDelay(SystemWebViewEngine.PREVIEW_CAPTURE_FIRST_DELAY_MS)
            }
        }

        fun injectLoginScriptsAndDetectAutofill(wv: WebView?, targetUrl: String) {
            if (wv == null || session.isDestroyed) return
            val config = cfg() ?: return
            val liveUi = ui() ?: return
            if (config.isIncognitoMode || !config.saveLoginDetailsEnabled) {
                liveUi.onAutofillSuggestionsUi(emptyList())
                return
            }
            if (targetUrl.isBlank() || targetUrl.startsWith("about:", ignoreCase = true)) {
                liveUi.onAutofillSuggestionsUi(emptyList())
                return
            }
            runCatching {
                wv.evaluateJavascript(
                    SystemWebViewEngine.buildRuntimeFlagsSyncJs(
                        antiTrackingStrict = config.antiTrackingStrictEnabled,
                        loginCaptureEnabled = !config.isIncognitoMode && config.saveLoginDetailsEnabled,
                        dataSavingEnabled = config.dataSavingEnabled,
                        mediaSniffingEnabled = config.mediaGrabberEnabled && config.pageMediaSniffingEnabled
                    ),
                    null
                )
                if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    wv.evaluateJavascript(WebLoginScripts.buildLoginCaptureJs(), null)
                }
                val matching = persistent()?.savedLoginsForSite(targetUrl).orEmpty()
                liveUi.onHasAutofillForSiteUi(matching)
                // Keep the bar hidden until the user taps a login field once.
                liveUi.onAutofillSuggestionsUi(emptyList())
                wv.evaluateJavascript(
                    WebLoginScripts.buildAutofillStateSyncJs(
                        hasAutofill = matching.isNotEmpty(),
                        barVisible = false,
                        dismissed = false
                    ),
                    null
                )
            }
        }

        fun isTrustedBridgeOrigin(candidateUrl: String?): Boolean {
            val raw = candidateUrl?.trim().orEmpty()
            if (raw.isEmpty()) return false
            val lower = raw.lowercase()
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val originHost = FilterListParser.extractHost(raw)
            if (originHost.isEmpty()) return false
            val pageHost = session.pageHostRef.get()?.lowercase()?.trim().orEmpty()
            return pageHost.isEmpty() ||
                originHost == pageHost ||
                originHost.endsWith(".$pageHost") ||
                pageHost.endsWith(".$originHost")
        }

        session.webView.apply {
            val lastReportedPullOffsetBits = java.util.concurrent.atomic.AtomicInteger(0)
            fun emitPullOffset(nextOffsetPx: Float) {
                val prevPx = java.lang.Float.intBitsToFloat(lastReportedPullOffsetBits.get())
                if (!shouldEmitScrollOffset(prevPx, nextOffsetPx)) return
                val liveUi = ui() ?: return
                lastReportedPullOffsetBits.set(java.lang.Float.floatToRawIntBits(nextOffsetPx))
                liveUi.onPullRefreshOffsetUi(nextOffsetPx)
            }
            val useSecureWebMessageBridge = WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
            runCatching {
                if (useSecureWebMessageBridge) {
                    runCatching { WebViewCompat.removeWebMessageListener(this, "BrowsonSecureBridge") }
                    WebViewCompat.addWebMessageListener(
                        this,
                        "BrowsonSecureBridge",
                        setOf("*")
                    ) { _, message, sourceOrigin, isMainFrame, _ ->
                        if (session.isDestroyed) return@addWebMessageListener
                        val rawPayload = message.data ?: return@addWebMessageListener
                        if (rawPayload.length > MAX_BRIDGE_PAYLOAD_BYTES) {
                            post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    AppNotificationBus.show("Blob download exceeds 8 MB limit.", isError = true)
                                }
                            }
                            return@addWebMessageListener
                        }
                        val originStr = sourceOrigin.toString()
                        val json = runCatching { JSONObject(rawPayload) }.getOrNull() ?: return@addWebMessageListener
                        when (json.optString("type")) {
                            "login_credentials" -> {
                                val config = cfg() ?: return@addWebMessageListener
                                if (config.isIncognitoMode || !config.saveLoginDetailsEnabled) return@addWebMessageListener
                                val claimedOrigin = json.optString("originUrl").trim()
                                val effectiveOrigin = when {
                                    isTrustedBridgeOrigin(originStr) -> originStr
                                    isTrustedBridgeOrigin(claimedOrigin) -> claimedOrigin
                                    else -> session.pageUrlRef.get().orEmpty()
                                }
                                if (!isTrustedBridgeOrigin(effectiveOrigin)) return@addWebMessageListener
                                val u = json.optString("username").trim()
                                val p = json.optString("password")
                                if (u.isEmpty() || p.isEmpty() || u.length > 256 || p.length > 512) {
                                    return@addWebMessageListener
                                }
                                post {
                                    if (!session.isDestroyed) {
                                        persistent()?.onLoginCredentialsSubmitted(effectiveOrigin, u, p)
                                    }
                                }
                            }
                            "login_field_tapped" -> {
                                val claimedOrigin = json.optString("originUrl").trim()
                                val effectiveOrigin = when {
                                    isTrustedBridgeOrigin(originStr) -> originStr
                                    isTrustedBridgeOrigin(claimedOrigin) -> claimedOrigin
                                    else -> session.pageUrlRef.get().orEmpty()
                                }
                                if (!isTrustedBridgeOrigin(effectiveOrigin)) return@addWebMessageListener
                                val isPassword = json.optBoolean("isPassword", false)
                                val allowKeyboard = json.optBoolean("allowKeyboard", false)
                                post {
                                    if (!session.isDestroyed && isCurrentTab()) {
                                        ui()?.onLoginFieldTappedUi(effectiveOrigin, isPassword, allowKeyboard)
                                    }
                                }
                            }
                            "fullscreen_changed" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val inFs = json.optBoolean("inFullscreen", json.optBoolean("fullscreen", false))
                                post {
                                    if (!session.isDestroyed && isCurrentTab()) {
                                        ui()?.onDomVideoFullscreenUi(inFs)
                                    }
                                }
                            }
                            "video_playback_changed" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val rawPlaying = json.optBoolean("playing", false)
                                val isVideo = if (json.has("isVideo")) json.optBoolean("isVideo", false) else rawPlaying
                                val pageUrl = json.optString("pageUrl").ifBlank {
                                    session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                                }
                                val playing = rawPlaying && !SystemWebViewEngine.isYouTubeNonWatchPageUrl(pageUrl)
                                val pageTitle = json.optString("pageTitle").ifBlank { session.pageTitle }
                                val isShortsDom = json.optBoolean("isShorts", false)
                                val mediaTitle = json.optString("mediaTitle")
                                val artist = json.optString("artist")
                                val artworkUrl = json.optString("posterUrl")
                                val siteIconUrl = json.optString("siteIconUrl")
                                val positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L)
                                val durationMs = json.optLong("durationMs", 0L).coerceAtLeast(0L)
                                post {
                                    if (!session.isDestroyed) {
                                        val isVideoPlayingNow = playing && isVideo
                                        session.lastKnownMediaPlaying = playing
                                        session.lastKnownVideoPlaying = isVideoPlayingNow
                                        val allowBgNow = cfg()?.youtubeBackgroundPlayAllowed == true && !isShortsDom && !SystemWebViewEngine.isYouTubeShortsUrl(pageUrl)
                                        pool.syncKeepVisibleForSession(session, playing && allowBgNow)
                                        if (isCurrentTab()) {
                                            ui()?.onVideoWakeLockChanged(isVideoPlayingNow, playing)
                                            if (bridge()?.ui != null) {
                                                persistent()?.onVideoPlaybackChanged(playing)
                                            }
                                        }
                                        persistent()?.onTabMediaPlaybackChanged(
                                            tabId = tabKey,
                                            playing = playing,
                                            pageUrl = pageUrl,
                                            pageTitle = pageTitle,
                                            isShortsHint = isShortsDom,
                                            mediaTitle = mediaTitle,
                                            artist = artist,
                                            artworkUrl = artworkUrl,
                                            siteIconUrl = siteIconUrl
                                        )
                                        com.example.media.BackgroundYouTubeMediaHost.onSessionMediaStateReported(
                                            context = appContext,
                                            tabId = tabKey,
                                            playing = playing,
                                            pageUrl = pageUrl,
                                            pageTitle = pageTitle,
                                            isShortsHint = isShortsDom,
                                            mediaTitle = mediaTitle,
                                            artist = artist,
                                            artworkUrl = artworkUrl,
                                            siteIconUrl = siteIconUrl,
                                            positionMs = positionMs,
                                            durationMs = durationMs
                                        )
                                    }
                                }
                            }
                            "video_playback_progress" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val positionMs = json.optLong("positionMs", 0L).coerceAtLeast(0L)
                                val durationMs = json.optLong("durationMs", 0L).coerceAtLeast(0L)
                                post {
                                    if (!session.isDestroyed && session.lastKnownMediaPlaying) {
                                        com.example.media.BackgroundYouTubeMediaHost.onSessionMediaProgress(
                                            tabId = tabKey,
                                            positionMs = positionMs,
                                            durationMs = durationMs
                                        )
                                    }
                                }
                            }
                            "nested_scroll" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val active = json.optBoolean("active", false)
                                session.isTouchInNestedScroller.set(active)
                                if (active && lastReportedPullOffsetBits.get() != 0) {
                                    post {
                                        if (!session.isDestroyed) {
                                            emitPullOffset(0f)
                                        }
                                    }
                                }
                            }
                            "zapper_selected" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val cleanSelector = ElementZapper.sanitizeSelector(json.optString("selector"))
                                val label = json.optString("label").trim().takeIf { it.isNotEmpty() }
                                val canExpand = json.optBoolean("canExpandParent", false)
                                post {
                                    if (!session.isDestroyed && isCurrentTab()) {
                                        ui()?.onZapperElementSelectedUi(cleanSelector, label, canExpand)
                                    }
                                }
                            }
                            "link_tap" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val href = json.optString("href").trim().take(1024)
                                val isImageLink = json.optBoolean("isImageLink", false)
                                val isInteractive = json.optBoolean("isInteractive", false)
                                val nowMs = android.os.SystemClock.uptimeMillis()
                                if (href.isNotBlank()) {
                                    session.lastTappedLinkUrl = href
                                    session.lastTappedLinkAtMs = nowMs
                                    session.lastTappedWasImageLink = isImageLink
                                }
                                if (isInteractive) {
                                    session.lastTappedInteractiveAtMs = nowMs
                                }
                            }
                            "blob_start" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val transferId = json.optString("transferId")
                                val safeName = json.optString("fileName").trim().take(180).takeIf { it.isNotBlank() }
                                val mimeType = json.optString("mimeType").trim().take(96).takeIf { it.isNotBlank() }
                                val totalSize = json.optLong("totalSize", 0L)
                                val pageUrl = session.pageUrlRef.get().orEmpty()
                                if (totalSize > BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES) {
                                    post {
                                        if (!session.isDestroyed) {
                                            val limitMb = BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES / (1024L * 1024L)
                                            AppNotificationBus.show("File exceeds $limitMb MB browser export limit.", isError = true)
                                        }
                                    }
                                    return@addWebMessageListener
                                }
                                blobTransferExecutor.execute {
                                    blobTransferStore.start(transferId, safeName, mimeType, pageUrl, totalSize)
                                }
                            }
                            "blob_chunk" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val transferId = json.optString("transferId")
                                val chunk = json.optString("chunk")
                                blobTransferExecutor.execute {
                                    val ok = blobTransferStore.appendChunk(transferId, chunk)
                                    if (!ok && !session.isDestroyed) {
                                        post {
                                            if (!session.isDestroyed && isCurrentTab()) {
                                                AppNotificationBus.show("Blob download failed while reading data.", isError = true)
                                            }
                                        }
                                    }
                                }
                            }
                            "blob_end" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val transferId = json.optString("transferId")
                                val safeName = json.optString("fileName").trim().take(180).takeIf { it.isNotBlank() }
                                val mimeType = json.optString("mimeType").trim().take(96).takeIf { it.isNotBlank() }
                                blobTransferExecutor.execute {
                                    val completed = blobTransferStore.finish(transferId, safeName, mimeType)
                                    if (completed != null) {
                                        dispatchCompletedBlobTransfer(completed)
                                    } else {
                                        post {
                                            if (!session.isDestroyed && isCurrentTab()) {
                                                AppNotificationBus.show(BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE, isError = true)
                                            }
                                        }
                                    }
                                }
                            }
                            "blob_abort" -> {
                                if (!isMainFrame) return@addWebMessageListener
                                val transferId = json.optString("transferId")
                                blobTransferExecutor.execute {
                                    blobTransferStore.abort(transferId)
                                }
                            }
                            "blob_fallback_url" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val fallbackUrl = json.optString("url").trim()
                                if (!fallbackUrl.startsWith("http://", ignoreCase = true) &&
                                    !fallbackUrl.startsWith("https://", ignoreCase = true)
                                ) {
                                    return@addWebMessageListener
                                }
                                val safeName = json.optString("fileName").trim().take(180).takeIf { it.isNotBlank() }
                                val mimeType = json.optString("mimeType").trim().take(96).takeIf { it.isNotBlank() }
                                val cd = safeName?.let { "attachment; filename=\"$it\"" }
                                val ua = settings.userAgentString.orEmpty()
                                post {
                                    if (session.isDestroyed) return@post
                                    val p = persistent()
                                    if (p != null) {
                                        val handled = p.onEnqueueDownload(fallbackUrl, ua, cd, mimeType, -1L)
                                        if (!handled) {
                                            val displayName = safeName ?: "download"
                                            val ext = BrowserDownloadManager.extractDownloadExtension(displayName).ifBlank { "bin" }
                                            p.onDownloadStarted(displayName, fallbackUrl, 0L, ext)
                                            ui()?.onNotifyDownloadFallback("Downloading $displayName")
                                        }
                                    }
                                }
                            }
                            "blob_data" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                if (originStr.startsWith("http", ignoreCase = true) && !isTrustedBridgeOrigin(originStr)) {
                                    return@addWebMessageListener
                                }
                                val cleanData = json.optString("dataUrl").trim()
                                if (!cleanData.startsWith("data:", ignoreCase = true)) {
                                    return@addWebMessageListener
                                }
                                if (cleanData.length > MAX_BRIDGE_PAYLOAD_BYTES) {
                                    post {
                                        if (!session.isDestroyed) {
                                            AppNotificationBus.show("Blob download exceeds 8 MB single-shot limit.", isError = true)
                                        }
                                    }
                                    return@addWebMessageListener
                                }
                                val safeName = json.optString("fileName").trim().take(180).takeIf { it.isNotBlank() }
                                val mimeType = json.optString("mimeType").trim().takeIf { it.isNotBlank() }
                                val pageUrl = session.pageUrlRef.get().orEmpty()
                                blobTransferExecutor.execute {
                                    val completed = blobTransferStore.saveSingleDataUri(cleanData, safeName, mimeType, pageUrl)
                                    if (completed != null) {
                                        dispatchCompletedBlobTransfer(completed)
                                    } else {
                                        post {
                                            if (!session.isDestroyed && isCurrentTab()) {
                                                AppNotificationBus.show(BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE, isError = true)
                                            }
                                        }
                                    }
                                }
                            }
                            "blob_error" -> {
                                if (!isMainFrame || !isCurrentTab()) return@addWebMessageListener
                                val cleanMsg = json.optString("message").trim().take(240).takeIf { it.isNotBlank() }
                                    ?: BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE
                                val isMse = json.optBoolean("isMse", false) || cleanMsg == BlobDownloadHelper.MSE_BLOB_ERROR_MESSAGE
                                val isVideo = isMse || json.optBoolean("isVideo", false)
                                val fallbackItem = if (isVideo) {
                                    BlobDownloadHelper.selectBestFallbackMedia(pool.sniffedMediaByTab[tabKey].orEmpty())
                                } else null
                                post {
                                    if (session.isDestroyed) return@post
                                    if (fallbackItem != null) {
                                        val ua = settings.userAgentString.orEmpty()
                                        val fallbackMime = fallbackItem.mimeHint
                                            ?: if (fallbackItem.kind == SniffedMediaKind.STREAM) "application/vnd.apple.mpegurl" else "video/mp4"
                                        val fallbackName = BrowserDownloadManager.guessStreamSafeFileName(
                                            url = fallbackItem.url,
                                            contentDisposition = null,
                                            mimeType = fallbackMime,
                                            preferredTitle = fallbackItem.title
                                        )
                                        val cd = "attachment; filename=\"$fallbackName\""
                                        val p = persistent()
                                        if (p != null) {
                                            val fallbackHint = when {
                                                BrowserDownloadManager.isDashStream(fallbackItem.url, fallbackMime) ->
                                                    com.example.model.DownloadStreamHint.MEDIA_GRABBER_DASH
                                                BrowserDownloadManager.isMpegTsStream(fallbackItem.url, fallbackMime) ->
                                                    com.example.model.DownloadStreamHint.MEDIA_GRABBER_MPEG_TS
                                                fallbackItem.kind == SniffedMediaKind.STREAM ||
                                                    BrowserDownloadManager.isHlsStream(fallbackItem.url, fallbackMime) ->
                                                    com.example.model.DownloadStreamHint.MEDIA_GRABBER_HLS
                                                else -> com.example.model.DownloadStreamHint.MEDIA_GRABBER_DIRECT
                                            }
                                            val handled = p.onEnqueueMediaDownload(
                                                url = fallbackItem.url,
                                                userAgent = ua,
                                                contentDisposition = cd,
                                                mimeType = fallbackMime,
                                                contentLength = fallbackItem.sizeBytes ?: -1L,
                                                refererUrl = fallbackItem.refererUrl,
                                                thumbnailUrl = fallbackItem.thumbnailUrl,
                                                streamHint = fallbackHint
                                            )
                                            if (!handled) {
                                                val ext = BrowserDownloadManager.extractDownloadExtension(fallbackName).ifBlank { "mp4" }
                                                p.onDownloadStarted(fallbackName, fallbackItem.url, 0L, ext)
                                                ui()?.onNotifyDownloadFallback("Downloading $fallbackName")
                                            }
                                            return@post
                                        }
                                    }
                                    AppNotificationBus.show(cleanMsg, isError = true)
                                }
                            }
                        }
                    }
                }
            }

            runCatching { removeJavascriptInterface("BrowsonBlobBridge") }
            runCatching { removeJavascriptInterface("BrowsonLoginBridge") }
            runCatching { removeJavascriptInterface("BrowsonFsBridge") }
            runCatching { removeJavascriptInterface("BrowsonVideoBridge") }
            runCatching { removeJavascriptInterface("BrowsonZapperBridge") }
            runCatching { removeJavascriptInterface("BrowsonTouchBridge") }

            if (!useSecureWebMessageBridge) {
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onBlobStart(transferId: String?, fileName: String?, mimeType: String?, totalSize: Double) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            if (!isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            val safeName = fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() }
                            val safeMime = mimeType?.trim()?.take(96)?.takeIf { it.contains("/") }
                            val sizeLong = totalSize.toLong().coerceAtLeast(0L)
                            val pageUrl = session.pageUrlRef.get().orEmpty()
                            if (sizeLong > BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES) {
                                post {
                                    if (!session.isDestroyed) {
                                        val limitMb = BlobDownloadHelper.MAX_CHUNKED_BLOB_BYTES / (1024L * 1024L)
                                        AppNotificationBus.show("File exceeds $limitMb MB browser export limit.", isError = true)
                                    }
                                }
                                return
                            }
                            blobTransferExecutor.execute {
                                blobTransferStore.start(transferId, safeName, safeMime, pageUrl, sizeLong)
                            }
                        }

                        @JavascriptInterface
                        fun onBlobChunk(transferId: String?, index: Int, chunk: String?) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            if (!isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            blobTransferExecutor.execute {
                                val ok = blobTransferStore.appendChunk(transferId, chunk)
                                if (!ok && !session.isDestroyed) {
                                    post {
                                        if (!session.isDestroyed && isCurrentTab()) {
                                            AppNotificationBus.show("Blob download failed while reading data.", isError = true)
                                        }
                                    }
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onBlobEnd(transferId: String?, fileName: String?, mimeType: String?) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            if (!isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            val safeName = fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() }
                            val safeMime = mimeType?.trim()?.take(96)?.takeIf { it.contains("/") }
                            blobTransferExecutor.execute {
                                val completed = blobTransferStore.finish(transferId, safeName, safeMime)
                                if (completed != null) {
                                    dispatchCompletedBlobTransfer(completed)
                                } else {
                                    post {
                                        if (!session.isDestroyed && isCurrentTab()) {
                                            AppNotificationBus.show(BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE, isError = true)
                                        }
                                    }
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onBlobAbort(transferId: String?, reason: String?) {
                            if (session.isDestroyed) return
                            blobTransferExecutor.execute {
                                blobTransferStore.abort(transferId)
                            }
                        }

                        @JavascriptInterface
                        fun onBlobFallbackUrl(url: String?, fileName: String?, mimeType: String?) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            if (!isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            val fallbackUrl = url?.trim().orEmpty()
                            if (!fallbackUrl.startsWith("http://", ignoreCase = true) &&
                                !fallbackUrl.startsWith("https://", ignoreCase = true)
                            ) return
                            val safeName = fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() }
                            val safeMime = mimeType?.trim()?.take(96)?.takeIf { it.contains("/") }
                            val cd = safeName?.let { "attachment; filename=\"$it\"" }
                            post {
                                if (session.isDestroyed) return@post
                                val ua = settings.userAgentString.orEmpty()
                                val p = persistent()
                                if (p != null) {
                                    val handled = p.onEnqueueDownload(fallbackUrl, ua, cd, safeMime, -1L)
                                    if (!handled) {
                                        val displayName = safeName ?: "download"
                                        val ext = BrowserDownloadManager.extractDownloadExtension(displayName).ifBlank { "bin" }
                                        p.onDownloadStarted(displayName, fallbackUrl, 0L, ext)
                                        ui()?.onNotifyDownloadFallback("Downloading $displayName")
                                    }
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onBlobData(dataUrl: String?, fileName: String?, mimeType: String?) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            if (!isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            val cleanData = dataUrl?.trim().orEmpty()
                            if (!cleanData.startsWith("data:", ignoreCase = true) || !cleanData.contains(",")) return
                            if (cleanData.length > MAX_BRIDGE_PAYLOAD_BYTES) {
                                post {
                                    if (!session.isDestroyed) {
                                        AppNotificationBus.show("Blob download exceeds 8 MB single-shot limit.", isError = true)
                                    }
                                }
                                return
                            }
                            val header = cleanData.substring(5, cleanData.indexOf(',')).lowercase()
                            if (!header.contains(";base64") && !header.contains("/")) return
                            val safeName = fileName?.trim()?.take(180)?.takeIf { it.isNotBlank() }
                            val safeMime = mimeType?.trim()?.take(96)?.takeIf { it.contains("/") }
                            val pageUrl = session.pageUrlRef.get().orEmpty()
                            blobTransferExecutor.execute {
                                val completed = blobTransferStore.saveSingleDataUri(cleanData, safeName, safeMime, pageUrl)
                                if (completed != null) {
                                    dispatchCompletedBlobTransfer(completed)
                                } else {
                                    post {
                                        if (!session.isDestroyed && isCurrentTab()) {
                                            AppNotificationBus.show(BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE, isError = true)
                                        }
                                    }
                                }
                            }
                        }

                        @JavascriptInterface
                        fun onBlobError(message: String?) {
                            if (session.isDestroyed || !isCurrentTab()) return
                            val cleanMsg = message?.trim()?.take(240)?.takeIf { it.isNotBlank() }
                                ?: BlobDownloadHelper.GENERIC_BLOB_ERROR_MESSAGE
                            val fallbackItem = if (cleanMsg == BlobDownloadHelper.MSE_BLOB_ERROR_MESSAGE) {
                                BlobDownloadHelper.selectBestFallbackMedia(pool.sniffedMediaByTab[tabKey].orEmpty())
                            } else null
                            post {
                                if (session.isDestroyed) return@post
                                if (fallbackItem != null) {
                                    val ua = settings.userAgentString.orEmpty()
                                    val fallbackMime = fallbackItem.mimeHint
                                        ?: if (fallbackItem.kind == SniffedMediaKind.STREAM) "application/vnd.apple.mpegurl" else "video/mp4"
                                    val fallbackName = BrowserDownloadManager.guessStreamSafeFileName(
                                        url = fallbackItem.url,
                                        contentDisposition = null,
                                        mimeType = fallbackMime,
                                        preferredTitle = fallbackItem.title
                                    )
                                    val cd = "attachment; filename=\"$fallbackName\""
                                    val p = persistent()
                                    if (p != null) {
                                        val fallbackHint = when {
                                            BrowserDownloadManager.isDashStream(fallbackItem.url, fallbackMime) ->
                                                com.example.model.DownloadStreamHint.MEDIA_GRABBER_DASH
                                            BrowserDownloadManager.isMpegTsStream(fallbackItem.url, fallbackMime) ->
                                                com.example.model.DownloadStreamHint.MEDIA_GRABBER_MPEG_TS
                                            fallbackItem.kind == SniffedMediaKind.STREAM ||
                                                BrowserDownloadManager.isHlsStream(fallbackItem.url, fallbackMime) ->
                                                com.example.model.DownloadStreamHint.MEDIA_GRABBER_HLS
                                            else -> com.example.model.DownloadStreamHint.MEDIA_GRABBER_DIRECT
                                        }
                                        val handled = p.onEnqueueMediaDownload(
                                            url = fallbackItem.url,
                                            userAgent = ua,
                                            contentDisposition = cd,
                                            mimeType = fallbackMime,
                                            contentLength = fallbackItem.sizeBytes ?: -1L,
                                            refererUrl = fallbackItem.refererUrl,
                                            thumbnailUrl = fallbackItem.thumbnailUrl,
                                            streamHint = fallbackHint
                                        )
                                        if (!handled) {
                                            val ext = BrowserDownloadManager.extractDownloadExtension(fallbackName).ifBlank { "mp4" }
                                            p.onDownloadStarted(fallbackName, fallbackItem.url, 0L, ext)
                                            ui()?.onNotifyDownloadFallback("Downloading $fallbackName")
                                        }
                                        return@post
                                    }
                                }
                                AppNotificationBus.show(cleanMsg, isError = true)
                            }
                        }
                    },
                    "BrowsonBlobBridge"
                )

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onCredentialsSubmitted(originUrl: String?, username: String?, password: String?) {
                            val config = cfg() ?: return
                            if (session.isDestroyed || config.isIncognitoMode || !config.saveLoginDetailsEnabled) return
                            val u = username?.trim().orEmpty()
                            val p = password.orEmpty()
                            val resolvedPageUrl = originUrl?.trim()?.takeIf { it.isNotBlank() }
                                ?: session.pageUrlRef.get().orEmpty()
                            if (u.isEmpty() || p.isEmpty() || u.length > 256 || p.length > 512) return
                            if (!isTrustedBridgeOrigin(resolvedPageUrl)) return
                            post {
                                if (!session.isDestroyed) {
                                    persistent()?.onLoginCredentialsSubmitted(resolvedPageUrl, u, p)
                                }
                            }
                        }
                        @JavascriptInterface
                        fun onLoginFieldTapped(originUrl: String?, isPassword: Boolean, allowKeyboard: Boolean) {
                            if (session.isDestroyed) return
                            val resolvedPageUrl = originUrl?.trim()?.takeIf { it.isNotBlank() }
                                ?: session.pageUrlRef.get().orEmpty()
                            if (!isTrustedBridgeOrigin(resolvedPageUrl)) return
                            post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.onLoginFieldTappedUi(resolvedPageUrl, isPassword, allowKeyboard)
                                }
                            }
                        }
                    },
                    "BrowsonLoginBridge"
                )

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onFullscreenChanged(inFullscreen: Boolean) {
                            if (session.isDestroyed || !isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.onDomVideoFullscreenUi(inFullscreen)
                                }
                            }
                        }
                    },
                    "BrowsonFsBridge"
                )

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onVideoPlaybackChanged(playing: Boolean) {
                            val fallbackUrl = session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                            val fallbackTitle = session.pageTitle
                            onVideoPlaybackChangedWithContext(playing, fallbackUrl, fallbackTitle, false)
                        }

                        @JavascriptInterface
                        fun onVideoPlaybackChangedWithContext(
                            playing: Boolean,
                            pageUrl: String?,
                            pageTitle: String?,
                            isShortsHint: Boolean
                        ) {
                            onVideoPlaybackChangedWithMetadata(
                                playing = playing,
                                pageUrl = pageUrl,
                                mediaTitle = pageTitle,
                                artist = "",
                                posterUrl = "",
                                siteIconUrl = "",
                                isShortsHint = isShortsHint
                            )
                        }

                        @JavascriptInterface
                        fun onVideoPlaybackChangedWithMetadata(
                            playing: Boolean,
                            pageUrl: String?,
                            mediaTitle: String?,
                            artist: String?,
                            posterUrl: String?,
                            siteIconUrl: String?,
                            isShortsHint: Boolean
                        ) {
                            val resolvedUrl = pageUrl?.takeIf { it.isNotBlank() }
                                ?: session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                            if (session.isDestroyed || !isTrustedBridgeOrigin(resolvedUrl)) return
                            val effectivePlaying = playing && !SystemWebViewEngine.isYouTubeNonWatchPageUrl(resolvedUrl)
                            val cleanMediaTitle = mediaTitle?.trim().orEmpty()
                            val resolvedTitle = cleanMediaTitle.ifBlank { session.pageTitle }
                            val cleanArtist = artist?.trim().orEmpty()
                            val cleanPoster = posterUrl?.trim().orEmpty()
                            val cleanSiteIcon = siteIconUrl?.trim().orEmpty()
                            post {
                                if (!session.isDestroyed) {
                                    session.lastKnownMediaPlaying = effectivePlaying
                                    session.lastKnownVideoPlaying = effectivePlaying
                                    val allowBgNow = cfg()?.youtubeBackgroundPlayAllowed == true && !isShortsHint && !SystemWebViewEngine.isYouTubeShortsUrl(resolvedUrl)
                                    pool.syncKeepVisibleForSession(session, effectivePlaying && allowBgNow)
                                    if (isCurrentTab()) {
                                        ui()?.onVideoWakeLockChanged(effectivePlaying, effectivePlaying)
                                        if (bridge()?.ui != null) {
                                            persistent()?.onVideoPlaybackChanged(effectivePlaying)
                                        }
                                    }
                                    persistent()?.onTabMediaPlaybackChanged(
                                        tabId = tabKey,
                                        playing = effectivePlaying,
                                        pageUrl = resolvedUrl,
                                        pageTitle = resolvedTitle,
                                        isShortsHint = isShortsHint,
                                        mediaTitle = cleanMediaTitle,
                                        artist = cleanArtist,
                                        artworkUrl = cleanPoster,
                                        siteIconUrl = cleanSiteIcon
                                    )
                                    com.example.media.BackgroundYouTubeMediaHost.onSessionMediaStateReported(
                                        context = appContext,
                                        tabId = tabKey,
                                        playing = effectivePlaying,
                                        pageUrl = resolvedUrl,
                                        pageTitle = resolvedTitle,
                                        isShortsHint = isShortsHint,
                                        mediaTitle = cleanMediaTitle,
                                        artist = cleanArtist,
                                        artworkUrl = cleanPoster,
                                        siteIconUrl = cleanSiteIcon
                                    )
                                }
                            }
                        }
                    },
                    "BrowsonVideoBridge"
                )

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onElementSelected(selector: String?, label: String?, canExpandParent: Boolean) {
                            if (session.isDestroyed || !isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            val cleanSelector = ElementZapper.sanitizeSelector(selector)
                            post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.onZapperElementSelectedUi(cleanSelector, label?.trim(), canExpandParent)
                                }
                            }
                        }
                    },
                    "BrowsonZapperBridge"
                )

                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun setNestedScrollActive(active: Boolean) {
                            if (session.isDestroyed || !isTrustedBridgeOrigin(session.pageUrlRef.get())) return
                            session.isTouchInNestedScroller.set(active)
                            if (active && lastReportedPullOffsetBits.get() != 0) {
                                post {
                                    if (!session.isDestroyed) {
                                        emitPullOffset(0f)
                                    }
                                }
                            }
                        }
                    },
                    "BrowsonTouchBridge"
                )
            }

            var pendingScrollPersistValue = -1
            val scrollPersistRunnable = Runnable {
                if (session.isDestroyed || !session.hasPageCommitted || session.pageError != null) return@Runnable
                val yToPersist = pendingScrollPersistValue
                pendingScrollPersistValue = -1
                if (yToPersist >= 0) {
                    persistent()?.onTabScrollYChanged(tabKey, yToPersist)
                }
            }
            var lastTouchCssX = 0f
            var lastTouchCssY = 0f
            var activePointerDown = false
            var userTouchGen = 0L
            var didEmitTopBarDrag = false
            var lastWebViewResizeMs = 0L
            var lastTouchRawY = 0f
            var netFingerDragY = 0f
            var pullStartRawX = 0f
            var pullStartRawY = 0f
            var isPullTracking = false
            val hideThresholdPx = (56f * resources.displayMetrics.density).toInt().coerceAtLeast(84)
            val showThresholdPx = (56f * resources.displayMetrics.density).toInt().coerceAtLeast(84)
            val topSnapThresholdPx = (16f * resources.displayMetrics.density).toInt().coerceAtLeast(24)
            // Keep above combined top + bottom chrome height (~117dp) so hiding bars cannot clamp
            // scrollY back to 0 and trigger an immediate hide/show oscillation loop.
            val minScrollYToHidePx = (160f * resources.displayMetrics.density).toInt().coerceAtLeast(240)
            val pullTriggerPx = (73.92f * resources.displayMetrics.density).coerceAtLeast(110.88f)
            val scrollBarController = WebViewScrollBarController(
                hideThresholdPx = hideThresholdPx,
                showThresholdPx = showThresholdPx,
                topSnapThresholdPx = topSnapThresholdPx,
                minScrollYToHidePx = minScrollYToHidePx
            )

            session.layoutChangeListener?.let { prevListener ->
                runCatching { removeOnLayoutChangeListener(prevListener) }
            }
            val layoutListener = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) {
                    lastWebViewResizeMs = SystemClock.uptimeMillis()
                    scrollBarController.onLayoutResized(lastWebViewResizeMs)
                }
            }
            session.layoutChangeListener = layoutListener
            addOnLayoutChangeListener(layoutListener)

            setOnTouchListener { v, event ->
                val liveCfg = cfg()
                val liveUi = ui()
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        if (liveCfg?.showZoomBar == true) {
                            liveUi?.onDismissZoomBarUi()
                        }
                        if (liveCfg?.isEditingUrl == true) {
                            liveUi?.onDismissEditingUrlUi()
                        }
                        scrollBarController.resetAccumulated()
                        activePointerDown = true
                        userTouchGen++
                        didEmitTopBarDrag = false
                        session.isTouchInNestedScroller.set(false)
                        val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                        lastTouchCssX = event.x / d
                        lastTouchCssY = event.y / d
                        lastTouchRawY = event.rawY
                        netFingerDragY = 0f
                        if (liveCfg?.pullToRefreshEnabled == true &&
                            v.scrollY <= 4 &&
                            !liveCfg.isVideoFullscreenActive &&
                            !liveCfg.isEditingUrl
                        ) {
                            pullStartRawX = event.rawX
                            pullStartRawY = event.rawY
                            isPullTracking = true
                        } else {
                            isPullTracking = false
                        }
                        emitPullOffset(0f)
                    }
                    MotionEvent.ACTION_POINTER_DOWN -> {
                        userTouchGen++
                        val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                        lastTouchCssX = event.x / d
                        lastTouchCssY = event.y / d
                        lastTouchRawY = event.rawY
                        isPullTracking = false
                        emitPullOffset(0f)
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        val liftedIdx = event.actionIndex
                        val remainingIdx = if (liftedIdx == 0 && event.pointerCount > 1) 1 else 0
                        if (remainingIdx < event.pointerCount) {
                            val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                            lastTouchCssX = event.getX(remainingIdx) / d
                            lastTouchCssY = event.getY(remainingIdx) / d
                            val rawOffsetY = event.rawY - event.y
                            lastTouchRawY = event.getY(remainingIdx) + rawOffsetY
                        }
                        isPullTracking = false
                        emitPullOffset(0f)
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                        lastTouchCssX = event.x / d
                        lastTouchCssY = event.y / d
                        netFingerDragY += (event.rawY - lastTouchRawY)
                        lastTouchRawY = event.rawY
                        if (isPullTracking) {
                            if (session.isTouchInNestedScroller.get() ||
                                v.scrollY > 4 ||
                                liveCfg?.pullToRefreshEnabled != true
                            ) {
                                isPullTracking = false
                                emitPullOffset(0f)
                            } else {
                                val dx = abs(event.rawX - pullStartRawX)
                                val dy = event.rawY - pullStartRawY
                                val pullSlopPx = (24f * d).coerceAtLeast(32f)
                                if (dx > abs(dy) && dx > 16f * d) {
                                    isPullTracking = false
                                    emitPullOffset(0f)
                                } else if (dy > pullSlopPx) {
                                    val nextOffset = ((dy - pullSlopPx) * 0.45f).coerceIn(0f, pullTriggerPx * 1.4f)
                                    emitPullOffset(nextOffset)
                                } else {
                                    emitPullOffset(0f)
                                }
                            }
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        activePointerDown = false
                        if (isPullTracking &&
                            !session.isTouchInNestedScroller.get() &&
                            event.actionMasked == MotionEvent.ACTION_UP
                        ) {
                            val pullDy = event.rawY - pullStartRawY
                            val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                            val pullSlopPx = (24f * d).coerceAtLeast(32f)
                            val pulledOffset = ((pullDy - pullSlopPx) * 0.45f).coerceIn(0f, pullTriggerPx * 1.4f)
                            if (pulledOffset >= pullTriggerPx) {
                                session.isLoading = true
                                session.progress = 0.08f
                                session.pageError = null
                                liveUi?.onPullRefreshTriggeredUi()
                                session.clearBackForwardPending()
                                (v as? WebView)?.let { wv ->
                                    val desiredCacheMode = if (liveCfg?.isIncognitoMode == true) {
                                        WebSettings.LOAD_NO_CACHE
                                    } else {
                                        WebSettings.LOAD_DEFAULT
                                    }
                                    if (wv.settings.cacheMode != desiredCacheMode) {
                                        wv.settings.cacheMode = desiredCacheMode
                                    }
                                    if (isBlankOrAboutBlank(wv.url)) {
                                        val targetFallback = liveUi?.currentUrlForSession(session.currentDisplayUrl)
                                            ?: session.currentDisplayUrl
                                        if (!isBlankOrAboutBlank(targetFallback)) {
                                            wv.settings.allowFileAccess = SystemWebViewEngine.isLocalOfflineArchiveUrl(targetFallback)
                                            SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                                wv,
                                                targetFallback,
                                                liveCfg?.antiTrackingStrictEnabled == true,
                                                resolvePreferredColorScheme(liveCfg)
                                            )
                                        }
                                    } else {
                                        wv.reload()
                                    }
                                }
                            }
                        }
                        if (event.actionMasked == MotionEvent.ACTION_UP &&
                            !isPullTracking &&
                            !didEmitTopBarDrag &&
                            abs(netFingerDragY) < 16f
                        ) {
                            v.performClick()
                        }
                        isPullTracking = false
                        emitPullOffset(0f)
                        if (didEmitTopBarDrag) {
                            didEmitTopBarDrag = false
                            persistent()?.onTopBarScrollRelease(v.scrollY.coerceAtLeast(0))
                        }
                        netFingerDragY = 0f
                        session.isTouchInNestedScroller.set(false)
                    }
                }
                false
            }

            setOnLongClickListener { view ->
                val wv = view as? WebView ?: return@setOnLongClickListener false
                if (session.isDestroyed) return@setOnLongClickListener false
                val hit = wv.hitTestResult
                val hitType = hit.type
                val hitExtra = hit.extra
                val currentPage = session.pageUrlRef.get().orEmpty()
                val likelyInteractive = hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                    hitType == WebView.HitTestResult.IMAGE_TYPE ||
                    hitType == WebView.HitTestResult.UNKNOWN_TYPE
                if (!likelyInteractive) {
                    return@setOnLongClickListener false
                }
                runCatching {
                    wv.evaluateJavascript(
                        SystemWebViewEngine.buildHitTestDetailsJs(lastTouchCssX, lastTouchCssY)
                    ) { jsResult ->
                        if (session.isDestroyed || !isCurrentTab()) return@evaluateJavascript
                        val resolved = SystemWebViewEngine.mergeLongPressTarget(
                            hitType = hitType,
                            hitExtra = hitExtra,
                            jsJson = jsResult,
                            pageUrl = currentPage
                        )
                        if (resolved != null) {
                            ui()?.onLongPressResolvedUi(resolved)
                        }
                    }
                }
                hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                    hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                    hitType == WebView.HitTestResult.IMAGE_TYPE
            }

            val scrollStopSnapshotRunnable = Runnable {
                if (session.isDestroyed) return@Runnable
                session.previewIsCurrentlyScrolling = false
                if (!session.previewLoad100Active ||
                    session.previewLockedForCurrentPage ||
                    session.previewFirstSnapshotTaken ||
                    !session.previewFirstSnapshotWaitingForScrollStop ||
                    !session.hasPageCommitted ||
                    session.pageError != null
                ) {
                    return@Runnable
                }
                val liveCfg = cfg()
                if (liveCfg != null && !liveCfg.isScreenActive) return@Runnable
                if (ui()?.isCurrentCommittedTab(tabKey) == false) return@Runnable

                session.previewFirstSnapshotWaitingForScrollStop = false
                val snapUrl = url?.takeUnless { isBlankOrAboutBlank(it) }
                    ?: session.currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) }
                    ?: session.pageUrlRef.get().orEmpty()
                val snapKey = session.previewCapturedPageKey
                    ?: SystemWebViewEngine.normalizePreviewPageKey(snapUrl)
                executeSinglePreviewCapture(
                    view = this,
                    resolvedUrl = snapUrl,
                    pageKey = snapKey,
                    captureGen = session.previewCaptureGeneration,
                    targetProgress = 100,
                    attempt = 0,
                    stage = 1,
                    fromScrollStop = true
                )
            }
            var cachedScrollUrl: String? = null
            var cachedIsPureBenchmark = false
            setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                if (session.isDestroyed) return@setOnScrollChangeListener
                val nowScrollMs = SystemClock.uptimeMillis()
                val clampedScrollY = scrollY.coerceAtLeast(0)
                val withinResizeEchoGuard = nowScrollMs - lastWebViewResizeMs < 220L
                if (session.previewLoad100Active &&
                    !session.previewLockedForCurrentPage &&
                    !session.previewFirstSnapshotTaken &&
                    session.hasPageCommitted &&
                    session.pageError == null &&
                    !withinResizeEchoGuard &&
                    scrollY != oldScrollY
                ) {
                    session.previewScrolledSinceLoad100 = true
                    session.previewIsCurrentlyScrolling = true
                    session.previewSecondSnapshotCancelledByScroll = true
                    session.previewFirstSnapshotWaitingForScrollStop = true
                    removeCallbacks(scrollStopSnapshotRunnable)
                    postDelayed(scrollStopSnapshotRunnable, SystemWebViewEngine.PREVIEW_CAPTURE_SCROLL_IDLE_MS)
                }
                if (session.hasPageCommitted &&
                    session.pageError == null &&
                    !withinResizeEchoGuard &&
                    (abs(clampedScrollY - session.lastReportedScrollY) >= 48 ||
                        (clampedScrollY == 0 && session.lastReportedScrollY > 0))
                ) {
                    session.lastReportedScrollY = clampedScrollY
                    removeCallbacks(scrollPersistRunnable)
                    if (clampedScrollY == 0) {
                        pendingScrollPersistValue = -1
                        persistent()?.onTabScrollYChanged(tabKey, 0)
                    } else {
                        pendingScrollPersistValue = clampedScrollY
                        postDelayed(scrollPersistRunnable, 900L)
                    }
                }
                val liveCfg = cfg() ?: return@setOnScrollChangeListener
                val curPageUrl = session.pageUrlRef.get()
                if (curPageUrl !== cachedScrollUrl && curPageUrl != cachedScrollUrl) {
                    cachedScrollUrl = curPageUrl
                    cachedIsPureBenchmark = SystemWebViewEngine.isPureBenchmarkHost(curPageUrl)
                }
                if ((!liveCfg.hideAddressBarOnScroll && !liveCfg.hideToolbarOnScroll && !liveCfg.floatingAddressBarEnabled) ||
                    liveCfg.capturePreviewSignal ||
                    !liveCfg.isScreenActive ||
                    liveCfg.isEditingUrl ||
                    liveCfg.showFindInPage ||
                    liveCfg.showZoomBar ||
                    cachedIsPureBenchmark
                ) {
                    scrollBarController.resetAccumulated()
                    return@setOnScrollChangeListener
                }
                val scrollDy = scrollY - oldScrollY
                if (liveCfg.floatingAddressBarEnabled &&
                    !withinResizeEchoGuard &&
                    !session.isTouchInNestedScroller.get() &&
                    scrollDy < 0
                ) {
                    val contradictsFinger = activePointerDown && netFingerDragY < -18f
                    if (!contradictsFinger) {
                        persistent()?.onFloatingAddressBarScroll(
                            scrollDy = scrollDy,
                            scrollY = scrollY.coerceAtLeast(0)
                        )
                    }
                }
                if (!liveCfg.hideAddressBarOnScroll && !liveCfg.hideToolbarOnScroll) {
                    return@setOnScrollChangeListener
                }
                if (liveCfg.hideAddressBarOnScroll &&
                    activePointerDown &&
                    !withinResizeEchoGuard &&
                    !session.isTouchInNestedScroller.get() &&
                    scrollDy != 0
                ) {
                    val contradictsFinger = (netFingerDragY < -18f && scrollDy < 0) ||
                        (netFingerDragY > 18f && scrollDy > 0)
                    if (!contradictsFinger) {
                        didEmitTopBarDrag = true
                        persistent()?.onTopBarScrollDelta(
                            scrollDy = scrollDy,
                            scrollY = scrollY.coerceAtLeast(0),
                            canScrollDown = canScrollVertically(1)
                        )
                    }
                }
                when (
                    scrollBarController.onScroll(
                        scrollY = scrollY,
                        oldScrollY = oldScrollY,
                        nowMs = nowScrollMs,
                        areBarsVisible = liveCfg.areBarsVisible,
                        canScrollDown = canScrollVertically(1),
                        isTouchInNestedScroller = session.isTouchInNestedScroller.get(),
                        activePointerDown = activePointerDown,
                        netFingerDragY = netFingerDragY
                    )
                ) {
                    ScrollBarDecision.SHOW -> {
                        if (!didEmitTopBarDrag || !liveCfg.hideAddressBarOnScroll) {
                            persistent()?.onBarsVisibilityChange(true)
                        }
                    }
                    ScrollBarDecision.HIDE -> {
                        if (!didEmitTopBarDrag || !liveCfg.hideAddressBarOnScroll) {
                            persistent()?.onBarsVisibilityChange(false)
                        }
                    }
                    ScrollBarDecision.NO_CHANGE -> Unit
                }
            }

            setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                if (session.isDestroyed) return@setDownloadListener
                val cleanUrl = dlUrl?.trim().orEmpty()
                if (cleanUrl.isBlank()) return@setDownloadListener
                val resolvedMime = BrowserDownloadManager.resolveMimeType(cleanUrl, mimetype)
                val fileName = BrowserDownloadManager.guessSafeFileName(cleanUrl, contentDisposition, resolvedMime)
                val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }

                if (cleanUrl.startsWith("blob:", ignoreCase = true)) {
                    val blobScript = BlobDownloadHelper.buildBlobDownloadJs(
                        blobUrl = cleanUrl,
                        fileName = fileName,
                        mimeType = mimetype.orEmpty()
                    )
                    runCatching { evaluateJavascript(blobScript, null) }
                    return@setDownloadListener
                }

                val p = persistent()
                if (p != null) {
                    val actualReferer = this.url?.trim()?.takeIf {
                        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                            !it.equals(cleanUrl, ignoreCase = true)
                    } ?: session.currentDisplayUrl.trim().takeIf {
                        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                            !it.equals(cleanUrl, ignoreCase = true)
                    }
                    val handled = p.onEnqueueMediaDownload(
                        url = cleanUrl,
                        userAgent = userAgent.orEmpty(),
                        contentDisposition = contentDisposition,
                        mimeType = mimetype,
                        contentLength = contentLength,
                        refererUrl = actualReferer,
                        thumbnailUrl = null,
                        streamHint = com.example.model.DownloadStreamHint.NORMAL
                    ) || p.onEnqueueDownload(cleanUrl, userAgent.orEmpty(), contentDisposition, mimetype, contentLength)
                    if (!handled) {
                        p.onDownloadStarted(fileName, cleanUrl, contentLength.coerceAtLeast(0L), ext)
                        ui()?.onNotifyDownloadFallback("Downloading $fileName")
                    }
                }
            }

            setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
                if (session.isDestroyed) return@setFindListener
                post {
                    if (!session.isDestroyed && isCurrentTab()) {
                        ui()?.onFindMatchesUpdatedUi(activeMatchOrdinal, numberOfMatches, isDoneCounting)
                    }
                }
            }

            fun applyExternalAppPlan(
                plan: ExternalAppLaunchPlan,
                ctx: Context,
                hostView: WebView?,
                liveCfg: TabWebViewHostConfig?,
                refererUrl: String?
            ): Boolean {
                if (!plan.shouldOverride) return false
                fun loadFallbackInWebView(url: String) {
                    hostView?.let {
                        SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                            it,
                            url,
                            liveCfg?.antiTrackingStrictEnabled == true,
                            resolvePreferredColorScheme(liveCfg),
                            liveCfg?.dataSavingEnabled == true,
                            referer = refererUrl
                        )
                    }
                }
                if (plan.blockedMessage != null) {
                    hostView?.post {
                        if (!session.isDestroyed && isCurrentTab()) {
                            AppNotificationBus.show(plan.blockedMessage, isError = true)
                        }
                    }
                    return true
                }
                if (plan.launchImmediately && plan.launchIntent != null) {
                    val launched = ExternalAppLinkHelper.tryLaunchIntent(ctx, plan.launchIntent)
                    if (!launched) {
                        val fallback = plan.fallbackWebUrl
                        if (fallback != null) {
                            loadFallbackInWebView(fallback)
                        } else if (plan.notFoundMessage != null) {
                            hostView?.post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    AppNotificationBus.show(plan.notFoundMessage, isError = true)
                                }
                            }
                        }
                    }
                    return true
                }
                if (plan.promptAppName != null && plan.launchIntent != null) {
                    val label = plan.promptAppName
                    val intent = plan.launchIntent
                    val fallback = plan.fallbackWebUrl
                    hostView?.post {
                        if (!session.isDestroyed && isCurrentTab()) {
                            ui()?.onExternalAppPromptUi(label, intent, fallback)
                        }
                    }
                    return true
                }
                if (plan.fallbackWebUrl != null) {
                    loadFallbackInWebView(plan.fallbackWebUrl)
                    return true
                }
                if (plan.notFoundMessage != null) {
                    hostView?.post {
                        if (!session.isDestroyed && isCurrentTab()) {
                            AppNotificationBus.show(plan.notFoundMessage, isError = true)
                        }
                    }
                }
                return true
            }

            fun handleExternalSchemeUrl(
                targetUri: Uri,
                rawUrl: String,
                scheme: String,
                hasGesture: Boolean,
                ctx: Context,
                hostView: WebView?,
                liveCfg: TabWebViewHostConfig?
            ): Boolean {
                val extMode = liveCfg?.externalAppLinkMode ?: ExternalAppLinkMode.ASK
                val plan = ExternalAppLinkHelper.planExternalScheme(
                    context = ctx,
                    targetUri = targetUri,
                    rawUrl = rawUrl,
                    scheme = scheme,
                    hasGesture = hasGesture,
                    extMode = extMode
                )
                return applyExternalAppPlan(
                    plan = plan,
                    ctx = ctx,
                    hostView = hostView,
                    liveCfg = liveCfg,
                    refererUrl = session.pageUrlRef.get()
                )
            }

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    if (session.isDestroyed) return false
                    val reqUri = request?.url ?: return false
                    val reqUrl = reqUri.toString()
                    val scheme = reqUri.scheme?.lowercase().orEmpty()
                    val host = reqUri.host?.lowercase()
                    val liveCfg = cfg()
                    val ctx = activeCtx()

                    if (scheme == "http" || scheme == "https") {
                        val isMainFrame = request?.isForMainFrame ?: true
                        val currentPageUrl = session.pageUrlRef.get().orEmpty()
                        val inYouTube = YouTubeAdBlocker.isYouTubeContext(
                            pageUrl = currentPageUrl,
                            requestUrl = reqUrl,
                            isMainFrame = isMainFrame
                        )
                        if (inYouTube) {
                            if (YouTubeAdBlocker.shouldBlockNavigation(reqUrl, currentPageUrl)) {
                                return true
                            }
                            if (isMainFrame && SystemWebViewEngine.shouldUpgradeToHttps(reqUrl, liveCfg?.httpsOnlyMode == true)) {
                                val upgraded = SystemWebViewEngine.upgradeToHttpsWithSiteFallback(reqUrl, true)
                                view?.let {
                                    SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                        it,
                                        upgraded,
                                        liveCfg?.antiTrackingStrictEnabled == true,
                                        resolvePreferredColorScheme(liveCfg),
                                        liveCfg?.dataSavingEnabled == true
                                    )
                                }
                                return true
                            }
                            return false
                        }
                        val siteAdBlockOverride = SiteSettingsStore.getRule(currentPageUrl)?.adBlockEnabled
                        val blockAdsHere = siteAdBlockOverride ?: (liveCfg?.adBlockEnabled ?: true)
                        if (!isMainFrame) {
                            if (blockAdsHere) {
                                if (ContentBlockerEngine.shouldBlockResource(
                                        requestUrl = reqUrl,
                                        pageUrl = currentPageUrl,
                                        resourceType = BlockerResourceType.SUBDOCUMENT
                                    ) != null
                                ) {
                                    persistent()?.onAdBlocked()
                                    return true
                                }
                                if (WebViewAdBlocker.isBlockedRequest(reqUrl, host, session.pageHostRef.get())) {
                                    ContentBlockerEngine.recordFallbackAdBlocked(
                                        host = host.orEmpty(),
                                        pageHost = session.pageHostRef.get().orEmpty(),
                                        rule = "WebViewAdBlocker"
                                    )
                                    persistent()?.onAdBlocked()
                                    return true
                                }
                            }
                            return false
                        }
                        val popupOpenBypass = ContentBlockerEngine.consumeAllowedPopupNavigation(reqUrl) ||
                            ContentBlockerEngine.isPopupHostTemporarilyAllowed(host.orEmpty()) ||
                            ContentBlockerEngine.isUnsafeHostAllowedForSession(host.orEmpty())
                        val navDecision = if (popupOpenBypass) {
                            ContentBlockerEngine.shouldBlockMainFrameSecurity(reqUrl)
                        } else {
                            ContentBlockerEngine.shouldBlockNavigation(reqUrl, currentPageUrl)
                        }
                        navDecision?.let { decision ->
                            val isSecurityBlock = decision.category == BlockerCategory.MALWARE
                            if (isSecurityBlock || blockAdsHere) {
                                persistent()?.onAdBlocked()
                                if (isSecurityBlock) {
                                    view?.post {
                                        if (session.isDestroyed) return@post
                                        val resolvedHost = host ?: decision.matchedHost
                                        session.blockedSecurityTarget = reqUrl to decision
                                        session.currentDisplayUrl = reqUrl
                                        session.isLoading = false
                                        session.hasPageCommitted = true
                                        session.pageUrlRef.set(reqUrl)
                                        session.pageHostRef.set(resolvedHost)
                                        if (isCurrentTab()) {
                                            ui()?.onSecurityBlockedUi(reqUrl, decision, resolvedHost)
                                        }
                                        persistent()?.dispatchNavigationUpdate(tabKey, reqUrl, null, view.canGoBack(), view.canGoForward(), false)
                                    }
                                } else {
                                    val shouldCloseBlockedPopup = session.isPopupWindow && session.initialPopupNavPending
                                    if (shouldCloseBlockedPopup) {
                                        session.initialPopupNavPending = false
                                    }
                                    view?.post {
                                        if (!session.isDestroyed) {
                                            if (shouldCloseBlockedPopup) {
                                                persistent()?.onClosePopupTab(tabKey, session.openerTabId)
                                            }
                                            ui()?.showBlockedPopupNoticeUi(
                                                urlOrHost = host ?: decision.matchedHost,
                                                targetUrl = reqUrl,
                                                openInNewTab = false,
                                                fallbackHost = session.pageHostRef.get()
                                            )
                                        }
                                    }
                                }
                                return true
                            }
                        }
                        if (blockAdsHere && !popupOpenBypass &&
                            WebViewAdBlocker.isBlockedRequest(reqUrl, host, session.pageHostRef.get())
                        ) {
                            ContentBlockerEngine.recordFallbackAdBlocked(
                                host = host.orEmpty(),
                                pageHost = session.pageHostRef.get().orEmpty(),
                                rule = "WebViewAdBlocker"
                            )
                            persistent()?.onAdBlocked()
                            view?.post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.showBlockedPopupNoticeUi(
                                        urlOrHost = host,
                                        targetUrl = reqUrl,
                                        openInNewTab = false,
                                        fallbackHost = session.pageHostRef.get()
                                    )
                                }
                            }
                            return true
                        }
                        val isGetRequest = request?.method == null || request.method.equals("GET", ignoreCase = true)
                        val isHttpRedirect = request?.isRedirect == true
                        val preserveAuthUrl = !isGetRequest ||
                            isHttpRedirect ||
                            WebLoginScripts.isAuthFlowUrl(reqUrl) ||
                            WebViewScriptBuilders.isSignedOrDownloadUrl(reqUrl)
                        if (SystemWebViewEngine.shouldUpgradeToHttps(reqUrl, liveCfg?.httpsOnlyMode == true)) {
                            val httpsUrl = SystemWebViewEngine.upgradeToHttpsWithSiteFallback(reqUrl, true)
                            val upgraded = if (preserveAuthUrl) httpsUrl else ContentBlockerEngine.stripTrackingQueryParams(httpsUrl)
                            view?.let {
                                SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                    it,
                                    upgraded,
                                    liveCfg?.antiTrackingStrictEnabled == true,
                                    resolvePreferredColorScheme(liveCfg),
                                    liveCfg?.dataSavingEnabled == true,
                                    referer = currentPageUrl
                                )
                            }
                            return true
                        }
                        if (!preserveAuthUrl) {
                            val cleanedUrl = ContentBlockerEngine.stripTrackingQueryParams(reqUrl)
                            if (cleanedUrl != reqUrl) {
                                view?.let {
                                    SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                        it,
                                        cleanedUrl,
                                        liveCfg?.antiTrackingStrictEnabled == true,
                                        resolvePreferredColorScheme(liveCfg),
                                        liveCfg?.dataSavingEnabled == true,
                                        referer = currentPageUrl
                                    )
                                }
                                return true
                            }
                        }
                        val appLinkPlan = ExternalAppLinkHelper.planHttpAppLink(
                            context = ctx,
                            targetUri = reqUri,
                            currentPageUrl = currentPageUrl,
                            extMode = liveCfg?.externalAppLinkMode ?: ExternalAppLinkMode.ASK,
                            hasGesture = request?.hasGesture() == true,
                            isMainFrame = isMainFrame,
                            isHttpRedirect = isHttpRedirect,
                            preserveAuthOrDownloadUrl = preserveAuthUrl
                        )
                        if (appLinkPlan.shouldOverride) {
                            return applyExternalAppPlan(
                                plan = appLinkPlan,
                                ctx = ctx,
                                hostView = view,
                                liveCfg = liveCfg,
                                refererUrl = currentPageUrl
                            )
                        }
                        return false
                    }

                    if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "view-source" || scheme == "javascript" || scheme == "file") {
                        return false
                    }

                    return handleExternalSchemeUrl(
                        targetUri = reqUri,
                        rawUrl = reqUrl,
                        scheme = scheme,
                        hasGesture = request?.hasGesture() == true,
                        ctx = ctx,
                        hostView = view,
                        liveCfg = liveCfg
                    )
                }

                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val liveBridge = bridge() ?: return super.shouldInterceptRequest(view, request)
                    val liveCfg = liveBridge.config
                    val livePersistent = liveBridge.persistent
                    val reqUri = request?.url ?: return super.shouldInterceptRequest(view, request)
                    val reqUrl = reqUri.toString()
                    val scheme = reqUri.scheme ?: return super.shouldInterceptRequest(view, request)
                    val isHttpScheme = scheme.equals("http", ignoreCase = true) || scheme.equals("https", ignoreCase = true)
                    if (!isHttpScheme) return super.shouldInterceptRequest(view, request)

                    val host = reqUri.host?.lowercase()
                    if (host != null && (host == "googlevideo.com" || host.endsWith(".googlevideo.com"))) {
                        if (!reqUrl.contains("adformat=", ignoreCase = true) &&
                            !reqUrl.contains("&oad=", ignoreCase = true) &&
                            !reqUrl.contains("?oad=", ignoreCase = true) &&
                            !reqUrl.contains("/pagead/", ignoreCase = true)
                        ) {
                            return super.shouldInterceptRequest(view, request)
                        }
                    }
                    val pageHost = session.pageHostRef.get()
                    val pageUrl = session.pageUrlRef.get().orEmpty()

                    // Fast exit for subresources when ad blocking, DNS blocking, data saving, and media sniffing are all inactive.
                    if (!request.isForMainFrame) {
                        val quickAdBlock = SiteSettingsStore.getRule(pageUrl)?.adBlockEnabled ?: liveCfg.adBlockEnabled
                        val quickDnsCfg = WebViewDnsResolver.currentActiveConfig()
                        val quickDnsCanBlock = quickDnsCfg.enabled &&
                            (quickDnsCfg.effectiveProvider.blocksAds || quickDnsCfg.effectiveCustomDns != null)
                        if (!quickAdBlock && !quickDnsCanBlock && !liveCfg.dataSavingEnabled &&
                            !(liveCfg.mediaGrabberEnabled && liveCfg.pageMediaSniffingEnabled)
                        ) {
                            return super.shouldInterceptRequest(view, request)
                        }
                    }

                    val effectivePageUrl = ContentBlockerEngine.resolveEffectivePageUrl(pageUrl, request.requestHeaders)

                    if (!request.isForMainFrame && liveCfg.dataSavingEnabled &&
                        com.example.network.DataSavingOptimizer.isPrefetchRequest(request.requestHeaders)
                    ) {
                        return com.example.network.DataSavingOptimizer.emptyPrefetchResponse()
                    }

                    if (YouTubeAdBlocker.isYouTubeContext(effectivePageUrl, reqUrl, isMainFrame = request.isForMainFrame)) {
                        YouTubeAdBlocker.shouldInterceptRequest(request, effectivePageUrl)?.let { ytBlocked ->
                            return ytBlocked
                        }
                        if (request.isForMainFrame &&
                            !liveCfg.isIncognitoMode &&
                            session.forceSmartCacheServeOnce
                        ) {
                            SmartCacheManager.openCachedWebResourceResponse(appContext, tabKey, reqUrl)
                                ?.let { cachedYt ->
                                    session.forceSmartCacheServeOnce = false
                                    return cachedYt
                                }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    if (request.isForMainFrame) {
                        SystemWebViewEngine.updateActivePageUrl(reqUrl)
                        ContentBlockerEngine.shouldBlockMainFrameSecurity(reqUrl)?.let { decision ->
                            livePersistent.onAdBlocked()
                            view?.post {
                                if (session.isDestroyed) return@post
                                val resolvedHost = host ?: decision.matchedHost
                                session.blockedSecurityTarget = reqUrl to decision
                                session.currentDisplayUrl = reqUrl
                                session.isLoading = false
                                session.hasPageCommitted = true
                                session.pageUrlRef.set(reqUrl)
                                session.pageHostRef.set(resolvedHost)
                                if (isCurrentTab()) {
                                    ui()?.onSecurityBlockedUi(reqUrl, decision, resolvedHost)
                                }
                            }
                            return ContentBlockerEngine.buildSecurityBlockedHtmlResponse(decision)
                        }

                        if (!liveCfg.isIncognitoMode &&
                            (session.pendingBackForwardNav || session.forceSmartCacheServeOnce)
                        ) {
                            val reqKey = SmartCacheManager.normalizeCacheUrlKey(reqUrl)
                            val targetKey = session.pendingBackForwardTargetKey
                            val matchesBackForward = reqKey != null &&
                                (session.forceSmartCacheServeOnce || targetKey == null || targetKey == reqKey)
                            val dnsCachedBlocked = host?.let { h ->
                                val cfgNow = WebViewDnsResolver.currentActiveConfig()
                                cfgNow.enabled &&
                                    WebViewDnsResolver.getCachedResult(h, cfgNow.effectiveProvider, cfgNow.effectiveCustomDns)?.isBlocked == true &&
                                    !ContentBlockerEngine.isUnsafeHostAllowedForSession(h)
                            } ?: false
                            if (matchesBackForward && !dnsCachedBlocked) {
                                SmartCacheManager.openCachedWebResourceResponse(appContext, tabKey, reqUrl)
                                    ?.let { cachedPage ->
                                        session.forceSmartCacheServeOnce = false
                                        return cachedPage
                                    }
                            }
                        }
                    }

                    val blockAdsHere = SiteSettingsStore.getRule(effectivePageUrl)?.adBlockEnabled ?: liveCfg.adBlockEnabled
                    val activeDnsCfg = WebViewDnsResolver.currentActiveConfig()
                    val dnsEnabledNow = activeDnsCfg.enabled
                    val provider = activeDnsCfg.effectiveProvider
                    val customDns = activeDnsCfg.effectiveCustomDns
                    val usesCustomOrDohDns = activeDnsCfg.usesCustomOrDoh
                    val dnsCanBlockDomains = dnsEnabledNow && (provider.blocksAds || customDns != null)
                    var inferredType: BlockerResourceType? = null

                    if (blockAdsHere) {
                        val resourceType = ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
                        inferredType = resourceType
                        ContentBlockerEngine.shouldInterceptWebResource(
                            request = request,
                            pageUrl = effectivePageUrl,
                            precomputedResourceType = resourceType,
                            skipYouTubeCheck = true
                        )?.let { blocked ->
                            livePersistent.onAdBlocked()
                            return blocked
                        }

                        if (WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHost)) {
                            ContentBlockerEngine.recordFallbackAdBlocked(
                                host = host.orEmpty(),
                                pageHost = pageHost.orEmpty(),
                                rule = "WebViewAdBlocker"
                            )
                            livePersistent.onAdBlocked()
                            return WebViewAdBlocker.blockedResponse(reqUrl, resourceType)
                        }
                    }

                    if (!host.isNullOrBlank()) {
                        if (!usesCustomOrDohDns || !dnsCanBlockDomains) {
                            if (request.isForMainFrame) {
                                val cached = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                if (cached != null) {
                                    if (cached.ips.isNotEmpty() || cached.isBlocked) {
                                        session.lastReportedHostRef.set(host)
                                        livePersistent.onHostResolved(host, cached.ips.firstOrNull(), cached.latencyMs)
                                    }
                                } else {
                                    WebViewDnsResolver.prefetchHostAsync(host, provider, customDns) { dnsResult ->
                                        if (dnsResult.ips.isNotEmpty() || dnsResult.isBlocked) {
                                            session.lastReportedHostRef.set(host)
                                            livePersistent.onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                        }
                                    }
                                }
                            }
                        } else if (request.isForMainFrame) {
                            val dnsResult = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                ?: WebViewDnsResolver.resolveHostWithBriefWait(
                                    host = host,
                                    provider = provider,
                                    customDns = customDns,
                                    timeoutMs = 1_200L
                                ) { resolved ->
                                    if (resolved.ips.isNotEmpty() || resolved.isBlocked) {
                                        session.lastReportedHostRef.set(host)
                                        livePersistent.onHostResolved(host, resolved.ips.firstOrNull(), resolved.latencyMs)
                                    }
                                }
                            if (dnsResult != null) {
                                if (dnsResult.ips.isNotEmpty() || dnsResult.isBlocked) {
                                    session.lastReportedHostRef.set(host)
                                    livePersistent.onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                }
                                if (dnsResult.isBlocked && !ContentBlockerEngine.isUnsafeHostAllowedForSession(host)) {
                                    val providerLabel = customDns?.name ?: provider.label
                                    ContentBlockerEngine.recordDnsBlockedEvent(
                                        host = host,
                                        pageHost = pageHost.orEmpty(),
                                        providerLabel = providerLabel
                                    )
                                    livePersistent.onDnsBlocked()
                                    val dnsDecision = BlockDecision(BlockerCategory.MALWARE, "dns:$providerLabel", host)
                                    view?.post {
                                        if (session.isDestroyed) return@post
                                        session.blockedSecurityTarget = reqUrl to dnsDecision
                                        session.currentDisplayUrl = reqUrl
                                        session.isLoading = false
                                        session.hasPageCommitted = true
                                        session.pageUrlRef.set(reqUrl)
                                        session.pageHostRef.set(host)
                                        if (isCurrentTab()) {
                                            ui()?.onSecurityBlockedUi(reqUrl, dnsDecision, host)
                                        }
                                    }
                                    return ContentBlockerEngine.buildDnsBlockedHtmlResponse(host, providerLabel)
                                }
                            }
                        } else if (host != pageHost) {
                            val resolved = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                ?: WebViewDnsResolver.resolveHostWithBriefWait(
                                    host = host,
                                    provider = provider,
                                    customDns = customDns,
                                    timeoutMs = 450L
                                )
                            if (resolved != null) {
                                if (session.lastReportedHostRef.get() == null && (resolved.ips.isNotEmpty() || resolved.isBlocked)) {
                                    session.lastReportedHostRef.set(host)
                                    livePersistent.onHostResolved(host, resolved.ips.firstOrNull(), resolved.latencyMs)
                                }
                                if (resolved.isBlocked) {
                                    ContentBlockerEngine.recordDnsBlockedEvent(
                                        host = host,
                                        pageHost = pageHost.orEmpty(),
                                        providerLabel = customDns?.name ?: provider.label
                                    )
                                    livePersistent.onDnsBlocked()
                                    val type = inferredType ?: ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
                                    return WebViewAdBlocker.blockedResponse(reqUrl, type)
                                }
                            } else {
                                WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                            }
                        }
                    }

                    if (!request.isForMainFrame && liveCfg.mediaGrabberEnabled && liveCfg.pageMediaSniffingEnabled) {
                        val pageContextUrl = session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                        val itemTitleHint = session.pageTitle.takeIf { it.isNotBlank() }
                        PageMediaSniffer.classifyMediaResource(
                            url = reqUrl,
                            titleHint = itemTitleHint,
                            requestHeaders = request.requestHeaders
                        )?.let { mediaItem ->
                            mergeAndNotifyMediaItems(
                                rawItems = listOf(mediaItem),
                                pageContextUrl = pageContextUrl,
                                notifyIfWishlistFound = false
                            )
                        }
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    if (session.isDestroyed) return
                    if (isInternalErrorUrl(url)) return
                    com.example.proxy.ProxyManager.ensureWebViewProxyApplied()
                    val isCurrentTabNow = isCurrentTab()
                    val currentBlockedUrl = session.blockedSecurityTarget?.first
                    if (currentBlockedUrl != null && !url.isNullOrBlank() && url != currentBlockedUrl) {
                        session.blockedSecurityTarget = null
                    }
                    session.isLoading = true
                    session.pageError = null
                    session.lastTlsError = null
                    session.lastTlsCertificate = null
                    session.clearPendingClientPrompts()
                    if (isCurrentTabNow && session.blockedSecurityTarget == null) {
                        view?.visibility = View.VISIBLE
                    }
                    val startedPageKey = SystemWebViewEngine.normalizePreviewPageKey(url)
                    if (session.pendingBackForwardNav &&
                        startedPageKey.isNotBlank() &&
                        session.pendingBackForwardTargetKey != null &&
                        startedPageKey != session.pendingBackForwardTargetKey
                    ) {
                        session.clearBackForwardPending()
                        session.pendingRestoreScrollY = 0
                    }
                    val previewPageChanged = startedPageKey.isNotBlank() &&
                        (session.pendingBackForwardPreviewUpdate ||
                            (session.previewCapturedPageKey != null &&
                                !SystemWebViewEngine.areSamePreviewPageIgnoreQuery(session.previewCapturedPageKey, startedPageKey)))
                    if (startedPageKey.isNotBlank() &&
                        (previewPageChanged ||
                            session.previewLockedForCurrentPage ||
                            session.lastPreviewProgressCaptured > 0)
                    ) {
                        session.previewCapturedPageKey = null
                        session.previewLockedForCurrentPage = false
                        session.resetPreviewSnapshotCycle()
                        session.previewCaptureGeneration++
                        session.lastPreviewProgressCaptured = 0
                        session.previewPendingProgress = 0
                        session.previewRetryCount = 0
                        if (previewPageChanged) {
                            persistent()?.onInvalidateTabPreview(tabKey)
                        }
                    }
                    val pageChangedFromCommitted = url != null && url != session.lastCommittedUrlRef.get()
                    if (pageChangedFromCommitted) {
                        session.navigationGeneration.incrementAndGet()
                        session.hasPageCommitted = false
                        session.progress = 0f
                        session.pageLoadStartedAtMs = SystemClock.elapsedRealtime()
                        session.lastKnownMediaPlaying = false
                        session.lastKnownVideoPlaying = false
                        session.lastAutoMediaScanUrl = null
                        session.lastSmartCacheCaptureKey = null
                        session.lastSmartCacheCaptureMs = 0L
                        pool.sniffedMediaByTab.remove(tabKey)
                        if (isCurrentTabNow) {
                            ui()?.onPageMediaSheetItemsUpdatedUi(emptyList())
                            ui()?.onVideoWakeLockChanged(isVideoPlaying = false, isMediaPlaying = false)
                        }
                    }
                    url?.let {
                        session.currentDisplayUrl = it
                        session.pageUrlRef.set(it)
                    }
                    session.clearUnresponsiveRenderer()
                    val startedTargetUrl = url ?: session.currentDisplayUrl
                    SystemWebViewEngine.updateActivePageUrl(startedTargetUrl)
                    val startedHost = runCatching { Uri.parse(startedTargetUrl).host?.lowercase() }.getOrNull()
                    val previousHost = session.pageHostRef.get()?.lowercase()
                    val hostChanged = startedHost != null && startedHost != previousHost
                    if (hostChanged) {
                        session.siteThemeColorArgb = null
                        session.pageBackgroundColorArgb = null
                    }
                    if (url != null) {
                        session.pageHostRef.set(runCatching { Uri.parse(url).host }.getOrNull())
                    }
                    val liveCfgAtStart = cfg()
                    val preferredSchemeAtStart = resolvePreferredColorScheme(liveCfgAtStart)
                    session.preferredColorScheme = preferredSchemeAtStart
                    val earlySchemeJs = if (preferredSchemeAtStart != null) {
                        "try{window.__browsonForcedColorScheme='$preferredSchemeAtStart';if(typeof window.__browsonNotifySchemeListeners==='function'){window.__browsonNotifySchemeListeners();}}catch(e){}"
                    } else {
                        "try{window.__browsonForcedColorScheme=null;}catch(e){}"
                    }
                    val flagsJs = buildString {
                        append(
                            SystemWebViewEngine.buildRuntimeFlagsSyncJs(
                                antiTrackingStrict = liveCfgAtStart?.antiTrackingStrictEnabled == true,
                                loginCaptureEnabled = liveCfgAtStart?.isIncognitoMode != true && liveCfgAtStart?.saveLoginDetailsEnabled != false,
                                dataSavingEnabled = liveCfgAtStart?.dataSavingEnabled == true,
                                mediaSniffingEnabled = liveCfgAtStart?.mediaGrabberEnabled == true && liveCfgAtStart.pageMediaSniffingEnabled
                            )
                        ).append('\n')
                        append(earlySchemeJs)
                    }
                    val hasDocStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                    if (!hasDocStartScript) {
                        runCatching {
                            view?.evaluateJavascript(SystemWebViewEngine.buildColorSchemeHookJs(), null)
                        }
                    }
                    if (YouTubeAdBlocker.isYouTubePage(startedTargetUrl)) {
                        SystemWebViewEngine.warmUpYouTubeHosts()
                        val ytBgAllowed = liveCfgAtStart?.youtubeBackgroundPlayAllowed ?: true
                        val ytStartJs = buildString {
                            append(flagsJs).append('\n')
                            if (!hasDocStartScript) {
                                append(SystemWebViewEngine.buildAntiTrackingFingerprintGuardJs()).append('\n')
                                append(com.example.network.DataSavingOptimizer.buildDataSavingJs()).append('\n')
                                append(SystemWebViewEngine.buildMediaPlaybackPolicyJs()).append('\n')
                            }
                            append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                            append(SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(ytBgAllowed)).append('\n')
                            YouTubeAdBlocker.buildYouTubeAdBlockJs(startedTargetUrl)?.let { append(it).append('\n') }
                            SystemWebViewEngine.buildYouTubeLayoutFixJs(startedTargetUrl)?.let { append(it).append('\n') }
                            YouTubeAudioModeScript.buildAudioModeJs(startedTargetUrl)?.let { append(it).append('\n') }
                        }
                        if (ytStartJs.isNotEmpty()) {
                            runCatching { view?.evaluateJavascript(ytStartJs, null) }
                        }
                    } else {
                        runCatching {
                            val bgAllowed = liveCfgAtStart?.youtubeBackgroundPlayAllowed ?: true
                            val startJs = buildString {
                                append(flagsJs).append('\n')
                                if (!hasDocStartScript) {
                                    append(SystemWebViewEngine.buildAntiTrackingFingerprintGuardJs()).append('\n')
                                    append(com.example.network.DataSavingOptimizer.buildDataSavingJs()).append('\n')
                                    append(SystemWebViewEngine.buildFullscreenObserverJs()).append('\n')
                                    append(SystemWebViewEngine.buildMediaPlaybackPolicyJs()).append('\n')
                                    append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                }
                                append(SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(bgAllowed))
                            }
                            view?.evaluateJavascript(startJs, null)
                        }
                    }
                    url?.let {
                        persistent()?.dispatchNavigationUpdate(
                            sourceTabId = tabKey,
                            navUrl = it,
                            navTitle = view?.title,
                            canBack = view?.canGoBack() == true,
                            canFwd = view?.canGoForward() == true,
                            recordHistory = false
                        )
                    }
                    if (isCurrentTabNow) {
                        ui()?.apply {
                            setCurrentCommittedTab(tabKey)
                            onPageStartedUi(
                                url = url,
                                host = session.pageHostRef.get(),
                                hostChanged = hostChanged,
                                pageChangedFromCommitted = pageChangedFromCommitted
                            )
                        }
                        if (pageChangedFromCommitted) {
                            persistent()?.onBarsVisibilityChange(true)
                        }
                    }
                }

                override fun onPageCommitVisible(view: WebView?, url: String?) {
                    super.onPageCommitVisible(view, url)
                    if (session.isDestroyed) return
                    if (isInternalErrorUrl(url)) return
                    val liveCfg = cfg()
                    val isCurrentTabNow = isCurrentTab()
                    session.hasPageCommitted = true
                    url?.let {
                        session.currentDisplayUrl = it
                        session.lastCommittedUrlRef.set(it)
                        session.pageUrlRef.set(it)
                        session.pageHostRef.set(runCatching { Uri.parse(it).host }.getOrNull())
                    }
                    if (isCurrentTabNow) {
                        ui()?.apply {
                            setCurrentCommittedTab(tabKey)
                            onPageCommitVisibleUi(url, tabKey)
                        }
                    }
                    val targetUrl = url ?: session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                    val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                    val adBlock = liveCfg?.adBlockEnabled ?: true
                    val webZoom = liveCfg?.webZoomPercent ?: 100
                    val pinchZoom = liveCfg?.pinchToZoomEnabled ?: true
                    val hasDocStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                    runCatching {
                        val batchedCommitJs = buildString {
                            append(
                                SystemWebViewEngine.buildRuntimeFlagsSyncJs(
                                    antiTrackingStrict = liveCfg?.antiTrackingStrictEnabled == true,
                                    loginCaptureEnabled = liveCfg?.isIncognitoMode != true && liveCfg?.saveLoginDetailsEnabled != false,
                                    dataSavingEnabled = liveCfg?.dataSavingEnabled == true,
                                    mediaSniffingEnabled = liveCfg?.mediaGrabberEnabled == true && liveCfg.pageMediaSniffingEnabled
                                )
                            ).append('\n')
                            if (inYouTube) {
                                append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                append(
                                    SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(
                                        liveCfg?.youtubeBackgroundPlayAllowed ?: true
                                    )
                                ).append('\n')
                                YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { append(it).append('\n') }
                            } else {
                                if (!hasDocStartScript) {
                                    append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                }
                                append(
                                    SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(
                                        liveCfg?.youtubeBackgroundPlayAllowed ?: true
                                    )
                                ).append('\n')
                                val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: adBlock
                                if (blockAdsHere && !SystemWebViewEngine.isPureBenchmarkHost(targetUrl)) {
                                    append(WebViewAdBlocker.COSMETIC_FILTER_JS).append('\n')
                                }
                                if (blockAdsHere) {
                                    ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { append(it).append('\n') }
                                }
                            }
                            SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { append(it).append('\n') }
                            YouTubeAudioModeScript.buildAudioModeJs(targetUrl)?.let { append(it).append('\n') }
                            if (!hasDocStartScript) {
                                append(SystemWebViewEngine.buildAntiTrackingFingerprintGuardJs()).append('\n')
                                append(com.example.network.DataSavingOptimizer.buildDataSavingJs()).append('\n')
                                append(SystemWebViewEngine.buildNestedScrollDetectorJs()).append('\n')
                                append(SystemWebViewEngine.buildFullscreenObserverJs()).append('\n')
                                append(SystemWebViewEngine.buildMediaPlaybackPolicyJs()).append('\n')
                                append(VIDEO_PLAYBACK_OBSERVER_JS).append('\n')
                            }
                            val textWrapEnabled = liveCfg?.textWrapEnabled == true
                            if (textWrapEnabled) {
                                session.hasInjectedTextWrapCss = true
                                append(SystemWebViewEngine.buildTextWrapJs(true)).append('\n')
                            } else if (session.hasInjectedTextWrapCss) {
                                session.hasInjectedTextWrapCss = false
                                append(SystemWebViewEngine.buildTextWrapJs(false)).append('\n')
                            }
                            append(SystemWebViewEngine.buildWebZoomJs(webZoom, pinchZoom))
                        }
                        view?.evaluateJavascript(batchedCommitJs, null)
                    }
                    applyCustomHiddenCssNow(view, targetUrl)
                    extractAndApplySiteThemeColor(view)
                    scanAndApplyWebpageTheme(view)
                    if (!inYouTube &&
                        !SystemWebViewEngine.isPureBenchmarkHost(targetUrl) &&
                        session.blockedSecurityTarget == null &&
                        ContentBlockerEngine.state.value.adultBlockerEnabled
                    ) {
                        runCatching {
                            view?.evaluateJavascript(AdultContentBlocker.buildMetadataProbeJs()) { rawMeta ->
                                if (session.isDestroyed || session.blockedSecurityTarget != null) {
                                    return@evaluateJavascript
                                }
                                ContentBlockerEngine.inspectPageMetadataAndBlockIfAdult(targetUrl, rawMeta)?.let { adultDecision ->
                                    persistent()?.onAdBlocked()
                                    view.post {
                                        if (session.isDestroyed) return@post
                                        runCatching { view.stopLoading() }
                                        view.visibility = View.INVISIBLE
                                        session.blockedSecurityTarget = targetUrl to adultDecision
                                        session.isLoading = false
                                        session.hasPageCommitted = true
                                        if (isCurrentTab()) {
                                            ui()?.onSecurityBlockedUi(targetUrl, adultDecision, adultDecision.matchedHost)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (liveCfg?.mediaGrabberEnabled == true && liveCfg.pageMediaSniffingEnabled && isMediaGrabberWishlisted(targetUrl, liveCfg)) {
                        runDomMediaScanForSession(
                            wv = view,
                            pageTitleSnapshot = session.pageTitle.ifBlank { view?.title ?: targetUrl },
                            targetUrlSnapshot = targetUrl,
                            notifyIfWishlistFound = true
                        )
                    }
                    if (session.pendingBackForwardPreviewUpdate) {
                        session.previewCapturedPageKey = null
                        session.previewLockedForCurrentPage = false
                        session.resetPreviewSnapshotCycle()
                        session.lastPreviewProgressCaptured = 0
                        session.previewPendingProgress = 0
                        session.previewRetryCount = 0
                        session.previewCaptureGeneration++
                        persistent()?.onInvalidateTabPreview(tabKey)
                    }
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    if (session.isDestroyed) return
                    if (isInternalErrorUrl(url)) return
                    val liveCfg = cfg()
                    val isCurrentTabNow = isCurrentTab()
                    val targetUrl = url ?: session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                    val previousHistoryUrl = session.lastHistoryUrlRef.getAndSet(targetUrl)
                    val isPureBenchmarkNow = SystemWebViewEngine.isPureBenchmarkHost(targetUrl)
                    val baseChanged = if (isPureBenchmarkNow) {
                        targetUrl.substringBefore('#') != previousHistoryUrl?.substringBefore('#')
                    } else {
                        PageMediaSniffer.normalizeMediaPageKey(targetUrl) !=
                            PageMediaSniffer.normalizeMediaPageKey(previousHistoryUrl)
                    }

                    url?.let {
                        session.currentDisplayUrl = it
                        session.pageUrlRef.set(it)
                        session.pageHostRef.set(runCatching { Uri.parse(it).host }.getOrNull())
                        SystemWebViewEngine.updateActivePageUrl(it)
                    }
                    view?.title?.takeUnless { isBlankOrAboutBlank(it) }?.let { session.pageTitle = it }

                    if (url != null) {
                        val nowMs = SystemClock.uptimeMillis()
                        val shouldNotifyUi = baseChanged ||
                            (nowMs - session.lastSpaNavUpdateMs.get()) >= 200L
                        if (shouldNotifyUi) {
                            session.lastSpaNavUpdateMs.set(nowMs)
                            persistent()?.dispatchNavigationUpdate(
                                sourceTabId = tabKey,
                                navUrl = url,
                                navTitle = view?.title,
                                canBack = view?.canGoBack() == true,
                                canFwd = view?.canGoForward() == true,
                                recordHistory = false
                            )
                        }
                        if (isCurrentTabNow) {
                            ui()?.onHistoryUrlUpdatedUi(url, shouldNotifyUi)
                        }
                        if (baseChanged) {
                            session.lastAutoMediaScanUrl = null
                            val spaRouteChanged = !isReload && hasSpaRouteOrEpisodeChanged(previousHistoryUrl, targetUrl)
                            if (spaRouteChanged) {
                                session.navigationGeneration.incrementAndGet()
                                pool.sniffedMediaByTab.remove(tabKey)
                                if (isCurrentTabNow) {
                                    ui()?.onPageMediaSheetItemsUpdatedUi(emptyList())
                                }
                                val returnedToYouTubeNonWatch = SystemWebViewEngine.isYouTubeNonWatchPageUrl(targetUrl) && (
                                    session.lastKnownMediaPlaying ||
                                        session.lastKnownVideoPlaying ||
                                        (!previousHistoryUrl.isNullOrBlank() && !SystemWebViewEngine.isYouTubeNonWatchPageUrl(previousHistoryUrl))
                                    )
                                if (returnedToYouTubeNonWatch) {
                                    session.lastKnownMediaPlaying = false
                                    session.lastKnownVideoPlaying = false
                                    pool.syncKeepVisibleForSession(session, false)
                                    view?.evaluateJavascript(SystemWebViewEngine.buildForcePauseMediaJs(), null)
                                    if (isCurrentTabNow) {
                                        ui()?.onVideoWakeLockChanged(isVideoPlaying = false, isMediaPlaying = false)
                                        if (bridge()?.ui != null) {
                                            persistent()?.onVideoPlaybackChanged(false)
                                        }
                                    }
                                    val clearedTitle = session.pageTitle.ifBlank { view?.title ?: targetUrl }
                                    persistent()?.onTabMediaPlaybackChanged(
                                        tabId = tabKey,
                                        playing = false,
                                        pageUrl = targetUrl,
                                        pageTitle = clearedTitle,
                                        isShortsHint = false
                                    )
                                    com.example.media.BackgroundYouTubeMediaHost.onSessionMediaStateReported(
                                        context = appContext,
                                        tabId = tabKey,
                                        playing = false,
                                        pageUrl = targetUrl,
                                        pageTitle = clearedTitle,
                                        isShortsHint = false
                                    )
                                } else {
                                    view?.evaluateJavascript(
                                        "try{if(typeof window.__browsonRefreshVideoWakeLock==='function'){window.__browsonRefreshVideoWakeLock();}}catch(e){}",
                                        null
                                    )
                                }
                            }
                            if (isMediaGrabberBlacklisted(targetUrl, liveCfg)) {
                                pool.sniffedMediaByTab.remove(tabKey)
                                if (isCurrentTabNow) {
                                    ui()?.onPageMediaSheetItemsUpdatedUi(emptyList())
                                }
                            }
                            val spaNavGen = session.navigationGeneration.get()
                            view?.postDelayed({
                                if (!session.isDestroyed && session.navigationGeneration.get() == spaNavGen) {
                                    scanAndApplyWebpageTheme(view)
                                }
                            }, 250L)
                            scheduleStaggeredMediaScans(
                                wv = view,
                                targetUrl = targetUrl,
                                delaysMs = longArrayOf(350L, 1100L, 2200L, 3800L)
                            )
                        }
                    }
                    val historyPageKey = url?.let { SystemWebViewEngine.normalizePreviewPageKey(it) }.orEmpty()
                    val spaPreviewChanged = baseChanged &&
                        historyPageKey.isNotBlank() &&
                        (session.previewCapturedPageKey == null ||
                            !SystemWebViewEngine.areSamePreviewPageIgnoreQuery(session.previewCapturedPageKey, historyPageKey))
                    if (url != null &&
                        historyPageKey.isNotBlank() &&
                        (session.pendingBackForwardPreviewUpdate || spaPreviewChanged)
                    ) {
                        session.previewCapturedPageKey = null
                        session.previewLockedForCurrentPage = false
                        session.resetPreviewSnapshotCycle()
                        session.lastPreviewProgressCaptured = 0
                        session.previewPendingProgress = 0
                        session.previewRetryCount = 0
                        session.previewCaptureGeneration++
                        if (session.pendingBackForwardPreviewUpdate || baseChanged) {
                            persistent()?.onInvalidateTabPreview(tabKey)
                        }
                        scheduleSinglePreviewSnapshot(
                            view = view,
                            rawUrl = url,
                            forceDynamicDelay = true
                        )
                    }
                    if (baseChanged && targetUrl != previousHistoryUrl) {
                        val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                        runCatching {
                            if (inYouTube) {
                                val ytBgJs = buildString {
                                    append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                    append(
                                        SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(
                                            liveCfg?.youtubeBackgroundPlayAllowed ?: true
                                        )
                                    )
                                }
                                view?.evaluateJavascript(ytBgJs, null)
                                YouTubeAdBlocker.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastAdJs ->
                                    view?.evaluateJavascript(ytFastAdJs) { res ->
                                        if (res != "\"1\"" && res != "1" && !session.isDestroyed) {
                                            YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                                runCatching { view.evaluateJavascript(ytAdJs, null) }
                                            }
                                        }
                                    }
                                }
                            } else {
                                ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                    view?.evaluateJavascript(cosmeticJs, null)
                                }
                            }
                            SystemWebViewEngine.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastLayoutJs ->
                                view?.evaluateJavascript(ytFastLayoutJs) { res ->
                                    if (res != "\"1\"" && res != "1" && !session.isDestroyed) {
                                        SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                            runCatching { view.evaluateJavascript(ytJs, null) }
                                        }
                                        YouTubeAudioModeScript.buildAudioModeJs(targetUrl)?.let { amJs ->
                                            runCatching { view.evaluateJavascript(amJs, null) }
                                        }
                                    }
                                }
                            }
                            if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                val batchedObserversJs = buildString {
                                    append(SystemWebViewEngine.buildNestedScrollDetectorJs()).append('\n')
                                    append(SystemWebViewEngine.buildFullscreenObserverJs())
                                }
                                view?.evaluateJavascript(batchedObserversJs, null)
                            }
                            val webZoom = liveCfg?.webZoomPercent ?: 100
                            val pinchZoom = liveCfg?.pinchToZoomEnabled ?: true
                            if (webZoom != 100 || !pinchZoom) {
                                view?.evaluateJavascript(
                                    SystemWebViewEngine.buildWebZoomJs(webZoom, pinchZoom),
                                    null
                                )
                            }
                        }
                        applyCustomHiddenCssNow(view, targetUrl)
                        if (liveCfg?.isIncognitoMode != true && liveCfg?.keepWebsitesLoggedIn != false) {
                            SystemWebViewEngine.flushCookies()
                        }
                        if (isCurrentTabNow) {
                            ui()?.onAutofillBarDismissedUi(false)
                            injectLoginScriptsAndDetectAutofill(view, targetUrl)
                        }
                        val prevHistoryHost = runCatching { previousHistoryUrl?.let { Uri.parse(it).host?.lowercase() } }.getOrNull()
                        val currHistoryHost = runCatching { Uri.parse(targetUrl).host?.lowercase() }.getOrNull()
                        val sameHostHistoryUpdate = prevHistoryHost != null && prevHistoryHost == currHistoryHost
                        if (!sameHostHistoryUpdate || session.siteThemeColorArgb == null || (view?.scrollY ?: 0) <= 16) {
                            extractAndApplySiteThemeColor(view, allowOverwriteOnScroll = !sameHostHistoryUpdate)
                        }
                        if (liveCfg?.isIncognitoMode != true && view != null) {
                            val smartEnabled = liveCfg?.smartCacheEnabled == true
                            val (historyUrls, currentIdx) = SmartCacheManager.extractHistoryUrlsAndIndex(view)
                            if (historyUrls.isNotEmpty() && currentIdx in historyUrls.indices) {
                                val window = SmartCacheManager.computeSmartWindow(
                                    historyUrls,
                                    currentIdx,
                                    smartCacheEnabled = smartEnabled
                                )
                                SystemWebViewEngine.engineIoScope.launch(Dispatchers.IO) {
                                    SmartCacheManager.pruneTabWindow(appContext, tabKey, window)
                                }
                                val cacheUrlKey = SmartCacheManager.normalizeCacheUrlKey(targetUrl)
                                val nowCaptureMs = SystemClock.uptimeMillis()
                                if (!session.isLoading && cacheUrlKey != null &&
                                    (session.lastSmartCacheCaptureKey != cacheUrlKey ||
                                        nowCaptureMs - session.lastSmartCacheCaptureMs > 8_000L)
                                ) {
                                    session.lastSmartCacheCaptureKey = cacheUrlKey
                                    session.lastSmartCacheCaptureMs = nowCaptureMs
                                    val cacheNavGen = session.navigationGeneration.get()
                                    view.postDelayed({
                                        if (!session.isDestroyed && session.navigationGeneration.get() == cacheNavGen) {
                                            runCatching {
                                                view.evaluateJavascript(SmartCacheManager.buildCaptureSnapshotJs()) { jsRaw ->
                                                    val latestSmart = cfg()?.smartCacheEnabled ?: true
                                                    val latestIncog = cfg()?.isIncognitoMode ?: false
                                                    SystemWebViewEngine.engineIoScope.launch(Dispatchers.IO) {
                                                        SmartCacheManager.saveSnapshotFromJsResult(
                                                            context = appContext,
                                                            tabId = tabKey,
                                                            jsResult = jsRaw,
                                                            historyUrls = historyUrls,
                                                            currentIndex = currentIdx,
                                                            isIncognito = latestIncog,
                                                            smartCacheEnabled = latestSmart
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }, 250L)
                                }
                            }
                        }
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    if (session.isDestroyed) return
                    if (isInternalErrorUrl(url)) return
                    val liveCfg = cfg()
                    val isCurrentTabNow = isCurrentTab()
                    session.isLoading = false
                    session.hasPageCommitted = true
                    com.example.proxy.ProxyManager.resetProxyAuthRetries()
                    url?.let {
                        session.currentDisplayUrl = it
                        session.lastCommittedUrlRef.set(it)
                        session.pageUrlRef.set(it)
                        session.pageHostRef.set(runCatching { Uri.parse(it).host }.getOrNull())
                    }
                    view?.title?.takeUnless { isBlankOrAboutBlank(it) }?.let { session.pageTitle = it }

                    url?.let {
                        persistent()?.dispatchNavigationUpdate(
                            sourceTabId = tabKey,
                            navUrl = it,
                            navTitle = view?.title,
                            canBack = view?.canGoBack() == true,
                            canFwd = view?.canGoForward() == true,
                            recordHistory = true
                        )
                    }
                    if (isCurrentTabNow) {
                        ui()?.apply {
                            setCurrentCommittedTab(tabKey)
                            onPageFinishedUi(url, view?.title, tabKey)
                        }
                    }
                    val targetUrl = url ?: session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                    val isPureBenchmark = SystemWebViewEngine.isPureBenchmarkHost(targetUrl)
                    val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                    val adBlock = liveCfg?.adBlockEnabled ?: true
                    val webZoom = liveCfg?.webZoomPercent ?: 100
                    val pinchZoom = liveCfg?.pinchToZoomEnabled ?: true
                    runCatching {
                        if (inYouTube) {
                            val ytBgJs = buildString {
                                append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                append(
                                    SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(
                                        liveCfg?.youtubeBackgroundPlayAllowed ?: true
                                    )
                                )
                            }
                            view?.evaluateJavascript(ytBgJs, null)
                            YouTubeAdBlocker.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastAdJs ->
                                view?.evaluateJavascript(ytFastAdJs) { res ->
                                    if (res != "\"1\"" && res != "1" && !session.isDestroyed) {
                                        YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                            runCatching { view.evaluateJavascript(ytAdJs, null) }
                                        }
                                    }
                                }
                            }
                            SystemWebViewEngine.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastLayoutJs ->
                                view?.evaluateJavascript(ytFastLayoutJs) { res ->
                                    if (res != "\"1\"" && res != "1" && !session.isDestroyed) {
                                        SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                            runCatching { view.evaluateJavascript(ytJs, null) }
                                        }
                                        YouTubeAudioModeScript.buildAudioModeJs(targetUrl)?.let { amJs ->
                                            runCatching { view.evaluateJavascript(amJs, null) }
                                        }
                                    }
                                }
                            }
                        }
                        val hasDocStartScript = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
                        val batchedFinishJs = buildString {
                            append(
                                SystemWebViewEngine.buildRuntimeFlagsSyncJs(
                                    antiTrackingStrict = liveCfg?.antiTrackingStrictEnabled == true,
                                    loginCaptureEnabled = liveCfg?.isIncognitoMode != true && liveCfg?.saveLoginDetailsEnabled != false,
                                    dataSavingEnabled = liveCfg?.dataSavingEnabled == true,
                                    mediaSniffingEnabled = liveCfg?.mediaGrabberEnabled == true && liveCfg.pageMediaSniffingEnabled
                                )
                            ).append('\n')
                            if (!inYouTube) {
                                val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: adBlock
                                if (blockAdsHere && !isPureBenchmark) {
                                    append(WebViewAdBlocker.COSMETIC_FILTER_JS).append('\n')
                                }
                                if (blockAdsHere) {
                                    ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { append(it).append('\n') }
                                }
                            }
                            if (!hasDocStartScript) {
                                append(SystemWebViewEngine.buildAntiTrackingFingerprintGuardJs()).append('\n')
                                append(com.example.network.DataSavingOptimizer.buildDataSavingJs()).append('\n')
                                append(SystemWebViewEngine.buildNestedScrollDetectorJs()).append('\n')
                                append(SystemWebViewEngine.buildFullscreenObserverJs()).append('\n')
                                append(VIDEO_PLAYBACK_OBSERVER_JS).append('\n')
                                append(SystemWebViewEngine.buildMediaPlaybackPolicyJs()).append('\n')
                                append(SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()).append('\n')
                                append(BlobDownloadHelper.buildDocumentStartBlobHookJs()).append('\n')
                                append(SystemWebViewEngine.buildLinkTapHelperJs()).append('\n')
                            }
                            if (!inYouTube) {
                                append(
                                    SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(
                                        liveCfg?.youtubeBackgroundPlayAllowed ?: true
                                    )
                                ).append('\n')
                            }
                            val resolvedTheme = resolveDesiredCssTheme(liveCfg)
                            session.preferredColorScheme = resolvedTheme.preferredColorScheme
                            if (resolvedTheme.cssMode != WebpageCssThemeMode.NONE) {
                                session.hasInjectedThemeCss = true
                                append(
                                    SystemWebViewEngine.buildWebpageThemeCssJs(
                                        mode = resolvedTheme.cssMode,
                                        skipDarkIfAlreadyDark = resolvedTheme.skipDarkIfAlreadyDark,
                                        useInvertFallback = resolvedTheme.useInvertFallback
                                    )
                                ).append('\n')
                            } else if (session.hasInjectedThemeCss) {
                                session.hasInjectedThemeCss = false
                                append(SystemWebViewEngine.buildWebpageThemeCssJs(WebpageCssThemeMode.NONE)).append('\n')
                            }
                            val textWrapEnabled = liveCfg?.textWrapEnabled == true
                            if (textWrapEnabled) {
                                session.hasInjectedTextWrapCss = true
                                append(SystemWebViewEngine.buildTextWrapJs(true)).append('\n')
                            } else if (session.hasInjectedTextWrapCss) {
                                session.hasInjectedTextWrapCss = false
                                append(SystemWebViewEngine.buildTextWrapJs(false)).append('\n')
                            }
                            append(SystemWebViewEngine.buildWebZoomJs(webZoom, pinchZoom))
                        }
                        view?.evaluateJavascript(batchedFinishJs, null)
                    }
                    applyCustomHiddenCssNow(view, targetUrl)
                    if (liveCfg?.siteThemeColorBarEnabled == true) {
                        extractAndApplySiteThemeColor(view)
                    }
                    scanAndApplyWebpageTheme(view, applyCss = false)
                    val adultFinishNavGen = session.navigationGeneration.get()
                    if (!inYouTube &&
                        !isPureBenchmark &&
                        session.blockedSecurityTarget == null &&
                        ContentBlockerEngine.state.value.adultBlockerEnabled
                    ) {
                        val runAdultContentScan = {
                            if (!session.isDestroyed &&
                                session.blockedSecurityTarget == null &&
                                session.navigationGeneration.get() == adultFinishNavGen &&
                                ContentBlockerEngine.state.value.adultBlockerEnabled
                            ) {
                                runCatching {
                                    view?.evaluateJavascript(AdultContentBlocker.buildMetadataProbeJs()) { rawMeta ->
                                        if (session.isDestroyed ||
                                            session.blockedSecurityTarget != null ||
                                            session.navigationGeneration.get() != adultFinishNavGen
                                        ) {
                                            return@evaluateJavascript
                                        }
                                        ContentBlockerEngine.inspectPageMetadataAndBlockIfAdult(targetUrl, rawMeta)?.let { adultDecision ->
                                            persistent()?.onAdBlocked()
                                            view.post {
                                                if (session.isDestroyed ||
                                                    session.navigationGeneration.get() != adultFinishNavGen
                                                ) {
                                                    return@post
                                                }
                                                runCatching { view.stopLoading() }
                                                view.visibility = View.INVISIBLE
                                                session.blockedSecurityTarget = targetUrl to adultDecision
                                                session.isLoading = false
                                                session.hasPageCommitted = true
                                                if (isCurrentTab()) {
                                                    ui()?.onSecurityBlockedUi(targetUrl, adultDecision, adultDecision.matchedHost)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        runAdultContentScan()
                        view?.postDelayed({ runAdultContentScan() }, 1200L)
                    }
                    val finishNavGen = session.navigationGeneration.get()
                    if (liveCfg?.mediaGrabberEnabled == true &&
                        liveCfg.pageMediaSniffingEnabled &&
                        !isMediaGrabberBlacklisted(targetUrl, liveCfg) &&
                        !isPureBenchmark
                    ) {
                        runDomMediaScanForSession(
                            wv = view,
                            pageTitleSnapshot = session.pageTitle.ifBlank { view?.title ?: targetUrl },
                            targetUrlSnapshot = targetUrl,
                            notifyIfWishlistFound = true
                        )
                        scheduleStaggeredMediaScans(
                            wv = view,
                            targetUrl = targetUrl,
                            delaysMs = longArrayOf(700L, 1800L)
                        )
                    }
                    view?.postDelayed({
                        if (!session.isDestroyed && session.navigationGeneration.get() == finishNavGen) {
                            val delayedCfg = cfg()
                            if (delayedCfg?.siteThemeColorBarEnabled == true) {
                                extractAndApplySiteThemeColor(view, allowOverwriteOnScroll = false)
                            }
                            val delayedTheme = resolveDesiredCssTheme(delayedCfg)
                            if (delayedTheme.cssMode != WebpageCssThemeMode.NONE || session.hasInjectedThemeCss) {
                                scanAndApplyWebpageTheme(view)
                            }
                        }
                    }, 450L)
                    if (liveCfg?.isIncognitoMode != true && liveCfg?.keepWebsitesLoggedIn != false) {
                        SystemWebViewEngine.flushCookies()
                    }
                    if (isCurrentTabNow) {
                        injectLoginScriptsAndDetectAutofill(view, targetUrl)
                    }
                    scheduleSinglePreviewSnapshot(
                        view = view,
                        rawUrl = targetUrl,
                        progressOverride = 100,
                        isPageFinished = true
                    )

                    val incog = liveCfg?.isIncognitoMode == true
                    val smartEnabled = liveCfg?.smartCacheEnabled == true
                    view?.settings?.cacheMode = if (incog) {
                        WebSettings.LOAD_NO_CACHE
                    } else {
                        WebSettings.LOAD_DEFAULT
                    }
                    val finishedPageKey = SystemWebViewEngine.normalizePreviewPageKey(targetUrl)
                    val bfTargetKey = session.pendingBackForwardTargetKey
                    val bfMatchesFinished = bfTargetKey == null ||
                        (finishedPageKey.isNotBlank() && bfTargetKey == finishedPageKey)
                    val restoreScrollY = when {
                        session.pendingBackForwardNav && bfMatchesFinished -> session.pendingBackForwardScrollY
                        session.pendingRestoreScrollY > 0 -> session.pendingRestoreScrollY
                        else -> 0
                    }
                    session.pendingRestoreScrollY = 0
                    session.clearBackForwardPending()
                    if (restoreScrollY > 0 && view != null) {
                        val restoreJs = SmartCacheManager.buildRestoreScrollJs(restoreScrollY)
                        val touchGenAtFinish = userTouchGen
                        view.postDelayed({
                            if (!session.isDestroyed &&
                                session.navigationGeneration.get() == finishNavGen &&
                                !activePointerDown &&
                                userTouchGen == touchGenAtFinish &&
                                view.scrollY < 4
                            ) {
                                view.scrollTo(0, restoreScrollY)
                                if (view.scrollY < 4) {
                                    runCatching { view.evaluateJavascript(restoreJs, null) }
                                }
                            }
                        }, 120L)
                    }
                    if (!incog && view != null) {
                        val (historyUrls, currentIdx) = SmartCacheManager.extractHistoryUrlsAndIndex(view)
                        if (historyUrls.isNotEmpty() && currentIdx in historyUrls.indices) {
                            val window = SmartCacheManager.computeSmartWindow(
                                historyUrls,
                                currentIdx,
                                smartCacheEnabled = smartEnabled
                            )
                            SystemWebViewEngine.engineIoScope.launch(Dispatchers.IO) {
                                SmartCacheManager.pruneTabWindow(appContext, tabKey, window)
                            }
                            val cacheUrlKey = SmartCacheManager.normalizeCacheUrlKey(targetUrl)
                            val nowCaptureMs = SystemClock.uptimeMillis()
                            if (cacheUrlKey != null &&
                                (session.lastSmartCacheCaptureKey != cacheUrlKey ||
                                    nowCaptureMs - session.lastSmartCacheCaptureMs > 8_000L)
                            ) {
                                session.lastSmartCacheCaptureKey = cacheUrlKey
                                session.lastSmartCacheCaptureMs = nowCaptureMs
                                runCatching {
                                    view.evaluateJavascript(SmartCacheManager.buildCaptureSnapshotJs()) { jsRaw ->
                                        val latestSmart = cfg()?.smartCacheEnabled ?: true
                                        val latestIncog = cfg()?.isIncognitoMode ?: false
                                        SystemWebViewEngine.engineIoScope.launch(Dispatchers.IO) {
                                            SmartCacheManager.saveSnapshotFromJsResult(
                                                context = appContext,
                                                tabId = tabKey,
                                                jsResult = jsRaw,
                                                historyUrls = historyUrls,
                                                currentIndex = currentIdx,
                                                isIncognito = latestIncog,
                                                smartCacheEnabled = latestSmart
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (!incog && session.pageError == null && session.blockedSecurityTarget == null && view != null) {
                        val saveSig = "${session.loadedNavId}|$targetUrl|${session.pageTitle}"
                        if (session.lastSavedStateSignature != saveSig) {
                            val saved = WebViewTabStateStore.saveWebViewStateAsync(
                                context = appContext,
                                tabId = tabKey,
                                isIncognito = false,
                                webView = view,
                                fallbackUrl = targetUrl
                            )
                            if (saved) {
                                session.lastSavedStateSignature = saveSig
                            }
                        }
                    }
                }

                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (session.isDestroyed) return
                    if (request?.isForMainFrame == true) {
                        val errorCode = error?.errorCode ?: ERROR_UNKNOWN
                        val rawDesc = error?.description?.toString()?.trim().orEmpty()
                        if (rawDesc.contains("ERR_ABORTED", ignoreCase = true)) {
                            return
                        }
                        if (session.blockedSecurityTarget != null || errorCode == ERROR_UNSAFE_RESOURCE) {
                            return
                        }
                        val liveCfg = cfg()
                        val incog = liveCfg?.isIncognitoMode == true
                        val reqUrl = request.url?.toString().orEmpty()
                        if (SystemWebViewEngine.shouldFallbackToHttpOnError(
                                url = reqUrl,
                                errorCode = errorCode,
                                errorDescription = rawDesc,
                                isSslError = false
                            )
                        ) {
                            val httpUrl = SystemWebViewEngine.downgradeToHttpIfPossible(reqUrl)
                            if (httpUrl != null) {
                                SystemWebViewEngine.recordHttpFallbackHost(reqUrl)
                                session.pageError = null
                                view?.post {
                                    if (!session.isDestroyed) {
                                        AppNotificationBus.show("Switched to HTTP — site does not support HTTPS")
                                        SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                            view,
                                            httpUrl,
                                            liveCfg?.antiTrackingStrictEnabled == true,
                                            resolvePreferredColorScheme(liveCfg),
                                            liveCfg?.dataSavingEnabled == true
                                        )
                                    }
                                }
                                return
                            }
                        }
                        if (!incog &&
                            session.pendingBackForwardNav &&
                            !session.forceSmartCacheServeOnce &&
                            reqUrl.isNotBlank() &&
                            SmartCacheManager.getEntryForUrl(appContext, tabKey, reqUrl) != null
                        ) {
                            session.forceSmartCacheServeOnce = true
                            view?.post {
                                if (!session.isDestroyed) {
                                    view.reload()
                                }
                            }
                            return
                        }
                        session.clearBackForwardPending()
                        view?.settings?.cacheMode = if (incog) {
                            WebSettings.LOAD_NO_CACHE
                        } else {
                            WebSettings.LOAD_DEFAULT
                        }
                        val msg = when {
                            rawDesc.contains("ERR_INTERNET_DISCONNECTED", ignoreCase = true) ->
                                "No internet connection. Turn on mobile data or Wi-Fi and try again."
                            rawDesc.contains("ERR_NAME_NOT_RESOLVED", ignoreCase = true) ||
                                rawDesc.contains("ERR_ADDRESS_UNREACHABLE", ignoreCase = true) ||
                                rawDesc.contains("ERR_CONNECTION_REFUSED", ignoreCase = true) ||
                                rawDesc.contains("ERR_CONNECTION_RESET", ignoreCase = true) ||
                                rawDesc.contains("ERR_CONNECTION_CLOSED", ignoreCase = true) ||
                                rawDesc.contains("ERR_TIMED_OUT", ignoreCase = true) ||
                                rawDesc.contains("ERR_CONNECTION_TIMED_OUT", ignoreCase = true) ||
                                rawDesc.contains("ERR_NETWORK_CHANGED", ignoreCase = true) ||
                                errorCode == ERROR_HOST_LOOKUP ||
                                errorCode == ERROR_CONNECT ||
                                errorCode == ERROR_TIMEOUT ->
                                "Could not reach this website. Check your connection or try again later."
                            else -> rawDesc.ifBlank { "Unable to load page" }
                        }
                        session.isLoading = false
                        session.hasPageCommitted = true
                        session.pageError = msg
                        if (reqUrl.isNotBlank()) {
                            session.currentDisplayUrl = reqUrl
                            session.pageUrlRef.set(reqUrl)
                            session.pageHostRef.set(runCatching { Uri.parse(reqUrl).host }.getOrNull())
                        }
                        if (isCurrentTab()) {
                            view?.visibility = View.INVISIBLE
                            ui()?.onPageErrorUi(msg, reqUrl.ifBlank { null })
                        }
                    }
                }

                override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                    if (session.isDestroyed) {
                        handler?.cancel()
                        return
                    }
                    if (session.blockedSecurityTarget != null) {
                        handler?.cancel()
                        return
                    }
                    val errUrl = error?.url.orEmpty()
                    val errHost = runCatching { Uri.parse(errUrl).host?.lowercase() }.getOrNull()
                    val effectiveHost = errHost ?: session.pageHostRef.get()?.lowercase()
                    val certFingerprint = ContentBlockerEngine.computeSslCertificateFingerprint(error?.certificate)
                    if (effectiveHost != null &&
                        ContentBlockerEngine.isSslAllowedForTab(tabKey, effectiveHost, certFingerprint)
                    ) {
                        handler?.proceed()
                        return
                    }
                    val activeHost = session.pageHostRef.get()?.lowercase()
                    if (session.hasPageCommitted && errHost != null && activeHost != null && errHost != activeHost) {
                        handler?.cancel()
                        return
                    }
                    if (SystemWebViewEngine.shouldFallbackToHttpOnError(
                            url = errUrl,
                            errorCode = error?.primaryError ?: -1,
                            errorDescription = "ERR_SSL_PROTOCOL_ERROR",
                            isSslError = true
                        )
                    ) {
                        val httpUrl = SystemWebViewEngine.downgradeToHttpIfPossible(errUrl)
                        if (httpUrl != null) {
                            handler?.cancel()
                            SystemWebViewEngine.recordHttpFallbackHost(errUrl)
                            val liveCfg = cfg()
                            session.pageError = null
                            view?.post {
                                if (!session.isDestroyed) {
                                    AppNotificationBus.show("Switched to HTTP — site does not support HTTPS")
                                    SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                        view,
                                        httpUrl,
                                        liveCfg?.antiTrackingStrictEnabled == true,
                                        resolvePreferredColorScheme(liveCfg),
                                        liveCfg?.dataSavingEnabled == true
                                    )
                                }
                            }
                            return
                        }
                    }
                    session.clearPendingSslErrorHandler(cancel = true)
                    session.pendingSslErrorHandler = handler
                    session.pendingSslErrorUrl = errUrl.ifBlank { session.currentDisplayUrl }
                    session.pendingSslErrorHost = effectiveHost
                    val tlsDetail = formatSslErrorDescription(error)
                    session.lastTlsError = tlsDetail
                    session.lastTlsCertificate = error?.certificate
                    val msg = "Secure connection failed ($tlsDetail)"
                    session.isLoading = false
                    session.hasPageCommitted = true
                    session.pageError = msg
                    if (isCurrentTab()) {
                        view?.visibility = View.INVISIBLE
                        ui()?.onPageErrorUi(msg, errUrl.ifBlank { null })
                    }
                }

                override fun onReceivedHttpAuthRequest(
                    view: WebView?,
                    handler: HttpAuthHandler?,
                    host: String?,
                    realm: String?
                ) {
                    if (session.isDestroyed || handler == null) {
                        handler?.cancel()
                        return
                    }
                    val matchingProxy = com.example.proxy.ProxyManager.matchesProxyAuthChallenge(host)
                    if (matchingProxy != null && matchingProxy.hasAuth) {
                        if (com.example.proxy.ProxyManager.shouldAutoProceedProxyAuth(matchingProxy)) {
                            handler.proceed(matchingProxy.username, matchingProxy.password)
                            return
                        }
                    }
                    session.pendingHttpAuthHandler?.let { prev ->
                        if (prev !== handler) runCatching { prev.cancel() }
                    }
                    session.pendingHttpAuthHandler = handler
                    post {
                        val liveUi = ui()
                        if (session.isDestroyed || liveUi == null || !isCurrentTab()) {
                            if (session.pendingHttpAuthHandler === handler) {
                                session.pendingHttpAuthHandler = null
                            }
                            runCatching { handler.cancel() }
                        } else {
                            liveUi.onHttpAuthRequestUi(
                                WebHttpAuthRequest(
                                    host = host?.trim().orEmpty(),
                                    realm = realm?.trim().orEmpty(),
                                    handler = handler
                                )
                            )
                        }
                    }
                }

                override fun onSafeBrowsingHit(
                    view: WebView?,
                    request: WebResourceRequest?,
                    threatType: Int,
                    callback: SafeBrowsingResponse?
                ) {
                    if (session.isDestroyed) {
                        callback?.proceed(false)
                        return
                    }
                    val reqUrl = request?.url?.toString().orEmpty()
                    val reqHost = FilterListParser.extractHost(reqUrl).ifBlank {
                        session.pageHostRef.get().orEmpty()
                    }
                    if (request?.isForMainFrame == false) {
                        callback?.backToSafety(false)
                        return
                    }
                    val safeBrowsingEnabled = cfg()?.safeBrowsingEnabled ?: true
                    if (!safeBrowsingEnabled || ContentBlockerEngine.isUnsafeHostAllowedForSession(reqHost)) {
                        callback?.proceed(false)
                        return
                    }
                    callback?.backToSafety(false)
                    val resolvedUrl = reqUrl.ifBlank { session.currentDisplayUrl }
                    val matchedHost = reqHost.ifBlank { extractDomain(resolvedUrl) }
                    val decision = BlockDecision(
                        category = BlockerCategory.MALWARE,
                        matchedRule = "safe-browsing:$threatType",
                        matchedHost = matchedHost
                    )
                    persistent()?.onAdBlocked()
                    view?.post {
                        if (session.isDestroyed) return@post
                        session.blockedSecurityTarget = resolvedUrl to decision
                        session.isLoading = false
                        session.hasPageCommitted = true
                        session.pageError = null
                        if (resolvedUrl.isNotBlank()) {
                            session.currentDisplayUrl = resolvedUrl
                            session.pageUrlRef.set(resolvedUrl)
                            session.pageHostRef.set(matchedHost)
                        }
                        if (isCurrentTab()) {
                            ui()?.onSecurityBlockedUi(resolvedUrl, decision, matchedHost)
                        }
                    }
                }

                override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                    val liveUi = ui()
                    val isCurrent = isCurrentTab()
                    val didCrash = detail?.didCrash() == true
                    val lastScrollY = (view?.scrollY ?: session.lastReportedScrollY).coerceAtLeast(0)
                    if (lastScrollY > 0) {
                        persistent()?.onTabScrollYChanged(tabKey, lastScrollY)
                    }
                    session.isLoading = false
                    session.hasPageCommitted = true
                    if (!isCurrent) {
                        pool.markPendingOomReload(tabKey, lastScrollY)
                    }
                    pool.destroySession(tabKey, session, preserveOomReload = !isCurrent)
                    if (isCurrent && liveUi?.onRenderProcessAutoRecoverUi(view, session, didCrash) == true) {
                        return true
                    }
                    val msg = if (didCrash) {
                        "Web page renderer stopped unexpectedly. Tap Reload Tab to recover."
                    } else {
                        "Web renderer ran low on memory. Tap Reload Tab to recover."
                    }
                    session.pageError = msg
                    if (isCurrent) {
                        liveUi?.onRenderProcessFatalUi(view, session, msg)
                    }
                    return true
                }
            }

            runCatching {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
                    WebViewCompat.setWebViewRenderProcessClient(
                        this,
                        object : androidx.webkit.WebViewRenderProcessClient() {
                            override fun onRenderProcessUnresponsive(
                                view: WebView,
                                renderer: androidx.webkit.WebViewRenderProcess?
                            ) {
                                if (session.isDestroyed || session.isFrozen) return
                                session.isRendererUnresponsive = true
                                session.pendingUnresponsiveRenderer = renderer
                                val postTarget = view
                                postTarget.post {
                                    if (!session.isDestroyed && session.isRendererUnresponsive && isCurrentTab()) {
                                        ui()?.onRenderProcessUnresponsiveUi(view, session, renderer)
                                    }
                                }
                            }

                            override fun onRenderProcessResponsive(
                                view: WebView,
                                renderer: androidx.webkit.WebViewRenderProcess?
                            ) {
                                session.clearUnresponsiveRenderer()
                                view.post {
                                    if (!session.isDestroyed && isCurrentTab()) {
                                        ui()?.onRenderProcessResponsiveUi(view, session)
                                    }
                                }
                            }
                        }
                    )
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun getDefaultVideoPoster(): Bitmap = DEFAULT_VIDEO_POSTER_BITMAP

                override fun onCloseWindow(window: WebView?) {
                    if (session.isDestroyed) return
                    val target = window ?: session.webView
                    if (target === session.webView && (session.isPopupWindow || (isCurrentTab() && !target.canGoBack()))) {
                        val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
                        mainHandler.post {
                            if (!session.isDestroyed) {
                                if (session.isPopupWindow) {
                                    persistent()?.onClosePopupTab(tabKey, session.openerTabId)
                                } else if (isCurrentTab()) {
                                    persistent()?.onCloseTab()
                                }
                            }
                        }
                    }
                }

                override fun onPermissionRequest(request: PermissionRequest?) {
                    if (request == null) return
                    if (session.isDestroyed) {
                        runCatching { request.deny() }
                        return
                    }
                    val originScheme = request.origin?.scheme?.lowercase().orEmpty()
                    val reqOrigin = request.origin?.toString().orEmpty()
                    val reqHost = SiteSettingsStore.normalizeHost(reqOrigin.ifBlank { session.pageUrlRef.get() })
                    val rule = SiteSettingsStore.getRule(reqHost)
                    val safeProtectedResources = if (originScheme == "https") {
                        request.resources.filter { res ->
                            res == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ||
                                res == PermissionRequest.RESOURCE_MIDI_SYSEX
                        }
                    } else {
                        emptyList()
                    }
                    if (safeProtectedResources.isNotEmpty() && safeProtectedResources.size == request.resources.size) {
                        if (rule?.protectedMediaAllowed == false) {
                            runCatching { request.deny() }
                        } else {
                            runCatching { request.grant(safeProtectedResources.toTypedArray()) }
                        }
                        return
                    }

                    val wantsCam = PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
                    val wantsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                    if (!wantsCam && !wantsMic) {
                        runCatching { request.deny() }
                        return
                    }
                    val incog = cfg()?.isIncognitoMode == true
                    val camSaved = rule?.cameraAllowed
                    val micSaved = rule?.micAllowed
                    val explicitlyBlocked = (wantsCam && camSaved == false) || (wantsMic && micSaved == false)
                    val explicitlyAllowed = !incog &&
                        (!wantsCam || camSaved == true) &&
                        (!wantsMic || micSaved == true)
                    post {
                        val liveUi = ui()
                        if (session.isDestroyed || explicitlyBlocked || liveUi == null) {
                            runCatching { request.deny() }
                        } else {
                            liveUi.onPermissionRequestUi(
                                host = reqHost,
                                origin = reqOrigin,
                                wantsCam = wantsCam,
                                wantsMic = wantsMic,
                                isLocation = false,
                                permissionRequest = request,
                                geoCallback = null,
                                explicitlyBlocked = false,
                                explicitlyAllowed = explicitlyAllowed
                            )
                        }
                    }
                }

                override fun onPermissionRequestCanceled(request: PermissionRequest?) {
                    post {
                        if (!session.isDestroyed) {
                            ui()?.onPermissionRequestCanceledUi(request)
                        }
                    }
                }

                private fun dispatchJsDialog(
                    result: JsResult?,
                    buildRequest: () -> WebJsDialogRequest
                ): Boolean {
                    if (session.isDestroyed || result == null || !isCurrentTab()) {
                        result?.cancel()
                        return true
                    }
                    session.pendingJsResult?.let { prev ->
                        if (prev !== result) runCatching { prev.cancel() }
                    }
                    session.pendingJsResult = result
                    post {
                        val liveUi = ui()
                        if (session.isDestroyed || liveUi == null || !isCurrentTab()) {
                            if (session.pendingJsResult === result) session.pendingJsResult = null
                            runCatching { result.cancel() }
                        } else {
                            liveUi.onJsDialogRequestUi(buildRequest())
                        }
                    }
                    return true
                }

                override fun onJsAlert(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    val safeResult = result ?: return false
                    return dispatchJsDialog(safeResult) {
                        WebJsDialogRequest.Alert(
                            pageUrl = url?.trim().orEmpty().ifBlank { session.currentDisplayUrl },
                            message = message?.trim().orEmpty(),
                            result = safeResult
                        )
                    }
                }

                override fun onJsConfirm(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    val safeResult = result ?: return false
                    return dispatchJsDialog(safeResult) {
                        WebJsDialogRequest.Confirm(
                            pageUrl = url?.trim().orEmpty().ifBlank { session.currentDisplayUrl },
                            message = message?.trim().orEmpty(),
                            result = safeResult
                        )
                    }
                }

                override fun onJsBeforeUnload(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    result: JsResult?
                ): Boolean {
                    val safeResult = result ?: return false
                    return dispatchJsDialog(safeResult) {
                        WebJsDialogRequest.BeforeUnload(
                            pageUrl = url?.trim().orEmpty().ifBlank { session.currentDisplayUrl },
                            message = message?.trim().orEmpty().ifBlank {
                                "Leave this page? Changes you made may not be saved."
                            },
                            result = safeResult
                        )
                    }
                }

                override fun onJsPrompt(
                    view: WebView?,
                    url: String?,
                    message: String?,
                    defaultValue: String?,
                    result: JsPromptResult?
                ): Boolean {
                    val safeResult = result ?: return false
                    return dispatchJsDialog(safeResult) {
                        WebJsDialogRequest.Prompt(
                            pageUrl = url?.trim().orEmpty().ifBlank { session.currentDisplayUrl },
                            message = message?.trim().orEmpty(),
                            defaultValue = defaultValue.orEmpty(),
                            promptResult = safeResult
                        )
                    }
                }

                override fun onGeolocationPermissionsShowPrompt(
                    origin: String?,
                    callback: GeolocationPermissions.Callback?
                ) {
                    if (callback == null || origin.isNullOrBlank() || session.isDestroyed) {
                        callback?.invoke(origin, false, false)
                        return
                    }
                    val incog = cfg()?.isIncognitoMode == true
                    val reqHost = SiteSettingsStore.normalizeHost(origin.ifBlank { session.pageUrlRef.get() })
                    val saved = SiteSettingsStore.getRule(reqHost)?.locationAllowed
                    post {
                        val liveUi = ui()
                        when {
                            session.isDestroyed || saved == false || liveUi == null -> callback.invoke(origin, false, false)
                            else -> liveUi.onPermissionRequestUi(
                                host = reqHost,
                                origin = origin,
                                wantsCam = false,
                                wantsMic = false,
                                isLocation = true,
                                permissionRequest = null,
                                geoCallback = callback,
                                explicitlyBlocked = false,
                                explicitlyAllowed = saved == true && !incog
                            )
                        }
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?
                ): Boolean {
                    if (filePathCallback == null || session.isDestroyed) return false
                    return ui()?.onOpenFileChooserUi(filePathCallback, fileChooserParams) ?: false
                }

                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    if (session.isDestroyed) return
                    val nextProg = newProgress / 100f
                    session.progress = nextProg
                    if (newProgress >= 35) session.hasPageCommitted = true
                    if (newProgress == 100) {
                        session.isLoading = false
                        session.hasPageCommitted = true
                    }
                    if (isCurrentTab()) {
                        ui()?.onProgressChangedUi(nextProg, newProgress)
                    }
                    if (newProgress < SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS &&
                        session.previewPendingProgress >= SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS &&
                        (session.isLoading || newProgress < 50)
                    ) {
                        session.previewPendingProgress = 0
                        session.previewCaptureGeneration++
                    }
                    if (SystemWebViewEngine.shouldCapturePreviewAtProgress(
                            progressPercent = newProgress,
                            lastCapturedProgress = session.lastPreviewProgressCaptured
                        )
                    ) {
                        val progressUrl = view?.url?.takeIf { it.isNotBlank() }
                            ?: session.currentDisplayUrl.ifBlank { session.pageUrlRef.get() }
                        scheduleSinglePreviewSnapshot(
                            view = view,
                            rawUrl = progressUrl,
                            progressOverride = newProgress
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (session.isDestroyed) return
                    title?.takeUnless { isBlankOrAboutBlank(it) }?.let { cleanTitle ->
                        session.pageTitle = cleanTitle
                        if (isCurrentTab()) {
                            ui()?.onTitleChangedUi(cleanTitle)
                        }
                    }
                }

                override fun onReceivedIcon(view: WebView?, icon: Bitmap?) {
                    if (session.isDestroyed) return
                    val validIcon = icon?.takeIf { !it.isRecycled }
                    session.siteIconBitmap = validIcon
                    if (validIcon != null) {
                        com.example.media.BackgroundYouTubeMediaHost.onSessionSiteIconUpdated(tabKey, validIcon)
                    }
                }

                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: Message?
                ): Boolean {
                    if (session.isDestroyed) return false
                    val liveCfg = cfg()
                    val currentPageUrl = session.pageUrlRef.get().orEmpty()
                    val currentPageHost = session.pageHostRef.get().orEmpty()
                    val inYouTubeWindow = YouTubeAdBlocker.isYouTubePage(currentPageUrl)
                    val sitePopupOverride = SiteSettingsStore.getRule(currentPageUrl)?.popupsAllowed
                    val shouldBlockPopups = if (sitePopupOverride != null) !sitePopupOverride else (liveCfg?.shouldBlockPopups ?: true)
                    val adBlockHere = liveCfg?.adBlockEnabled ?: true
                    val incog = liveCfg?.isIncognitoMode == true
                    val jsEnabled = liveCfg?.javaScriptEnabled ?: true
                    val transport = resultMsg?.obj as? WebView.WebViewTransport
                    val hit = if (transport == null) {
                        runCatching { view?.hitTestResult }.getOrNull()
                    } else {
                        null
                    }
                    val nowUptime = android.os.SystemClock.uptimeMillis()
                    val freshTappedLink = session.lastTappedLinkUrl
                        ?.takeIf { it.isNotBlank() && (nowUptime - session.lastTappedLinkAtMs) in 0L..2500L }
                        .orEmpty()
                    val hitExtra = when (hit?.type) {
                        WebView.HitTestResult.SRC_ANCHOR_TYPE -> hit.extra?.trim().orEmpty()
                        WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> freshTappedLink.ifBlank { hit.extra?.trim().orEmpty() }
                        else -> ""
                    }
                    val tapGraceWindowMs = if (isDialog) 2500L else 1500L
                    val hasRecentTrustedInteractiveTap =
                        transport != null &&
                            session.lastTappedInteractiveAtMs > 0L &&
                            (nowUptime - session.lastTappedInteractiveAtMs) in 0L..tapGraceWindowMs
                    val effectiveUserGesture = isUserGesture || hasRecentTrustedInteractiveTap
                    if (!isUserGesture && hasRecentTrustedInteractiveTap) {
                        // Single-use grace window for async JS click handlers on links, posters, and buttons
                        session.lastTappedInteractiveAtMs = 0L
                    }

                    fun routeNewWindowUrl(cleanTarget: String, defaultRule: String) {
                        val liveNow = cfg()
                        val incogNow = liveNow?.isIncognitoMode ?: incog
                        val adBlockNow = liveNow?.adBlockEnabled ?: adBlockHere
                        val blockPopupsNow = liveNow?.shouldBlockPopups ?: shouldBlockPopups
                        if (inYouTubeWindow) {
                            if (!YouTubeAdBlocker.shouldBlockNavigation(cleanTarget, currentPageUrl)) {
                                val nowMs = android.os.SystemClock.elapsedRealtime()
                                if (!SystemWebViewEngine.shouldSuppressRapidDuplicatePopup(
                                        targetUrl = cleanTarget,
                                        lastOpenedKey = session.lastOpenedPopupKey,
                                        lastOpenedAtMs = session.lastOpenedPopupAtMs,
                                        nowMs = nowMs
                                    )
                                ) {
                                    session.lastOpenedPopupKey = SystemWebViewEngine.normalizeUrlForDuplicateCheck(cleanTarget)
                                    session.lastOpenedPopupAtMs = nowMs
                                    persistent()?.onOpenUrlInNewTab(cleanTarget, incogNow)
                                }
                            }
                            return
                        }
                        val targetHost = runCatching { Uri.parse(cleanTarget).host?.lowercase() }.getOrNull()
                        val targetBypass = ContentBlockerEngine.consumeAllowedPopupNavigation(cleanTarget) ||
                            ContentBlockerEngine.isPopupHostTemporarilyAllowed(targetHost.orEmpty())
                        val isDuplicateSelf = !targetBypass && blockPopupsNow &&
                            SystemWebViewEngine.isDuplicateSamePagePopup(cleanTarget, currentPageUrl)
                        if (isDuplicateSelf) {
                            ContentBlockerEngine.recordPopupBlocked(
                                host = targetHost.orEmpty().ifBlank { currentPageHost.ifBlank { "popup-window" } },
                                pageHost = currentPageHost,
                                rule = "popup-duplicate-self"
                            )
                            persistent()?.onAdBlocked()
                            view?.post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.showBlockedPopupNoticeUi(
                                        urlOrHost = targetHost,
                                        targetUrl = cleanTarget,
                                        openInNewTab = true,
                                        fallbackHost = currentPageHost
                                    )
                                }
                            }
                            return
                        }
                        val decision = if (targetBypass) {
                            ContentBlockerEngine.shouldBlockMainFrameSecurity(cleanTarget)
                        } else {
                            ContentBlockerEngine.shouldBlockNavigation(cleanTarget, currentPageUrl)
                        }
                        val isFallbackBlocked = !targetBypass && adBlockNow &&
                            WebViewAdBlocker.isBlockedRequest(cleanTarget, targetHost, currentPageHost)
                        if (decision != null || isFallbackBlocked) {
                            ContentBlockerEngine.recordPopupBlocked(
                                host = targetHost.orEmpty().ifBlank { "popup-window" },
                                pageHost = currentPageHost,
                                rule = decision?.matchedRule ?: defaultRule
                            )
                            persistent()?.onAdBlocked()
                            if (decision?.category == BlockerCategory.MALWARE) {
                                view?.post {
                                    if (session.isDestroyed) return@post
                                    val resolvedHost = targetHost ?: decision.matchedHost
                                    session.blockedSecurityTarget = cleanTarget to decision
                                    session.currentDisplayUrl = cleanTarget
                                    session.isLoading = false
                                    session.hasPageCommitted = true
                                    session.pageUrlRef.set(cleanTarget)
                                    session.pageHostRef.set(resolvedHost)
                                    if (isCurrentTab()) {
                                        ui()?.onSecurityBlockedUi(cleanTarget, decision, resolvedHost)
                                    }
                                }
                            } else {
                                view?.post {
                                    if (!session.isDestroyed && isCurrentTab()) {
                                        ui()?.showBlockedPopupNoticeUi(
                                            urlOrHost = targetHost,
                                            targetUrl = cleanTarget,
                                            openInNewTab = true,
                                            fallbackHost = currentPageHost
                                        )
                                    }
                                }
                            }
                            return
                        }
                        val cleaned = ContentBlockerEngine.stripTrackingQueryParams(cleanTarget)
                        val nowMs = android.os.SystemClock.elapsedRealtime()
                        if (SystemWebViewEngine.shouldSuppressRapidDuplicatePopup(
                                targetUrl = cleaned,
                                lastOpenedKey = session.lastOpenedPopupKey,
                                lastOpenedAtMs = session.lastOpenedPopupAtMs,
                                nowMs = nowMs
                            )
                        ) {
                            return
                        }
                        if (!targetBypass &&
                            blockPopupsNow &&
                            transport != null &&
                            !isDialog &&
                            SystemWebViewEngine.shouldSuppressBurstPopup(
                                lastOpenedAtMs = session.lastOpenedPopupAtMs,
                                nowMs = nowMs
                            )
                        ) {
                            ContentBlockerEngine.recordPopupBlocked(
                                host = targetHost.orEmpty().ifBlank { currentPageHost.ifBlank { "popup-window" } },
                                pageHost = currentPageHost,
                                rule = "popup-burst-suppress"
                            )
                            persistent()?.onAdBlocked()
                            view?.post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.showBlockedPopupNoticeUi(
                                        urlOrHost = targetHost,
                                        targetUrl = cleaned,
                                        openInNewTab = true,
                                        fallbackHost = currentPageHost
                                    )
                                }
                            }
                            return
                        }
                        session.lastOpenedPopupKey = SystemWebViewEngine.normalizeUrlForDuplicateCheck(cleaned)
                        session.lastOpenedPopupAtMs = nowMs
                        persistent()?.onOpenUrlInNewTab(cleaned, incogNow)
                    }

                    if (inYouTubeWindow) {
                        if (!effectiveUserGesture) return false
                    } else if (shouldBlockPopups && !effectiveUserGesture &&
                        !ContentBlockerEngine.isPopupHostTemporarilyAllowed(currentPageHost)
                    ) {
                        val hitHost = runCatching { Uri.parse(hitExtra).host?.lowercase() }.getOrNull()
                        val hasHttpHit = hitExtra.startsWith("http://", ignoreCase = true) ||
                            hitExtra.startsWith("https://", ignoreCase = true)
                        ContentBlockerEngine.recordPopupBlocked(
                            host = hitHost.orEmpty().ifBlank { currentPageHost.ifBlank { "popup-window" } },
                            pageHost = currentPageHost,
                            rule = "window.open-no-gesture"
                        )
                        persistent()?.onAdBlocked()
                        if (transport != null && !session.isDestroyed) {
                            val noticeId = if (isCurrentTab()) {
                                ui()?.showBlockedPopupNoticeUi(
                                    urlOrHost = currentPageHost,
                                    targetUrl = null,
                                    openInNewTab = true,
                                    fallbackHost = currentPageHost
                                ) ?: 0L
                            } else {
                                0L
                            }
                            val peekView = WebView(activeCtx()).apply {
                                settings.javaScriptEnabled = false
                                settings.domStorageEnabled = false
                                settings.setSupportMultipleWindows(false)
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                webViewClient = object : WebViewClient() {
                                    var captured = false
                                    private fun destroyPeek() {
                                        post {
                                            runCatching {
                                                stopLoading()
                                                destroy()
                                            }
                                        }
                                    }

                                    private fun captureUrl(candidate: String?): Boolean {
                                        if (captured) return true
                                        val clean = candidate?.trim().orEmpty()
                                        if (clean.startsWith("http://", ignoreCase = true) ||
                                            clean.startsWith("https://", ignoreCase = true)
                                        ) {
                                            captured = true
                                            val resolvedHost = resolvePopupDisplayDomain(clean, currentPageHost)
                                            post {
                                                if (!session.isDestroyed && isCurrentTab() && noticeId > 0L) {
                                                    ui()?.updateBlockedPopupNoticeDomainUi(noticeId, resolvedHost, clean)
                                                }
                                            }
                                            destroyPeek()
                                            return true
                                        }
                                        return false
                                    }

                                    override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                        return captureUrl(req?.url?.toString())
                                    }

                                    override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                        captureUrl(url)
                                    }
                                }
                                postDelayed({
                                    runCatching {
                                        stopLoading()
                                        destroy()
                                    }
                                }, 1200L)
                            }
                            transport.webView = peekView
                            resultMsg.sendToTarget()
                            return true
                        }
                        if (hasHttpHit) {
                            view?.post {
                                if (!session.isDestroyed && isCurrentTab()) {
                                    ui()?.showBlockedPopupNoticeUi(
                                        urlOrHost = hitHost,
                                        targetUrl = hitExtra,
                                        openInNewTab = true,
                                        fallbackHost = currentPageHost
                                    )
                                }
                            }
                            return false
                        }
                        view?.post {
                            if (!session.isDestroyed && isCurrentTab()) {
                                ui()?.showBlockedPopupNoticeUi(
                                    urlOrHost = currentPageHost,
                                    targetUrl = null,
                                    openInNewTab = true,
                                    fallbackHost = currentPageHost
                                )
                            }
                        }
                        return false
                    }

                    // Only fall back to hitTestResult when no WebViewTransport was supplied.
                    // With a transport, always inspect the real target URL so click-hijack /
                    // popunder scripts cannot cause stale anchor URLs to re-open in new tabs.
                    if (transport == null) {
                        if (hit?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE &&
                            freshTappedLink.isBlank() &&
                            view != null
                        ) {
                            val hrefHandler = object : android.os.Handler(android.os.Looper.getMainLooper()) {
                                override fun handleMessage(msg: Message) {
                                    if (session.isDestroyed) return
                                    val anchorUrl = msg.data?.getString("url")?.trim().orEmpty()
                                    val candidate = anchorUrl.ifBlank { hitExtra }
                                    if (candidate.startsWith("http://", ignoreCase = true) ||
                                        candidate.startsWith("https://", ignoreCase = true)
                                    ) {
                                        routeNewWindowUrl(candidate, "popup-image-link")
                                    } else if (candidate.isNotBlank()) {
                                        val parsed = runCatching { Uri.parse(candidate) }.getOrNull()
                                        val scheme = parsed?.scheme?.lowercase().orEmpty()
                                        if (parsed != null && scheme.isNotBlank()) {
                                            handleExternalSchemeUrl(parsed, candidate, scheme, true, activeCtx(), view, cfg())
                                        }
                                    }
                                }
                            }
                            runCatching {
                                view.requestFocusNodeHref(hrefHandler.obtainMessage())
                            }.onFailure {
                                if (hitExtra.startsWith("http://", ignoreCase = true) ||
                                    hitExtra.startsWith("https://", ignoreCase = true)
                                ) {
                                    routeNewWindowUrl(hitExtra, "popup-target-blank")
                                }
                            }
                            return false
                        }
                        val resolvedDirect = freshTappedLink.ifBlank { hitExtra }
                        if (resolvedDirect.startsWith("http://", ignoreCase = true) ||
                            resolvedDirect.startsWith("https://", ignoreCase = true)
                        ) {
                            routeNewWindowUrl(resolvedDirect, "popup-target-blank")
                        } else if (resolvedDirect.startsWith("intent://", ignoreCase = true) ||
                            resolvedDirect.startsWith("mailto:", ignoreCase = true) ||
                            resolvedDirect.startsWith("tel:", ignoreCase = true) ||
                            resolvedDirect.startsWith("sms:", ignoreCase = true) ||
                            resolvedDirect.startsWith("magnet:", ignoreCase = true)
                        ) {
                            runCatching {
                                val parsed = Uri.parse(resolvedDirect)
                                val scheme = parsed.scheme?.lowercase().orEmpty()
                                if (scheme.isNotBlank()) {
                                    handleExternalSchemeUrl(parsed, resolvedDirect, scheme, true, activeCtx(), view, cfg())
                                }
                            }
                        }
                        return false
                    }

                    // Preserve native Chromium window.opener / postMessage / window.close() for
                    // user-initiated JS dialog popups (e.g., Google Identity Services / OAuth login).
                    if (isDialog && !inYouTubeWindow && effectiveUserGesture) {
                        val p = persistent()
                        if (p != null) {
                            val popupTabId = p.allocatePopupTabId(incog)
                            val popupCtx = activeCtx()
                            val popupSession = pool.getOrCreate(
                                tabId = popupTabId,
                                activityContext = popupCtx,
                                isIncognito = incog
                            ) {
                                BackgroundCapableWebView(MutableContextWrapper(popupCtx))
                            }
                            popupSession.isPopupWindow = true
                            popupSession.openerTabId = tabKey
                            popupSession.initialPopupNavPending = true
                            popupSession.isIncognito = incog
                            popupSession.lastDesktopMode = session.lastDesktopMode
                            popupSession.lastViewMode = session.lastViewMode
                            popupSession.lastAppliedBgArgb = session.lastAppliedBgArgb
                            (popupSession.webView as? BackgroundCapableWebView)?.isIncognitoImeMode = incog
                            liveCfg?.let { cfgSnapshot ->
                                popupSession.hostBridge = TabWebViewHostBridge(
                                    config = cfgSnapshot,
                                    persistent = p,
                                    ui = null
                                )
                            }
                            popupSession.webView.apply {
                                session.lastAppliedConfig?.first?.let { runtimeCfg ->
                                    SystemWebViewEngine.applySettings(this, runtimeCfg)
                                    popupSession.lastAppliedConfig = runtimeCfg to true
                                } ?: run {
                                    settings.javaScriptEnabled = jsEnabled
                                    settings.domStorageEnabled = !incog
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                }
                                settings.setSupportMultipleWindows(true)
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                view?.settings?.userAgentString?.takeIf { it.isNotBlank() }?.let {
                                    settings.userAgentString = it
                                }
                                runCatching {
                                    val cm = SystemWebViewEngine.cookieManagerForProfile(incog)
                                    val allowThirdParty = if (incog) false else (view?.let { cm.acceptThirdPartyCookies(it) } ?: true)
                                    cm.setAcceptThirdPartyCookies(this, allowThirdParty)
                                }
                                SystemWebViewEngine.installCoreDocumentStartScripts(this)
                            }
                            WebViewSessionBinder.bindSession(
                                session = popupSession,
                                tabKey = popupTabId,
                                pool = pool,
                                fallbackContext = popupCtx
                            )
                            transport.webView = popupSession.webView
                            resultMsg.sendToTarget()
                            p.onOpenPopupTab(popupTabId, "", incog, tabKey)
                            return true
                        }
                    }

                    val inspectorView = WebView(activeCtx()).apply {
                        settings.javaScriptEnabled = jsEnabled
                        settings.domStorageEnabled = !incog
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        view?.settings?.userAgentString?.takeIf { it.isNotBlank() }?.let {
                            settings.userAgentString = it
                        }
                        runCatching {
                            val cm = SystemWebViewEngine.cookieManagerForProfile(incog)
                            val allowThirdParty = if (incog) false else (view?.let { cm.acceptThirdPartyCookies(it) } ?: true)
                            cm.setAcceptThirdPartyCookies(this, allowThirdParty)
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                childView: WebView?,
                                childIsDialog: Boolean,
                                childIsUserGesture: Boolean,
                                childResultMsg: Message?
                            ): Boolean = false
                        }
                        var inspectorHandled = false
                        var postDownloadInFlight = false
                        var inspectorLastPageUrl = ""
                        fun destroyInspector(target: WebView) {
                            target.post {
                                runCatching {
                                    target.stopLoading()
                                    target.destroy()
                                }
                            }
                        }
                        setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                            if (inspectorHandled || session.isDestroyed) return@setDownloadListener
                            val cleanDl = dlUrl?.trim().orEmpty()
                            if (cleanDl.isBlank()) return@setDownloadListener
                            inspectorHandled = true
                            val resolvedMime = BrowserDownloadManager.resolveMimeType(cleanDl, mimetype)
                            val fileName = BrowserDownloadManager.guessSafeFileName(cleanDl, contentDisposition, resolvedMime)
                            if (cleanDl.startsWith("blob:", ignoreCase = true)) {
                                val blobScript = BlobDownloadHelper.buildBlobDownloadJs(
                                    blobUrl = cleanDl,
                                    fileName = fileName,
                                    mimeType = mimetype.orEmpty()
                                )
                                runCatching { view?.evaluateJavascript(blobScript, null) }
                            } else {
                                val p = persistent()
                                if (p != null) {
                                    val popupReferer = inspectorLastPageUrl.trim().takeIf {
                                        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                                            !it.equals(cleanDl, ignoreCase = true)
                                    } ?: this.url?.trim()?.takeIf {
                                        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                                            !it.equals(cleanDl, ignoreCase = true)
                                    } ?: session.currentDisplayUrl.trim().takeIf {
                                        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) &&
                                            !it.equals(cleanDl, ignoreCase = true)
                                    }
                                    val handled = p.onEnqueueMediaDownload(
                                        url = cleanDl,
                                        userAgent = userAgent.orEmpty(),
                                        contentDisposition = contentDisposition,
                                        mimeType = mimetype,
                                        contentLength = contentLength,
                                        refererUrl = popupReferer,
                                        thumbnailUrl = null,
                                        streamHint = com.example.model.DownloadStreamHint.NORMAL
                                    ) || p.onEnqueueDownload(
                                        cleanDl,
                                        userAgent.orEmpty(),
                                        contentDisposition,
                                        mimetype,
                                        contentLength
                                    )
                                    if (!handled) {
                                        val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }
                                        p.onDownloadStarted(fileName, cleanDl, contentLength.coerceAtLeast(0L), ext)
                                        ui()?.onNotifyDownloadFallback("Downloading $fileName")
                                    }
                                }
                            }
                            destroyInspector(this)
                        }
                        webViewClient = object : WebViewClient() {
                            private fun inspectAndRoute(targetUrl: String?): Boolean {
                                if (inspectorHandled) return true
                                val cleanTarget = targetUrl?.trim().orEmpty()
                                val lowerTarget = cleanTarget.lowercase()
                                if (cleanTarget.isEmpty() ||
                                    lowerTarget.startsWith("about:") ||
                                    lowerTarget.startsWith("javascript:")
                                ) {
                                    return false
                                }
                                if (lowerTarget.startsWith("blob:")) {
                                    inspectorHandled = true
                                    val blobScript = BlobDownloadHelper.buildBlobDownloadJs(
                                        blobUrl = cleanTarget,
                                        fileName = BrowserDownloadManager.guessSafeFileName(cleanTarget, null, null),
                                        mimeType = ""
                                    )
                                    runCatching { view?.evaluateJavascript(blobScript, null) }
                                    destroyInspector(this@apply)
                                    return true
                                }
                                if (lowerTarget.startsWith("data:")) {
                                    inspectorHandled = true
                                    val resolvedMime = BrowserDownloadManager.resolveMimeType(cleanTarget, null)
                                    val fileName = BrowserDownloadManager.guessSafeFileName(cleanTarget, null, resolvedMime)
                                    val p = persistent()
                                    if (p != null) {
                                        val handled = p.onEnqueueDownload(cleanTarget, "", null, resolvedMime, -1L)
                                        if (!handled) {
                                            val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }
                                            p.onDownloadStarted(fileName, cleanTarget, 0L, ext)
                                            ui()?.onNotifyDownloadFallback("Downloading $fileName")
                                        }
                                    }
                                    destroyInspector(this@apply)
                                    return true
                                }
                                if (lowerTarget.startsWith("http://") || lowerTarget.startsWith("https://")) {
                                    inspectorHandled = true
                                    routeNewWindowUrl(cleanTarget, "popup-window")
                                    destroyInspector(this@apply)
                                    return true
                                }
                                val parsedUri = runCatching { Uri.parse(cleanTarget) }.getOrNull()
                                val scheme = parsedUri?.scheme?.lowercase().orEmpty()
                                if (parsedUri != null && scheme.isNotBlank()) {
                                    inspectorHandled = true
                                    handleExternalSchemeUrl(
                                        targetUri = parsedUri,
                                        rawUrl = cleanTarget,
                                        scheme = scheme,
                                        hasGesture = effectiveUserGesture,
                                        ctx = activeCtx(),
                                        hostView = view,
                                        liveCfg = cfg()
                                    )
                                    destroyInspector(this@apply)
                                    return true
                                }
                                return false
                            }

                            override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                if (req?.method.equals("POST", ignoreCase = true)) {
                                    // Keep POST running in inspector so download responses still trigger setDownloadListener
                                    postDownloadInFlight = true
                                    return false
                                }
                                return inspectAndRoute(req?.url?.toString())
                            }

                            override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                if (url?.startsWith("http", ignoreCase = true) == true) {
                                    inspectorLastPageUrl = url
                                    if (!postDownloadInFlight) {
                                        inspectAndRoute(url)
                                    }
                                }
                            }

                            override fun onPageFinished(v: WebView?, url: String?) {
                                if (postDownloadInFlight && !inspectorHandled &&
                                    url?.startsWith("http", ignoreCase = true) == true
                                ) {
                                    inspectAndRoute(url)
                                }
                            }
                        }
                        postDelayed({
                            runCatching {
                                stopLoading()
                                destroy()
                            }
                        }, 12000L)
                    }
                    transport.webView = inspectorView
                    resultMsg.sendToTarget()
                    return true
                }

                override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                    if (session.isDestroyed) {
                        callback?.onCustomViewHidden()
                        return
                    }
                    ui()?.onShowCustomViewUi(view, callback)
                }

                override fun onHideCustomView() {
                    ui()?.onHideCustomViewUi()
                }
            }
        }
    }
}
