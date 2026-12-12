package com.example.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.blocker.BlockDecision
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.dns.CustomDnsServer
import com.example.downloads.BrowserDownloadManager
import com.example.model.SavedLoginEntry
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.components.AutofillLoginBar
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.WebpageLongPressSheet
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import com.example.webview.TabWebViewSession
import com.example.webview.WebLoginScripts
import com.example.webview.WebLongPressTarget
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private val DEFAULT_VIDEO_POSTER_BITMAP: Bitmap by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.BLACK)
    }
}

private const val READER_MODE_JS = """
    (function() {
        var el = document.querySelector('article, main, [role="main"]') || document.body;
        if (!el) return;
        var title = document.title || '';
        var html = '<div style="max-width:680px;margin:24px auto;padding:16px;font-family:Georgia,serif;font-size:18px;line-height:1.65;">' +
            '<h1 style="font-size:24px;line-height:1.3;margin-bottom:16px;">' + title + '</h1>' + el.innerHTML + '</div>';
        document.body.innerHTML = html;
        document.querySelectorAll('nav,aside,footer,script,iframe,ins').forEach(function(n){ n.remove(); });
    })();
"""

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    url: String,
    navigationTriggerId: Long = 0L,
    webCommand: Pair<Long, String>? = null,
    onWebCommandHandled: () -> Unit = {},
    defaultSearchEngine: String = "Google",
    desktopMode: Boolean = false,
    javaScriptEnabled: Boolean = true,
    blockThirdPartyCookies: Boolean = false,
    adBlockEnabled: Boolean = true,
    dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    customDnsServers: List<CustomDnsServer> = emptyList(),
    activeCustomDns: CustomDnsServer? = null,
    safeBrowsingEnabled: Boolean = true,
    httpsOnlyMode: Boolean = false,
    isIncognitoMode: Boolean = false,
    forceDarkWeb: Boolean = false,
    readerModeActive: Boolean = false,
    textZoomPercent: Int = 100,
    webZoomPercent: Int = 100,
    pinchToZoomEnabled: Boolean = true,
    onWebZoomChange: (Int) -> Unit = {},
    zoomControlsRequested: Boolean = false,
    onZoomControlsHandled: () -> Unit = {},
    onOpenZoomSettings: () -> Unit = {},
    isFullscreen: Boolean = false,
    findInPageRequested: Boolean = false,
    onFindInPageHandled: () -> Unit = {},
    clearCacheTrigger: Int = 0,
    hideAddressBarOnScroll: Boolean = true,
    hideToolbarOnScroll: Boolean = true,
    areBarsVisible: Boolean = true,
    onBarsVisibilityChange: (Boolean) -> Unit = {},
    adsBlockedCount: Int = 0,
    dnsBlockedCount: Int = 0,
    lastResolvedHost: String? = null,
    lastResolvedIp: String? = null,
    lastDnsLatencyMs: Long = 0L,
    onNavigationUpdate: (url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean, recordHistory: Boolean) -> Unit,
    onAdBlocked: () -> Unit = {},
    onDnsBlocked: () -> Unit = {},
    onHostResolved: (host: String, ip: String?, latencyMs: Long) -> Unit = { _, _, _ -> },
    onToggleAdBlock: (Boolean) -> Unit = {},
    onDnsProviderChange: (DnsProvider) -> Unit = {},
    onSelectCustomDns: (String) -> Unit = {},
    onDownloadStarted: (fileName: String, url: String, totalBytes: Long, ext: String) -> Unit = { _, _, _, _ -> },
    onEnqueueDownload: ((url: String, userAgent: String, contentDisposition: String?, mimeType: String?, contentLength: Long) -> Unit)? = null,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToBookmarks: (String, String) -> Unit = { _, _ -> },
    onAddToSpeedDial: (String, String) -> Unit = { _, _ -> },
    activeTabId: String = "",
    tabNavId: Long = navigationTriggerId,
    tabWebViewPool: TabWebViewPool? = null,
    isScreenActive: Boolean = true,
    capturePreviewSignal: Boolean = false,
    onTabPreviewCaptured: (String, Bitmap) -> Unit = { _, _ -> },
    onTabPreviewCapturedForPage: (tabId: String, pageUrl: String, bitmap: Bitmap) -> Unit = { tabId, _, bmp ->
        onTabPreviewCaptured(tabId, bmp)
    },
    onRestoreCachedTabPreview: (tabId: String, pageUrl: String) -> Boolean = { _, _ -> false },
    searchSuggestionsEnabled: Boolean = true,
    searchSuggestions: List<String> = emptyList(),
    onSuggestionQueryChange: (String) -> Unit = {},
    onClearSuggestions: () -> Unit = {},
    onOpenPrivacyDashboard: () -> Unit = {},
    bottomOverlayHeightPx: Int = 0,
    onOpenUrlInNewTab: (url: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onVideoFullscreenChange: (Boolean) -> Unit = {},
    saveLoginDetailsEnabled: Boolean = true,
    keepWebsitesLoggedIn: Boolean = true,
    savedLoginsForSite: (String) -> List<SavedLoginEntry> = { emptyList() },
    onLoginCredentialsSubmitted: (url: String, username: String, password: String) -> Unit = { _, _, _ -> },
    siteThemeColorBarEnabled: Boolean = true,
    onSiteThemeColorChange: (Int?) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()

    val latestAdBlock by rememberUpdatedState(adBlockEnabled)
    val latestPopupBlock by rememberUpdatedState(blockerState.popupBlockerEnabled)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestCustomDns by rememberUpdatedState(activeCustomDns)
    val latestHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestReaderMode by rememberUpdatedState(readerModeActive)
    val latestDesktopMode by rememberUpdatedState(desktopMode)
    val latestWebZoomPercent by rememberUpdatedState(webZoomPercent)
    val latestPinchToZoom by rememberUpdatedState(pinchToZoomEnabled)
    val latestHideAddressBarOnScroll by rememberUpdatedState(hideAddressBarOnScroll)
    val latestHideToolbarOnScroll by rememberUpdatedState(hideToolbarOnScroll)
    val latestBarsVisible by rememberUpdatedState(areBarsVisible)

    val ownedPool = remember { if (tabWebViewPool == null) TabWebViewPool() else null }
    val pool = tabWebViewPool ?: ownedPool!!
    val effectiveTabKey = activeTabId.ifBlank { "default-single-tab" }
    var activeSession by remember { mutableStateOf<TabWebViewSession?>(null) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf(url) }
    var currentDisplayUrl by remember { mutableStateOf(url) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var hasPageCommitted by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var blockedSecurityTarget by remember { mutableStateOf<Pair<String, BlockDecision>?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showProtectionDialog by remember { mutableStateOf(false) }
    var showFindInPage by remember { mutableStateOf(false) }
    var showZoomBar by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var isEditingUrl by remember { mutableStateOf(false) }
    var editedUrlText by remember { mutableStateOf(url) }
    var wasReaderApplied by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var domVideoFullscreen by remember(effectiveTabKey) { mutableStateOf(false) }
    var extractedDomSiteColorArgb by remember(effectiveTabKey) {
        mutableStateOf(
            pool.get(effectiveTabKey)?.siteThemeColorArgb
                ?: SiteThemeColorExtractor.resolveBrandColorForHost(url)
        )
    }
    val pageHostHolder = remember { java.util.concurrent.atomic.AtomicReference<String?>(runCatching { Uri.parse(url).host }.getOrNull()) }
    val pageUrlHolder = remember { java.util.concurrent.atomic.AtomicReference(url) }
    val lastReportedHost = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val lastCommittedUrlHolder = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val lastHistoryUrlHolder = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val lastSpaNavUpdateMsHolder = remember { java.util.concurrent.atomic.AtomicLong(0L) }
    val latestIsEditingUrl by rememberUpdatedState(isEditingUrl)
    val latestShowFindInPage by rememberUpdatedState(showFindInPage)
    val latestShowZoomBar by rememberUpdatedState(showZoomBar)
    val latestActiveTabId by rememberUpdatedState(activeTabId)
    val latestOnTabPreviewCaptured by rememberUpdatedState(onTabPreviewCaptured)
    val latestOnTabPreviewCapturedForPage by rememberUpdatedState(onTabPreviewCapturedForPage)
    val latestOnRestoreCachedTabPreview by rememberUpdatedState(onRestoreCachedTabPreview)
    val latestCapturePreviewSignal by rememberUpdatedState(capturePreviewSignal)
    val latestIsScreenActive by rememberUpdatedState(isScreenActive)
    val latestOnEnqueueDownload by rememberUpdatedState(onEnqueueDownload)
    val latestOnDownloadStarted by rememberUpdatedState(onDownloadStarted)
    val latestOnOpenUrlInNewTab by rememberUpdatedState(onOpenUrlInNewTab)
    val latestOnVideoFullscreenChange by rememberUpdatedState(onVideoFullscreenChange)
    val latestSaveLoginDetails by rememberUpdatedState(saveLoginDetailsEnabled)
    val latestKeepWebsitesLoggedIn by rememberUpdatedState(keepWebsitesLoggedIn)
    val latestSavedLoginsForSite by rememberUpdatedState(savedLoginsForSite)
    val latestOnLoginCredentialsSubmitted by rememberUpdatedState(onLoginCredentialsSubmitted)
    val latestOnSiteThemeColorChange by rememberUpdatedState(onSiteThemeColorChange)
    val currentCommittedTabId = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }
    val addressFocusRequester = remember { FocusRequester() }
    var isWebViewDestroyed by remember { mutableStateOf(false) }
    var longPressTarget by remember { mutableStateOf<WebLongPressTarget?>(null) }
    var autofillSuggestions by remember(effectiveTabKey) { mutableStateOf<List<SavedLoginEntry>>(emptyList()) }
    var autofillBarDismissed by remember(effectiveTabKey) { mutableStateOf(false) }

    val webViewBgArgb = if (appTheme.isDark || appTheme.isAmoled || forceDarkWeb) {
        appTheme.background.toArgb()
    } else {
        android.graphics.Color.WHITE
    }

    val runtimeConfig = WebViewRuntimeConfig(
        isDesktopSite = desktopMode,
        isDarkWeb = forceDarkWeb,
        textZoomPercent = textZoomPercent,
        javaScriptEnabled = javaScriptEnabled,
        acceptCookies = true,
        blockThirdPartyCookies = blockThirdPartyCookies,
        safeBrowsingEnabled = safeBrowsingEnabled,
        isIncognito = isIncognitoMode,
        forceEnableZoom = pinchToZoomEnabled,
        webZoomPercent = webZoomPercent,
        httpsOnlyMode = httpsOnlyMode,
        allowFileAccess = false
    )
    val shouldBlockPopups = adBlockEnabled || blockerState.popupBlockerEnabled
    val latestShouldBlockPopups by rememberUpdatedState(shouldBlockPopups)
    val isVideoFullscreenActive = customFullscreenView != null || domVideoFullscreen
    val effectiveFullscreen = isFullscreen || isVideoFullscreenActive
    val activeSiteColorArgb = if (siteThemeColorBarEnabled && !isVideoFullscreenActive) {
        SiteThemeColorExtractor.resolveEffectiveBarColor(
            url = currentDisplayUrl,
            extractedDomColorArgb = extractedDomSiteColorArgb
        )
    } else {
        null
    }

    LaunchedEffect(isVideoFullscreenActive) {
        latestOnVideoFullscreenChange(isVideoFullscreenActive)
    }

    LaunchedEffect(activeSiteColorArgb, isScreenActive) {
        latestOnSiteThemeColorChange(if (isScreenActive) activeSiteColorArgb else null)
    }

    fun captureTopPreviewForPage(
        targetTabId: String,
        view: WebView?,
        rawUrl: String?,
        lockAfterSuccess: Boolean
    ) {
        val wv = view ?: return
        if (isWebViewDestroyed || targetTabId.isBlank() || pageError != null || !hasPageCommitted) return
        if (currentCommittedTabId.get() != targetTabId) return
        val poolSession = pool.get(targetTabId) ?: return
        if (poolSession.isDestroyed || poolSession.webView !== wv) return
        if (wv.scrollY > 4) return

        val resolvedUrl = rawUrl?.takeIf { it.isNotBlank() }
            ?: poolSession.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
        val pageKey = SystemWebViewEngine.normalizePreviewPageKey(resolvedUrl)
        if (pageKey.isBlank()) return

        if (poolSession.previewLockedForCurrentPage &&
            poolSession.previewCapturedPageKey == pageKey &&
            !poolSession.pendingBackForwardPreviewUpdate
        ) {
            return
        }

        val captureGen = poolSession.previewCaptureGeneration
        val allowPixelCopy = latestIsScreenActive &&
            !latestCapturePreviewSignal &&
            !showMenu &&
            !showProtectionDialog &&
            longPressTarget == null &&
            blockedSecurityTarget == null

        SystemWebViewEngine.captureTopTabPreviewBitmap(
            webView = wv,
            maxWidthPx = 200,
            jpegQuality = 40,
            backgroundColor = webViewBgArgb,
            allowPixelCopy = allowPixelCopy,
            shouldCancel = {
                isWebViewDestroyed ||
                    poolSession.isDestroyed ||
                    poolSession.webView !== wv ||
                    poolSession.previewCaptureGeneration != captureGen ||
                    currentCommittedTabId.get() != targetTabId ||
                    wv.scrollY > 4
            }
        ) { preview ->
            if (preview != null && !preview.isRecycled &&
                !isWebViewDestroyed && !poolSession.isDestroyed &&
                poolSession.previewCaptureGeneration == captureGen &&
                wv.scrollY <= 4
            ) {
                latestOnTabPreviewCapturedForPage(targetTabId, pageKey, preview)
                poolSession.previewCapturedPageKey = pageKey
                poolSession.pendingBackForwardPreviewUpdate = false
                if (lockAfterSuccess) {
                    poolSession.previewLockedForCurrentPage = true
                }
            }
        }
    }

    LaunchedEffect(hideAddressBarOnScroll, hideToolbarOnScroll) {
        if (!hideAddressBarOnScroll && !hideToolbarOnScroll) {
            onBarsVisibilityChange(true)
        }
    }

    LaunchedEffect(isScreenActive, effectiveFullscreen, currentDisplayUrl) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        wv.keepScreenOn = isScreenActive && (
            effectiveFullscreen || SystemWebViewEngine.isPureBenchmarkHost(currentDisplayUrl)
            )
    }

    DisposableEffect(Unit) {
        onDispose {
            isWebViewDestroyed = true
            latestOnVideoFullscreenChange(false)
            latestOnSiteThemeColorChange(null)
            if (ownedPool != null) {
                ownedPool.destroyAll()
            } else {
                webViewInstance?.let { wv ->
                    (wv.parent as? ViewGroup)?.removeView(wv)
                }
            }
            webViewInstance = null
            activeSession = null
        }
    }

    fun navigateWebViewSafely(
        targetUrl: String,
        targetView: WebView?,
        session: TabWebViewSession? = activeSession
    ) {
        val securityDecision = ContentBlockerEngine.shouldBlockMainFrameSecurity(targetUrl)
        if (securityDecision != null) {
            blockedSecurityTarget = targetUrl to securityDecision
            pageError = null
            progress = 0f
            isLoading = false
            hasPageCommitted = true
            currentDisplayUrl = targetUrl
            session?.apply {
                loadedUrl = targetUrl
                currentDisplayUrl = targetUrl
                isLoading = false
                hasPageCommitted = true
                pageError = null
                progress = 0f
            }
            onAdBlocked()
        } else {
            blockedSecurityTarget = null
            pageError = null
            progress = 0f
            isLoading = true
            hasPageCommitted = false
            domVideoFullscreen = false
            lastCommittedUrlHolder.set(null)
            currentDisplayUrl = targetUrl
            pageUrlHolder.set(targetUrl)
            val immediateBrandColor = SiteThemeColorExtractor.resolveBrandColorForHost(targetUrl)
            extractedDomSiteColorArgb = immediateBrandColor
            session?.apply {
                loadedUrl = targetUrl
                currentDisplayUrl = targetUrl
                isLoading = true
                hasPageCommitted = false
                pageError = null
                progress = 0f
                siteThemeColorArgb = immediateBrandColor
                previewCapturedPageKey = null
                previewLockedForCurrentPage = false
                pendingBackForwardPreviewUpdate = false
                previewCaptureGeneration++
            }
            onBarsVisibilityChange(true)
            SystemWebViewEngine.updateActivePageUrl(targetUrl)
            if (YouTubeAdBlocker.isYouTubePage(targetUrl)) {
                SystemWebViewEngine.warmUpYouTubeHosts()
            }
            targetView?.loadUrl(targetUrl)
        }
    }

    LaunchedEffect(effectiveTabKey, tabNavId) {
        val session = activeSession ?: return@LaunchedEffect
        val wv = webViewInstance ?: return@LaunchedEffect
        val target = if (httpsOnlyMode && url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring(7)
        } else {
            url
        }
        if (target.isNotBlank() && session.loadedNavId != tabNavId) {
            session.loadedNavId = tabNavId
            navigateWebViewSafely(target, wv, session)
        }
    }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            runCatching { addressFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(isLoading, hasPageCommitted, effectiveTabKey, tabNavId) {
        if (!hasPageCommitted && isLoading) {
            delay(4500L)
            hasPageCommitted = true
            activeSession?.hasPageCommitted = true
        }
    }

    LaunchedEffect(desktopMode) {
        val session = activeSession?.takeIf { !it.isDestroyed } ?: return@LaunchedEffect
        val wv = webViewInstance
        if (session.lastDesktopMode != desktopMode) {
            session.lastDesktopMode = desktopMode
            if (wv != null && currentDisplayUrl.isNotBlank()) {
                val rewritten = if (desktopMode) {
                    SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain(currentDisplayUrl)
                } else {
                    null
                }
                if (rewritten != null) {
                    navigateWebViewSafely(rewritten, wv, session)
                } else {
                    runCatching { wv.reload() }
                }
            }
        }
    }

    LaunchedEffect(webCommand) {
        val cmd = webCommand?.second ?: return@LaunchedEffect
        val session = activeSession?.takeIf { !it.isDestroyed }
        val wv = webViewInstance?.takeIf { session != null }
        runCatching {
            when (cmd) {
                "back" -> if (wv?.canGoBack() == true) {
                    session?.markBackForwardNavigationPending()
                    wv.goBack()
                } else {
                    onClose()
                }
                "forward" -> if (wv?.canGoForward() == true) {
                    session?.markBackForwardNavigationPending()
                    wv.goForward()
                }
                "reload" -> wv?.reload()
                "print" -> wv?.let { view ->
                    SystemWebViewEngine.printOrSaveAsPdf(context, view, pageTitle)
                }
            }
        }
        onWebCommandHandled()
    }

    LaunchedEffect(findInPageRequested) {
        if (findInPageRequested) {
            showFindInPage = true
            onFindInPageHandled()
        }
    }

    LaunchedEffect(zoomControlsRequested) {
        if (zoomControlsRequested) {
            showZoomBar = true
            onZoomControlsHandled()
        }
    }

    LaunchedEffect(webZoomPercent, pinchToZoomEnabled) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        runCatching {
            wv.evaluateJavascript(
                SystemWebViewEngine.buildWebZoomJs(webZoomPercent, pinchToZoomEnabled),
                null
            )
        }
    }

    LaunchedEffect(clearCacheTrigger) {
        if (clearCacheTrigger > 0) {
            runCatching {
                if (activeSession?.isDestroyed != true) {
                    webViewInstance?.clearCache(true)
                    webViewInstance?.clearHistory()
                }
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
            }
        }
    }

    LaunchedEffect(readerModeActive) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true }
        if (readerModeActive) {
            wasReaderApplied = true
            runCatching { wv?.evaluateJavascript(READER_MODE_JS, null) }
        } else if (wasReaderApplied) {
            wasReaderApplied = false
            runCatching { wv?.reload() }
        }
    }

    LaunchedEffect(forceDarkWeb) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        runCatching {
            SystemWebViewEngine.applySettings(wv, runtimeConfig)
            val useFallback = forceDarkWeb && !SystemWebViewEngine.supportsNativeForceDark()
            wv.evaluateJavascript(SystemWebViewEngine.buildForceDarkFallbackJs(useFallback), null)
        }
    }

    BackHandler(enabled = isScreenActive) {
        when {
            isVideoFullscreenActive -> {
                if (customFullscreenView != null) {
                    customViewCallback?.onCustomViewHidden()
                    customFullscreenView = null
                    customViewCallback = null
                }
                domVideoFullscreen = false
                runCatching {
                    webViewInstance?.evaluateJavascript(SystemWebViewEngine.buildExitFullscreenJs(), null)
                }
                latestOnVideoFullscreenChange(false)
            }
            isEditingUrl -> {
                isEditingUrl = false
                onClearSuggestions()
            }
            showZoomBar -> {
                showZoomBar = false
            }
            showFindInPage -> {
                showFindInPage = false
                webViewInstance?.clearMatches()
            }
            webViewInstance?.canGoBack() == true -> {
                activeSession?.takeIf { !it.isDestroyed }?.markBackForwardNavigationPending()
                webViewInstance?.goBack()
            }
            else -> onClose()
        }
    }

    val density = LocalDensity.current
    val defaultTopHeaderPx = remember(density) { with(density) { 51.dp.toPx() }.toInt() }
    var topHeaderHeightPx by remember { mutableIntStateOf(defaultTopHeaderPx) }
    val barAnimDurationMs = if (appTheme.animationScale <= 0f) 0 else (200 * appTheme.animationScale).toInt().coerceAtLeast(80)
    val barBg by animateColorAsState(
        targetValue = activeSiteColorArgb?.let { Color(it) } ?: appTheme.topBarBg,
        animationSpec = tween(durationMillis = barAnimDurationMs),
        label = "address_bar_bg_color"
    )
    val hasSiteBarColor = activeSiteColorArgb != null
    val isLightSiteBar = activeSiteColorArgb?.let { SiteThemeColorExtractor.isLightColor(it) } ?: false
    val barPrimaryContentColor = when {
        !hasSiteBarColor -> appTheme.onSurface
        isLightSiteBar -> Color(0xFF111827)
        else -> Color.White
    }
    val barSecondaryContentColor = when {
        !hasSiteBarColor -> appTheme.onSurfaceVariant
        isLightSiteBar -> Color(0xFF374151)
        else -> Color.White.copy(alpha = 0.88f)
    }
    val barAccentColor = when {
        !hasSiteBarColor -> appTheme.primary
        isLightSiteBar -> Color(0xFF111827)
        else -> Color.White
    }
    val barBorder = when {
        !hasSiteBarColor -> appTheme.topBarBorder
        isLightSiteBar -> Color.Black.copy(alpha = 0.12f)
        else -> Color.White.copy(alpha = 0.18f)
    }
    val barToggleDurationMs = if (appTheme.animationScale <= 0f) 0 else (240 * appTheme.animationScale).toInt().coerceAtLeast(100)

    val showTopAddressBar = !effectiveFullscreen && (!hideAddressBarOnScroll || areBarsVisible || isEditingUrl || showFindInPage || showZoomBar)
    val topBarVisibility by animateFloatAsState(
        targetValue = if (showTopAddressBar) 1f else 0f,
        animationSpec = tween(durationMillis = barToggleDurationMs, easing = FastOutSlowInEasing),
        label = "top_address_bar_visibility"
    )
    val topHeaderHeightDp = with(density) { topHeaderHeightPx.toDp() }
    val webViewTopOffsetPx = when {
        effectiveFullscreen -> 0
        !hideAddressBarOnScroll -> topHeaderHeightPx
        else -> (topHeaderHeightPx * topBarVisibility).roundToInt()
    }

    Column(modifier = modifier.fillMaxSize().background(if (isVideoFullscreenActive) Color.Black else appTheme.background)) {
        if (!isVideoFullscreenActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(barBg)
                    .testTag("browser_status_bar_spacer")
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .background(if (isVideoFullscreenActive) Color.Black else appTheme.background)
        ) {
            if (showTopAddressBar || topBarVisibility > 0.01f) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .zIndex(10f)
                        .onSizeChanged { size ->
                            if (showTopAddressBar && size.height > 0) {
                                topHeaderHeightPx = size.height
                            }
                        }
                        .graphicsLayer {
                            translationY = -topHeaderHeightPx * (1f - topBarVisibility)
                            alpha = topBarVisibility.coerceIn(0f, 1f)
                        }
                ) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("classic_top_address_bar"),
                        color = barBg,
                        tonalElevation = 0.dp,
                        shadowElevation = 0.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                    val isHttps = currentDisplayUrl.startsWith("https://")
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    hasSiteBarColor -> barPrimaryContentColor.copy(alpha = if (isLightSiteBar) 0.10f else 0.20f)
                                    isHttps && (adBlockEnabled || dnsProvider.blocksAds) -> Color(0xFF10B981).copy(alpha = 0.14f)
                                    isHttps -> appTheme.primary.copy(alpha = 0.12f)
                                    else -> Color(0xFFF59E0B).copy(alpha = 0.16f)
                                }
                            )
                            .clickable { showProtectionDialog = true }
                            .testTag("webview_protection_shield")
                    ) {
                        Icon(
                            imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = "Site Security, AdBlocker & DNS",
                            tint = when {
                                hasSiteBarColor && isHttps -> barPrimaryContentColor
                                hasSiteBarColor -> if (isLightSiteBar) Color(0xFFB45309) else Color(0xFFFDE68A)
                                isHttps -> Color(0xFF10B981)
                                else -> Color(0xFFD97706)
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }

                        Spacer(modifier = Modifier.width(8.dp))

                        fun submitAddressInput(rawInput: String) {
                            keyboardController?.hide()
                            isEditingUrl = false
                            onClearSuggestions()
                            val target = rawInput.trim()
                            if (target.isNotEmpty()) {
                                val resolved = SystemWebViewEngine.formatAddressOrSearch(
                                    input = target,
                                    engineName = defaultSearchEngine,
                                    httpsOnly = latestHttpsOnly
                                )
                                navigateWebViewSafely(resolved, webViewInstance)
                            }
                        }

                        if (isEditingUrl) {
                            BasicTextField(
                                value = editedUrlText,
                                onValueChange = {
                                    editedUrlText = it
                                    onSuggestionQueryChange(it)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .focusRequester(addressFocusRequester)
                                    .testTag("browser_address_input"),
                                singleLine = true,
                                textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 14.sp),
                                cursorBrush = SolidColor(barAccentColor),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                                keyboardActions = KeyboardActions(
                                    onGo = { submitAddressInput(editedUrlText) },
                                    onSearch = { submitAddressInput(editedUrlText) },
                                    onDone = { submitAddressInput(editedUrlText) }
                                )
                            )
                            if (editedUrlText.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        editedUrlText = ""
                                        onClearSuggestions()
                                    },
                                    modifier = Modifier.size(40.dp).testTag("browser_address_clear_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear URL",
                                        tint = barSecondaryContentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { submitAddressInput(editedUrlText) },
                                    modifier = Modifier.size(40.dp).testTag("browser_address_go_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Go to URL",
                                        tint = barAccentColor,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        editedUrlText = currentDisplayUrl
                                        isEditingUrl = true
                                    }
                                    .testTag("browser_address_display"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = currentDisplayUrl,
                                    fontSize = 14.sp,
                                    color = barPrimaryContentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (isLoading) {
                                    webViewInstance?.stopLoading()
                                    isLoading = false
                                    hasPageCommitted = true
                                } else {
                                    pageError = null
                                    webViewInstance?.reload()
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                                tint = barSecondaryContentColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(36.dp).testTag("browser_more_options_button")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More Options", tint = barSecondaryContentColor, modifier = Modifier.size(20.dp))
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.testTag("browser_options_dropdown")
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = "Share", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    SystemWebViewEngine.sharePageUrl(context, pageTitle, currentDisplayUrl)
                                },
                                modifier = Modifier.testTag("menu_option_share")
                            )
                            DropdownMenuItem(
                                text = { Text("Add to Bookmark", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = "Bookmark", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onAddToBookmarks(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                    Toast.makeText(context, "Added to Bookmarks", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("menu_option_add_bookmark")
                            )
                            DropdownMenuItem(
                                text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = "Speed Dial", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onAddToSpeedDial(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                    Toast.makeText(context, "Added to Speed Dial", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("menu_option_add_speed_dial")
                            )
                            DropdownMenuItem(
                                text = { Text("Find in Page", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.FindInPage, contentDescription = "Find", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; showFindInPage = true },
                                modifier = Modifier.testTag("menu_option_find_in_page")
                            )
                            DropdownMenuItem(
                                text = { Text("Page Zoom", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.ZoomIn, contentDescription = "Webpage Zoom", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; showZoomBar = !showZoomBar },
                                modifier = Modifier.testTag("menu_option_zoom")
                            )
                            DropdownMenuItem(
                                text = { Text("Copy Link", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    clipboardManager.setText(AnnotatedString(currentDisplayUrl))
                                    Toast.makeText(context, "URL copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.testTag("menu_option_copy_link")
                            )
                            DropdownMenuItem(
                                text = { Text("Close Page", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Close, contentDescription = "Close", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; onClose() },
                                modifier = Modifier.testTag("menu_option_close")
                            )
                        }
                    }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = barBorder)

        AnimatedVisibility(
            visible = showFindInPage,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(70))
        ) {
            Column(modifier = Modifier.fillMaxWidth().background(barBg)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.FindInPage, contentDescription = null, tint = barAccentColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            if (it.isNotEmpty()) webViewInstance?.findAllAsync(it) else webViewInstance?.clearMatches()
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = barPrimaryContentColor, fontSize = 13.sp),
                        cursorBrush = SolidColor(barAccentColor),
                        decorationBox = { innerTextField ->
                            if (findQuery.isEmpty()) Text("Find in page...", fontSize = 13.sp, color = barSecondaryContentColor)
                            innerTextField()
                        }
                    )
                    IconButton(onClick = { webViewInstance?.findNext(false) }, modifier = Modifier.size(36.dp)) {
                        Text("▲", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    IconButton(onClick = { webViewInstance?.findNext(true) }, modifier = Modifier.size(36.dp)) {
                        Text("▼", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    IconButton(
                        onClick = { showFindInPage = false; findQuery = ""; webViewInstance?.clearMatches() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Find", tint = barSecondaryContentColor, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = barBorder)
            }
        }

        AnimatedVisibility(
            visible = showZoomBar,
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(70))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .testTag("browser_zoom_bar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.ZoomIn, contentDescription = null, tint = barAccentColor, modifier = Modifier.size(18.dp))
                    Text("Page Zoom", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = barPrimaryContentColor)
                    Slider(
                        value = webZoomPercent.coerceIn(70, 150).toFloat(),
                        onValueChange = { raw ->
                            onWebZoomChange(raw.roundToInt().coerceIn(70, 150))
                        },
                        valueRange = 70f..150f,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_zoom_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = barAccentColor,
                            activeTrackColor = barAccentColor,
                            inactiveTrackColor = barAccentColor.copy(alpha = 0.25f)
                        )
                    )
                    IconButton(
                        onClick = { onWebZoomChange(100) },
                        modifier = Modifier.size(48.dp).testTag("browser_zoom_reset_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = "Reset Page Zoom",
                            tint = if (webZoomPercent != 100) barAccentColor else barSecondaryContentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            showZoomBar = false
                            onOpenZoomSettings()
                        },
                        modifier = Modifier.size(48.dp).testTag("browser_zoom_settings_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Zoom Settings", tint = barSecondaryContentColor, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = { showZoomBar = false },
                        modifier = Modifier.size(48.dp).testTag("browser_zoom_close_btn")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Zoom Controls", tint = barSecondaryContentColor, modifier = Modifier.size(18.dp))
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = barBorder)
            }
        }
                }
            }

            if (isLoading && progress < 1f) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, webViewTopOffsetPx) }
                        .zIndex(5f),
                    color = barAccentColor,
                    trackColor = barBg
                )
            }

            val topPaddingDp = when {
                effectiveFullscreen -> 0.dp
                !hideAddressBarOnScroll -> topHeaderHeightDp
                else -> with(density) { webViewTopOffsetPx.coerceAtLeast(0).toDp() }
            }
            val bottomPaddingDp = if (isVideoFullscreenActive) {
                0.dp
            } else {
                with(density) { bottomOverlayHeightPx.coerceAtLeast(0).toDp() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = topPaddingDp, bottom = bottomPaddingDp)
                    .background(if (isVideoFullscreenActive) Color.Black else appTheme.background)
            ) {
            key(effectiveTabKey, webViewRecreateKey) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("system_webview_engine"),
                factory = { ctx ->
                    val session = pool.getOrCreate(effectiveTabKey) { WebView(ctx) }
                    val tabKeyForClient = effectiveTabKey
                    session.webView.apply {
                        (parent as? ViewGroup)?.removeView(this)
                        setBackgroundColor(webViewBgArgb)
                        SystemWebViewEngine.applySettings(this, runtimeConfig)
                        SystemWebViewEngine.installServiceWorkerBlocker()
                        SystemWebViewEngine.installYouTubeDocumentStartScript(this)
                        settings.setSupportMultipleWindows(shouldBlockPopups)
                        settings.javaScriptCanOpenWindowsAutomatically = !shouldBlockPopups
                        session.lastAppliedConfig = runtimeConfig to shouldBlockPopups
                        session.lastAppliedBgArgb = webViewBgArgb
                        if (session.lastDesktopMode == null) {
                            session.lastDesktopMode = desktopMode
                        }

                        runCatching { removeJavascriptInterface("BrowsonBlobBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onBlobData(dataUrl: String?, fileName: String?, mimeType: String?) {
                                    val cleanData = dataUrl?.trim().orEmpty()
                                    if (!cleanData.startsWith("data:", ignoreCase = true)) return
                                    val safeName = fileName?.trim()?.takeIf { it.isNotBlank() }
                                    val cd = safeName?.let { "attachment; filename=\"$it\"" }
                                    post {
                                        val enqueueHandler = latestOnEnqueueDownload
                                        if (enqueueHandler != null) {
                                            enqueueHandler(cleanData, "", cd, mimeType, -1L)
                                        }
                                    }
                                }
                            },
                            "BrowsonBlobBridge"
                        )

                        runCatching { removeJavascriptInterface("BrowsonLoginBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onCredentialsSubmitted(originUrl: String?, username: String?, password: String?) {
                                    if (isIncognitoMode || !latestSaveLoginDetails) return
                                    val u = username?.trim().orEmpty()
                                    val p = password.orEmpty()
                                    val resolvedPageUrl = originUrl?.trim()?.takeIf { it.isNotBlank() }
                                        ?: pageUrlHolder.get().orEmpty()
                                    if (u.isEmpty() || p.isEmpty() || resolvedPageUrl.isBlank()) return
                                    post {
                                        latestOnLoginCredentialsSubmitted(resolvedPageUrl, u, p)
                                    }
                                }
                            },
                            "BrowsonLoginBridge"
                        )

                        runCatching { removeJavascriptInterface("BrowsonFsBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onFullscreenChanged(inFullscreen: Boolean) {
                                    post {
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                        ) {
                                            domVideoFullscreen = inFullscreen
                                        }
                                    }
                                }
                            },
                            "BrowsonFsBridge"
                        )

                        var accumulatedScrollDy = 0
                        var lastBarToggleTimeMs = 0L
                        var lastLayoutResizeTimeMs = 0L
                        var lastTouchCssX = 0f
                        var lastTouchCssY = 0f
                        val hideThresholdPx = (48f * resources.displayMetrics.density).toInt().coerceAtLeast(72)
                        val showThresholdPx = (36f * resources.displayMetrics.density).toInt().coerceAtLeast(56)
                        val topSnapThresholdPx = (16f * resources.displayMetrics.density).toInt().coerceAtLeast(24)
                        val minScrollYToHidePx = (64f * resources.displayMetrics.density).toInt().coerceAtLeast(96)

                        addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                            if (bottom - top != oldBottom - oldTop) {
                                lastLayoutResizeTimeMs = android.os.SystemClock.uptimeMillis()
                            }
                        }

                        setOnTouchListener { v, event ->
                            if (event.actionMasked == MotionEvent.ACTION_DOWN ||
                                event.actionMasked == MotionEvent.ACTION_POINTER_DOWN ||
                                event.actionMasked == MotionEvent.ACTION_MOVE
                            ) {
                                val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                                lastTouchCssX = event.x / d
                                lastTouchCssY = event.y / d
                            }
                            false
                        }

                        setOnLongClickListener { view ->
                            val wv = view as? WebView ?: return@setOnLongClickListener false
                            if (session.isDestroyed || isWebViewDestroyed) return@setOnLongClickListener false
                            val hit = wv.hitTestResult
                            val hitType = hit.type
                            val hitExtra = hit.extra
                            val currentPage = pageUrlHolder.get().orEmpty()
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
                                    val resolved = SystemWebViewEngine.mergeLongPressTarget(
                                        hitType = hitType,
                                        hitExtra = hitExtra,
                                        jsJson = jsResult,
                                        pageUrl = currentPage
                                    )
                                    if (resolved != null) {
                                        longPressTarget = resolved
                                    }
                                }
                            }
                            hitType == WebView.HitTestResult.SRC_ANCHOR_TYPE ||
                                hitType == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE ||
                                hitType == WebView.HitTestResult.IMAGE_TYPE
                        }

                        setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                            if (session.isDestroyed || isWebViewDestroyed) return@setOnScrollChangeListener
                            if ((!latestHideAddressBarOnScroll && !latestHideToolbarOnScroll) ||
                                latestCapturePreviewSignal || !latestIsScreenActive ||
                                latestIsEditingUrl || latestShowFindInPage || latestShowZoomBar ||
                                SystemWebViewEngine.isPureBenchmarkHost(pageUrlHolder.get())
                            ) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }
                            val now = android.os.SystemClock.uptimeMillis()
                            if (now - lastLayoutResizeTimeMs < 220L) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }
                            val dy = scrollY - oldScrollY
                            if (dy == 0) return@setOnScrollChangeListener

                            if (scrollY <= topSnapThresholdPx) {
                                accumulatedScrollDy = 0
                                if (!latestBarsVisible && now - lastBarToggleTimeMs > 180L) {
                                    lastBarToggleTimeMs = now
                                    onBarsVisibilityChange(true)
                                }
                                return@setOnScrollChangeListener
                            }

                            if (now - lastBarToggleTimeMs < 320L) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }

                            if (abs(dy) <= 2) return@setOnScrollChangeListener

                            if ((dy > 0 && accumulatedScrollDy < 0) || (dy < 0 && accumulatedScrollDy > 0)) {
                                accumulatedScrollDy = 0
                            }
                            accumulatedScrollDy += dy
                            if (accumulatedScrollDy > hideThresholdPx && scrollY > minScrollYToHidePx) {
                                accumulatedScrollDy = 0
                                if (latestBarsVisible) {
                                    lastBarToggleTimeMs = now
                                    onBarsVisibilityChange(false)
                                }
                            } else if (accumulatedScrollDy < -showThresholdPx) {
                                accumulatedScrollDy = 0
                                if (!latestBarsVisible) {
                                    lastBarToggleTimeMs = now
                                    onBarsVisibilityChange(true)
                                }
                            }
                        }

                        setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                            val cleanUrl = dlUrl?.trim().orEmpty()
                            if (cleanUrl.isBlank()) return@setDownloadListener
                            val resolvedMime = BrowserDownloadManager.resolveMimeType(cleanUrl, mimetype)
                            val fileName = BrowserDownloadManager.guessSafeFileName(cleanUrl, contentDisposition, resolvedMime)
                            val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }

                            if (cleanUrl.startsWith("blob:", ignoreCase = true)) {
                                val escapedUrl = org.json.JSONObject.quote(cleanUrl)
                                val escapedName = org.json.JSONObject.quote(fileName)
                                val escapedMime = org.json.JSONObject.quote(mimetype ?: "")
                                val blobScript = """
                                    (function() {
                                        try {
                                            fetch($escapedUrl).then(function(r) { return r.blob(); }).then(function(blob) {
                                                var reader = new FileReader();
                                                reader.onloadend = function() {
                                                    if (window.BrowsonBlobBridge && typeof reader.result === 'string') {
                                                        window.BrowsonBlobBridge.onBlobData(reader.result, $escapedName, $escapedMime || blob.type || '');
                                                    }
                                                };
                                                reader.readAsDataURL(blob);
                                            }).catch(function() {});
                                        } catch (e) {}
                                    })();
                                """.trimIndent()
                                runCatching { evaluateJavascript(blobScript, null) }
                                if (latestOnEnqueueDownload == null) {
                                    Toast.makeText(ctx, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                                }
                                return@setDownloadListener
                            }

                            val enqueueHandler = latestOnEnqueueDownload
                            if (enqueueHandler != null) {
                                enqueueHandler(cleanUrl, userAgent.orEmpty(), contentDisposition, mimetype, contentLength)
                            } else {
                                latestOnDownloadStarted(fileName, cleanUrl, contentLength.coerceAtLeast(0L), ext)
                                Toast.makeText(ctx, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val reqUri = request?.url ?: return false
                                val reqUrl = reqUri.toString()
                                val scheme = reqUri.scheme?.lowercase().orEmpty()
                                val host = reqUri.host?.lowercase()

                                if (scheme == "http" || scheme == "https") {
                                    val currentPageUrl = pageUrlHolder.get().orEmpty()
                                    val inYouTube = YouTubeAdBlocker.isYouTubeContext(
                                        pageUrl = currentPageUrl,
                                        requestUrl = reqUrl,
                                        isMainFrame = request?.isForMainFrame == true
                                    )
                                    if (inYouTube) {
                                        if (YouTubeAdBlocker.shouldBlockNavigation(reqUrl, currentPageUrl)) {
                                            return true
                                        }
                                        if (latestHttpsOnly && scheme == "http") {
                                            view?.loadUrl(reqUrl.replaceFirst("http://", "https://"))
                                            return true
                                        }
                                        return false
                                    }
                                    ContentBlockerEngine.shouldBlockNavigation(reqUrl, currentPageUrl)?.let { decision ->
                                        onAdBlocked()
                                        if (decision.category == BlockerCategory.MALWARE) {
                                            view?.post {
                                                blockedSecurityTarget = reqUrl to decision
                                                isLoading = false
                                                hasPageCommitted = true
                                            }
                                        }
                                        return true
                                    }
                                    if (latestAdBlock && WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHostHolder.get())) {
                                        ContentBlockerEngine.recordFallbackAdBlocked(
                                            host = host.orEmpty(),
                                            pageHost = pageHostHolder.get().orEmpty(),
                                            rule = "WebViewAdBlocker"
                                        )
                                        onAdBlocked()
                                        return true
                                    }
                                    val isGetRequest = request?.method == null || request.method.equals("GET", ignoreCase = true)
                                    val preserveAuthUrl = !isGetRequest || WebLoginScripts.isAuthFlowUrl(reqUrl)
                                    if (latestHttpsOnly && scheme == "http") {
                                        val httpsUrl = reqUrl.replaceFirst("http://", "https://")
                                        val upgraded = if (preserveAuthUrl) httpsUrl else ContentBlockerEngine.stripTrackingQueryParams(httpsUrl)
                                        view?.loadUrl(upgraded)
                                        return true
                                    }
                                    if (!preserveAuthUrl) {
                                        val cleanedUrl = ContentBlockerEngine.stripTrackingQueryParams(reqUrl)
                                        if (cleanedUrl != reqUrl) {
                                            view?.loadUrl(cleanedUrl)
                                            return true
                                        }
                                    }
                                    return false
                                }

                                if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "view-source" || scheme == "javascript") {
                                    return false
                                }

                                if (scheme == "intent") {
                                    val handled = runCatching {
                                        val intent = Intent.parseUri(reqUrl, Intent.URI_INTENT_SCHEME).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        if (intent.resolveActivity(ctx.packageManager) != null) {
                                            ctx.startActivity(intent)
                                            true
                                        } else {
                                            val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                                            if (!fallbackUrl.isNullOrBlank() &&
                                                (fallbackUrl.startsWith("http://", ignoreCase = true) || fallbackUrl.startsWith("https://", ignoreCase = true))
                                            ) {
                                                view?.loadUrl(fallbackUrl)
                                            }
                                            true
                                        }
                                    }.getOrDefault(false)
                                    if (handled) return true
                                }

                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, reqUri).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    if (intent.resolveActivity(ctx.packageManager) != null) {
                                        ctx.startActivity(intent)
                                    }
                                }
                                return true
                            }

                            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                val reqUri = request?.url ?: return super.shouldInterceptRequest(view, request)
                                val reqUrl = reqUri.toString()
                                val scheme = reqUri.scheme?.lowercase().orEmpty()
                                if (scheme != "http" && scheme != "https") return super.shouldInterceptRequest(view, request)

                                val host = reqUri.host?.lowercase()
                                val pageHost = pageHostHolder.get()
                                val pageUrl = pageUrlHolder.get().orEmpty()
                                val effectivePageUrl = ContentBlockerEngine.resolveEffectivePageUrl(pageUrl, request.requestHeaders)

                                // YouTube uses exclusively its own dedicated ad blocker; bypass all browser/system blockers inside YouTube
                                if (YouTubeAdBlocker.isYouTubeContext(effectivePageUrl, reqUrl, isMainFrame = request.isForMainFrame)) {
                                    YouTubeAdBlocker.shouldInterceptRequest(request, effectivePageUrl)?.let { ytBlocked ->
                                        return ytBlocked
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                if (request.isForMainFrame) {
                                    SystemWebViewEngine.updateActivePageUrl(reqUrl)
                                    ContentBlockerEngine.shouldBlockMainFrameSecurity(reqUrl)?.let { decision ->
                                        onAdBlocked()
                                        view?.post {
                                            blockedSecurityTarget = reqUrl to decision
                                            isLoading = false
                                            hasPageCommitted = true
                                        }
                                        return ContentBlockerEngine.buildSecurityBlockedHtmlResponse(decision)
                                    }
                                }

                                val inferredType = ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)

                                ContentBlockerEngine.shouldInterceptWebResource(request, effectivePageUrl, inferredType)?.let { blocked ->
                                    onAdBlocked()
                                    return blocked
                                }

                                if (latestAdBlock &&
                                    WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHost)
                                ) {
                                    ContentBlockerEngine.recordFallbackAdBlocked(
                                        host = host.orEmpty(),
                                        pageHost = pageHost.orEmpty(),
                                        rule = "WebViewAdBlocker"
                                    )
                                    onAdBlocked()
                                    return WebViewAdBlocker.blockedResponse(reqUrl, inferredType)
                                }

                                val provider = latestDnsProvider
                                val customDns = latestCustomDns
                                val usesCustomOrDohDns = provider != DnsProvider.SYSTEM || customDns != null
                                if (!host.isNullOrBlank()) {
                                    if (!usesCustomOrDohDns) {
                                        if (request.isForMainFrame) {
                                            WebViewDnsResolver.prefetchHostAsync(host, provider, customDns) { dnsResult ->
                                                lastReportedHost.set(host)
                                                onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                            }
                                        }
                                    } else if (request.isForMainFrame) {
                                        val dnsResult = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                            ?: WebViewDnsResolver.resolveHost(host, provider, customDns)
                                        lastReportedHost.set(host)
                                        onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                        if (dnsResult.isBlocked) {
                                            val providerLabel = customDns?.name ?: provider.label
                                            ContentBlockerEngine.recordDnsBlockedEvent(
                                                host = host,
                                                pageHost = pageHost.orEmpty(),
                                                providerLabel = providerLabel
                                            )
                                            onDnsBlocked()
                                            return ContentBlockerEngine.buildDnsBlockedHtmlResponse(host, providerLabel)
                                        }
                                    } else if (host != pageHost) {
                                        val cached = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                        if (cached != null) {
                                            if (lastReportedHost.get() == null) {
                                                lastReportedHost.set(host)
                                                onHostResolved(host, cached.ips.firstOrNull(), cached.latencyMs)
                                            }
                                            if (cached.isBlocked) {
                                                ContentBlockerEngine.recordDnsBlockedEvent(
                                                    host = host,
                                                    pageHost = pageHost.orEmpty(),
                                                    providerLabel = customDns?.name ?: provider.label
                                                )
                                                onDnsBlocked()
                                                return WebViewAdBlocker.blockedResponse(reqUrl, inferredType)
                                            }
                                        } else {
                                            WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            private fun extractAndApplySiteThemeColor(wv: WebView?, targetUrl: String?) {
                                val brandColor = SiteThemeColorExtractor.resolveBrandColorForHost(targetUrl)
                                if (brandColor != null) {
                                    session.siteThemeColorArgb = brandColor
                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                        extractedDomSiteColorArgb = brandColor
                                    }
                                    return
                                }
                                if (wv == null || session.isDestroyed || isWebViewDestroyed) return
                                runCatching {
                                    wv.evaluateJavascript(SiteThemeColorExtractor.buildExtractSiteColorJs()) { rawColor ->
                                        if (session.isDestroyed || isWebViewDestroyed) return@evaluateJavascript
                                        val parsed = SiteThemeColorExtractor.parseCssColorToArgb(rawColor)
                                        session.siteThemeColorArgb = parsed
                                        if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                            extractedDomSiteColorArgb = parsed
                                        }
                                    }
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                session.isLoading = true
                                session.pageError = null
                                val startedPageKey = SystemWebViewEngine.normalizePreviewPageKey(url)
                                if (startedPageKey.isNotBlank() &&
                                    (startedPageKey != session.previewCapturedPageKey || session.pendingBackForwardPreviewUpdate)
                                ) {
                                    session.previewCaptureGeneration++
                                    if (latestOnRestoreCachedTabPreview(tabKeyForClient, startedPageKey)) {
                                        session.previewCapturedPageKey = startedPageKey
                                        session.previewLockedForCurrentPage = true
                                        session.pendingBackForwardPreviewUpdate = false
                                    } else {
                                        session.previewLockedForCurrentPage = false
                                    }
                                }
                                if (url != null && url != lastCommittedUrlHolder.get()) {
                                    session.hasPageCommitted = false
                                    session.progress = 0f
                                }
                                url?.let { session.currentDisplayUrl = it }
                                val startedTargetUrl = url ?: session.currentDisplayUrl
                                SystemWebViewEngine.updateActivePageUrl(startedTargetUrl)
                                val startedHost = runCatching { Uri.parse(startedTargetUrl).host?.lowercase() }.getOrNull()
                                val previousHost = pageHostHolder.get()?.lowercase()
                                val immediateBrand = SiteThemeColorExtractor.resolveBrandColorForHost(startedTargetUrl)
                                if (immediateBrand != null) {
                                    session.siteThemeColorArgb = immediateBrand
                                } else if (startedHost != null && startedHost != previousHost) {
                                    session.siteThemeColorArgb = null
                                }
                                if (YouTubeAdBlocker.isYouTubePage(startedTargetUrl)) {
                                    SystemWebViewEngine.warmUpYouTubeHosts()
                                    YouTubeAdBlocker.buildYouTubeAdBlockJs(startedTargetUrl)?.let { ytAdJs ->
                                        runCatching { view?.evaluateJavascript(ytAdJs, null) }
                                    }
                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(startedTargetUrl)?.let { ytLayoutJs ->
                                        runCatching { view?.evaluateJavascript(ytLayoutJs, null) }
                                    }
                                } else {
                                    runCatching {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    }
                                }
                                if (!isCurrentTab) return

                                isLoading = true
                                pageError = null
                                autofillSuggestions = emptyList()
                                autofillBarDismissed = false
                                domVideoFullscreen = false
                                currentCommittedTabId.set(tabKeyForClient)
                                if (immediateBrand != null || (startedHost != null && startedHost != previousHost)) {
                                    extractedDomSiteColorArgb = immediateBrand
                                }
                                if (url != null && url != lastCommittedUrlHolder.get()) {
                                    hasPageCommitted = false
                                    progress = 0f
                                    onBarsVisibilityChange(true)
                                }
                                url?.let {
                                    pageUrlHolder.set(it)
                                    pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                    currentDisplayUrl = it
                                    onNavigationUpdate(it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                }
                            }

                            private fun injectLoginScriptsAndDetectAutofill(wv: WebView?, targetUrl: String) {
                                if (wv == null || session.isDestroyed || isWebViewDestroyed) return
                                if (isIncognitoMode || !latestSaveLoginDetails) {
                                    autofillSuggestions = emptyList()
                                    return
                                }
                                if (targetUrl.isBlank() || targetUrl.startsWith("about:", ignoreCase = true)) {
                                    autofillSuggestions = emptyList()
                                    return
                                }
                                runCatching {
                                    wv.evaluateJavascript(WebLoginScripts.buildLoginCaptureJs(), null)
                                    val matching = latestSavedLoginsForSite(targetUrl)
                                    if (matching.isEmpty()) {
                                        autofillSuggestions = emptyList()
                                    } else {
                                        val detectJs = WebLoginScripts.buildDetectLoginFormJs()
                                        fun probeForm() {
                                            if (session.isDestroyed || isWebViewDestroyed) return
                                            runCatching {
                                                wv.evaluateJavascript(detectJs) { rawResult ->
                                                    val clean = rawResult?.trim()?.removeSurrounding("\"")
                                                        ?.replace("\\\"", "\"")
                                                        .orEmpty()
                                                    val hasLoginForm = runCatching {
                                                        val json = org.json.JSONObject(clean)
                                                        json.optBoolean("hasPasswordField") || json.optBoolean("hasUsernameField")
                                                    }.getOrDefault(false)
                                                    autofillSuggestions = if (hasLoginForm) matching else emptyList()
                                                }
                                            }
                                        }
                                        probeForm()
                                        wv.postDelayed({ probeForm() }, 600L)
                                    }
                                }
                            }

                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                super.onPageCommitVisible(view, url)
                                if (session.isDestroyed || isWebViewDestroyed) return
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                session.hasPageCommitted = true
                                url?.let { session.currentDisplayUrl = it }
                                if (isCurrentTab) {
                                    url?.let { lastCommittedUrlHolder.set(it) }
                                    hasPageCommitted = true
                                    currentCommittedTabId.set(tabKeyForClient)
                                }
                                val targetUrl = url ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                                runCatching {
                                    if (inYouTube) {
                                        YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                            view?.evaluateJavascript(ytAdJs, null)
                                        }
                                    } else {
                                        if (latestAdBlock && !SystemWebViewEngine.isPureBenchmarkHost(targetUrl)) {
                                            view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                                        }
                                        ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                            view?.evaluateJavascript(cosmeticJs, null)
                                        }
                                    }
                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                        view?.evaluateJavascript(ytJs, null)
                                    }
                                    view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    view?.evaluateJavascript(
                                        SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom),
                                        null
                                    )
                                }
                                extractAndApplySiteThemeColor(view, targetUrl)
                                val commitPageKey = SystemWebViewEngine.normalizePreviewPageKey(targetUrl)
                                if (session.pendingBackForwardPreviewUpdate &&
                                    commitPageKey.isNotBlank() &&
                                    latestOnRestoreCachedTabPreview(tabKeyForClient, commitPageKey)
                                ) {
                                    session.previewCapturedPageKey = commitPageKey
                                    session.previewLockedForCurrentPage = true
                                    session.pendingBackForwardPreviewUpdate = false
                                    session.previewCaptureGeneration++
                                } else if (!session.previewLockedForCurrentPage || session.previewCapturedPageKey != commitPageKey) {
                                    val gen = session.previewCaptureGeneration
                                    view?.postDelayed({
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            session.previewCaptureGeneration == gen &&
                                            view.scrollY <= 4
                                        ) {
                                            captureTopPreviewForPage(
                                                targetTabId = tabKeyForClient,
                                                view = view,
                                                rawUrl = targetUrl,
                                                lockAfterSuccess = false
                                            )
                                        }
                                    }, 250L)
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                if (session.isDestroyed || isWebViewDestroyed) return
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                val targetUrl = url ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                val previousHistoryUrl = lastHistoryUrlHolder.getAndSet(targetUrl)
                                val baseChanged = targetUrl.substringBefore('#') != previousHistoryUrl?.substringBefore('#')

                                url?.let {
                                    session.currentDisplayUrl = it
                                    SystemWebViewEngine.updateActivePageUrl(it)
                                }
                                view?.title?.let { session.pageTitle = it }

                                if (isCurrentTab && url != null) {
                                    pageUrlHolder.set(url)
                                    val nowMs = android.os.SystemClock.uptimeMillis()
                                    val shouldNotifyUi = baseChanged ||
                                        (nowMs - lastSpaNavUpdateMsHolder.get()) >= 200L
                                    if (shouldNotifyUi) {
                                        lastSpaNavUpdateMsHolder.set(nowMs)
                                        pageHostHolder.set(runCatching { Uri.parse(url).host }.getOrNull())
                                        currentDisplayUrl = url
                                        onNavigationUpdate(url, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                    }
                                }
                                if (session.pendingBackForwardPreviewUpdate && url != null) {
                                    val bfPageKey = SystemWebViewEngine.normalizePreviewPageKey(url)
                                    if (bfPageKey.isNotBlank() && latestOnRestoreCachedTabPreview(tabKeyForClient, bfPageKey)) {
                                        session.previewCapturedPageKey = bfPageKey
                                        session.previewLockedForCurrentPage = true
                                        session.pendingBackForwardPreviewUpdate = false
                                        session.previewCaptureGeneration++
                                    } else if (bfPageKey.isNotBlank()) {
                                        session.previewLockedForCurrentPage = false
                                        val gen = session.previewCaptureGeneration
                                        view?.postDelayed({
                                            if (!session.isDestroyed && !isWebViewDestroyed &&
                                                session.previewCaptureGeneration == gen &&
                                                view.scrollY <= 4
                                            ) {
                                                captureTopPreviewForPage(
                                                    targetTabId = tabKeyForClient,
                                                    view = view,
                                                    rawUrl = url,
                                                    lockAfterSuccess = true
                                                )
                                            }
                                        }, 260L)
                                    }
                                }
                                if (baseChanged && targetUrl != previousHistoryUrl) {
                                    val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                                    runCatching {
                                        if (inYouTube) {
                                            YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                                view?.evaluateJavascript(ytAdJs, null)
                                            }
                                        } else {
                                            ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                                view?.evaluateJavascript(cosmeticJs, null)
                                            }
                                        }
                                        SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                            view?.evaluateJavascript(ytJs, null)
                                        }
                                        view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                        if (latestWebZoomPercent != 100 || !latestPinchToZoom) {
                                            view?.evaluateJavascript(
                                                SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom),
                                                null
                                            )
                                        }
                                    }
                                    if (!isIncognitoMode && latestKeepWebsitesLoggedIn) {
                                        SystemWebViewEngine.flushCookies()
                                    }
                                    if (isCurrentTab) {
                                        autofillBarDismissed = false
                                        injectLoginScriptsAndDetectAutofill(view, targetUrl)
                                    }
                                    extractAndApplySiteThemeColor(view, targetUrl)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (session.isDestroyed || isWebViewDestroyed) return
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                session.isLoading = false
                                session.hasPageCommitted = true
                                url?.let { session.currentDisplayUrl = it }
                                view?.title?.let { session.pageTitle = it }
                                if (isCurrentTab) {
                                    isLoading = false
                                    hasPageCommitted = true
                                    currentCommittedTabId.set(tabKeyForClient)
                                    url?.let {
                                        lastCommittedUrlHolder.set(it)
                                        pageUrlHolder.set(it)
                                        pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                        currentDisplayUrl = it
                                        onNavigationUpdate(it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, true)
                                    }
                                    view?.title?.let { pageTitle = it }
                                }
                                val targetUrl = url ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                val isPureBenchmark = SystemWebViewEngine.isPureBenchmarkHost(targetUrl)
                                val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                                runCatching {
                                    if (inYouTube) {
                                        YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                            view?.evaluateJavascript(ytAdJs, null)
                                        }
                                    } else {
                                        if (latestAdBlock && !isPureBenchmark) {
                                            view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                                        }
                                        ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                            view?.evaluateJavascript(cosmeticJs, null)
                                        }
                                    }
                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                        view?.evaluateJavascript(ytJs, null)
                                    }
                                    view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    if (latestForceDark && !SystemWebViewEngine.supportsNativeForceDark()) {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildForceDarkFallbackJs(true), null)
                                    } else {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildForceDarkFallbackJs(false), null)
                                    }
                                    if (latestReaderMode) {
                                        view?.evaluateJavascript(READER_MODE_JS, null)
                                    }
                                    view?.evaluateJavascript(
                                        SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom),
                                        null
                                    )
                                }
                                extractAndApplySiteThemeColor(view, targetUrl)
                                view?.postDelayed({
                                    if (!session.isDestroyed && !isWebViewDestroyed) {
                                        extractAndApplySiteThemeColor(view, targetUrl)
                                    }
                                }, 350L)
                                if (!isIncognitoMode && latestKeepWebsitesLoggedIn) {
                                    SystemWebViewEngine.flushCookies()
                                }
                                if (isCurrentTab) {
                                    injectLoginScriptsAndDetectAutofill(view, targetUrl)
                                }
                                val finishPageKey = SystemWebViewEngine.normalizePreviewPageKey(targetUrl)
                                if ((session.pendingBackForwardPreviewUpdate || session.previewCapturedPageKey != finishPageKey) &&
                                    finishPageKey.isNotBlank() &&
                                    latestOnRestoreCachedTabPreview(tabKeyForClient, finishPageKey)
                                ) {
                                    session.previewCapturedPageKey = finishPageKey
                                    session.previewLockedForCurrentPage = true
                                    session.pendingBackForwardPreviewUpdate = false
                                    session.previewCaptureGeneration++
                                } else if (!session.previewLockedForCurrentPage ||
                                    session.previewCapturedPageKey != finishPageKey ||
                                    session.pendingBackForwardPreviewUpdate
                                ) {
                                    val gen = session.previewCaptureGeneration
                                    if (view != null && view.scrollY <= 4) {
                                        captureTopPreviewForPage(
                                            targetTabId = tabKeyForClient,
                                            view = view,
                                            rawUrl = targetUrl,
                                            lockAfterSuccess = false
                                        )
                                    }
                                    view?.postDelayed({
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            session.previewCaptureGeneration == gen
                                        ) {
                                            if (view.scrollY <= 4) {
                                                captureTopPreviewForPage(
                                                    targetTabId = tabKeyForClient,
                                                    view = view,
                                                    rawUrl = targetUrl,
                                                    lockAfterSuccess = true
                                                )
                                            } else if (session.previewCapturedPageKey == finishPageKey) {
                                                session.previewLockedForCurrentPage = true
                                                session.pendingBackForwardPreviewUpdate = false
                                            }
                                        }
                                    }, 320L)
                                    view?.postDelayed({
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            session.previewCaptureGeneration == gen &&
                                            !session.previewLockedForCurrentPage &&
                                            view.scrollY <= 4
                                        ) {
                                            captureTopPreviewForPage(
                                                targetTabId = tabKeyForClient,
                                                view = view,
                                                rawUrl = targetUrl,
                                                lockAfterSuccess = true
                                            )
                                        }
                                    }, 850L)
                                }
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (session.isDestroyed || isWebViewDestroyed) return
                                if (request?.isForMainFrame == true) {
                                    val errorCode = error?.errorCode ?: ERROR_UNKNOWN
                                    val rawDesc = error?.description?.toString()?.trim().orEmpty()
                                    if (rawDesc.contains("ERR_ABORTED", ignoreCase = true)) {
                                        return
                                    }
                                    val reqUrl = request.url?.toString().orEmpty()
                                    val activeUrl = pageUrlHolder.get().ifBlank { session.currentDisplayUrl }
                                    if (reqUrl.isNotBlank() && activeUrl.isNotBlank()) {
                                        val reqHost = runCatching { Uri.parse(reqUrl).host?.lowercase() }.getOrNull()
                                        val activeHost = runCatching { Uri.parse(activeUrl).host?.lowercase() }.getOrNull()
                                        if (reqHost != null && activeHost != null && reqHost != activeHost) {
                                            return
                                        }
                                    }
                                    if (blockedSecurityTarget != null || errorCode == ERROR_UNSAFE_RESOURCE) {
                                        return
                                    }
                                    val msg = rawDesc.ifBlank { "Unable to load page" }
                                    session.isLoading = false
                                    session.hasPageCommitted = true
                                    session.pageError = msg
                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                        isLoading = false
                                        hasPageCommitted = true
                                        pageError = msg
                                    }
                                }
                            }

                            override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                                handler?.cancel()
                                if (session.isDestroyed || isWebViewDestroyed) return
                                if (blockedSecurityTarget != null) return
                                val errHost = runCatching { Uri.parse(error?.url.orEmpty()).host?.lowercase() }.getOrNull()
                                val activeHost = pageHostHolder.get()?.lowercase()
                                if (session.hasPageCommitted && errHost != null && activeHost != null && errHost != activeHost) {
                                    return
                                }
                                val msg = "Secure connection failed (SSL certificate error)"
                                session.isLoading = false
                                session.hasPageCommitted = true
                                session.pageError = msg
                                if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                    isLoading = false
                                    hasPageCommitted = true
                                    pageError = msg
                                }
                            }

                            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                session.isDestroyed = true
                                pool.remove(tabKeyForClient)
                                session.isLoading = false
                                session.hasPageCommitted = true
                                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() == true else true
                                val msg = if (didCrash) {
                                    "Web page renderer stopped unexpectedly. Tap Retry to reload."
                                } else {
                                    "Web renderer ran low on memory. Tap Retry to reload."
                                }
                                session.pageError = msg
                                if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                    if (webViewInstance === view) webViewInstance = null
                                    if (activeSession === session) activeSession = null
                                    isLoading = false
                                    hasPageCommitted = true
                                    pageError = msg
                                }
                                return true
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun getDefaultVideoPoster(): Bitmap = DEFAULT_VIDEO_POSTER_BITMAP

                            override fun onPermissionRequest(request: PermissionRequest?) {
                                if (request == null) return
                                val originScheme = request.origin?.scheme?.lowercase().orEmpty()
                                val safeProtectedResources = if (originScheme == "https") {
                                    request.resources.filter { res ->
                                        res == PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID ||
                                            res == PermissionRequest.RESOURCE_MIDI_SYSEX
                                    }
                                } else {
                                    emptyList()
                                }
                                if (safeProtectedResources.isNotEmpty() && safeProtectedResources.size == request.resources.size) {
                                    runCatching { request.grant(safeProtectedResources.toTypedArray()) }
                                } else {
                                    runCatching { request.deny() }
                                }
                            }

                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                val nextProg = newProgress / 100f
                                session.progress = nextProg
                                if (newProgress >= 35) session.hasPageCommitted = true
                                if (newProgress == 100) {
                                    session.isLoading = false
                                    session.hasPageCommitted = true
                                }
                                if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                    if (abs(nextProg - progress) >= 0.02f || newProgress == 100 || newProgress == 0) {
                                        progress = nextProg
                                    }
                                    if (newProgress >= 35 && !hasPageCommitted) {
                                        hasPageCommitted = true
                                    }
                                    if (newProgress == 100) {
                                        isLoading = false
                                        hasPageCommitted = true
                                    }
                                }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                title?.let {
                                    session.pageTitle = it
                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                        pageTitle = it
                                    }
                                }
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: android.os.Message?
                            ): Boolean {
                                val currentPageUrl = pageUrlHolder.get().orEmpty()
                                val currentPageHost = pageHostHolder.get().orEmpty()
                                val inYouTubeWindow = YouTubeAdBlocker.isYouTubePage(currentPageUrl)
                                if (inYouTubeWindow) {
                                    if (!isUserGesture) return false
                                } else if (latestShouldBlockPopups && !isUserGesture) {
                                    ContentBlockerEngine.recordPopupBlocked(
                                        host = currentPageHost.ifBlank { "popup-window" },
                                        pageHost = currentPageHost,
                                        rule = "window.open-no-gesture"
                                    )
                                    onAdBlocked()
                                    return false
                                }
                                val hit = runCatching { view?.hitTestResult }.getOrNull()
                                val hitExtra = hit?.extra?.trim().orEmpty()
                                if (hitExtra.startsWith("http://", ignoreCase = true) ||
                                    hitExtra.startsWith("https://", ignoreCase = true)
                                ) {
                                    if (inYouTubeWindow) {
                                        if (YouTubeAdBlocker.shouldBlockNavigation(hitExtra, currentPageUrl)) {
                                            return false
                                        }
                                        latestOnOpenUrlInNewTab(hitExtra, isIncognitoMode)
                                        return false
                                    }
                                    val hitHost = runCatching { Uri.parse(hitExtra).host?.lowercase() }.getOrNull()
                                    val navDecision = ContentBlockerEngine.shouldBlockNavigation(hitExtra, currentPageUrl)
                                    val isFallbackAd = latestAdBlock &&
                                        WebViewAdBlocker.isBlockedRequest(hitExtra, hitHost, currentPageHost)
                                    if (navDecision != null || isFallbackAd) {
                                        ContentBlockerEngine.recordPopupBlocked(
                                            host = hitHost.orEmpty().ifBlank { "popup-window" },
                                            pageHost = currentPageHost,
                                            rule = navDecision?.matchedRule ?: "popup-target-blank"
                                        )
                                        onAdBlocked()
                                        return false
                                    }
                                    val cleaned = ContentBlockerEngine.stripTrackingQueryParams(hitExtra)
                                    latestOnOpenUrlInNewTab(cleaned, isIncognitoMode)
                                    return false
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val inspectorView = WebView(ctx).apply {
                                    settings.javaScriptEnabled = false
                                    webViewClient = object : WebViewClient() {
                                        var handled = false
                                        private fun inspectAndRoute(targetUrl: String?): Boolean {
                                            if (handled) return true
                                            handled = true
                                            val cleanTarget = targetUrl?.trim().orEmpty()
                                            if (cleanTarget.startsWith("http://", ignoreCase = true) ||
                                                cleanTarget.startsWith("https://", ignoreCase = true)
                                            ) {
                                                if (inYouTubeWindow) {
                                                    if (!YouTubeAdBlocker.shouldBlockNavigation(cleanTarget, currentPageUrl)) {
                                                        latestOnOpenUrlInNewTab(cleanTarget, isIncognitoMode)
                                                    }
                                                } else {
                                                    val targetHost = runCatching { Uri.parse(cleanTarget).host?.lowercase() }.getOrNull()
                                                    val decision = ContentBlockerEngine.shouldBlockNavigation(cleanTarget, currentPageUrl)
                                                    val isFallbackBlocked = latestAdBlock &&
                                                        WebViewAdBlocker.isBlockedRequest(cleanTarget, targetHost, currentPageHost)
                                                    if (decision != null || isFallbackBlocked) {
                                                        ContentBlockerEngine.recordPopupBlocked(
                                                            host = targetHost.orEmpty().ifBlank { "popup-window" },
                                                            pageHost = currentPageHost,
                                                            rule = decision?.matchedRule ?: "popup-window"
                                                        )
                                                        onAdBlocked()
                                                    } else {
                                                        val cleaned = ContentBlockerEngine.stripTrackingQueryParams(cleanTarget)
                                                        latestOnOpenUrlInNewTab(cleaned, isIncognitoMode)
                                                    }
                                                }
                                            }
                                            post {
                                                runCatching {
                                                    stopLoading()
                                                    destroy()
                                                }
                                            }
                                            return true
                                        }

                                        override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                            return inspectAndRoute(req?.url?.toString())
                                        }

                                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                            if (url?.startsWith("http", ignoreCase = true) == true) {
                                                inspectAndRoute(url)
                                            }
                                        }
                                    }
                                    postDelayed({
                                        runCatching {
                                            stopLoading()
                                            destroy()
                                        }
                                    }, 2000L)
                                }
                                transport.webView = inspectorView
                                resultMsg.sendToTarget()
                                return true
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                customFullscreenView = view
                                customViewCallback = callback
                                latestOnVideoFullscreenChange(true)
                            }

                            override fun onHideCustomView() {
                                customFullscreenView = null
                                customViewCallback = null
                                latestOnVideoFullscreenChange(domVideoFullscreen)
                            }
                        }

                        val startUrl = if (httpsOnlyMode && url.startsWith("http://", ignoreCase = true)) {
                            "https://" + url.substring(7)
                        } else {
                            url
                        }
                        val alreadyLoaded = session.loadedNavId == tabNavId &&
                            (this.url != null || session.loadedUrl.isNotBlank())
                        if (alreadyLoaded) {
                            val restoredUrl = session.currentDisplayUrl.ifBlank { this.url ?: startUrl }
                            val restoredTitle = session.pageTitle.ifBlank { this.title ?: restoredUrl }
                            currentDisplayUrl = restoredUrl
                            pageTitle = restoredTitle
                            pageUrlHolder.set(restoredUrl)
                            pageHostHolder.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                            lastCommittedUrlHolder.set(restoredUrl)
                            progress = session.progress
                            isLoading = session.isLoading
                            hasPageCommitted = session.hasPageCommitted || this.url != null
                            pageError = session.pageError
                            blockedSecurityTarget = null
                            wasReaderApplied = session.wasReaderApplied
                            extractedDomSiteColorArgb = session.siteThemeColorArgb
                                ?: SiteThemeColorExtractor.resolveBrandColorForHost(restoredUrl)
                            currentCommittedTabId.set(tabKeyForClient)
                            runCatching { onResume() }
                            post {
                                onNavigationUpdate(restoredUrl, restoredTitle, canGoBack(), canGoForward(), false)
                            }
                        } else {
                            session.loadedNavId = tabNavId
                            session.lastDesktopMode = desktopMode
                            navigateWebViewSafely(startUrl, this, session)
                        }
                        activeSession = session
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    val session = activeSession?.takeIf { it.webView === webView }
                    if (session != null) {
                        if (session.lastAppliedBgArgb != webViewBgArgb) {
                            session.lastAppliedBgArgb = webViewBgArgb
                            webView.setBackgroundColor(webViewBgArgb)
                        }
                        val desiredConfigKey = runtimeConfig to shouldBlockPopups
                        if (session.lastAppliedConfig != desiredConfigKey) {
                            session.lastAppliedConfig = desiredConfigKey
                            SystemWebViewEngine.applySettings(webView, runtimeConfig)
                            webView.settings.setSupportMultipleWindows(shouldBlockPopups)
                            webView.settings.javaScriptCanOpenWindowsAutomatically = !shouldBlockPopups
                        }
                    }
                }
            )
            }


            blockedSecurityTarget?.let { (unsafeUrl, decision) ->
                Surface(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                        .testTag("security_blocked_overlay"),
                    shape = RoundedCornerShape(20.dp),
                    color = appTheme.cardBg,
                    border = BorderStroke(1.5.dp, Color(0xFFDC2626))
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 360.dp)
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = "Security Threat Blocked",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Dangerous Site Blocked",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = appTheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (decision.matchedRule.startsWith("app-security:")) {
                                com.example.security.AppSecurityGuard.inspectWebsite(unsafeUrl)?.description
                                    ?: "${decision.matchedHost} was blocked by Browson App Security (${decision.matchedRule})."
                            } else {
                                "${decision.matchedHost} matched Browson's Malware & Phishing security list (${decision.matchedRule})."
                            },
                            fontSize = 13.sp,
                            color = appTheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                blockedSecurityTarget = null
                                val wv = webViewInstance
                                if (wv?.canGoBack() == true) {
                                    activeSession?.takeIf { !it.isDestroyed }?.markBackForwardNavigationPending()
                                    wv.goBack()
                                } else {
                                    onClose()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_go_back_btn")
                        ) {
                            Text("Go Back to Safety", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                ContentBlockerEngine.allowUnsafeHostForSession(unsafeUrl)
                                blockedSecurityTarget = null
                                navigateWebViewSafely(unsafeUrl, webViewInstance)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("security_proceed_anyway_btn")
                        ) {
                            Text("Ignore Risk & Continue", fontSize = 12.sp)
                        }
                    }
                }
            }

            pageError?.let { errMsg ->
                Surface(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    shape = RoundedCornerShape(18.dp),
                    color = appTheme.cardBg,
                    border = BorderStroke(1.dp, appTheme.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Page could not be loaded", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = appTheme.onSurface)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(errMsg, fontSize = 12.sp, color = appTheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = {
                            pageError = null
                            hasPageCommitted = false
                            isLoading = true
                            progress = 0f
                            val wv = webViewInstance
                            if (wv != null && activeSession?.isDestroyed != true) {
                                runCatching { wv.reload() }.onFailure {
                                    pool.remove(effectiveTabKey)
                                    webViewInstance = null
                                    activeSession = null
                                    webViewRecreateKey++
                                }
                            } else {
                                pool.remove(effectiveTabKey)
                                webViewRecreateKey++
                            }
                        }) { Text("Retry") }
                    }
                }
            }

            customFullscreenView?.let { fsView ->
                AndroidView(
                    modifier = Modifier.fillMaxSize().zIndex(30f).background(Color.Black),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            fitsSystemWindows = false
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(fsView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    },
                    update = { container ->
                        if (fsView.parent !== container) {
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            container.removeAllViews()
                            container.addView(
                                fsView,
                                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            )
                        }
                    }
                )
            }

            if (!isIncognitoMode &&
                !autofillBarDismissed &&
                autofillSuggestions.isNotEmpty() &&
                !effectiveFullscreen &&
                pageError == null &&
                blockedSecurityTarget == null
            ) {
                AutofillLoginBar(
                    logins = autofillSuggestions,
                    onSelectLogin = { selected ->
                        val wv = webViewInstance
                        if (wv != null && activeSession?.isDestroyed != true) {
                            runCatching {
                                wv.evaluateJavascript(
                                    WebLoginScripts.buildAutofillLoginJs(selected.username, selected.password),
                                    null
                                )
                            }
                        }
                        autofillBarDismissed = true
                    },
                    onDismiss = { autofillBarDismissed = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(6f)
                )
            }

            }

            val visibleBrowserSuggestions = if (isEditingUrl && searchSuggestionsEnabled && editedUrlText.isNotBlank()) {
                searchSuggestions
            } else {
                emptyList()
            }
            SearchSuggestionsDropdown(
                suggestions = visibleBrowserSuggestions,
                onSuggestionClick = { suggestion ->
                    keyboardController?.hide()
                    isEditingUrl = false
                    onClearSuggestions()
                    val target = suggestion.trim()
                    if (target.isNotEmpty()) {
                        val resolved = SystemWebViewEngine.formatAddressOrSearch(
                            input = target,
                            engineName = defaultSearchEngine,
                            httpsOnly = latestHttpsOnly
                        )
                        navigateWebViewSafely(resolved, webViewInstance)
                    }
                },
                onInsertSuggestion = { suggestion ->
                    editedUrlText = suggestion
                    onSuggestionQueryChange(suggestion)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topHeaderHeightDp + 6.dp, start = 12.dp, end = 12.dp)
                    .zIndex(20f)
            )
        }
    }

    if (showProtectionDialog) {
        val activeDnsTitle = activeCustomDns?.name ?: dnsProvider.label
        val dnsProtocolLabel = when {
            activeCustomDns != null -> activeCustomDns.summary
            else -> dnsProvider.summary
        }
        AlertDialog(
            onDismissRequest = { showProtectionDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF10B981))
                    Text("WebView Protection & DNS", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (currentDisplayUrl.startsWith("https://")) "Encrypted HTTPS • ${extractDomain(currentDisplayUrl)}"
                        else "Not Encrypted (HTTP) • ${extractDomain(currentDisplayUrl)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (currentDisplayUrl.startsWith("https://")) Color(0xFF10B981) else Color(0xFFD97706)
                    )
                    Text(
                        text = "Blocked: Ads ${blockerState.blockedAdsCount} • Trackers ${blockerState.blockedTrackersCount} • Security ${blockerState.blockedMalwareCount} • Pop-ups ${blockerState.blockedPopupsCount}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ad Blocker", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("${blockerState.adsRulesCount} rules (${blockerState.adBlockerMode.label})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = adBlockEnabled, onCheckedChange = onToggleAdBlock)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tracker Blocker", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("${blockerState.trackerRulesCount} tracker rules", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = blockerState.trackerBlockerEnabled,
                            onCheckedChange = { ContentBlockerEngine.setTrackerBlockerEnabled(it) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Malware & Security", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("${blockerState.malwareRulesCount} security rules", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = blockerState.malwareBlockerEnabled,
                            onCheckedChange = { ContentBlockerEngine.setMalwareBlockerEnabled(it) }
                        )
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Dns, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                        Text("WebView DNS ($activeDnsTitle)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "$dnsProtocolLabel • DNS sinkholed: $dnsBlockedCount",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DnsProvider.CLOUDFLARE, DnsProvider.GOOGLE, DnsProvider.QUAD9).forEach { provider ->
                            FilterChip(
                                selected = activeCustomDns == null && dnsProvider == provider,
                                onClick = {
                                    onDnsProviderChange(provider)
                                    webViewInstance?.reload()
                                },
                                label = { Text(provider.label, fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProtectionDialog = false }) { Text("Done") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showProtectionDialog = false
                        onOpenPrivacyDashboard()
                    },
                    modifier = Modifier.testTag("dialog_open_privacy_dashboard")
                ) {
                    Text("Privacy Dashboard")
                }
            }
        )
    }

    longPressTarget?.let { target ->
        WebpageLongPressSheet(
            target = target,
            onDismiss = { longPressTarget = null },
            onOpenInNewTab = { targetUrl ->
                latestOnOpenUrlInNewTab(targetUrl, isIncognitoMode)
            },
            onOpenInPrivateTab = { targetUrl ->
                latestOnOpenUrlInNewTab(targetUrl, true)
            },
            onCopyUrl = { label, copiedUrl ->
                clipboardManager.setText(AnnotatedString(copiedUrl))
                Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
            },
            onShareUrl = { title, shareUrl ->
                SystemWebViewEngine.sharePageUrl(context, title ?: pageTitle, shareUrl)
            },
            onDownloadUrl = { dlUrl, suggestedMime ->
                val ua = webViewInstance?.settings?.userAgentString.orEmpty()
                val cleanUrl = dlUrl.trim()
                if (cleanUrl.startsWith("blob:", ignoreCase = true)) {
                    val fileName = URLUtil.guessFileName(cleanUrl, null, suggestedMime)
                    val escapedUrl = org.json.JSONObject.quote(cleanUrl)
                    val escapedName = org.json.JSONObject.quote(fileName)
                    val escapedMime = org.json.JSONObject.quote(suggestedMime.orEmpty())
                    val blobScript = """
                        (function() {
                            try {
                                fetch($escapedUrl).then(function(r) { return r.blob(); }).then(function(blob) {
                                    var reader = new FileReader();
                                    reader.onloadend = function() {
                                        if (window.BrowsonBlobBridge && typeof reader.result === 'string') {
                                            window.BrowsonBlobBridge.onBlobData(reader.result, $escapedName, $escapedMime || blob.type || '');
                                        }
                                    };
                                    reader.readAsDataURL(blob);
                                }).catch(function() {});
                            } catch (e) {}
                        })();
                    """.trimIndent()
                    runCatching { webViewInstance?.evaluateJavascript(blobScript, null) }
                    if (latestOnEnqueueDownload == null) {
                        Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    val enqueueHandler = latestOnEnqueueDownload
                    val guessedName = URLUtil.guessFileName(cleanUrl, null, suggestedMime)
                    if (enqueueHandler != null) {
                        enqueueHandler(cleanUrl, ua, null, suggestedMime, -1L)
                    } else {
                        val ext = guessedName.substringAfterLast('.', "bin").lowercase()
                        latestOnDownloadStarted(guessedName, cleanUrl, 0L, ext)
                        Toast.makeText(context, "Downloading $guessedName", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}
