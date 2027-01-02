package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.view.inputmethod.InputMethodManager
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import com.example.ui.theme.rememberThemeAwareColor
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.blocker.BlockDecision
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.ElementZapper
import com.example.blocker.YouTubeAdBlocker
import com.example.data.CustomSearchEngine
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.dns.CustomDnsServer
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadStreamHint
import com.example.model.ExternalAppLinkMode
import com.example.model.SavedLoginEntry
import com.example.model.WebpageThemeOverride
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import com.example.webview.shouldEmitScrollOffset
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.AutofillLoginBar
import com.example.ui.components.BlockedPopupNotice
import com.example.ui.components.BlockedPopupPill
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.ElementZapperControlBar
import com.example.ui.components.FloatingZoomPill
import com.example.ui.components.PageMediaSheet
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.WebPermissionKind
import com.example.ui.components.WebPermissionPromptDialog
import com.example.ui.components.WebpageLongPressSheet
import com.example.ui.components.extractDomain
import com.example.ui.components.extractSslCertificateSummary
import com.example.ui.theme.LocalAppTheme
import com.example.media.BackgroundYouTubeMediaHost
import com.example.webview.BackgroundCapableWebView
import com.example.webview.BlobDownloadHelper
import com.example.webview.OfflinePageItem
import com.example.webview.PageMediaSniffer
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SmartCacheManager
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewHostBridge
import com.example.webview.TabWebViewHostConfig
import com.example.webview.TabWebViewPersistentCallbacks
import com.example.webview.TabWebViewPool
import com.example.webview.TabWebViewSession
import com.example.webview.TabWebViewUiCallbacks
import com.example.webview.WebLoginScripts
import com.example.webview.WebLongPressTarget
import com.example.webview.WebViewRuntimeConfig
import com.example.webview.WebViewSessionBinder
import com.example.webview.WebViewTabStateStore
import com.example.webview.WebpageCssThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val incognitoMultiProfileNoticeShown = java.util.concurrent.atomic.AtomicBoolean(false)

private data class PendingWebPermissionPrompt(
    val host: String,
    val origin: String,
    val kind: WebPermissionKind,
    val permissionRequest: PermissionRequest? = null,
    val geoCallback: GeolocationPermissions.Callback? = null
)

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    url: String,
    navigationTriggerId: Long = 0L,
    webCommand: Pair<Long, String>? = null,
    onWebCommandHandled: () -> Unit = {},
    onWebCommandHandledWithId: ((Long) -> Unit)? = null,
    defaultSearchEngine: String = "Google",
    desktopMode: Boolean = false,
    viewMode: com.example.model.BrowserViewMode =
        if (desktopMode) com.example.model.BrowserViewMode.DESKTOP else com.example.model.BrowserViewMode.MOBILE,
    javaScriptEnabled: Boolean = true,
    blockThirdPartyCookies: Boolean = false,
    adBlockEnabled: Boolean = true,
    dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    customDnsServers: List<CustomDnsServer> = emptyList(),
    activeCustomDns: CustomDnsServer? = null,
    safeBrowsingEnabled: Boolean = true,
    antiTrackingStrictEnabled: Boolean = false,
    dataSavingEnabled: Boolean = false,
    httpsOnlyMode: Boolean = true,
    isIncognitoMode: Boolean = false,
    forceDarkWeb: Boolean = false,
    webpageThemeOverride: WebpageThemeOverride = WebpageThemeOverride.AUTO,
    onWebpageNativeThemeDetected: (tabId: String, isNativeDark: Boolean) -> Unit = { _, _ -> },
    textZoomPercent: Int = 100,
    webZoomPercent: Int = 100,
    pinchToZoomEnabled: Boolean = true,
    textWrapEnabled: Boolean = false,
    mediaGrabberEnabled: Boolean = true,
    pageMediaSniffingEnabled: Boolean = false,
    detectHlsStreamsEnabled: Boolean = true,
    detectAudioMediaEnabled: Boolean = true,
    mediaFilterConfig: com.example.webview.MediaFilterConfig = com.example.webview.MediaFilterConfig(),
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
    clearDataEvent: Pair<Int, ClearDataSelection>? = null,
    hideAddressBarOnScroll: Boolean = false,
    hideToolbarOnScroll: Boolean = false,
    addressBarPosition: com.example.model.AddressBarPosition = com.example.model.AddressBarPosition.TOP,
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
    onEnqueueLocalFileDownload: ((tempFilePath: String, fileName: String, mimeType: String?, sourceUrl: String, fileSizeBytes: Long) -> Unit)? = null,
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
    onInvalidateTabPreview: (tabId: String) -> Unit = {},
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
    targetBottomOverlayHeightPx: Int = bottomOverlayHeightPx,
    parentBottomInsetDp: androidx.compose.ui.unit.Dp = 0.dp,
    bottomToolbarSlidePx: Int = 0,
    bottomToolbarSlidePxProvider: (() -> Int)? = null,
    externalBarVisibility: Float? = null,
    externalBarVisibilityProvider: (() -> Float)? = null,
    externalHideCommitPending: Boolean? = null,
    onHideFrameCommitted: (() -> Unit)? = null,
    onOpenUrlInNewTab: (url: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onOpenUrlInBackgroundTab: ((url: String, isIncognito: Boolean) -> Unit)? = null,
    onOpenPopupTab: ((tabId: String, url: String, isIncognito: Boolean, openerTabId: String) -> Unit)? = null,
    onClosePopupTab: ((tabId: String, openerTabId: String?) -> Unit)? = null,
    onVideoFullscreenChange: (Boolean) -> Unit = {},
    saveLoginDetailsEnabled: Boolean = true,
    keepWebsitesLoggedIn: Boolean = true,
    savedLoginsForSite: (String) -> List<SavedLoginEntry> = { emptyList() },
    onLoginCredentialsSubmitted: (url: String, username: String, password: String) -> Unit = { _, _, _ -> },
    siteThemeColorBarEnabled: Boolean = true,
    onSiteThemeColorChange: (Int?) -> Unit = {},
    onPageBgColorChange: (Int?) -> Unit = {},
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
    onTabNavigationUpdate: ((tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean, recordHistory: Boolean) -> Unit)? = null,
    savedScrollY: Int = 0,
    onTabScrollYChanged: (tabId: String, scrollY: Int) -> Unit = { _, _ -> },
    onEnqueueMediaDownload: ((url: String, userAgent: String, contentDisposition: String?, mimeType: String?, contentLength: Long, refererUrl: String?, thumbnailUrl: String?, streamHint: DownloadStreamHint) -> Unit)? = null,
    backgroundMediaPlaybackEnabled: Boolean = true,
    youtubeBackgroundPlayEnabled: Boolean = true,
    onTabMediaPlaybackChanged: (
        tabId: String,
        playing: Boolean,
        pageUrl: String,
        pageTitle: String,
        isShortsHint: Boolean,
        mediaTitle: String,
        artist: String,
        artworkUrl: String,
        siteIconUrl: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    chromeMorphProgress: Float = 1f
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val popupBlockerEnabled by remember {
        ContentBlockerEngine.state.map { it.popupBlockerEnabled }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = ContentBlockerEngine.state.value.popupBlockerEnabled)

    val ownedPool = remember { if (tabWebViewPool == null) TabWebViewPool() else null }
    val pool = tabWebViewPool ?: ownedPool!!
    val effectiveTabKey = activeTabId.ifBlank { "default-single-tab" }

    val initialSession = remember(effectiveTabKey, tabNavId, pool) {
        pool.peek(effectiveTabKey)?.takeIf {
            it.loadedNavId == tabNavId && !it.wasStoppedBeforeCommit
        }
    }
    val initialUrl = initialSession?.currentDisplayUrl?.takeUnless { WebViewSessionBinder.isBlankOrAboutBlank(it) } ?: url
    val initialTitle = initialSession?.pageTitle?.takeUnless { WebViewSessionBinder.isBlankOrAboutBlank(it) } ?: initialUrl

    var currentDisplayUrl by remember(effectiveTabKey) { mutableStateOf(initialUrl) }
    val activeSiteRule = remember(currentDisplayUrl, siteRulesVersion) {
        SiteSettingsStore.getRule(currentDisplayUrl)
    }
    val effectiveViewMode = when (activeSiteRule?.desktopMode) {
        true -> com.example.model.BrowserViewMode.DESKTOP
        false -> com.example.model.BrowserViewMode.MOBILE
        null -> viewMode
    }
    val effectiveDesktopMode = effectiveViewMode == com.example.model.BrowserViewMode.DESKTOP
    val effectiveJavaScriptEnabled = activeSiteRule?.javaScriptEnabled ?: javaScriptEnabled
    val effectiveWebZoomPercent = activeSiteRule?.zoomPercent ?: webZoomPercent
    val effectiveAdBlockEnabled = activeSiteRule?.adBlockEnabled ?: adBlockEnabled
    val effectiveWebpageThemeOverride = activeSiteRule?.webpageThemeOverride ?: webpageThemeOverride

    val latestAdBlock by rememberUpdatedState(effectiveAdBlockEnabled)
    val latestJavaScriptEnabled by rememberUpdatedState(effectiveJavaScriptEnabled)
    val latestPopupBlock by rememberUpdatedState(popupBlockerEnabled)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestCustomDns by rememberUpdatedState(activeCustomDns)
    val latestHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val latestAntiTrackingStrict by rememberUpdatedState(antiTrackingStrictEnabled)
    val latestDataSavingEnabled by rememberUpdatedState(dataSavingEnabled)
    val latestSafeBrowsingEnabled by rememberUpdatedState(safeBrowsingEnabled)
    val browserIsDark = appTheme.isDark || appTheme.isAmoled
    val effectiveWebIsDark = when (effectiveWebpageThemeOverride) {
        WebpageThemeOverride.FORCE_DARK -> true
        WebpageThemeOverride.FORCE_LIGHT -> false
        WebpageThemeOverride.AUTO -> forceDarkWeb
    }
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestBrowserIsDark by rememberUpdatedState(browserIsDark)
    val latestThemeOverride by rememberUpdatedState(effectiveWebpageThemeOverride)
    val latestOnWebpageNativeThemeDetected by rememberUpdatedState(onWebpageNativeThemeDetected)
    val latestDesktopMode by rememberUpdatedState(effectiveDesktopMode)
    val latestWebZoomPercent by rememberUpdatedState(effectiveWebZoomPercent)
    val latestPinchToZoom by rememberUpdatedState(pinchToZoomEnabled)
    val latestHideAddressBarOnScroll by rememberUpdatedState(hideAddressBarOnScroll)
    val latestHideToolbarOnScroll by rememberUpdatedState(hideToolbarOnScroll)
    val latestBarsVisible by rememberUpdatedState(areBarsVisible)
    val latestOnBarsVisibilityChange by rememberUpdatedState(onBarsVisibilityChange)
    val latestOnVideoPlaybackChanged by rememberUpdatedState(onVideoPlaybackChanged)
    val latestOnTabMediaPlaybackChanged by rememberUpdatedState(onTabMediaPlaybackChanged)
    val latestOnOfflinePageSaved by rememberUpdatedState(onOfflinePageSaved)
    val latestOnOpenOfflinePages by rememberUpdatedState(onOpenOfflinePages)
    val latestOnUpdateSiteRule by rememberUpdatedState(onUpdateSiteRule)
    val latestSmartCacheEnabled by rememberUpdatedState(smartCacheEnabled)
    val latestSiteThemeColorBarEnabled by rememberUpdatedState(siteThemeColorBarEnabled)
    val latestMediaGrabberEnabled by rememberUpdatedState(mediaGrabberEnabled)
    val latestPageMediaSniffingEnabled by rememberUpdatedState(pageMediaSniffingEnabled)
    val latestDetectHlsStreamsEnabled by rememberUpdatedState(detectHlsStreamsEnabled)
    val latestDetectAudioMediaEnabled by rememberUpdatedState(detectAudioMediaEnabled)
    val latestMediaFilterConfig by rememberUpdatedState(mediaFilterConfig)
    val latestMediaGrabberWishlist by rememberUpdatedState(mediaGrabberWishlist)
    val latestMediaGrabberBlacklist by rememberUpdatedState(mediaGrabberBlacklist)
    val latestOnAdBlocked by rememberUpdatedState(onAdBlocked)
    val latestOnDnsBlocked by rememberUpdatedState(onDnsBlocked)
    val latestOnHostResolved by rememberUpdatedState(onHostResolved)
    val latestOnCloseTab by rememberUpdatedState(onCloseTab)

    var activeSession by remember(effectiveTabKey) { mutableStateOf<TabWebViewSession?>(initialSession) }
    var webViewInstance by remember(effectiveTabKey) { mutableStateOf<WebView?>(initialSession?.webView) }
    var webViewHostFrame by remember(effectiveTabKey) { mutableStateOf<FrameLayout?>(null) }
    var webViewRecreateKey by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var lastAttemptedNavId by remember(effectiveTabKey) { mutableLongStateOf(initialSession?.lastAttemptedNavId ?: -1L) }
    var rendererCrashRecoveryCount by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var lastRendererCrashRecoveryMs by remember(effectiveTabKey) { mutableLongStateOf(0L) }
    var rendererCrashMessage by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var rendererCrashRestoreScrollY by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var isRendererUnresponsive by remember(effectiveTabKey) { mutableStateOf(initialSession?.isRendererUnresponsive == true) }
    var pendingUnresponsiveRenderer by remember(effectiveTabKey) { mutableStateOf<androidx.webkit.WebViewRenderProcess?>(initialSession?.pendingUnresponsiveRenderer) }
    val latestOnWebZoomChange by rememberUpdatedState(onWebZoomChange)
    var pageTitle by remember(effectiveTabKey) { mutableStateOf(initialTitle) }
    var progress by remember(effectiveTabKey) { mutableFloatStateOf(initialSession?.progress ?: 0f) }
    var isLoading by remember(effectiveTabKey) { mutableStateOf(initialSession?.isLoading ?: true) }
    var hasPageCommitted by remember(effectiveTabKey) { mutableStateOf(initialSession?.hasPageCommitted ?: false) }
    var pageError by remember(effectiveTabKey) { mutableStateOf<String?>(initialSession?.pageError) }
    var blockedSecurityTarget by remember(effectiveTabKey) { mutableStateOf<Pair<String, BlockDecision>?>(initialSession?.blockedSecurityTarget) }
    var showMenu by remember(effectiveTabKey) { mutableStateOf(false) }
    var showProtectionDialog by remember(effectiveTabKey) { mutableStateOf(false) }
    var showFindInPage by remember(effectiveTabKey) { mutableStateOf(false) }
    var showZoomBar by remember(effectiveTabKey) { mutableStateOf(false) }
    var findQuery by remember(effectiveTabKey) { mutableStateOf("") }
    var isEditingUrl by remember(effectiveTabKey) { mutableStateOf(false) }
    var editedUrlText by remember(effectiveTabKey) { mutableStateOf(initialUrl) }
    var clipboardPasteUrl by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var zoomPillBoundsInWindow by remember(effectiveTabKey) { mutableStateOf<Rect?>(null) }
    var addressHeaderBoundsInWindow by remember(effectiveTabKey) { mutableStateOf<Rect?>(null) }
    var suggestionsBoundsInWindow by remember(effectiveTabKey) { mutableStateOf<Rect?>(null) }
    var screenRootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var customFullscreenView by remember(effectiveTabKey) { mutableStateOf<View?>(null) }
    var customViewCallback by remember(effectiveTabKey) { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    var domVideoFullscreen by remember(effectiveTabKey) { mutableStateOf(false) }
    var isVideoPlayingForScreenOn by remember(effectiveTabKey) { mutableStateOf(false) }
    var isMediaPlayingForScreenOn by remember(effectiveTabKey) { mutableStateOf(false) }
    var extractedDomSiteColorArgb by remember(effectiveTabKey) {
        mutableStateOf(initialSession?.siteThemeColorArgb ?: pool.peek(effectiveTabKey)?.siteThemeColorArgb)
    }
    var extractedPageBgColorArgb by remember(effectiveTabKey) {
        mutableStateOf(initialSession?.pageBackgroundColorArgb ?: pool.peek(effectiveTabKey)?.pageBackgroundColorArgb)
    }

    val latestIsEditingUrl by rememberUpdatedState(isEditingUrl)
    val latestOnClearSuggestions by rememberUpdatedState(onClearSuggestions)
    val latestShowFindInPage by rememberUpdatedState(showFindInPage)
    val latestShowZoomBar by rememberUpdatedState(showZoomBar)
    val latestActiveTabId by rememberUpdatedState(activeTabId)
    val latestOnNavigationUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestOnTabNavigationUpdate by rememberUpdatedState(onTabNavigationUpdate)
    val latestOnTabPreviewCaptured by rememberUpdatedState(onTabPreviewCaptured)
    val latestOnTabPreviewCapturedForPage by rememberUpdatedState(onTabPreviewCapturedForPage)
    val latestOnRestoreCachedTabPreview by rememberUpdatedState(onRestoreCachedTabPreview)
    val latestOnInvalidateTabPreview by rememberUpdatedState(onInvalidateTabPreview)
    val latestCapturePreviewSignal by rememberUpdatedState(capturePreviewSignal)
    val latestIsScreenActive by rememberUpdatedState(isScreenActive)
    val latestOnEnqueueDownload by rememberUpdatedState(onEnqueueDownload)
    val latestOnEnqueueLocalFileDownload by rememberUpdatedState(onEnqueueLocalFileDownload)
    val latestOnEnqueueMediaDownload by rememberUpdatedState(onEnqueueMediaDownload)
    val latestOnDownloadStarted by rememberUpdatedState(onDownloadStarted)
    val latestOnOpenUrlInNewTab by rememberUpdatedState(onOpenUrlInNewTab)
    val latestOnOpenUrlInBackgroundTab by rememberUpdatedState(onOpenUrlInBackgroundTab)
    val latestOnOpenPopupTab by rememberUpdatedState(onOpenPopupTab)
    val latestOnClosePopupTab by rememberUpdatedState(onClosePopupTab)
    val latestOnVideoFullscreenChange by rememberUpdatedState(onVideoFullscreenChange)
    val latestOnExitFullscreen by rememberUpdatedState(onExitFullscreen)
    val latestSaveLoginDetails by rememberUpdatedState(saveLoginDetailsEnabled)
    val latestKeepWebsitesLoggedIn by rememberUpdatedState(keepWebsitesLoggedIn)
    val latestSavedLoginsForSite by rememberUpdatedState(savedLoginsForSite)
    val latestOnLoginCredentialsSubmitted by rememberUpdatedState(onLoginCredentialsSubmitted)
    val latestOnSiteThemeColorChange by rememberUpdatedState(onSiteThemeColorChange)
    val latestOnPageBgColorChange by rememberUpdatedState(onPageBgColorChange)
    val latestExternalAppLinkMode by rememberUpdatedState(externalAppLinkMode)
    val latestPullToRefreshEnabled by rememberUpdatedState(pullToRefreshEnabled)
    val latestSavedScrollY by rememberUpdatedState(savedScrollY)
    val latestOnTabScrollYChanged by rememberUpdatedState(onTabScrollYChanged)
    val currentCommittedTabId = remember(effectiveTabKey) {
        java.util.concurrent.atomic.AtomicReference<String?>(initialSession?.let { effectiveTabKey })
    }

    fun isBlankOrAboutBlank(raw: String?): Boolean = WebViewSessionBinder.isBlankOrAboutBlank(raw)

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

    val addressFocusRequester = remember(effectiveTabKey) { FocusRequester() }
    var longPressTarget by remember(effectiveTabKey) { mutableStateOf<WebLongPressTarget?>(null) }
    var pendingExternalAppPrompt by remember(effectiveTabKey) { mutableStateOf<Triple<String, Intent, String?>?>(null) }
    var pullRefreshOffsetPx by remember(effectiveTabKey) { mutableFloatStateOf(0f) }
    var isPullRefreshing by remember(effectiveTabKey) { mutableStateOf(false) }
    var autofillSuggestions by remember(effectiveTabKey) { mutableStateOf<List<SavedLoginEntry>>(emptyList()) }
    var availableAutofillLogins by remember(effectiveTabKey) { mutableStateOf<List<SavedLoginEntry>>(emptyList()) }
    var autofillBarVisible by remember(effectiveTabKey) { mutableStateOf(false) }
    var autofillBarDismissed by remember(effectiveTabKey) { mutableStateOf(false) }

    fun syncAutofillJsState(
        hasAutofill: Boolean,
        barVisible: Boolean,
        dismissed: Boolean,
        targetWv: WebView? = webViewInstance
    ) {
        if (targetWv == null || activeSession?.isDestroyed == true) return
        runCatching {
            targetWv.evaluateJavascript(
                WebLoginScripts.buildAutofillStateSyncJs(
                    hasAutofill = hasAutofill,
                    barVisible = barVisible,
                    dismissed = dismissed
                ),
                null
            )
        }
    }

    fun showSoftKeyboardForWebView(targetWv: WebView?) {
        if (targetWv == null || activeSession?.isDestroyed == true) return
        runCatching {
            targetWv.requestFocus()
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            targetWv.post {
                if (activeSession?.isDestroyed != true) {
                    runCatching {
                        imm?.showSoftInput(targetWv, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
            }
        }
    }

    fun hideSoftKeyboardForWebView(targetWv: WebView?) {
        if (targetWv == null) return
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            targetWv.windowToken?.let { token ->
                imm?.hideSoftInputFromWindow(token, 0)
            }
            keyboardController?.hide()
        }
    }
    var blockedPopupNotice by remember(effectiveTabKey) { mutableStateOf<BlockedPopupNotice?>(null) }
    var blockedPopupNoticeSeq by remember { mutableLongStateOf(0L) }

    fun showBlockedPopupNotice(
        urlOrHost: String?,
        targetUrl: String?,
        openInNewTab: Boolean,
        fallbackHost: String? = activeSession?.pageHostRef?.get()
    ): Long {
        val nextId = ++blockedPopupNoticeSeq
        val displayDomain = com.example.webview.WebViewBinderHelpers.resolvePopupDisplayDomain(
            targetUrl ?: urlOrHost,
            fallbackHost
        )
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

    var pendingFilePathCallback by remember(effectiveTabKey) { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pendingPermissionPrompt by remember(effectiveTabKey) { mutableStateOf<PendingWebPermissionPrompt?>(null) }
    var pendingRuntimePermissionPrompt by remember(effectiveTabKey) { mutableStateOf<PendingWebPermissionPrompt?>(null) }
    var deniedRuntimePermissionKind by remember(effectiveTabKey) { mutableStateOf<WebPermissionKind?>(null) }
    var pendingJsDialog by remember(effectiveTabKey) { mutableStateOf<com.example.webview.WebJsDialogRequest?>(null) }
    var pendingHttpAuth by remember(effectiveTabKey) { mutableStateOf<com.example.webview.WebHttpAuthRequest?>(null) }
    var findActiveMatchOrdinal by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var findTotalMatches by remember(effectiveTabKey) { mutableIntStateOf(0) }
    var isZapperActive by remember(effectiveTabKey) { mutableStateOf(false) }
    var zapperSelectedSelector by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var zapperSelectedLabel by remember(effectiveTabKey) { mutableStateOf<String?>(null) }
    var zapperCanExpandParent by remember(effectiveTabKey) { mutableStateOf(false) }
    var showPageMediaSheet by remember(effectiveTabKey) { mutableStateOf(false) }
    var pageMediaSheetItems by remember(effectiveTabKey) {
        mutableStateOf(pool.sniffedMediaByTab[effectiveTabKey].orEmpty())
    }

    fun applyCustomHiddenCssNow(wv: WebView?, targetUrl: String?, forceWhenEmpty: Boolean = false) {
        if (wv == null || activeSession?.isDestroyed == true) return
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
        notifyIfWishlistFound: Boolean = false,
        manualTrigger: Boolean = false
    ) {
        val activeSessionForScan = pool.peek(tabKeySnapshot)
        if (wv == null || activeSessionForScan?.isDestroyed == true) return
        if (!latestMediaGrabberEnabled ||
            (!manualTrigger && !latestPageMediaSniffingEnabled) ||
            isMediaGrabberBlacklisted(targetUrlSnapshot)
        ) {
            if (!latestMediaGrabberEnabled || isMediaGrabberBlacklisted(targetUrlSnapshot)) {
                pool.sniffedMediaByTab.remove(tabKeySnapshot)
                if (tabKeySnapshot == latestActiveTabId.ifBlank { "default-single-tab" }) {
                    pageMediaSheetItems = emptyList()
                }
            }
            return
        }
        runCatching {
            wv.evaluateJavascript(PageMediaSniffer.buildDomMediaExtractJs()) { rawJson ->
                if (activeSessionForScan?.isDestroyed == true) return@evaluateJavascript
                if (isMediaGrabberBlacklisted(targetUrlSnapshot)) {
                    pool.sniffedMediaByTab.remove(tabKeySnapshot)
                    return@evaluateJavascript
                }
                val domItems = PageMediaSniffer.parseDomMediaJson(rawJson, pageTitleSnapshot)
                    .filter { item ->
                        !isMediaGrabberBlacklisted(item.url) &&
                            !isMediaGrabberBlacklisted(item.refererUrl) &&
                            !PageMediaSniffer.isBlockedByContentBlocker(item.url, targetUrlSnapshot) &&
                            when (item.kind) {
                                com.example.webview.SniffedMediaKind.STREAM -> latestDetectHlsStreamsEnabled
                                com.example.webview.SniffedMediaKind.AUDIO -> latestDetectAudioMediaEnabled
                                com.example.webview.SniffedMediaKind.VIDEO -> true
                            }
                    }
                if (domItems.isNotEmpty()) {
                    val merged = pool.sniffedMediaByTab.compute(tabKeySnapshot) { _, existing ->
                        PageMediaSniffer.mergeMediaLists(
                            existing.orEmpty(),
                            domItems,
                            minVisibleSizeBytes = PageMediaSniffer.minVisibleBytesForFilter(latestMediaFilterConfig)
                        )
                    }.orEmpty()
                    val currentTabKey = latestActiveTabId.ifBlank { "default-single-tab" }
                    if (tabKeySnapshot == currentTabKey) {
                        pageMediaSheetItems = merged
                    }
                    if (notifyIfWishlistFound && merged.isNotEmpty() && isMediaGrabberWishlisted(targetUrlSnapshot)) {
                        val normalizedPageKey = PageMediaSniffer.normalizeMediaPageKey(targetUrlSnapshot)
                        if (normalizedPageKey.isNotBlank() &&
                            activeSessionForScan != null &&
                            activeSessionForScan.lastAutoMediaScanUrl != normalizedPageKey
                        ) {
                            activeSessionForScan.lastAutoMediaScanUrl = normalizedPageKey
                            if (tabKeySnapshot == currentTabKey) {
                                AppNotificationBus.show("Scan Media: ${merged.size} media detected")
                            }
                        }
                    }
                }
            }
        }
    }

    fun refreshDomMediaScan(resetJsState: Boolean = true) {
        if (!latestMediaGrabberEnabled) return
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return
        if (resetJsState) {
            runCatching {
                wv.evaluateJavascript(PageMediaSniffer.buildMediaRescanTriggerJs(), null)
            }
        }
        runDomMediaScanForSession(
            wv = wv,
            tabKeySnapshot = effectiveTabKey,
            pageTitleSnapshot = pageTitle,
            targetUrlSnapshot = currentDisplayUrl,
            notifyIfWishlistFound = false,
            manualTrigger = true
        )
    }

    fun triggerDownloadForMediaUrl(
        mediaUrl: String,
        suggestedMime: String?,
        refererUrl: String? = null,
        suggestedTitle: String? = null,
        isStreamHint: Boolean = false,
        thumbnailUrl: String? = null
    ) {
        val ua = webViewInstance?.settings?.userAgentString.orEmpty()
        val cleanUrl = mediaUrl.trim()
        if (cleanUrl.isBlank()) return
        val isDash = BrowserDownloadManager.isDashStream(cleanUrl, suggestedMime)
        val isMpegTs = !isDash && BrowserDownloadManager.isMpegTsStream(cleanUrl, suggestedMime)
        val isHls = !isDash && !isMpegTs && (isStreamHint || BrowserDownloadManager.isHlsStream(cleanUrl, suggestedMime))
        val effectiveMime = when {
            isDash -> "application/dash+xml"
            isMpegTs -> "video/mp2t"
            isHls -> "application/vnd.apple.mpegurl"
            else -> suggestedMime
        }
        val isStreamTarget = isDash || isMpegTs || isHls
        val syntheticDisposition = if (suggestedTitle != null && (isStreamTarget || !suggestedTitle.isNullOrBlank())) {
            val streamSafe = BrowserDownloadManager.guessStreamSafeFileName(
                url = cleanUrl,
                contentDisposition = null,
                mimeType = effectiveMime,
                preferredTitle = suggestedTitle
            )
            "attachment; filename=\"$streamSafe\""
        } else {
            null
        }
        if (cleanUrl.startsWith("blob:", ignoreCase = true)) {
            val fileName = URLUtil.guessFileName(cleanUrl, syntheticDisposition, effectiveMime)
            val blobScript = BlobDownloadHelper.buildBlobDownloadJs(
                blobUrl = cleanUrl,
                fileName = fileName,
                mimeType = effectiveMime.orEmpty()
            )
            runCatching { webViewInstance?.evaluateJavascript(blobScript, null) }
            if (latestOnEnqueueLocalFileDownload == null && latestOnEnqueueDownload == null && latestOnEnqueueMediaDownload == null) {
                AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
            }
        } else {
            val mediaEnqueueHandler = latestOnEnqueueMediaDownload
            val enqueueHandler = latestOnEnqueueDownload
            val guessedName = BrowserDownloadManager.guessStreamSafeFileName(
                url = cleanUrl,
                contentDisposition = syntheticDisposition,
                mimeType = effectiveMime,
                preferredTitle = suggestedTitle
            )
            val streamHint = when {
                isDash -> DownloadStreamHint.MEDIA_GRABBER_DASH
                isMpegTs -> DownloadStreamHint.MEDIA_GRABBER_MPEG_TS
                isHls -> DownloadStreamHint.MEDIA_GRABBER_HLS
                else -> DownloadStreamHint.MEDIA_GRABBER_DIRECT
            }
            if (mediaEnqueueHandler != null) {
                mediaEnqueueHandler(cleanUrl, ua, syntheticDisposition, effectiveMime, -1L, refererUrl, thumbnailUrl, streamHint)
            } else if (enqueueHandler != null) {
                enqueueHandler(cleanUrl, ua, syntheticDisposition, effectiveMime, -1L)
            } else {
                val ext = guessedName.substringAfterLast('.', "bin").lowercase()
                latestOnDownloadStarted(guessedName, cleanUrl, 0L, ext)
                AppNotificationBus.show("Downloading $guessedName", sizeScale = 1.3f)
            }
        }
    }

    fun isDirectMediaLinkUrl(rawUrl: String?): Boolean {
        val clean = rawUrl?.trim().orEmpty()
        if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return false
        if (BrowserDownloadManager.isConvertibleStream(clean, null)) return true
        val lowerPath = clean.substringBefore('?').substringBefore('#').lowercase()
        return listOf(
            ".mp4", ".webm", ".mkv", ".mov", ".m4v", ".avi", ".3gp",
            ".mp3", ".m4a", ".aac", ".ogg", ".wav", ".flac", ".opus"
        ).any { lowerPath.endsWith(it) }
    }

    fun resolveDirectLongPressMediaUrl(target: WebLongPressTarget): String? {
        val media = target.mediaUrl?.trim()?.takeIf {
            it.startsWith("http://", true) || it.startsWith("https://", true)
        }
        if (media != null) return media
        val link = target.linkUrl?.trim()
        return link?.takeIf { isDirectMediaLinkUrl(it) }
    }

    fun triggerMediaGrabberDownloadWithPoster(
        mediaUrl: String,
        suggestedMime: String?,
        refererUrl: String?,
        suggestedTitle: String?,
        isStreamHint: Boolean,
        scannedThumb: String? = null
    ) {
        val isStreamTarget = isStreamHint ||
            BrowserDownloadManager.isConvertibleStream(mediaUrl, suggestedMime)
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true }
        if (isStreamTarget && scannedThumb == null && wv != null) {
            val posterJs = """
                (function() {
                    try {
                        var vids = document.querySelectorAll('video');
                        for (var i = 0; i < vids.length; i++) {
                            var p = vids[i].getAttribute('poster') || vids[i].poster;
                            if (p && /^https?:\/\//i.test(p)) return p;
                        }
                        var metas = document.querySelectorAll('meta[property="og:image"], meta[name="twitter:image"], meta[name="twitter:image:src"]');
                        for (var j = 0; j < metas.length; j++) {
                            var c = metas[j].getAttribute('content');
                            if (c && /^https?:\/\//i.test(c)) return c;
                        }
                    } catch (e) {}
                    return '';
                })();
            """.trimIndent()
            val dispatched = runCatching {
                wv.evaluateJavascript(posterJs) { raw ->
                    val thumb = runCatching {
                        if (raw.isNullOrBlank() || raw == "null") null
                        else org.json.JSONTokener(raw).nextValue()?.toString()?.takeIf {
                            it.startsWith("http://", true) || it.startsWith("https://", true)
                        }
                    }.getOrNull()
                    triggerDownloadForMediaUrl(
                        mediaUrl = mediaUrl,
                        suggestedMime = suggestedMime,
                        refererUrl = refererUrl,
                        suggestedTitle = suggestedTitle,
                        isStreamHint = isStreamHint,
                        thumbnailUrl = thumb
                    )
                }
                true
            }.getOrDefault(false)
            if (!dispatched) {
                triggerDownloadForMediaUrl(
                    mediaUrl = mediaUrl,
                    suggestedMime = suggestedMime,
                    refererUrl = refererUrl,
                    suggestedTitle = suggestedTitle,
                    isStreamHint = isStreamHint
                )
            }
        } else {
            triggerDownloadForMediaUrl(
                mediaUrl = mediaUrl,
                suggestedMime = suggestedMime,
                refererUrl = refererUrl,
                suggestedTitle = suggestedTitle,
                isStreamHint = isStreamHint,
                thumbnailUrl = scannedThumb
            )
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

    val webViewBgArgb = when (effectiveWebpageThemeOverride) {
        WebpageThemeOverride.FORCE_DARK -> android.graphics.Color.BLACK
        WebpageThemeOverride.FORCE_LIGHT -> android.graphics.Color.WHITE
        WebpageThemeOverride.AUTO -> {
            if (appTheme.isDark || appTheme.isAmoled || forceDarkWeb) {
                appTheme.background.toArgb()
            } else {
                android.graphics.Color.WHITE
            }
        }
    }

    val isLocalOfflineArchive = SystemWebViewEngine.isLocalOfflineArchiveUrl(currentDisplayUrl)
    val isContentSchemeUrl = currentDisplayUrl.startsWith("content://", ignoreCase = true)

    LaunchedEffect(isIncognitoMode) {
        if (isIncognitoMode && !SystemWebViewEngine.supportsMultiProfile()) {
            if (incognitoMultiProfileNoticeShown.compareAndSet(false, true)) {
                AppNotificationBus.show(
                    "This WebView version lacks isolated profiles; cookies may be shared in incognito.",
                    isError = false
                )
            }
        }
    }

    val runtimeConfig = WebViewRuntimeConfig(
        isDesktopSite = effectiveDesktopMode,
        viewMode = effectiveViewMode,
        isDarkWeb = effectiveWebIsDark,
        textZoomPercent = textZoomPercent,
        javaScriptEnabled = effectiveJavaScriptEnabled,
        acceptCookies = activeSiteRule?.cookiesAllowed ?: true,
        blockThirdPartyCookies = activeSiteRule?.thirdPartyCookiesAllowed?.let { !it } ?: blockThirdPartyCookies,
        safeBrowsingEnabled = safeBrowsingEnabled,
        isIncognito = isIncognitoMode,
        forceEnableZoom = pinchToZoomEnabled,
        webZoomPercent = effectiveWebZoomPercent,
        textWrapEnabled = textWrapEnabled,
        httpsOnlyMode = httpsOnlyMode,
        autoplayAllowed = activeSiteRule?.autoplayAllowed ?: true,
        allowFileAccess = isLocalOfflineArchive,
        allowContentAccess = isContentSchemeUrl,
        isForegroundTab = isScreenActive,
        pullToRefreshEnabled = pullToRefreshEnabled
    )
    val shouldBlockPopups = effectiveAdBlockEnabled || popupBlockerEnabled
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
    val activePageBgColorArgb = if (siteThemeColorBarEnabled && !isVideoFullscreenActive) {
        extractedPageBgColorArgb
    } else {
        null
    }

    val hostConfig = TabWebViewHostConfig(
        activeTabId = activeTabId,
        isScreenActive = isScreenActive,
        isIncognitoMode = isIncognitoMode,
        capturePreviewSignal = capturePreviewSignal,
        adBlockEnabled = effectiveAdBlockEnabled,
        javaScriptEnabled = effectiveJavaScriptEnabled,
        shouldBlockPopups = shouldBlockPopups,
        dnsProvider = dnsProvider,
        customDns = activeCustomDns,
        httpsOnlyMode = httpsOnlyMode,
        safeBrowsingEnabled = safeBrowsingEnabled,
        antiTrackingStrictEnabled = antiTrackingStrictEnabled,
        dataSavingEnabled = dataSavingEnabled,
        forceDarkWeb = forceDarkWeb,
        browserIsDark = browserIsDark,
        webpageThemeOverride = effectiveWebpageThemeOverride,
        webZoomPercent = effectiveWebZoomPercent,
        pinchToZoomEnabled = pinchToZoomEnabled,
        textWrapEnabled = textWrapEnabled,
        hideAddressBarOnScroll = hideAddressBarOnScroll,
        hideToolbarOnScroll = hideToolbarOnScroll,
        floatingAddressBarEnabled = appTheme.usesFloatingAddressBar,
        areBarsVisible = areBarsVisible,
        smartCacheEnabled = smartCacheEnabled,
        siteThemeColorBarEnabled = siteThemeColorBarEnabled,
        mediaGrabberEnabled = mediaGrabberEnabled,
        pageMediaSniffingEnabled = pageMediaSniffingEnabled,
        detectHlsStreamsEnabled = detectHlsStreamsEnabled,
        detectAudioMediaEnabled = detectAudioMediaEnabled,
        mediaFilterConfig = mediaFilterConfig,
        mediaGrabberWishlist = mediaGrabberWishlist,
        mediaGrabberBlacklist = mediaGrabberBlacklist,
        saveLoginDetailsEnabled = saveLoginDetailsEnabled,
        keepWebsitesLoggedIn = keepWebsitesLoggedIn,
        externalAppLinkMode = externalAppLinkMode,
        pullToRefreshEnabled = pullToRefreshEnabled,
        webViewBgArgb = webViewBgArgb,
        isVideoFullscreenActive = isVideoFullscreenActive,
        isEditingUrl = isEditingUrl,
        showFindInPage = showFindInPage,
        showZoomBar = showZoomBar,
        showMenu = showMenu,
        showProtectionDialog = showProtectionDialog,
        showPageMediaSheet = showPageMediaSheet,
        hasLongPressTarget = longPressTarget != null,
        hasBlockedSecurityTarget = blockedSecurityTarget != null,
        activeBlockedPopupNoticeId = blockedPopupNotice?.id,
        youtubeBackgroundPlayAllowed = backgroundMediaPlaybackEnabled &&
            (!SystemWebViewEngine.isYouTubeUrl(currentDisplayUrl) || youtubeBackgroundPlayEnabled)
    )

    val density = LocalDensity.current
    val defaultTopHeaderPx = remember(density) { with(density) { 51.dp.toPx() }.toInt() }
    var topHeaderHeightPx by remember { mutableIntStateOf(defaultTopHeaderPx) }
    val latestTopHeaderHeightPx by rememberUpdatedState(topHeaderHeightPx)
    val latestTopBarScrollBlocked by rememberUpdatedState(
        effectiveFullscreen || isEditingUrl || showFindInPage || showZoomBar
    )
    val topBarDragFraction = remember { mutableFloatStateOf(Float.NaN) }
    val pendingTopBarStartFraction = remember { mutableFloatStateOf(Float.NaN) }
    val topBarScrollAnim = remember { Animatable(if (!hideAddressBarOnScroll || areBarsVisible) 1f else 0f) }
    var isFingerDraggingTopBar by remember { mutableStateOf(false) }
    var frozenTopPaddingDuringDrag by remember { mutableStateOf<Boolean?>(null) }

    val isFloatingPillOverWeb = appTheme.usesFloatingAddressBar && !effectiveFullscreen
    val isFloatingPillAtBottom = isFloatingPillOverWeb && addressBarPosition == com.example.model.AddressBarPosition.BOTTOM
    var floatingPillVisible by remember { mutableStateOf(true) }
    var floatingPillInteractionSeq by remember { mutableLongStateOf(0L) }
    val floatingPillVisibilityAnim = remember { Animatable(1f) }
    val latestIsFloatingPillOverWeb by rememberUpdatedState(isFloatingPillOverWeb)

    val persistentCallbacks = remember(pool) {
        object : TabWebViewPersistentCallbacks {
            override fun dispatchNavigationUpdate(
                sourceTabId: String,
                navUrl: String?,
                navTitle: String?,
                canBack: Boolean,
                canFwd: Boolean,
                recordHistory: Boolean
            ) {
                dispatchNavigationUpdate(sourceTabId, navUrl, navTitle, canBack, canFwd, recordHistory)
            }

            override fun onAdBlocked() {
                latestOnAdBlocked()
            }

            override fun onDnsBlocked() {
                latestOnDnsBlocked()
            }

            override fun onHostResolved(host: String, ip: String?, latencyMs: Long) {
                latestOnHostResolved(host, ip, latencyMs)
            }

            override fun onWebpageNativeThemeDetected(tabId: String, isNativeDark: Boolean) {
                latestOnWebpageNativeThemeDetected(tabId, isNativeDark)
            }

            override fun onRestoreCachedTabPreview(tabId: String, pageUrl: String): Boolean =
                latestOnRestoreCachedTabPreview(tabId, pageUrl)

            override fun onTabPreviewCapturedForPage(tabId: String, pageUrl: String, bitmap: Bitmap) {
                latestOnTabPreviewCapturedForPage(tabId, pageUrl, bitmap)
            }

            override fun onInvalidateTabPreview(tabId: String) {
                latestOnInvalidateTabPreview(tabId)
            }

            override fun savedLoginsForSite(url: String): List<SavedLoginEntry> =
                latestSavedLoginsForSite(url)

            override fun onLoginCredentialsSubmitted(url: String, username: String, password: String) {
                latestOnLoginCredentialsSubmitted(url, username, password)
            }

            override fun onEnqueueDownload(
                url: String,
                userAgent: String,
                contentDisposition: String?,
                mimeType: String?,
                contentLength: Long
            ): Boolean {
                val handler = latestOnEnqueueDownload ?: return false
                handler(url, userAgent, contentDisposition, mimeType, contentLength)
                return true
            }

            override fun onEnqueueMediaDownload(
                url: String,
                userAgent: String,
                contentDisposition: String?,
                mimeType: String?,
                contentLength: Long,
                refererUrl: String?,
                thumbnailUrl: String?,
                streamHint: DownloadStreamHint
            ): Boolean {
                val mediaHandler = latestOnEnqueueMediaDownload
                if (mediaHandler != null) {
                    mediaHandler(url, userAgent, contentDisposition, mimeType, contentLength, refererUrl, thumbnailUrl, streamHint)
                    return true
                }
                val handler = latestOnEnqueueDownload ?: return false
                handler(url, userAgent, contentDisposition, mimeType, contentLength)
                return true
            }

            override fun onEnqueueLocalFileDownload(
                tempFilePath: String,
                fileName: String,
                mimeType: String?,
                sourceUrl: String,
                fileSizeBytes: Long
            ): Boolean {
                val handler = latestOnEnqueueLocalFileDownload ?: return false
                handler(tempFilePath, fileName, mimeType, sourceUrl, fileSizeBytes)
                return true
            }

            override fun onDownloadStarted(fileName: String, url: String, totalBytes: Long, ext: String) {
                latestOnDownloadStarted(fileName, url, totalBytes, ext)
            }

            override fun onOpenUrlInNewTab(url: String, isIncognito: Boolean) {
                latestOnOpenUrlInNewTab(url, isIncognito)
            }

            override fun onOpenPopupTab(tabId: String, url: String, isIncognito: Boolean, openerTabId: String) {
                val handler = latestOnOpenPopupTab
                if (handler != null) {
                    handler(tabId, url, isIncognito, openerTabId)
                } else if (url.isNotBlank()) {
                    latestOnOpenUrlInNewTab(url, isIncognito)
                }
            }

            override fun onClosePopupTab(tabId: String, openerTabId: String?) {
                val handler = latestOnClosePopupTab
                if (handler != null) {
                    handler(tabId, openerTabId)
                } else {
                    latestOnCloseTab()
                }
            }

            override fun onVideoPlaybackChanged(playing: Boolean) {
                latestOnVideoPlaybackChanged(playing)
            }

            override fun onTabMediaPlaybackChanged(
                tabId: String,
                playing: Boolean,
                pageUrl: String,
                pageTitle: String,
                isShortsHint: Boolean,
                mediaTitle: String,
                artist: String,
                artworkUrl: String,
                siteIconUrl: String
            ) {
                latestOnTabMediaPlaybackChanged(
                    tabId,
                    playing,
                    pageUrl,
                    pageTitle,
                    isShortsHint,
                    mediaTitle,
                    artist,
                    artworkUrl,
                    siteIconUrl
                )
            }

            override fun onCloseTab() {
                latestOnCloseTab()
            }

            override fun onBarsVisibilityChange(visible: Boolean) {
                latestOnBarsVisibilityChange(visible)
            }

            override fun onTopBarScrollDelta(scrollDy: Int, scrollY: Int, canScrollDown: Boolean) {
                if (!latestHideAddressBarOnScroll || latestTopBarScrollBlocked) return
                val barH = latestTopHeaderHeightPx.coerceAtLeast(1)
                val currentFraction = when {
                    !topBarDragFraction.floatValue.isNaN() -> topBarDragFraction.floatValue
                    else -> topBarScrollAnim.value.coerceIn(0f, 1f)
                }
                if (scrollDy > 0 && !canScrollDown && currentFraction >= 0.99f) return
                val nextFraction = if (scrollY <= 2) {
                    1f
                } else {
                    ((currentFraction * barH.toFloat() - scrollDy.toFloat()) / barH.toFloat()).coerceIn(0f, 1f)
                }
                if (nextFraction != currentFraction) {
                    if (!isFingerDraggingTopBar) {
                        frozenTopPaddingDuringDrag = !latestTopBarScrollBlocked &&
                            latestHideAddressBarOnScroll &&
                            latestBarsVisible &&
                            topBarScrollAnim.value >= 0.99f
                        isFingerDraggingTopBar = true
                    }
                    topBarDragFraction.floatValue = nextFraction
                }
            }

            override fun onTopBarScrollRelease(scrollY: Int) {
                val dragFraction = topBarDragFraction.floatValue
                if (dragFraction.isNaN()) {
                    isFingerDraggingTopBar = false
                    frozenTopPaddingDuringDrag = null
                    return
                }
                val topSnapThresholdPx = (16f * density.density).toInt().coerceAtLeast(24)
                val targetVisible = com.example.webview.shouldKeepTopBarVisibleOnRelease(
                    scrollY = scrollY,
                    topSnapThresholdPx = topSnapThresholdPx,
                    visibleFraction = dragFraction
                )
                pendingTopBarStartFraction.floatValue = dragFraction
                topBarDragFraction.floatValue = Float.NaN
                isFingerDraggingTopBar = false
                frozenTopPaddingDuringDrag = null
                latestOnBarsVisibilityChange(targetVisible)
            }

            override fun onFloatingAddressBarScroll(scrollDy: Int, scrollY: Int) {
                if (!latestIsFloatingPillOverWeb) return
                if (shouldShowFloatingAddressBarOnScroll(scrollDy)) {
                    floatingPillVisible = true
                    floatingPillInteractionSeq++
                }
            }

            override fun onTabScrollYChanged(tabId: String, scrollY: Int) {
                latestOnTabScrollYChanged(tabId, scrollY)
            }
        }
    }

    val uiCallbacks = remember(effectiveTabKey) {
        object : TabWebViewUiCallbacks {
            override fun currentContext(): Context = context

            override fun currentUrlForSession(fallback: String): String =
                currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) } ?: fallback

            override fun currentPageTitleForSession(fallback: String): String =
                pageTitle.takeUnless { isBlankOrAboutBlank(it) } ?: fallback

            override fun isCurrentCommittedTab(tabId: String): Boolean =
                currentCommittedTabId.get() == tabId

            override fun setCurrentCommittedTab(tabId: String) {
                currentCommittedTabId.set(tabId)
            }

            override fun onPageStartedUi(
                url: String?,
                host: String?,
                hostChanged: Boolean,
                pageChangedFromCommitted: Boolean
            ) {
                blockedSecurityTarget = activeSession?.blockedSecurityTarget
                isLoading = true
                pageError = null
                isRendererUnresponsive = false
                pendingUnresponsiveRenderer = null
                pendingJsDialog = null
                pendingHttpAuth = null
                autofillSuggestions = emptyList()
                availableAutofillLogins = emptyList()
                autofillBarVisible = false
                autofillBarDismissed = false
                domVideoFullscreen = false
                if (hostChanged) {
                    extractedDomSiteColorArgb = null
                    extractedPageBgColorArgb = null
                }
                if (pageChangedFromCommitted) {
                    hasPageCommitted = false
                    progress = 0f
                    findActiveMatchOrdinal = 0
                    findTotalMatches = 0
                    isZapperActive = false
                    zapperSelectedSelector = null
                    zapperSelectedLabel = null
                    zapperCanExpandParent = false
                }
                url?.let { currentDisplayUrl = it }
            }

            override fun onPageCommitVisibleUi(url: String?, tabId: String) {
                hasPageCommitted = true
                url?.let { currentDisplayUrl = it }
            }

            override fun onHistoryUrlUpdatedUi(url: String, notifyUi: Boolean) {
                if (notifyUi) {
                    currentDisplayUrl = url
                }
            }

            override fun onPageFinishedUi(url: String?, title: String?, tabId: String) {
                isLoading = false
                hasPageCommitted = true
                url?.let { currentDisplayUrl = it }
                title?.takeUnless { isBlankOrAboutBlank(it) }?.let { pageTitle = it }
            }

            override fun onProgressChangedUi(nextProgress: Float, newProgressInt: Int) {
                if (kotlin.math.abs(nextProgress - progress) >= 0.02f || newProgressInt == 100 || newProgressInt == 0) {
                    progress = nextProgress
                }
                if (newProgressInt >= 35 && !hasPageCommitted) {
                    hasPageCommitted = true
                }
                if (newProgressInt == 100) {
                    isLoading = false
                    hasPageCommitted = true
                }
            }

            override fun onTitleChangedUi(title: String) {
                pageTitle = title
            }

            override fun onPageErrorUi(msg: String, reqUrl: String?) {
                isLoading = false
                hasPageCommitted = true
                pageError = msg
                if (!reqUrl.isNullOrBlank()) {
                    currentDisplayUrl = reqUrl
                }
            }

            override fun onSecurityBlockedUi(blockedUrl: String, decision: BlockDecision, host: String?) {
                blockedSecurityTarget = blockedUrl to decision
                isLoading = false
                hasPageCommitted = true
                pageError = null
                if (blockedUrl.isNotBlank()) {
                    currentDisplayUrl = blockedUrl
                }
            }

            override fun onSiteThemeColorExtractedUi(colorArgb: Int?, pageBgColorArgb: Int?) {
                extractedDomSiteColorArgb = colorArgb
                extractedPageBgColorArgb = pageBgColorArgb
            }

            override fun onDomVideoFullscreenUi(inFullscreen: Boolean) {
                domVideoFullscreen = inFullscreen
            }

            override fun onVideoWakeLockChanged(isVideoPlaying: Boolean, isMediaPlaying: Boolean) {
                isVideoPlayingForScreenOn = isVideoPlaying
                isMediaPlayingForScreenOn = isMediaPlaying
            }

            override fun onShowCustomViewUi(view: View?, callback: WebChromeClient.CustomViewCallback?) {
                customFullscreenView = view
                customViewCallback = callback
                latestOnVideoFullscreenChange(true)
            }

            override fun onHideCustomViewUi() {
                customFullscreenView = null
                customViewCallback = null
                latestOnVideoFullscreenChange(domVideoFullscreen)
            }

            override fun onZapperElementSelectedUi(selector: String?, label: String?, canExpandParent: Boolean) {
                zapperSelectedSelector = selector
                zapperSelectedLabel = label
                zapperCanExpandParent = canExpandParent
            }

            override fun onPullRefreshOffsetUi(offsetPx: Float) {
                if (shouldEmitScrollOffset(pullRefreshOffsetPx, offsetPx)) {
                    pullRefreshOffsetPx = offsetPx
                }
            }

            override fun onPullRefreshTriggeredUi() {
                isPullRefreshing = true
                pageError = null
                isLoading = true
                progress = 0.08f
            }

            override fun onDismissZoomBarUi() {
                showZoomBar = false
            }

            override fun onDismissEditingUrlUi() {
                if (latestIsEditingUrl) {
                    isEditingUrl = false
                    latestOnClearSuggestions()
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }

            override fun onLongPressResolvedUi(target: WebLongPressTarget) {
                longPressTarget = target
            }

            override fun onAutofillSuggestionsUi(logins: List<SavedLoginEntry>) {
                autofillSuggestions = logins
                autofillBarVisible = logins.isNotEmpty()
            }

            override fun onAutofillBarDismissedUi(dismissed: Boolean) {
                autofillBarDismissed = dismissed
                if (dismissed) {
                    autofillBarVisible = false
                }
            }

            override fun onHasAutofillForSiteUi(logins: List<SavedLoginEntry>) {
                availableAutofillLogins = logins
                if (logins.isEmpty()) {
                    autofillSuggestions = emptyList()
                    autofillBarVisible = false
                }
            }

            override fun onLoginFieldTappedUi(originUrl: String, isPassword: Boolean, allowKeyboard: Boolean) {
                val wv = webViewInstance
                if (isIncognitoMode || !latestSaveLoginDetails) {
                    autofillBarVisible = false
                    autofillSuggestions = emptyList()
                    showSoftKeyboardForWebView(wv)
                    return
                }
                val urlToCheck = originUrl.ifBlank { currentDisplayUrl }
                val matching = latestSavedLoginsForSite(urlToCheck)
                availableAutofillLogins = matching
                if (!allowKeyboard && !autofillBarDismissed && matching.isNotEmpty()) {
                    autofillSuggestions = matching
                    autofillBarVisible = true
                    syncAutofillJsState(
                        hasAutofill = true,
                        barVisible = true,
                        dismissed = false,
                        targetWv = wv
                    )
                    hideSoftKeyboardForWebView(wv)
                } else {
                    autofillBarVisible = false
                    autofillSuggestions = emptyList()
                    if (matching.isNotEmpty()) {
                        autofillBarDismissed = true
                        syncAutofillJsState(
                            hasAutofill = true,
                            barVisible = false,
                            dismissed = true,
                            targetWv = wv
                        )
                    } else {
                        syncAutofillJsState(
                            hasAutofill = false,
                            barVisible = false,
                            dismissed = false,
                            targetWv = wv
                        )
                    }
                    showSoftKeyboardForWebView(wv)
                }
            }

            override fun showBlockedPopupNoticeUi(
                urlOrHost: String?,
                targetUrl: String?,
                openInNewTab: Boolean,
                fallbackHost: String?
            ): Long = showBlockedPopupNotice(urlOrHost, targetUrl, openInNewTab, fallbackHost)

            override fun updateBlockedPopupNoticeDomainUi(noticeId: Long, resolvedHost: String, cleanUrl: String) {
                if (blockedPopupNotice?.id == noticeId) {
                    blockedPopupNotice = blockedPopupNotice?.copy(
                        domain = resolvedHost,
                        targetUrl = cleanUrl
                    )
                }
            }

            override fun onExternalAppPromptUi(appName: String, intent: Intent, fallbackUrl: String?) {
                pendingExternalAppPrompt = Triple(appName, intent, fallbackUrl)
            }

            override fun onPageMediaSheetItemsUpdatedUi(items: List<SniffedMediaItem>) {
                pageMediaSheetItems = items
            }

            override fun onOpenFileChooserUi(
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: WebChromeClient.FileChooserParams?
            ): Boolean {
                if (filePathCallback == null) return false
                pendingFilePathCallback?.onReceiveValue(null)
                pendingFilePathCallback = filePathCallback
                val acceptTypes = fileChooserParams?.acceptTypes
                    ?.mapNotNull { t -> t?.trim()?.takeIf { it.contains('/') } }
                    ?.takeIf { it.isNotEmpty() }
                    ?.toTypedArray()
                    ?: arrayOf("*/*")
                val isMultiple = fileChooserParams?.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE
                return runCatching {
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
            }

            override fun onPermissionRequestUi(
                host: String,
                origin: String,
                wantsCam: Boolean,
                wantsMic: Boolean,
                isLocation: Boolean,
                permissionRequest: PermissionRequest?,
                geoCallback: GeolocationPermissions.Callback?,
                explicitlyBlocked: Boolean,
                explicitlyAllowed: Boolean
            ) {
                val kind = when {
                    isLocation -> WebPermissionKind.LOCATION
                    wantsCam && wantsMic -> WebPermissionKind.CAMERA_AND_MICROPHONE
                    wantsCam -> WebPermissionKind.CAMERA
                    else -> WebPermissionKind.MICROPHONE
                }
                val prompt = PendingWebPermissionPrompt(
                    host = host,
                    origin = origin,
                    kind = kind,
                    permissionRequest = permissionRequest,
                    geoCallback = geoCallback
                )
                when {
                    explicitlyBlocked -> {
                        permissionRequest?.let { runCatching { it.deny() } }
                        geoCallback?.invoke(origin, false, false)
                    }
                    explicitlyAllowed -> fulfillWebPermissionPrompt(prompt, persistAllow = false)
                    else -> pendingPermissionPrompt = prompt
                }
            }

            override fun onRenderProcessAutoRecoverUi(
                view: WebView?,
                session: TabWebViewSession,
                didCrash: Boolean
            ): Boolean {
                val nowMs = SystemClock.uptimeMillis()
                val withinRecoveryCooldown = nowMs - lastRendererCrashRecoveryMs <= 30_000L
                val canAutoRecover = !didCrash && (!withinRecoveryCooldown || rendererCrashRecoveryCount < 2)
                if (!canAutoRecover) return false
                rendererCrashRecoveryCount = if (withinRecoveryCooldown) rendererCrashRecoveryCount + 1 else 1
                lastRendererCrashRecoveryMs = nowMs
                rendererCrashRestoreScrollY = (view?.scrollY ?: 0).coerceAtLeast(latestSavedScrollY)
                rendererCrashMessage = null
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

            override fun onRenderProcessFatalUi(view: WebView?, session: TabWebViewSession, msg: String) {
                val lastScroll = (view?.scrollY ?: session.lastReportedScrollY).coerceAtLeast(latestSavedScrollY)
                rendererCrashRestoreScrollY = lastScroll
                isRendererUnresponsive = false
                pendingUnresponsiveRenderer = null
                if (webViewInstance === view) webViewInstance = null
                if (activeSession === session) activeSession = null
                isLoading = false
                hasPageCommitted = true
                pageError = null
                rendererCrashMessage = msg
            }

            override fun onRenderProcessUnresponsiveUi(
                view: WebView?,
                session: TabWebViewSession,
                renderer: androidx.webkit.WebViewRenderProcess?
            ) {
                isRendererUnresponsive = true
                pendingUnresponsiveRenderer = renderer
            }

            override fun onRenderProcessResponsiveUi(view: WebView?, session: TabWebViewSession) {
                isRendererUnresponsive = false
                pendingUnresponsiveRenderer = null
            }

            override fun onNotifyDownloadFallback(message: String) {
                AppNotificationBus.show(message, sizeScale = 1.3f)
            }

            override fun onJsDialogRequestUi(request: com.example.webview.WebJsDialogRequest) {
                pendingJsDialog = request
            }

            override fun onHttpAuthRequestUi(request: com.example.webview.WebHttpAuthRequest) {
                pendingHttpAuth = request
            }

            override fun onPermissionRequestCanceledUi(request: PermissionRequest?) {
                if (request != null && pendingPermissionPrompt?.permissionRequest === request) {
                    pendingPermissionPrompt = null
                }
                if (request != null && pendingRuntimePermissionPrompt?.permissionRequest === request) {
                    pendingRuntimePermissionPrompt = null
                }
            }

            override fun onFindMatchesUpdatedUi(
                activeMatchOrdinal: Int,
                numberOfMatches: Int,
                isDoneCounting: Boolean
            ) {
                findActiveMatchOrdinal = activeMatchOrdinal.coerceAtLeast(0)
                findTotalMatches = numberOfMatches.coerceAtLeast(0)
            }
        }
    }

    LaunchedEffect(isVideoFullscreenActive) {
        latestOnVideoFullscreenChange(isVideoFullscreenActive)
    }

    LaunchedEffect(activeSiteColorArgb, activePageBgColorArgb, isScreenActive) {
        latestOnSiteThemeColorChange(if (isScreenActive) activeSiteColorArgb else null)
        latestOnPageBgColorChange(if (isScreenActive) activePageBgColorArgb else null)
    }

    LaunchedEffect(siteThemeColorBarEnabled, webViewInstance, effectiveTabKey) {
        val activeWv = webViewInstance
        val session = pool.peek(effectiveTabKey)
        if (!siteThemeColorBarEnabled) {
            extractedDomSiteColorArgb = null
            extractedPageBgColorArgb = null
            session?.siteThemeColorArgb = null
            session?.pageBackgroundColorArgb = null
        } else if (activeWv != null && session != null && !session.isDestroyed && hasPageCommitted) {
            val scrollYAtCall = runCatching { activeWv.scrollY }.getOrDefault(0)
            if (session.siteThemeColorArgb != null && scrollYAtCall > 16) {
                extractedDomSiteColorArgb = session.siteThemeColorArgb
                extractedPageBgColorArgb = session.pageBackgroundColorArgb
            } else {
                val expectedNavGen = session.navigationGeneration.get()
                runCatching {
                    activeWv.evaluateJavascript(SiteThemeColorExtractor.buildExtractPageColorsJs()) { rawColors ->
                        if (session.isDestroyed ||
                            !latestSiteThemeColorBarEnabled ||
                            session.navigationGeneration.get() != expectedNavGen
                        ) {
                            return@evaluateJavascript
                        }
                        val (parsedSite, parsedPageBg) = SiteThemeColorExtractor.parseExtractedPageColors(rawColors)
                        val isScrolled = scrollYAtCall > 8 || runCatching { activeWv.scrollY }.getOrDefault(0) > 8
                        val nextSite = if (parsedSite == null && session.siteThemeColorArgb != null && isScrolled) {
                            session.siteThemeColorArgb
                        } else {
                            parsedSite
                        }
                        val nextPageBg = if (parsedPageBg == null && session.pageBackgroundColorArgb != null && isScrolled) {
                            session.pageBackgroundColorArgb
                        } else {
                            parsedPageBg
                        }
                        session.siteThemeColorArgb = nextSite
                        session.pageBackgroundColorArgb = nextPageBg
                        extractedDomSiteColorArgb = nextSite
                        extractedPageBgColorArgb = nextPageBg
                    }
                }
            }
        }
    }

    LaunchedEffect(hideAddressBarOnScroll, hideToolbarOnScroll) {
        if (!hideAddressBarOnScroll && !hideToolbarOnScroll) {
            onBarsVisibilityChange(true)
        }
    }

    LaunchedEffect(activeSession, effectiveTabKey) {
        val s = activeSession?.takeIf { !it.isDestroyed }
        isVideoPlayingForScreenOn = s?.lastKnownVideoPlaying == true
        isMediaPlayingForScreenOn = s?.lastKnownMediaPlaying == true
    }

    LaunchedEffect(
        isScreenActive,
        effectiveFullscreen,
        isVideoPlayingForScreenOn,
        isMediaPlayingForScreenOn,
        currentDisplayUrl
    ) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        val isAudioOnlyPlaying = isMediaPlayingForScreenOn && !isVideoPlayingForScreenOn
        wv.keepScreenOn = SystemWebViewEngine.shouldKeepWebViewScreenOn(
            isScreenActive = isScreenActive,
            isVideoPlaying = isVideoPlayingForScreenOn,
            isAudioOnlyPlaying = isAudioOnlyPlaying,
            isFullscreen = effectiveFullscreen,
            pageUrl = currentDisplayUrl
        )
    }

    LaunchedEffect(hostConfig.youtubeBackgroundPlayAllowed, webViewInstance, currentDisplayUrl) {
        val session = activeSession?.takeIf { !it.isDestroyed }
        val wv = webViewInstance?.takeIf { session != null } ?: return@LaunchedEffect
        if (session != null) {
            pool.syncKeepVisibleForSession(
                session = session,
                keepVisible = hostConfig.youtubeBackgroundPlayAllowed && session.lastKnownMediaPlaying
            )
        }
        runCatching {
            wv.evaluateJavascript(
                SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(hostConfig.youtubeBackgroundPlayAllowed),
                null
            )
        }
    }

    LaunchedEffect(mediaGrabberEnabled, mediaGrabberWishlist, mediaGrabberBlacklist, pageMediaSniffingEnabled, currentDisplayUrl, activeTabId) {
        if (!mediaGrabberEnabled || isMediaGrabberBlacklisted(currentDisplayUrl)) {
            pool.sniffedMediaByTab.remove(effectiveTabKey)
            pageMediaSheetItems = emptyList()
            activeSession?.lastAutoMediaScanUrl = null
            if (!mediaGrabberEnabled) showPageMediaSheet = false
        } else if (pageMediaSniffingEnabled && isMediaGrabberWishlisted(currentDisplayUrl) && hasPageCommitted) {
            runDomMediaScanForSession(
                wv = webViewInstance,
                tabKeySnapshot = effectiveTabKey,
                pageTitleSnapshot = pageTitle,
                targetUrlSnapshot = currentDisplayUrl,
                notifyIfWishlistFound = true
            )
        }
    }

    DisposableEffect(effectiveTabKey) {
        onDispose {
            val wv = webViewInstance
            if (wv != null && activeSession?.isDestroyed != true) {
                val finalScrollY = wv.scrollY.coerceAtLeast(0)
                if (finalScrollY > 0) {
                    latestOnTabScrollYChanged(effectiveTabKey, finalScrollY)
                }
            }
            pendingFilePathCallback?.onReceiveValue(null)
            pendingFilePathCallback = null
            pendingJsDialog?.result?.let { runCatching { it.cancel() } }
            pendingJsDialog = null
            activeSession?.pendingJsResult = null
            pendingHttpAuth?.handler?.let { runCatching { it.cancel() } }
            pendingHttpAuth = null
            activeSession?.pendingHttpAuthHandler = null
            customFullscreenView?.let {
                runCatching { customViewCallback?.onCustomViewHidden() }
            }
            customFullscreenView = null
            customViewCallback = null
            activeSession?.hostBridge?.let { bridge ->
                bridge.ui = null
                bridge.config = bridge.config.copy(activeTabId = "", isScreenActive = false)
            }
            val slot = webViewHostFrame
            wv?.let { view ->
                if (slot != null && view.parent === slot) {
                    runCatching { slot.removeView(view) }
                } else if (slot == null && (view.parent as? View)?.tag != BackgroundYouTubeMediaHost.KEEP_ALIVE_HOST_TAG) {
                    runCatching { (view.parent as? ViewGroup)?.removeView(view) }
                }
            }
            webViewHostFrame = null
        }
    }

    DisposableEffect(ownedPool) {
        onDispose {
            latestOnVideoFullscreenChange(false)
            latestOnVideoPlaybackChanged(false)
            latestOnSiteThemeColorChange(null)
            latestOnPageBgColorChange(null)
            ownedPool?.destroyAll()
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
            val blockedHost = runCatching { Uri.parse(targetUrl).host }.getOrNull() ?: securityDecision.matchedHost
            session?.apply {
                loadedUrl = targetUrl
                currentDisplayUrl = targetUrl
                isLoading = false
                hasPageCommitted = true
                pageError = null
                lastTlsError = null
                lastTlsCertificate = null
                progress = 0f
                blockedSecurityTarget = targetUrl to securityDecision
                pageUrlRef.set(targetUrl)
                pageHostRef.set(blockedHost)
            }
            onAdBlocked()
        } else {
            val hostParsed = runCatching { Uri.parse(targetUrl).host }.getOrNull()
            targetView?.visibility = View.VISIBLE
            blockedSecurityTarget = null
            blockedPopupNotice = null
            pageError = null
            rendererCrashMessage = null
            isRendererUnresponsive = false
            pendingUnresponsiveRenderer = null
            progress = 0f
            isLoading = true
            hasPageCommitted = false
            domVideoFullscreen = false
            isVideoPlayingForScreenOn = false
            isMediaPlayingForScreenOn = false
            currentDisplayUrl = targetUrl
            extractedDomSiteColorArgb = null
            session?.apply {
                clearBackForwardPending()
                clearPendingSslErrorHandler(cancel = true)
                loadedUrl = targetUrl
                currentDisplayUrl = targetUrl
                isLoading = true
                hasPageCommitted = false
                pageError = null
                lastTlsError = null
                lastTlsCertificate = null
                progress = 0f
                blockedSecurityTarget = null
                siteThemeColorArgb = null
                pageBackgroundColorArgb = null
                previewCapturedPageKey = null
                previewLockedForCurrentPage = false
                pendingBackForwardPreviewUpdate = false
                lastPreviewProgressCaptured = 0
                previewPendingProgress = 0
                previewRetryCount = 0
                resetPreviewSnapshotCycle()
                previewCaptureGeneration++
                lastCommittedUrlRef.set(null)
                pageUrlRef.set(targetUrl)
                pageHostRef.set(hostParsed)
            }
            targetView?.settings?.apply {
                allowFileAccess = SystemWebViewEngine.isLocalOfflineArchiveUrl(targetUrl)
                allowContentAccess = targetUrl.startsWith("content://", ignoreCase = true)
                cacheMode = if (isIncognitoMode) {
                    WebSettings.LOAD_NO_CACHE
                } else {
                    WebSettings.LOAD_DEFAULT
                }
            }
            onBarsVisibilityChange(true)
            SystemWebViewEngine.updateActivePageUrl(targetUrl)
            WebViewDnsResolver.prefetchUrlHostAsync(targetUrl, latestDnsProvider, latestCustomDns)
            if (YouTubeAdBlocker.isYouTubePage(targetUrl)) {
                SystemWebViewEngine.warmUpYouTubeHosts()
            }
            val preferredScheme = SystemWebViewEngine.resolvePreferredColorScheme(
                override = latestThemeOverride,
                forceDarkWeb = latestForceDark,
                browserIsDark = latestBrowserIsDark
            )
            session?.antiTrackingStrictEnabled = latestAntiTrackingStrict
            session?.dataSavingEnabled = latestDataSavingEnabled
            session?.preferredColorScheme = preferredScheme
            targetView?.let {
                SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                    it,
                    targetUrl,
                    latestAntiTrackingStrict,
                    preferredScheme,
                    latestDataSavingEnabled
                )
            }
        }
    }

    fun reloadOrLoadCurrent(wv: WebView?, session: TabWebViewSession?) {
        if (wv == null || session?.isDestroyed == true) return
        pageError = null
        isLoading = true
        progress = 0.08f
        session?.pageError = null
        session?.isLoading = true
        session?.progress = 0.08f
        session?.clearBackForwardPending()
        session?.pendingRestoreScrollY = 0
        session?.clearPendingSslErrorHandler(cancel = true)
        val desiredCacheMode = if (isIncognitoMode) {
            WebSettings.LOAD_NO_CACHE
        } else {
            WebSettings.LOAD_DEFAULT
        }
        if (wv.settings.cacheMode != desiredCacheMode) {
            wv.settings.cacheMode = desiredCacheMode
        }
        if (isBlankOrAboutBlank(wv.url)) {
            val fallback = currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) } ?: url
            if (!isBlankOrAboutBlank(fallback)) {
                navigateWebViewSafely(fallback, wv, session)
            }
        } else {
            wv.reload()
        }
    }

    fun prepareSmartBackForward(wv: WebView, session: TabWebViewSession?, delta: Int) {
        val currentPage = session?.pageUrlRef?.get() ?: currentDisplayUrl
        val currentScrollY = wv.scrollY.coerceAtLeast(0)
        val allowCacheForNav = !isIncognitoMode && (latestSmartCacheEnabled || delta == -1)
        if (!isIncognitoMode && currentPage.isNotBlank()) {
            val tabIdSnapshot = effectiveTabKey
            val appCtx = context.applicationContext ?: context
            SystemWebViewEngine.engineIoScope.launch(Dispatchers.IO) {
                SmartCacheManager.updateScrollPosition(appCtx, tabIdSnapshot, currentPage, currentScrollY)
            }
        }
        val targetKey = SmartCacheManager.peekBackForwardTargetUrlKey(wv, delta)
        val cachedEntry = if (allowCacheForNav && targetKey != null) {
            SmartCacheManager.getEntryForUrl(context, effectiveTabKey, targetKey)
        } else {
            null
        }
        latestOnInvalidateTabPreview(effectiveTabKey)
        session?.markBackForwardNavigationPending(
            targetUrlKey = targetKey,
            savedScrollY = cachedEntry?.scrollY ?: 0
        )
        if (allowCacheForNav) {
            wv.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
        }
    }

    LaunchedEffect(effectiveTabKey, tabNavId) {
        val session = activeSession ?: return@LaunchedEffect
        val wv = webViewInstance ?: return@LaunchedEffect
        val target = SystemWebViewEngine.upgradeToHttpsWithSiteFallback(url, httpsOnlyMode)
        if (!isBlankOrAboutBlank(target) && session.loadedNavId != tabNavId) {
            session.loadedNavId = tabNavId
            session.lastAttemptedNavId = tabNavId
            lastAttemptedNavId = tabNavId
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
            suggestionsBoundsInWindow = null
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(isLoading, hasPageCommitted, effectiveTabKey, tabNavId) {
        if (!hasPageCommitted && isLoading) {
            delay(4500L)
            hasPageCommitted = true
            activeSession?.hasPageCommitted = true
        }
    }

    LaunchedEffect(effectiveViewMode, activeSession) {
        val session = activeSession?.takeIf { !it.isDestroyed } ?: return@LaunchedEffect
        val wv = webViewInstance
        val effectiveDesktop = effectiveViewMode == com.example.model.BrowserViewMode.DESKTOP
        if (session.lastViewMode != effectiveViewMode || session.lastDesktopMode != effectiveDesktop) {
            session.lastViewMode = effectiveViewMode
            session.lastDesktopMode = effectiveDesktop
            if (wv != null && currentDisplayUrl.isNotBlank()) {
                val rewritten = if (effectiveDesktop) {
                    SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain(currentDisplayUrl)
                } else {
                    null
                }
                if (rewritten != null) {
                    navigateWebViewSafely(rewritten, wv, session)
                } else {
                    runCatching { reloadOrLoadCurrent(wv, session) }
                }
            }
        }
    }

    LaunchedEffect(webCommand) {
        val commandEntry = webCommand ?: return@LaunchedEffect
        val cmdTimestamp = commandEntry.first
        val cmd = commandEntry.second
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
                    pageError = null
                    reloadOrLoadCurrent(wv, session)
                }
                "hard_reload" -> {
                    pageError = null
                    if (wv != null && session != null) {
                        session.clearBackForwardPending()
                        wv.clearCache(false)
                        wv.reload()
                    }
                }
                "stop" -> {
                    wv?.stopLoading()
                    isLoading = false
                    hasPageCommitted = true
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
                            AppNotificationBus.show(
                                message = "Saved for offline reading",
                                durationMs = 3200L,
                                actionLabel = "View",
                                onAction = { latestOnOpenOfflinePages() }
                            )
                        } else {
                            AppNotificationBus.show("Unable to save page offline", isError = true)
                        }
                    }
                } else {
                    AppNotificationBus.show("Open an online page to save offline", isError = true)
                }
                "media_grab" -> {
                    if (!latestMediaGrabberEnabled) {
                        AppNotificationBus.show("Media Grabber is disabled in Settings", isError = true)
                    } else {
                        val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                        if (blacklisted) {
                            pool.sniffedMediaByTab.remove(effectiveTabKey)
                            pageMediaSheetItems = emptyList()
                        } else {
                            pageMediaSheetItems = pool.sniffedMediaByTab[effectiveTabKey].orEmpty()
                            if (latestPageMediaSniffingEnabled) {
                                refreshDomMediaScan()
                            }
                        }
                        showPageMediaSheet = true
                    }
                }
                "page_element" -> {
                    if (isZapperActive) stopZapperMode() else startZapperMode()
                }
                "scroll_to_top" -> {
                    (wv as? BackgroundCapableWebView)?.safeScrollToEdge(top = true, smooth = appTheme.isAnimationEnabled)
                        ?: if (appTheme.isAnimationEnabled && wv != null) {
                            wv.evaluateJavascript("window.scrollTo({top:0,behavior:'smooth'})", null)
                        } else {
                            wv?.scrollTo(0, 0)
                        }
                    onBarsVisibilityChange(true)
                }
                "scroll_to_bottom" -> {
                    (wv as? BackgroundCapableWebView)?.safeScrollToEdge(top = false, smooth = appTheme.isAnimationEnabled)
                        ?: wv?.pageDown(true)
                }
                "page_up" -> {
                    (wv as? BackgroundCapableWebView)?.safeScrollByPage(down = false) ?: wv?.pageUp(false)
                }
                "page_down" -> {
                    (wv as? BackgroundCapableWebView)?.safeScrollByPage(down = true) ?: wv?.pageDown(false)
                }
                "zoom_in" -> latestOnWebZoomChange((latestWebZoomPercent + 10).coerceIn(70, 150))
                "zoom_out" -> latestOnWebZoomChange((latestWebZoomPercent - 10).coerceIn(70, 150))
                "zoom_reset" -> latestOnWebZoomChange(100)
                "media_toggle_play" -> {
                    wv?.evaluateJavascript(SystemWebViewEngine.buildTogglePlayPauseMediaJs(), null)
                }
                "media_previous" -> {
                    wv?.evaluateJavascript(SystemWebViewEngine.buildPreviousMediaJs(), null)
                }
                "media_next" -> {
                    wv?.evaluateJavascript(SystemWebViewEngine.buildNextMediaJs(), null)
                }
            }
        }
        onWebCommandHandledWithId?.invoke(cmdTimestamp) ?: onWebCommandHandled()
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
        if (dismissZoomSignal > 0) {
            if (showZoomBar) {
                showZoomBar = false
            }
            if (isEditingUrl) {
                isEditingUrl = false
                onClearSuggestions()
                focusManager.clearFocus()
                keyboardController?.hide()
            }
        }
    }

    LaunchedEffect(effectiveWebZoomPercent, pinchToZoomEnabled, webViewInstance) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        runCatching {
            wv.evaluateJavascript(
                SystemWebViewEngine.buildWebZoomJs(effectiveWebZoomPercent, pinchToZoomEnabled),
                null
            )
        }
    }

    LaunchedEffect(textWrapEnabled, webViewInstance, activeTabId) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        runCatching {
            SystemWebViewEngine.applySettings(wv, runtimeConfig)
            activeSession?.hasInjectedTextWrapCss = textWrapEnabled
            wv.evaluateJavascript(SystemWebViewEngine.buildTextWrapJs(textWrapEnabled), null)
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

    LaunchedEffect(clearDataEvent?.first) {
        val event = clearDataEvent ?: return@LaunchedEffect
        val sel = event.second
        runCatching {
            pool.clearSelectiveData(
                context = context,
                clearHistory = sel.history,
                clearCache = sel.cache,
                clearCookies = sel.cookies,
                clearFormData = sel.formData,
                clearLocalStorage = sel.localStorage,
                clearHttpAuth = sel.httpAuth
            )
            if (activeSession?.isDestroyed != true) {
                if (sel.cache) webViewInstance?.clearCache(true)
                if (sel.history) webViewInstance?.clearHistory()
                if (sel.formData) webViewInstance?.clearFormData()
            }
        }
    }

    LaunchedEffect(forceDarkWeb, browserIsDark, effectiveWebpageThemeOverride, webViewInstance, activeTabId) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        val resolvedTheme = SystemWebViewEngine.resolveWebpageTheme(
            override = effectiveWebpageThemeOverride,
            forceDarkWeb = forceDarkWeb,
            browserIsDark = browserIsDark
        )
        activeSession?.preferredColorScheme = resolvedTheme.preferredColorScheme
        activeSession?.hasInjectedThemeCss = resolvedTheme.cssMode != WebpageCssThemeMode.NONE
        val tabKey = activeTabId.ifBlank { "default-single-tab" }
        runCatching {
            SystemWebViewEngine.applySettings(wv, runtimeConfig)
            wv.evaluateJavascript(SystemWebViewEngine.buildScanWebpageThemeJs()) { rawTheme ->
                if (activeSession?.isDestroyed != true) {
                    latestOnWebpageNativeThemeDetected(
                        tabKey,
                        SystemWebViewEngine.parseScannedWebpageIsDark(rawTheme)
                    )
                }
            }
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

    LaunchedEffect(
        antiTrackingStrictEnabled,
        dataSavingEnabled,
        saveLoginDetailsEnabled,
        mediaGrabberEnabled,
        pageMediaSniffingEnabled,
        isIncognitoMode,
        webViewInstance
    ) {
        val wv = webViewInstance?.takeIf { activeSession?.isDestroyed != true } ?: return@LaunchedEffect
        activeSession?.antiTrackingStrictEnabled = antiTrackingStrictEnabled
        activeSession?.dataSavingEnabled = dataSavingEnabled
        val loginCaptureEnabled = saveLoginDetailsEnabled && !isIncognitoMode
        runCatching {
            wv.evaluateJavascript(
                SystemWebViewEngine.buildRuntimeFlagsSyncJs(
                    antiTrackingStrict = antiTrackingStrictEnabled,
                    loginCaptureEnabled = loginCaptureEnabled,
                    dataSavingEnabled = dataSavingEnabled,
                    mediaSniffingEnabled = mediaGrabberEnabled && pageMediaSniffingEnabled
                ),
                null
            )
        }
        val matchingForSite = if (loginCaptureEnabled && currentDisplayUrl.isNotBlank()) {
            latestSavedLoginsForSite(currentDisplayUrl)
        } else {
            emptyList()
        }
        availableAutofillLogins = matchingForSite
        if (matchingForSite.isEmpty()) {
            autofillSuggestions = emptyList()
            autofillBarVisible = false
        }
        syncAutofillJsState(
            hasAutofill = matchingForSite.isNotEmpty(),
            barVisible = autofillBarVisible && matchingForSite.isNotEmpty(),
            dismissed = autofillBarDismissed,
            targetWv = wv
        )
    }

    var lastAppliedSiteRulesVersion by remember(effectiveTabKey) { mutableIntStateOf(siteRulesVersion) }
    LaunchedEffect(siteRulesVersion, currentDisplayUrl, webViewInstance) {
        val rulesChanged = siteRulesVersion != lastAppliedSiteRulesVersion
        lastAppliedSiteRulesVersion = siteRulesVersion
        applyCustomHiddenCssNow(webViewInstance, currentDisplayUrl, forceWhenEmpty = rulesChanged)
    }

    SideEffect {
        activeSession?.takeIf { !it.isDestroyed }?.let { session ->
            val bridge = session.hostBridge
            if (bridge == null) {
                session.hostBridge = TabWebViewHostBridge(
                    config = hostConfig,
                    persistent = persistentCallbacks,
                    ui = uiCallbacks
                )
            } else {
                bridge.config = hostConfig
                bridge.persistent = persistentCallbacks
                bridge.ui = uiCallbacks
            }
        }
    }

    val hasOverlayBackTarget = isVideoFullscreenActive || isZapperActive || isEditingUrl || showZoomBar || showFindInPage
    BackHandler(enabled = isScreenActive && hasOverlayBackTarget) {
        when {
            isVideoFullscreenActive -> {
                if (customFullscreenView != null) {
                    runCatching { customViewCallback?.onCustomViewHidden() }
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
                findQuery = ""
                findActiveMatchOrdinal = 0
                findTotalMatches = 0
                webViewInstance?.clearMatches()
            }
        }
    }

    val barColorAnimSpec = appTheme.barColorMotionSpec()
    val useSiteBarColor = activeSiteColorArgb != null && !appTheme.isIncognito
    val barBg = rememberThemeAwareColor(
        targetValue = if (useSiteBarColor) Color(activeSiteColorArgb!!) else appTheme.topBarBg,
        animationSpec = barColorAnimSpec,
        label = "address_bar_bg_color"
    )
    val pillBackdropBg = rememberThemeAwareColor(
        targetValue = if (appTheme.isIncognito) {
            appTheme.topBarBg
        } else {
            resolvePillAddressBarBackdropColor(
                pageBgColorArgb = activePageBgColorArgb,
                isDark = appTheme.isDark,
                fallback = appTheme.background
            )
        },
        animationSpec = barColorAnimSpec,
        label = "address_bar_pill_backdrop_color"
    )
    val hasSiteBarColor = useSiteBarColor
    val isLightSiteBar = activeSiteColorArgb?.let { SiteThemeColorExtractor.isLightColor(it) } ?: false
    val barPrimaryContentColor = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.onSurface
            isLightSiteBar -> Color(0xFF111827)
            else -> Color.White
        },
        animationSpec = barColorAnimSpec,
        label = "address_bar_primary_content_color"
    )
    val barSecondaryContentColor = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.onSurfaceVariant
            isLightSiteBar -> Color(0xFF374151)
            else -> Color.White.copy(alpha = 0.88f)
        },
        animationSpec = barColorAnimSpec,
        label = "address_bar_secondary_content_color"
    )
    val barAccentColor = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.primary
            isLightSiteBar -> Color(0xFF111827)
            else -> Color.White
        },
        animationSpec = barColorAnimSpec,
        label = "address_bar_accent_color"
    )
    val barBorder = rememberThemeAwareColor(
        targetValue = when {
            !hasSiteBarColor -> appTheme.topBarBorder
            isLightSiteBar -> Color.Black.copy(alpha = 0.12f)
            else -> Color.White.copy(alpha = 0.18f)
        },
        animationSpec = barColorAnimSpec,
        label = "address_bar_border_color"
    )
    val loadingBarColor = if (hasSiteBarColor) {
        Color(SiteThemeColorExtractor.resolveOppositeProgressColor(barBg.toArgb()))
    } else {
        appTheme.primary
    }
    val showTopAddressBar = !effectiveFullscreen && when {
        isFloatingPillOverWeb -> floatingPillVisible || isLoading || isEditingUrl || showMenu || showFindInPage || showZoomBar
        else -> !hideAddressBarOnScroll || areBarsVisible || isEditingUrl || showFindInPage || showZoomBar
    }
    val pinTopBarImmediately = isEditingUrl || showFindInPage || showZoomBar || (isFloatingPillOverWeb && showMenu)
    LaunchedEffect(
        isFloatingPillOverWeb,
        effectiveTabKey,
        currentDisplayUrl,
        addressBarPosition
    ) {
        if (isFloatingPillOverWeb) {
            floatingPillVisible = true
            floatingPillInteractionSeq++
        } else {
            floatingPillVisible = true
        }
    }
    LaunchedEffect(
        floatingPillInteractionSeq,
        isFloatingPillOverWeb,
        isScreenActive,
        isLoading,
        isEditingUrl,
        showMenu,
        showFindInPage,
        showZoomBar
    ) {
        if (!isFloatingPillOverWeb || !isScreenActive) return@LaunchedEffect
        if (isLoading || isEditingUrl || showMenu || showFindInPage || showZoomBar) {
            floatingPillVisible = true
            return@LaunchedEffect
        }
        floatingPillVisible = true
        delay(FLOATING_ADDRESS_BAR_AUTO_HIDE_MS)
        floatingPillVisible = false
    }
    LaunchedEffect(
        isFloatingPillOverWeb,
        floatingPillVisible,
        isLoading,
        pinTopBarImmediately,
        appTheme.isAnimationEnabled
    ) {
        if (!isFloatingPillOverWeb) {
            floatingPillVisibilityAnim.snapTo(1f)
            return@LaunchedEffect
        }
        val target = if (floatingPillVisible || isLoading || pinTopBarImmediately) 1f else 0f
        if (!appTheme.isAnimationEnabled || pinTopBarImmediately) {
            floatingPillVisibilityAnim.snapTo(target)
        } else if (floatingPillVisibilityAnim.value != target) {
            floatingPillVisibilityAnim.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = appTheme.scaledDuration(
                        baseMs = if (target > 0.5f) SCROLL_BAR_SHOW_ANIMATION_MS else SCROLL_BAR_HIDE_ANIMATION_MS,
                        minMs = 16
                    ),
                    easing = ScrollBarVisibilityEasing
                )
            )
        }
    }
    val topBarAnimDurationMs = appTheme.scaledDuration(
        baseMs = if (showTopAddressBar) SCROLL_BAR_SHOW_ANIMATION_MS else SCROLL_BAR_HIDE_ANIMATION_MS,
        minMs = 16
    )
    LaunchedEffect(
        showTopAddressBar,
        effectiveFullscreen,
        hideAddressBarOnScroll,
        pinTopBarImmediately,
        isFingerDraggingTopBar,
        appTheme.isAnimationEnabled
    ) {
        if (isFingerDraggingTopBar) return@LaunchedEffect
        val target = when {
            effectiveFullscreen -> 0f
            !hideAddressBarOnScroll -> 1f
            showTopAddressBar -> 1f
            else -> 0f
        }
        val startOverride = pendingTopBarStartFraction.floatValue
        pendingTopBarStartFraction.floatValue = Float.NaN
        if (!startOverride.isNaN()) {
            topBarScrollAnim.snapTo(startOverride)
        }
        if (!appTheme.isAnimationEnabled || (pinTopBarImmediately && showTopAddressBar) || !hideAddressBarOnScroll) {
            topBarScrollAnim.snapTo(target)
        } else if (topBarScrollAnim.value != target) {
            topBarScrollAnim.animateTo(
                targetValue = target,
                animationSpec = tween(
                    durationMillis = topBarAnimDurationMs,
                    easing = ScrollBarVisibilityEasing
                )
            )
        }
    }
    val topBarVisibilityProvider = remember(
        topBarScrollAnim,
        topBarDragFraction,
        pinTopBarImmediately,
        effectiveFullscreen,
        hideAddressBarOnScroll
    ) {
        {
            when {
                effectiveFullscreen -> 0f
                !hideAddressBarOnScroll -> 1f
                pinTopBarImmediately -> 1f
                !topBarDragFraction.floatValue.isNaN() -> topBarDragFraction.floatValue.coerceIn(0f, 1f)
                else -> topBarScrollAnim.value.coerceIn(0f, 1f)
            }
        }
    }
    val topHeaderHeightDp = with(density) { topHeaderHeightPx.toDp() }
    val headerTopOffsetPxProvider = remember(
        effectiveFullscreen,
        hideAddressBarOnScroll,
        pinTopBarImmediately,
        showTopAddressBar,
        topBarVisibilityProvider
    ) {
        {
            when {
                effectiveFullscreen -> 0
                !hideAddressBarOnScroll -> topHeaderHeightPx
                pinTopBarImmediately && showTopAddressBar -> topHeaderHeightPx
                else -> (topHeaderHeightPx * topBarVisibilityProvider()).roundToInt()
            }
        }
    }
    LaunchedEffect(
        isScreenActive,
        effectiveTabKey,
        hideAddressBarOnScroll,
        effectiveFullscreen,
        pinTopBarImmediately
    ) {
        if (!isScreenActive || !hideAddressBarOnScroll || effectiveFullscreen || pinTopBarImmediately) {
            isFingerDraggingTopBar = false
            frozenTopPaddingDuringDrag = null
            topBarDragFraction.floatValue = Float.NaN
            pendingTopBarStartFraction.floatValue = Float.NaN
        }
    }
    LaunchedEffect(effectiveTabKey) {
        isFingerDraggingTopBar = false
        frozenTopPaddingDuringDrag = null
        topBarDragFraction.floatValue = Float.NaN
        pendingTopBarStartFraction.floatValue = Float.NaN
    }
    val settledTopBarVisible by remember(
        effectiveFullscreen,
        hideAddressBarOnScroll,
        showTopAddressBar,
        pinTopBarImmediately
    ) {
        derivedStateOf {
            !effectiveFullscreen &&
                hideAddressBarOnScroll &&
                showTopAddressBar &&
                !isFingerDraggingTopBar &&
                topBarDragFraction.floatValue.isNaN() &&
                (pinTopBarImmediately || topBarScrollAnim.value >= 0.99f)
        }
    }
    val webViewTopPaddingPx = when {
        effectiveFullscreen -> 0
        isFloatingPillOverWeb -> 0
        !hideAddressBarOnScroll -> topHeaderHeightPx
        isFingerDraggingTopBar && frozenTopPaddingDuringDrag != null ->
            if (frozenTopPaddingDuringDrag == true) topHeaderHeightPx else 0
        settledTopBarVisible -> topHeaderHeightPx
        else -> 0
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
            .background(if (isVideoFullscreenActive) Color.Black else Color.Transparent)
            .onGloballyPositioned { screenRootCoords = it }
            .pointerInput(showZoomBar, isEditingUrl) {
                if (showZoomBar || isEditingUrl) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val down = event.changes.firstOrNull { it.pressed && !it.previousPressed }
                            if (down != null) {
                                val touchInWindow = screenRootCoords?.localToWindow(down.position)
                                if (showZoomBar) {
                                    val pillBounds = zoomPillBoundsInWindow
                                    if (pillBounds == null || touchInWindow == null || !pillBounds.contains(touchInWindow)) {
                                        showZoomBar = false
                                    }
                                }
                                if (isEditingUrl) {
                                    val headerBounds = addressHeaderBoundsInWindow
                                    val dropdownBounds = suggestionsBoundsInWindow
                                    val insideHeader = headerBounds != null && touchInWindow != null && headerBounds.contains(touchInWindow)
                                    val insideSuggestions = dropdownBounds != null && touchInWindow != null && dropdownBounds.contains(touchInWindow)
                                    if (headerBounds != null && touchInWindow != null && !insideHeader && !insideSuggestions) {
                                        isEditingUrl = false
                                        latestOnClearSuggestions()
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                    }
                                }
                            }
                        }
                    }
                }
            }
    ) {
        if (!isVideoFullscreenActive && showStatusBarSpacer) {
            val targetStatusBarBg = when {
                appTheme.usesPillAddressBar -> pillBackdropBg
                else -> barBg
            }
            val morphStatus = chromeMorphProgress.coerceIn(0f, 1f)
            val statusBarSpacerBg = if (morphStatus >= 0.999f) {
                targetStatusBarBg
            } else {
                androidx.compose.ui.graphics.lerp(appTheme.background, targetStatusBarBg, morphStatus)
            }
            val useStatusGradient = !hasSiteBarColor && appTheme.hasExplicitUiGradient && morphStatus >= 0.999f
            val statusGradientBrush = if (useStatusGradient) appTheme.uiGradientBarBrush else null
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .clipToBounds()
                    .then(
                        when {
                            appTheme.allowBlur -> Modifier
                            statusGradientBrush != null -> Modifier.background(statusGradientBrush)
                            else -> Modifier.background(statusBarSpacerBg)
                        }
                    )
                    .testTag("browser_status_bar_spacer")
            ) {
                if (appTheme.allowBlur) {
                    val frostedStatusBrush = if (useStatusGradient) {
                        appTheme.uiGradientFrostedBarBrush(enabled = true, alphaFactor = 0.90f)
                    } else {
                        null
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .browsonBackdropBlur(enabled = true, radius = 14.dp)
                            .then(
                                if (frostedStatusBrush != null) {
                                    Modifier.background(frostedStatusBrush)
                                } else {
                                    Modifier.background(statusBarSpacerBg.frostedSurface(enabled = true, alphaFactor = 0.90f))
                                }
                            )
                    )
                }
            }
        }

        val currentBottomOverlayDpForPill = if (isVideoFullscreenActive) {
            0.dp
        } else {
            with(density) { bottomOverlayHeightPx.coerceAtLeast(0).toDp() }
        }
        val imeBottomForPillDp = with(density) { WindowInsets.ime.getBottom(density).toDp() }
        val bottomPillAnchorDp = if (isEditingUrl) {
            maxOf(
                currentBottomOverlayDpForPill,
                (imeBottomForPillDp - parentBottomInsetDp).coerceAtLeast(0.dp)
            )
        } else {
            currentBottomOverlayDpForPill
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .background(if (isVideoFullscreenActive) Color.Black else Color.Transparent)
        ) {
            if (!effectiveFullscreen) {
                val isTopBarInteractive by remember(
                    showTopAddressBar,
                    isFloatingPillOverWeb,
                    floatingPillVisibilityAnim,
                    topBarVisibilityProvider
                ) {
                    derivedStateOf {
                        if (isFloatingPillOverWeb) {
                            showTopAddressBar || floatingPillVisibilityAnim.value > 0.01f
                        } else {
                            showTopAddressBar || topBarVisibilityProvider() > 0.01f
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(if (isFloatingPillAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                        .padding(
                            top = if (isFloatingPillOverWeb && !isFloatingPillAtBottom) 6.dp else 0.dp,
                            bottom = if (isFloatingPillAtBottom) bottomPillAnchorDp + 8.dp else 0.dp
                        )
                        .zIndex(10f)
                        .testTag(if (isFloatingPillAtBottom) "floating_address_bar_bottom_host" else "floating_address_bar_top_host")
                        .pointerInput(isFloatingPillOverWeb) {
                            if (isFloatingPillOverWeb) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                                        if (ev.changes.any { it.pressed }) {
                                            floatingPillInteractionSeq++
                                        }
                                    }
                                }
                            }
                        }
                        .onSizeChanged { size ->
                            if (size.height > 0) {
                                topHeaderHeightPx = size.height
                            }
                        }
                        .onGloballyPositioned { coords ->
                            addressHeaderBoundsInWindow = coords.boundsInWindow()
                        }
                        .graphicsLayer {
                            val visibility = when {
                                effectiveFullscreen -> 0f
                                isFloatingPillOverWeb -> if (pinTopBarImmediately) 1f else floatingPillVisibilityAnim.value.coerceIn(0f, 1f)
                                !hideAddressBarOnScroll -> 1f
                                pinTopBarImmediately && showTopAddressBar -> 1f
                                else -> topBarVisibilityProvider().coerceIn(0f, 1f)
                            }
                            val hiddenOffset = topHeaderHeightPx.toFloat() + if (isFloatingPillOverWeb) 24f * density.density else 0f
                            translationY = if (isFloatingPillAtBottom) {
                                hiddenOffset * (1f - visibility)
                            } else {
                                -hiddenOffset * (1f - visibility)
                            }
                            alpha = if (isTopBarInteractive && visibility > 0.01f) visibility else 0f
                        }
                        .then(if (!isTopBarInteractive) Modifier.clearAndSetSemantics { } else Modifier)
                ) {
                    BrowserHeaderBar(
                        currentDisplayUrl = currentDisplayUrl,
                        isEditingUrl = isEditingUrl,
                        editedUrlText = editedUrlText,
                        isLoading = isLoading,
                        showMenu = showMenu,
                        showFindInPage = showFindInPage,
                        findQuery = findQuery,
                        findActiveMatch = findActiveMatchOrdinal,
                        findTotalMatches = findTotalMatches,
                        clipboardPasteUrl = clipboardPasteUrl,
                        adBlockEnabled = adBlockEnabled,
                        dnsBlocksAds = dnsProvider.blocksAds,
                        hasSiteBarColor = hasSiteBarColor,
                        isLightSiteBar = isLightSiteBar,
                        barBg = barBg,
                        outerPillBg = pillBackdropBg,
                        floatingOverWeb = isFloatingPillOverWeb,
                        loadingProgressProvider = { progress },
                        chromeMorphProgress = chromeMorphProgress,
                        barPrimaryContentColor = barPrimaryContentColor,
                        barSecondaryContentColor = barSecondaryContentColor,
                        barAccentColor = barAccentColor,
                        barBorder = barBorder,
                        isIncognito = isIncognitoMode,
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
                                reloadOrLoadCurrent(webViewInstance, activeSession)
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
                                        AppNotificationBus.show(
                                            message = "Saved for offline reading",
                                            durationMs = 3200L,
                                            actionLabel = "View",
                                            onAction = { latestOnOpenOfflinePages() }
                                        )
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
                            if (it.isNotEmpty()) {
                                webViewInstance?.findAllAsync(it)
                            } else {
                                findActiveMatchOrdinal = 0
                                findTotalMatches = 0
                                webViewInstance?.clearMatches()
                            }
                        },
                        onFindNext = { forward -> webViewInstance?.findNext(forward) },
                        onCloseFind = {
                            showFindInPage = false
                            findQuery = ""
                            findActiveMatchOrdinal = 0
                            findTotalMatches = 0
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
                            if (!latestMediaGrabberEnabled) {
                                AppNotificationBus.show("Media Grabber is disabled in Settings", isError = true)
                            } else {
                                val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                                if (blacklisted) {
                                    pool.sniffedMediaByTab.remove(effectiveTabKey)
                                    pageMediaSheetItems = emptyList()
                                } else {
                                    pageMediaSheetItems = pool.sniffedMediaByTab[effectiveTabKey].orEmpty()
                                    if (latestPageMediaSniffingEnabled) {
                                        refreshDomMediaScan()
                                    }
                                }
                                showPageMediaSheet = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            val imeBottomInsetPx = WindowInsets.ime.getBottom(density)
            val imeBottomInsetDp = with(density) { imeBottomInsetPx.toDp() }
            val bottomOverlayDp = if (isVideoFullscreenActive) {
                0.dp
            } else {
                with(density) { bottomOverlayHeightPx.coerceAtLeast(0).toDp() }
            }
            val baseWebViewBottomPaddingDp = if (isVideoFullscreenActive) {
                0.dp
            } else {
                bottomOverlayDp
            }
            val isKeyboardOpenForPageInput = !isEditingUrl && imeBottomInsetPx > 0
            val fixedWebViewBottomPaddingDp = computeWebViewBottomPaddingDp(
                isVideoFullscreenActive = isVideoFullscreenActive,
                isEditingUrl = isEditingUrl,
                bottomOverlayDp = baseWebViewBottomPaddingDp,
                imeBottomInsetDp = imeBottomInsetDp,
                parentBottomInsetDp = parentBottomInsetDp
            )
            val overlayTopPaddingDp = with(density) { webViewTopPaddingPx.coerceAtLeast(0).toDp() }
            val webViewTopPaddingDp = overlayTopPaddingDp

            val currentIsVideoFullscreen by rememberUpdatedState(isVideoFullscreenActive)
            val currentIsKeyboardOpenForPageInput by rememberUpdatedState(isKeyboardOpenForPageInput)
            val currentBottomToolbarSlidePx by rememberUpdatedState(bottomToolbarSlidePx)
            val currentBottomToolbarSlidePxProvider by rememberUpdatedState(bottomToolbarSlidePxProvider)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = webViewTopPaddingDp, bottom = fixedWebViewBottomPaddingDp)
                    .clipToBounds()
                    .background(if (isVideoFullscreenActive) Color.Black else Color(webViewBgArgb))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = if (!effectiveFullscreen && !isFloatingPillOverWeb && hideAddressBarOnScroll) {
                                val barBottomPx = topHeaderHeightPx.toFloat() * topBarVisibilityProvider().coerceIn(0f, 1f)
                                barBottomPx - webViewTopPaddingPx.toFloat()
                            } else {
                                0f
                            }
                        }
                ) {
                key(effectiveTabKey, webViewRecreateKey) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize().testTag("system_webview_engine"),
                factory = { ctx ->
                    val slotFrame = FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                    webViewHostFrame = slotFrame
                    val session = pool.getOrCreate(effectiveTabKey, activityContext = ctx, isIncognito = isIncognitoMode) {
                        BackgroundCapableWebView(MutableContextWrapper(ctx))
                    }
                    val tabKeyForClient = effectiveTabKey
                    session.isIncognito = isIncognitoMode
                    (session.webView as? BackgroundCapableWebView)?.isIncognitoImeMode = isIncognitoMode
                    session.hostBridge = TabWebViewHostBridge(
                        config = hostConfig,
                        persistent = persistentCallbacks,
                        ui = uiCallbacks
                    )
                    session.webView.apply {
                        val inKeepAlive = (parent as? View)?.tag == BackgroundYouTubeMediaHost.KEEP_ALIVE_HOST_TAG
                        if (isScreenActive || !inKeepAlive) {
                            runCatching {
                                (parent as? ViewGroup)?.removeView(this)
                                slotFrame.addView(
                                    this,
                                    FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT
                                    )
                                )
                            }
                        }
                        setBackgroundColor(webViewBgArgb)
                        pool.syncKeepMediaPlayingFlags(
                            session = session,
                            keepPlaying = false,
                            autoHybridAudio = false
                        )
                        runCatching {
                            SystemWebViewEngine.buildYouTubeFastSyncJs(
                                session.currentDisplayUrl.ifBlank { currentDisplayUrl }
                            )?.let { evaluateJavascript(it, null) }
                        }
                        SystemWebViewEngine.applySettings(this, runtimeConfig)
                        SystemWebViewEngine.installServiceWorkerBlocker()
                        SystemWebViewEngine.installCoreDocumentStartScripts(this)
                        SystemWebViewEngine.installYouTubeDocumentStartScript(this)
                        SystemWebViewEngine.installMediaSnifferHooks(this)
                        settings.setSupportMultipleWindows(true)
                        settings.javaScriptCanOpenWindowsAutomatically = !shouldBlockPopups
                        session.lastAppliedConfig = runtimeConfig to true
                        session.lastAppliedBgArgb = webViewBgArgb
                        if (session.lastDesktopMode == null) {
                            session.lastDesktopMode = desktopMode
                        }
                        if (session.lastViewMode == null) {
                            session.lastViewMode = effectiveViewMode
                        }
                        (this as? BackgroundCapableWebView)?.onBrowserKeyShortcut = { keyEvent ->
                            val ctrlOrMeta = keyEvent.isCtrlPressed || keyEvent.isMetaPressed
                            val alt = keyEvent.isAltPressed
                            when (keyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_R -> if (ctrlOrMeta) {
                                    pageError = null
                                    if (keyEvent.isShiftPressed) {
                                        session.clearBackForwardPending()
                                        clearCache(false)
                                        reload()
                                    } else {
                                        reloadOrLoadCurrent(this, session)
                                    }
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_REFRESH -> {
                                    pageError = null
                                    reloadOrLoadCurrent(this, session)
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_F -> if (ctrlOrMeta) {
                                    showFindInPage = true
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_L -> if (ctrlOrMeta) {
                                    editedUrlText = currentDisplayUrl
                                    isEditingUrl = true
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_PLUS,
                                android.view.KeyEvent.KEYCODE_EQUALS,
                                android.view.KeyEvent.KEYCODE_NUMPAD_ADD -> if (ctrlOrMeta) {
                                    latestOnWebZoomChange((latestWebZoomPercent + 10).coerceIn(70, 150))
                                    showZoomBar = true
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_MINUS,
                                android.view.KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> if (ctrlOrMeta) {
                                    latestOnWebZoomChange((latestWebZoomPercent - 10).coerceIn(70, 150))
                                    showZoomBar = true
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_0,
                                android.view.KeyEvent.KEYCODE_NUMPAD_0 -> if (ctrlOrMeta) {
                                    latestOnWebZoomChange(100)
                                    showZoomBar = true
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_FORWARD -> {
                                    if (canGoForward()) {
                                        prepareSmartBackForward(this, session, +1)
                                        goForward()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> if (alt && canGoBack()) {
                                    prepareSmartBackForward(this, session, -1)
                                    goBack()
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> if (alt && canGoForward()) {
                                    prepareSmartBackForward(this, session, +1)
                                    goForward()
                                    true
                                } else {
                                    false
                                }
                                android.view.KeyEvent.KEYCODE_ESCAPE -> when {
                                    isLoading -> {
                                        stopLoading()
                                        isLoading = false
                                        hasPageCommitted = true
                                        true
                                    }
                                    showFindInPage -> {
                                        showFindInPage = false
                                        findQuery = ""
                                        findActiveMatchOrdinal = 0
                                        findTotalMatches = 0
                                        clearMatches()
                                        true
                                    }
                                    showZoomBar -> {
                                        showZoomBar = false
                                        true
                                    }
                                    else -> false
                                }
                                else -> false
                            }
                        }
                        WebViewSessionBinder.bindSession(
                            session = session,
                            tabKey = tabKeyForClient,
                            pool = pool,
                            fallbackContext = ctx
                        )
                        val pendingOomScrollY = pool.consumePendingOomReload(tabKeyForClient)
                        val isBackgroundOomRecreate = pendingOomScrollY != null
                        val isRendererCrashRecreate = isBackgroundOomRecreate || (webViewRecreateKey > 0 && lastAttemptedNavId == tabNavId)
                        val candidateStartUrl = if (isRendererCrashRecreate) {
                            currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) } ?: url
                        } else {
                            url.takeUnless { isBlankOrAboutBlank(it) } ?: currentDisplayUrl
                        }
                        val startUrl = SystemWebViewEngine.upgradeToHttpsWithSiteFallback(candidateStartUrl, httpsOnlyMode)
                        val isPendingPopupNav = session.initialPopupNavPending
                        val alreadyLoaded = !isBackgroundOomRecreate &&
                            (isPendingPopupNav ||
                                (session.loadedNavId == tabNavId &&
                                    (this.url?.let { !isBlankOrAboutBlank(it) } == true || !isBlankOrAboutBlank(session.loadedUrl))))
                        if (isPendingPopupNav) {
                            session.initialPopupNavPending = false
                            session.loadedNavId = tabNavId
                            session.lastAttemptedNavId = tabNavId
                            lastAttemptedNavId = tabNavId
                        }
                        if (alreadyLoaded && !session.wasStoppedBeforeCommit) {
                            val restoredUrl = session.currentDisplayUrl.takeUnless { isBlankOrAboutBlank(it) }
                                ?: this.url?.takeUnless { isBlankOrAboutBlank(it) }
                                ?: startUrl
                            val restoredTitle = session.pageTitle.takeUnless { isBlankOrAboutBlank(it) }
                                ?: this.title?.takeUnless { isBlankOrAboutBlank(it) }
                                ?: restoredUrl
                            pool.markForegroundAttached(session)
                            lastAttemptedNavId = tabNavId
                            session.lastAttemptedNavId = tabNavId
                            session.pageUrlRef.set(restoredUrl)
                            session.pageHostRef.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                            session.lastCommittedUrlRef.set(restoredUrl)
                            currentDisplayUrl = restoredUrl
                            pageTitle = restoredTitle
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
                            extractedPageBgColorArgb = session.pageBackgroundColorArgb
                            currentCommittedTabId.set(tabKeyForClient)
                            post {
                                if (!session.isDestroyed) {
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
                            pool.markForegroundAttached(session)
                            session.wasStoppedBeforeCommit = false
                            session.loadedNavId = tabNavId
                            session.lastAttemptedNavId = tabNavId
                            lastAttemptedNavId = tabNavId
                            session.lastDesktopMode = desktopMode
                            session.lastViewMode = effectiveViewMode
                            val targetRestoreScrollY = when {
                                pendingOomScrollY != null && pendingOomScrollY > 0 -> pendingOomScrollY
                                rendererCrashRestoreScrollY > 0 -> rendererCrashRestoreScrollY
                                else -> latestSavedScrollY
                            }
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
                                session.lastTlsError = null
                                session.lastTlsCertificate = null
                                session.blockedSecurityTarget = null
                                session.pageUrlRef.set(restoredUrl)
                                session.pageHostRef.set(runCatching { Uri.parse(restoredUrl).host }.getOrNull())
                                session.lastCommittedUrlRef.set(restoredUrl)
                                currentDisplayUrl = restoredUrl
                                pageTitle = restoredTitle
                                progress = 1f
                                isLoading = false
                                hasPageCommitted = true
                                pageError = null
                                blockedSecurityTarget = null
                                visibility = View.VISIBLE
                                currentCommittedTabId.set(tabKeyForClient)
                                if (targetRestoreScrollY > 0) {
                                    val forceScrollRestore = (pendingOomScrollY != null && pendingOomScrollY > 0) ||
                                        rendererCrashRestoreScrollY > 0
                                    rendererCrashRestoreScrollY = 0
                                    post {
                                        if (!session.isDestroyed && (forceScrollRestore || scrollY < 4)) {
                                            scrollTo(0, targetRestoreScrollY)
                                        }
                                    }
                                }
                                post {
                                    if (!session.isDestroyed) {
                                        dispatchNavigationUpdate(tabKeyForClient, restoredUrl, restoredTitle, canGoBack(), canGoForward(), false)
                                    }
                                }
                            } else if (!isBlankOrAboutBlank(startUrl)) {
                                if (targetRestoreScrollY > 0 && session.pendingRestoreScrollY == 0) {
                                    session.pendingRestoreScrollY = targetRestoreScrollY
                                    rendererCrashRestoreScrollY = 0
                                }
                                navigateWebViewSafely(startUrl, this, session)
                            }
                        }
                        activeSession = session
                        webViewInstance = this
                    }
                    slotFrame
                },
                update = { slotFrame ->
                    val session = activeSession?.takeIf { !it.isDestroyed } ?: return@AndroidView
                    val webView = session.webView
                    if (isScreenActive && webView.parent !== slotFrame) {
                        runCatching {
                            (webView.parent as? ViewGroup)?.removeView(webView)
                            slotFrame.addView(
                                webView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                    val shouldHideWebView = pageError != null || blockedSecurityTarget != null || rendererCrashMessage != null
                    val desiredVisibility = if (shouldHideWebView) View.INVISIBLE else View.VISIBLE
                    if (webView.visibility != desiredVisibility) {
                        webView.visibility = desiredVisibility
                    }
                    if (session.lastAppliedBgArgb != webViewBgArgb) {
                        session.lastAppliedBgArgb = webViewBgArgb
                        webView.setBackgroundColor(webViewBgArgb)
                    }
                    val prevConfig = session.lastAppliedConfig
                    if (prevConfig == null || !prevConfig.second || prevConfig.first != runtimeConfig) {
                        session.lastAppliedConfig = runtimeConfig to true
                        SystemWebViewEngine.applySettings(webView, runtimeConfig)
                        webView.settings.setSupportMultipleWindows(true)
                    }
                    val allowAutoPopups = !shouldBlockPopups
                    if (webView.settings.javaScriptCanOpenWindowsAutomatically != allowAutoPopups) {
                        webView.settings.javaScriptCanOpenWindowsAutomatically = allowAutoPopups
                    }
                },
                onRelease = { slotFrame ->
                    runCatching { slotFrame.removeAllViews() }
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
                    readyThresholdPx = (73.92f * density.density).coerceAtLeast(110.88f),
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
                val sslHost = activeSession?.pendingSslErrorHost
                BrowserPageErrorOverlay(
                    errMsg = errMsg,
                    certificateSummary = extractSslCertificateSummary(
                        certificate = activeSession?.lastTlsCertificate ?: webViewInstance?.certificate,
                        lastTlsError = activeSession?.lastTlsError
                    ),
                    canProceedUnsafeSsl = activeSession?.pendingSslErrorHandler != null && !sslHost.isNullOrBlank(),
                    onProceedUnsafeSsl = {
                        val handler = activeSession?.pendingSslErrorHandler
                        val hostToAllow = activeSession?.pendingSslErrorHost
                        val certFingerprint = ContentBlockerEngine.computeSslCertificateFingerprint(
                            activeSession?.lastTlsCertificate ?: webViewInstance?.certificate
                        )
                        if (!hostToAllow.isNullOrBlank()) {
                            ContentBlockerEngine.allowSslForTab(effectiveTabKey, hostToAllow, certFingerprint)
                        }
                        activeSession?.clearPendingSslErrorHandler(cancel = false)
                        pageError = null
                        activeSession?.pageError = null
                        activeSession?.lastTlsError = null
                        activeSession?.lastTlsCertificate = null
                        webViewInstance?.visibility = View.VISIBLE
                        if (handler != null) {
                            isLoading = true
                            hasPageCommitted = false
                            progress = 0.1f
                            runCatching { handler.proceed() }.onFailure {
                                reloadOrLoadCurrent(webViewInstance, activeSession)
                            }
                        } else {
                            reloadOrLoadCurrent(webViewInstance, activeSession)
                        }
                    },
                    onRetry = {
                        activeSession?.clearPendingSslErrorHandler(cancel = true)
                        pageError = null
                        activeSession?.pageError = null
                        activeSession?.lastTlsError = null
                        activeSession?.lastTlsCertificate = null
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

            rendererCrashMessage?.let { crashMsg ->
                BrowserRendererCrashBanner(
                    message = crashMsg,
                    url = currentDisplayUrl,
                    onReloadTab = {
                        rendererCrashMessage = null
                        pageError = null
                        hasPageCommitted = false
                        isLoading = true
                        progress = 0.05f
                        pool.remove(effectiveTabKey)
                        webViewInstance = null
                        activeSession = null
                        webViewRecreateKey++
                    },
                    onDismiss = {
                        rendererCrashMessage = null
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(11f)
                )
            }

            if (isRendererUnresponsive && rendererCrashMessage == null) {
                BrowserRendererUnresponsiveBanner(
                    url = currentDisplayUrl,
                    onWait = {
                        isRendererUnresponsive = false
                    },
                    onReloadTab = {
                        val lastScroll = (webViewInstance?.scrollY ?: activeSession?.lastReportedScrollY ?: 0)
                            .coerceAtLeast(latestSavedScrollY)
                        rendererCrashRestoreScrollY = lastScroll
                        val targetRenderer = pendingUnresponsiveRenderer ?: activeSession?.pendingUnresponsiveRenderer
                        pendingUnresponsiveRenderer = null
                        isRendererUnresponsive = false
                        rendererCrashMessage = null
                        pageError = null
                        hasPageCommitted = false
                        isLoading = true
                        progress = 0.05f
                        val terminated = SystemWebViewEngine.terminateUnresponsiveRenderer(targetRenderer)
                        if (!terminated) {
                            pool.remove(effectiveTabKey)
                            webViewInstance = null
                            activeSession = null
                            webViewRecreateKey++
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .zIndex(11f)
                )
            }

            val hasAutofillBar = !isIncognitoMode &&
                !autofillBarDismissed &&
                autofillBarVisible &&
                autofillSuggestions.isNotEmpty() &&
                !effectiveFullscreen &&
                pageError == null &&
                blockedSecurityTarget == null
            if (hasAutofillBar) {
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
                        autofillBarVisible = false
                        autofillBarDismissed = true
                        hideSoftKeyboardForWebView(wv)
                    },
                    onUseKeyboard = {
                        val wv = webViewInstance
                        autofillBarVisible = false
                        autofillBarDismissed = true
                        syncAutofillJsState(
                            hasAutofill = availableAutofillLogins.isNotEmpty(),
                            barVisible = false,
                            dismissed = true,
                            targetWv = wv
                        )
                        if (wv != null && activeSession?.isDestroyed != true) {
                            runCatching {
                                wv.evaluateJavascript(WebLoginScripts.buildFocusLastLoginFieldJs()) {
                                    showSoftKeyboardForWebView(wv)
                                }
                            }
                        }
                    },
                    onDismiss = {
                        autofillBarVisible = false
                        autofillBarDismissed = true
                        syncAutofillJsState(
                            hasAutofill = availableAutofillLogins.isNotEmpty(),
                            barVisible = false,
                            dismissed = true
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .zIndex(6f)
                )
            }

            val bottomPillOverlayClearance = if (isFloatingPillAtBottom && (floatingPillVisible || isLoading || pinTopBarImmediately)) {
                currentBottomOverlayDpForPill + topHeaderHeightDp + 12.dp
            } else {
                0.dp
            }
            val popupPillBottomPadding = (if (hasAutofillBar) 68.dp else 4.dp) + bottomPillOverlayClearance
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
                                webViewInstance?.let {
                                    SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                        it,
                                        target,
                                        latestAntiTrackingStrict,
                                        SystemWebViewEngine.resolvePreferredColorScheme(
                                            override = latestThemeOverride,
                                            forceDarkWeb = latestForceDark,
                                            browserIsDark = latestBrowserIsDark
                                        ),
                                        latestDataSavingEnabled
                                    )
                                }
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
                            runCatching { customViewCallback?.onCustomViewHidden() }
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
                    .align(if (isFloatingPillAtBottom) Alignment.BottomCenter else Alignment.TopCenter)
                    .padding(
                        top = if (isFloatingPillAtBottom) 0.dp else topHeaderHeightDp + if (isFloatingPillOverWeb) 12.dp else 6.dp,
                        bottom = if (isFloatingPillAtBottom) bottomPillAnchorDp + topHeaderHeightDp + 14.dp else 0.dp,
                        start = 12.dp,
                        end = 12.dp
                    )
                    .zIndex(20f)
                    .onGloballyPositioned { coords ->
                        suggestionsBoundsInWindow = if (visibleBrowserSuggestions.isNotEmpty()) {
                            coords.boundsInWindow()
                        } else {
                            null
                        }
                    }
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
                    reloadOrLoadCurrent(webViewInstance, activeSession)
                }
            },
            onClearSiteData = {
                SystemWebViewEngine.clearSiteDataForOrigin(
                    domain = shieldHost,
                    isIncognito = isIncognitoMode,
                    clearCookies = true,
                    clearStorage = true,
                    clearGeolocation = true
                )
                AppNotificationBus.show("Cleared site data for $shieldHost")
                showProtectionDialog = false
                reloadOrLoadCurrent(webViewInstance, activeSession)
            },
            onClearCookiesOnly = {
                SystemWebViewEngine.clearSiteDataForOrigin(
                    domain = shieldHost,
                    isIncognito = isIncognitoMode,
                    clearCookies = true,
                    clearStorage = false,
                    clearGeolocation = false
                )
                AppNotificationBus.show("Cleared cookies for $shieldHost")
                reloadOrLoadCurrent(webViewInstance, activeSession)
            },
            onClearStorageOnly = {
                SystemWebViewEngine.clearSiteDataForOrigin(
                    domain = shieldHost,
                    isIncognito = isIncognitoMode,
                    clearCookies = false,
                    clearStorage = true,
                    clearGeolocation = false
                )
                AppNotificationBus.show("Cleared storage for $shieldHost")
                reloadOrLoadCurrent(webViewInstance, activeSession)
            },
            onResetPermissionsOnly = {
                if (shieldHost.isNotBlank()) {
                    onUpdateSiteRule(shieldHost) { rule ->
                        rule.copy(
                            cameraAllowed = null,
                            micAllowed = null,
                            locationAllowed = null,
                            cookiesAllowed = null,
                            thirdPartyCookiesAllowed = null,
                            popupsAllowed = null,
                            autoplayAllowed = null,
                            protectedMediaAllowed = null,
                            allowHttpFallback = null
                        )
                    }
                    SystemWebViewEngine.clearSiteDataForOrigin(
                        domain = shieldHost,
                        isIncognito = isIncognitoMode,
                        clearCookies = false,
                        clearStorage = false,
                        clearGeolocation = true
                    )
                    AppNotificationBus.show("Reset permissions for $shieldHost")
                    reloadOrLoadCurrent(webViewInstance, activeSession)
                }
            },
            onDnsProviderChange = {
                onDnsProviderChange(it)
                reloadOrLoadCurrent(webViewInstance, activeSession)
            },
            onSelectCustomDns = {
                onSelectCustomDns(it)
                reloadOrLoadCurrent(webViewInstance, activeSession)
            },
            onOpenPrivacyDashboard = {
                showProtectionDialog = false
                onOpenPrivacyDashboard()
            },
            onDismiss = { showProtectionDialog = false },
            certificateSummary = extractSslCertificateSummary(
                certificate = activeSession?.lastTlsCertificate ?: webViewInstance?.certificate,
                lastTlsError = activeSession?.lastTlsError
            ),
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
        val probeUrlsKey = remember(pageMediaSheetItems) {
            pageMediaSheetItems.joinToString("|") { "${it.url}@${it.refererUrl.orEmpty()}" }
        }
        LaunchedEffect(showPageMediaSheet, currentIsBlacklisted, probeUrlsKey, effectiveTabKey) {
            if (currentIsBlacklisted) return@LaunchedEffect
            val cachedUpdates = mutableMapOf<String, SniffedMediaItem>()
            pageMediaSheetItems.forEach { item ->
                val cached = PageMediaSniffer.getCachedMetadata(item.url)
                if (cached != null) {
                    val useCachedManifest = cached.hasManifestMetadata && !item.hasManifestMetadata
                    val mergedQuals = if (useCachedManifest && cached.availableQualities.isNotEmpty()) {
                        cached.availableQualities
                    } else {
                        (item.availableQualities + cached.availableQualities).distinct()
                    }
                    cachedUpdates[item.url] = item.copy(
                        kind = cached.kind,
                        isLiveStream = cached.isLiveStream,
                        isDrmProtected = item.isDrmProtected || cached.isDrmProtected,
                        sizeBytes = item.sizeBytes ?: cached.sizeBytes,
                        estimatedSizeBytes = if (useCachedManifest && cached.estimatedSizeBytes != null) {
                            cached.estimatedSizeBytes
                        } else {
                            item.estimatedSizeBytes ?: cached.estimatedSizeBytes
                        },
                        durationSeconds = if (useCachedManifest && cached.durationSeconds > 0.0) {
                            cached.durationSeconds
                        } else if (item.durationSeconds > 0.0) {
                            item.durationSeconds
                        } else {
                            cached.durationSeconds
                        },
                        availableQualities = mergedQuals,
                        qualityLabel = if (useCachedManifest && !cached.qualityLabel.isNullOrBlank()) {
                            cached.qualityLabel
                        } else {
                            item.qualityLabel ?: cached.qualityLabel
                        },
                        audioLanguage = if (useCachedManifest && !cached.audioLanguage.isNullOrBlank()) {
                            cached.audioLanguage
                        } else {
                            item.audioLanguage ?: cached.audioLanguage
                        },
                        mimeHint = item.mimeHint ?: cached.mimeHint,
                        refererUrl = item.refererUrl ?: cached.refererUrl,
                        codecHint = if (useCachedManifest && !cached.codecHint.isNullOrBlank()) {
                            cached.codecHint
                        } else {
                            item.codecHint ?: cached.codecHint
                        },
                        bitrateBps = if (useCachedManifest && (cached.bitrateBps ?: 0L) > 0L) {
                            cached.bitrateBps
                        } else {
                            item.bitrateBps?.takeIf { it > 0L } ?: cached.bitrateBps
                        },
                        audioDetails = if (useCachedManifest && !cached.audioDetails.isNullOrBlank()) {
                            cached.audioDetails
                        } else {
                            item.audioDetails ?: cached.audioDetails
                        },
                        frameRate = if (useCachedManifest && cached.frameRate > 0.0) {
                            cached.frameRate
                        } else if (item.frameRate > 0.0) {
                            item.frameRate
                        } else {
                            cached.frameRate
                        },
                        formatLabel = item.formatLabel ?: cached.formatLabel,
                        hasManifestMetadata = item.hasManifestMetadata || cached.hasManifestMetadata,
                        isMetadataLoading = false
                    )
                }
            }
            if (cachedUpdates.isNotEmpty()) {
                pageMediaSheetItems = pageMediaSheetItems.map { cachedUpdates[it.url] ?: it }
            }
            val itemsToProbe = pageMediaSheetItems.filter { item ->
                val cached = PageMediaSniffer.getCachedMetadata(item.url)
                val needsStreamManifest = item.kind == SniffedMediaKind.STREAM &&
                    (!item.hasManifestMetadata || item.durationSeconds <= 0.0 || item.formatLabel.isNullOrBlank())
                (item.url.startsWith("http://", ignoreCase = true) ||
                    item.url.startsWith("https://", ignoreCase = true)) &&
                    cached == null &&
                    !PageMediaSniffer.isProbeRecentlyFailed(item.url) &&
                    (item.sizeBytes == null ||
                        item.qualityLabel == null ||
                        item.audioLanguage == null ||
                        needsStreamManifest)
            }
            if (itemsToProbe.isEmpty()) return@LaunchedEffect
            val remainingLoading = itemsToProbe.map { it.url }.toMutableSet()
            pageMediaSheetItems = pageMediaSheetItems.map { item ->
                if (item.url in remainingLoading) item.copy(isMetadataLoading = true) else item
            }
            val ua = webViewInstance?.settings?.userAgentString
            val pageRef = currentDisplayUrl
            val cookieMgr = if (!isIncognitoMode) runCatching { CookieManager.getInstance() }.getOrNull() else null
            itemsToProbe.forEach { target ->
                launch {
                    val effectiveReferer = target.refererUrl?.takeIf {
                        it.startsWith("http://", ignoreCase = true) ||
                            it.startsWith("https://", ignoreCase = true)
                    } ?: pageRef
                    val enriched = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        val cookieHeader = cookieMgr?.let { cm ->
                            runCatching {
                                val cTarget = cm.getCookie(target.url).orEmpty()
                                val sameSiteRef = PageMediaSniffer.sameSiteCookieAllowed(target.url, effectiveReferer)
                                val cRef = if (sameSiteRef) cm.getCookie(effectiveReferer).orEmpty() else ""
                                when {
                                    cTarget.isNotBlank() && cRef.isNotBlank() && cTarget != cRef -> "$cTarget; $cRef"
                                    cTarget.isNotBlank() -> cTarget
                                    else -> cRef
                                }.ifBlank { null }
                            }.getOrNull()
                        }
                        PageMediaSniffer.probeMediaMetadata(
                            item = target,
                            pageUrl = effectiveReferer,
                            userAgent = ua,
                            cookieHeader = cookieHeader
                        )
                    }
                    remainingLoading.remove(target.url)
                    val merged = pool.sniffedMediaByTab.compute(effectiveTabKey) { _, existing ->
                        val base = existing.orEmpty()
                        if (base.any { it.url == enriched.url }) {
                            PageMediaSniffer.mergeMediaLists(base, listOf(enriched))
                        } else {
                            base
                        }
                    }.orEmpty()
                    pageMediaSheetItems = merged.map { current ->
                        when {
                            current.url == enriched.url -> {
                                val useEnrichedManifest = enriched.hasManifestMetadata
                                current.copy(
                                    title = PageMediaSniffer.pickBestMediaTitle(
                                        existing = current.title,
                                        candidate = enriched.title,
                                        mediaUrl = current.url,
                                        pageUrl = current.refererUrl ?: currentDisplayUrl
                                    ).ifBlank { current.title },
                                    kind = enriched.kind,
                                    isLiveStream = enriched.isLiveStream,
                                    isDrmProtected = current.isDrmProtected || enriched.isDrmProtected,
                                    sizeBytes = enriched.sizeBytes ?: current.sizeBytes,
                                    estimatedSizeBytes = if (useEnrichedManifest && enriched.estimatedSizeBytes != null) {
                                        enriched.estimatedSizeBytes
                                    } else {
                                        current.estimatedSizeBytes ?: enriched.estimatedSizeBytes
                                    },
                                    durationSeconds = if (useEnrichedManifest && enriched.durationSeconds > 0.0) {
                                        enriched.durationSeconds
                                    } else if (enriched.durationSeconds > 0.0) {
                                        enriched.durationSeconds
                                    } else {
                                        current.durationSeconds
                                    },
                                    availableQualities = if (useEnrichedManifest && enriched.availableQualities.isNotEmpty()) {
                                        enriched.availableQualities
                                    } else {
                                        (enriched.availableQualities + current.availableQualities).distinct()
                                    },
                                    qualityLabel = if (useEnrichedManifest && !enriched.qualityLabel.isNullOrBlank()) {
                                        enriched.qualityLabel
                                    } else {
                                        current.qualityLabel ?: enriched.qualityLabel
                                    },
                                    audioLanguage = if (useEnrichedManifest && !enriched.audioLanguage.isNullOrBlank()) {
                                        enriched.audioLanguage
                                    } else {
                                        current.audioLanguage ?: enriched.audioLanguage
                                    },
                                    codecHint = if (useEnrichedManifest && !enriched.codecHint.isNullOrBlank()) {
                                        enriched.codecHint
                                    } else {
                                        current.codecHint ?: enriched.codecHint
                                    },
                                    bitrateBps = if (useEnrichedManifest && (enriched.bitrateBps ?: 0L) > 0L) {
                                        enriched.bitrateBps
                                    } else {
                                        enriched.bitrateBps?.takeIf { it > 0L } ?: current.bitrateBps
                                    },
                                    audioDetails = if (useEnrichedManifest && !enriched.audioDetails.isNullOrBlank()) {
                                        enriched.audioDetails
                                    } else {
                                        current.audioDetails ?: enriched.audioDetails
                                    },
                                    frameRate = if (useEnrichedManifest && enriched.frameRate > 0.0) {
                                        enriched.frameRate
                                    } else if (enriched.frameRate > 0.0) {
                                        enriched.frameRate
                                    } else {
                                        current.frameRate
                                    },
                                    formatLabel = current.formatLabel ?: enriched.formatLabel,
                                    hasManifestMetadata = current.hasManifestMetadata || enriched.hasManifestMetadata,
                                    isPlaying = current.isPlaying || enriched.isPlaying,
                                    isMetadataLoading = false
                                )
                            }
                            current.url in remainingLoading -> current.copy(isMetadataLoading = true)
                            else -> current
                        }
                    }.filterNot {
                        PageMediaSniffer.isBelowMinVisibleSize(
                            it,
                            PageMediaSniffer.minVisibleBytesForFilter(latestMediaFilterConfig)
                        )
                    }
                }
            }
        }
        PageMediaSheet(
            host = mediaHost,
            items = if (currentIsBlacklisted) emptyList() else pageMediaSheetItems,
            mediaFilterConfig = mediaFilterConfig,
            isWishlisted = currentIsWishlisted,
            isBlacklisted = currentIsBlacklisted,
            onToggleWishlist = if (mediaHost.isNotBlank()) {
                {
                    if (currentIsWishlisted) {
                        onRemoveMediaGrabberWishlistSite(mediaHost)
                    } else {
                        onAddMediaGrabberWishlistSite(mediaHost)
                        if (latestPageMediaSniffingEnabled) {
                            runDomMediaScanForSession(
                                wv = webViewInstance,
                                tabKeySnapshot = effectiveTabKey,
                                pageTitleSnapshot = pageTitle,
                                targetUrlSnapshot = currentDisplayUrl,
                                notifyIfWishlistFound = false
                            )
                        }
                    }
                }
            } else null,
            onToggleBlacklist = if (mediaHost.isNotBlank()) {
                {
                    if (currentIsBlacklisted) {
                        onRemoveMediaGrabberBlacklistSite(mediaHost)
                        if (latestPageMediaSniffingEnabled) {
                            refreshDomMediaScan()
                        }
                    } else {
                        onAddMediaGrabberBlacklistSite(mediaHost)
                        pool.sniffedMediaByTab.remove(effectiveTabKey)
                        pageMediaSheetItems = emptyList()
                    }
                }
            } else null,
            onRescan = {
                pool.sniffedMediaByTab.remove(effectiveTabKey)
                pageMediaSheetItems = emptyList()
                activeSession?.lastAutoMediaScanUrl = null
                if (!isMediaGrabberBlacklisted(currentDisplayUrl)) {
                    refreshDomMediaScan(resetJsState = true)
                }
            },
            onDownloadItem = { item ->
                val isStreamHint = item.isLiveStream || item.kind == SniffedMediaKind.STREAM
                val preferredTitle = PageMediaSniffer.resolveBestMediaTitle(
                    item = item,
                    pageTitle = pageTitle,
                    pageUrl = currentDisplayUrl
                )
                val scannedThumb = item.thumbnailUrl?.takeIf {
                    it.startsWith("http://", true) || it.startsWith("https://", true)
                }
                triggerMediaGrabberDownloadWithPoster(
                    mediaUrl = item.url,
                    suggestedMime = item.mimeHint,
                    refererUrl = item.refererUrl,
                    suggestedTitle = preferredTitle,
                    isStreamHint = isStreamHint,
                    scannedThumb = scannedThumb
                )
                showPageMediaSheet = false
            },
            onClearItems = {
                pool.sniffedMediaByTab.remove(effectiveTabKey)
                pageMediaSheetItems = emptyList()
            },
            onOpenInNewTab = { item ->
                latestOnOpenUrlInNewTab(item.url, isIncognitoMode)
            },
            onCopyUrl = { label, copiedUrl ->
                clipboardManager.setText(AnnotatedString(copiedUrl))
                AppNotificationBus.show("$label copied")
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
                val bgHandler = latestOnOpenUrlInBackgroundTab
                if (bgHandler != null) {
                    bgHandler(targetUrl, isIncognitoMode)
                } else {
                    latestOnOpenUrlInNewTab(targetUrl, isIncognitoMode)
                }
                AppNotificationBus.show("Opened in background tab")
            },
            onOpenInPrivateTab = { targetUrl ->
                val bgHandler = latestOnOpenUrlInBackgroundTab
                if (bgHandler != null) {
                    bgHandler(targetUrl, true)
                } else {
                    latestOnOpenUrlInNewTab(targetUrl, true)
                }
                AppNotificationBus.show("Opened in private background tab")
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
                val isVideoTarget = target.mediaKind == com.example.webview.WebMediaKind.VIDEO
                val isHttpUrl = cleanUrl.startsWith("http://", ignoreCase = true) ||
                    cleanUrl.startsWith("https://", ignoreCase = true)
                val isStreamManifest = BrowserDownloadManager.isConvertibleStream(cleanUrl, suggestedMime)
                val isDirectVideoFile = isVideoTarget &&
                    isHttpUrl &&
                    !isStreamManifest &&
                    (cleanUrl == target.mediaUrl?.trim() || isDirectMediaLinkUrl(cleanUrl))

                if (isVideoTarget && !isDirectVideoFile) {
                    if (!latestMediaGrabberEnabled) {
                        AppNotificationBus.show("Media Grabber is disabled in Settings", isError = true)
                    } else {
                        val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                        if (blacklisted) {
                            pool.sniffedMediaByTab.remove(effectiveTabKey)
                            pageMediaSheetItems = emptyList()
                        } else {
                            pageMediaSheetItems = pool.sniffedMediaByTab[effectiveTabKey].orEmpty()
                            refreshDomMediaScan(resetJsState = true)
                        }
                        showPageMediaSheet = true
                    }
                } else if (isDirectVideoFile) {
                    val preferredTitle = target.linkText?.takeIf { it.isNotBlank() } ?: pageTitle
                    triggerMediaGrabberDownloadWithPoster(
                        mediaUrl = cleanUrl,
                        suggestedMime = suggestedMime ?: "video/*",
                        refererUrl = currentDisplayUrl,
                        suggestedTitle = preferredTitle,
                        isStreamHint = false
                    )
                } else {
                    val isMediaDownload = target.mediaKind == com.example.webview.WebMediaKind.AUDIO ||
                        isStreamManifest ||
                        suggestedMime?.startsWith("video/", ignoreCase = true) == true ||
                        suggestedMime?.startsWith("audio/", ignoreCase = true) == true
                    if (cleanUrl.startsWith("blob:", ignoreCase = true)) {
                        val fileName = URLUtil.guessFileName(cleanUrl, null, suggestedMime)
                        val blobScript = BlobDownloadHelper.buildBlobDownloadJs(
                            blobUrl = cleanUrl,
                            fileName = fileName,
                            mimeType = suggestedMime.orEmpty()
                        )
                        runCatching { webViewInstance?.evaluateJavascript(blobScript, null) }
                        if (latestOnEnqueueLocalFileDownload == null && latestOnEnqueueDownload == null) {
                            AppNotificationBus.show("Downloading $fileName", sizeScale = 1.3f)
                        }
                    } else if (isMediaDownload) {
                        val preferredTitle = target.linkText?.takeIf { it.isNotBlank() } ?: pageTitle
                        triggerMediaGrabberDownloadWithPoster(
                            mediaUrl = cleanUrl,
                            suggestedMime = suggestedMime,
                            refererUrl = currentDisplayUrl,
                            suggestedTitle = preferredTitle,
                            isStreamHint = isStreamManifest
                        )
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
            },
            onScanStreamingVideo = {
                if (!latestMediaGrabberEnabled) {
                    AppNotificationBus.show("Media Grabber is disabled in Settings", isError = true)
                } else {
                    val directMediaUrl = resolveDirectLongPressMediaUrl(target)
                    if (directMediaUrl != null) {
                        val suggestedMime = when (target.mediaKind) {
                            com.example.webview.WebMediaKind.AUDIO -> "audio/*"
                            else -> "video/*"
                        }
                        val preferredTitle = target.linkText?.takeIf { it.isNotBlank() } ?: pageTitle
                        triggerMediaGrabberDownloadWithPoster(
                            mediaUrl = directMediaUrl,
                            suggestedMime = suggestedMime,
                            refererUrl = currentDisplayUrl,
                            suggestedTitle = preferredTitle,
                            isStreamHint = BrowserDownloadManager.isConvertibleStream(directMediaUrl, suggestedMime)
                        )
                    } else {
                        val blacklisted = isMediaGrabberBlacklisted(currentDisplayUrl)
                        if (blacklisted) {
                            pool.sniffedMediaByTab.remove(effectiveTabKey)
                            pageMediaSheetItems = emptyList()
                        } else {
                            pageMediaSheetItems = pool.sniffedMediaByTab[effectiveTabKey].orEmpty()
                            refreshDomMediaScan(resetJsState = true)
                        }
                        showPageMediaSheet = true
                    }
                }
            }
        )
    }

    pendingExternalAppPrompt?.let { (appName, externalIntent, fallbackUrl) ->
        fun loadExternalFallback() {
            if (com.example.webview.ExternalAppLinkHelper.isSafeHttpUrl(fallbackUrl)) {
                webViewInstance?.let { wv ->
                    SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                        wv,
                        fallbackUrl!!,
                        latestAntiTrackingStrict,
                        SystemWebViewEngine.resolvePreferredColorScheme(
                            override = latestThemeOverride,
                            forceDarkWeb = latestForceDark,
                            browserIsDark = latestBrowserIsDark
                        ),
                        latestDataSavingEnabled
                    )
                }
            }
        }
        BrowserExternalAppConfirmDialog(
            appName = appName,
            onConfirm = {
                pendingExternalAppPrompt = null
                val launched = com.example.webview.ExternalAppLinkHelper.tryLaunchIntent(context, externalIntent)
                if (!launched) {
                    if (com.example.webview.ExternalAppLinkHelper.isSafeHttpUrl(fallbackUrl)) {
                        loadExternalFallback()
                    } else {
                        AppNotificationBus.show("Unable to open $appName", isError = true)
                    }
                }
            },
            onDismiss = {
                pendingExternalAppPrompt = null
                loadExternalFallback()
            }
        )
    }

    pendingJsDialog?.let { jsReq ->
        WebJsDialogOverlay(
            request = jsReq,
            onConfirmPrompt = { promptInput ->
                val activeReq = pendingJsDialog
                pendingJsDialog = null
                activeSession?.pendingJsResult = null
                if (activeReq is com.example.webview.WebJsDialogRequest.Prompt) {
                    runCatching { activeReq.promptResult?.confirm(promptInput ?: "") }
                } else {
                    runCatching { activeReq?.result?.confirm() }
                }
            },
            onDismiss = {
                val activeReq = pendingJsDialog
                pendingJsDialog = null
                activeSession?.pendingJsResult = null
                runCatching { activeReq?.result?.cancel() }
            }
        )
    }

    pendingHttpAuth?.let { authReq ->
        WebHttpAuthDialog(
            request = authReq,
            onProceed = { user, pass ->
                val handler = authReq.handler
                pendingHttpAuth = null
                activeSession?.pendingHttpAuthHandler = null
                runCatching { handler?.proceed(user, pass) }
            },
            onCancel = {
                val handler = authReq.handler
                pendingHttpAuth = null
                activeSession?.pendingHttpAuthHandler = null
                runCatching { handler?.cancel() }
            }
        )
    }
}
