package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.concurrent.ConcurrentHashMap
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.R
import com.example.blocker.AdultContentBlocker
import com.example.blocker.BlockDecision
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.ElementZapper
import com.example.blocker.FilterListParser
import com.example.blocker.YouTubeAdBlocker
import com.example.data.CustomSearchEngine
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.dns.CustomDnsServer
import com.example.downloads.BrowserDownloadManager
import com.example.model.ExternalAppLinkMode
import com.example.model.SavedLoginEntry
import com.example.model.WebpageThemeOverride
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.AutofillLoginBar
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.BlockedPopupNotice
import com.example.ui.components.BlockedPopupPill
import com.example.ui.components.ElementZapperControlBar
import com.example.ui.components.FloatingZoomPill
import com.example.ui.components.PageMediaSheet
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.RecentSearchesDropdown
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.WebPermissionKind
import com.example.ui.components.WebPermissionPromptDialog
import com.example.ui.components.WebpageLongPressSheet
import com.example.ui.components.bouncyClickable
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SmartCacheManager
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import com.example.webview.TabWebViewSession
import com.example.webview.WebLoginScripts
import com.example.webview.WebLongPressTarget
import com.example.webview.WebViewRuntimeConfig
import com.example.webview.WebViewTabStateStore
import com.example.webview.WebpageCssThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val DEFAULT_VIDEO_POSTER_BITMAP: Bitmap by lazy {
    Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply {
        eraseColor(android.graphics.Color.BLACK)
    }
}

private data class PendingWebPermissionPrompt(
    val host: String,
    val origin: String,
    val kind: WebPermissionKind,
    val permissionRequest: PermissionRequest? = null,
    val geoCallback: GeolocationPermissions.Callback? = null
)

private const val VIDEO_PLAYBACK_OBSERVER_JS = """
    (function() {
        try {
            if (window.__browsonVideoObserverAttached) return;
            window.__browsonVideoObserverAttached = true;
            var notify = function(playing) {
                try {
                    if (window.BrowsonVideoBridge && window.BrowsonVideoBridge.onVideoPlaybackChanged) {
                        window.BrowsonVideoBridge.onVideoPlaybackChanged(!!playing);
                    }
                } catch (e) {}
            };
            document.addEventListener('playing', function(e) {
                if (e && e.target && e.target.tagName === 'VIDEO') notify(true);
            }, true);
            document.addEventListener('pause', function(e) {
                if (e && e.target && e.target.tagName === 'VIDEO') notify(false);
            }, true);
            document.addEventListener('ended', function(e) {
                if (e && e.target && e.target.tagName === 'VIDEO') notify(false);
            }, true);
        } catch (e) {}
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
    webpageThemeOverride: WebpageThemeOverride = WebpageThemeOverride.AUTO,
    onWebpageNativeThemeDetected: (tabId: String, isNativeDark: Boolean) -> Unit = { _, _ -> },
    textZoomPercent: Int = 100,
    webZoomPercent: Int = 100,
    pinchToZoomEnabled: Boolean = true,
    pageMediaSniffingEnabled: Boolean = true,
    detectHlsStreamsEnabled: Boolean = true,
    detectAudioMediaEnabled: Boolean = true,
    mediaGrabberWishlist: List<String> = emptyList(),
    mediaGrabberBlacklist: List<String> = emptyList(),
    onAddMediaGrabberWishlistSite: (String) -> Result<String> = { Result.success(it) },
    onRemoveMediaGrabberWishlistSite: (String) -> Unit = {},
    onClearMediaGrabberWishlist: () -> Unit = {},
    onAddMediaGrabberBlacklistSite: (String) -> Result<String> = { Result.success(it) },
    onRemoveMediaGrabberBlacklistSite: (String) -> Unit = {},
    onClearMediaGrabberBlacklist: () -> Unit = {},
    onWebZoomChange: (Int) -> Unit = {},
    zoomControlsRequested: Boolean = false,
    onZoomControlsHandled: () -> Unit = {},
    dismissZoomSignal: Int = 0,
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
    onCloseTab: () -> Unit = onClose,
    onBackAtWebStart: () -> Unit = onClose,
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
    recentSearches: List<String> = emptyList(),
    onRemoveRecentSearch: (String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onRecordRecentSearch: (String) -> Unit = {},
    onOpenPrivacyDashboard: () -> Unit = {},
    bottomOverlayHeightPx: Int = 0,
    onOpenUrlInNewTab: (url: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onVideoFullscreenChange: (Boolean) -> Unit = {},
    saveLoginDetailsEnabled: Boolean = true,
    keepWebsitesLoggedIn: Boolean = true,
    savedLoginsForSite: (String) -> List<SavedLoginEntry> = { emptyList() },
    onLoginCredentialsSubmitted: (url: String, username: String, password: String) -> Unit = { _, _, _ -> },
    siteThemeColorBarEnabled: Boolean = true,
    onSiteThemeColorChange: (Int?) -> Unit = {},
    customSearchEngines: List<CustomSearchEngine> = emptyList(),
    onOfflinePageSaved: (OfflinePageItem) -> Unit = {},
    onOpenOfflinePages: () -> Unit = {},
    siteRulesVersion: Int = 0,
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit = { _, _ -> },
    onResetSiteRule: (String) -> Unit = {},
    onVideoPlaybackChanged: (Boolean) -> Unit = {},
    onQrScanClick: (() -> Unit)? = null,
    externalAppLinkMode: ExternalAppLinkMode = ExternalAppLinkMode.ASK,
    pullToRefreshEnabled: Boolean = true,
    smartCacheEnabled: Boolean = true,
    isInPipMode: Boolean = false,
    onExitFullscreen: () -> Unit = {},
    showStatusBarSpacer: Boolean = true,
    onTabNavigationUpdate: ((tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean, recordHistory: Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val smartCacheIoScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val popupBlockerEnabled by remember {
        ContentBlockerEngine.state.map { it.popupBlockerEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = ContentBlockerEngine.state.value.popupBlockerEnabled)

    var currentDisplayUrl by remember { mutableStateOf(url) }
    val activeSiteRule = remember(currentDisplayUrl, siteRulesVersion) {
        SiteSettingsStore.getRule(currentDisplayUrl)
    }
    val effectiveDesktopMode = activeSiteRule?.desktopMode ?: desktopMode
    val effectiveJavaScriptEnabled = activeSiteRule?.javaScriptEnabled ?: javaScriptEnabled
    val effectiveWebZoomPercent = activeSiteRule?.zoomPercent ?: webZoomPercent
    val effectiveAdBlockEnabled = activeSiteRule?.adBlockEnabled ?: adBlockEnabled

    val latestAdBlock by rememberUpdatedState(effectiveAdBlockEnabled)
    val latestJavaScriptEnabled by rememberUpdatedState(effectiveJavaScriptEnabled)
    val latestPopupBlock by rememberUpdatedState(popupBlockerEnabled)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestCustomDns by rememberUpdatedState(activeCustomDns)
    val latestHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val latestSafeBrowsingEnabled by rememberUpdatedState(safeBrowsingEnabled)
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestThemeOverride by rememberUpdatedState(webpageThemeOverride)
    val latestOnWebpageNativeThemeDetected by rememberUpdatedState(onWebpageNativeThemeDetected)
    val latestDesktopMode by rememberUpdatedState(effectiveDesktopMode)
    val latestWebZoomPercent by rememberUpdatedState(effectiveWebZoomPercent)
    val latestPinchToZoom by rememberUpdatedState(pinchToZoomEnabled)
    val latestHideAddressBarOnScroll by rememberUpdatedState(hideAddressBarOnScroll)
    val latestHideToolbarOnScroll by rememberUpdatedState(hideToolbarOnScroll)
    val latestBarsVisible by rememberUpdatedState(areBarsVisible)
    val latestOnVideoPlaybackChanged by rememberUpdatedState(onVideoPlaybackChanged)
    val latestOnOfflinePageSaved by rememberUpdatedState(onOfflinePageSaved)
    val latestOnUpdateSiteRule by rememberUpdatedState(onUpdateSiteRule)
    val latestSmartCacheEnabled by rememberUpdatedState(smartCacheEnabled)
    val latestSiteThemeColorBarEnabled by rememberUpdatedState(siteThemeColorBarEnabled)
    val latestPageMediaSniffingEnabled by rememberUpdatedState(pageMediaSniffingEnabled)
    val latestDetectHlsStreamsEnabled by rememberUpdatedState(detectHlsStreamsEnabled)
    val latestDetectAudioMediaEnabled by rememberUpdatedState(detectAudioMediaEnabled)
    val latestMediaGrabberWishlist by rememberUpdatedState(mediaGrabberWishlist)
    val latestMediaGrabberBlacklist by rememberUpdatedState(mediaGrabberBlacklist)

    val ownedPool = remember { if (tabWebViewPool == null) TabWebViewPool() else null }
    val pool = tabWebViewPool ?: ownedPool!!
    val effectiveTabKey = activeTabId.ifBlank { "default-single-tab" }
    var activeSession by remember { mutableStateOf<TabWebViewSession?>(null) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
    var rendererCrashRecoveryCount by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var lastRendererCrashRecoveryMs by remember(effectiveTabKey) { mutableStateOf(0L) }
    var pageTitle by remember { mutableStateOf(url) }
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
    var clipboardPasteUrl by remember { mutableStateOf<String?>(null) }
    var zoomPillBoundsInWindow by remember { mutableStateOf<Rect?>(null) }
    var screenRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var domVideoFullscreen by remember(effectiveTabKey) { mutableStateOf(false) }
    var extractedDomSiteColorArgb by remember(effectiveTabKey) {
        mutableStateOf(pool.get(effectiveTabKey)?.siteThemeColorArgb)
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
    val latestOnNavigationUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestOnTabNavigationUpdate by rememberUpdatedState(onTabNavigationUpdate)
    val latestOnTabPreviewCaptured by rememberUpdatedState(onTabPreviewCaptured)
    val latestOnTabPreviewCapturedForPage by rememberUpdatedState(onTabPreviewCapturedForPage)
    val latestOnRestoreCachedTabPreview by rememberUpdatedState(onRestoreCachedTabPreview)
    val latestCapturePreviewSignal by rememberUpdatedState(capturePreviewSignal)
    val latestIsScreenActive by rememberUpdatedState(isScreenActive)
    val latestOnEnqueueDownload by rememberUpdatedState(onEnqueueDownload)
    val latestOnDownloadStarted by rememberUpdatedState(onDownloadStarted)
    val latestOnOpenUrlInNewTab by rememberUpdatedState(onOpenUrlInNewTab)
    val latestOnVideoFullscreenChange by rememberUpdatedState(onVideoFullscreenChange)
    val latestOnExitFullscreen by rememberUpdatedState(onExitFullscreen)
    val latestSaveLoginDetails by rememberUpdatedState(saveLoginDetailsEnabled)
    val latestKeepWebsitesLoggedIn by rememberUpdatedState(keepWebsitesLoggedIn)
    val latestSavedLoginsForSite by rememberUpdatedState(savedLoginsForSite)
    val latestOnLoginCredentialsSubmitted by rememberUpdatedState(onLoginCredentialsSubmitted)
    val latestOnSiteThemeColorChange by rememberUpdatedState(onSiteThemeColorChange)
    val latestExternalAppLinkMode by rememberUpdatedState(externalAppLinkMode)
    val latestPullToRefreshEnabled by rememberUpdatedState(pullToRefreshEnabled)
    val currentCommittedTabId = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }

    fun isBlankOrAboutBlank(raw: String?): Boolean {
        val trimmed = raw?.trim().orEmpty()
        return trimmed.isEmpty() || trimmed.equals("about:blank", ignoreCase = true)
    }

    fun dispatchNavigationUpdate(
        sourceTabId: String,
        navUrl: String?,
        navTitle: String?,
        canBack: Boolean,
        canFwd: Boolean,
        recordHistory: Boolean
    ) {
        val cleanUrl = navUrl?.trim().orEmpty()
        if (isBlankOrAboutBlank(cleanUrl)) return
        val cleanTitle = navTitle?.trim()?.takeUnless { it.equals("about:blank", ignoreCase = true) }
        val tabAwareCallback = latestOnTabNavigationUpdate
        if (tabAwareCallback != null) {
            tabAwareCallback(sourceTabId, cleanUrl, cleanTitle, canBack, canFwd, recordHistory)
        } else if (latestActiveTabId.ifBlank { "default-single-tab" } == sourceTabId) {
            latestOnNavigationUpdate(cleanUrl, cleanTitle, canBack, canFwd, recordHistory)
        }
    }
    val addressFocusRequester = remember { FocusRequester() }
    var isWebViewDestroyed by remember { mutableStateOf(false) }
    var longPressTarget by remember { mutableStateOf<WebLongPressTarget?>(null) }
    var pendingExternalAppPrompt by remember { mutableStateOf<Pair<String, Intent>?>(null) }
    var pullRefreshOffsetPx by remember { mutableFloatStateOf(0f) }
    var isPullRefreshing by remember { mutableStateOf(false) }
    var autofillSuggestions by remember(effectiveTabKey) { mutableStateOf<List<SavedLoginEntry>>(emptyList()) }
    var autofillBarDismissed by remember(effectiveTabKey) { mutableStateOf(false) }
    var blockedPopupNotice by remember(effectiveTabKey) { mutableStateOf<BlockedPopupNotice?>(null) }
    var blockedPopupNoticeSeq by remember { mutableStateOf(0L) }

    fun resolvePopupDisplayDomain(urlOrHost: String?, fallbackHost: String? = null): String {
        val raw = urlOrHost?.trim().orEmpty()
        val extracted = if (raw.contains("://")) {
            runCatching { Uri.parse(raw).host }.getOrNull().orEmpty()
        } else {
            raw
        }
        return extracted
            .trim()
            .removePrefix("www.")
            .ifBlank { fallbackHost?.trim()?.removePrefix("www.").orEmpty() }
            .ifBlank { "popup" }
    }

    fun showBlockedPopupNotice(
        urlOrHost: String?,
        targetUrl: String?,
        openInNewTab: Boolean,
        fallbackHost: String? = pageHostHolder.get()
    ): Long {
        val nextId = ++blockedPopupNoticeSeq
        val displayDomain = resolvePopupDisplayDomain(targetUrl ?: urlOrHost, fallbackHost)
        blockedPopupNotice = BlockedPopupNotice(
            id = nextId,
            domain = displayDomain,
            targetUrl = targetUrl,
            openInNewTab = openInNewTab
        )
        return nextId
    }

    LaunchedEffect(blockedPopupNotice?.id) {
        val activeId = blockedPopupNotice?.id ?: return@LaunchedEffect
        delay(9000L)
        if (blockedPopupNotice?.id == activeId) {
            blockedPopupNotice = null
        }
    }

    var pendingFilePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingPermissionPrompt by remember { mutableStateOf<PendingWebPermissionPrompt?>(null) }
    var pendingRuntimePermissionPrompt by remember { mutableStateOf<PendingWebPermissionPrompt?>(null) }
    var deniedRuntimePermissionKind by remember { mutableStateOf<WebPermissionKind?>(null) }
    var isZapperActive by remember(effectiveTabKey) { mutableStateOf(false) }
    var zapperSelectedSelector by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var zapperSelectedLabel by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var zapperCanExpandParent by remember(effectiveTabKey) { mutableStateOf(false) }
    var showPageMediaSheet by remember { mutableStateOf(false) }
    val sniffedMediaByTab = remember { ConcurrentHashMap<String, List<SniffedMediaItem>>() }
    var pageMediaSheetItems by remember { mutableStateOf<List<SniffedMediaItem>>(emptyList()) }

    fun applyCustomHiddenCssNow(wv: WebView?, targetUrl: String?, forceWhenEmpty: Boolean = false) {
        if (wv == null || isWebViewDestroyed || activeSession?.isDestroyed == true) return
        val selectors = SiteSettingsStore.getRule(targetUrl)?.hiddenSelectors.orEmpty()
        if (selectors.isEmpty() && !forceWhenEmpty) return
        runCatching {
            wv.evaluateJavascript(ElementZapper.buildApplyCustomHideCssJs(selectors), null)
        }
    }

    fun startZapperMode() {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return
        isZapperActive = true
        zapperSelectedSelector = null
        zapperSelectedLabel = null
        zapperCanExpandParent = false
        runCatching { wv.evaluateJavascript(ElementZapper.buildStartZapperJs(), null) }
    }

    fun stopZapperMode() {
        isZapperActive = false
        zapperSelectedSelector = null
        zapperSelectedLabel = null
        zapperCanExpandParent = false
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true }
        runCatching { wv?.evaluateJavascript(ElementZapper.buildStopZapperJs(), null) }
    }

    fun isMediaGrabberBlacklisted(targetUrl: String?): Boolean =
        PageMediaSniffer.matchesSiteDomain(targetUrl, latestMediaGrabberBlacklist)

    fun isMediaGrabberWishlisted(targetUrl: String?): Boolean =
        !isMediaGrabberBlacklisted(targetUrl) &&
            PageMediaSniffer.matchesSiteDomain(targetUrl, latestMediaGrabberWishlist)

    fun runDomMediaScanForSession(
        wv: WebView?,
        tabKeySnapshot: String,
        pageTitleSnapshot: String,
        targetUrlSnapshot: String?,
        notifyIfWishlistFound: Boolean = false
    ) {
        val activeSessionForScan = pool.get(tabKeySnapshot)
        if (wv == null || isWebViewDestroyed || activeSessionForScan?.isDestroyed == true) return
        if (!latestPageMediaSniffingEnabled || isMediaGrabberBlacklisted(targetUrlSnapshot)) {
            sniffedMediaByTab.remove(tabKeySnapshot)
            if (tabKeySnapshot == latestActiveTabId.ifBlank { "default-single-tab" }) {
                pageMediaSheetItems = emptyList()
            }
            return
        }
        runCatching {
            wv.evaluateJavascript(PageMediaSniffer.buildDomMediaExtractJs()) { rawJson ->
                if (activeSessionForScan?.isDestroyed == true || isWebViewDestroyed) return@evaluateJavascript
                if (isMediaGrabberBlacklisted(targetUrlSnapshot)) {
                    sniffedMediaByTab.remove(tabKeySnapshot)
                    return@evaluateJavascript
                }
                val domItems = PageMediaSniffer.parseDomMediaJson(rawJson, pageTitleSnapshot)
                    .filter { item ->
                        when (item.kind) {
                            com.example.webview.SniffedMediaKind.STREAM -> latestDetectHlsStreamsEnabled
                            com.example.webview.SniffedMediaKind.AUDIO -> latestDetectAudioMediaEnabled
                            com.example.webview.SniffedMediaKind.VIDEO -> true
                        }
                    }
                if (domItems.isNotEmpty()) {
                    val merged = sniffedMediaByTab.compute(tabKeySnapshot) { _, existing ->
                        PageMediaSniffer.mergeMediaLists(existing.orEmpty(), domItems)
                    }.orEmpty()
                    val currentTabKey = latestActiveTabId.ifBlank { "default-single-tab" }
                    if (tabKeySnapshot == currentTabKey && showPageMediaSheet) {
                        pageMediaSheetItems = merged
                    }
                    if (notifyIfWishlistFound && isMediaGrabberWishlisted(targetUrlSnapshot)) {
                        val normalizedPageKey = targetUrlSnapshot?.substringBefore('#')?.trim().orEmpty()
                        if (normalizedPageKey.isNotBlank() &&
                            activeSessionForScan != null &&
                            activeSessionForScan.lastAutoMediaScanUrl != normalizedPageKey
                        ) {
                            activeSessionForScan.lastAutoMediaScanUrl = normalizedPageKey
                            if (tabKeySnapshot == currentTabKey) {
                                AppNotificationBus.show("Media Grabber: ${merged.size} media detected")
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshDomMediaScan() {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return
        runDomMediaScanForSession(
            wv = wv,
            tabKeySnapshot = effectiveTabKey,
            pageTitleSnapshot = pageTitle,
            targetUrlSnapshot = currentDisplayUrl,
            notifyIfWishlistFound = false
        )
    }

    fun triggerDownloadForMediaUrl(mediaUrl: String, suggestedMime: String?) {
        val ua = webViewInstance?.settings?.userAgentString.orEmpty()
        val cleanUrl = mediaUrl.trim()
        if (cleanUrl.isBlank()) return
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
                AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
            }
        } else {
            val enqueueHandler = latestOnEnqueueDownload
            val guessedName = URLUtil.guessFileName(cleanUrl, null, suggestedMime)
            if (enqueueHandler != null) {
                enqueueHandler(cleanUrl, ua, null, suggestedMime, -1L)
            } else {
                val ext = guessedName.substringAfterLast('.', "bin").lowercase()
                latestOnDownloadStarted(guessedName, cleanUrl, 0L, ext)
                AppNotificationBus.show("Downloading $guessedName", sizeScale = 1.3f)
            }
        }
    }

    val singleFileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val cb = pendingFilePathCallback
        pendingFilePathCallback = null
        cb?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
    }
    val multiFileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val cb = pendingFilePathCallback
        pendingFilePathCallback = null
        cb?.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
    }

    val webRuntimePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val prompt = pendingRuntimePermissionPrompt
        pendingRuntimePermissionPrompt = null
        if (prompt != null) {
            var grantedAnyDenied = false
            prompt.permissionRequest?.let { req ->
                val allOk = grants.values.all { it }
                if (allOk) {
                    runCatching { req.grant(req.resources) }
                } else {
                    grantedAnyDenied = true
                    runCatching { req.deny() }
                }
            }
            prompt.geoCallback?.let { cb ->
                val locGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                if (!locGranted) grantedAnyDenied = true
                cb.invoke(prompt.origin, locGranted, false)
            }
            if (grantedAnyDenied) {
                deniedRuntimePermissionKind = prompt.kind
            }
        }
    }

    fun fulfillWebPermissionPrompt(prompt: PendingWebPermissionPrompt, persistAllow: Boolean) {
        if (persistAllow) {
            latestOnUpdateSiteRule(prompt.host) { rule ->
                when (prompt.kind) {
                    WebPermissionKind.CAMERA -> rule.copy(cameraAllowed = true)
                    WebPermissionKind.MICROPHONE -> rule.copy(micAllowed = true)
                    WebPermissionKind.CAMERA_AND_MICROPHONE -> rule.copy(cameraAllowed = true, micAllowed = true)
                    WebPermissionKind.LOCATION -> rule.copy(locationAllowed = true)
                }
            }
        }
        val requiredAndroidPerms = buildList {
            when (prompt.kind) {
                WebPermissionKind.CAMERA -> add(Manifest.permission.CAMERA)
                WebPermissionKind.MICROPHONE -> add(Manifest.permission.RECORD_AUDIO)
                WebPermissionKind.CAMERA_AND_MICROPHONE -> {
                    add(Manifest.permission.CAMERA)
                    add(Manifest.permission.RECORD_AUDIO)
                }
                WebPermissionKind.LOCATION -> add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
        val missing = requiredAndroidPerms.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            prompt.permissionRequest?.let { req -> runCatching { req.grant(req.resources) } }
            prompt.geoCallback?.invoke(prompt.origin, true, false)
        } else {
            pendingRuntimePermissionPrompt = prompt
            webRuntimePermissionLauncher.launch(missing.toTypedArray())
        }
    }

    val webViewBgArgb = when (webpageThemeOverride) {
        WebpageThemeOverride.FORCE_DARK -> android.graphics.Color.parseColor("#141414")
        WebpageThemeOverride.FORCE_LIGHT -> android.graphics.Color.WHITE
        WebpageThemeOverride.AUTO -> {
            if (appTheme.isDark || appTheme.isAmoled || forceDarkWeb) {
                appTheme.background.toArgb()
            } else {
                android.graphics.Color.WHITE
            }
        }
    }

    val isLocalOfflineArchive = currentDisplayUrl.startsWith("file://", ignoreCase = true) &&
        currentDisplayUrl.contains("/offline_pages/")

    val runtimeConfig = WebViewRuntimeConfig(
        isDesktopSite = effectiveDesktopMode,
        isDarkWeb = false,
        textZoomPercent = textZoomPercent,
        javaScriptEnabled = effectiveJavaScriptEnabled,
        acceptCookies = true,
        blockThirdPartyCookies = blockThirdPartyCookies,
        safeBrowsingEnabled = safeBrowsingEnabled,
        isIncognito = isIncognitoMode,
        forceEnableZoom = pinchToZoomEnabled,
        webZoomPercent = effectiveWebZoomPercent,
        httpsOnlyMode = httpsOnlyMode,
        allowFileAccess = isLocalOfflineArchive
    )
    val shouldBlockPopups = effectiveAdBlockEnabled || popupBlockerEnabled
    val latestShouldBlockPopups by rememberUpdatedState(shouldBlockPopups)
    val isVideoFullscreenActive = customFullscreenView != null || domVideoFullscreen
    val latestIsVideoFullscreen by rememberUpdatedState(isVideoFullscreenActive)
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
        if (isWebViewDestroyed || targetTabId.isBlank()) return
        if (currentCommittedTabId.get() != targetTabId) return
        val poolSession = pool.get(targetTabId) ?: return
        if (poolSession.isDestroyed || poolSession.webView !== wv) return
        if (poolSession.pageError != null || !poolSession.hasPageCommitted) return
        if (wv.scrollY > 4) return

        val resolvedUrl = rawUrl?.takeUnless { isBlankOrAboutBlank(it) }
            ?: poolSession.currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) }
            ?: pageUrlHolder.get().takeUnless { isBlankOrAboutBlank(it) }
            ?: return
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

    LaunchedEffect(capturePreviewSignal) {
        if (!capturePreviewSignal) return@LaunchedEffect
        kotlinx.coroutines.delay(90L)
        val tabId = latestActiveTabId.ifBlank { "default-single-tab" }
        val session = pool.get(tabId) ?: return@LaunchedEffect
        if (session.isDestroyed || session.pageError != null || !session.hasPageCommitted) return@LaunchedEffect
        val progressPercent = (session.progress * 100f).toInt()
        if (progressPercent !in SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS..100) return@LaunchedEffect
        val wv = session.webView
        if (wv.scrollY > 4) return@LaunchedEffect
        val resolvedUrl = wv.url?.takeIf { it.isNotBlank() }
            ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
        val pageKey = SystemWebViewEngine.normalizePreviewPageKey(resolvedUrl)
        if (pageKey.isBlank()) return@LaunchedEffect
        if (session.previewCapturedPageKey != pageKey || !session.previewLockedForCurrentPage) {
            captureTopPreviewForPage(
                targetTabId = tabId,
                view = wv,
                rawUrl = resolvedUrl,
                lockAfterSuccess = false
            )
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

    LaunchedEffect(mediaGrabberWishlist, mediaGrabberBlacklist, pageMediaSniffingEnabled, currentDisplayUrl, activeTabId) {
        if (!pageMediaSniffingEnabled || isMediaGrabberBlacklisted(currentDisplayUrl)) {
            sniffedMediaByTab.remove(effectiveTabKey)
            pageMediaSheetItems = emptyList()
            activeSession?.lastAutoMediaScanUrl = null
        } else if (isMediaGrabberWishlisted(currentDisplayUrl) && hasPageCommitted) {
            runDomMediaScanForSession(
                wv = webViewInstance,
                tabKeySnapshot = effectiveTabKey,
                pageTitleSnapshot = pageTitle,
                targetUrlSnapshot = currentDisplayUrl,
                notifyIfWishlistFound = true
            )
        }
    }

    // Live WebView sessions stay warm in TabWebViewPool; state is saved asynchronously on
    // page finish, pool eviction, and app backgrounding rather than synchronously on dispose.

    DisposableEffect(Unit) {
        onDispose {
            isWebViewDestroyed = true
            pendingFilePathCallback?.onReceiveValue(null)
            pendingFilePathCallback = null
            latestOnVideoFullscreenChange(false)
            latestOnVideoPlaybackChanged(false)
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
        if (isBlankOrAboutBlank(targetUrl)) return
        val securityDecision = ContentBlockerEngine.shouldBlockMainFrameSecurity(targetUrl)
        if (securityDecision != null) {
            targetView?.visibility = View.INVISIBLE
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
                blockedSecurityTarget = targetUrl to securityDecision
            }
            onAdBlocked()
        } else {
            targetView?.visibility = View.VISIBLE
            blockedSecurityTarget = null
            blockedPopupNotice = null
            pageError = null
            progress = 0f
            isLoading = true
            hasPageCommitted = false
            domVideoFullscreen = false
            lastCommittedUrlHolder.set(null)
            currentDisplayUrl = targetUrl
            pageUrlHolder.set(targetUrl)
            extractedDomSiteColorArgb = null
            session?.apply {
                clearBackForwardPending()
                loadedUrl = targetUrl
                currentDisplayUrl = targetUrl
                isLoading = true
                hasPageCommitted = false
                pageError = null
                progress = 0f
                blockedSecurityTarget = null
                siteThemeColorArgb = null
                previewCapturedPageKey = null
                previewLockedForCurrentPage = false
                pendingBackForwardPreviewUpdate = false
                lastPreviewProgressCaptured = 0
                previewCaptureGeneration++
            }
            targetView?.settings?.cacheMode = if (isIncognitoMode) {
                WebSettings.LOAD_NO_CACHE
            } else {
                WebSettings.LOAD_DEFAULT
            }
            onBarsVisibilityChange(true)
            SystemWebViewEngine.updateActivePageUrl(targetUrl)
            WebViewDnsResolver.prefetchUrlHostAsync(targetUrl, latestDnsProvider, latestCustomDns)
            if (YouTubeAdBlocker.isYouTubePage(targetUrl)) {
                SystemWebViewEngine.warmUpYouTubeHosts()
            }
            targetView?.loadUrl(targetUrl)
        }
    }

    fun prepareSmartBackForward(wv: WebView, session: TabWebViewSession?, delta: Int) {
        val currentPage = pageUrlHolder.get()
        val currentScrollY = wv.scrollY.coerceAtLeast(0)
        if (!isIncognitoMode && latestSmartCacheEnabled && !currentPage.isNullOrBlank()) {
            val tabIdSnapshot = effectiveTabKey
            smartCacheIoScope.launch(Dispatchers.IO) {
                SmartCacheManager.updateScrollPosition(context, tabIdSnapshot, currentPage, currentScrollY)
            }
        }
        val targetKey = SmartCacheManager.peekBackForwardTargetUrlKey(wv, delta)
        val cachedEntry = if (!isIncognitoMode && latestSmartCacheEnabled && targetKey != null) {
            SmartCacheManager.getEntryForUrl(context, effectiveTabKey, targetKey)
        } else {
            null
        }
        session?.markBackForwardNavigationPending(
            targetUrlKey = targetKey,
            savedScrollY = cachedEntry?.scrollY ?: 0
        )
        if (!isIncognitoMode && latestSmartCacheEnabled) {
            wv.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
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
        if (!isBlankOrAboutBlank(target) && session.loadedNavId != tabNavId) {
            session.loadedNavId = tabNavId
            navigateWebViewSafely(target, wv, session)
        }
    }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            clipboardPasteUrl = com.example.ui.components.extractClipboardNavigableUrl(
                clipboardManager.getText()?.text
            )
            runCatching { addressFocusRequester.requestFocus() }
        } else {
            clipboardPasteUrl = null
        }
    }

    LaunchedEffect(isLoading, hasPageCommitted, effectiveTabKey, tabNavId) {
        if (!hasPageCommitted && isLoading) {
            delay(4500L)
            hasPageCommitted = true
            activeSession?.hasPageCommitted = true
        }
    }

    LaunchedEffect(effectiveDesktopMode) {
        val session = activeSession?.takeIf { !it.isDestroyed } ?: return@LaunchedEffect
        val wv = webViewInstance
        if (session.lastDesktopMode != effectiveDesktopMode) {
            session.lastDesktopMode = effectiveDesktopMode
            if (wv != null && currentDisplayUrl.isNotBlank()) {
                val rewritten = if (effectiveDesktopMode) {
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
                    prepareSmartBackForward(wv, session, -1)
                    wv.goBack()
                } else {
                    onBackAtWebStart()
                }
                "forward" -> if (wv?.canGoForward() == true) {
                    prepareSmartBackForward(wv, session, +1)
                    wv.goForward()
                }
                "reload" -> {
                    session?.clearBackForwardPending()
                    wv?.settings?.cacheMode = if (isIncognitoMode) {
                        WebSettings.LOAD_NO_CACHE
                    } else {
                        WebSettings.LOAD_DEFAULT
                    }
                    wv?.reload()
                }
                "print" -> wv?.let { view ->
                    SystemWebViewEngine.printOrSaveAsPdf(context, view, pageTitle)
                }
                "save_offline" -> if (wv != null && !currentDisplayUrl.startsWith("file://", ignoreCase = true)) {
                    SystemWebViewEngine.saveOfflineArchive(
                        context = context,
                        webView = wv,
                        title = pageTitle,
                        url = currentDisplayUrl
                    ) { saved ->
                        if (saved != null) {
                            latestOnOfflinePageSaved(saved)
                            AppNotificationBus.show("Saved for offline reading")
                        } else {
                            AppNotificationBus.show("Unable to save page offline", isError = true)
                        }
                    }
                } else {
                    AppNotificationBus.show("Open an online page to save offline", isError = true)
                }
                "media_grab" -> {
                    val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                    if (blacklisted) {
                        sniffedMediaByTab.remove(effectiveTabKey)
                        pageMediaSheetItems = emptyList()
                    } else {
                        pageMediaSheetItems = sniffedMediaByTab[effectiveTabKey].orEmpty()
                        refreshDomMediaScan()
                    }
                    showPageMediaSheet = true
                }
                "page_element" -> {
                    if (isZapperActive) stopZapperMode() else startZapperMode()
                }
                "scroll_to_top" -> {
                    wv?.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'})", null)
                    wv?.scrollTo(0, 0)
                    onBarsVisibilityChange(true)
                }
                "media_toggle_play" -> {
                    wv?.evaluateJavascript(
                        "(function(){var m=document.querySelector('video,audio');if(m){if(m.paused)m.play();else m.pause();}})()",
                        null
                    )
                }
                "media_previous" -> {
                    wv?.evaluateJavascript(
                        "(function(){var btn=document.querySelector('.ytp-prev-button,button[aria-label*=\"Previous\" i],a[aria-label*=\"Previous\" i]');if(btn){btn.click();return;}var m=document.querySelector('video,audio');if(m){m.currentTime=Math.max(0,(m.currentTime||0)-10);}})()",
                        null
                    )
                }
                "media_next" -> {
                    wv?.evaluateJavascript(
                        "(function(){var btn=document.querySelector('.ytp-next-button,button[aria-label*=\"Next\" i],a[aria-label*=\"Next\" i]');if(btn){btn.click();return;}var m=document.querySelector('video,audio');if(m&&isFinite(m.duration)){m.currentTime=Math.min(m.duration,(m.currentTime||0)+10);}else if(m){m.currentTime=(m.currentTime||0)+10;}})()",
                        null
                    )
                }
            }
        }
        onWebCommandHandled()
    }

    LaunchedEffect(isLoading) {
        if (!isLoading) {
            isPullRefreshing = false
        }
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

    LaunchedEffect(showZoomBar) {
        if (!showZoomBar) {
            zoomPillBoundsInWindow = null
        }
    }

    LaunchedEffect(dismissZoomSignal) {
        if (dismissZoomSignal > 0 && showZoomBar) {
            showZoomBar = false
        }
    }

    LaunchedEffect(effectiveWebZoomPercent, pinchToZoomEnabled) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        runCatching {
            wv.evaluateJavascript(
                SystemWebViewEngine.buildWebZoomJs(effectiveWebZoomPercent, pinchToZoomEnabled),
                null
            )
        }
    }

    LaunchedEffect(clearCacheTrigger) {
        if (clearCacheTrigger > 0) {
            runCatching {
                pool.clearAllHistoryAndCache(context)
                if (activeSession?.isDestroyed != true) {
                    webViewInstance?.clearCache(true)
                    webViewInstance?.clearHistory()
                }
            }
        }
    }

    LaunchedEffect(forceDarkWeb, webpageThemeOverride, webViewInstance, activeTabId) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        val (cssMode, skipIfDark) = when (webpageThemeOverride) {
            WebpageThemeOverride.FORCE_DARK -> WebpageCssThemeMode.FORCE_DARK to false
            WebpageThemeOverride.FORCE_LIGHT -> WebpageCssThemeMode.FORCE_LIGHT to false
            WebpageThemeOverride.AUTO -> {
                if (forceDarkWeb) WebpageCssThemeMode.FORCE_DARK to true
                else WebpageCssThemeMode.NONE to false
            }
        }
        val tabKey = activeTabId.ifBlank { "default-single-tab" }
        runCatching {
            SystemWebViewEngine.applySettings(wv, runtimeConfig)
            wv.evaluateJavascript(SystemWebViewEngine.buildScanWebpageThemeJs()) { rawTheme ->
                if (!isWebViewDestroyed && activeSession?.isDestroyed != true) {
                    latestOnWebpageNativeThemeDetected(
                        tabKey,
                        SystemWebViewEngine.parseScannedWebpageIsDark(rawTheme)
                    )
                }
            }
            wv.evaluateJavascript(
                SystemWebViewEngine.buildWebpageThemeCssJs(cssMode, skipDarkIfAlreadyDark = skipIfDark),
                null
            )
        }
    }

    var lastAppliedSiteRulesVersion by remember { mutableIntStateOf(siteRulesVersion) }
    LaunchedEffect(siteRulesVersion, currentDisplayUrl, webViewInstance) {
        val rulesChanged = siteRulesVersion != lastAppliedSiteRulesVersion
        lastAppliedSiteRulesVersion = siteRulesVersion
        applyCustomHiddenCssNow(webViewInstance, currentDisplayUrl, forceWhenEmpty = rulesChanged)
    }

    val hasOverlayBackTarget = isVideoFullscreenActive || isZapperActive || isEditingUrl || showZoomBar || showFindInPage
    BackHandler(enabled = isScreenActive && hasOverlayBackTarget) {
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
            isZapperActive -> {
                stopZapperMode()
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
        }
    }

    val density = LocalDensity.current
    val defaultTopHeaderPx = remember(density) { with(density) { 51.dp.toPx() }.toInt() }
    var topHeaderHeightPx by remember { mutableIntStateOf(defaultTopHeaderPx) }
    val barBg by animateColorAsState(
        targetValue = activeSiteColorArgb?.let { Color(it) } ?: appTheme.topBarBg,
        animationSpec = appTheme.colorMotionSpec(baseMs = 200),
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
    val loadingBarColor = if (hasSiteBarColor) {
        Color(SiteThemeColorExtractor.resolveOppositeProgressColor(barBg.toArgb()))
    } else {
        appTheme.primary
    }
    val showTopAddressBar = !effectiveFullscreen && (!hideAddressBarOnScroll || areBarsVisible || isEditingUrl || showFindInPage || showZoomBar)
    val rawTopBarVisibility by animateFloatAsState(
        targetValue = if (showTopAddressBar) 1f else 0f,
        animationSpec = if (!appTheme.isAnimationEnabled) {
            snap()
        } else {
            tween(
                durationMillis = appTheme.scaledDuration(180),
                easing = FastOutSlowInEasing
            )
        },
        label = "top_address_bar_visibility"
    )
    val topBarVisibility = rawTopBarVisibility.coerceIn(0f, 1f)
    val topHeaderHeightDp = with(density) { topHeaderHeightPx.toDp() }
    val webViewTopOffsetPx = when {
        effectiveFullscreen -> 0
        !hideAddressBarOnScroll -> topHeaderHeightPx
        else -> (topHeaderHeightPx * topBarVisibility).roundToInt()
    }

    PredictiveBackSurface(
        enabled = isScreenActive && !hasOverlayBackTarget,
        onBack = {
            val wv = webViewInstance
            val s = activeSession?.takeIf { !it.isDestroyed }
            if (wv?.canGoBack() == true) {
                prepareSmartBackForward(wv, s, -1)
                wv.goBack()
            } else {
                onBackAtWebStart()
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isVideoFullscreenActive) Color.Black else appTheme.background)
            .onGloballyPositioned { screenRootCoords = it }
            .pointerInput(showZoomBar) {
                if (showZoomBar) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                val touchInWindow = screenRootCoords?.localToWindow(down.position)
                                val pillBounds = zoomPillBoundsInWindow
                                if (pillBounds == null || touchInWindow == null || !pillBounds.contains(touchInWindow)) {
                                    showZoomBar = false
                                }
                            }
                        }
                    }
                }
            }
    ) {
        if (!isVideoFullscreenActive && showStatusBarSpacer) {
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
                    BrowserHeaderBar(
                        currentDisplayUrl = currentDisplayUrl,
                        isEditingUrl = isEditingUrl,
                        editedUrlText = editedUrlText,
                        isLoading = isLoading,
                        showMenu = showMenu,
                        showFindInPage = showFindInPage,
                        findQuery = findQuery,
                        clipboardPasteUrl = clipboardPasteUrl,
                        adBlockEnabled = adBlockEnabled,
                        dnsBlocksAds = dnsProvider.blocksAds,
                        hasSiteBarColor = hasSiteBarColor,
                        isLightSiteBar = isLightSiteBar,
                        barBg = barBg,
                        barPrimaryContentColor = barPrimaryContentColor,
                        barSecondaryContentColor = barSecondaryContentColor,
                        barAccentColor = barAccentColor,
                        barBorder = barBorder,
                        addressFocusRequester = addressFocusRequester,
                        onShowProtectionDialog = { showProtectionDialog = true },
                        onEditedUrlChange = {
                            editedUrlText = it
                            onSuggestionQueryChange(it)
                        },
                        onStartEditingUrl = {
                            editedUrlText = currentDisplayUrl
                            isEditingUrl = true
                        },
                        onClearEditingUrl = {
                            editedUrlText = ""
                            onClearSuggestions()
                        },
                        onSubmitAddress = { rawInput ->
                            keyboardController?.hide()
                            isEditingUrl = false
                            onClearSuggestions()
                            val target = rawInput.trim()
                            if (target.isNotEmpty()) {
                                onRecordRecentSearch(target)
                                val resolved = SystemWebViewEngine.formatAddressOrSearch(
                                    input = target,
                                    engineName = defaultSearchEngine,
                                    httpsOnly = latestHttpsOnly,
                                    customEngines = customSearchEngines
                                )
                                navigateWebViewSafely(resolved, webViewInstance)
                            }
                        },
                        onReloadOrStop = {
                            if (isLoading) {
                                webViewInstance?.stopLoading()
                                isLoading = false
                                hasPageCommitted = true
                            } else {
                                pageError = null
                                webViewInstance?.reload()
                            }
                        },
                        onMenuExpandedChange = { showMenu = it },
                        onSharePage = {
                            SystemWebViewEngine.sharePageUrl(context, pageTitle, currentDisplayUrl)
                        },
                        onAddToBookmarks = {
                            onAddToBookmarks(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                            AppNotificationBus.show("Added to Bookmarks")
                        },
                        onAddToSpeedDial = {
                            onAddToSpeedDial(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                            AppNotificationBus.show("Added to Speed Dial")
                        },
                        onOpenFindInPage = { showFindInPage = true },
                        onToggleZoomBar = { showZoomBar = !showZoomBar },
                        onSaveOffline = {
                            val wv = webViewInstance
                            if (wv != null && !currentDisplayUrl.startsWith("file://", ignoreCase = true)) {
                                SystemWebViewEngine.saveOfflineArchive(
                                    context = context,
                                    webView = wv,
                                    title = pageTitle,
                                    url = currentDisplayUrl
                                ) { saved ->
                                    if (saved != null) {
                                        latestOnOfflinePageSaved(saved)
                                        AppNotificationBus.show("Saved for offline reading")
                                    } else {
                                        AppNotificationBus.show("Unable to save page offline", isError = true)
                                    }
                                }
                            } else {
                                AppNotificationBus.show("Open an online page to save offline", isError = true)
                            }
                        },
                        onCopyLink = {
                            clipboardManager.setText(AnnotatedString(currentDisplayUrl))
                            AppNotificationBus.show("URL copied to clipboard")
                        },
                        onPasteAndGo = { clipTarget ->
                            keyboardController?.hide()
                            isEditingUrl = false
                            onClearSuggestions()
                            onRecordRecentSearch(clipTarget)
                            val resolved = SystemWebViewEngine.formatAddressOrSearch(
                                input = clipTarget,
                                engineName = defaultSearchEngine,
                                httpsOnly = latestHttpsOnly,
                                customEngines = customSearchEngines
                            )
                            navigateWebViewSafely(resolved, webViewInstance)
                        },
                        onInsertClipPaste = { clipTarget ->
                            editedUrlText = clipTarget
                            onSuggestionQueryChange(clipTarget)
                        },
                        onFindQueryChange = {
                            findQuery = it
                            if (it.isNotEmpty()) webViewInstance?.findAllAsync(it) else webViewInstance?.clearMatches()
                        },
                        onFindNext = { forward -> webViewInstance?.findNext(forward) },
                        onCloseFind = {
                            showFindInPage = false
                            findQuery = ""
                            webViewInstance?.clearMatches()
                        },
                        isDesktopMode = effectiveDesktopMode,
                        onToggleDesktopMode = {
                            val siteHost = SiteSettingsStore.normalizeHost(currentDisplayUrl)
                                .ifBlank { extractDomain(currentDisplayUrl) }
                            val nextDesktop = !effectiveDesktopMode
                            if (siteHost.isNotBlank()) {
                                latestOnUpdateSiteRule(siteHost) { rule ->
                                    rule.copy(desktopMode = nextDesktop)
                                }
                                AppNotificationBus.show(
                                    if (nextDesktop) "PC mode on for $siteHost"
                                    else "Mobile mode on for $siteHost"
                                )
                            } else {
                                AppNotificationBus.show("Open a website to switch view mode", isError = true)
                            }
                        },
                        onStartElementZapper = {
                            if (isZapperActive) stopZapperMode() else startZapperMode()
                        },
                        onOpenPageMedia = {
                            val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                            if (blacklisted) {
                                sniffedMediaByTab.remove(effectiveTabKey)
                                pageMediaSheetItems = emptyList()
                            } else {
                                pageMediaSheetItems = sniffedMediaByTab[effectiveTabKey].orEmpty()
                                refreshDomMediaScan()
                            }
                            showPageMediaSheet = true
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!effectiveFullscreen && isLoading) {
                BrowserLoadingProgressBar(
                    progressProvider = { progress },
                    topOffsetPxProvider = { webViewTopOffsetPx },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter)
                        .zIndex(5f)
                )
            }

            val navBarBottomInsetDp = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
            val bottomOverlayDp = if (isVideoFullscreenActive) {
                0.dp
            } else {
                with(density) { bottomOverlayHeightPx.coerceAtLeast(0).toDp() }
            }
            val fixedWebViewTopPaddingDp = if (!effectiveFullscreen && !hideAddressBarOnScroll) {
                topHeaderHeightDp
            } else {
                0.dp
            }
            val fixedWebViewBottomPaddingDp = when {
                isVideoFullscreenActive -> 0.dp
                !hideToolbarOnScroll -> bottomOverlayDp
                else -> minOf(navBarBottomInsetDp, bottomOverlayDp)
            }
            val webViewOffsetY = if (hideAddressBarOnScroll && !effectiveFullscreen) webViewTopOffsetPx else 0
            val overlayTopPaddingDp = when {
                effectiveFullscreen -> 0.dp
                !hideAddressBarOnScroll -> topHeaderHeightDp
                else -> with(density) { webViewTopOffsetPx.coerceAtLeast(0).toDp() }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = fixedWebViewTopPaddingDp, bottom = fixedWebViewBottomPaddingDp)
                    .clipToBounds()
                    .background(if (isVideoFullscreenActive) Color.Black else appTheme.background)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, webViewOffsetY) }
                ) {
                    key(effectiveTabKey, webViewRecreateKey) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize().testTag("system_webview_engine"),
                factory = { ctx ->
                    val session = pool.getOrCreate(effectiveTabKey, activityContext = ctx) { WebView(ctx) }
                    val tabKeyForClient = effectiveTabKey
                    session.isIncognito = isIncognitoMode
                    session.webView.apply {
                        (parent as? ViewGroup)?.removeView(this)
                        setBackgroundColor(webViewBgArgb)
                        SystemWebViewEngine.applySettings(this, runtimeConfig)
                        SystemWebViewEngine.installServiceWorkerBlocker()
                        SystemWebViewEngine.installYouTubeDocumentStartScript(this)
                        settings.setSupportMultipleWindows(shouldBlockPopups)
                        settings.javaScriptCanOpenWindowsAutomatically = true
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

                        runCatching { removeJavascriptInterface("BrowsonVideoBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onVideoPlaybackChanged(playing: Boolean) {
                                    post {
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                        ) {
                                            latestOnVideoPlaybackChanged(playing)
                                        }
                                    }
                                }
                            },
                            "BrowsonVideoBridge"
                        )

                        runCatching { removeJavascriptInterface("BrowsonZapperBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun onElementSelected(selector: String?, label: String?, canExpandParent: Boolean) {
                                    val cleanSelector = ElementZapper.sanitizeSelector(selector)
                                    post {
                                        if (!session.isDestroyed && !isWebViewDestroyed &&
                                            latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                        ) {
                                            zapperSelectedSelector = cleanSelector
                                            zapperSelectedLabel = label?.trim()
                                            zapperCanExpandParent = canExpandParent
                                        }
                                    }
                                }
                            },
                            "BrowsonZapperBridge"
                        )

                        val isTouchInNestedScroller = java.util.concurrent.atomic.AtomicBoolean(false)
                        runCatching { removeJavascriptInterface("BrowsonTouchBridge") }
                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun setNestedScrollActive(active: Boolean) {
                                    isTouchInNestedScroller.set(active)
                                    if (active) {
                                        post {
                                            pullRefreshOffsetPx = 0f
                                        }
                                    }
                                }
                            },
                            "BrowsonTouchBridge"
                        )

                        var accumulatedScrollDy = 0
                        var lastBarToggleTimeMs = 0L
                        var lastLayoutResizeTimeMs = 0L
                        var lastTouchCssX = 0f
                        var lastTouchCssY = 0f
                        var activePointerDown = false
                        var lastTouchRawY = 0f
                        var netFingerDragY = 0f
                        var pullStartRawX = 0f
                        var pullStartRawY = 0f
                        var isPullTracking = false
                        val hideThresholdPx = (56f * resources.displayMetrics.density).toInt().coerceAtLeast(84)
                        val showThresholdPx = (56f * resources.displayMetrics.density).toInt().coerceAtLeast(84)
                        val topSnapThresholdPx = (16f * resources.displayMetrics.density).toInt().coerceAtLeast(24)
                        val minScrollYToHidePx = (72f * resources.displayMetrics.density).toInt().coerceAtLeast(108)
                        val pullTriggerPx = (88f * resources.displayMetrics.density).coerceAtLeast(132f)

                        addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                            if (bottom - top != oldBottom - oldTop) {
                                lastLayoutResizeTimeMs = android.os.SystemClock.uptimeMillis()
                            }
                        }

                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    if (latestShowZoomBar) {
                                        showZoomBar = false
                                    }
                                    activePointerDown = true
                                    isTouchInNestedScroller.set(false)
                                    val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                                    lastTouchCssX = event.x / d
                                    lastTouchCssY = event.y / d
                                    lastTouchRawY = event.rawY
                                    netFingerDragY = 0f
                                    if (latestPullToRefreshEnabled && v.scrollY <= 4 &&
                                        !latestIsVideoFullscreen && !latestIsEditingUrl
                                    ) {
                                        pullStartRawX = event.rawX
                                        pullStartRawY = event.rawY
                                        isPullTracking = true
                                    } else {
                                        isPullTracking = false
                                    }
                                    pullRefreshOffsetPx = 0f
                                }
                                MotionEvent.ACTION_POINTER_DOWN -> {
                                    val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                                    lastTouchCssX = event.x / d
                                    lastTouchCssY = event.y / d
                                    isPullTracking = false
                                    pullRefreshOffsetPx = 0f
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                                    lastTouchCssX = event.x / d
                                    lastTouchCssY = event.y / d
                                    netFingerDragY += (event.rawY - lastTouchRawY)
                                    lastTouchRawY = event.rawY
                                    if (isPullTracking) {
                                        if (isTouchInNestedScroller.get() || v.scrollY > 4 || !latestPullToRefreshEnabled) {
                                            isPullTracking = false
                                            pullRefreshOffsetPx = 0f
                                        } else {
                                            val dx = abs(event.rawX - pullStartRawX)
                                            val dy = event.rawY - pullStartRawY
                                            val pullSlopPx = (24f * d).coerceAtLeast(32f)
                                            if (dx > abs(dy) && dx > 16f * d) {
                                                isPullTracking = false
                                                pullRefreshOffsetPx = 0f
                                            } else if (dy > pullSlopPx) {
                                                pullRefreshOffsetPx = ((dy - pullSlopPx) * 0.45f).coerceIn(0f, pullTriggerPx * 1.4f)
                                            } else {
                                                pullRefreshOffsetPx = 0f
                                            }
                                        }
                                    }
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    activePointerDown = false
                                    if (isPullTracking &&
                                        !isTouchInNestedScroller.get() &&
                                        pullRefreshOffsetPx >= pullTriggerPx &&
                                        event.actionMasked == MotionEvent.ACTION_UP
                                    ) {
                                        isPullRefreshing = true
                                        session.clearBackForwardPending()
                                        (v as? WebView)?.let { wv ->
                                            wv.settings.cacheMode = if (isIncognitoMode) {
                                                WebSettings.LOAD_NO_CACHE
                                            } else {
                                                WebSettings.LOAD_DEFAULT
                                            }
                                            wv.reload()
                                        }
                                    }
                                    isPullTracking = false
                                    pullRefreshOffsetPx = 0f
                                    netFingerDragY = 0f
                                    isTouchInNestedScroller.set(false)
                                }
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
                            if (now - lastLayoutResizeTimeMs < 300L || isTouchInNestedScroller.get()) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }
                            val dy = scrollY - oldScrollY
                            if (dy == 0) return@setOnScrollChangeListener

                            if (scrollY <= topSnapThresholdPx) {
                                accumulatedScrollDy = 0
                                if (!latestBarsVisible && now - lastBarToggleTimeMs > 240L) {
                                    lastBarToggleTimeMs = now
                                    onBarsVisibilityChange(true)
                                }
                                return@setOnScrollChangeListener
                            }

                            if (now - lastBarToggleTimeMs < 420L) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }

                            if (abs(dy) <= 2) return@setOnScrollChangeListener

                            if (activePointerDown &&
                                ((netFingerDragY < -14f && dy < 0) || (netFingerDragY > 14f && dy > 0))
                            ) {
                                accumulatedScrollDy = 0
                                return@setOnScrollChangeListener
                            }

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
                                    AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
                                }
                                return@setDownloadListener
                            }

                            val enqueueHandler = latestOnEnqueueDownload
                            if (enqueueHandler != null) {
                                enqueueHandler(cleanUrl, userAgent.orEmpty(), contentDisposition, mimetype, contentLength)
                            } else {
                                latestOnDownloadStarted(fileName, cleanUrl, contentLength.coerceAtLeast(0L), ext)
                                AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val reqUri = request?.url ?: return false
                                val reqUrl = reqUri.toString()
                                val scheme = reqUri.scheme?.lowercase().orEmpty()
                                val host = reqUri.host?.lowercase()

                                if (scheme == "http" || scheme == "https") {
                                    val isMainFrame = request?.isForMainFrame ?: true
                                    val currentPageUrl = pageUrlHolder.get().orEmpty()
                                    val inYouTube = YouTubeAdBlocker.isYouTubeContext(
                                        pageUrl = currentPageUrl,
                                        requestUrl = reqUrl,
                                        isMainFrame = isMainFrame
                                    )
                                    if (inYouTube) {
                                        if (YouTubeAdBlocker.shouldBlockNavigation(reqUrl, currentPageUrl)) {
                                            return true
                                        }
                                        if (isMainFrame && latestHttpsOnly && scheme == "http") {
                                            view?.loadUrl(reqUrl.replaceFirst("http://", "https://"))
                                            return true
                                        }
                                        return false
                                    }
                                    val siteAdBlockOverride = SiteSettingsStore.getRule(currentPageUrl)?.adBlockEnabled
                                    val blockAdsHere = siteAdBlockOverride ?: latestAdBlock
                                    if (!isMainFrame) {
                                        if (blockAdsHere) {
                                            if (ContentBlockerEngine.shouldBlockResource(
                                                    requestUrl = reqUrl,
                                                    pageUrl = currentPageUrl,
                                                    resourceType = BlockerResourceType.SUBDOCUMENT
                                                ) != null
                                            ) {
                                                onAdBlocked()
                                                return true
                                            }
                                            if (WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHostHolder.get())) {
                                                ContentBlockerEngine.recordFallbackAdBlocked(
                                                    host = host.orEmpty(),
                                                    pageHost = pageHostHolder.get().orEmpty(),
                                                    rule = "WebViewAdBlocker"
                                                )
                                                onAdBlocked()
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
                                            onAdBlocked()
                                            if (isSecurityBlock) {
                                                view?.post {
                                                    blockedSecurityTarget = reqUrl to decision
                                                    session.blockedSecurityTarget = reqUrl to decision
                                                    isLoading = false
                                                    hasPageCommitted = true
                                                    currentDisplayUrl = reqUrl
                                                    pageUrlHolder.set(reqUrl)
                                                    pageHostHolder.set(host ?: decision.matchedHost)
                                                    session.currentDisplayUrl = reqUrl
                                                    session.isLoading = false
                                                    session.hasPageCommitted = true
                                                    dispatchNavigationUpdate(tabKeyForClient, reqUrl, null, view.canGoBack(), view.canGoForward(), false)
                                                }
                                            } else {
                                                view?.post {
                                                    showBlockedPopupNotice(
                                                        urlOrHost = host ?: decision.matchedHost,
                                                        targetUrl = reqUrl,
                                                        openInNewTab = false,
                                                        fallbackHost = pageHostHolder.get()
                                                    )
                                                }
                                            }
                                            return true
                                        }
                                    }
                                    if (blockAdsHere && !popupOpenBypass &&
                                        WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHostHolder.get())
                                    ) {
                                        ContentBlockerEngine.recordFallbackAdBlocked(
                                            host = host.orEmpty(),
                                            pageHost = pageHostHolder.get().orEmpty(),
                                            rule = "WebViewAdBlocker"
                                        )
                                        onAdBlocked()
                                        view?.post {
                                            showBlockedPopupNotice(
                                                urlOrHost = host,
                                                targetUrl = reqUrl,
                                                openInNewTab = false,
                                                fallbackHost = pageHostHolder.get()
                                            )
                                        }
                                        return true
                                    }
                                    val isGetRequest = request?.method == null || request.method.equals("GET", ignoreCase = true)
                                    val isHttpRedirect = request?.isRedirect == true
                                    val preserveAuthUrl = !isGetRequest || isHttpRedirect || WebLoginScripts.isAuthFlowUrl(reqUrl)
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
                                        val resolved = intent.resolveActivity(ctx.packageManager)
                                        if (resolved != null && resolved.packageName != ctx.packageName) {
                                            when (latestExternalAppLinkMode) {
                                                ExternalAppLinkMode.OPEN_APP -> ctx.startActivity(intent)
                                                ExternalAppLinkMode.BROWSER_ONLY -> {
                                                    val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                                                    if (!fallbackUrl.isNullOrBlank() &&
                                                        (fallbackUrl.startsWith("http://", ignoreCase = true) || fallbackUrl.startsWith("https://", ignoreCase = true))
                                                    ) {
                                                        view?.loadUrl(fallbackUrl)
                                                    } else {
                                                        AppNotificationBus.show("Blocked external app launch", isError = true)
                                                    }
                                                }
                                                ExternalAppLinkMode.ASK -> {
                                                    val appLabel = runCatching {
                                                        val ai = ctx.packageManager.getApplicationInfo(resolved.packageName, 0)
                                                        ctx.packageManager.getApplicationLabel(ai).toString()
                                                    }.getOrDefault(resolved.packageName)
                                                    view?.post {
                                                        pendingExternalAppPrompt = appLabel to intent
                                                    }
                                                }
                                            }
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
                                    val resolved = intent.resolveActivity(ctx.packageManager)
                                    if (resolved != null && resolved.packageName != ctx.packageName) {
                                        when (latestExternalAppLinkMode) {
                                            ExternalAppLinkMode.OPEN_APP -> ctx.startActivity(intent)
                                            ExternalAppLinkMode.BROWSER_ONLY -> AppNotificationBus.show("Blocked external app launch", isError = true)
                                            ExternalAppLinkMode.ASK -> {
                                                val appLabel = runCatching {
                                                    val ai = ctx.packageManager.getApplicationInfo(resolved.packageName, 0)
                                                    ctx.packageManager.getApplicationLabel(ai).toString()
                                                }.getOrDefault(resolved.packageName)
                                                view?.post {
                                                    pendingExternalAppPrompt = appLabel to intent
                                                }
                                            }
                                        }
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
                                if (host != null && (host == "googlevideo.com" || host.endsWith(".googlevideo.com"))) {
                                    val lowerReqUrl = reqUrl.lowercase()
                                    if (!lowerReqUrl.contains("adformat=") &&
                                        !lowerReqUrl.contains("&oad=") &&
                                        !lowerReqUrl.contains("?oad=") &&
                                        !lowerReqUrl.contains("/pagead/")
                                    ) {
                                        return super.shouldInterceptRequest(view, request)
                                    }
                                }
                                val pageHost = pageHostHolder.get()
                                val pageUrl = pageUrlHolder.get().orEmpty()
                                val effectivePageUrl = ContentBlockerEngine.resolveEffectivePageUrl(pageUrl, request.requestHeaders)

                                // YouTube uses exclusively its own dedicated ad blocker; bypass all browser/system blockers inside YouTube
                                if (YouTubeAdBlocker.isYouTubeContext(effectivePageUrl, reqUrl, isMainFrame = request.isForMainFrame)) {
                                    YouTubeAdBlocker.shouldInterceptRequest(request, effectivePageUrl)?.let { ytBlocked ->
                                        return ytBlocked
                                    }
                                    if (request.isForMainFrame &&
                                        !isIncognitoMode &&
                                        latestSmartCacheEnabled &&
                                        session.forceSmartCacheServeOnce
                                    ) {
                                        SmartCacheManager.openCachedWebResourceResponse(ctx, tabKeyForClient, reqUrl)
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
                                        onAdBlocked()
                                        view?.post {
                                            blockedSecurityTarget = reqUrl to decision
                                            session.blockedSecurityTarget = reqUrl to decision
                                            isLoading = false
                                            hasPageCommitted = true
                                            currentDisplayUrl = reqUrl
                                            pageUrlHolder.set(reqUrl)
                                            pageHostHolder.set(host ?: decision.matchedHost)
                                            session.currentDisplayUrl = reqUrl
                                            session.isLoading = false
                                            session.hasPageCommitted = true
                                        }
                                        return ContentBlockerEngine.buildSecurityBlockedHtmlResponse(decision)
                                    }

                                    if (!isIncognitoMode &&
                                        latestSmartCacheEnabled &&
                                        (session.pendingBackForwardNav || session.forceSmartCacheServeOnce)
                                    ) {
                                        val reqKey = SmartCacheManager.normalizeCacheUrlKey(reqUrl)
                                        val targetKey = session.pendingBackForwardTargetKey
                                        val matchesBackForward = reqKey != null &&
                                            (session.forceSmartCacheServeOnce || targetKey == null || targetKey == reqKey)
                                        val dnsCachedBlocked = host?.let { h ->
                                            WebViewDnsResolver.getCachedResult(h, latestDnsProvider, latestCustomDns)?.isBlocked == true &&
                                                !ContentBlockerEngine.isUnsafeHostAllowedForSession(h)
                                        } ?: false
                                        if (matchesBackForward && !dnsCachedBlocked) {
                                            SmartCacheManager.openCachedWebResourceResponse(ctx, tabKeyForClient, reqUrl)
                                                ?.let { cachedPage ->
                                                    session.forceSmartCacheServeOnce = false
                                                    return cachedPage
                                                }
                                        }
                                    }
                                }

                                val blockAdsHere = SiteSettingsStore.getRule(effectivePageUrl)?.adBlockEnabled ?: latestAdBlock
                                val provider = latestDnsProvider
                                val customDns = latestCustomDns
                                val usesCustomOrDohDns = provider != DnsProvider.SYSTEM || customDns != null
                                val dnsCanBlockDomains = provider.blocksAds || customDns != null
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
                                        onAdBlocked()
                                        return blocked
                                    }

                                    if (WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHost)) {
                                        ContentBlockerEngine.recordFallbackAdBlocked(
                                            host = host.orEmpty(),
                                            pageHost = pageHost.orEmpty(),
                                            rule = "WebViewAdBlocker"
                                        )
                                        onAdBlocked()
                                        return WebViewAdBlocker.blockedResponse(reqUrl, resourceType)
                                    }
                                }

                                if (!host.isNullOrBlank()) {
                                    if (!usesCustomOrDohDns || !dnsCanBlockDomains) {
                                        if (request.isForMainFrame) {
                                            val cached = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                            if (cached != null) {
                                                lastReportedHost.set(host)
                                                onHostResolved(host, cached.ips.firstOrNull(), cached.latencyMs)
                                            } else {
                                                WebViewDnsResolver.prefetchHostAsync(host, provider, customDns) { dnsResult ->
                                                    lastReportedHost.set(host)
                                                    onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                                }
                                            }
                                        }
                                    } else if (request.isForMainFrame) {
                                        val dnsResult = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                            ?: WebViewDnsResolver.resolveHostWithBriefWait(host, provider, customDns, timeoutMs = 180L)
                                        if (dnsResult == null) {
                                            WebViewDnsResolver.prefetchHostAsync(host, provider, customDns) { resolved ->
                                                lastReportedHost.set(host)
                                                onHostResolved(host, resolved.ips.firstOrNull(), resolved.latencyMs)
                                            }
                                        } else {
                                            lastReportedHost.set(host)
                                            onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                            if (dnsResult.isBlocked && !ContentBlockerEngine.isUnsafeHostAllowedForSession(host)) {
                                                val providerLabel = customDns?.name ?: provider.label
                                                ContentBlockerEngine.recordDnsBlockedEvent(
                                                    host = host,
                                                    pageHost = pageHost.orEmpty(),
                                                    providerLabel = providerLabel
                                                )
                                                onDnsBlocked()
                                                val dnsDecision = BlockDecision(BlockerCategory.MALWARE, "dns:$providerLabel", host)
                                                view?.post {
                                                    blockedSecurityTarget = reqUrl to dnsDecision
                                                    session.blockedSecurityTarget = reqUrl to dnsDecision
                                                    isLoading = false
                                                    hasPageCommitted = true
                                                    currentDisplayUrl = reqUrl
                                                    pageUrlHolder.set(reqUrl)
                                                    pageHostHolder.set(host)
                                                    session.currentDisplayUrl = reqUrl
                                                    session.isLoading = false
                                                    session.hasPageCommitted = true
                                                }
                                                return ContentBlockerEngine.buildDnsBlockedHtmlResponse(host, providerLabel)
                                            }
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
                                                val type = inferredType ?: ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
                                                return WebViewAdBlocker.blockedResponse(reqUrl, type)
                                            }
                                        } else {
                                            val type = inferredType ?: ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
                                            if (type == BlockerResourceType.SCRIPT || type == BlockerResourceType.SUBDOCUMENT) {
                                                val brief = WebViewDnsResolver.resolveHostWithBriefWait(host, provider, customDns, timeoutMs = 25L)
                                                if (brief != null) {
                                                    if (lastReportedHost.get() == null) {
                                                        lastReportedHost.set(host)
                                                        onHostResolved(host, brief.ips.firstOrNull(), brief.latencyMs)
                                                    }
                                                    if (brief.isBlocked) {
                                                        ContentBlockerEngine.recordDnsBlockedEvent(
                                                            host = host,
                                                            pageHost = pageHost.orEmpty(),
                                                            providerLabel = customDns?.name ?: provider.label
                                                        )
                                                        onDnsBlocked()
                                                        return WebViewAdBlocker.blockedResponse(reqUrl, type)
                                                    }
                                                } else {
                                                    WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                                                }
                                            } else {
                                                WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                                            }
                                        }
                                    }
                                }
                                if (!request.isForMainFrame && latestPageMediaSniffingEnabled) {
                                    PageMediaSniffer.classifyMediaResource(reqUrl)?.let { mediaItem ->
                                        val pageContextUrl = session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                        val mediaBlockedByBlacklist = isMediaGrabberBlacklisted(pageContextUrl) ||
                                            isMediaGrabberBlacklisted(reqUrl)
                                        if (!mediaBlockedByBlacklist) {
                                            val allowed = when (mediaItem.kind) {
                                                com.example.webview.SniffedMediaKind.STREAM -> latestDetectHlsStreamsEnabled
                                                com.example.webview.SniffedMediaKind.AUDIO -> latestDetectAudioMediaEnabled
                                                com.example.webview.SniffedMediaKind.VIDEO -> true
                                            }
                                            if (allowed && !session.isDestroyed && !isWebViewDestroyed) {
                                                val merged = sniffedMediaByTab.compute(tabKeyForClient) { _, existing ->
                                                    PageMediaSniffer.mergeMediaLists(existing.orEmpty(), listOf(mediaItem))
                                                }.orEmpty()
                                                if (tabKeyForClient == latestActiveTabId.ifBlank { "default-single-tab" } && showPageMediaSheet) {
                                                    pageMediaSheetItems = merged
                                                }
                                            }
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            private fun extractAndApplySiteThemeColor(wv: WebView?, targetUrl: String?) {
                                if (!latestSiteThemeColorBarEnabled || wv == null || session.isDestroyed || isWebViewDestroyed) {
                                    session.siteThemeColorArgb = null
                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                        extractedDomSiteColorArgb = null
                                    }
                                    return
                                }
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

                            private fun resolveDesiredCssTheme(): Pair<WebpageCssThemeMode, Boolean> =
                                when (latestThemeOverride) {
                                    WebpageThemeOverride.FORCE_DARK -> WebpageCssThemeMode.FORCE_DARK to false
                                    WebpageThemeOverride.FORCE_LIGHT -> WebpageCssThemeMode.FORCE_LIGHT to false
                                    WebpageThemeOverride.AUTO -> {
                                        if (latestForceDark) WebpageCssThemeMode.FORCE_DARK to true
                                        else WebpageCssThemeMode.NONE to false
                                    }
                                }

                            private fun scanAndApplyWebpageTheme(wv: WebView?, applyCss: Boolean = true) {
                                if (wv == null || session.isDestroyed || isWebViewDestroyed) return
                                val (cssMode, skipIfDark) = resolveDesiredCssTheme()
                                val shouldApplyCss = applyCss && (cssMode != WebpageCssThemeMode.NONE || session.hasInjectedThemeCss)
                                runCatching {
                                    wv.evaluateJavascript(SystemWebViewEngine.buildScanWebpageThemeJs()) { rawTheme ->
                                        if (session.isDestroyed || isWebViewDestroyed) return@evaluateJavascript
                                        val isNativeDark = SystemWebViewEngine.parseScannedWebpageIsDark(rawTheme)
                                        latestOnWebpageNativeThemeDetected(tabKeyForClient, isNativeDark)
                                    }
                                    if (shouldApplyCss) {
                                        session.hasInjectedThemeCss = cssMode != WebpageCssThemeMode.NONE
                                        wv.evaluateJavascript(
                                            SystemWebViewEngine.buildWebpageThemeCssJs(cssMode, skipDarkIfAlreadyDark = skipIfDark),
                                            null
                                        )
                                    }
                                }
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url != null && (isBlankOrAboutBlank(url) ||
                                        url.startsWith("chrome-error://", ignoreCase = true) ||
                                        url.contains("chromewebdata", ignoreCase = true))
                                ) {
                                    return
                                }
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                val currentBlockedUrl = session.blockedSecurityTarget?.first
                                if (currentBlockedUrl != null && !url.isNullOrBlank() && url != currentBlockedUrl) {
                                    session.blockedSecurityTarget = null
                                    if (isCurrentTab) {
                                        blockedSecurityTarget = null
                                    }
                                }
                                session.isLoading = true
                                session.pageError = null
                                if (isCurrentTab && session.blockedSecurityTarget == null) {
                                    view?.visibility = View.VISIBLE
                                }
                                val startedPageKey = SystemWebViewEngine.normalizePreviewPageKey(url)
                                if (startedPageKey.isNotBlank() &&
                                    (startedPageKey != session.previewCapturedPageKey || session.pendingBackForwardPreviewUpdate)
                                ) {
                                    session.previewCaptureGeneration++
                                    session.lastPreviewProgressCaptured = 0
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
                                    session.lastAutoMediaScanUrl = null
                                }
                                url?.let { session.currentDisplayUrl = it }
                                val startedTargetUrl = url ?: session.currentDisplayUrl
                                SystemWebViewEngine.updateActivePageUrl(startedTargetUrl)
                                val startedHost = runCatching { Uri.parse(startedTargetUrl).host?.lowercase() }.getOrNull()
                                val previousHost = pageHostHolder.get()?.lowercase()
                                if (startedHost != null && startedHost != previousHost) {
                                    session.siteThemeColorArgb = null
                                }
                                if (YouTubeAdBlocker.isYouTubePage(startedTargetUrl)) {
                                    SystemWebViewEngine.warmUpYouTubeHosts()
                                    val ytStartJs = buildString {
                                        YouTubeAdBlocker.buildYouTubeAdBlockJs(startedTargetUrl)?.let { append(it).append('\n') }
                                        SystemWebViewEngine.buildYouTubeLayoutFixJs(startedTargetUrl)?.let { append(it).append('\n') }
                                    }
                                    if (ytStartJs.isNotEmpty()) {
                                        runCatching { view?.evaluateJavascript(ytStartJs, null) }
                                    }
                                } else {
                                    runCatching {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    }
                                }
                                if (!isCurrentTab) {
                                    url?.let {
                                        dispatchNavigationUpdate(tabKeyForClient, it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                    }
                                    return
                                }

                                isLoading = true
                                pageError = null
                                autofillSuggestions = emptyList()
                                autofillBarDismissed = false
                                domVideoFullscreen = false
                                currentCommittedTabId.set(tabKeyForClient)
                                if (startedHost != null && startedHost != previousHost) {
                                    extractedDomSiteColorArgb = null
                                }
                                if (url != null && url != lastCommittedUrlHolder.get()) {
                                    hasPageCommitted = false
                                    progress = 0f
                                    onBarsVisibilityChange(true)
                                    isZapperActive = false
                                    zapperSelectedSelector = null
                                    zapperSelectedLabel = null
                                    zapperCanExpandParent = false
                                    sniffedMediaByTab.remove(tabKeyForClient)
                                    session.lastSmartCacheCaptureKey = null
                                    session.lastSmartCacheCaptureMs = 0L
                                }
                                url?.let {
                                    pageUrlHolder.set(it)
                                    pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                    currentDisplayUrl = it
                                    dispatchNavigationUpdate(tabKeyForClient, it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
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
                                if (url != null && (isBlankOrAboutBlank(url) ||
                                        url.startsWith("chrome-error://", ignoreCase = true) ||
                                        url.contains("chromewebdata", ignoreCase = true))
                                ) {
                                    return
                                }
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
                                    val batchedCommitJs = buildString {
                                        if (inYouTube) {
                                            YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { append(it).append('\n') }
                                        } else {
                                            val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: latestAdBlock
                                            if (blockAdsHere && !SystemWebViewEngine.isPureBenchmarkHost(targetUrl)) {
                                                append(WebViewAdBlocker.COSMETIC_FILTER_JS).append('\n')
                                            }
                                            if (blockAdsHere) {
                                                ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { append(it).append('\n') }
                                            }
                                        }
                                        SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { append(it).append('\n') }
                                        append(SystemWebViewEngine.buildNestedScrollDetectorJs()).append('\n')
                                        append(SystemWebViewEngine.buildFullscreenObserverJs()).append('\n')
                                        append(VIDEO_PLAYBACK_OBSERVER_JS).append('\n')
                                        append(SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom))
                                    }
                                    view?.evaluateJavascript(batchedCommitJs, null)
                                }
                                applyCustomHiddenCssNow(view, targetUrl)
                                extractAndApplySiteThemeColor(view, targetUrl)
                                scanAndApplyWebpageTheme(view)
                                if (!inYouTube &&
                                    !SystemWebViewEngine.isPureBenchmarkHost(targetUrl) &&
                                    session.blockedSecurityTarget == null &&
                                    ContentBlockerEngine.state.value.adultBlockerEnabled
                                ) {
                                    runCatching {
                                        view?.evaluateJavascript(AdultContentBlocker.buildMetadataProbeJs()) { rawMeta ->
                                            if (session.isDestroyed || isWebViewDestroyed || session.blockedSecurityTarget != null) {
                                                return@evaluateJavascript
                                            }
                                            ContentBlockerEngine.inspectPageMetadataAndBlockIfAdult(targetUrl, rawMeta)?.let { adultDecision ->
                                                onAdBlocked()
                                                view.post {
                                                    runCatching { view.stopLoading() }
                                                    view.visibility = View.INVISIBLE
                                                    session.blockedSecurityTarget = targetUrl to adultDecision
                                                    session.isLoading = false
                                                    session.hasPageCommitted = true
                                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                                        blockedSecurityTarget = targetUrl to adultDecision
                                                        isLoading = false
                                                        hasPageCommitted = true
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (latestPageMediaSniffingEnabled && isMediaGrabberWishlisted(targetUrl)) {
                                    runDomMediaScanForSession(
                                        wv = view,
                                        tabKeySnapshot = tabKeyForClient,
                                        pageTitleSnapshot = session.pageTitle.ifBlank { view?.title ?: targetUrl },
                                        targetUrlSnapshot = targetUrl,
                                        notifyIfWishlistFound = true
                                    )
                                }
                                val commitPageKey = SystemWebViewEngine.normalizePreviewPageKey(targetUrl)
                                if (session.pendingBackForwardPreviewUpdate &&
                                    commitPageKey.isNotBlank() &&
                                    latestOnRestoreCachedTabPreview(tabKeyForClient, commitPageKey)
                                ) {
                                    session.previewCapturedPageKey = commitPageKey
                                    session.previewLockedForCurrentPage = true
                                    session.pendingBackForwardPreviewUpdate = false
                                    session.previewCaptureGeneration++
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                if (session.isDestroyed || isWebViewDestroyed) return
                                if (url != null && (isBlankOrAboutBlank(url) ||
                                        url.startsWith("chrome-error://", ignoreCase = true) ||
                                        url.contains("chromewebdata", ignoreCase = true))
                                ) {
                                    return
                                }
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                val targetUrl = url ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                val previousHistoryUrl = lastHistoryUrlHolder.getAndSet(targetUrl)
                                val baseChanged = targetUrl.substringBefore('#') != previousHistoryUrl?.substringBefore('#')

                                url?.let {
                                    session.currentDisplayUrl = it
                                    SystemWebViewEngine.updateActivePageUrl(it)
                                }
                                view?.title?.takeUnless { isBlankOrAboutBlank(it) }?.let { session.pageTitle = it }

                                if (url != null) {
                                    val nowMs = android.os.SystemClock.uptimeMillis()
                                    val shouldNotifyUi = baseChanged ||
                                        (nowMs - lastSpaNavUpdateMsHolder.get()) >= 200L
                                    if (isCurrentTab) {
                                        pageUrlHolder.set(url)
                                        if (shouldNotifyUi) {
                                            lastSpaNavUpdateMsHolder.set(nowMs)
                                            pageHostHolder.set(runCatching { Uri.parse(url).host }.getOrNull())
                                            currentDisplayUrl = url
                                            dispatchNavigationUpdate(tabKeyForClient, url, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                        }
                                    } else if (shouldNotifyUi) {
                                        dispatchNavigationUpdate(tabKeyForClient, url, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                    }
                                    if (baseChanged) {
                                        session.lastAutoMediaScanUrl = null
                                        if (isMediaGrabberBlacklisted(targetUrl)) {
                                            sniffedMediaByTab.remove(tabKeyForClient)
                                            if (isCurrentTab) {
                                                pageMediaSheetItems = emptyList()
                                            }
                                        }
                                        view?.postDelayed({
                                            if (!session.isDestroyed && !isWebViewDestroyed) {
                                                scanAndApplyWebpageTheme(view)
                                            }
                                        }, 250L)
                                        if (latestPageMediaSniffingEnabled && isMediaGrabberWishlisted(targetUrl)) {
                                            view?.postDelayed({
                                                if (!session.isDestroyed && !isWebViewDestroyed) {
                                                    runDomMediaScanForSession(
                                                        wv = view,
                                                        tabKeySnapshot = tabKeyForClient,
                                                        pageTitleSnapshot = session.pageTitle.ifBlank { view.title ?: targetUrl },
                                                        targetUrlSnapshot = targetUrl,
                                                        notifyIfWishlistFound = true
                                                    )
                                                }
                                            }, 500L)
                                        }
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
                                                (session.progress * 100f).toInt() >= SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS &&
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
                                            YouTubeAdBlocker.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastAdJs ->
                                                view?.evaluateJavascript(ytFastAdJs) { res ->
                                                    if (res != "\"1\"" && res != "1" && !session.isDestroyed && !isWebViewDestroyed) {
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
                                                if (res != "\"1\"" && res != "1" && !session.isDestroyed && !isWebViewDestroyed) {
                                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                                        runCatching { view.evaluateJavascript(ytJs, null) }
                                                    }
                                                }
                                            }
                                        }
                                        view?.evaluateJavascript(SystemWebViewEngine.buildNestedScrollDetectorJs(), null)
                                        view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                        if (latestWebZoomPercent != 100 || !latestPinchToZoom) {
                                            view?.evaluateJavascript(
                                                SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom),
                                                null
                                            )
                                        }
                                    }
                                    applyCustomHiddenCssNow(view, targetUrl)
                                    if (!isIncognitoMode && latestKeepWebsitesLoggedIn) {
                                        SystemWebViewEngine.flushCookies()
                                    }
                                    if (isCurrentTab) {
                                        autofillBarDismissed = false
                                        injectLoginScriptsAndDetectAutofill(view, targetUrl)
                                    }
                                    extractAndApplySiteThemeColor(view, targetUrl)
                                    if (!isIncognitoMode && latestSmartCacheEnabled && view != null) {
                                        val (historyUrls, currentIdx) = SmartCacheManager.extractHistoryUrlsAndIndex(view)
                                        if (historyUrls.isNotEmpty() && currentIdx in historyUrls.indices) {
                                            val window = SmartCacheManager.computeSmartWindow(historyUrls, currentIdx)
                                            smartCacheIoScope.launch(Dispatchers.IO) {
                                                SmartCacheManager.pruneTabWindow(ctx, tabKeyForClient, window)
                                            }
                                            val cacheUrlKey = SmartCacheManager.normalizeCacheUrlKey(targetUrl)
                                            val nowCaptureMs = android.os.SystemClock.uptimeMillis()
                                            if (!session.isLoading && cacheUrlKey != null &&
                                                (session.lastSmartCacheCaptureKey != cacheUrlKey ||
                                                    nowCaptureMs - session.lastSmartCacheCaptureMs > 8_000L)
                                            ) {
                                                session.lastSmartCacheCaptureKey = cacheUrlKey
                                                session.lastSmartCacheCaptureMs = nowCaptureMs
                                                view.postDelayed({
                                                    if (!session.isDestroyed && !isWebViewDestroyed) {
                                                        runCatching {
                                                            view.evaluateJavascript(SmartCacheManager.buildCaptureSnapshotJs()) { jsRaw ->
                                                                smartCacheIoScope.launch(Dispatchers.IO) {
                                                                    SmartCacheManager.saveSnapshotFromJsResult(
                                                                        context = ctx,
                                                                        tabId = tabKeyForClient,
                                                                        jsResult = jsRaw,
                                                                        historyUrls = historyUrls,
                                                                        currentIndex = currentIdx,
                                                                        isIncognito = isIncognitoMode,
                                                                        smartCacheEnabled = latestSmartCacheEnabled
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
                                if (session.isDestroyed || isWebViewDestroyed) return
                                if (url != null && (isBlankOrAboutBlank(url) ||
                                        url.startsWith("chrome-error://", ignoreCase = true) ||
                                        url.contains("chromewebdata", ignoreCase = true))
                                ) {
                                    return
                                }
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                session.isLoading = false
                                session.hasPageCommitted = true
                                url?.let { session.currentDisplayUrl = it }
                                view?.title?.takeUnless { isBlankOrAboutBlank(it) }?.let { session.pageTitle = it }
                                if (isCurrentTab) {
                                    isLoading = false
                                    hasPageCommitted = true
                                    currentCommittedTabId.set(tabKeyForClient)
                                    url?.let {
                                        lastCommittedUrlHolder.set(it)
                                        pageUrlHolder.set(it)
                                        pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                        currentDisplayUrl = it
                                        dispatchNavigationUpdate(tabKeyForClient, it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, true)
                                    }
                                    view?.title?.takeUnless { isBlankOrAboutBlank(it) }?.let { pageTitle = it }
                                } else {
                                    url?.let {
                                        dispatchNavigationUpdate(tabKeyForClient, it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, true)
                                    }
                                }
                                val targetUrl = url ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                val isPureBenchmark = SystemWebViewEngine.isPureBenchmarkHost(targetUrl)
                                val inYouTube = YouTubeAdBlocker.isYouTubePage(targetUrl)
                                runCatching {
                                    if (inYouTube) {
                                        YouTubeAdBlocker.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastAdJs ->
                                            view?.evaluateJavascript(ytFastAdJs) { res ->
                                                if (res != "\"1\"" && res != "1" && !session.isDestroyed && !isWebViewDestroyed) {
                                                    YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                                        runCatching { view.evaluateJavascript(ytAdJs, null) }
                                                    }
                                                }
                                            }
                                        }
                                        SystemWebViewEngine.buildYouTubeFastSyncJs(targetUrl)?.let { ytFastLayoutJs ->
                                            view?.evaluateJavascript(ytFastLayoutJs) { res ->
                                                if (res != "\"1\"" && res != "1" && !session.isDestroyed && !isWebViewDestroyed) {
                                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                                        runCatching { view.evaluateJavascript(ytJs, null) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val batchedFinishJs = buildString {
                                        if (!inYouTube) {
                                            val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: latestAdBlock
                                            if (blockAdsHere && !isPureBenchmark) {
                                                append(WebViewAdBlocker.COSMETIC_FILTER_JS).append('\n')
                                            }
                                            if (blockAdsHere) {
                                                ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { append(it).append('\n') }
                                            }
                                        }
                                        append(SystemWebViewEngine.buildNestedScrollDetectorJs()).append('\n')
                                        append(SystemWebViewEngine.buildFullscreenObserverJs()).append('\n')
                                        append(VIDEO_PLAYBACK_OBSERVER_JS).append('\n')
                                        val (cssMode, skipIfDark) = resolveDesiredCssTheme()
                                        if (cssMode != WebpageCssThemeMode.NONE) {
                                            session.hasInjectedThemeCss = true
                                            append(SystemWebViewEngine.buildWebpageThemeCssJs(cssMode, skipDarkIfAlreadyDark = skipIfDark)).append('\n')
                                        } else if (session.hasInjectedThemeCss) {
                                            session.hasInjectedThemeCss = false
                                            append("if(document.getElementById('browson-force-dark-style')){").append(SystemWebViewEngine.buildWebpageThemeCssJs(WebpageCssThemeMode.NONE)).append("}\n")
                                        }
                                        append(SystemWebViewEngine.buildWebZoomJs(latestWebZoomPercent, latestPinchToZoom))
                                    }
                                    view?.evaluateJavascript(batchedFinishJs, null)
                                }
                                applyCustomHiddenCssNow(view, targetUrl)
                                if (latestSiteThemeColorBarEnabled) {
                                    extractAndApplySiteThemeColor(view, targetUrl)
                                }
                                scanAndApplyWebpageTheme(view, applyCss = false)
                                if (!inYouTube &&
                                    !isPureBenchmark &&
                                    session.blockedSecurityTarget == null &&
                                    ContentBlockerEngine.state.value.adultBlockerEnabled
                                ) {
                                    runCatching {
                                        view?.evaluateJavascript(AdultContentBlocker.buildMetadataProbeJs()) { rawMeta ->
                                            if (session.isDestroyed || isWebViewDestroyed || session.blockedSecurityTarget != null) {
                                                return@evaluateJavascript
                                            }
                                            ContentBlockerEngine.inspectPageMetadataAndBlockIfAdult(targetUrl, rawMeta)?.let { adultDecision ->
                                                onAdBlocked()
                                                view.post {
                                                    runCatching { view.stopLoading() }
                                                    view.visibility = View.INVISIBLE
                                                    session.blockedSecurityTarget = targetUrl to adultDecision
                                                    session.isLoading = false
                                                    session.hasPageCommitted = true
                                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                                        blockedSecurityTarget = targetUrl to adultDecision
                                                        isLoading = false
                                                        hasPageCommitted = true
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (latestPageMediaSniffingEnabled && isMediaGrabberWishlisted(targetUrl)) {
                                    runDomMediaScanForSession(
                                        wv = view,
                                        tabKeySnapshot = tabKeyForClient,
                                        pageTitleSnapshot = session.pageTitle.ifBlank { view?.title ?: targetUrl },
                                        targetUrlSnapshot = targetUrl,
                                        notifyIfWishlistFound = true
                                    )
                                    view?.postDelayed({
                                        if (!session.isDestroyed && !isWebViewDestroyed) {
                                            runDomMediaScanForSession(
                                                wv = view,
                                                tabKeySnapshot = tabKeyForClient,
                                                pageTitleSnapshot = session.pageTitle.ifBlank { view.title ?: targetUrl },
                                                targetUrlSnapshot = targetUrl,
                                                notifyIfWishlistFound = true
                                            )
                                        }
                                    }, 700L)
                                }
                                view?.postDelayed({
                                    if (!session.isDestroyed && !isWebViewDestroyed) {
                                        if (latestSiteThemeColorBarEnabled) {
                                            extractAndApplySiteThemeColor(view, targetUrl)
                                        }
                                        val (delayedCssMode, _) = resolveDesiredCssTheme()
                                        if (delayedCssMode != WebpageCssThemeMode.NONE || session.hasInjectedThemeCss) {
                                            scanAndApplyWebpageTheme(view)
                                        }
                                    }
                                }, 450L)
                                if (!isIncognitoMode && latestKeepWebsitesLoggedIn) {
                                    SystemWebViewEngine.flushCookies()
                                }
                                if (isCurrentTab) {
                                    injectLoginScriptsAndDetectAutofill(view, targetUrl)
                                }
                                val finishPageKey = SystemWebViewEngine.normalizePreviewPageKey(targetUrl)
                                session.lastPreviewProgressCaptured = 100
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
                                }

                                // Smart Cache Builder & Cleaner (Current + 2 Prev + 1 Forward window)
                                view?.settings?.cacheMode = if (isIncognitoMode) {
                                    WebSettings.LOAD_NO_CACHE
                                } else {
                                    WebSettings.LOAD_DEFAULT
                                }
                                val restoreScrollY = if (session.pendingBackForwardNav) {
                                    session.pendingBackForwardScrollY
                                } else {
                                    0
                                }
                                session.clearBackForwardPending()
                                if (restoreScrollY > 0 && view != null) {
                                    val restoreJs = SmartCacheManager.buildRestoreScrollJs(restoreScrollY)
                                    view.postDelayed({
                                        if (!session.isDestroyed && !isWebViewDestroyed) {
                                            runCatching { view.evaluateJavascript(restoreJs, null) }
                                        }
                                    }, 120L)
                                }
                                if (!isIncognitoMode && latestSmartCacheEnabled && view != null) {
                                    val (historyUrls, currentIdx) = SmartCacheManager.extractHistoryUrlsAndIndex(view)
                                    if (historyUrls.isNotEmpty() && currentIdx in historyUrls.indices) {
                                        val window = SmartCacheManager.computeSmartWindow(historyUrls, currentIdx)
                                        smartCacheIoScope.launch(Dispatchers.IO) {
                                            SmartCacheManager.pruneTabWindow(ctx, tabKeyForClient, window)
                                        }
                                        val cacheUrlKey = SmartCacheManager.normalizeCacheUrlKey(targetUrl)
                                        val nowCaptureMs = android.os.SystemClock.uptimeMillis()
                                        if (cacheUrlKey != null &&
                                            (session.lastSmartCacheCaptureKey != cacheUrlKey ||
                                                nowCaptureMs - session.lastSmartCacheCaptureMs > 8_000L)
                                        ) {
                                            session.lastSmartCacheCaptureKey = cacheUrlKey
                                            session.lastSmartCacheCaptureMs = nowCaptureMs
                                            runCatching {
                                                view.evaluateJavascript(SmartCacheManager.buildCaptureSnapshotJs()) { jsRaw ->
                                                    smartCacheIoScope.launch(Dispatchers.IO) {
                                                        SmartCacheManager.saveSnapshotFromJsResult(
                                                            context = ctx,
                                                            tabId = tabKeyForClient,
                                                            jsResult = jsRaw,
                                                            historyUrls = historyUrls,
                                                            currentIndex = currentIdx,
                                                            isIncognito = isIncognitoMode,
                                                            smartCacheEnabled = latestSmartCacheEnabled
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                if (!isIncognitoMode && session.pageError == null && session.blockedSecurityTarget == null && view != null) {
                                    val saveSig = "${session.loadedNavId}|$targetUrl|${session.pageTitle}"
                                    if (session.lastSavedStateSignature != saveSig) {
                                        val saved = WebViewTabStateStore.saveWebViewStateAsync(
                                            context = ctx,
                                            tabId = tabKeyForClient,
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
                                if (session.isDestroyed || isWebViewDestroyed) return
                                if (request?.isForMainFrame == true) {
                                    val errorCode = error?.errorCode ?: ERROR_UNKNOWN
                                    val rawDesc = error?.description?.toString()?.trim().orEmpty()
                                    if (rawDesc.contains("ERR_ABORTED", ignoreCase = true)) {
                                        return
                                    }
                                    if (blockedSecurityTarget != null || errorCode == ERROR_UNSAFE_RESOURCE) {
                                        return
                                    }
                                    val reqUrl = request.url?.toString().orEmpty()
                                    if (!isIncognitoMode &&
                                        latestSmartCacheEnabled &&
                                        session.pendingBackForwardNav &&
                                        !session.forceSmartCacheServeOnce &&
                                        reqUrl.isNotBlank() &&
                                        SmartCacheManager.getEntryForUrl(ctx, tabKeyForClient, reqUrl) != null
                                    ) {
                                        session.forceSmartCacheServeOnce = true
                                        view?.post {
                                            if (!session.isDestroyed && !isWebViewDestroyed) {
                                                view.reload()
                                            }
                                        }
                                        return
                                    }
                                    session.clearBackForwardPending()
                                    view?.settings?.cacheMode = if (isIncognitoMode) {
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
                                    }
                                    if (latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient) {
                                        view?.visibility = View.INVISIBLE
                                        isLoading = false
                                        hasPageCommitted = true
                                        pageError = msg
                                        if (reqUrl.isNotBlank()) {
                                            currentDisplayUrl = reqUrl
                                            pageUrlHolder.set(reqUrl)
                                            pageHostHolder.set(runCatching { Uri.parse(reqUrl).host }.getOrNull())
                                        }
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
                                    view?.visibility = View.INVISIBLE
                                    isLoading = false
                                    hasPageCommitted = true
                                    pageError = msg
                                }
                            }

                            override fun onSafeBrowsingHit(
                                view: WebView?,
                                request: WebResourceRequest?,
                                threatType: Int,
                                callback: SafeBrowsingResponse?
                            ) {
                                if (session.isDestroyed || isWebViewDestroyed) {
                                    callback?.proceed(false)
                                    return
                                }
                                val reqUrl = request?.url?.toString().orEmpty()
                                val reqHost = FilterListParser.extractHost(reqUrl).ifBlank {
                                    pageHostHolder.get().orEmpty()
                                }
                                if (request?.isForMainFrame == false) {
                                    callback?.backToSafety(false)
                                    return
                                }
                                if (!latestSafeBrowsingEnabled || ContentBlockerEngine.isUnsafeHostAllowedForSession(reqHost)) {
                                    callback?.proceed(false)
                                    return
                                }
                                callback?.backToSafety(false)
                                val resolvedUrl = reqUrl.ifBlank { currentDisplayUrl }
                                val decision = BlockDecision(
                                    category = BlockerCategory.MALWARE,
                                    matchedRule = "safe-browsing:$threatType",
                                    matchedHost = reqHost.ifBlank { extractDomain(resolvedUrl) }
                                )
                                onAdBlocked()
                                view?.post {
                                    blockedSecurityTarget = resolvedUrl to decision
                                    session.blockedSecurityTarget = resolvedUrl to decision
                                    isLoading = false
                                    hasPageCommitted = true
                                    pageError = null
                                    session.isLoading = false
                                    session.hasPageCommitted = true
                                    session.pageError = null
                                    if (resolvedUrl.isNotBlank()) {
                                        currentDisplayUrl = resolvedUrl
                                        pageUrlHolder.set(resolvedUrl)
                                        session.currentDisplayUrl = resolvedUrl
                                    }
                                }
                            }

                            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                                session.isDestroyed = true
                                pool.remove(tabKeyForClient)
                                session.isLoading = false
                                session.hasPageCommitted = true
                                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) detail?.didCrash() == true else true
                                val isCurrentTab = latestActiveTabId.ifBlank { "default-single-tab" } == tabKeyForClient
                                val nowMs = android.os.SystemClock.uptimeMillis()
                                val withinRecoveryCooldown = nowMs - lastRendererCrashRecoveryMs <= 30_000L
                                val canAutoRecover = !didCrash &&
                                    isCurrentTab &&
                                    !isWebViewDestroyed &&
                                    (!withinRecoveryCooldown || rendererCrashRecoveryCount < 2)
                                if (canAutoRecover) {
                                    rendererCrashRecoveryCount = if (withinRecoveryCooldown) rendererCrashRecoveryCount + 1 else 1
                                    lastRendererCrashRecoveryMs = nowMs
                                    session.pageError = null
                                    session.blockedSecurityTarget = null
                                    if (webViewInstance === view) webViewInstance = null
                                    if (activeSession === session) activeSession = null
                                    blockedSecurityTarget = null
                                    pageError = null
                                    isLoading = true
                                    hasPageCommitted = false
                                    progress = 0.05f
                                    webViewRecreateKey++
                                    return true
                                }
                                val msg = if (didCrash) {
                                    "Web page renderer stopped unexpectedly. Tap Retry to reload."
                                } else {
                                    "Web renderer ran low on memory. Tap Retry to reload."
                                }
                                session.pageError = msg
                                if (isCurrentTab) {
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
                                val reqOrigin = request.origin?.toString().orEmpty()
                                val reqHost = SiteSettingsStore.normalizeHost(reqOrigin.ifBlank { pageUrlHolder.get() })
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
                                    return
                                }

                                val wantsCam = PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
                                val wantsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
                                if (!wantsCam && !wantsMic) {
                                    runCatching { request.deny() }
                                    return
                                }
                                if (isIncognitoMode && SiteSettingsStore.getRule(reqHost) == null) {
                                    // Always prompt in incognito rather than persisting defaults
                                }
                                val kind = when {
                                    wantsCam && wantsMic -> WebPermissionKind.CAMERA_AND_MICROPHONE
                                    wantsCam -> WebPermissionKind.CAMERA
                                    else -> WebPermissionKind.MICROPHONE
                                }
                                val rule = SiteSettingsStore.getRule(reqHost)
                                val camSaved = rule?.cameraAllowed
                                val micSaved = rule?.micAllowed
                                val explicitlyBlocked = (wantsCam && camSaved == false) || (wantsMic && micSaved == false)
                                val explicitlyAllowed = !isIncognitoMode &&
                                    (!wantsCam || camSaved == true) &&
                                    (!wantsMic || micSaved == true)
                                val prompt = PendingWebPermissionPrompt(
                                    host = reqHost,
                                    origin = reqOrigin,
                                    kind = kind,
                                    permissionRequest = request
                                )
                                post {
                                    when {
                                        explicitlyBlocked -> runCatching { request.deny() }
                                        explicitlyAllowed -> fulfillWebPermissionPrompt(prompt, persistAllow = false)
                                        else -> pendingPermissionPrompt = prompt
                                    }
                                }
                            }

                            override fun onGeolocationPermissionsShowPrompt(
                                origin: String?,
                                callback: GeolocationPermissions.Callback?
                            ) {
                                if (callback == null || origin.isNullOrBlank()) {
                                    callback?.invoke(origin, false, false)
                                    return
                                }
                                val reqHost = SiteSettingsStore.normalizeHost(origin.ifBlank { pageUrlHolder.get() })
                                val saved = SiteSettingsStore.getRule(reqHost)?.locationAllowed
                                val prompt = PendingWebPermissionPrompt(
                                    host = reqHost,
                                    origin = origin,
                                    kind = WebPermissionKind.LOCATION,
                                    geoCallback = callback
                                )
                                post {
                                    when {
                                        saved == false -> callback.invoke(origin, false, false)
                                        saved == true && !isIncognitoMode -> fulfillWebPermissionPrompt(prompt, persistAllow = false)
                                        else -> pendingPermissionPrompt = prompt
                                    }
                                }
                            }

                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?
                            ): Boolean {
                                if (filePathCallback == null) return false
                                pendingFilePathCallback?.onReceiveValue(null)
                                pendingFilePathCallback = filePathCallback
                                val acceptTypes = fileChooserParams?.acceptTypes
                                    ?.mapNotNull { t -> t?.trim()?.takeIf { it.contains('/') } }
                                    ?.takeIf { it.isNotEmpty() }
                                    ?.toTypedArray()
                                    ?: arrayOf("*/*")
                                val isMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                                val launched = runCatching {
                                    if (isMultiple) {
                                        multiFileChooserLauncher.launch(acceptTypes)
                                    } else {
                                        singleFileChooserLauncher.launch(acceptTypes)
                                    }
                                    true
                                }.getOrElse {
                                    pendingFilePathCallback?.onReceiveValue(null)
                                    pendingFilePathCallback = null
                                    false
                                }
                                return launched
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
                                if (newProgress in SystemWebViewEngine.PREVIEW_CAPTURE_MIN_PROGRESS..100 &&
                                    session.hasPageCommitted &&
                                    session.pageError == null &&
                                    view != null &&
                                    view.scrollY <= 4 &&
                                    SystemWebViewEngine.shouldCapturePreviewAtProgress(
                                        progressPercent = newProgress,
                                        lastCapturedProgress = session.lastPreviewProgressCaptured
                                    )
                                ) {
                                    val progressUrl = view.url?.takeIf { it.isNotBlank() }
                                        ?: session.currentDisplayUrl.ifBlank { pageUrlHolder.get() }
                                    val progressPageKey = SystemWebViewEngine.normalizePreviewPageKey(progressUrl)
                                    if (progressPageKey.isNotBlank() &&
                                        (!session.previewLockedForCurrentPage ||
                                            session.previewCapturedPageKey != progressPageKey ||
                                            session.pendingBackForwardPreviewUpdate)
                                    ) {
                                        session.lastPreviewProgressCaptured = newProgress
                                        val gen = session.previewCaptureGeneration
                                        view.postDelayed({
                                            if (!session.isDestroyed && !isWebViewDestroyed &&
                                                session.previewCaptureGeneration == gen &&
                                                view.scrollY <= 4
                                            ) {
                                                captureTopPreviewForPage(
                                                    targetTabId = tabKeyForClient,
                                                    view = view,
                                                    rawUrl = progressUrl,
                                                    lockAfterSuccess = false
                                                )
                                            }
                                        }, 150L)
                                    }
                                }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                title?.takeUnless { isBlankOrAboutBlank(it) }?.let {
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
                                val hit = runCatching { view?.hitTestResult }.getOrNull()
                                val hitExtra = if (hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
                                    hit.extra?.trim().orEmpty()
                                } else {
                                    ""
                                }
                                if (inYouTubeWindow) {
                                    if (!isUserGesture) return false
                                } else if (latestShouldBlockPopups && !isUserGesture &&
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
                                    onAdBlocked()
                                    if (hasHttpHit) {
                                        view?.post {
                                            showBlockedPopupNotice(
                                                urlOrHost = hitHost,
                                                targetUrl = hitExtra,
                                                openInNewTab = true,
                                                fallbackHost = currentPageHost
                                            )
                                        }
                                        return false
                                    }
                                    val peekTransport = resultMsg?.obj as? WebView.WebViewTransport
                                    if (peekTransport != null) {
                                        val noticeId = showBlockedPopupNotice(
                                            urlOrHost = currentPageHost,
                                            targetUrl = null,
                                            openInNewTab = true,
                                            fallbackHost = currentPageHost
                                        )
                                        val peekView = WebView(ctx).apply {
                                            settings.javaScriptEnabled = false
                                            settings.domStorageEnabled = false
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
                                                            if (blockedPopupNotice?.id == noticeId) {
                                                                blockedPopupNotice = blockedPopupNotice?.copy(
                                                                    domain = resolvedHost,
                                                                    targetUrl = clean
                                                                )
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
                                        peekTransport.webView = peekView
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                    view?.post {
                                        showBlockedPopupNotice(
                                            urlOrHost = currentPageHost,
                                            targetUrl = null,
                                            openInNewTab = true,
                                            fallbackHost = currentPageHost
                                        )
                                    }
                                    return false
                                }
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
                                    val hitBypass = ContentBlockerEngine.consumeAllowedPopupNavigation(hitExtra) ||
                                        ContentBlockerEngine.isPopupHostTemporarilyAllowed(hitHost.orEmpty())
                                    val navDecision = if (hitBypass) {
                                        ContentBlockerEngine.shouldBlockMainFrameSecurity(hitExtra)
                                    } else {
                                        ContentBlockerEngine.shouldBlockNavigation(hitExtra, currentPageUrl)
                                    }
                                    val isFallbackAd = !hitBypass && latestAdBlock &&
                                        WebViewAdBlocker.isBlockedRequest(hitExtra, hitHost, currentPageHost)
                                    if (navDecision != null || isFallbackAd) {
                                        ContentBlockerEngine.recordPopupBlocked(
                                            host = hitHost.orEmpty().ifBlank { "popup-window" },
                                            pageHost = currentPageHost,
                                            rule = navDecision?.matchedRule ?: "popup-target-blank"
                                        )
                                        onAdBlocked()
                                        if (navDecision?.category == BlockerCategory.MALWARE) {
                                            view?.post {
                                                blockedSecurityTarget = hitExtra to navDecision
                                                session.blockedSecurityTarget = hitExtra to navDecision
                                                isLoading = false
                                                hasPageCommitted = true
                                                currentDisplayUrl = hitExtra
                                                pageUrlHolder.set(hitExtra)
                                                pageHostHolder.set(hitHost ?: navDecision.matchedHost)
                                                session.currentDisplayUrl = hitExtra
                                                session.isLoading = false
                                                session.hasPageCommitted = true
                                            }
                                        } else {
                                            view?.post {
                                                showBlockedPopupNotice(
                                                    urlOrHost = hitHost,
                                                    targetUrl = hitExtra,
                                                    openInNewTab = true,
                                                    fallbackHost = currentPageHost
                                                )
                                            }
                                        }
                                        return false
                                    }
                                    val cleaned = ContentBlockerEngine.stripTrackingQueryParams(hitExtra)
                                    latestOnOpenUrlInNewTab(cleaned, isIncognitoMode)
                                    return false
                                }
                                val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                val inspectorView = WebView(ctx).apply {
                                    settings.javaScriptEnabled = latestJavaScriptEnabled
                                    settings.domStorageEnabled = true
                                    view?.settings?.userAgentString?.takeIf { it.isNotBlank() }?.let {
                                        settings.userAgentString = it
                                    }
                                    webViewClient = object : WebViewClient() {
                                        var handled = false
                                        private fun destroyInspector() {
                                            post {
                                                runCatching {
                                                    stopLoading()
                                                    destroy()
                                                }
                                            }
                                        }

                                        private fun inspectAndRoute(targetUrl: String?): Boolean {
                                            if (handled) return true
                                            val cleanTarget = targetUrl?.trim().orEmpty()
                                            val lowerTarget = cleanTarget.lowercase()
                                            if (cleanTarget.isEmpty() ||
                                                lowerTarget.startsWith("about:") ||
                                                lowerTarget.startsWith("javascript:") ||
                                                lowerTarget.startsWith("data:")
                                            ) {
                                                // Keep inspector alive for window.open("", "_blank") + JS location redirects
                                                return false
                                            }
                                            if (lowerTarget.startsWith("http://") || lowerTarget.startsWith("https://")) {
                                                handled = true
                                                if (inYouTubeWindow) {
                                                    if (!YouTubeAdBlocker.shouldBlockNavigation(cleanTarget, currentPageUrl)) {
                                                        latestOnOpenUrlInNewTab(cleanTarget, isIncognitoMode)
                                                    }
                                                } else {
                                                    val targetHost = runCatching { Uri.parse(cleanTarget).host?.lowercase() }.getOrNull()
                                                    val targetBypass = ContentBlockerEngine.consumeAllowedPopupNavigation(cleanTarget) ||
                                                        ContentBlockerEngine.isPopupHostTemporarilyAllowed(targetHost.orEmpty())
                                                    val decision = if (targetBypass) {
                                                        ContentBlockerEngine.shouldBlockMainFrameSecurity(cleanTarget)
                                                    } else {
                                                        ContentBlockerEngine.shouldBlockNavigation(cleanTarget, currentPageUrl)
                                                    }
                                                    val isFallbackBlocked = !targetBypass && latestAdBlock &&
                                                        WebViewAdBlocker.isBlockedRequest(cleanTarget, targetHost, currentPageHost)
                                                    if (decision != null || isFallbackBlocked) {
                                                        ContentBlockerEngine.recordPopupBlocked(
                                                            host = targetHost.orEmpty().ifBlank { "popup-window" },
                                                            pageHost = currentPageHost,
                                                            rule = decision?.matchedRule ?: "popup-window"
                                                        )
                                                        onAdBlocked()
                                                        if (decision?.category == BlockerCategory.MALWARE) {
                                                            view?.post {
                                                                blockedSecurityTarget = cleanTarget to decision
                                                                session.blockedSecurityTarget = cleanTarget to decision
                                                                isLoading = false
                                                                hasPageCommitted = true
                                                                currentDisplayUrl = cleanTarget
                                                                pageUrlHolder.set(cleanTarget)
                                                                pageHostHolder.set(targetHost ?: decision.matchedHost)
                                                                session.currentDisplayUrl = cleanTarget
                                                                session.isLoading = false
                                                                session.hasPageCommitted = true
                                                            }
                                                        } else {
                                                            view?.post {
                                                                showBlockedPopupNotice(
                                                                    urlOrHost = targetHost,
                                                                    targetUrl = cleanTarget,
                                                                    openInNewTab = true,
                                                                    fallbackHost = currentPageHost
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        val cleaned = ContentBlockerEngine.stripTrackingQueryParams(cleanTarget)
                                                        latestOnOpenUrlInNewTab(cleaned, isIncognitoMode)
                                                    }
                                                }
                                                destroyInspector()
                                                return true
                                            }
                                            if (lowerTarget.startsWith("intent://")) {
                                                handled = true
                                                runCatching {
                                                    val intent = Intent.parseUri(cleanTarget, Intent.URI_INTENT_SCHEME)
                                                    val fallbackUrl = intent.getStringExtra("browser_fallback_url")
                                                    if (!fallbackUrl.isNullOrBlank() &&
                                                        (fallbackUrl.startsWith("http://", ignoreCase = true) ||
                                                            fallbackUrl.startsWith("https://", ignoreCase = true))
                                                    ) {
                                                        latestOnOpenUrlInNewTab(fallbackUrl, isIncognitoMode)
                                                    }
                                                }
                                                destroyInspector()
                                                return true
                                            }
                                            return false
                                        }

                                        override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                            if (req?.method.equals("POST", ignoreCase = true)) {
                                                return false
                                            }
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
                                    }, 6000L)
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

                        val candidateStartUrl = currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) } ?: url
                        val startUrl = if (httpsOnlyMode && candidateStartUrl.startsWith("http://", ignoreCase = true)) {
                            "https://" + candidateStartUrl.substring(7)
                        } else {
                            candidateStartUrl
                        }
                        val alreadyLoaded = session.loadedNavId == tabNavId &&
                            (this.url?.let { !isBlankOrAboutBlank(it) } == true || !isBlankOrAboutBlank(session.loadedUrl))
                        if (alreadyLoaded && !session.wasStoppedBeforeCommit) {
                            val restoredUrl = session.currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) }
                                ?: this.url?.takeUnless { isBlankOrAboutBlank(it) }
                                ?: startUrl
                            val restoredTitle = session.pageTitle.takeUnless { isBlankOrAboutBlank(it) }
                                ?: this.title?.takeUnless { isBlankOrAboutBlank(it) }
                                ?: restoredUrl
                            session.isFrozen = false
                            session.lastTouchedAtMs = System.currentTimeMillis()
                            currentDisplayUrl = restoredUrl
                            pageTitle = restoredTitle
                            pageUrlHolder.set(restoredUrl)
                            pageHostHolder.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                            lastCommittedUrlHolder.set(restoredUrl)
                            progress = session.progress
                            isLoading = session.isLoading
                            hasPageCommitted = session.hasPageCommitted || !isBlankOrAboutBlank(this.url)
                            pageError = session.pageError
                            blockedSecurityTarget = session.blockedSecurityTarget
                            visibility = if (session.pageError != null || session.blockedSecurityTarget != null) {
                                View.INVISIBLE
                            } else {
                                View.VISIBLE
                            }
                            extractedDomSiteColorArgb = session.siteThemeColorArgb
                            currentCommittedTabId.set(tabKeyForClient)
                            runCatching { onResume() }
                            post {
                                if (!session.isDestroyed && !isWebViewDestroyed) {
                                    dispatchNavigationUpdate(tabKeyForClient, restoredUrl, restoredTitle, canGoBack(), canGoForward(), false)
                                }
                            }
                        } else {
                            val restoredState = !isIncognitoMode &&
                                !isBlankOrAboutBlank(startUrl) &&
                                WebViewTabStateStore.restoreWebViewState(
                                    context = ctx,
                                    tabId = tabKeyForClient,
                                    isIncognito = false,
                                    webView = this,
                                    expectedUrl = startUrl
                                )
                            session.isFrozen = false
                            session.wasStoppedBeforeCommit = false
                            session.lastTouchedAtMs = System.currentTimeMillis()
                            session.loadedNavId = tabNavId
                            session.lastDesktopMode = desktopMode
                            if (restoredState) {
                                val restoredUrl = this.url?.takeUnless { isBlankOrAboutBlank(it) } ?: startUrl
                                val restoredTitle = this.title?.takeUnless { isBlankOrAboutBlank(it) }
                                    ?: session.pageTitle.takeUnless { isBlankOrAboutBlank(it) }
                                    ?: extractDomain(restoredUrl)
                                session.loadedUrl = restoredUrl
                                session.currentDisplayUrl = restoredUrl
                                session.pageTitle = restoredTitle
                                session.progress = 1f
                                session.isLoading = false
                                session.hasPageCommitted = true
                                session.pageError = null
                                session.blockedSecurityTarget = null
                                currentDisplayUrl = restoredUrl
                                pageTitle = restoredTitle
                                pageUrlHolder.set(restoredUrl)
                                pageHostHolder.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                                lastCommittedUrlHolder.set(restoredUrl)
                                progress = 1f
                                isLoading = false
                                hasPageCommitted = true
                                pageError = null
                                blockedSecurityTarget = null
                                visibility = View.VISIBLE
                                currentCommittedTabId.set(tabKeyForClient)
                                runCatching { onResume() }
                                post {
                                    if (!session.isDestroyed && !isWebViewDestroyed) {
                                        dispatchNavigationUpdate(tabKeyForClient, restoredUrl, restoredTitle, canGoBack(), canGoForward(), false)
                                    }
                                }
                            } else if (!isBlankOrAboutBlank(startUrl)) {
                                navigateWebViewSafely(startUrl, this, session)
                            }
                        }
                        activeSession = session
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    val shouldHideWebView = pageError != null || blockedSecurityTarget != null
                    val desiredVisibility = if (shouldHideWebView) View.INVISIBLE else View.VISIBLE
                    if (webView.visibility != desiredVisibility) {
                        webView.visibility = desiredVisibility
                    }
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
                            webView.settings.javaScriptCanOpenWindowsAutomatically = true
                        }
                    }
                }
            )
            }
            }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = overlayTopPaddingDp, bottom = bottomOverlayDp)
            ) {
            if (pullRefreshOffsetPx > 12f || isPullRefreshing) {
                BrowserPullRefreshIndicator(
                    pullRefreshOffsetPx = pullRefreshOffsetPx,
                    isPullRefreshing = isPullRefreshing,
                    readyThresholdPx = (88f * density.density).coerceAtLeast(132f),
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }

            blockedSecurityTarget?.let { (unsafeUrl, decision) ->
                BrowserSecurityBlockedOverlay(
                    unsafeUrl = unsafeUrl,
                    decision = decision,
                    onCloseTab = {
                        blockedSecurityTarget = null
                        activeSession?.blockedSecurityTarget = null
                        runCatching {
                            webViewInstance?.stopLoading()
                        }
                        onCloseTab()
                    },
                    onProceedAnyway = {
                        ContentBlockerEngine.allowUnsafeHostForSession(unsafeUrl)
                        ContentBlockerEngine.allowUnsafeHostForSession(decision.matchedHost)
                        ContentBlockerEngine.allowPopupNavigationOnce(unsafeUrl)
                        ContentBlockerEngine.allowPopupHostTemporarily(unsafeUrl)
                        blockedSecurityTarget = null
                        activeSession?.blockedSecurityTarget = null
                        navigateWebViewSafely(unsafeUrl, webViewInstance)
                    }
                )
            }

            pageError?.let { errMsg ->
                BrowserPageErrorOverlay(
                    errMsg = errMsg,
                    onRetry = {
                        pageError = null
                        activeSession?.pageError = null
                        hasPageCommitted = false
                        isLoading = true
                        progress = 0f
                        val wv = webViewInstance
                        if (wv != null && activeSession?.isDestroyed != true) {
                            activeSession?.clearBackForwardPending()
                            wv.settings.cacheMode = if (isIncognitoMode) {
                                WebSettings.LOAD_NO_CACHE
                            } else {
                                WebSettings.LOAD_DEFAULT
                            }
                            wv.visibility = View.VISIBLE
                            runCatching {
                                if (wv.url.isNullOrBlank() && currentDisplayUrl.isNotBlank()) {
                                    navigateWebViewSafely(currentDisplayUrl, wv)
                                } else {
                                    wv.reload()
                                }
                            }.onFailure {
                                pool.remove(effectiveTabKey)
                                webViewInstance = null
                                activeSession = null
                                webViewRecreateKey++
                            }
                        } else {
                            pool.remove(effectiveTabKey)
                            webViewRecreateKey++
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

            val hasAutofillBar = !isIncognitoMode &&
                !autofillBarDismissed &&
                autofillSuggestions.isNotEmpty() &&
                !effectiveFullscreen &&
                pageError == null &&
                blockedSecurityTarget == null
            val popupPillBottomPadding = if (hasAutofillBar) 68.dp else 4.dp
            if (!effectiveFullscreen && pageError == null && blockedSecurityTarget == null) {
                BlockedPopupPill(
                    notice = blockedPopupNotice,
                    onOpen = { notice ->
                        blockedPopupNotice = null
                        val target = notice.targetUrl?.trim().orEmpty()
                        if (target.isNotEmpty()) {
                            ContentBlockerEngine.allowPopupNavigationOnce(target)
                            ContentBlockerEngine.allowPopupHostTemporarily(notice.domain)
                            if (notice.openInNewTab) {
                                latestOnOpenUrlInNewTab(target, isIncognitoMode)
                            } else {
                                webViewInstance?.loadUrl(target)
                            }
                        } else {
                            ContentBlockerEngine.allowPopupHostTemporarily(notice.domain)
                            AppNotificationBus.show("Popups allowed briefly for ${notice.domain}")
                        }
                    },
                    onDismiss = { blockedPopupNotice = null },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = popupPillBottomPadding)
                        .zIndex(8f)
                )
            }

            if (!effectiveFullscreen && pageError == null && blockedSecurityTarget == null) {
                FloatingZoomPill(
                    visible = showZoomBar,
                    zoomPercent = effectiveWebZoomPercent,
                    onZoomChange = onWebZoomChange,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = popupPillBottomPadding + 8.dp)
                        .zIndex(9f)
                        .onGloballyPositioned { coords ->
                            zoomPillBoundsInWindow = if (showZoomBar) coords.boundsInWindow() else null
                        }
                )
            }

            if (isZapperActive && !effectiveFullscreen && pageError == null && blockedSecurityTarget == null) {
                val zapperHost = SiteSettingsStore.normalizeHost(currentDisplayUrl)
                    .ifBlank { extractDomain(currentDisplayUrl) }
                ElementZapperControlBar(
                    host = zapperHost,
                    selectedSelector = zapperSelectedSelector,
                    selectedLabel = zapperSelectedLabel,
                    canExpandParent = zapperCanExpandParent,
                    hiddenCount = activeSiteRule?.hiddenSelectors?.size ?: 0,
                    onWidenSelection = {
                        runCatching {
                            webViewInstance?.evaluateJavascript(ElementZapper.buildSelectParentZapperJs(), null)
                        }
                    },
                    onHideSelected = {
                        val selector = zapperSelectedSelector?.let { ElementZapper.sanitizeSelector(it) }
                        if (!selector.isNullOrBlank() && zapperHost.isNotBlank()) {
                            latestOnUpdateSiteRule(zapperHost) { rule ->
                                val updated = (rule.hiddenSelectors.filterNot { it == selector } + selector).takeLast(64)
                                rule.copy(hiddenSelectors = updated)
                            }
                            zapperSelectedSelector = null
                            zapperSelectedLabel = null
                            zapperCanExpandParent = false
                            AppNotificationBus.show("Element hidden on $zapperHost")
                        }
                    },
                    onUndoLastHide = {
                        if (zapperHost.isNotBlank()) {
                            latestOnUpdateSiteRule(zapperHost) { rule ->
                                if (rule.hiddenSelectors.isEmpty()) rule
                                else rule.copy(hiddenSelectors = rule.hiddenSelectors.dropLast(1))
                            }
                            AppNotificationBus.show("Restored last hidden element")
                        }
                    },
                    onClearAllHidden = {
                        if (zapperHost.isNotBlank()) {
                            latestOnUpdateSiteRule(zapperHost) { rule ->
                                rule.copy(hiddenSelectors = emptyList())
                            }
                            AppNotificationBus.show("Cleared hidden elements for $zapperHost")
                        }
                    },
                    onDone = { stopZapperMode() },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = popupPillBottomPadding)
                        .zIndex(12f)
                )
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

            BrowserExitFullscreenButton(
                visible = effectiveFullscreen && !isInPipMode,
                isVideoFullscreenActive = isVideoFullscreenActive,
                onClick = {
                    if (isVideoFullscreenActive) {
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
                    if (isFullscreen) {
                        latestOnExitFullscreen()
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .zIndex(45f)
            )

            val visibleBrowserSuggestions = if (
                isEditingUrl &&
                searchSuggestionsEnabled &&
                editedUrlText.isNotBlank() &&
                editedUrlText != currentDisplayUrl
            ) {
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
                        onRecordRecentSearch(target)
                        val resolved = SystemWebViewEngine.formatAddressOrSearch(
                            input = target,
                            engineName = defaultSearchEngine,
                            httpsOnly = latestHttpsOnly,
                            customEngines = customSearchEngines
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
    }

    if (showProtectionDialog) {
        val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
        val shieldHost = SiteSettingsStore.normalizeHost(currentDisplayUrl)
            .ifBlank { extractDomain(currentDisplayUrl) }
        PerSiteShieldSheet(
            currentUrl = currentDisplayUrl,
            host = shieldHost,
            isHttps = currentDisplayUrl.startsWith("https://", ignoreCase = true),
            isIncognito = isIncognitoMode,
            siteRule = activeSiteRule,
            globalAdBlockEnabled = adBlockEnabled,
            globalJavaScriptEnabled = javaScriptEnabled,
            globalDesktopMode = desktopMode,
            globalZoomPercent = webZoomPercent,
            adsBlockedCount = adsBlockedCount,
            dnsBlockedCount = dnsBlockedCount,
            blockerAdsCount = blockerState.blockedAdsCount,
            blockerTrackersCount = blockerState.blockedTrackersCount,
            blockerMalwareCount = blockerState.blockedMalwareCount,
            dnsProvider = dnsProvider,
            customDnsServers = customDnsServers,
            activeCustomDns = activeCustomDns,
            lastResolvedHost = lastResolvedHost,
            lastResolvedIp = lastResolvedIp,
            lastDnsLatencyMs = lastDnsLatencyMs,
            onToggleGlobalAdBlock = onToggleAdBlock,
            onUpdateSiteRule = { transform ->
                if (shieldHost.isNotBlank()) {
                    onUpdateSiteRule(shieldHost, transform)
                }
            },
            onResetSiteRule = {
                if (shieldHost.isNotBlank()) {
                    onResetSiteRule(shieldHost)
                    webViewInstance?.reload()
                }
            },
            onClearSiteData = {
                runCatching {
                    val uri = Uri.parse(currentDisplayUrl)
                    val origin = "${uri.scheme ?: "https"}://${uri.host ?: shieldHost}"
                    WebStorage.getInstance().deleteOrigin(origin)
                    GeolocationPermissions.getInstance().clear(origin)
                    val cm = CookieManager.getInstance()
                    val existing = cm.getCookie(currentDisplayUrl).orEmpty()
                    existing.split(';').forEach { pair ->
                        val cookieName = pair.substringBefore('=').trim()
                        if (cookieName.isNotEmpty()) {
                            cm.setCookie(origin, "$cookieName=; Max-Age=0; path=/")
                        }
                    }
                    cm.flush()
                }
                AppNotificationBus.show("Cleared site data for $shieldHost")
                showProtectionDialog = false
                webViewInstance?.reload()
            },
            onDnsProviderChange = {
                onDnsProviderChange(it)
                webViewInstance?.reload()
            },
            onSelectCustomDns = {
                onSelectCustomDns(it)
                webViewInstance?.reload()
            },
            onOpenPrivacyDashboard = {
                showProtectionDialog = false
                onOpenPrivacyDashboard()
            },
            onDismiss = { showProtectionDialog = false },
            onOpenElementZapper = {
                startZapperMode()
            }
        )
    }

    if (showPageMediaSheet) {
        val mediaHost = SiteSettingsStore.normalizeHost(currentDisplayUrl)
            .ifBlank { PageMediaSniffer.normalizeSiteDomain(currentDisplayUrl).orEmpty() }
            .ifBlank { extractDomain(currentDisplayUrl) }
        val currentIsBlacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
        val currentIsWishlisted = isMediaGrabberWishlisted(currentDisplayUrl)
        PageMediaSheet(
            host = mediaHost,
            items = if (currentIsBlacklisted) emptyList() else pageMediaSheetItems,
            isWishlisted = currentIsWishlisted,
            isBlacklisted = currentIsBlacklisted,
            onToggleWishlist = if (mediaHost.isNotBlank()) {
                {
                    if (currentIsWishlisted) {
                        onRemoveMediaGrabberWishlistSite(mediaHost)
                    } else {
                        onAddMediaGrabberWishlistSite(mediaHost)
                        runDomMediaScanForSession(
                            wv = webViewInstance,
                            tabKeySnapshot = effectiveTabKey,
                            pageTitleSnapshot = pageTitle,
                            targetUrlSnapshot = currentDisplayUrl,
                            notifyIfWishlistFound = false
                        )
                    }
                }
            } else null,
            onToggleBlacklist = if (mediaHost.isNotBlank()) {
                {
                    if (currentIsBlacklisted) {
                        onRemoveMediaGrabberBlacklistSite(mediaHost)
                        refreshDomMediaScan()
                    } else {
                        onAddMediaGrabberBlacklistSite(mediaHost)
                        sniffedMediaByTab.remove(effectiveTabKey)
                        pageMediaSheetItems = emptyList()
                    }
                }
            } else null,
            onRescan = {
                if (isMediaGrabberBlacklisted(currentDisplayUrl)) {
                    sniffedMediaByTab.remove(effectiveTabKey)
                    pageMediaSheetItems = emptyList()
                } else {
                    pageMediaSheetItems = sniffedMediaByTab[effectiveTabKey].orEmpty()
                    refreshDomMediaScan()
                }
            },
            onDownloadItem = { item ->
                triggerDownloadForMediaUrl(item.url, item.mimeHint)
                showPageMediaSheet = false
            },
            onCopyUrl = { item ->
                clipboardManager.setText(AnnotatedString(item.url))
                AppNotificationBus.show("Media URL copied")
            },
            onOpenInNewTab = { item ->
                latestOnOpenUrlInNewTab(item.url, isIncognitoMode)
            },
            wishlistSites = mediaGrabberWishlist,
            blacklistSites = mediaGrabberBlacklist,
            onAddWishlistSite = { site ->
                onAddMediaGrabberWishlistSite(site).also { res ->
                    if (res.isSuccess && mediaHost.isNotBlank() && res.getOrNull() == mediaHost) {
                        runDomMediaScanForSession(
                            wv = webViewInstance,
                            tabKeySnapshot = effectiveTabKey,
                            pageTitleSnapshot = pageTitle,
                            targetUrlSnapshot = currentDisplayUrl,
                            notifyIfWishlistFound = false
                        )
                    }
                }
            },
            onRemoveWishlistSite = onRemoveMediaGrabberWishlistSite,
            onClearWishlist = onClearMediaGrabberWishlist,
            onAddBlacklistSite = { site ->
                onAddMediaGrabberBlacklistSite(site).also { res ->
                    if (res.isSuccess && mediaHost.isNotBlank() && res.getOrNull() == mediaHost) {
                        sniffedMediaByTab.remove(effectiveTabKey)
                        pageMediaSheetItems = emptyList()
                    }
                }
            },
            onRemoveBlacklistSite = { domain ->
                onRemoveMediaGrabberBlacklistSite(domain)
                if (mediaHost.isNotBlank() && domain == mediaHost) {
                    refreshDomMediaScan()
                }
            },
            onClearBlacklist = onClearMediaGrabberBlacklist,
            onOpenSiteInNewTab = { urlToOpen ->
                latestOnOpenUrlInNewTab(urlToOpen, isIncognitoMode)
            },
            onDismiss = { showPageMediaSheet = false }
        )
    }

    deniedRuntimePermissionKind?.let { deniedKind ->
        val deniedTitle = when (deniedKind) {
            WebPermissionKind.CAMERA -> "Camera Permission Required"
            WebPermissionKind.MICROPHONE -> "Microphone Permission Required"
            WebPermissionKind.CAMERA_AND_MICROPHONE -> "Camera & Mic Permissions Required"
            WebPermissionKind.LOCATION -> "Location Permission Required"
        }
        AlertDialog(
            onDismissRequest = { deniedRuntimePermissionKind = null },
            containerColor = appTheme.surface,
            title = {
                Text(
                    text = deniedTitle,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Android blocked access for this website. You can allow the permission in Browson App Settings.",
                    fontSize = 13.sp,
                    color = appTheme.onSurfaceVariant
                )
            },
            confirmButton = {
                BouncyButton(
                    onClick = {
                        deniedRuntimePermissionKind = null
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    modifier = Modifier.testTag("runtime_permission_open_settings_btn")
                ) {
                    Text("App Settings")
                }
            },
            dismissButton = {
                BouncyTextButton(onClick = { deniedRuntimePermissionKind = null }) {
                    Text("Dismiss")
                }
            }
        )
    }

    pendingPermissionPrompt?.let { prompt ->
        WebPermissionPromptDialog(
            host = prompt.host,
            kind = prompt.kind,
            onAllowAlwaysForSite = {
                pendingPermissionPrompt = null
                fulfillWebPermissionPrompt(prompt, persistAllow = !isIncognitoMode)
            },
            onAllowOnce = {
                pendingPermissionPrompt = null
                fulfillWebPermissionPrompt(prompt, persistAllow = false)
            },
            onDeny = {
                pendingPermissionPrompt = null
                if (!isIncognitoMode) {
                    latestOnUpdateSiteRule(prompt.host) { rule ->
                        when (prompt.kind) {
                            WebPermissionKind.CAMERA -> rule.copy(cameraAllowed = false)
                            WebPermissionKind.MICROPHONE -> rule.copy(micAllowed = false)
                            WebPermissionKind.CAMERA_AND_MICROPHONE -> rule.copy(cameraAllowed = false, micAllowed = false)
                            WebPermissionKind.LOCATION -> rule.copy(locationAllowed = false)
                        }
                    }
                }
                prompt.permissionRequest?.let { runCatching { it.deny() } }
                prompt.geoCallback?.invoke(prompt.origin, false, false)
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
                AppNotificationBus.show("$label copied")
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
                        AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
                    }
                } else {
                    val enqueueHandler = latestOnEnqueueDownload
                    val guessedName = URLUtil.guessFileName(cleanUrl, null, suggestedMime)
                    if (enqueueHandler != null) {
                        enqueueHandler(cleanUrl, ua, null, suggestedMime, -1L)
                    } else {
                        val ext = guessedName.substringAfterLast('.', "bin").lowercase()
                        latestOnDownloadStarted(guessedName, cleanUrl, 0L, ext)
                        AppNotificationBus.show("Downloading $guessedName", sizeScale = 1.3f)
                    }
                }
            }
        )
    }

    pendingExternalAppPrompt?.let { (appName, externalIntent) ->
        BrowserExternalAppConfirmDialog(
            appName = appName,
            onConfirm = {
                pendingExternalAppPrompt = null
                runCatching { context.startActivity(externalIntent) }.onFailure {
                    AppNotificationBus.show("Unable to open $appName", isError = true)
                }
            },
            onDismiss = { pendingExternalAppPrompt = null }
        )
    }
}

@Composable
private fun BrowserLoadingProgressBar(
    progressProvider: () -> Float,
    topOffsetPxProvider: () -> Int,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "google_glowbar")
    val shimmerShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "google_glowbar_shift"
    )
    val glowColors = remember {
        listOf(
            Color(0xFF4285F4), // Google Blue
            Color(0xFFEA4335), // Google Red
            Color(0xFFFBBC05), // Google Yellow
            Color(0xFF34A853), // Google Green
            Color(0xFF4285F4)  // Loop back to Blue
        )
    }
    Canvas(
        modifier = modifier
            .offset { IntOffset(0, topOffsetPxProvider()) }
            .testTag("browser_loading_progress_bar")
    ) {
        val currentProgress = progressProvider()
        if (currentProgress < 1f) {
            val filledWidth = size.width * currentProgress.coerceIn(0.04f, 1f)
            val spanWidth = (size.width * 0.9f).coerceAtLeast(120f)
            val startX = (shimmerShift * spanWidth) - spanWidth
            val brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                colors = glowColors,
                startX = startX,
                endX = startX + spanWidth,
                tileMode = androidx.compose.ui.graphics.TileMode.Repeated
            )
            drawRect(
                brush = brush,
                size = androidx.compose.ui.geometry.Size(filledWidth, size.height)
            )
        }
    }
}
