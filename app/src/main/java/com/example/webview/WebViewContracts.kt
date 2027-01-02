package com.example.webview

import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslCertificate
import android.view.View
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebView
import com.example.blocker.BlockDecision
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

data class TabWebViewHostConfig(
    val activeTabId: String = "",
    val isScreenActive: Boolean = true,
    val isIncognitoMode: Boolean = false,
    val capturePreviewSignal: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val javaScriptEnabled: Boolean = true,
    val shouldBlockPopups: Boolean = true,
    val dnsProvider: com.example.network.DnsProvider = com.example.network.DnsProvider.CLOUDFLARE,
    val customDns: com.example.dns.CustomDnsServer? = null,
    val httpsOnlyMode: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val browserIsDark: Boolean = false,
    val webpageThemeOverride: com.example.model.WebpageThemeOverride = com.example.model.WebpageThemeOverride.AUTO,
    val webZoomPercent: Int = 100,
    val pinchToZoomEnabled: Boolean = true,
    val textWrapEnabled: Boolean = false,
    val hideAddressBarOnScroll: Boolean = false,
    val hideToolbarOnScroll: Boolean = false,
    val floatingAddressBarEnabled: Boolean = false,
    val areBarsVisible: Boolean = true,
    val smartCacheEnabled: Boolean = true,
    val siteThemeColorBarEnabled: Boolean = true,
    val mediaGrabberEnabled: Boolean = true,
    val pageMediaSniffingEnabled: Boolean = false,
    val detectHlsStreamsEnabled: Boolean = true,
    val detectAudioMediaEnabled: Boolean = true,
    val mediaFilterConfig: MediaFilterConfig = MediaFilterConfig(),
    val mediaGrabberWishlist: List<String> = emptyList(),
    val mediaGrabberBlacklist: List<String> = emptyList(),
    val saveLoginDetailsEnabled: Boolean = true,
    val keepWebsitesLoggedIn: Boolean = true,
    val externalAppLinkMode: com.example.model.ExternalAppLinkMode = com.example.model.ExternalAppLinkMode.ASK,
    val pullToRefreshEnabled: Boolean = true,
    val webViewBgArgb: Int = android.graphics.Color.WHITE,
    val isVideoFullscreenActive: Boolean = false,
    val isEditingUrl: Boolean = false,
    val showFindInPage: Boolean = false,
    val showZoomBar: Boolean = false,
    val showMenu: Boolean = false,
    val showProtectionDialog: Boolean = false,
    val showPageMediaSheet: Boolean = false,
    val hasLongPressTarget: Boolean = false,
    val hasBlockedSecurityTarget: Boolean = false,
    val activeBlockedPopupNoticeId: Long? = null,
    val youtubeBackgroundPlayAllowed: Boolean = true,
    val antiTrackingStrictEnabled: Boolean = false,
    val dataSavingEnabled: Boolean = false
)

interface TabWebViewPersistentCallbacks {
    fun dispatchNavigationUpdate(
        sourceTabId: String,
        navUrl: String?,
        navTitle: String?,
        canBack: Boolean,
        canFwd: Boolean,
        recordHistory: Boolean
    )
    fun onAdBlocked()
    fun onDnsBlocked()
    fun onHostResolved(host: String, ip: String?, latencyMs: Long)
    fun onWebpageNativeThemeDetected(tabId: String, isNativeDark: Boolean)
    fun onRestoreCachedTabPreview(tabId: String, pageUrl: String): Boolean
    fun onTabPreviewCapturedForPage(tabId: String, pageUrl: String, bitmap: Bitmap)
    fun onInvalidateTabPreview(tabId: String) {}
    fun savedLoginsForSite(url: String): List<com.example.model.SavedLoginEntry>
    fun onLoginCredentialsSubmitted(url: String, username: String, password: String)
    fun onEnqueueDownload(url: String, userAgent: String, contentDisposition: String?, mimeType: String?, contentLength: Long): Boolean
    fun onEnqueueMediaDownload(
        url: String,
        userAgent: String,
        contentDisposition: String?,
        mimeType: String?,
        contentLength: Long,
        refererUrl: String? = null,
        thumbnailUrl: String? = null,
        streamHint: com.example.model.DownloadStreamHint = com.example.model.DownloadStreamHint.NORMAL
    ): Boolean = onEnqueueDownload(url, userAgent, contentDisposition, mimeType, contentLength)
    fun onEnqueueLocalFileDownload(
        tempFilePath: String,
        fileName: String,
        mimeType: String?,
        sourceUrl: String,
        fileSizeBytes: Long
    ): Boolean = false
    fun onDownloadStarted(fileName: String, url: String, totalBytes: Long, ext: String)
    fun onOpenUrlInNewTab(url: String, isIncognito: Boolean)
    fun onOpenPopupTab(tabId: String, url: String, isIncognito: Boolean, openerTabId: String) {
        if (url.isNotBlank()) onOpenUrlInNewTab(url, isIncognito)
    }
    fun onClosePopupTab(tabId: String, openerTabId: String?) {
        onCloseTab()
    }
    fun allocatePopupTabId(isIncognito: Boolean): String {
        val prefix = if (isIncognito) "incog-tab" else "tab"
        return "$prefix-${java.util.UUID.randomUUID().toString().take(8)}"
    }
    fun onVideoPlaybackChanged(playing: Boolean)
    fun onTabMediaPlaybackChanged(
        tabId: String,
        playing: Boolean,
        pageUrl: String,
        pageTitle: String,
        isShortsHint: Boolean = false,
        mediaTitle: String = "",
        artist: String = "",
        artworkUrl: String = "",
        siteIconUrl: String = ""
    ) {}
    fun onCloseTab()
    fun onBarsVisibilityChange(visible: Boolean)
    fun onTopBarScrollDelta(scrollDy: Int, scrollY: Int, canScrollDown: Boolean) {}
    fun onTopBarScrollRelease(scrollY: Int) {}
    fun onFloatingAddressBarScroll(scrollDy: Int, scrollY: Int) {}
    fun onTabScrollYChanged(tabId: String, scrollY: Int) {}
}

interface TabWebViewUiCallbacks {
    fun currentContext(): Context
    fun currentUrlForSession(fallback: String): String
    fun currentPageTitleForSession(fallback: String): String
    fun isCurrentCommittedTab(tabId: String): Boolean
    fun setCurrentCommittedTab(tabId: String)
    fun onPageStartedUi(
        url: String?,
        host: String?,
        hostChanged: Boolean,
        pageChangedFromCommitted: Boolean
    )
    fun onPageCommitVisibleUi(url: String?, tabId: String)
    fun onHistoryUrlUpdatedUi(url: String, notifyUi: Boolean)
    fun onPageFinishedUi(url: String?, title: String?, tabId: String)
    fun onProgressChangedUi(nextProgress: Float, newProgressInt: Int)
    fun onTitleChangedUi(title: String)
    fun onPageErrorUi(msg: String, reqUrl: String?)
    fun onSecurityBlockedUi(blockedUrl: String, decision: BlockDecision, host: String?)
    fun onSiteThemeColorExtractedUi(colorArgb: Int?, pageBgColorArgb: Int? = null)
    fun onDomVideoFullscreenUi(inFullscreen: Boolean)
    fun onVideoWakeLockChanged(isVideoPlaying: Boolean, isMediaPlaying: Boolean) {}
    fun onShowCustomViewUi(view: View?, callback: android.webkit.WebChromeClient.CustomViewCallback?)
    fun onHideCustomViewUi()
    fun onZapperElementSelectedUi(selector: String?, label: String?, canExpandParent: Boolean)
    fun onPullRefreshOffsetUi(offsetPx: Float)
    fun onPullRefreshTriggeredUi()
    fun onDismissZoomBarUi()
    fun onDismissEditingUrlUi() {}
    fun onLongPressResolvedUi(target: WebLongPressTarget)
    fun onAutofillSuggestionsUi(logins: List<com.example.model.SavedLoginEntry>)
    fun onAutofillBarDismissedUi(dismissed: Boolean)
    fun onHasAutofillForSiteUi(logins: List<com.example.model.SavedLoginEntry>) {}
    fun onLoginFieldTappedUi(originUrl: String, isPassword: Boolean, allowKeyboard: Boolean) {}
    fun showBlockedPopupNoticeUi(
        urlOrHost: String?,
        targetUrl: String?,
        openInNewTab: Boolean,
        fallbackHost: String?
    ): Long
    fun updateBlockedPopupNoticeDomainUi(noticeId: Long, resolvedHost: String, cleanUrl: String)
    fun onExternalAppPromptUi(appName: String, intent: Intent, fallbackUrl: String? = null)
    fun onPageMediaSheetItemsUpdatedUi(items: List<SniffedMediaItem>)
    fun onOpenFileChooserUi(
        filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
        fileChooserParams: android.webkit.WebChromeClient.FileChooserParams?
    ): Boolean
    fun onPermissionRequestUi(
        host: String,
        origin: String,
        wantsCam: Boolean,
        wantsMic: Boolean,
        isLocation: Boolean,
        permissionRequest: android.webkit.PermissionRequest?,
        geoCallback: android.webkit.GeolocationPermissions.Callback?,
        explicitlyBlocked: Boolean,
        explicitlyAllowed: Boolean
    )
    fun onRenderProcessAutoRecoverUi(view: WebView?, session: TabWebViewSession, didCrash: Boolean): Boolean
    fun onRenderProcessFatalUi(view: WebView?, session: TabWebViewSession, msg: String)
    fun onRenderProcessUnresponsiveUi(
        view: WebView?,
        session: TabWebViewSession,
        renderer: androidx.webkit.WebViewRenderProcess?
    ) {}
    fun onRenderProcessResponsiveUi(view: WebView?, session: TabWebViewSession) {}
    fun onNotifyDownloadFallback(message: String)
    fun onJsDialogRequestUi(request: WebJsDialogRequest) {}
    fun onHttpAuthRequestUi(request: WebHttpAuthRequest) {}
    fun onPermissionRequestCanceledUi(request: PermissionRequest?) {}
    fun onFindMatchesUpdatedUi(activeMatchOrdinal: Int, numberOfMatches: Int, isDoneCounting: Boolean) {}
}

class TabWebViewHostBridge(
    @Volatile var config: TabWebViewHostConfig,
    @Volatile var persistent: TabWebViewPersistentCallbacks,
    @Volatile var ui: TabWebViewUiCallbacks? = null
)

data class WebViewEngineInfo(
    val packageName: String = "com.google.android.webview",
    val versionName: String = "System Default",
    val isGoogleWebView: Boolean = true,
    val isWarmedUp: Boolean = false,
    val supportsAlgorithmicDarkening: Boolean = false,
    val supportsSafeBrowsing: Boolean = false,
    val supportsRenderProcessClient: Boolean = false,
    val isMultiProcessEnabled: Boolean = false,
    val supportsRendererTerminate: Boolean = false
)

enum class WebMediaKind {
    NONE,
    IMAGE,
    VIDEO,
    AUDIO
}

data class WebLongPressTarget(
    val linkUrl: String? = null,
    val mediaUrl: String? = null,
    val mediaKind: WebMediaKind = WebMediaKind.NONE,
    val linkText: String? = null,
    val pageUrl: String = ""
)

data class WebViewRuntimeConfig(
    val isDesktopSite: Boolean = false,
    val isDarkWeb: Boolean = false,
    val textZoomPercent: Int = 100,
    val javaScriptEnabled: Boolean = true,
    val acceptCookies: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val safeBrowsingEnabled: Boolean = true,
    val isIncognito: Boolean = false,
    val privateBrowsingEnabled: Boolean = isIncognito,
    val forceEnableZoom: Boolean = true,
    val webZoomPercent: Int = 100,
    val textWrapEnabled: Boolean = false,
    val httpsOnlyMode: Boolean = true,
    val autoplayAllowed: Boolean = true,
    val allowFileAccess: Boolean = false,
    val allowContentAccess: Boolean = false,
    val isForegroundTab: Boolean = true,
    val pullToRefreshEnabled: Boolean = true,
    val viewMode: com.example.model.BrowserViewMode =
        if (isDesktopSite) com.example.model.BrowserViewMode.DESKTOP else com.example.model.BrowserViewMode.MOBILE
) {
    val isPrivateSession: Boolean
        get() = isIncognito || privateBrowsingEnabled

    val resolvedViewMode: com.example.model.BrowserViewMode
        get() = when {
            viewMode == com.example.model.BrowserViewMode.TABLET -> com.example.model.BrowserViewMode.TABLET
            viewMode == com.example.model.BrowserViewMode.DESKTOP || isDesktopSite -> com.example.model.BrowserViewMode.DESKTOP
            else -> com.example.model.BrowserViewMode.MOBILE
        }
}

enum class WebpageCssThemeMode {
    NONE,
    FORCE_DARK,
    FORCE_LIGHT
}

sealed class WebJsDialogRequest(
    open val pageUrl: String,
    open val message: String,
    open val result: JsResult?
) {
    data class Alert(
        override val pageUrl: String,
        override val message: String,
        override val result: JsResult?
    ) : WebJsDialogRequest(pageUrl, message, result)

    data class Confirm(
        override val pageUrl: String,
        override val message: String,
        override val result: JsResult?
    ) : WebJsDialogRequest(pageUrl, message, result)

    data class BeforeUnload(
        override val pageUrl: String,
        override val message: String,
        override val result: JsResult?
    ) : WebJsDialogRequest(pageUrl, message, result)

    data class Prompt(
        override val pageUrl: String,
        override val message: String,
        val defaultValue: String,
        val promptResult: JsPromptResult?
    ) : WebJsDialogRequest(pageUrl, message, promptResult)
}

data class WebHttpAuthRequest(
    val host: String,
    val realm: String,
    val handler: HttpAuthHandler?
)

data class OfflinePageItem(
    val id: String,
    val title: String,
    val url: String,
    val filePath: String,
    val sizeBytes: Long,
    val savedAt: Long
)

data class TranslateLanguageOption(
    val code: String,
    val name: String
)

sealed interface WebViewCommand {
    data object GoBack : WebViewCommand
    data object GoForward : WebViewCommand
    data object Reload : WebViewCommand
    data object HardReload : WebViewCommand
    data object StopLoading : WebViewCommand
    data object ScrollToTop : WebViewCommand
    data object ScrollToBottom : WebViewCommand
    data object PageUp : WebViewCommand
    data object PageDown : WebViewCommand
    data object ResetZoom : WebViewCommand
    data object SaveAsPdf : WebViewCommand
    data object CaptureScreenshot : WebViewCommand
    data object CaptureTabPreview : WebViewCommand
    data object ExtractHtmlSource : WebViewCommand
    data object SaveOfflineArchive : WebViewCommand
    data class ClearWebData(
        val clearCache: Boolean,
        val clearCookies: Boolean
    ) : WebViewCommand
    data object ClearPrivateSession : WebViewCommand
}

data class TabControlPolicyPlan(
    val activeTabIds: Set<String>,
    val frozenTabIds: Set<String>,
    val maxLivePoolSize: Int,
    val stoppedTabIds: Set<String> = emptySet()
)

class TabWebViewSession(
    val webView: WebView,
    var loadedNavId: Long = -1L,
    var loadedUrl: String = "",
    var pageTitle: String = "",
    var currentDisplayUrl: String = "",
    var isLoading: Boolean = false,
    var hasPageCommitted: Boolean = false,
    var pageError: String? = null,
    var progress: Float = 0f,
    var lastAppliedBgArgb: Int? = null,
    var lastAppliedConfig: Pair<WebViewRuntimeConfig, Boolean>? = null,
    var lastDesktopMode: Boolean? = null,
    var lastViewMode: com.example.model.BrowserViewMode? = null,
    @Volatile var previewCapturedPageKey: String? = null,
    @Volatile var previewLockedForCurrentPage: Boolean = false,
    @Volatile var pendingBackForwardPreviewUpdate: Boolean = false,
    @Volatile var previewCaptureGeneration: Long = 0L,
    @Volatile var lastPreviewProgressCaptured: Int = 0,
    @Volatile var previewPendingProgress: Int = 0,
    @Volatile var previewRetryCount: Int = 0,
    @Volatile var previewFirstSnapshotTaken: Boolean = false,
    @Volatile var previewSecondSnapshotTaken: Boolean = false,
    @Volatile var previewSecondSnapshotCancelledByScroll: Boolean = false,
    @Volatile var previewFirstSnapshotWaitingForScrollStop: Boolean = false,
    @Volatile var previewScrolledSinceLoad100: Boolean = false,
    @Volatile var previewIsCurrentlyScrolling: Boolean = false,
    @Volatile var previewLoad100Active: Boolean = false,
    @Volatile var pageLoadStartedAtMs: Long = 0L,
    @Volatile var isDestroyed: Boolean = false,
    @Volatile var isFrozen: Boolean = false,
    @Volatile var wasStoppedBeforeCommit: Boolean = false,
    var lastTouchedAtMs: Long = System.currentTimeMillis(),
    var siteThemeColorArgb: Int? = null,
    var pageBackgroundColorArgb: Int? = null,
    @Volatile var siteIconBitmap: Bitmap? = null,
    var blockedSecurityTarget: Pair<String, BlockDecision>? = null,
    @Volatile var pendingBackForwardNav: Boolean = false,
    @Volatile var pendingBackForwardTargetKey: String? = null,
    @Volatile var pendingBackForwardScrollY: Int = 0,
    @Volatile var pendingRestoreScrollY: Int = 0,
    @Volatile var lastReportedScrollY: Int = 0,
    @Volatile var forceSmartCacheServeOnce: Boolean = false,
    @Volatile var isIncognito: Boolean = false,
    @Volatile var lastSavedStateSignature: String = "",
    @Volatile var lastAppliedPowerState: Int = -1,
    @Volatile var lastSmartCacheCaptureKey: String? = null,
    @Volatile var lastSmartCacheCaptureMs: Long = 0L,
    @Volatile var lastOpenedPopupKey: String? = null,
    @Volatile var lastOpenedPopupAtMs: Long = 0L,
    @Volatile var isPopupWindow: Boolean = false,
    @Volatile var openerTabId: String? = null,
    @Volatile var initialPopupNavPending: Boolean = false,
    @Volatile var lastTappedLinkUrl: String? = null,
    @Volatile var lastTappedLinkAtMs: Long = 0L,
    @Volatile var lastTappedInteractiveAtMs: Long = 0L,
    @Volatile var lastTappedWasImageLink: Boolean = false,
    @Volatile var lastAutoMediaScanUrl: String? = null,
    @Volatile var hasInjectedThemeCss: Boolean = false,
    @Volatile var hasInjectedTextWrapCss: Boolean = false,
    @Volatile var lastTlsError: String? = null,
    @Volatile var lastTlsCertificate: SslCertificate? = null,
    @Volatile var pendingSslErrorHandler: SslErrorHandler? = null,
    @Volatile var pendingSslErrorUrl: String? = null,
    @Volatile var pendingSslErrorHost: String? = null,
    @Volatile var pendingJsResult: JsResult? = null,
    @Volatile var pendingHttpAuthHandler: HttpAuthHandler? = null,
    @Volatile var lastAttemptedNavId: Long = -1L,
    @Volatile var isClientBound: Boolean = false,
    var layoutChangeListener: View.OnLayoutChangeListener? = null,
    var contextWrapper: MutableContextWrapper? = null,
    @Volatile var hostBridge: TabWebViewHostBridge? = null,
    @Volatile var antiTrackingStrictEnabled: Boolean = false,
    @Volatile var dataSavingEnabled: Boolean = false,
    @Volatile var preferredColorScheme: String? = null,
    val pageUrlRef: AtomicReference<String> = AtomicReference(""),
    val pageHostRef: AtomicReference<String?> = AtomicReference(null),
    val lastCommittedUrlRef: AtomicReference<String?> = AtomicReference(null),
    val lastHistoryUrlRef: AtomicReference<String?> = AtomicReference(null),
    val lastReportedHostRef: AtomicReference<String?> = AtomicReference(null),
    @Volatile var lastKnownMediaPlaying: Boolean = false,
    @Volatile var lastKnownVideoPlaying: Boolean = false,
    @Volatile var lastKeepMediaPlayingFlag: Boolean? = null,
    @Volatile var lastAutoHybridAudioFlag: Boolean? = null,
    @Volatile var isRendererUnresponsive: Boolean = false,
    @Volatile var pendingUnresponsiveRenderer: androidx.webkit.WebViewRenderProcess? = null,
    val lastSpaNavUpdateMs: AtomicLong = AtomicLong(0L),
    val navigationGeneration: AtomicLong = AtomicLong(0L),
    val isTouchInNestedScroller: AtomicBoolean = AtomicBoolean(false),
    val destroyedOnce: AtomicBoolean = AtomicBoolean(false)
) {
    fun clearUnresponsiveRenderer() {
        isRendererUnresponsive = false
        pendingUnresponsiveRenderer = null
    }

    fun clearPendingSslErrorHandler(cancel: Boolean = true) {
        val handler = pendingSslErrorHandler
        pendingSslErrorHandler = null
        pendingSslErrorUrl = null
        pendingSslErrorHost = null
        if (cancel && handler != null) {
            runCatching { handler.cancel() }
        }
    }

    fun clearPendingClientPrompts() {
        clearUnresponsiveRenderer()
        clearPendingSslErrorHandler(cancel = true)
        pendingJsResult?.let { runCatching { it.cancel() } }
        pendingJsResult = null
        pendingHttpAuthHandler?.let { runCatching { it.cancel() } }
        pendingHttpAuthHandler = null
    }

    fun resetPreviewSnapshotCycle() {
        previewFirstSnapshotTaken = false
        previewSecondSnapshotTaken = false
        previewSecondSnapshotCancelledByScroll = false
        previewFirstSnapshotWaitingForScrollStop = false
        previewScrolledSinceLoad100 = false
        previewIsCurrentlyScrolling = false
        previewLoad100Active = false
    }

    fun invalidatePreviewForFreshCapture() {
        previewCapturedPageKey = null
        previewLockedForCurrentPage = false
        pendingBackForwardPreviewUpdate = true
        lastPreviewProgressCaptured = 0
        previewPendingProgress = 0
        previewRetryCount = 0
        resetPreviewSnapshotCycle()
        pageLoadStartedAtMs = 0L
        previewCaptureGeneration++
    }

    fun markBackForwardNavigationPending(
        targetUrlKey: String? = null,
        savedScrollY: Int = 0
    ) {
        pendingBackForwardPreviewUpdate = true
        pendingBackForwardNav = true
        pendingBackForwardTargetKey = targetUrlKey
        pendingBackForwardScrollY = savedScrollY.coerceAtLeast(0)
        forceSmartCacheServeOnce = false
        previewCapturedPageKey = null
        previewLockedForCurrentPage = false
        lastPreviewProgressCaptured = 0
        previewPendingProgress = 0
        previewRetryCount = 0
        resetPreviewSnapshotCycle()
        pageLoadStartedAtMs = 0L
        previewCaptureGeneration++
    }

    fun clearBackForwardPending() {
        pendingBackForwardNav = false
        pendingBackForwardTargetKey = null
        pendingBackForwardScrollY = 0
        forceSmartCacheServeOnce = false
    }
}
