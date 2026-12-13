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
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.R
import com.example.blocker.BlockDecision
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.FilterListParser
import com.example.blocker.YouTubeAdBlocker
import com.example.data.CustomSearchEngine
import com.example.data.ReaderAppearanceSettings
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.dns.CustomDnsServer
import com.example.downloads.BrowserDownloadManager
import com.example.model.ExternalAppLinkMode
import com.example.model.SavedLoginEntry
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
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.components.ReaderModeBar
import com.example.ui.components.ReaderModeJsBuilder
import com.example.ui.components.RecentSearchesDropdown
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.WebPermissionKind
import com.example.ui.components.WebPermissionPromptDialog
import com.example.ui.components.WebpageLongPressSheet
import com.example.ui.components.bouncyClickable
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SmartCacheManager
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import com.example.webview.TabWebViewSession
import com.example.webview.WebLoginScripts
import com.example.webview.WebLongPressTarget
import com.example.webview.WebViewRuntimeConfig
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
    readerSettings: ReaderAppearanceSettings = ReaderAppearanceSettings(),
    onReaderSettingsChange: (ReaderAppearanceSettings) -> Unit = {},
    onCloseReaderMode: () -> Unit = {},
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
    onExitFullscreen: () -> Unit = {}
) {
    val context = LocalContext.current
    val smartCacheIoScope = rememberCoroutineScope()
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()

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
    val latestPopupBlock by rememberUpdatedState(blockerState.popupBlockerEnabled)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestCustomDns by rememberUpdatedState(activeCustomDns)
    val latestHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val latestSafeBrowsingEnabled by rememberUpdatedState(safeBrowsingEnabled)
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestReaderMode by rememberUpdatedState(readerModeActive)
    val latestReaderSettings by rememberUpdatedState(readerSettings)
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

    val ownedPool = remember { if (tabWebViewPool == null) TabWebViewPool() else null }
    val pool = tabWebViewPool ?: ownedPool!!
    val effectiveTabKey = activeTabId.ifBlank { "default-single-tab" }
    var activeSession by remember { mutableStateOf<TabWebViewSession?>(null) }
    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var webViewRecreateKey by remember { mutableIntStateOf(0) }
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
    var wasReaderApplied by remember { mutableStateOf(false) }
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
            prompt.permissionRequest?.let { req ->
                val allOk = grants.values.all { it }
                if (allOk) {
                    runCatching { req.grant(req.resources) }
                } else {
                    runCatching { req.deny() }
                }
            }
            prompt.geoCallback?.let { cb ->
                val locGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                cb.invoke(prompt.origin, locGranted, false)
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

    val webViewBgArgb = if (appTheme.isDark || appTheme.isAmoled || forceDarkWeb) {
        appTheme.background.toArgb()
    } else {
        android.graphics.Color.WHITE
    }

    val isLocalOfflineArchive = currentDisplayUrl.startsWith("file://", ignoreCase = true) &&
        currentDisplayUrl.contains("/offline_pages/")

    val runtimeConfig = WebViewRuntimeConfig(
        isDesktopSite = effectiveDesktopMode,
        isDarkWeb = forceDarkWeb,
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
    val shouldBlockPopups = effectiveAdBlockEnabled || blockerState.popupBlockerEnabled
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

    LaunchedEffect(capturePreviewSignal) {
        if (!capturePreviewSignal) return@LaunchedEffect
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
        if (target.isNotBlank() && session.loadedNavId != tabNavId) {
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

    LaunchedEffect(readerModeActive, readerSettings) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true }
        if (readerModeActive) {
            wasReaderApplied = true
            runCatching { wv?.evaluateJavascript(ReaderModeJsBuilder.buildApplyReaderJs(readerSettings), null) }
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
                val wv = webViewInstance
                val s = activeSession?.takeIf { !it.isDestroyed }
                if (wv != null) {
                    prepareSmartBackForward(wv, s, -1)
                    wv.goBack()
                }
            }
            else -> onBackAtWebStart()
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
    val topBarVisibility by animateFloatAsState(
        targetValue = if (showTopAddressBar) 1f else 0f,
        animationSpec = appTheme.motionSpec(baseMs = 240, dampingRatio = 0.72f, baseStiffness = 420f),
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
                                onRecordRecentSearch(target)
                                val resolved = SystemWebViewEngine.formatAddressOrSearch(
                                    input = target,
                                    engineName = defaultSearchEngine,
                                    httpsOnly = latestHttpsOnly,
                                    customEngines = customSearchEngines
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
                                ),
                                decorationBox = { innerTextField ->
                                    if (editedUrlText.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.search_hint),
                                            color = barSecondaryContentColor,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            )
                            if (editedUrlText.isNotEmpty()) {
                                BouncyIconButton(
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
                                BouncyIconButton(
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

                        if (!isEditingUrl) {
                            BouncyIconButton(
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
                        }

                    Box {
                        BouncyIconButton(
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
                            BouncyDropdownMenuItem(
                                text = { Text("Share", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = "Share", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    SystemWebViewEngine.sharePageUrl(context, pageTitle, currentDisplayUrl)
                                },
                                modifier = Modifier.testTag("menu_option_share")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Add to Bookmark", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = "Bookmark", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onAddToBookmarks(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                    AppNotificationBus.show("Added to Bookmarks")
                                },
                                modifier = Modifier.testTag("menu_option_add_bookmark")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = "Speed Dial", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    onAddToSpeedDial(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                    AppNotificationBus.show("Added to Speed Dial")
                                },
                                modifier = Modifier.testTag("menu_option_add_speed_dial")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Find in Page", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.FindInPage, contentDescription = "Find", tint = Color(0xFF2563EB), modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; showFindInPage = true },
                                modifier = Modifier.testTag("menu_option_find_in_page")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Page Zoom", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.ZoomIn, contentDescription = "Webpage Zoom", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; showZoomBar = !showZoomBar },
                                modifier = Modifier.testTag("menu_option_zoom")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Save Page Offline", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Download, contentDescription = "Save Page Offline", tint = Color(0xFF0D9488), modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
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
                                modifier = Modifier.testTag("menu_option_save_offline")
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Copy Link", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    clipboardManager.setText(AnnotatedString(currentDisplayUrl))
                                    AppNotificationBus.show("URL copied to clipboard")
                                },
                                modifier = Modifier.testTag("menu_option_copy_link")
                            )
                        }
                    }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = barBorder)

        val clipPasteTarget = clipboardPasteUrl
        if (isEditingUrl && !clipPasteTarget.isNullOrBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(barBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("browser_paste_and_go_bar")
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = appTheme.searchBarBg,
                    border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .bouncyClickable(pressedScale = 0.96f) {
                            keyboardController?.hide()
                            isEditingUrl = false
                            onClearSuggestions()
                            onRecordRecentSearch(clipPasteTarget)
                            val resolved = SystemWebViewEngine.formatAddressOrSearch(
                                input = clipPasteTarget,
                                engineName = defaultSearchEngine,
                                httpsOnly = latestHttpsOnly,
                                customEngines = customSearchEngines
                            )
                            navigateWebViewSafely(resolved, webViewInstance)
                        }
                        .testTag("browser_paste_and_go_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentPaste,
                            contentDescription = "Paste and Go",
                            tint = barAccentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Paste & Go",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = barAccentColor
                        )
                        Text(
                            text = clipPasteTarget,
                            fontSize = 12.sp,
                            color = barSecondaryContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        BouncyIconButton(
                            onClick = {
                                editedUrlText = clipPasteTarget
                                onSuggestionQueryChange(clipPasteTarget)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("browser_paste_insert_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NorthWest,
                                contentDescription = stringResource(R.string.action_paste_into_address_bar),
                                tint = barSecondaryContentColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = barBorder)
        }

        AnimatedVisibility(
            visible = showFindInPage,
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120)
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
                    BouncyIconButton(onClick = { webViewInstance?.findNext(false) }, modifier = Modifier.size(36.dp)) {
                        Text("▲", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(onClick = { webViewInstance?.findNext(true) }, modifier = Modifier.size(36.dp)) {
                        Text("▼", fontSize = 12.sp, color = barPrimaryContentColor)
                    }
                    BouncyIconButton(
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
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120)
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
                        value = ((webZoomPercent / 5f).roundToInt() * 5).coerceIn(70, 150).toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(70, 150)
                            onWebZoomChange(snapped)
                        },
                        valueRange = 70f..150f,
                        steps = 15,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_zoom_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = barAccentColor,
                            activeTrackColor = barAccentColor,
                            inactiveTrackColor = barAccentColor.copy(alpha = 0.25f),
                            activeTickColor = Color.White.copy(alpha = 0.85f),
                            inactiveTickColor = barAccentColor.copy(alpha = 0.6f)
                        )
                    )
                    BouncyIconButton(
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
                    BouncyIconButton(
                        onClick = {
                            showZoomBar = false
                            onOpenZoomSettings()
                        },
                        modifier = Modifier.size(48.dp).testTag("browser_zoom_settings_btn")
                    ) {
                        Icon(Icons.Filled.Tune, contentDescription = "Zoom Settings", tint = barSecondaryContentColor, modifier = Modifier.size(18.dp))
                    }
                    BouncyIconButton(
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

            if (!effectiveFullscreen && isLoading && progress < 1f) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.TopCenter)
                        .offset { IntOffset(0, webViewTopOffsetPx) }
                        .zIndex(5f)
                        .testTag("browser_loading_progress_bar")
                ) {
                    val filledWidth = size.width * progress.coerceIn(0.04f, 1f)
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

                        var accumulatedScrollDy = 0
                        var lastBarToggleTimeMs = 0L
                        var lastLayoutResizeTimeMs = 0L
                        var lastTouchCssX = 0f
                        var lastTouchCssY = 0f
                        var pullStartY = 0f
                        var isPullTracking = false
                        val hideThresholdPx = (48f * resources.displayMetrics.density).toInt().coerceAtLeast(72)
                        val showThresholdPx = (36f * resources.displayMetrics.density).toInt().coerceAtLeast(56)
                        val topSnapThresholdPx = (16f * resources.displayMetrics.density).toInt().coerceAtLeast(24)
                        val minScrollYToHidePx = (64f * resources.displayMetrics.density).toInt().coerceAtLeast(96)
                        val pullTriggerPx = (88f * resources.displayMetrics.density).coerceAtLeast(132f)

                        addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                            if (bottom - top != oldBottom - oldTop) {
                                lastLayoutResizeTimeMs = android.os.SystemClock.uptimeMillis()
                            }
                        }

                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    val d = v.resources.displayMetrics.density.coerceAtLeast(1f)
                                    lastTouchCssX = event.x / d
                                    lastTouchCssY = event.y / d
                                    if (latestPullToRefreshEnabled && v.scrollY <= 4 &&
                                        !latestIsVideoFullscreen && !latestIsEditingUrl
                                    ) {
                                        pullStartY = event.y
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
                                    if (isPullTracking) {
                                        if (v.scrollY > 4 || !latestPullToRefreshEnabled) {
                                            isPullTracking = false
                                            pullRefreshOffsetPx = 0f
                                        } else {
                                            val dy = event.y - pullStartY
                                            pullRefreshOffsetPx = if (dy > 18f) {
                                                ((dy - 18f) * 0.45f).coerceIn(0f, pullTriggerPx * 1.4f)
                                            } else {
                                                0f
                                            }
                                        }
                                    }
                                }
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                                    if (isPullTracking && pullRefreshOffsetPx >= pullTriggerPx &&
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
                                                    onNavigationUpdate(reqUrl, null, view.canGoBack(), view.canGoForward(), false)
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

                                val inferredType = ContentBlockerEngine.inferResourceType(reqUrl, request.requestHeaders)
                                val blockAdsHere = SiteSettingsStore.getRule(effectivePageUrl)?.adBlockEnabled ?: latestAdBlock

                                if (blockAdsHere) {
                                    ContentBlockerEngine.shouldInterceptWebResource(request, effectivePageUrl, inferredType)?.let { blocked ->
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
                                        return WebViewAdBlocker.blockedResponse(reqUrl, inferredType)
                                    }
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
                                        } else if (provider == DnsProvider.QUAD9 || customDns != null) {
                                            val brief = WebViewDnsResolver.resolveHostWithBriefWait(host, provider, customDns, timeoutMs = 100L)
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
                                                    return WebViewAdBlocker.blockedResponse(reqUrl, inferredType)
                                                }
                                            }
                                        } else {
                                            WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                                        }
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            private fun extractAndApplySiteThemeColor(wv: WebView?, targetUrl: String?) {
                                if (wv == null || session.isDestroyed || isWebViewDestroyed) {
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

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (url != null && (url.startsWith("chrome-error://", ignoreCase = true) ||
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
                                if (startedHost != null && startedHost != previousHost) {
                                    extractedDomSiteColorArgb = null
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
                                if (url != null && (url.startsWith("chrome-error://", ignoreCase = true) ||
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
                                    if (inYouTube) {
                                        YouTubeAdBlocker.buildYouTubeAdBlockJs(targetUrl)?.let { ytAdJs ->
                                            view?.evaluateJavascript(ytAdJs, null)
                                        }
                                    } else {
                                        val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: latestAdBlock
                                        if (blockAdsHere && !SystemWebViewEngine.isPureBenchmarkHost(targetUrl)) {
                                            view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                                        }
                                        if (blockAdsHere) {
                                            ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                                view?.evaluateJavascript(cosmeticJs, null)
                                            }
                                        }
                                    }
                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                        view?.evaluateJavascript(ytJs, null)
                                    }
                                    view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    view?.evaluateJavascript(VIDEO_PLAYBACK_OBSERVER_JS, null)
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
                                    if (!isIncognitoMode && latestSmartCacheEnabled && view != null) {
                                        val (historyUrls, currentIdx) = SmartCacheManager.extractHistoryUrlsAndIndex(view)
                                        if (historyUrls.isNotEmpty() && currentIdx in historyUrls.indices) {
                                            val window = SmartCacheManager.computeSmartWindow(historyUrls, currentIdx)
                                            smartCacheIoScope.launch(Dispatchers.IO) {
                                                SmartCacheManager.pruneTabWindow(ctx, tabKeyForClient, window)
                                            }
                                            if (!session.isLoading && SmartCacheManager.normalizeCacheUrlKey(targetUrl) != null) {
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
                                if (url != null && (url.startsWith("chrome-error://", ignoreCase = true) ||
                                        url.contains("chromewebdata", ignoreCase = true))
                                ) {
                                    return
                                }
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
                                        val blockAdsHere = SiteSettingsStore.getRule(targetUrl)?.adBlockEnabled ?: latestAdBlock
                                        if (blockAdsHere && !isPureBenchmark) {
                                            view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                                        }
                                        if (blockAdsHere) {
                                            ContentBlockerEngine.buildCosmeticFilterJs(targetUrl)?.let { cosmeticJs ->
                                                view?.evaluateJavascript(cosmeticJs, null)
                                            }
                                        }
                                    }
                                    SystemWebViewEngine.buildYouTubeLayoutFixJs(targetUrl)?.let { ytJs ->
                                        view?.evaluateJavascript(ytJs, null)
                                    }
                                    view?.evaluateJavascript(SystemWebViewEngine.buildFullscreenObserverJs(), null)
                                    view?.evaluateJavascript(VIDEO_PLAYBACK_OBSERVER_JS, null)
                                    if (latestForceDark && !SystemWebViewEngine.supportsNativeForceDark()) {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildForceDarkFallbackJs(true), null)
                                    } else {
                                        view?.evaluateJavascript(SystemWebViewEngine.buildForceDarkFallbackJs(false), null)
                                    }
                                    if (latestReaderMode) {
                                        view?.evaluateJavascript(ReaderModeJsBuilder.buildApplyReaderJs(latestReaderSettings), null)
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
                                        if (cacheUrlKey != null) {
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
                                val explicitlyAllowed = (!wantsCam || camSaved == true) && (!wantsMic || micSaved == true)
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
                                    when (saved) {
                                        false -> callback.invoke(origin, false, false)
                                        true -> fulfillWebPermissionPrompt(prompt, persistAllow = false)
                                        null -> pendingPermissionPrompt = prompt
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

                        val startUrl = if (httpsOnlyMode && url.startsWith("http://", ignoreCase = true)) {
                            "https://" + url.substring(7)
                        } else {
                            url
                        }
                        val alreadyLoaded = session.loadedNavId == tabNavId &&
                            (this.url != null || session.loadedUrl.isNotBlank())
                        if (alreadyLoaded && !session.wasStoppedBeforeCommit) {
                            val restoredUrl = session.currentDisplayUrl.ifBlank { this.url ?: startUrl }
                            val restoredTitle = session.pageTitle.ifBlank { this.title ?: restoredUrl }
                            session.isFrozen = false
                            session.lastTouchedAtMs = System.currentTimeMillis()
                            currentDisplayUrl = restoredUrl
                            pageTitle = restoredTitle
                            pageUrlHolder.set(restoredUrl)
                            pageHostHolder.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                            lastCommittedUrlHolder.set(restoredUrl)
                            progress = session.progress
                            isLoading = session.isLoading
                            hasPageCommitted = session.hasPageCommitted || this.url != null
                            pageError = session.pageError
                            blockedSecurityTarget = session.blockedSecurityTarget
                            visibility = if (session.pageError != null || session.blockedSecurityTarget != null) {
                                View.INVISIBLE
                            } else {
                                View.VISIBLE
                            }
                            wasReaderApplied = session.wasReaderApplied
                            extractedDomSiteColorArgb = session.siteThemeColorArgb
                            currentCommittedTabId.set(tabKeyForClient)
                            runCatching { onResume() }
                            post {
                                onNavigationUpdate(restoredUrl, restoredTitle, canGoBack(), canGoForward(), false)
                            }
                        } else {
                            session.isFrozen = false
                            session.wasStoppedBeforeCommit = false
                            session.lastTouchedAtMs = System.currentTimeMillis()
                            session.loadedNavId = tabNavId
                            session.lastDesktopMode = desktopMode
                            navigateWebViewSafely(startUrl, this, session)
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

            if (pullRefreshOffsetPx > 12f || isPullRefreshing) {
                Surface(
                    shape = CircleShape,
                    color = appTheme.cardBg,
                    shadowElevation = 4.dp,
                    border = BorderStroke(1.dp, appTheme.cardBorder),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                        .testTag("webview_pull_refresh_indicator")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isPullRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = appTheme.primary
                            )
                            Text("Refreshing...", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = appTheme.onSurface)
                        } else {
                            val ready = pullRefreshOffsetPx >= (88f * density.density).coerceAtLeast(132f)
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = "Pull to refresh",
                                tint = if (ready) appTheme.primary else appTheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (ready) "Release to refresh" else "Pull to refresh",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (ready) appTheme.primary else appTheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }


            blockedSecurityTarget?.let { (unsafeUrl, decision) ->
                val warningAccent = Color(0xFFDC2626)
                val blockedHostLabel = decision.matchedHost.ifBlank { extractDomain(unsafeUrl) }
                val warningDescription = when {
                    decision.matchedRule.startsWith("app-security:") -> {
                        com.example.security.AppSecurityGuard.inspectWebsite(unsafeUrl)?.description
                            ?: "$blockedHostLabel was blocked because it may expose your privacy or security."
                    }
                    decision.matchedRule.startsWith("dns:") -> {
                        val providerLabel = decision.matchedRule.removePrefix("dns:")
                        "$blockedHostLabel was blocked by $providerLabel due to privacy, tracking, or security risks."
                    }
                    decision.matchedRule.startsWith("safe-browsing:") -> {
                        "$blockedHostLabel was flagged by Safe Browsing for harmful or privacy-risking activity."
                    }
                    else -> {
                        "$blockedHostLabel was blocked because this website has a privacy or security issue (${decision.matchedRule})."
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appTheme.background.copy(alpha = 0.96f))
                        .zIndex(10f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 380.dp)
                            .testTag("security_blocked_overlay"),
                        shape = RoundedCornerShape(24.dp),
                        color = appTheme.cardBg,
                        tonalElevation = 4.dp,
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.5.dp, warningAccent.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(warningAccent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PrivacyTip,
                                    contentDescription = stringResource(R.string.privacy_warning_title),
                                    tint = warningAccent,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = stringResource(R.string.privacy_warning_title),
                                fontWeight = FontWeight.Bold,
                                fontSize = 19.sp,
                                color = appTheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            if (blockedHostLabel.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = warningAccent.copy(alpha = 0.10f),
                                    border = BorderStroke(1.dp, warningAccent.copy(alpha = 0.28f))
                                ) {
                                    Text(
                                        text = blockedHostLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = warningAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = warningDescription,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = appTheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(22.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                BouncyButton(
                                    onClick = {
                                        blockedSecurityTarget = null
                                        activeSession?.blockedSecurityTarget = null
                                        runCatching {
                                            webViewInstance?.stopLoading()
                                        }
                                        onCloseTab()
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = warningAccent,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("security_close_tab_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.privacy_warning_close),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BouncyOutlinedButton(
                                    onClick = {
                                        ContentBlockerEngine.allowUnsafeHostForSession(unsafeUrl)
                                        ContentBlockerEngine.allowUnsafeHostForSession(decision.matchedHost)
                                        ContentBlockerEngine.allowPopupNavigationOnce(unsafeUrl)
                                        ContentBlockerEngine.allowPopupHostTemporarily(unsafeUrl)
                                        blockedSecurityTarget = null
                                        activeSession?.blockedSecurityTarget = null
                                        navigateWebViewSafely(unsafeUrl, webViewInstance)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.2.dp, appTheme.cardBorder),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("security_proceed_anyway_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.privacy_warning_open_anyway),
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 13.sp,
                                        color = appTheme.onSurface,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            pageError?.let { errMsg ->
                val isOfflineOrUnreachable = errMsg.contains("internet", ignoreCase = true) ||
                    errMsg.contains("reach", ignoreCase = true) ||
                    errMsg.contains("connection", ignoreCase = true)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(appTheme.background)
                        .zIndex(9f)
                        .testTag("page_error_overlay"),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier
                            .padding(24.dp)
                            .widthIn(max = 360.dp),
                        shape = RoundedCornerShape(22.dp),
                        color = appTheme.cardBg,
                        tonalElevation = 2.dp,
                        border = BorderStroke(1.dp, appTheme.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(appTheme.primary.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isOfflineOrUnreachable) Icons.Filled.WifiOff else Icons.Filled.Shield,
                                    contentDescription = "Page could not be loaded",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Page could not be loaded",
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = appTheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = errMsg,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = appTheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(18.dp))
                            BouncyButton(
                                onClick = {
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
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("page_error_retry_btn")
                            ) {
                                Text("Retry", fontWeight = FontWeight.SemiBold)
                            }
                        }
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

            if (readerModeActive &&
                !effectiveFullscreen &&
                pageError == null &&
                blockedSecurityTarget == null
            ) {
                ReaderModeBar(
                    settings = readerSettings,
                    onUpdateSettings = onReaderSettingsChange,
                    onCloseReader = onCloseReaderMode,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (autofillSuggestions.isNotEmpty() && !autofillBarDismissed) 68.dp else 8.dp)
                        .zIndex(7f)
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
            val hasReaderBar = readerModeActive &&
                !effectiveFullscreen &&
                pageError == null &&
                blockedSecurityTarget == null
            val popupPillBottomPadding = when {
                hasAutofillBar && hasReaderBar -> 144.dp
                hasReaderBar -> 86.dp
                hasAutofillBar -> 68.dp
                else -> 4.dp
            }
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

            androidx.compose.animation.AnimatedVisibility(
                visible = effectiveFullscreen && !isInPipMode,
                enter = appTheme.popupEnterTransition(160),
                exit = appTheme.popupExitTransition(120),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 16.dp)
                    .zIndex(45f)
            ) {
                val toggleBg = if (isVideoFullscreenActive) {
                    Color(0xCC111827)
                } else {
                    appTheme.surfaceVariant.copy(alpha = 0.90f)
                }
                val toggleContent = if (isVideoFullscreenActive) {
                    Color.White
                } else {
                    appTheme.onSurface
                }
                val toggleBorder = if (isVideoFullscreenActive) {
                    Color.White.copy(alpha = 0.28f)
                } else {
                    appTheme.cardBorder
                }
                Surface(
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
                    shape = CircleShape,
                    color = toggleBg,
                    contentColor = toggleContent,
                    border = BorderStroke(1.dp, toggleBorder),
                    tonalElevation = 4.dp,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("exit_fullscreen_floating_toggle")
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FullscreenExit,
                            contentDescription = "Exit fullscreen",
                            tint = toggleContent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            }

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
            val showBrowserRecentSearches = isEditingUrl &&
                recentSearches.isNotEmpty() &&
                visibleBrowserSuggestions.isEmpty() &&
                (editedUrlText.isBlank() || editedUrlText == currentDisplayUrl)

            RecentSearchesDropdown(
                visible = showBrowserRecentSearches,
                recentSearches = recentSearches,
                onSearchClick = { query ->
                    keyboardController?.hide()
                    isEditingUrl = false
                    onClearSuggestions()
                    val target = query.trim()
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
                onInsertSearch = { query ->
                    editedUrlText = query
                    onSuggestionQueryChange(query)
                },
                onRemoveSearch = onRemoveRecentSearch,
                onClearAll = onClearRecentSearches,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topHeaderHeightDp + 6.dp, start = 12.dp, end = 12.dp)
                    .zIndex(20f)
            )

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

    if (showProtectionDialog) {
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
            onDismiss = { showProtectionDialog = false }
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
        AlertDialog(
            onDismissRequest = { pendingExternalAppPrompt = null },
            modifier = Modifier.testTag("external_app_confirm_dialog"),
            title = { Text("Open in External App?") },
            text = {
                Text("This link wants to leave Browson and open $appName.")
            },
            confirmButton = {
                BouncyTextButton(
                    modifier = Modifier.testTag("external_app_confirm_open"),
                    onClick = {
                        pendingExternalAppPrompt = null
                        runCatching { context.startActivity(externalIntent) }.onFailure {
                            AppNotificationBus.show("Unable to open $appName", isError = true)
                        }
                    }
                ) {
                    Text("Open App")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    modifier = Modifier.testTag("external_app_confirm_cancel"),
                    onClick = { pendingExternalAppPrompt = null }
                ) {
                    Text("Stay in Browser")
                }
            }
        )
    }
}
