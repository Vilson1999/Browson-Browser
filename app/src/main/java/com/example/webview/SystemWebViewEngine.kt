package com.example.webview

import android.app.Activity
import android.content.ComponentCallbacks2
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.net.http.SslCertificate
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.MessageQueue
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.core.content.FileProvider
import kotlin.math.abs
import androidx.webkit.ProfileStore
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewStartUpConfig
import com.example.blocker.BlockDecision
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.network.WebViewAdBlocker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
    val httpsOnlyMode: Boolean = false,
    val safeBrowsingEnabled: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val webpageThemeOverride: com.example.model.WebpageThemeOverride = com.example.model.WebpageThemeOverride.AUTO,
    val webZoomPercent: Int = 100,
    val pinchToZoomEnabled: Boolean = true,
    val textWrapEnabled: Boolean = false,
    val hideAddressBarOnScroll: Boolean = true,
    val hideToolbarOnScroll: Boolean = true,
    val areBarsVisible: Boolean = true,
    val smartCacheEnabled: Boolean = true,
    val siteThemeColorBarEnabled: Boolean = true,
    val pageMediaSniffingEnabled: Boolean = false,
    val detectHlsStreamsEnabled: Boolean = true,
    val detectAudioMediaEnabled: Boolean = true,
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
    fun onDownloadStarted(fileName: String, url: String, totalBytes: Long, ext: String)
    fun onOpenUrlInNewTab(url: String, isIncognito: Boolean)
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
    fun showBlockedPopupNoticeUi(
        urlOrHost: String?,
        targetUrl: String?,
        openInNewTab: Boolean,
        fallbackHost: String?
    ): Long
    fun updateBlockedPopupNoticeDomainUi(noticeId: Long, resolvedHost: String, cleanUrl: String)
    fun onExternalAppPromptUi(appName: String, intent: Intent)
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
    val supportsRenderProcessClient: Boolean = false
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
    val httpsOnlyMode: Boolean = false,
    val allowFileAccess: Boolean = false
) {
    val isPrivateSession: Boolean
        get() = isIncognito || privateBrowsingEnabled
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

data class ScreenshotResult(
    val bitmap: Bitmap,
    val shareUri: Uri?,
    val displayLocation: String
)

data class TranslateLanguageOption(
    val code: String,
    val name: String
)

sealed interface WebViewCommand {
    data object GoBack : WebViewCommand
    data object GoForward : WebViewCommand
    data object Reload : WebViewCommand
    data object StopLoading : WebViewCommand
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
    val maxLivePoolSize: Int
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
    @Volatile var previewCapturedPageKey: String? = null,
    @Volatile var previewLockedForCurrentPage: Boolean = false,
    @Volatile var pendingBackForwardPreviewUpdate: Boolean = false,
    @Volatile var previewCaptureGeneration: Long = 0L,
    @Volatile var lastPreviewProgressCaptured: Int = 0,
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
    val lastSpaNavUpdateMs: AtomicLong = AtomicLong(0L),
    val isTouchInNestedScroller: AtomicBoolean = AtomicBoolean(false),
    val destroyedOnce: AtomicBoolean = AtomicBoolean(false)
) {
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
        clearPendingSslErrorHandler(cancel = true)
        pendingJsResult?.let { runCatching { it.cancel() } }
        pendingJsResult = null
        pendingHttpAuthHandler?.let { runCatching { it.cancel() } }
        pendingHttpAuthHandler = null
    }

    fun invalidatePreviewForFreshCapture() {
        previewCapturedPageKey = null
        previewLockedForCurrentPage = false
        pendingBackForwardPreviewUpdate = true
        lastPreviewProgressCaptured = 0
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
        previewCaptureGeneration++
    }

    fun clearBackForwardPending() {
        pendingBackForwardNav = false
        pendingBackForwardTargetKey = null
        pendingBackForwardScrollY = 0
        forceSmartCacheServeOnce = false
    }
}

class TabWebViewPool(
    private val maxPoolSize: Int = 5
) {
    private val sessions = linkedMapOf<String, TabWebViewSession>()
    val sniffedMediaByTab = ConcurrentHashMap<String, List<SniffedMediaItem>>()
    private var dynamicMaxPoolSize: Int = maxPoolSize.coerceAtLeast(1)
    private var spareWebView: WebView? = null
    private var spareContextWrapper: MutableContextWrapper? = null
    private var sparePrewarmScheduled: Boolean = false
    private var poolDestroyed: Boolean = false
    private var policyGeneration: Long = 0L
    private var pendingBackgroundPolicyRunnable: Runnable? = null
    private var pendingPrewarmRunnable: Runnable? = null
    private var cachedMainHandler: Handler? = null

    private fun mainHandlerOrNull(): Handler? {
        cachedMainHandler?.let { return it }
        return runCatching {
            val looper = Looper.getMainLooper() ?: return null
            Handler(looper).also { cachedMainHandler = it }
        }.getOrNull()
    }

    val activeSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed }

    val runningSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed && !it.value.isFrozen }

    val frozenSessionIds: Set<String>
        get() = sessions.filterValues { !it.isDestroyed && it.isFrozen }.keys.toSet()

    fun hasSpareWebView(): Boolean = spareWebView != null

    fun scheduleSparePrewarm(context: Context, delayMs: Long = 500L) {
        if (poolDestroyed || spareWebView != null || sparePrewarmScheduled) return
        if (detectedDeviceRamGib <= 2.35f || activeSessionCount >= dynamicMaxPoolSize) return
        val handler = mainHandlerOrNull() ?: return
        val appContext = context.applicationContext ?: return
        sparePrewarmScheduled = true
        val runnable = Runnable {
            pendingPrewarmRunnable = null
            if (poolDestroyed || spareWebView != null) {
                sparePrewarmScheduled = false
                return@Runnable
            }
            runCatching {
                Looper.myQueue().addIdleHandler(
                    MessageQueue.IdleHandler {
                        sparePrewarmScheduled = false
                        if (!poolDestroyed && spareWebView == null) {
                            runCatching {
                                val wrapper = MutableContextWrapper(appContext)
                                val wv = BackgroundCapableWebView(wrapper)
                                SystemWebViewEngine.preconfigureSpareWebView(wv)
                                spareContextWrapper = wrapper
                                spareWebView = wv
                            }
                        }
                        false
                    }
                )
            }.onFailure {
                sparePrewarmScheduled = false
            }
        }
        pendingPrewarmRunnable = runnable
        handler.postDelayed(runnable, delayMs.coerceAtLeast(0L))
    }

    fun peek(tabId: String): TabWebViewSession? {
        return sessions[tabId]?.takeIf { !it.isDestroyed }
    }

    fun get(tabId: String): TabWebViewSession? {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return null
        // Touch entry in LRU order
        session.lastTouchedAtMs = System.currentTimeMillis()
        sessions.remove(tabId)
        sessions[tabId] = session
        return session
    }

    fun getOrCreate(
        tabId: String,
        activityContext: Context? = null,
        isIncognito: Boolean = false,
        factory: () -> WebView
    ): TabWebViewSession {
        poolDestroyed = false
        val existing = sessions[tabId]
        if (existing != null && !existing.isDestroyed && existing.isIncognito == isIncognito) {
            existing.lastTouchedAtMs = System.currentTimeMillis()
            if (activityContext != null) {
                val wrapper = existing.contextWrapper ?: (existing.webView.context as? MutableContextWrapper)?.also {
                    existing.contextWrapper = it
                }
                if (wrapper != null && wrapper.baseContext !== activityContext) {
                    runCatching { wrapper.baseContext = activityContext }
                }
            }
            sessions.remove(tabId)
            sessions[tabId] = existing
            return existing
        }
        if (existing != null) {
            sessions.remove(tabId)
            destroySessionSafely(existing)
        }
        evictOldestIfNeeded(excludingTabId = tabId)
        val prewarmed = if (!isIncognito) spareWebView else null
        val webView: WebView
        val boundWrapper: MutableContextWrapper?
        if (prewarmed != null) {
            spareWebView = null
            val wrapper = spareContextWrapper
            spareContextWrapper = null
            if (wrapper != null && activityContext != null) {
                runCatching { wrapper.baseContext = activityContext }
            }
            runCatching { (prewarmed.parent as? ViewGroup)?.removeView(prewarmed) }
            webView = prewarmed
            boundWrapper = wrapper ?: (prewarmed.context as? MutableContextWrapper)
        } else {
            webView = factory()
            boundWrapper = webView.context as? MutableContextWrapper
        }
        SystemWebViewEngine.configureWebViewProfile(webView, isIncognito)
        val created = TabWebViewSession(
            webView = webView,
            isIncognito = isIncognito,
            contextWrapper = boundWrapper
        ).also { sessions[tabId] = it }
        (activityContext ?: runCatching { webView.context }.getOrNull())?.let { ctx ->
            scheduleSparePrewarm(ctx, delayMs = 250L)
        }
        return created
    }

    fun markForegroundAttached(session: TabWebViewSession) {
        if (session.isDestroyed) return
        session.isFrozen = false
        session.lastTouchedAtMs = System.currentTimeMillis()
        session.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
        runCatching {
            session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
            session.webView.onResume()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
        }
    }

    fun syncKeepVisibleForSession(
        session: TabWebViewSession,
        keepVisible: Boolean
    ) {
        if (session.isDestroyed) return
        (session.webView as? BackgroundCapableWebView)?.updateKeepVisibleForBackgroundMedia(keepVisible)
    }

    fun syncKeepMediaPlayingFlags(
        session: TabWebViewSession,
        keepPlaying: Boolean,
        autoHybridAudio: Boolean = keepPlaying
    ) {
        if (session.isDestroyed) return
        if (keepPlaying) {
            syncKeepVisibleForSession(session, true)
        }
        if (session.lastKeepMediaPlayingFlag == keepPlaying &&
            session.lastAutoHybridAudioFlag == autoHybridAudio
        ) {
            return
        }
        session.lastKeepMediaPlayingFlag = keepPlaying
        session.lastAutoHybridAudioFlag = autoHybridAudio
        runCatching {
            session.webView.evaluateJavascript(
                SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(
                    keepPlaying = keepPlaying,
                    autoHybridAudio = autoHybridAudio
                ),
                null
            )
        }
    }

    fun pauseSessionMedia(tabId: String) {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return
        session.lastKnownMediaPlaying = false
        session.lastKnownVideoPlaying = false
        session.lastKeepMediaPlayingFlag = false
        session.lastAutoHybridAudioFlag = false
        syncKeepVisibleForSession(session, false)
        runCatching {
            session.webView.evaluateJavascript(
                SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(false) +
                    SystemWebViewEngine.buildForcePauseMediaJs(),
                null
            )
        }
    }

    fun resumeSessionForMedia(tabId: String): Boolean {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return false
        session.isFrozen = false
        return runCatching {
            session.webView.keepScreenOn = false
            session.webView.settings.offscreenPreRaster = false
            session.webView.onResume()
            session.webView.resumeTimers()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
            }
            session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
            true
        }.getOrDefault(false)
    }

    fun evaluateJavascriptOnTab(tabId: String, script: String, onResult: ((String?) -> Unit)? = null): Boolean {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return false
        return runCatching {
            session.webView.evaluateJavascript(script) { res -> onResult?.invoke(res) }
            true
        }.getOrDefault(false)
    }

    fun activeSessionsSnapshot(): Map<String, TabWebViewSession> =
        sessions.filterValues { !it.isDestroyed }.toMap()

    private fun evictOldestIfNeeded(
        excludingTabId: String,
        protectedTabIds: Set<String> = emptySet()
    ) {
        val cap = dynamicMaxPoolSize.coerceAtLeast(1)
        while (sessions.size >= cap) {
            val candidateKey = sessions.entries
                .firstOrNull { (id, s) -> id != excludingTabId && id !in protectedTabIds && s.isFrozen }?.key
                ?: sessions.keys.firstOrNull { it != excludingTabId && it !in protectedTabIds }
                ?: break
            sessions.remove(candidateKey)?.let { evicted ->
                saveSessionStateIfEligible(candidateKey, evicted)
                destroySessionSafely(evicted)
            }
        }
    }

    fun remove(tabId: String) {
        sniffedMediaByTab.remove(tabId)
        val session = sessions.remove(tabId) ?: return
        destroySessionSafely(session)
        if (session.isIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun destroySession(tabId: String, session: TabWebViewSession) {
        sniffedMediaByTab.remove(tabId)
        val current = sessions[tabId]
        if (current === session) {
            sessions.remove(tabId)
        }
        destroySessionSafely(session)
        if (session.isIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun retainOnlyTabs(activeWebTabIds: Set<String>) {
        val toRemove = sessions.keys.filter { it !in activeWebTabIds }
        var removedIncognito = false
        toRemove.forEach { id ->
            sniffedMediaByTab.remove(id)
            sessions.remove(id)?.let {
                if (it.isIncognito) removedIncognito = true
                destroySessionSafely(it)
            }
        }
        if (removedIncognito) {
            SystemWebViewEngine.clearIncognitoProfileIfUnused(sessions.values)
        }
    }

    fun clearAllHistoryAndCache(context: Context) {
        sessions.values.forEach { session ->
            if (!session.isDestroyed) {
                runCatching {
                    session.webView.clearCache(true)
                    session.webView.clearFormData()
                    session.webView.clearHistory()
                }
            }
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
            @Suppress("DEPRECATION")
            val webDb = WebViewDatabase.getInstance(context.applicationContext)
            @Suppress("DEPRECATION")
            webDb?.clearFormData()
            @Suppress("DEPRECATION")
            webDb?.clearHttpAuthUsernamePassword()
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeAllCookies {
                cookieManager.flush()
            }
        }
    }

    fun clearSelectiveData(
        context: Context,
        clearHistory: Boolean,
        clearCache: Boolean,
        clearCookies: Boolean,
        clearFormData: Boolean
    ) {
        sessions.values.forEach { session ->
            if (!session.isDestroyed) {
                runCatching {
                    if (clearCache) session.webView.clearCache(true)
                    if (clearFormData) session.webView.clearFormData()
                    if (clearHistory) session.webView.clearHistory()
                }
            }
        }
        runCatching {
            if (clearCookies) {
                WebStorage.getInstance().deleteAllData()
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                }
            }
            if (clearFormData) {
                @Suppress("DEPRECATION")
                val webDb = WebViewDatabase.getInstance(context.applicationContext)
                @Suppress("DEPRECATION")
                webDb?.clearFormData()
                @Suppress("DEPRECATION")
                webDb?.clearHttpAuthUsernamePassword()
            }
        }
    }

    fun pauseOthers(activeTabId: String?) {
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            if (id == activeTabId) {
                session.isFrozen = false
                runCatching {
                    session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                    session.webView.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
            } else {
                runCatching {
                    session.webView.keepScreenOn = false
                    session.webView.settings.offscreenPreRaster = false
                    session.webView.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                    }
                }
            }
        }
    }

    fun applyTabControlPolicy(
        allWebTabIds: List<String>,
        activeTabId: String?,
        orderedMruTabIds: List<String>,
        smartTabControlEnabled: Boolean,
        runningTabLimitEnabled: Boolean,
        runningTabLimitCount: Int,
        isViewingWeb: Boolean,
        isSecondaryScreenOpen: Boolean,
        forcedFrozenTabIds: Set<String> = emptySet(),
        allowFreezeActiveTab: Boolean = false,
        deferBackgroundPause: Boolean = false,
        keepAliveTabIds: Set<String> = emptySet()
    ): Set<String> {
        val gen = ++policyGeneration
        pendingBackgroundPolicyRunnable?.let { mainHandlerOrNull()?.removeCallbacks(it) }
        pendingBackgroundPolicyRunnable = null

        val effectiveForcedFrozen = forcedFrozenTabIds - keepAliveTabIds
        val plan = computeTabControlPolicy(
            allWebTabIds = allWebTabIds,
            activeTabId = activeTabId,
            orderedMruTabIds = orderedMruTabIds,
            smartTabControlEnabled = smartTabControlEnabled,
            runningTabLimitEnabled = runningTabLimitEnabled,
            runningTabLimitCount = runningTabLimitCount,
            forcedFrozenTabIds = effectiveForcedFrozen,
            allowFreezeActiveTab = allowFreezeActiveTab
        )
        val effectiveFrozen = plan.frozenTabIds - keepAliveTabIds
        val effectiveActive = plan.activeTabIds + keepAliveTabIds.filter { it in allWebTabIds }
        dynamicMaxPoolSize = maxOf(plan.maxLivePoolSize, effectiveActive.size).coerceAtLeast(1)

        // Immediately resume the newly active foreground web tab so switching back feels instant.
        if (!isSecondaryScreenOpen && isViewingWeb && activeTabId != null && activeTabId !in effectiveFrozen) {
            sessions[activeTabId]?.takeIf { !it.isDestroyed }?.let { session ->
                session.isFrozen = false
                val needsResume = session.lastAppliedPowerState != POWER_STATE_ACTIVE_FOREGROUND
                val needsReload = session.wasStoppedBeforeCommit && !session.hasPageCommitted
                if (needsResume || needsReload) {
                    runCatching {
                        if (needsResume) {
                            session.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                            session.webView.onResume()
                            syncKeepMediaPlayingFlags(session, keepPlaying = false, autoHybridAudio = false)
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                            }
                            session.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
                        }
                        if (needsReload) {
                            session.wasStoppedBeforeCommit = false
                            if (session.webView.url.isNullOrBlank() && session.loadedUrl.isNotBlank()) {
                                SystemWebViewEngine.loadUrlWithPrivacyHeaders(
                                    session.webView,
                                    session.loadedUrl,
                                    session.antiTrackingStrictEnabled,
                                    session.preferredColorScheme,
                                    session.dataSavingEnabled
                                )
                            } else {
                                session.webView.reload()
                            }
                        }
                    }
                }
            }
        }

        fun applyBackgroundAndEvictions() {
            sessions.forEach { (id, session) ->
                if (session.isDestroyed) return@forEach
                val isKeepAliveBg = id in keepAliveTabIds || (!session.isFrozen && session.lastKnownMediaPlaying)
                if (id in effectiveFrozen && !isKeepAliveBg) {
                    if (!session.isFrozen || session.lastAppliedPowerState != POWER_STATE_FROZEN) {
                        pauseSessionMedia(id)
                        freezeSession(session)
                    }
                } else {
                    session.isFrozen = false
                    if (!isSecondaryScreenOpen && isViewingWeb && id == activeTabId) {
                        // Already resumed above
                    } else if (isKeepAliveBg) {
                        syncKeepMediaPlayingFlags(session, keepPlaying = true, autoHybridAudio = true)
                        if (session.lastAppliedPowerState != POWER_STATE_ACTIVE_BOUND &&
                            session.lastAppliedPowerState != POWER_STATE_ACTIVE_FOREGROUND
                        ) {
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onResume()
                                session.webView.resumeTimers()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                                }
                                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                            }
                        }
                    } else if (!isSecondaryScreenOpen && id in effectiveActive && (runningTabLimitEnabled || smartTabControlEnabled)) {
                        if (session.lastAppliedPowerState != POWER_STATE_ACTIVE_BOUND) {
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onResume()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
                                }
                                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                            }
                        }
                    } else {
                        if (session.lastAppliedPowerState != POWER_STATE_PAUSED_BOUND) {
                            pauseSessionMedia(id)
                            runCatching {
                                session.webView.keepScreenOn = false
                                session.webView.settings.offscreenPreRaster = false
                                session.webView.onPause()
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                                }
                                session.lastAppliedPowerState = POWER_STATE_PAUSED_BOUND
                            }
                        }
                    }
                }
            }

            val maxLive = dynamicMaxPoolSize
            while (sessions.size > maxLive) {
                val candidateKey = sessions.keys.firstOrNull { it != activeTabId && it !in keepAliveTabIds && it in effectiveFrozen }
                    ?: sessions.keys.firstOrNull { it != activeTabId && it !in keepAliveTabIds && it !in effectiveActive }
                    ?: sessions.keys.firstOrNull { it != activeTabId && it !in keepAliveTabIds }
                    ?: break
                sessions.remove(candidateKey)?.let { evicted ->
                    saveSessionStateIfEligible(candidateKey, evicted)
                    destroySessionSafely(evicted)
                }
            }
        }

        if (deferBackgroundPause && !isSecondaryScreenOpen) {
            val handler = mainHandlerOrNull()
            val isOnMain = runCatching { Looper.myLooper() == Looper.getMainLooper() }.getOrDefault(false)
            if (handler != null && isOnMain) {
                val runnable = Runnable {
                    pendingBackgroundPolicyRunnable = null
                    if (policyGeneration == gen && !poolDestroyed) {
                        applyBackgroundAndEvictions()
                    }
                }
                pendingBackgroundPolicyRunnable = runnable
                handler.postDelayed(runnable, 140L)
            } else {
                applyBackgroundAndEvictions()
            }
        } else {
            applyBackgroundAndEvictions()
        }

        return effectiveFrozen
    }

    fun saveAllTabStates(
        context: Context,
        incognitoTabIds: Set<String> = emptySet(),
        force: Boolean = false
    ) {
        sessions.forEach { (tabId, session) ->
            if (!session.isDestroyed &&
                tabId !in incognitoTabIds &&
                !session.isIncognito &&
                !tabId.startsWith("incog-", ignoreCase = true)
            ) {
                val activeUrl = session.currentDisplayUrl.ifBlank { session.loadedUrl }
                val signature = "${session.loadedNavId}|$activeUrl|${session.pageTitle}|${session.webView.scrollY}"
                if (force || session.lastSavedStateSignature != signature) {
                    val saved = WebViewTabStateStore.saveWebViewStateAsync(
                        context = context,
                        tabId = tabId,
                        isIncognito = false,
                        webView = session.webView,
                        fallbackUrl = activeUrl
                    )
                    if (saved) {
                        session.lastSavedStateSignature = signature
                    }
                }
            }
        }
    }

    fun pauseActiveOnBackground(
        activeTabId: String?,
        allowBackgroundMedia: Boolean,
        keepAliveTabIds: Set<String> = emptySet(),
        autoHybridAudio: Boolean = true
    ) {
        var anyMediaKeptAlive = false
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            val keepMediaAlive = !session.isFrozen &&
                (id in keepAliveTabIds || (allowBackgroundMedia && (id == activeTabId || session.lastKnownMediaPlaying)))
            if (keepMediaAlive) {
                anyMediaKeptAlive = true
                runCatching {
                    session.webView.keepScreenOn = false
                    syncKeepVisibleForSession(session, true)
                    syncKeepMediaPlayingFlags(
                        session = session,
                        keepPlaying = true,
                        autoHybridAudio = autoHybridAudio
                    )
                    session.webView.onResume()
                    session.webView.resumeTimers()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                    session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
                }
            } else {
                pauseSessionMedia(id)
                runCatching {
                    session.webView.keepScreenOn = false
                    session.webView.settings.offscreenPreRaster = false
                    session.webView.onPause()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val prio = if (session.isFrozen) {
                            WebView.RENDERER_PRIORITY_WAIVED
                        } else {
                            WebView.RENDERER_PRIORITY_BOUND
                        }
                        session.webView.setRendererPriorityPolicy(prio, true)
                    }
                    session.lastAppliedPowerState = if (session.isFrozen) POWER_STATE_FROZEN else POWER_STATE_PAUSED_BOUND
                }
            }
        }
        if (!anyMediaKeptAlive) {
            sessions.values.firstOrNull { !it.isDestroyed }?.let { session ->
                runCatching { session.webView.pauseTimers() }
            }
        }
    }

    fun resumeActiveFromBackground(
        activeTabId: String?,
        isViewingWeb: Boolean,
        isSecondaryScreenOpen: Boolean
    ) {
        sessions.values.firstOrNull { !it.isDestroyed }?.let { session ->
            runCatching { session.webView.resumeTimers() }
        }
        val activeSession = activeTabId?.let { sessions[it] }?.takeIf { !it.isDestroyed && !it.isFrozen }
        if (activeSession != null && isViewingWeb && !isSecondaryScreenOpen) {
            runCatching {
                activeSession.webView.settings.offscreenPreRaster = shouldUseOffscreenPreRaster()
                syncKeepMediaPlayingFlags(activeSession, keepPlaying = false, autoHybridAudio = false)
                activeSession.webView.onResume()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    activeSession.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                activeSession.lastAppliedPowerState = POWER_STATE_ACTIVE_FOREGROUND
            }
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(
        level: Int,
        context: Context,
        activeTabId: String?,
        incognitoTabIds: Set<String> = emptySet(),
        keepAliveTabIds: Set<String> = emptySet()
    ) {
        val aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val trimFrozen = aggressive ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND

        if (!trimFrozen) return

        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            val unusedSpare = spareWebView
            spareWebView = null
            spareContextWrapper = null
            if (unusedSpare != null) {
                runCatching {
                    (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                    unusedSpare.onPause()
                    unusedSpare.stopLoading()
                    unusedSpare.destroy()
                }
            }
        }

        val evictIds = sessions.entries
            .filter { (id, session) ->
                !session.isDestroyed &&
                    id != activeTabId &&
                    id !in keepAliveTabIds &&
                    (aggressive || session.isFrozen)
            }
            .map { it.key }

        evictIds.forEach { id ->
            val evicted = sessions.remove(id) ?: return@forEach
            if (id !in incognitoTabIds && !evicted.isIncognito && !id.startsWith("incog-", ignoreCase = true)) {
                runCatching {
                    WebViewTabStateStore.saveWebViewState(
                        context = context,
                        tabId = id,
                        isIncognito = false,
                        webView = evicted.webView,
                        fallbackUrl = evicted.currentDisplayUrl.ifBlank { evicted.loadedUrl }
                    )
                }
            }
            destroySessionSafely(evicted)
        }

        if (level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) {
            activeTabId?.let { sessions[it] }?.takeIf { !it.isDestroyed }?.let { active ->
                runCatching { active.webView.clearCache(false) }
            }
        }
    }

    private fun saveSessionStateIfEligible(tabId: String, session: TabWebViewSession) {
        if (session.isDestroyed || session.isIncognito || tabId.startsWith("incog-", ignoreCase = true)) return
        runCatching {
            WebViewTabStateStore.saveWebViewStateAsync(
                context = session.webView.context,
                tabId = tabId,
                isIncognito = false,
                webView = session.webView,
                fallbackUrl = session.currentDisplayUrl.ifBlank { session.loadedUrl }
            )
        }
    }

    private fun freezeSession(session: TabWebViewSession) {
        session.isFrozen = true
        session.lastAppliedPowerState = POWER_STATE_FROZEN
        if (!session.hasPageCommitted && session.isLoading) {
            session.wasStoppedBeforeCommit = true
            session.isLoading = false
        }
        runCatching {
            syncKeepVisibleForSession(session, false)
            session.webView.keepScreenOn = false
            session.webView.settings.offscreenPreRaster = false
            session.webView.stopLoading()
            session.webView.onPause()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
            }
        }
    }

    fun detachActivityAndRetainBackgroundAudio(
        appContext: Context,
        keepAliveTabIds: Set<String>
    ) {
        val safeAppContext = appContext.applicationContext ?: appContext
        if (keepAliveTabIds.isEmpty()) {
            destroyAll()
            return
        }
        policyGeneration++
        mainHandlerOrNull()?.let { h ->
            pendingBackgroundPolicyRunnable?.let { h.removeCallbacks(it) }
            pendingPrewarmRunnable?.let { h.removeCallbacks(it) }
        }
        pendingBackgroundPolicyRunnable = null
        pendingPrewarmRunnable = null
        sparePrewarmScheduled = false
        val unusedSpare = spareWebView
        spareWebView = null
        spareContextWrapper = null
        if (unusedSpare != null) {
            runCatching {
                (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                unusedSpare.onPause()
                unusedSpare.stopLoading()
                unusedSpare.destroy()
            }
        }
        val toDestroyIds = sessions.keys.filter { it !in keepAliveTabIds }
        toDestroyIds.forEach { id ->
            sniffedMediaByTab.remove(id)
            sessions.remove(id)?.let { destroySessionSafely(it) }
        }
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            session.hostBridge?.ui = null
            session.contextWrapper?.let { wrapper ->
                runCatching { wrapper.baseContext = safeAppContext }
            }
            runCatching {
                syncKeepMediaPlayingFlags(session, keepPlaying = true, autoHybridAudio = true)
                (session.webView.parent as? ViewGroup)?.removeView(session.webView)
                session.webView.keepScreenOn = false
                session.webView.onResume()
                session.webView.resumeTimers()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
                session.lastAppliedPowerState = POWER_STATE_ACTIVE_BOUND
            }
        }
    }

    fun destroyAll() {
        poolDestroyed = true
        policyGeneration++
        mainHandlerOrNull()?.let { h ->
            pendingBackgroundPolicyRunnable?.let { h.removeCallbacks(it) }
            pendingPrewarmRunnable?.let { h.removeCallbacks(it) }
        }
        pendingBackgroundPolicyRunnable = null
        pendingPrewarmRunnable = null
        sparePrewarmScheduled = false
        val unusedSpare = spareWebView
        spareWebView = null
        spareContextWrapper = null
        if (unusedSpare != null) {
            runCatching {
                (unusedSpare.parent as? ViewGroup)?.removeView(unusedSpare)
                unusedSpare.onPause()
                unusedSpare.stopLoading()
                unusedSpare.destroy()
            }
        }
        val all = sessions.values.toList()
        sessions.clear()
        sniffedMediaByTab.clear()
        all.forEach { destroySessionSafely(it) }
    }

    private fun destroySessionSafely(session: TabWebViewSession) {
        if (!session.destroyedOnce.compareAndSet(false, true)) return
        session.isDestroyed = true
        session.hostBridge = null
        session.clearPendingClientPrompts()
        runCatching {
            val wv = session.webView
            session.layoutChangeListener?.let { listener ->
                wv.removeOnLayoutChangeListener(listener)
                session.layoutChangeListener = null
            }
            session.contextWrapper?.let { wrapper ->
                runCatching { wrapper.baseContext = wv.context.applicationContext }
            }
            syncKeepVisibleForSession(session, false)
            (wv.parent as? ViewGroup)?.removeView(wv)
            SystemWebViewEngine.clearMediaBridgeHandler(wv)
            wv.onPause()
            wv.stopLoading()
            wv.destroy()
        }
    }

    companion object {
        private const val POWER_STATE_ACTIVE_FOREGROUND = 0
        private const val POWER_STATE_ACTIVE_BOUND = 1
        private const val POWER_STATE_PAUSED_BOUND = 2
        private const val POWER_STATE_FROZEN = 3

        const val MIN_RUNNING_TABS = 1
        const val MAX_RUNNING_TABS = 20
        const val MIN_TAB_FREEZE_MINUTES = 1
        const val MAX_TAB_FREEZE_MINUTES = 10
        const val DEFAULT_TAB_FREEZE_MINUTES = 5

        @Volatile
        var detectedDeviceRamGib: Float = 4.0f

        fun shouldUseOffscreenPreRaster(): Boolean = detectedDeviceRamGib > 3.5f

        fun initDeviceRam(context: Context) {
            val totalBytes = runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
                val memInfo = android.app.ActivityManager.MemoryInfo()
                if (am != null) {
                    am.getMemoryInfo(memInfo)
                    memInfo.totalMem
                } else {
                    0L
                }
            }.getOrDefault(0L)
            if (totalBytes > 0L) {
                detectedDeviceRamGib = totalBytes.toFloat() / (1024f * 1024f * 1024f)
            }
        }

        fun computeSmartTabLimit(
            totalWebTabs: Int,
            deviceRamGib: Float = detectedDeviceRamGib
        ): Int {
            return when {
                // 2 GB RAM device
                deviceRamGib <= 2.35f -> when {
                    totalWebTabs >= 8 -> 1
                    totalWebTabs >= 5 -> 2
                    else -> 3
                }
                // 3 GB RAM device
                deviceRamGib <= 3.35f -> when {
                    totalWebTabs >= 15 -> 1
                    totalWebTabs >= 12 -> 2
                    totalWebTabs >= 10 -> 3
                    else -> 4
                }
                // 4 GB RAM device
                deviceRamGib <= 4.35f -> when {
                    totalWebTabs > 20 -> 1
                    totalWebTabs >= 18 -> 2
                    totalWebTabs >= 15 -> 3
                    totalWebTabs >= 12 -> 4
                    totalWebTabs >= 9 -> 5
                    else -> 6
                }
                // Above 4 GB RAM device
                else -> when {
                    totalWebTabs > 28 -> 1
                    totalWebTabs >= 26 -> 2
                    totalWebTabs >= 23 -> 3
                    totalWebTabs >= 20 -> 4
                    totalWebTabs >= 17 -> 5
                    totalWebTabs >= 14 -> 6
                    totalWebTabs >= 11 -> 7
                    else -> 8
                }
            }
        }

        fun computeTabControlPolicy(
            allWebTabIds: List<String>,
            activeTabId: String?,
            orderedMruTabIds: List<String>,
            smartTabControlEnabled: Boolean,
            runningTabLimitEnabled: Boolean,
            runningTabLimitCount: Int,
            forcedFrozenTabIds: Set<String> = emptySet(),
            allowFreezeActiveTab: Boolean = false,
            deviceRamGib: Float = detectedDeviceRamGib
        ): TabControlPolicyPlan {
            val distinctWebIds = allWebTabIds.distinct()
            val webSet = distinctWebIds.toSet()
            val validForcedFrozen = forcedFrozenTabIds.filter { id ->
                id in webSet && (allowFreezeActiveTab || id != activeTabId)
            }.toSet()
            val prioritized = buildList {
                if (activeTabId != null && activeTabId in webSet && activeTabId !in validForcedFrozen) {
                    add(activeTabId)
                }
                orderedMruTabIds.forEach { id ->
                    if (id in webSet && id !in validForcedFrozen && id !in this) {
                        add(id)
                    }
                }
                distinctWebIds.asReversed().forEach { id ->
                    if (id !in validForcedFrozen && id !in this) {
                        add(id)
                    }
                }
            }

            val totalWebTabs = distinctWebIds.size
            val clampedRunningLimit = runningTabLimitCount.coerceIn(MIN_RUNNING_TABS, MAX_RUNNING_TABS)

            val (allowedActiveCount, maxLivePoolSize) = when {
                runningTabLimitEnabled -> {
                    clampedRunningLimit to clampedRunningLimit
                }
                smartTabControlEnabled -> {
                    val smartLimit = computeSmartTabLimit(totalWebTabs, deviceRamGib)
                    smartLimit to smartLimit
                }
                else -> {
                    totalWebTabs.coerceAtLeast(1) to 20
                }
            }

            val activeTabIds = prioritized.take(allowedActiveCount).toSet()
            val frozenTabIds = validForcedFrozen + prioritized.drop(allowedActiveCount)
            return TabControlPolicyPlan(
                activeTabIds = activeTabIds,
                frozenTabIds = frozenTabIds,
                maxLivePoolSize = maxLivePoolSize
            )
        }
    }
}

object SystemWebViewEngine {
    private const val TAG = "SystemWebViewEngine"
    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36"
    private const val MOBILE_CHROME_FALLBACK_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Mobile Safari/537.36"
    private val CHROME_VERSION_REGEX = Regex("Chrome/(\\d+(?:\\.\\d+){0,3})", RegexOption.IGNORE_CASE)

    private val _engineInfo = MutableStateFlow(WebViewEngineInfo())
    val engineInfo: StateFlow<WebViewEngineInfo> = _engineInfo.asStateFlow()

    @Volatile
    private var cachedDefaultMobileUserAgent: String? = null
    private val lastYouTubeDnsWarmupMs = AtomicLong(0L)
    private val activeServiceWorkerPageUrl = AtomicReference("")
    private val serviceWorkerHookInstalled = AtomicBoolean(false)
    private val webViewStartUpInProgress = AtomicBoolean(false)
    @Volatile
    private var pendingPersistentCookiesAccept: Boolean? = null
    private const val INCOGNITO_PROFILE_NAME = "BrowsonIncognito"
    private val documentStartScriptWebViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    )
    private val coreDocStartScriptWebViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    )
    private val mediaSnifferHookWebViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    )
    private val mediaBridgeHandlers = Collections.synchronizedMap(
        WeakHashMap<WebView, (String) -> Unit>()
    )
    private val lastCookieFlushMs = AtomicLong(0L)
    private val backgroundIoExecutor = ThreadPoolExecutor(
        0,
        4,
        20L,
        TimeUnit.SECONDS,
        LinkedBlockingQueue()
    ) { runnable ->
        Thread(runnable, "browson-webview-io").apply { isDaemon = true }
    }

    val engineIoScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun isLocalOfflineArchiveUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        return clean.startsWith("file://", ignoreCase = true) && clean.contains("/offline_pages/")
    }

    fun isLocalhostUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isBlank()) return false
        val host = runCatching {
            Uri.parse(clean).host?.lowercase()?.removeSurrounding("[", "]")
        }.getOrNull().orEmpty()
        return host == "localhost" || host == "127.0.0.1" || host == "::1"
    }

    fun upgradeToHttpsIfNeeded(url: String, httpsOnlyMode: Boolean): String {
        val clean = url.trim()
        if (!httpsOnlyMode || !clean.startsWith("http://", ignoreCase = true)) return clean
        if (isLocalhostUrl(clean)) return clean
        return "https://" + clean.substring(7)
    }

    fun updateActivePageUrl(url: String?) {
        val clean = url?.trim().orEmpty()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            activeServiceWorkerPageUrl.set(clean)
        }
    }

    fun installServiceWorkerBlocker() {
        if (!serviceWorkerHookInstalled.compareAndSet(false, true)) return
        runCatching {
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_BASIC_USAGE) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.SERVICE_WORKER_SHOULD_INTERCEPT_REQUEST)
            ) {
                return
            }
            ServiceWorkerControllerCompat.getInstance().setServiceWorkerClient(
                object : ServiceWorkerClientCompat() {
                    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? {
                        val reqUri = request.url ?: return null
                        val reqUrl = reqUri.toString()
                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                        if (scheme != "http" && scheme != "https") return null
                        val headers = request.requestHeaders
                        val fallbackPageUrl = activeServiceWorkerPageUrl.get().orEmpty()
                        val effectivePageUrl = ContentBlockerEngine.resolveEffectivePageUrl(fallbackPageUrl, headers)

                        if (YouTubeAdBlocker.isYouTubeContext(effectivePageUrl, reqUrl, isMainFrame = request.isForMainFrame)) {
                            return YouTubeAdBlocker.shouldInterceptRequest(request, effectivePageUrl)
                        }

                        ContentBlockerEngine.shouldInterceptWebResource(request, effectivePageUrl)?.let {
                            return it
                        }

                        if (ContentBlockerEngine.state.value.adBlockerEnabled) {
                            val reqHost = reqUri.host?.lowercase()
                            val pageHost = runCatching { Uri.parse(effectivePageUrl).host?.lowercase() }.getOrNull()
                            if (com.example.network.WebViewAdBlocker.isBlockedRequest(reqUrl, reqHost, pageHost)) {
                                val inferred = ContentBlockerEngine.inferResourceType(reqUrl, headers)
                                return com.example.network.WebViewAdBlocker.blockedResponse(reqUrl, inferred)
                            }
                        }
                        val dnsCfg = com.example.network.WebViewDnsResolver.currentActiveConfig()
                        if (dnsCfg.usesCustomOrDoh && (dnsCfg.effectiveProvider.blocksAds || dnsCfg.effectiveCustomDns != null)) {
                            val reqHost = reqUri.host?.lowercase().orEmpty()
                            val pageHost = runCatching { Uri.parse(effectivePageUrl).host?.lowercase() }.getOrNull().orEmpty()
                            if (reqHost.isNotEmpty() && reqHost != pageHost) {
                                val cachedDns = com.example.network.WebViewDnsResolver.getCachedResult(
                                    reqHost,
                                    dnsCfg.effectiveProvider,
                                    dnsCfg.effectiveCustomDns
                                )
                                if (cachedDns?.isBlocked == true) {
                                    val inferred = ContentBlockerEngine.inferResourceType(reqUrl, headers)
                                    return com.example.network.WebViewAdBlocker.blockedResponse(reqUrl, inferred)
                                }
                            }
                        }
                        return null
                    }
                }
            )
        }.onFailure {
            serviceWorkerHookInstalled.set(false)
            Log.d(TAG, "ServiceWorkerControllerCompat setup skipped: ${it.message}")
        }
    }

    fun installYouTubeDocumentStartScript(webView: WebView) {
        if (!documentStartScriptWebViews.add(webView)) return
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    YouTubeAdBlocker.buildDocumentStartScript() + "\n" + buildYouTubeBackgroundPlayHookJs(),
                    YouTubeAdBlocker.DOCUMENT_START_ORIGINS
                )
            }
        }.onFailure {
            Log.d(TAG, "addDocumentStartJavaScript setup skipped: ${it.message}")
        }
    }

    fun installCoreDocumentStartScripts(webView: WebView) {
        if (!coreDocStartScriptWebViews.add(webView)) return
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                val combinedScript = buildString {
                    append(WebViewScriptBuilders.buildAntiTrackingFingerprintGuardJs()).append('\n')
                    append(com.example.network.DataSavingOptimizer.buildDataSavingJs()).append('\n')
                    append(WebViewScriptBuilders.buildColorSchemeHookJs()).append('\n')
                    append(WebViewScriptBuilders.buildNestedScrollDetectorJs()).append('\n')
                    append(WebViewScriptBuilders.buildFullscreenObserverJs()).append('\n')
                    append(WebViewBinderHelpers.VIDEO_PLAYBACK_OBSERVER_JS).append('\n')
                    append(buildYouTubeBackgroundPlayHookJs()).append('\n')
                    append(WebLoginScripts.buildLoginCaptureJs())
                }
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    combinedScript,
                    setOf("*")
                )
            }
        }.onFailure {
            Log.d(TAG, "installCoreDocumentStartScripts skipped: ${it.message}")
        }
    }

    fun configureWebViewProfile(webView: WebView, isIncognito: Boolean) {
        (webView as? BackgroundCapableWebView)?.isIncognitoImeMode = isIncognito
        if (!isIncognito) return
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)
            }
        }.onFailure {
            Log.d(TAG, "WebViewCompat.setProfile skipped: ${it.message}")
        }
    }

    fun cookieManagerForProfile(isIncognito: Boolean): CookieManager {
        if (isIncognito) {
            runCatching {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                    val profile = ProfileStore.getInstance().getOrCreateProfile(INCOGNITO_PROFILE_NAME)
                    return profile.cookieManager
                }
            }
        }
        return CookieManager.getInstance()
    }

    fun clearIncognitoProfileIfUnused(remainingSessions: Collection<TabWebViewSession>) {
        val hasLiveIncognito = remainingSessions.any { !it.isDestroyed && it.isIncognito }
        if (hasLiveIncognito) return
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                val profile = store.getProfile(INCOGNITO_PROFILE_NAME)
                if (profile != null) {
                    runCatching { profile.webStorage.deleteAllData() }
                    runCatching {
                        profile.cookieManager.removeAllCookies {
                            runCatching { profile.cookieManager.flush() }
                        }
                    }
                    runCatching { store.deleteProfile(INCOGNITO_PROFILE_NAME) }
                }
            }
        }
    }

    fun setMediaBridgeHandler(webView: WebView, handler: ((String) -> Unit)?) {
        if (handler == null) {
            mediaBridgeHandlers.remove(webView)
        } else {
            mediaBridgeHandlers[webView] = handler
        }
    }

    fun clearMediaBridgeHandler(webView: WebView) {
        mediaBridgeHandlers.remove(webView)
    }

    fun installMediaSnifferHooks(webView: WebView) {
        if (!mediaSnifferHookWebViews.add(webView)) return
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    PageMediaSniffer.buildDocumentStartMediaHookJs(),
                    setOf("*")
                )
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(
                    webView,
                    "BrowsonMediaBridge",
                    setOf("*")
                ) { view, message, _, _, _ ->
                    val data = message.data
                    if (data != null) {
                        mediaBridgeHandlers[view]?.invoke(data)
                    }
                }
            }
        }.onFailure {
            Log.d(TAG, "Media sniffer WebViewCompat hook skipped: ${it.message}")
        }
    }

    internal fun sanitizeMobileUserAgent(rawUserAgent: String?): String {
        val raw = rawUserAgent?.trim().orEmpty()
        if (raw.isEmpty()) return MOBILE_CHROME_FALLBACK_USER_AGENT
        val sanitized = raw
            .replace(Regex(";\\s*wv(?=\\s*[;)])", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*Version/\\d+(?:\\.\\d+)*\\s*", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("\\(\\s*;\\s*"), "(")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return sanitized.ifEmpty { MOBILE_CHROME_FALLBACK_USER_AGENT }
    }

    internal fun buildCompatibleUserAgentMetadata(
        desiredUserAgent: String,
        isDesktopSite: Boolean
    ): UserAgentMetadata {
        val fullVersion = CHROME_VERSION_REGEX.find(desiredUserAgent)?.groupValues?.getOrNull(1)
            ?.takeIf { it.isNotBlank() } ?: "136.0.0.0"
        val majorVersion = fullVersion.substringBefore('.').ifBlank { "136" }
        val brands = listOf(
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Google Chrome")
                .setMajorVersion(majorVersion)
                .setFullVersion(fullVersion)
                .build(),
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Chromium")
                .setMajorVersion(majorVersion)
                .setFullVersion(fullVersion)
                .build(),
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Not.A/Brand")
                .setMajorVersion("99")
                .setFullVersion("99.0.0.0")
                .build()
        )
        return UserAgentMetadata.Builder()
            .setBrandVersionList(brands)
            .setFullVersion(fullVersion)
            .setPlatform(if (isDesktopSite) "Linux" else "Android")
            .setMobile(!isDesktopSite)
            .build()
    }

    @android.annotation.SuppressLint("RestrictedApi")
    private fun applyBrowserCompatibilityIdentity(
        settings: WebSettings,
        desiredUserAgent: String,
        isDesktopSite: Boolean
    ) {
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
            }
        }
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
                WebSettingsCompat.setUserAgentMetadata(
                    settings,
                    buildCompatibleUserAgentMetadata(desiredUserAgent, isDesktopSite)
                )
            }
        }
    }

    val SUPPORTED_TRANSLATE_LANGUAGES = listOf(
        TranslateLanguageOption("en", "English"),
        TranslateLanguageOption("es", "Spanish"),
        TranslateLanguageOption("fr", "French"),
        TranslateLanguageOption("de", "German"),
        TranslateLanguageOption("hi", "Hindi"),
        TranslateLanguageOption("ar", "Arabic"),
        TranslateLanguageOption("pt", "Portuguese"),
        TranslateLanguageOption("ja", "Japanese"),
        TranslateLanguageOption("ko", "Korean"),
        TranslateLanguageOption("zh-CN", "Chinese (Simplified)"),
        TranslateLanguageOption("ru", "Russian"),
        TranslateLanguageOption("it", "Italian")
    )

    @androidx.annotation.OptIn(markerClass = [WebViewCompat.ExperimentalAsyncStartUp::class])
    fun warmUpSystemWebView(context: Context) {
        val appContext = context.applicationContext
        val pkg = runCatching { WebViewCompat.getCurrentWebViewPackage(appContext) }.getOrNull()
        val pkgName = pkg?.packageName ?: "com.google.android.webview"
        val versionName = pkg?.versionName ?: "System WebView"

        val supportsDark = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) ||
                WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)
        }.getOrDefault(false)
        val supportsSafe = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)
        }.getOrDefault(false)
        val supportsRender = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)
        }.getOrDefault(false)

        _engineInfo.value = WebViewEngineInfo(
            packageName = pkgName,
            versionName = versionName,
            isGoogleWebView = pkgName.contains("google", ignoreCase = true) ||
                pkgName.contains("chrome", ignoreCase = true) ||
                pkgName.contains("webview", ignoreCase = true),
            isWarmedUp = _engineInfo.value.isWarmedUp,
            supportsAlgorithmicDarkening = supportsDark,
            supportsSafeBrowsing = supportsSafe,
            supportsRenderProcessClient = supportsRender
        )

        if (webViewStartUpInProgress.get() || _engineInfo.value.isWarmedUp) {
            return
        }

        // Remove empty 0-byte seed files left behind by interrupted emulator/WebView writes
        runCatching {
            val webViewDataDir = File(appContext.dataDir, "app_webview")
            if (webViewDataDir.isDirectory) {
                listOf("variations_seed", "variations_seed_new").forEach { name ->
                    val seedFile = File(webViewDataDir, name)
                    if (seedFile.isFile && seedFile.length() == 0L) {
                        seedFile.delete()
                    }
                }
            }
        }

        webViewStartUpInProgress.set(true)
        runCatching {
            val config = WebViewStartUpConfig.Builder(backgroundIoExecutor).build()
            WebViewCompat.startUpWebView(
                appContext,
                config,
                WebViewCompat.WebViewStartUpCallback { _ ->
                    webViewStartUpInProgress.set(false)
                    _engineInfo.value = _engineInfo.value.copy(isWarmedUp = true)
                    installServiceWorkerBlocker()
                    ensurePersistentCookiesEnabled(pendingPersistentCookiesAccept ?: true)
                }
            )
        }.onFailure {
            webViewStartUpInProgress.set(false)
            Log.d(TAG, "startUpWebView not supported on host runtime: ${it.message}")
            installServiceWorkerBlocker()
            ensurePersistentCookiesEnabled(pendingPersistentCookiesAccept ?: true)
        }
    }

    fun preconfigureSpareWebView(webView: WebView) {
        runCatching {
            val settings = webView.settings
            if (cachedDefaultMobileUserAgent == null) {
                val rawDefault = runCatching {
                    WebSettings.getDefaultUserAgent(webView.context)
                }.getOrNull() ?: settings.userAgentString
                cachedDefaultMobileUserAgent = sanitizeMobileUserAgent(rawDefault)
            }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setNeedInitialFocus(false)
            settings.allowContentAccess = true
            @Suppress("DEPRECATION")
            run {
                settings.allowFileAccessFromFileURLs = false
                settings.allowUniversalAccessFromFileURLs = false
            }
            settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
            settings.loadsImagesAutomatically = true
            settings.blockNetworkImage = false
            runCatching { settings.offscreenPreRaster = false }
            runCatching {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
                    WebSettingsCompat.setBackForwardCacheEnabled(settings, true)
                }
            }
            cachedDefaultMobileUserAgent?.let { ua ->
                if (settings.userAgentString != ua) {
                    settings.userAgentString = ua
                }
                applyBrowserCompatibilityIdentity(settings, ua, isDesktopSite = false)
            }
        }
    }

    fun applySettings(webView: WebView, config: WebViewRuntimeConfig) {
        val settings = webView.settings
        if (cachedDefaultMobileUserAgent == null) {
            val rawDefault = runCatching {
                WebSettings.getDefaultUserAgent(webView.context)
            }.getOrNull() ?: settings.userAgentString
            cachedDefaultMobileUserAgent = sanitizeMobileUserAgent(rawDefault)
        }

        val isPrivate = config.isPrivateSession
        if (settings.javaScriptEnabled != config.javaScriptEnabled) {
            settings.javaScriptEnabled = config.javaScriptEnabled
        }
        applyPrivateBrowsingFlags(webView, settings, isPrivate)
        if (!settings.useWideViewPort) settings.useWideViewPort = true
        if (!settings.loadWithOverviewMode) settings.loadWithOverviewMode = true
        if (settings.supportZoom() != config.forceEnableZoom) {
            settings.setSupportZoom(config.forceEnableZoom)
        }
        if (settings.builtInZoomControls != config.forceEnableZoom) {
            settings.builtInZoomControls = config.forceEnableZoom
        }
        if (settings.displayZoomControls) settings.displayZoomControls = false
        val desiredTextZoom = config.textZoomPercent.coerceIn(70, 150)
        if (settings.textZoom != desiredTextZoom) {
            settings.textZoom = desiredTextZoom
        }
        val desiredMixedContent = if (config.httpsOnlyMode) {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        } else {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        if (settings.mixedContentMode != desiredMixedContent) {
            settings.mixedContentMode = desiredMixedContent
        }
        if (settings.mediaPlaybackRequiresUserGesture) settings.mediaPlaybackRequiresUserGesture = false
        if (settings.javaScriptCanOpenWindowsAutomatically) settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setNeedInitialFocus(false)
        if (settings.allowFileAccess != config.allowFileAccess) {
            settings.allowFileAccess = config.allowFileAccess
        }
        if (!settings.allowContentAccess) settings.allowContentAccess = true
        @Suppress("DEPRECATION")
        run {
            if (settings.allowFileAccessFromFileURLs) settings.allowFileAccessFromFileURLs = false
            if (settings.allowUniversalAccessFromFileURLs) settings.allowUniversalAccessFromFileURLs = false
        }
        if (!settings.loadsImagesAutomatically) settings.loadsImagesAutomatically = true
        if (settings.blockNetworkImage) settings.blockNetworkImage = false
        runCatching {
            val wantPreRaster = TabWebViewPool.shouldUseOffscreenPreRaster()
            if (settings.offscreenPreRaster != wantPreRaster) {
                settings.offscreenPreRaster = wantPreRaster
            }
        }

        val desiredUa = if (config.isDesktopSite) {
            DESKTOP_USER_AGENT
        } else {
            cachedDefaultMobileUserAgent ?: settings.userAgentString
        }
        if (settings.userAgentString != desiredUa) {
            settings.userAgentString = desiredUa
            runCatching { webView.setInitialScale(0) }
        }
        applyBrowserCompatibilityIdentity(settings, desiredUa, isDesktopSite = config.isDesktopSite)
        val targetLayoutAlgorithm = if (config.textWrapEnabled) {
            WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING
        } else {
            WebSettings.LayoutAlgorithm.NORMAL
        }
        if (settings.layoutAlgorithm != targetLayoutAlgorithm) {
            settings.layoutAlgorithm = targetLayoutAlgorithm
        }

        // Keep WebView default LAYER_TYPE_NONE so hardware-accelerated <video> and WebGL/WebGPU surfaces compose cleanly
        if (webView.layerType != View.LAYER_TYPE_NONE) {
            webView.setLayerType(View.LAYER_TYPE_NONE, null)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                if (webView.rendererRequestedPriority != WebView.RENDERER_PRIORITY_IMPORTANT ||
                    webView.rendererPriorityWaivedWhenNotVisible
                ) {
                    webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                }
            }
        }
        if (!webView.isVerticalScrollBarEnabled) webView.isVerticalScrollBarEnabled = true
        if (!webView.isHorizontalScrollBarEnabled) webView.isHorizontalScrollBarEnabled = true
        if (!webView.isScrollbarFadingEnabled) webView.isScrollbarFadingEnabled = true

        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                WebSettingsCompat.setSafeBrowsingEnabled(settings, config.safeBrowsingEnabled)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                settings.safeBrowsingEnabled = config.safeBrowsingEnabled
            }
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)
            ) {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, config.isDarkWeb)
            } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(
                    settings,
                    if (config.isDarkWeb) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF
                )
            }
        }

        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.BACK_FORWARD_CACHE)) {
                WebSettingsCompat.setBackForwardCacheEnabled(settings, true)
            }
        }

        runCatching {
            val cookieManager = cookieManagerForProfile(isPrivate)
            cookieManager.setAcceptCookie(config.acceptCookies)
            cookieManager.setAcceptThirdPartyCookies(
                webView,
                config.acceptCookies && !config.blockThirdPartyCookies && !isPrivate
            )
        }
    }

    /**
     * Configures WebSettings and WebView Autofill flags for Private Browsing (Incognito) mode.
     * Disables DOM storage, Web SQL database, form-data persistence, geolocation tracking,
     * Android Autofill exposure, and switches cache to LOAD_NO_CACHE.
     */
    fun applyPrivateBrowsingFlags(
        webView: WebView,
        settings: WebSettings,
        privateBrowsingEnabled: Boolean
    ) {
        settings.domStorageEnabled = !privateBrowsingEnabled
        @Suppress("DEPRECATION")
        settings.databaseEnabled = !privateBrowsingEnabled
        settings.cacheMode = if (privateBrowsingEnabled) {
            WebSettings.LOAD_NO_CACHE
        } else {
            WebSettings.LOAD_DEFAULT
        }
        @Suppress("DEPRECATION")
        runCatching {
            settings.saveFormData = !privateBrowsingEnabled
            settings.setGeolocationEnabled(!privateBrowsingEnabled)
            if (privateBrowsingEnabled) {
                WebViewDatabase.getInstance(webView.context).clearFormData()
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = if (privateBrowsingEnabled) {
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            } else {
                View.IMPORTANT_FOR_AUTOFILL_AUTO
            }
        }
        (webView as? BackgroundCapableWebView)?.isIncognitoImeMode = privateBrowsingEnabled
    }

    @JvmOverloads
    fun buildSearchUrl(
        query: String,
        engineName: String,
        customEngines: List<com.example.data.CustomSearchEngine> = emptyList()
    ): String {
        val trimmed = query.trim()
        val matchedCustom = customEngines.firstOrNull { it.name.equals(engineName, ignoreCase = true) }
        if (matchedCustom != null) {
            return com.example.data.SiteSettingsStore.resolveSearchTemplateUrl(matchedCustom.urlTemplate, trimmed)
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return when {
            engineName.equals("DuckDuckGo", ignoreCase = true) ->
                "https://duckduckgo.com/?q=$encoded"
            engineName.equals("Bing", ignoreCase = true) ->
                "https://www.bing.com/search?q=$encoded"
            engineName.equals("Brave Search", ignoreCase = true) ->
                "https://search.brave.com/search?q=$encoded"
            engineName.equals("Yahoo", ignoreCase = true) ->
                "https://search.yahoo.com/search?p=$encoded"
            engineName.equals("Ecosia", ignoreCase = true) ->
                "https://www.ecosia.org/search?q=$encoded"
            else ->
                "https://www.google.com/search?q=$encoded"
        }
    }

    private val HOST_LABEL_REGEX = Regex("^[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?$")
    private val TLD_REGEX = Regex("^[a-zA-Z]{2,63}$")
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )

    fun isValidWebsite(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty() || trimmed.contains(" ")) return false
        if (trimmed.equals("about:blank", ignoreCase = true)) return true

        val lower = trimmed.lowercase()
        val hasExplicitScheme = lower.contains("://")
        if (hasExplicitScheme && !lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false
        }
        if (!hasExplicitScheme && (
                lower.startsWith("javascript:") ||
                    lower.startsWith("ftp:") ||
                    lower.startsWith("data:") ||
                    lower.startsWith("://")
                )
        ) {
            return false
        }

        val candidate = if (hasExplicitScheme) trimmed else "https://$trimmed"
        val authorityAndPath = candidate.substringBefore('?').substringBefore('#')
        val uri = runCatching { java.net.URI(candidate) }.getOrNull()
            ?: runCatching { java.net.URI(authorityAndPath) }.getOrNull()
            ?: return false
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return false
        if (uri.port < -1 || uri.port > 65535) return false

        if (host.equals("localhost", ignoreCase = true)) return true
        if (IPV4_REGEX.matches(host)) return true
        if (host.startsWith(".") || host.endsWith(".") || host.contains("..")) return false

        val labels = host.split(".")
        if (labels.size < 2) return false
        if (!labels.all { HOST_LABEL_REGEX.matches(it) }) return false
        return TLD_REGEX.matches(labels.last())
    }

    fun isMalformedWebsiteInput(input: String): Boolean {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return false
        if (isValidWebsite(trimmed)) return false

        val lower = trimmed.lowercase()
        if (lower.contains("://") ||
            lower.startsWith("http:") ||
            lower.startsWith("https:") ||
            lower.startsWith("www.") ||
            lower.startsWith("javascript:") ||
            lower.startsWith("ftp:") ||
            lower.startsWith("data:")
        ) {
            return true
        }

        return !trimmed.contains(" ") &&
            trimmed.contains(".") &&
            !trimmed.all { it.isDigit() || it == '.' }
    }

    fun resolveValidWebsiteUrl(input: String, httpsOnly: Boolean = true): String? {
        val trimmed = input.trim()
        if (!isValidWebsite(trimmed)) return null
        if (trimmed.equals("about:blank", ignoreCase = true)) return "about:blank"

        return when {
            trimmed.startsWith("http://", ignoreCase = true) -> {
                if (httpsOnly &&
                    !trimmed.startsWith("http://localhost", ignoreCase = true) &&
                    !trimmed.startsWith("http://127.0.0.1", ignoreCase = true)
                ) {
                    "https://" + trimmed.substring(7)
                } else {
                    "http://" + trimmed.substring(7)
                }
            }
            trimmed.startsWith("https://", ignoreCase = true) -> {
                "https://" + trimmed.substring(8)
            }
            trimmed.startsWith("localhost", ignoreCase = true) ||
                trimmed.startsWith("127.0.0.1") -> {
                "http://$trimmed"
            }
            else -> "https://$trimmed"
        }
    }

    @JvmOverloads
    fun formatAddressOrSearch(
        input: String,
        engineName: String,
        httpsOnly: Boolean = true,
        customEngines: List<com.example.data.CustomSearchEngine> = emptyList()
    ): String {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return ""
        val validUrl = resolveValidWebsiteUrl(trimmed, httpsOnly = httpsOnly)
        if (validUrl != null) return validUrl
        return when {
            trimmed.startsWith("file://", ignoreCase = true) ||
                trimmed.startsWith("about:", ignoreCase = true) ||
                trimmed.startsWith("view-source:", ignoreCase = true) -> trimmed
            else -> buildSearchUrl(trimmed, engineName, customEngines)
        }
    }

    fun buildTranslateUrl(url: String, targetLangCode: String): String {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return ""
        val encoded = URLEncoder.encode(cleanUrl, "UTF-8")
        return "https://translate.google.com/translate?sl=auto&tl=$targetLangCode&u=$encoded"
    }

    fun buildShareUrlIntent(title: String?, url: String): Intent {
        val cleanTitle = title?.trim().orEmpty()
        val cleanUrl = url.trim()
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, cleanUrl)
            if (cleanTitle.isNotEmpty()) {
                putExtra(Intent.EXTRA_SUBJECT, cleanTitle)
                putExtra(Intent.EXTRA_TITLE, cleanTitle)
            }
        }
    }

    fun sharePageUrl(context: Context, title: String?, url: String): Boolean {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return false
        return runCatching {
            val sendIntent = buildShareUrlIntent(title, cleanUrl)
            val chooser = Intent.createChooser(sendIntent, "Share URL").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun extractCleanDomain(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val host = runCatching { Uri.parse(trimmed).host }.getOrNull()
        if (!host.isNullOrBlank()) {
            return if (host.startsWith("www.", ignoreCase = true)) host.substring(4) else host
        }
        val withoutScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed.substring(8)
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed.substring(7)
            else -> trimmed
        }
        val hostPart = withoutScheme
            .substringBefore("/")
            .substringBefore("?")
            .substringBefore("#")
        return (if (hostPart.startsWith("www.", ignoreCase = true)) hostPart.substring(4) else hostPart)
            .ifBlank { trimmed }
    }

    fun printOrSaveAsPdf(context: Context, webView: WebView, title: String): Boolean {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
            val jobName = (title.ifBlank { "Browson_Page" }).take(60)
            val adapter = webView.createPrintDocumentAdapter(jobName)
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        }.getOrDefault(false)
    }

    fun captureViewportScreenshot(context: Context, webView: WebView): ScreenshotResult? {
        if (webView.width <= 0 || webView.height <= 0) return null
        return runCatching {
            val bitmap = Bitmap.createBitmap(webView.width, webView.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            webView.draw(canvas)

            val fileName = "browson_${System.currentTimeMillis()}.png"
            val cacheDir = File(context.cacheDir, "screenshots").apply { mkdirs() }
            val cacheFile = File(cacheDir, fileName)
            FileOutputStream(cacheFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }

            val shareUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            }.getOrNull()

            var savedLocation = "App Cache (${cacheFile.name})"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Browson")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val mediaUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    if (mediaUri != null) {
                        resolver.openOutputStream(mediaUri)?.use { out ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                        }
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(mediaUri, values, null, null)
                        savedLocation = "Pictures/Browson/$fileName"
                    }
                }
            }

            ScreenshotResult(
                bitmap = bitmap,
                shareUri = shareUri,
                displayLocation = savedLocation
            )
        }.getOrNull()
    }

    fun normalizePreviewPageKey(rawUrl: String?): String {
        val raw = rawUrl?.trim()?.substringBefore('#').orEmpty()
        if (raw.isBlank() || raw.equals("about:blank", ignoreCase = true)) return ""
        return runCatching {
            val uri = Uri.parse(raw)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (scheme.isNotBlank() && host.isNotBlank()) {
                val portPart = if (uri.port != -1) ":${uri.port}" else ""
                val path = uri.encodedPath?.takeIf { it.isNotEmpty() } ?: "/"
                val query = uri.encodedQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
                "$scheme://$host$portPart$path$query"
            } else {
                raw
            }
        }.getOrDefault(raw)
    }

    const val PREVIEW_CAPTURE_MIN_PROGRESS: Int = 99
    const val PREVIEW_CAPTURE_DELAY_MS: Long = 1000L
    const val DUPLICATE_POPUP_WINDOW_MS: Long = 1500L

    fun normalizeUrlForDuplicateCheck(rawUrl: String?): String {
        val raw = rawUrl?.trim().orEmpty()
        if (raw.isBlank()) return ""
        return runCatching {
            val uri = Uri.parse(raw)
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase()?.removePrefix("www.").orEmpty()
            if (scheme.isNotBlank() && host.isNotBlank()) {
                val portPart = when {
                    uri.port == -1 -> ""
                    scheme == "http" && uri.port == 80 -> ""
                    scheme == "https" && uri.port == 443 -> ""
                    else -> ":${uri.port}"
                }
                val path = uri.encodedPath.orEmpty().trimEnd('/').ifEmpty { "/" }
                val query = uri.encodedQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
                "$scheme://$host$portPart$path$query"
            } else {
                raw.substringBefore('#').trimEnd('/')
            }
        }.getOrDefault(raw.substringBefore('#').trimEnd('/'))
    }

    fun isDuplicateSamePagePopup(targetUrl: String?, currentPageUrl: String?): Boolean {
        val targetKey = normalizeUrlForDuplicateCheck(targetUrl)
        val currentKey = normalizeUrlForDuplicateCheck(currentPageUrl)
        return targetKey.isNotBlank() && currentKey.isNotBlank() && targetKey == currentKey
    }

    fun shouldSuppressRapidDuplicatePopup(
        targetUrl: String?,
        lastOpenedKey: String?,
        lastOpenedAtMs: Long,
        nowMs: Long,
        windowMs: Long = DUPLICATE_POPUP_WINDOW_MS
    ): Boolean {
        val key = normalizeUrlForDuplicateCheck(targetUrl)
        return key.isNotBlank() &&
            key == lastOpenedKey &&
            lastOpenedAtMs > 0L &&
            (nowMs - lastOpenedAtMs) in 0L until windowMs
    }

    fun shouldCapturePreviewAtProgress(progressPercent: Int, lastCapturedProgress: Int): Boolean {
        if (progressPercent !in PREVIEW_CAPTURE_MIN_PROGRESS..100) return false
        return lastCapturedProgress < PREVIEW_CAPTURE_MIN_PROGRESS
    }

    fun shouldKeepWebViewScreenOn(
        isScreenActive: Boolean,
        isVideoPlaying: Boolean,
        isAudioOnlyPlaying: Boolean,
        isFullscreen: Boolean,
        pageUrl: String?
    ): Boolean {
        if (!isScreenActive) return false
        if (isPureBenchmarkHost(pageUrl)) return true
        if (isVideoPlaying) return true
        if (isAudioOnlyPlaying) return false
        return isFullscreen
    }

    fun isBitmapVisuallyBlank(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 12).coerceAtLeast(1)
        val stepY = (h / 16).coerceAtLeast(1)
        // Skip the very top strip where a thin loading bar or hairline border can sit
        // on an otherwise empty dark/white frame.
        val startY = (h * 0.04f).toInt().coerceIn(0, (h - 1).coerceAtLeast(0))
        var refColor = 0
        var hasRef = false
        var nonUniformCount = 0
        var y = startY
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                if (!hasRef) {
                    refColor = px
                    hasRef = true
                } else if (px != refColor) {
                    val dr = abs(android.graphics.Color.red(px) - android.graphics.Color.red(refColor))
                    val dg = abs(android.graphics.Color.green(px) - android.graphics.Color.green(refColor))
                    val db = abs(android.graphics.Color.blue(px) - android.graphics.Color.blue(refColor))
                    if (dr + dg + db > 18) {
                        nonUniformCount++
                        if (nonUniformCount >= 6) return false
                    }
                }
                x += stepX
            }
            y += stepY
        }
        return true
    }

    private fun compressToRgb565Preview(source: Bitmap, jpegQuality: Int): Bitmap? {
        if (source.isRecycled) return null
        return runCatching {
            if (jpegQuality in 1..99) {
                val baos = ByteArrayOutputStream()
                if (source.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos)) {
                    val bytes = baos.toByteArray()
                    val opts = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                    if (decoded != null && !decoded.isRecycled) {
                        return@runCatching decoded
                    }
                }
            }
            if (source.config == Bitmap.Config.RGB_565) {
                source.copy(Bitmap.Config.RGB_565, false)
            } else {
                source.copy(Bitmap.Config.RGB_565, false)
            }
        }.getOrNull()
    }

    private tailrec fun findHostActivity(context: Context?): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findHostActivity(context.baseContext)
        else -> null
    }

    @JvmOverloads
    fun captureTabPreviewBitmap(
        webView: WebView,
        maxWidthPx: Int = 200,
        jpegQuality: Int = 40,
        backgroundColor: Int = android.graphics.Color.WHITE,
        requireAtTop: Boolean = true
    ): Bitmap? {
        if (webView.width <= 0 || webView.height <= 0) return null
        if (requireAtTop && webView.scrollY > 4) return null
        return runCatching {
            val targetWidth = minOf(webView.width, maxWidthPx).coerceAtLeast(1)
            val scale = targetWidth.toFloat() / webView.width.toFloat()
            val targetHeight = (webView.height * scale).toInt().coerceAtLeast(1)
            val rawBitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(rawBitmap)
            canvas.drawColor(backgroundColor)
            canvas.scale(scale, scale)
            webView.draw(canvas)

            val compressed = compressToRgb565Preview(rawBitmap, jpegQuality)
            if (compressed != null && !compressed.isRecycled) {
                rawBitmap.recycle()
                compressed
            } else {
                rawBitmap.takeIf { !it.isRecycled }
            }
        }.getOrNull()
    }

    fun captureTopTabPreviewBitmap(
        webView: WebView,
        maxWidthPx: Int = 200,
        jpegQuality: Int = 40,
        backgroundColor: Int = android.graphics.Color.WHITE,
        allowPixelCopy: Boolean = true,
        shouldCancel: () -> Boolean = { false },
        onCaptured: (Bitmap?) -> Unit
    ) {
        if (shouldCancel() || webView.width <= 0 || webView.height <= 0) {
            onCaptured(null)
            return
        }

        // Always prefer drawing directly from this specific WebView instance first so stale
        // window pixels from a closed or previously displayed tab can never bleed into the snapshot.
        val directDraw = captureTabPreviewBitmap(
            webView = webView,
            maxWidthPx = maxWidthPx,
            jpegQuality = jpegQuality,
            backgroundColor = backgroundColor,
            requireAtTop = false
        )
        val validDirect = directDraw?.takeIf { !isBitmapVisuallyBlank(it) }
        if (validDirect != null) {
            onCaptured(validDirect)
            return
        }
        if (directDraw != null && !directDraw.isRecycled) {
            directDraw.recycle()
        }

        val hostWindow = if (allowPixelCopy &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            webView.isAttachedToWindow &&
            webView.windowVisibility == View.VISIBLE
        ) {
            findHostActivity(webView.context)?.window
        } else {
            null
        }

        if (hostWindow != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val location = IntArray(2)
            webView.getLocationInWindow(location)
            val decor = hostWindow.decorView
            val left = location[0].coerceIn(0, decor.width)
            val top = location[1].coerceIn(0, decor.height)
            val right = (location[0] + webView.width).coerceIn(left, decor.width)
            val bottom = (location[1] + webView.height).coerceIn(top, decor.height)
            if (right - left > 4 && bottom - top > 4) {
                val targetWidth = minOf(webView.width, maxWidthPx).coerceAtLeast(1)
                val targetHeight = (webView.height * (targetWidth.toFloat() / webView.width.toFloat()))
                    .toInt()
                    .coerceAtLeast(1)
                val copyBitmap = runCatching {
                    Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                }.getOrNull()
                if (copyBitmap != null) {
                    val srcRect = Rect(left, top, right, bottom)
                    val started = runCatching {
                        PixelCopy.request(
                            hostWindow,
                            srcRect,
                            copyBitmap,
                            { copyResult ->
                                if (shouldCancel()) {
                                    if (!copyBitmap.isRecycled) copyBitmap.recycle()
                                    onCaptured(null)
                                    return@request
                                }
                                if (copyResult == PixelCopy.SUCCESS) {
                                    val compressed = compressToRgb565Preview(copyBitmap, jpegQuality)
                                    if (!copyBitmap.isRecycled) copyBitmap.recycle()
                                    if (compressed != null && !isBitmapVisuallyBlank(compressed)) {
                                        onCaptured(compressed)
                                        return@request
                                    }
                                    if (compressed != null && !compressed.isRecycled) {
                                        compressed.recycle()
                                    }
                                } else if (!copyBitmap.isRecycled) {
                                    copyBitmap.recycle()
                                }
                                onCaptured(null)
                            },
                            Handler(Looper.getMainLooper())
                        )
                        true
                    }.getOrDefault(false)
                    if (started) return
                    if (!copyBitmap.isRecycled) copyBitmap.recycle()
                }
            }
        }

        onCaptured(null)
    }

    fun resolveDesktopUrlIfMobileSubdomain(currentUrl: String?): String? {
        val raw = currentUrl?.trim() ?: return null
        if (raw.isBlank() || !raw.startsWith("http", ignoreCase = true)) return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val host = uri.host ?: return null
        val newHost = when {
            host.startsWith("mobile.", ignoreCase = true) -> host.substring(7)
            host.startsWith("m.", ignoreCase = true) -> {
                val remainder = host.substring(2)
                if (remainder.count { it == '.' } >= 1) "www.$remainder" else null
            }
            host.contains(".m.", ignoreCase = true) -> host.replaceFirst(".m.", ".", ignoreCase = true)
            else -> null
        } ?: return null
        return uri.buildUpon().authority(newHost).build().toString()
    }

    fun extractHtmlSource(webView: WebView, onExtracted: (String) -> Unit) {
        val script = "(function(){ return document.documentElement ? document.documentElement.outerHTML : ''; })();"
        webView.evaluateJavascript(script) { raw ->
            val decoded = decodeJsStringResult(raw)
            onExtracted(decoded)
        }
    }

    internal fun decodeJsStringResult(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching {
            val tokener = JSONTokener(raw).nextValue()
            tokener as? String ?: raw
        }.getOrDefault(raw)
    }

    // Offline Pages (.mht web archive storage via WebView.saveWebArchive)
    fun saveOfflineArchive(
        context: Context,
        webView: WebView,
        title: String,
        url: String,
        onResult: (OfflinePageItem?) -> Unit
    ) {
        val dir = File(context.filesDir, "offline_pages").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val archiveFile = File(dir, "$id.mht")
        webView.saveWebArchive(archiveFile.absolutePath, false) { savedPath ->
            if (savedPath.isNullOrBlank() || !File(savedPath).exists()) {
                onResult(null)
                return@saveWebArchive
            }
            val file = File(savedPath)
            val item = OfflinePageItem(
                id = id,
                title = title.ifBlank { url }.take(120),
                url = url,
                filePath = file.absolutePath,
                sizeBytes = file.length(),
                savedAt = System.currentTimeMillis()
            )
            saveOfflineIndexItem(context, item)
            onResult(item)
        }
    }

    fun loadOfflinePages(context: Context): List<OfflinePageItem> {
        val indexFile = File(File(context.filesDir, "offline_pages"), "index.json")
        if (!indexFile.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(indexFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val filePath = obj.optString("filePath")
                    if (filePath.isNotBlank() && File(filePath).exists()) {
                        add(
                            OfflinePageItem(
                                id = obj.getString("id"),
                                title = obj.optString("title"),
                                url = obj.optString("url"),
                                filePath = filePath,
                                sizeBytes = obj.optLong("sizeBytes"),
                                savedAt = obj.optLong("savedAt")
                            )
                        )
                    }
                }
            }.sortedByDescending { it.savedAt }
        }.getOrDefault(emptyList())
    }

    fun deleteOfflinePage(context: Context, id: String): List<OfflinePageItem> {
        val current = loadOfflinePages(context)
        val target = current.firstOrNull { it.id == id }
        target?.let { runCatching { File(it.filePath).delete() } }
        val updated = current.filterNot { it.id == id }
        writeOfflineIndex(context, updated)
        return updated
    }

    private fun saveOfflineIndexItem(context: Context, item: OfflinePageItem) {
        val updated = listOf(item) + loadOfflinePages(context).filterNot { it.id == item.id }
        writeOfflineIndex(context, updated)
    }

    private fun writeOfflineIndex(context: Context, items: List<OfflinePageItem>) {
        val dir = File(context.filesDir, "offline_pages").apply { mkdirs() }
        val indexFile = File(dir, "index.json")
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("filePath", item.filePath)
                    put("sizeBytes", item.sizeBytes)
                    put("savedAt", item.savedAt)
                }
            )
        }
        runCatching { indexFile.writeText(arr.toString()) }
    }

    fun getCookiesForUrl(url: String): String {
        if (url.isBlank()) return ""
        return runCatching { CookieManager.getInstance().getCookie(url) ?: "" }.getOrDefault("")
    }

    fun schedulePersistentCookiesEnabled(acceptCookies: Boolean = true) {
        pendingPersistentCookiesAccept = acceptCookies
    }

    fun ensurePersistentCookiesEnabled(acceptCookies: Boolean = true) {
        pendingPersistentCookiesAccept = acceptCookies
        if (webViewStartUpInProgress.get()) {
            return
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(acceptCookies)
        }
    }

    @JvmOverloads
    fun flushCookies(force: Boolean = false) {
        val now = runCatching { android.os.SystemClock.uptimeMillis() }.getOrElse { System.currentTimeMillis() }
        if (!force) {
            val prev = lastCookieFlushMs.get()
            if (prev != 0L && now - prev < 15_000L) return
            if (!lastCookieFlushMs.compareAndSet(prev, now)) return
        } else {
            lastCookieFlushMs.set(now)
        }
        backgroundIoExecutor.execute {
            runCatching {
                CookieManager.getInstance().flush()
            }
        }
    }

    fun warmUpYouTubeHosts() {
        val now = runCatching { android.os.SystemClock.uptimeMillis() }.getOrElse { System.currentTimeMillis() }
        val prev = lastYouTubeDnsWarmupMs.get()
        if (now - prev < 60_000L && prev != 0L) return
        if (!lastYouTubeDnsWarmupMs.compareAndSet(prev, now)) return
        val dnsCfg = com.example.network.WebViewDnsResolver.currentActiveConfig()
        listOf(
            "m.youtube.com",
            "www.youtube.com",
            "i.ytimg.com",
            "s.ytimg.com",
            "yt3.ggpht.com",
            "redirector.googlevideo.com",
            "youtubei.googleapis.com"
        ).forEach { host ->
            com.example.network.WebViewDnsResolver.prefetchHostAsync(
                host = host,
                provider = dnsCfg.effectiveProvider,
                customDns = dnsCfg.effectiveCustomDns
            )
        }
    }

    fun clearAllWebViewData(
        webView: WebView? = null,
        clearCache: Boolean = true,
        clearCookies: Boolean = true,
        onComplete: () -> Unit = {}
    ) {
        if (clearCache) {
            runCatching {
                webView?.clearCache(true)
                webView?.clearFormData()
                webView?.clearHistory()
                WebStorage.getInstance().deleteAllData()
            }
        }
        if (clearCookies) {
            runCatching {
                val cookieManager = CookieManager.getInstance()
                cookieManager.removeAllCookies {
                    cookieManager.flush()
                    onComplete()
                }
                return
            }
        }
        onComplete()
    }

    fun clearPrivateBrowsingSession(
        context: Context,
        webView: WebView? = null,
        onComplete: () -> Unit = {}
    ) {
        runCatching {
            webView?.stopLoading()
            webView?.clearHistory()
            webView?.clearFormData()
            webView?.clearCache(true)
            webView?.clearSslPreferences()
            @Suppress("DEPRECATION")
            val webDb = WebViewDatabase.getInstance(context.applicationContext)
            @Suppress("DEPRECATION")
            webDb?.clearFormData()
            @Suppress("DEPRECATION")
            webDb?.clearHttpAuthUsernamePassword()
        }
        val handledByMultiProfile = runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                val profile = store.getProfile(INCOGNITO_PROFILE_NAME)
                if (profile != null) {
                    runCatching { profile.webStorage.deleteAllData() }
                    profile.cookieManager.removeAllCookies {
                        runCatching { profile.cookieManager.flush() }
                        runCatching { store.deleteProfile(INCOGNITO_PROFILE_NAME) }
                        onComplete()
                    }
                    return
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (handledByMultiProfile) {
            onComplete()
            return
        }
        runCatching {
            WebStorage.getInstance().deleteAllData()
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies {
                cookieManager.flush()
                onComplete()
            }
            return
        }
        onComplete()
    }

    private fun extractHostLower(raw: String): String? {
        val uriHost = runCatching { Uri.parse(raw).host?.lowercase() }.getOrNull()
        if (!uriHost.isNullOrBlank()) return uriHost.trimEnd('.')
        val noScheme = raw.substringAfter("://", raw)
        val authority = noScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val host = authority.substringAfter('@').substringBefore(':').trim().lowercase().trimEnd('.')
        return host.takeIf { it.isNotEmpty() }
    }

    fun isPureBenchmarkHost(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val host = extractHostLower(raw) ?: return false
        return host == "browserbench.org" ||
            host.endsWith(".browserbench.org") ||
            host == "gpuscore.com" ||
            host.endsWith(".gpuscore.com")
    }

    fun isYouTubeUrl(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val host = extractHostLower(raw) ?: return false
        return host == "youtube.com" ||
            host == "m.youtube.com" ||
            host == "www.youtube.com" ||
            host == "youtu.be" ||
            (host.endsWith(".youtube.com") && host != "studio.youtube.com" && host != "accounts.youtube.com")
    }

    fun isYouTubeShortsUrl(url: String?): Boolean {
        if (!isYouTubeUrl(url)) return false
        val raw = url?.trim().orEmpty()
        val path = runCatching { Uri.parse(raw).path.orEmpty() }.getOrElse {
            raw.substringAfter("://", raw).substringAfter('/', "").substringBefore('?').substringBefore('#').let { "/$it" }
        }.lowercase()
        return path == "/shorts" || path.startsWith("/shorts/")
    }

    fun extractYouTubeVideoId(url: String?): String? {
        if (!isYouTubeUrl(url)) return null
        val raw = url?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parsed = runCatching { Uri.parse(raw) }.getOrNull()
        val host = extractHostLower(raw).orEmpty()
        val path = (parsed?.path ?: raw.substringAfter("://", raw).substringAfter('/', "").substringBefore('?').substringBefore('#').let { "/$it" })
        val idCandidate = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/')
            path.startsWith("/watch", ignoreCase = true) -> parsed?.getQueryParameter("v")
                ?: raw.substringAfter("v=", "").substringBefore('&').substringBefore('#')
            path.startsWith("/shorts/", ignoreCase = true) -> path.removePrefix("/shorts/").substringBefore('/')
            path.startsWith("/embed/", ignoreCase = true) -> path.removePrefix("/embed/").substringBefore('/')
            path.startsWith("/live/", ignoreCase = true) -> path.removePrefix("/live/").substringBefore('/')
            else -> null
        }?.trim().orEmpty()
        return idCandidate.takeIf { it.matches(Regex("[A-Za-z0-9_-]{6,20}")) }
    }

    fun extractYouTubeVideoThumbnailUrl(url: String?): String? {
        val videoId = extractYouTubeVideoId(url) ?: return null
        return "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
    }

    fun resolveMediaTitleOrDomain(
        mediaTitle: String?,
        pageTitle: String?,
        pageUrl: String?
    ): String {
        val cleanDomain = extractCleanDomain(pageUrl.orEmpty()).trim()
        fun cleanCandidate(raw: String?): String? {
            var candidate = raw?.trim().orEmpty()
            if (candidate.isBlank()) return null
            if (isYouTubeUrl(pageUrl)) {
                candidate = candidate
                    .removeSuffix(" - YouTube")
                    .removeSuffix(" - YouTube Music")
                    .trim()
            }
            if (candidate.isBlank()) return null
            if (candidate.equals("YouTube", ignoreCase = true)) return null
            if (candidate.equals("Web Video", ignoreCase = true)) return null
            if (candidate.startsWith("http://", ignoreCase = true) ||
                candidate.startsWith("https://", ignoreCase = true) ||
                candidate.startsWith("about:", ignoreCase = true)
            ) {
                return null
            }
            if (cleanDomain.isNotBlank() && candidate.equals(cleanDomain, ignoreCase = true)) {
                return null
            }
            return candidate
        }
        return cleanCandidate(mediaTitle)
            ?: cleanCandidate(pageTitle)
            ?: cleanDomain.ifBlank { "Browson" }
    }

    fun buildForcePauseMediaJs(): String = """
        (function(){
            try {
                window.__browsonAllowBgPause = true;
                var list = document.querySelectorAll('video,audio');
                for (var i = 0; i < list.length; i++) {
                    try { list[i].pause(); } catch (e) {}
                }
            } finally {
                window.__browsonAllowBgPause = false;
            }
        })();
    """.trimIndent()

    fun buildPlayMediaJs(): String = """
        (function(){
            try {
                window.__browsonAllowBgPause = false;
                var pickMedia = function() {
                    var primary = document.querySelector('video.html5-main-video');
                    if (primary) return primary;
                    var list = document.querySelectorAll('video,audio');
                    for (var i = 0; i < list.length; i++) {
                        var el = list[i];
                        if (el && (el.currentSrc || el.src || el.readyState > 0)) return el;
                    }
                    return list.length > 0 ? list[0] : null;
                };
                var m = pickMedia();
                if (!m) return 'none';
                var attemptPlay = function(el, canRetry) {
                    try {
                        var p = el.play();
                        if (p && typeof p.catch === 'function') {
                            p.catch(function() {
                                if (canRetry) {
                                    setTimeout(function() { attemptPlay(el, false); }, 140);
                                }
                            });
                        }
                    } catch (e) {}
                };
                attemptPlay(m, true);
                return 'ok';
            } catch (e) {
                return 'err';
            }
        })();
    """.trimIndent()

    fun buildTogglePlayPauseMediaJs(): String = """
        (function(){
            try {
                var m = document.querySelector('video.html5-main-video') || document.querySelector('video,audio');
                if (!m) return;
                if (m.paused) {
                    window.__browsonAllowBgPause = false;
                    m.play();
                } else {
                    window.__browsonAllowBgPause = true;
                    try { m.pause(); } finally { window.__browsonAllowBgPause = false; }
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildPreviousMediaJs(): String = """
        (function(){
            try {
                var btn = document.querySelector('.ytp-prev-button,button[aria-label*="Previous" i],a[aria-label*="Previous" i]');
                if (btn) { btn.click(); return; }
                var m = document.querySelector('video,audio');
                if (m) { m.currentTime = Math.max(0, (m.currentTime || 0) - 10); }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildNextMediaJs(): String = """
        (function(){
            try {
                var btn = document.querySelector('.ytp-next-button,button[aria-label*="Next" i],a[aria-label*="Next" i]');
                if (btn) { btn.click(); return; }
                var m = document.querySelector('video,audio');
                if (m && isFinite(m.duration)) {
                    m.currentTime = Math.min(m.duration, (m.currentTime || 0) + 10);
                } else if (m) {
                    m.currentTime = (m.currentTime || 0) + 10;
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildBackgroundMediaKeepPlayingSyncJs(
        keepPlaying: Boolean,
        autoHybridAudio: Boolean = keepPlaying
    ): String {
        val keepLit = if (keepPlaying) "true" else "false"
        val hybridLit = if (autoHybridAudio) "true" else "false"
        return "(function(){window.__browsonKeepMediaPlaying=$keepLit;if(typeof window.__browsonSetAutoBgAudioMode==='function'){window.__browsonSetAutoBgAudioMode($hybridLit);}})();"
    }

    fun buildYouTubeBackgroundPlaySyncJs(allowed: Boolean): String =
        "(function(){window.__browsonYtBgPlayAllowed=${if (allowed) "true" else "false"};})();"

    fun buildYouTubeBackgroundPlayHookJs(): String = """
        (function() {
            try {
                if (typeof window.__browsonYtBgPlayAllowed !== 'boolean') {
                    window.__browsonYtBgPlayAllowed = true;
                }
                if (typeof window.__browsonKeepMediaPlaying !== 'boolean') {
                    window.__browsonKeepMediaPlaying = false;
                }
                if (window.__browsonYtBgHookInstalled) return;
                window.__browsonYtBgHookInstalled = true;

                var isShortsRoute = function() {
                    try {
                        var host = (location && location.hostname) ? String(location.hostname).toLowerCase() : '';
                        if (host.indexOf('youtube.com') === -1 && host.indexOf('youtube-nocookie.com') === -1 && host !== 'youtu.be') {
                            return false;
                        }
                        var path = (location && location.pathname) ? String(location.pathname).toLowerCase() : '';
                        if (path === '/shorts' || path.indexOf('/shorts/') === 0) return true;
                        if (document.body && document.body.classList && document.body.classList.contains('page-shorts')) return true;
                    } catch (e) {}
                    return false;
                };
                var canBgPlay = function() {
                    return !!window.__browsonYtBgPlayAllowed && !isShortsRoute();
                };

                var proto = (typeof Document !== 'undefined' && Document.prototype) ? Document.prototype : null;
                var origHiddenDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'hidden') : null;
                var origVisDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'visibilityState') : null;
                var origWebkitHiddenDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'webkitHidden') : null;
                var origWebkitVisDesc = proto ? Object.getOwnPropertyDescriptor(proto, 'webkitVisibilityState') : null;
                var origHasFocus = (document && typeof document.hasFocus === 'function')
                    ? document.hasFocus.bind(document)
                    : (proto && typeof proto.hasFocus === 'function' ? function() { return proto.hasFocus.call(document); } : null);

                var readNativeHidden = function() {
                    try {
                        if (origHiddenDesc && origHiddenDesc.get) return !!origHiddenDesc.get.call(document);
                    } catch (e) {}
                    return false;
                };
                var readNativeHasFocus = function() {
                    try {
                        if (origHasFocus) return !!origHasFocus();
                    } catch (e) {}
                    return true;
                };

                var defineVisProp = function(target, name, spoofVal, origDesc) {
                    if (!target) return;
                    try {
                        Object.defineProperty(target, name, {
                            configurable: true,
                            enumerable: origDesc ? origDesc.enumerable : true,
                            get: function() {
                                if (canBgPlay()) return spoofVal;
                                if (origDesc && origDesc.get) return origDesc.get.call(this);
                                return undefined;
                            }
                        });
                    } catch (e) {}
                };

                if (document) {
                    defineVisProp(document, 'hidden', false, origHiddenDesc);
                    defineVisProp(document, 'visibilityState', 'visible', origVisDesc);
                    defineVisProp(document, 'webkitHidden', false, origWebkitHiddenDesc);
                    defineVisProp(document, 'webkitVisibilityState', 'visible', origWebkitVisDesc);
                    try {
                        Object.defineProperty(document, 'hasFocus', {
                            configurable: true,
                            value: function() {
                                if (canBgPlay()) return true;
                                return readNativeHasFocus();
                            }
                        });
                    } catch (e) {}
                }

                var blockEventIfAllowed = function(ev) {
                    if (canBgPlay() && ev && typeof ev.stopImmediatePropagation === 'function') {
                        ev.stopImmediatePropagation();
                    }
                };
                ['visibilitychange', 'webkitvisibilitychange', 'pagehide', 'freeze'].forEach(function(evtName) {
                    if (document && document.addEventListener) {
                        document.addEventListener(evtName, blockEventIfAllowed, true);
                    }
                    if (window && window.addEventListener) {
                        window.addEventListener(evtName, blockEventIfAllowed, true);
                    }
                });
                if (window && window.addEventListener) {
                    window.addEventListener('blur', blockEventIfAllowed, true);
                }

                if (typeof HTMLMediaElement !== 'undefined' && HTMLMediaElement.prototype && HTMLMediaElement.prototype.pause) {
                    var origPause = HTMLMediaElement.prototype.pause;
                    HTMLMediaElement.prototype.pause = function() {
                        if (canBgPlay() &&
                            !window.__browsonAllowBgPause &&
                            !this.ended &&
                            (readNativeHidden() || window.__browsonKeepMediaPlaying === true || !readNativeHasFocus())) {
                            return;
                        }
                        return origPause.apply(this, arguments);
                    };
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildYouTubeFastSyncJs(url: String?): String? {
        if (!isYouTubeUrl(url)) return null
        return "(function(){if(window.__browsonYtLayoutHooked&&document.getElementById('browson-youtube-layout-css')){if(typeof window.__browsonYtSync==='function'){window.__browsonYtSync();}return '1';}return '0';})();"
    }

    fun buildYouTubeLayoutFixJs(url: String?): String? {
        if (!isYouTubeUrl(url)) return null
        return """
            (function() {
                try {
                    if (window.__browsonYtLayoutHooked && document.getElementById('browson-youtube-layout-css')) {
                        if (typeof window.__browsonYtSync === 'function') {
                            window.__browsonYtSync();
                        }
                        return;
                    }
                    var STYLE_ID = 'browson-youtube-layout-css';
                    var CSS_TEXT = [
                        '/* Clean native mobile YouTube surfaces without blurred bleed */',
                        'html, body, ytm-app, ytm-browse, ytm-search, ytm-watch, ytm-section-list-renderer, ytm-rich-grid-renderer, ytd-app, ytd-browse, ytd-two-column-browse-results-renderer, ytd-rich-grid-renderer { background-image: none !important; }',
                        'ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-media-item, .ytLockupViewModelHost, .YtmCompactMediaItemHost, ytm-playlist-panel-renderer { background: transparent !important; box-shadow: none !important; }',
                        'html.browson-yt-watch .html5-video-player, html.browson-yt-watch .ytp-cued-thumbnail-overlay, #player-container-id .html5-video-player { background-color: #000000 !important; background-image: none !important; }',
                        '.ytp-cued-thumbnail-overlay-image { background-size: contain !important; background-position: center center !important; background-repeat: no-repeat !important; background-color: #000000 !important; }',
                        '.ytThumbnailViewModelBlurredImage { display: none !important; }',
                        '',
                        '/* Uncapped edge-to-edge player sized to video aspect ratio (active watch pages only) */',
                        'html.browson-yt-watch .player-container, html.browson-yt-watch .player-container.sticky-player, html.browson-yt-watch #player-container-id { left: 0 !important; right: 0 !important; width: 100% !important; max-width: none !important; height: auto !important; min-height: var(--browson-player-h, 0px) !important; max-height: none !important; overflow: visible !important; z-index: 25 !important; }',
                        '#header-bar, ytm-mobile-topbar-renderer, ytm-header { z-index: 40 !important; }',
                        'ytm-pivot-bar-renderer { z-index: 35 !important; background-color: var(--yt-spec-base-background, #ffffff) !important; background-image: none !important; opacity: 1 !important; border-top: 1px solid var(--yt-spec-10-percent-layer, rgba(0, 0, 0, 0.1)) !important; }',
                        'html[dark] ytm-pivot-bar-renderer, body[dark] ytm-pivot-bar-renderer, ytm-app[dark] ytm-pivot-bar-renderer, [darker-dark-theme] ytm-pivot-bar-renderer { background-color: var(--yt-spec-base-background, #0f0f0f) !important; background-image: none !important; opacity: 1 !important; border-top-color: var(--yt-spec-10-percent-layer, rgba(255, 255, 255, 0.12)) !important; }',
                        '@media (prefers-color-scheme: dark) { html:not([light]) ytm-pivot-bar-renderer { background-color: var(--yt-spec-base-background, #0f0f0f) !important; background-image: none !important; opacity: 1 !important; border-top-color: var(--yt-spec-10-percent-layer, rgba(255, 255, 255, 0.12)) !important; } }',
                        'html.browson-yt-empty-pivot ytm-pivot-bar-renderer { display: none !important; height: 0 !important; min-height: 0 !important; margin: 0 !important; padding: 0 !important; }',
                        'html.browson-yt-watch #player, html.browson-yt-watch ytm-player, html.browson-yt-watch ytm-watch .player-size, html.browson-yt-watch .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player ytm-watch .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .mweb-phone-metadata-split-view .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .mweb-phone-metadata-split-view ytm-watch .player-size { width: 100% !important; max-width: none !important; max-height: none !important; aspect-ratio: auto !important; padding-bottom: var(--browson-player-pb, 56.25%) !important; height: var(--browson-player-h, auto) !important; overflow: hidden !important; }',
                        'html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) #player-container-id[hidden], html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container[hidden], html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) ytm-watch[hidden] { display: none !important; height: 0 !important; min-height: 0 !important; padding: 0 !important; }',
                        'html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) #player-container-id:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]), html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container.sticky-player:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]), html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]) .player-size { min-height: 0 !important; padding-bottom: 0 !important; }',
                        'html.browson-yt-shorts, html.browson-yt-shorts body { width: 100% !important; height: 100% !important; min-height: 100% !important; max-height: none !important; margin: 0 !important; padding: 0 !important; overflow: hidden !important; background-color: #000000 !important; background-image: none !important; }',
                        'html.browson-yt-shorts ytm-app, html.browson-yt-shorts page-container, html.browson-yt-shorts .page-container, html.browson-yt-shorts #app, html.browson-yt-shorts ytm-shorts, html.browson-yt-shorts ytm-shorts-page, html.browson-yt-shorts ytm-reel-watch-sequence-renderer, html.browson-yt-shorts .reel-watch-sequence-renderer, html.browson-yt-shorts .reel-watch-sequence, html.browson-yt-shorts reel-watch-sequence, html.browson-yt-shorts #shorts-container, html.browson-yt-shorts #shorts-inner-container, html.browson-yt-shorts .shorts-container { background-color: #000000 !important; background-image: none !important; box-sizing: border-box !important; width: 100% !important; max-width: 100% !important; padding: 0 !important; margin: 0 !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot, html.browson-yt-shorts.browson-yt-shorts-no-pivot body, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-app { --ytm-pivot-bar-height: 0px !important; padding-bottom: 0 !important; margin-bottom: 0 !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-pivot-bar-renderer { display: none !important; height: 0 !important; min-height: 0 !important; margin: 0 !important; padding: 0 !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-app, html.browson-yt-shorts.browson-yt-shorts-no-pivot page-container, html.browson-yt-shorts.browson-yt-shorts-no-pivot .page-container, html.browson-yt-shorts.browson-yt-shorts-no-pivot #app { height: var(--browson-shorts-h, 100dvh) !important; min-height: var(--browson-shorts-h, 100dvh) !important; max-height: var(--browson-shorts-h, 100dvh) !important; top: 0 !important; bottom: 0 !important; padding: 0 !important; margin: 0 !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-shorts, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-shorts-page, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-reel-watch-sequence-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-watch-sequence-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-watch-sequence, html.browson-yt-shorts.browson-yt-shorts-no-pivot reel-watch-sequence, html.browson-yt-shorts.browson-yt-shorts-no-pivot #shorts-container, html.browson-yt-shorts.browson-yt-shorts-no-pivot #shorts-inner-container, html.browson-yt-shorts.browson-yt-shorts-no-pivot .shorts-container { height: var(--browson-shorts-h, 100dvh) !important; min-height: var(--browson-shorts-h, 100dvh) !important; max-height: var(--browson-shorts-h, 100dvh) !important; bottom: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; padding: 0 !important; margin: 0 !important; box-sizing: border-box !important; }',
                        'html.browson-yt-shorts reel-video-in-sequence, html.browson-yt-shorts .reel-video-in-sequence, html.browson-yt-shorts .reel-video-in-sequence-renderer, html.browson-yt-shorts .reel-video-in-sequence-container, html.browson-yt-shorts ytm-reel-video-renderer, html.browson-yt-shorts .reel-video-renderer, html.browson-yt-shorts ytw-reel-video-renderer { width: 100% !important; max-width: 100% !important; left: 0 !important; right: 0 !important; padding: 0 !important; margin: 0 !important; box-sizing: border-box !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot reel-video-in-sequence, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-video-in-sequence, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-video-in-sequence-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-video-in-sequence-container, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-reel-video-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-video-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytw-reel-video-renderer { height: var(--browson-shorts-h, 100%) !important; min-height: var(--browson-shorts-h, 100%) !important; max-height: none !important; padding: 0 !important; margin: 0 !important; }',
                        'html.browson-yt-shorts ytm-reel-video-renderer .player-wrapper, html.browson-yt-shorts ytm-reel-video-renderer .player-container, html.browson-yt-shorts ytm-reel-video-renderer #player-container-id, html.browson-yt-shorts ytm-reel-video-renderer #player, html.browson-yt-shorts ytm-reel-video-renderer ytm-player, html.browson-yt-shorts ytm-reel-video-renderer #shorts-player, html.browson-yt-shorts ytm-reel-video-renderer .html5-video-player, html.browson-yt-shorts ytm-reel-video-renderer .html5-video-container, html.browson-yt-shorts ytm-reel-video-renderer .player-size, html.browson-yt-shorts .reel-video-renderer .player-wrapper, html.browson-yt-shorts .reel-video-renderer .player-container, html.browson-yt-shorts .reel-video-renderer .html5-video-player, html.browson-yt-shorts .reel-video-renderer .html5-video-container, html.browson-yt-shorts .reel-video-renderer .player-size { width: 100% !important; max-width: 100% !important; height: 100% !important; min-height: 100% !important; max-height: 100% !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; padding: 0 !important; margin: 0 !important; aspect-ratio: auto !important; }',
                        'html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-reel-player-overlay-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-player-overlay-renderer, html.browson-yt-shorts.browson-yt-shorts-no-pivot ytm-shorts-player-controls, html.browson-yt-shorts.browson-yt-shorts-no-pivot .reel-player-overlay-main-content { bottom: 0 !important; margin-bottom: 0 !important; }',
                        'body.page-shorts .player-container, body.page-shorts #player-container-id, html.browson-yt-shorts .player-container, html.browson-yt-shorts #player-container-id { min-height: 0 !important; z-index: auto !important; }',
                        'body.page-shorts .player-container .player-size, body.page-shorts ytm-watch .player-size, html.browson-yt-shorts .player-container .player-size, html.browson-yt-shorts ytm-watch .player-size { padding-bottom: 0 !important; height: 100% !important; }',
                        'html.browson-yt-watch .player-container .html5-video-player, html.browson-yt-watch .player-container .html5-video-container, html.browson-yt-watch #player-container-id .html5-video-player, html.browson-yt-watch #player-container-id .html5-video-container { width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; left: 0 !important; top: 0 !important; right: 0 !important; bottom: 0 !important; }',
                        '@media (orientation: portrait) { html.browson-yt-watch:not(.browson-yt-fs) #player-container-id, html.browson-yt-watch:not(.browson-yt-fs) .player-container { padding-bottom: 0 !important; } html.browson-yt-watch:not(.browson-yt-fs) .player-controls-middle { left: 50% !important; right: auto !important; top: 50% !important; bottom: auto !important; transform: translate(-50%, -50%) !important; } html.browson-yt-watch:not(.browson-yt-fs) .player-controls-bottom .time-display, html.browson-yt-watch:not(.browson-yt-fs) .player-controls-bottom .player-controls-time-display, html.browson-yt-watch:not(.browson-yt-fs) .player-controls-bottom .ytm-time-display { position: relative !important; z-index: 2 !important; white-space: nowrap !important; } html.browson-yt-watch:not(.browson-yt-fs) .player-controls-pb, html.browson-yt-watch:not(.browson-yt-fs) .player-controls-bottom .player-controls-pb, html.browson-yt-watch:not(.browson-yt-fs) .player-controls-bottom ytm-progress-bar { z-index: 3 !important; } html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom { display: flex !important; flex-direction: column !important; justify-content: flex-end !important; height: auto !important; bottom: 0 !important; padding-bottom: 4px !important; margin-bottom: 0 !important; box-sizing: border-box !important; } html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom .ytp-chrome-controls { position: relative !important; order: 1 !important; display: flex !important; align-items: center !important; justify-content: space-between !important; width: 100% !important; height: 36px !important; line-height: 36px !important; } html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom .ytp-left-controls, html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom .ytp-right-controls { display: flex !important; align-items: center !important; height: 100% !important; } html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom .ytp-time-display { display: inline-flex !important; align-items: center !important; line-height: normal !important; white-space: nowrap !important; } html.browson-yt-watch:not(.browson-yt-fs) .html5-video-player:not(.ytp-fullscreen) .ytp-chrome-bottom .ytp-progress-bar-container { position: relative !important; bottom: auto !important; left: auto !important; right: auto !important; width: 100% !important; order: 2 !important; margin-top: 2px !important; height: auto !important; min-height: 12px !important; } }',
                        '.html5-video-player video.video-stream, ytm-watch video.video-stream, ytd-player video.video-stream, #movie_player video.video-stream { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; margin: auto !important; object-fit: contain !important; transform: none !important; }',
                        'html.browson-yt-shorts:not(.browson-yt-shorts-landscape) .html5-video-player video.video-stream, html.browson-yt-shorts:not(.browson-yt-shorts-landscape) ytm-reel-video-renderer .html5-video-player video.video-stream, html.browson-yt-shorts:not(.browson-yt-shorts-landscape) ytm-reel-video-renderer video, html.browson-yt-shorts:not(.browson-yt-shorts-landscape) .reel-video-renderer video, ytm-reel-video-renderer video { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; margin: 0 !important; object-fit: cover !important; transform: none !important; }',
                        'ytm-watch, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer, .watch-below-the-player, ytm-playlist-panel-renderer, .playlist-panel, ytm-search, ytm-section-list-renderer { width: 100% !important; max-width: none !important; margin-left: 0 !important; margin-right: 0 !important; }',
                        '.watch-below-the-player, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer { position: relative !important; z-index: 1 !important; clear: both !important; }',
                        'ytm-playlist-panel-renderer, .playlist-panel { z-index: 10 !important; clear: both !important; }',
                        'body[engagement-panel-open] ytm-engagement-panel.force-fullscreen { z-index: 50 !important; }',
                        '/* Keep YouTube settings menus, bottom sheets, dialogs, and clickable backdrops above player and header */',
                        'tp-yt-iron-overlay-backdrop, .bottom-sheet-backdrop, ytw-scrim, .scrim, .dialog-backdrop { z-index: 10040 !important; }',
                        'bottom-sheet-container, .bottom-sheet-container, dialog-container, .dialog-container, ytm-popup-container, ytd-popup-container, tp-yt-paper-dialog, ytm-bottom-sheet-renderer, ytm-bottom-sheet, yt-bottom-sheet, .yt-bottom-sheet-container, .ytm-bottom-sheet-overlay, ytm-dialog, ytm-dialog-renderer, dialog[open], .ytp-popup, .ytp-settings-menu { z-index: 10050 !important; }',
                        'bottom-sheet-container .bottom-sheet-backdrop, bottom-sheet-container ytw-scrim, bottom-sheet-container .scrim, .bottom-sheet-container .bottom-sheet-backdrop, .bottom-sheet-container ytw-scrim, .bottom-sheet-container .scrim, ytm-bottom-sheet-renderer .bottom-sheet-backdrop, ytm-bottom-sheet-renderer ytw-scrim, ytm-bottom-sheet-renderer .scrim, dialog-container .dialog-backdrop, dialog-container ytw-scrim, dialog-container .scrim, .dialog-container .dialog-backdrop, .dialog-container ytw-scrim, .dialog-container .scrim { z-index: 0 !important; }',
                        'bottom-sheet-container .bottom-sheet-layout, .bottom-sheet-container .bottom-sheet-layout, ytm-bottom-sheet-renderer .bottom-sheet-layout, ytm-bottom-sheet-layout, .ytm-bottom-sheet-layout, ytm-menu-popup-renderer, tp-yt-paper-dialog, .ytp-popup, .ytp-settings-menu { z-index: 10060 !important; max-height: calc(100dvh - 24px) !important; overflow-y: auto !important; overflow-x: hidden !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y !important; overscroll-behavior-y: contain !important; }',
                        '.browson-yt-below-spacer { display: block !important; width: 100% !important; margin: 0 !important; padding: 0 !important; pointer-events: none !important; }',
                        'html.browson-yt-edge-tall ytm-header, html.browson-yt-edge-tall #header-bar, html.browson-yt-edge-tall ytm-mobile-topbar-renderer { position: absolute !important; top: 0 !important; left: 0 !important; right: 0 !important; }',
                        'html.browson-yt-edge-tall .player-container.sticky-player { position: absolute !important; }',
                        'html.browson-yt-edge-tall .player-container.sticky-player:not(.header-in-player) { top: 48px !important; }',
                        'html.browson-yt-fs, html.browson-yt-fs body { overflow: hidden !important; background: #000000 !important; }',
                        'html.browson-yt-fs #header-bar, html.browson-yt-fs ytm-mobile-topbar-renderer, html.browson-yt-fs ytd-masthead { display: none !important; }',
                        'html.browson-yt-fs .player-container, html.browson-yt-fs #player-container-id { position: fixed !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100vw !important; height: 100dvh !important; max-width: none !important; max-height: none !important; z-index: 9999 !important; background: #000000 !important; }',
                        'html.browson-yt-fs .player-container .player-size, html.browson-yt-fs #player-container-id .player-size { height: 100% !important; padding-bottom: 0 !important; }',
                        '#player-theater-container, ytd-watch-flexy[theater] #player-wide-container, ytd-watch-flexy[full-bleed-player] #full-bleed-container { max-height: none !important; }',
                        '',
                        '/* Clean scrollbar-free single-row horizontal Shorts & chip carousels across YouTube Home, Browse, and Watch */',
                        'ytm-reel-shelf-renderer .reel-shelf-items, [data-browson-shorts-track="1"], ytm-feed-filter-chip-bar-renderer .chip-bar-contents, .chip-bar-contents { scrollbar-width: none !important; -webkit-overflow-scrolling: touch !important; }',
                        'ytm-reel-shelf-renderer .reel-shelf-items::-webkit-scrollbar, [data-browson-shorts-track="1"]::-webkit-scrollbar, ytm-feed-filter-chip-bar-renderer .chip-bar-contents::-webkit-scrollbar, .chip-bar-contents::-webkit-scrollbar { display: none !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer, html:not(.browson-yt-shorts) [data-browson-shorts-shelf="1"] { height: auto !important; max-height: none !important; overflow: visible !important; }',
                        'html:not(.browson-yt-shorts) [data-browson-shorts-flatten="1"] { display: contents !important; visibility: visible !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] { display: flex !important; flex-direction: row !important; flex-wrap: nowrap !important; align-items: flex-start !important; justify-content: flex-start !important; overflow-x: auto !important; overflow-y: hidden !important; gap: 10px !important; scroll-snap-type: x proximity !important; width: 100% !important; box-sizing: border-box !important; touch-action: pan-x pan-y !important; transform: translateZ(0); }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > *, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] { flex: 0 0 136px !important; width: 136px !important; min-width: 136px !important; max-width: 136px !important; height: auto !important; box-sizing: border-box !important; margin: 0 !important; padding: 0 !important; display: block !important; visibility: visible !important; touch-action: pan-x pan-y !important; }',
                        'html:not(.browson-yt-shorts) [data-browson-shorts-overflow="1"] { display: none !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > * ytm-reel-item-renderer, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > * ytm-shorts-lockup-view-model, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > * ytm-shorts-lockup-view-model-v2, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > * yt-shorts-lockup-view-model, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items > * .shortsLockupViewModelHost, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] ytm-reel-item-renderer, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] ytm-shorts-lockup-view-model, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] ytm-shorts-lockup-view-model-v2, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] yt-shorts-lockup-view-model, html:not(.browson-yt-shorts) [data-browson-shorts-card="1"] .shortsLockupViewModelHost { width: 100% !important; min-width: 0 !important; max-width: 100% !important; flex: none !important; height: auto !important; display: block !important; margin: 0 !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostThumbnailContainer, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostThumbnailParent, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-item-thumbnail-container, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .yt-thumbnail-view-model, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostThumbnailContainer, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostThumbnailParent, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .reel-item-thumbnail-container, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .yt-thumbnail-view-model { width: 100% !important; min-width: 100% !important; max-width: 100% !important; aspect-ratio: 9 / 16 !important; height: auto !important; border-radius: 10px !important; overflow: hidden !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostThumbnail img, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostThumbnailContainer > img, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-item-thumbnail-container img, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .ytThumbnailViewModelImage img, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostThumbnail img, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostThumbnailContainer > img, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .reel-item-thumbnail-container img, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .ytThumbnailViewModelImage img { width: 100% !important; height: 100% !important; object-fit: cover !important; display: block !important; }',
                        'html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostOutsideMetadataContainer, html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .shortsLockupViewModelHostMetadata, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostOutsideMetadataContainer, html:not(.browson-yt-shorts) [data-browson-shorts-track="1"] .shortsLockupViewModelHostMetadata { width: 100% !important; min-width: 0 !important; box-sizing: border-box !important; }',
                        '.shortsLockupViewModelHostThumbnailContainer, .reel-item-thumbnail-container { border-radius: 10px !important; overflow: hidden !important; }',
                        '.shortsLockupViewModelHost img, ytm-reel-item-renderer img, .reel-item-thumbnail-container img { object-fit: cover !important; }',
                        '/* Keep related playlist thumbnails crisp and aligned */',
                        'ytm-playlist-panel-video-renderer .video-thumbnail-container-compact { border-radius: 6px !important; overflow: hidden !important; }',
                        '/* Hide Open App button in mobile YouTube topbar without touching search or menu */',
                        'ytm-mobile-topbar-renderer a[href^="intent:"], ytm-mobile-topbar-renderer a[href*="play.google.com"], ytm-mobile-topbar-renderer button[aria-label*="Open App" i], ytm-mobile-topbar-renderer a[aria-label*="Open App" i], ytm-mobile-topbar-renderer button[aria-label*="Get app" i], ytm-mobile-topbar-renderer a[aria-label*="Get app" i], ytm-header-bar .open-app-button, .mobile-topbar-header-endpoint[href^="intent:"], [data-browson-hidden-open-app="1"] { display: none !important; }',
                        '/* Compact horizontal related-video rows below playing video: 150px 16:10 poster left, title & metadata right */',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-video-with-context-renderer > ytm-media-item, html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-compact-video-renderer > ytm-media-item, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer > ytm-media-item, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-compact-video-renderer > ytm-media-item, html.browson-yt-watch .watch-below-the-player ytm-video-with-context-renderer > ytm-media-item, html.browson-yt-watch .watch-below-the-player ytm-compact-video-renderer > ytm-media-item, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupViewModelHost:not(.shortsLockupViewModelHost), html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-view-model:not(.shortsLockupViewModelHost), html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupViewModelHost:not(.shortsLockupViewModelHost), html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model:not(.shortsLockupViewModelHost), html.browson-yt-watch .watch-below-the-player .ytLockupViewModelHost:not(.shortsLockupViewModelHost), html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model:not(.shortsLockupViewModelHost) { display: flex !important; flex-direction: row !important; align-items: flex-start !important; gap: 6px !important; width: 100% !important; padding: 6px 12px !important; box-sizing: border-box !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-video-with-context-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-compact-video-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .video-thumbnail-container-compact, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .video-thumbnail-container-large, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytm-media-item-thumbnail-container, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .YtmCompactMediaItemThumbnailContainer, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupViewModelContentImage, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-view-model__content-image, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-view-model-wiz__content-image, html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-compact-video-renderer .video-thumbnail-container-compact, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .video-thumbnail-container-large, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .video-thumbnail-container-compact, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-compact-video-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupViewModelContentImage, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model__content-image, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model-wiz__content-image, html.browson-yt-watch .watch-below-the-player ytm-video-with-context-renderer .media-item-thumbnail-container, html.browson-yt-watch .watch-below-the-player ytm-video-with-context-renderer .video-thumbnail-container-large, html.browson-yt-watch .watch-below-the-player ytm-compact-video-renderer .media-item-thumbnail-container, html.browson-yt-watch .watch-below-the-player .ytLockupViewModelContentImage, html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model__content-image, html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model-wiz__content-image { position: relative !important; width: 150px !important; min-width: 150px !important; max-width: 150px !important; flex: 0 0 150px !important; aspect-ratio: 16 / 10 !important; height: auto !important; padding: 0 !important; margin: 0 !important; border-radius: 6px !important; overflow: hidden !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-thumbnail-container .video-thumbnail-container-large, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-thumbnail-container .video-thumbnail-container-compact, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-thumbnail-container ytm-thumbnail-cover, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-thumbnail-container .video-thumbnail-container-large, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-thumbnail-container .video-thumbnail-container-compact, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-thumbnail-container ytm-thumbnail-cover, html.browson-yt-watch .watch-below-the-player .media-item-thumbnail-container .video-thumbnail-container-large, html.browson-yt-watch .watch-below-the-player .media-item-thumbnail-container .video-thumbnail-container-compact, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupViewModelContentImage .yt-thumbnail-view-model, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model__content-image .yt-thumbnail-view-model, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupViewModelContentImage .yt-thumbnail-view-model, html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model__content-image .yt-thumbnail-view-model { width: 100% !important; min-width: 0 !important; max-width: 100% !important; aspect-ratio: 16 / 10 !important; height: auto !important; padding-bottom: 0 !important; margin: 0 !important; flex: none !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-video-with-context-renderer .media-channel, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .media-channel, html.browson-yt-watch .watch-below-the-player ytm-video-with-context-renderer .media-channel, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupMetadataViewModelAvatar, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-metadata-view-model__avatar, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupMetadataViewModelAvatar, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-metadata-view-model__avatar, html.browson-yt-watch .watch-below-the-player .ytLockupMetadataViewModelAvatar, html.browson-yt-watch .watch-below-the-player .yt-lockup-metadata-view-model__avatar { display: none !important; }',
                        '/* Decrease YouTube search video poster size by 35% (to 65% of original) */',
                        'html.browson-yt-search ytm-search ytm-video-with-context-renderer .video-thumbnail-container-large, html.browson-yt-search ytm-search ytm-video-with-context-renderer .media-item-thumbnail-container, html.browson-yt-search ytm-search ytm-video-with-context-renderer ytm-thumbnail-cover, html.browson-yt-search ytm-search ytm-video-with-context-renderer .ytm-media-item-thumbnail-container, html.browson-yt-search ytm-search ytm-video-with-context-renderer .ytLockupViewModelContentImage, html.browson-yt-search ytm-search ytm-video-with-context-renderer .yt-lockup-view-model__content-image, html.browson-yt-search ytm-search ytm-video-with-context-renderer .yt-lockup-view-model-wiz__content-image, html.browson-yt-search ytm-search ytm-playlist-renderer .video-thumbnail-container-large, html.browson-yt-search ytm-search ytm-playlist-renderer .media-item-thumbnail-container, html.browson-yt-search ytm-search ytm-radio-renderer .video-thumbnail-container-large, html.browson-yt-search ytm-search ytm-radio-renderer .media-item-thumbnail-container, html.browson-yt-search ytm-search .yt-lockup-view-model .yt-lockup-view-model__content-image, html.browson-yt-search ytm-search .ytLockupViewModelHost .ytLockupViewModelContentImage, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .video-thumbnail-container-large, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .media-item-thumbnail-container, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .ytLockupViewModelContentImage, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .yt-lockup-view-model__content-image, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .yt-lockup-view-model-wiz__content-image { width: 65% !important; min-width: 0 !important; max-width: 65% !important; aspect-ratio: 16 / 9 !important; height: auto !important; border-radius: 8px !important; overflow: hidden !important; }',
                        'html.browson-yt-search ytm-search ytm-compact-video-renderer .video-thumbnail-container-compact, html.browson-yt-search ytm-search ytm-compact-video-renderer .YtmCompactMediaItemThumbnailContainer, html.browson-yt-search ytm-section-list-renderer ytm-compact-video-renderer .video-thumbnail-container-compact, html.browson-yt-search ytm-section-list-renderer ytm-compact-video-renderer .YtmCompactMediaItemThumbnailContainer { width: 109px !important; min-width: 109px !important; max-width: 109px !important; flex: 0 0 109px !important; aspect-ratio: 16 / 9 !important; height: auto !important; border-radius: 6px !important; overflow: hidden !important; }',
                        'html.browson-yt-search ytd-search ytd-video-renderer ytd-thumbnail, html.browson-yt-search ytd-search ytd-video-renderer #thumbnail.ytd-thumbnail, html.browson-yt-search ytd-search ytd-playlist-renderer ytd-thumbnail, html.browson-yt-search ytd-search ytd-radio-renderer ytd-thumbnail, html.browson-yt-search ytd-search .yt-lockup-view-model__content-image { width: 234px !important; min-width: 234px !important; max-width: 234px !important; flex: 0 0 234px !important; aspect-ratio: 16 / 9 !important; height: auto !important; border-radius: 8px !important; overflow: hidden !important; }',
                        'html.browson-yt-search ytm-search ytm-video-with-context-renderer .yt-thumbnail-view-model, html.browson-yt-search ytm-search ytm-video-with-context-renderer yt-thumbnail-view-model, html.browson-yt-search ytm-search .yt-lockup-view-model .yt-thumbnail-view-model, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .yt-thumbnail-view-model { width: 100% !important; max-width: 100% !important; aspect-ratio: 16 / 9 !important; height: auto !important; }',
                        'html.browson-yt-search ytm-search ytm-video-with-context-renderer .video-thumbnail-container-large img, html.browson-yt-search ytm-search ytm-video-with-context-renderer .media-item-thumbnail-container img, html.browson-yt-search ytm-search ytm-video-with-context-renderer .ytLockupViewModelContentImage img, html.browson-yt-search ytm-search ytm-video-with-context-renderer .yt-lockup-view-model__content-image img, html.browson-yt-search ytm-search ytm-compact-video-renderer .video-thumbnail-container-compact img, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .video-thumbnail-container-large img, html.browson-yt-search ytm-section-list-renderer ytm-video-with-context-renderer .yt-lockup-view-model__content-image img, html.browson-yt-search ytd-search ytd-video-renderer ytd-thumbnail img { width: 100% !important; height: 100% !important; object-fit: cover !important; }',
                        '/* Increase playlist video poster size by 10% (112px -> 123px) */',
                        'html.browson-yt-watch ytm-playlist-panel-video-renderer .video-thumbnail-container-compact, html.browson-yt-watch ytm-playlist-panel-video-renderer .ytm-media-item-thumbnail-container, html.browson-yt-watch ytm-playlist-panel-video-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-playlist-panel-video-renderer .YtmCompactMediaItemThumbnailContainer, html.browson-yt-watch ytm-playlist-panel-video-renderer .ytLockupViewModelContentImage, html.browson-yt-watch ytm-playlist-panel-video-renderer .yt-lockup-view-model__content-image, html.browson-yt-watch ytm-playlist-panel-video-renderer .compact-media-item-image, html.browson-yt-watch ytm-playlist-panel-renderer .video-thumbnail-container-compact, html.browson-yt-watch ytm-playlist-panel-renderer .media-item-thumbnail-container, html.browson-yt-watch ytm-playlist-panel-renderer .compact-media-item-image, html.browson-yt-watch .playlist-panel .video-thumbnail-container-compact, html.browson-yt-watch .playlist-panel .media-item-thumbnail-container, html.browson-yt-watch .playlist-panel .compact-media-item-image { width: 123px !important; min-width: 123px !important; max-width: 123px !important; flex: 0 0 123px !important; aspect-ratio: 16 / 9 !important; height: auto !important; border-radius: 6px !important; overflow: hidden !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer .video-thumbnail-container-compact img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .video-thumbnail-container-large img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytm-media-item-thumbnail-container img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-thumbnail-container img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .YtmCompactMediaItemThumbnailContainer img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupViewModelContentImage img, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-view-model__content-image img, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .video-thumbnail-container-large img, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupViewModelContentImage img, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model__content-image img, html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model__content-image img, html.browson-yt-watch ytm-playlist-panel-video-renderer .video-thumbnail-container-compact img, html.browson-yt-watch ytm-playlist-panel-video-renderer .media-item-thumbnail-container img, html.browson-yt-watch ytm-playlist-panel-renderer .video-thumbnail-container-compact img, html.browson-yt-watch .playlist-panel .video-thumbnail-container-compact img { width: 100% !important; height: 100% !important; object-fit: cover !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-media-item .details, html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-compact-video-renderer .details, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-info, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupViewModelMetadata, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupMetadataViewModelHost, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-media-item .details, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-info, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupViewModelMetadata, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupMetadataViewModelHost, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-view-model__metadata, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-metadata-view-model, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-video-with-context-renderer .details, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-compact-video-renderer .details, html.browson-yt-watch .watch-below-the-player ytm-media-item .details, html.browson-yt-watch .watch-below-the-player .media-item-info, html.browson-yt-watch .watch-below-the-player .ytLockupViewModelMetadata, html.browson-yt-watch .watch-below-the-player .yt-lockup-view-model__metadata, html.browson-yt-watch .watch-below-the-player .ytLockupMetadataViewModelHost, html.browson-yt-watch .watch-below-the-player .details, html.browson-yt-watch ytm-playlist-panel-video-renderer .details, html.browson-yt-watch ytm-playlist-panel-video-renderer .compact-media-item-metadata { flex: 1 1 0% !important; min-width: 0 !important; width: auto !important; padding: 0 !important; margin: 0 !important; display: flex !important; flex-direction: row !important; align-items: flex-start !important; gap: 2px !important; }',
                        '/* Keep related-video 3-dot menu cleanly anchored inside the right edge without clipping */',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-menu, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .compact-media-item-menu, html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-menu-renderer, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-lockup-metadata-view-model__menu-button, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupMetadataViewModelMenuButton, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-menu-renderer, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-menu, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .yt-lockup-metadata-view-model__menu-button, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupMetadataViewModelMenuButton, html.browson-yt-watch .watch-below-the-player ytm-menu-renderer, html.browson-yt-watch .watch-below-the-player .media-item-menu, html.browson-yt-watch .watch-below-the-player .yt-lockup-metadata-view-model__menu-button, html.browson-yt-watch .watch-below-the-player .ytLockupMetadataViewModelMenuButton { flex: 0 0 28px !important; width: 28px !important; min-width: 28px !important; margin: 0 !important; padding: 0 !important; align-self: flex-start !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer ytm-menu-renderer button, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-menu button, html.browson-yt-watch ytm-single-column-watch-next-results-renderer ytm-menu-renderer button, html.browson-yt-watch .watch-below-the-player ytm-menu-renderer button { width: 28px !important; min-width: 28px !important; margin: 0 !important; padding: 0 !important; }',
                        'html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-metadata, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .details > a, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .media-item-info > a, html.browson-yt-watch ytm-watch-next-secondary-results-renderer .ytLockupMetadataViewModelTextContainer, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-metadata, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .details > a, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .media-item-info > a, html.browson-yt-watch ytm-single-column-watch-next-results-renderer .ytLockupMetadataViewModelTextContainer, html.browson-yt-watch .watch-below-the-player .media-item-metadata, html.browson-yt-watch .watch-below-the-player .details > a, html.browson-yt-watch .watch-below-the-player .media-item-info > a, html.browson-yt-watch .watch-below-the-player .ytLockupMetadataViewModelTextContainer { flex: 1 1 0% !important; min-width: 0 !important; padding: 0 !important; margin: 0 !important; text-align: left !important; }',
                        '/* Clamp video titles to 2 rows across all YouTube pages */',
                        'ytm-media-item .media-item-headline, ytm-compact-video-renderer .compact-media-item-headline, ytm-playlist-panel-video-renderer .compact-media-item-headline, ytm-playlist-panel-video-renderer h3, ytm-playlist-panel-video-renderer h4, ytm-compact-video-renderer h3, ytm-compact-video-renderer h4, ytm-video-with-context-renderer h3, ytm-rich-item-renderer h3, ytm-grid-video-renderer h3, .media-item-headline, .compact-media-item-headline, .ytLockupMetadataViewModelTitle, .ytLockupMetadataViewModelHeadingReset, .yt-lockup-metadata-view-model__title, .yt-lockup-metadata-view-model__heading-reset, .yt-lockup-metadata-view-model-wiz__title, .YtmCompactMediaItemHeadline, .shortsLockupViewModelHostMetadataTitle, ytm-reel-item-renderer .reel-item-headline, ytd-rich-item-renderer #video-title, ytd-video-renderer #video-title, ytd-compact-video-renderer #video-title, ytd-grid-video-renderer #video-title, ytd-playlist-panel-video-renderer #video-title, ytd-playlist-video-renderer #video-title { display: -webkit-box !important; -webkit-box-orient: vertical !important; -webkit-line-clamp: 2 !important; line-clamp: 2 !important; overflow: hidden !important; text-overflow: ellipsis !important; white-space: normal !important; }',
                        'ytm-media-item .media-item-headline .yt-core-attributed-string, ytm-compact-video-renderer .compact-media-item-headline .yt-core-attributed-string, ytm-playlist-panel-video-renderer .compact-media-item-headline .yt-core-attributed-string, ytm-playlist-panel-video-renderer h3 .yt-core-attributed-string, ytm-playlist-panel-video-renderer h4 .yt-core-attributed-string, .ytLockupMetadataViewModelTitle .yt-core-attributed-string, .yt-lockup-metadata-view-model__title .yt-core-attributed-string, .yt-lockup-metadata-view-model__heading-reset .yt-core-attributed-string, .yt-lockup-metadata-view-model-wiz__title .yt-core-attributed-string, .YtmCompactMediaItemHeadline .yt-core-attributed-string { display: -webkit-box !important; -webkit-box-orient: vertical !important; -webkit-line-clamp: 2 !important; line-clamp: 2 !important; overflow: hidden !important; text-overflow: ellipsis !important; white-space: normal !important; }',
                        '/* Ensure active playlist/engagement panels scroll cleanly without blocking watch page when collapsed */',
                        'ytm-playlist-panel-renderer:not([hidden]):not([collapsed]):not(.collapsed), .playlist-panel:not([hidden]):not([collapsed]):not(.collapsed) { visibility: visible !important; opacity: 1 !important; }',
                        '[data-browson-panel-offset="1"] { display: flex !important; flex-direction: column !important; overflow-y: auto !important; overflow-x: hidden !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y !important; overscroll-behavior-y: contain !important; }',
                        '[data-browson-panel-offset="1"] .header, [data-browson-panel-offset="1"] #header, [data-browson-panel-offset="1"] .engagement-panel-section-list-header, [data-browson-panel-offset="1"] ytm-engagement-panel-title-header-renderer, [data-browson-panel-offset="1"] .playlist-panel-header, [data-browson-panel-offset="1"] .playlist-header { flex: 0 0 auto !important; }',
                        '[data-browson-panel-offset="1"] ytm-engagement-panel-section-list-renderer, [data-browson-panel-offset="1"] .engagement-panel-section-list, [data-browson-panel-offset="1"] ytm-playlist-panel-renderer, [data-browson-panel-offset="1"] .playlist-panel, [data-browson-panel-offset="1"] #content, [data-browson-panel-offset="1"] .engagement-panel-container, [data-browson-panel-offset="1"] .engagement-panel-content, [data-browson-panel-offset="1"] .engagement-panel-section-list-content, [data-browson-panel-offset="1"] ytm-section-list-renderer, [data-browson-panel-offset="1"] ytm-item-section-renderer { flex: 1 1 auto !important; min-height: 0 !important; max-height: 100% !important; display: flex !important; flex-direction: column !important; overflow-y: auto !important; overflow-x: hidden !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y !important; overscroll-behavior-y: contain !important; }',
                        '[data-browson-panel-offset="1"] .playlist-items, [data-browson-panel-offset="1"] #items, [data-browson-panel-offset="1"] #contents, [data-browson-panel-offset="1"] .playlist-panel-content { flex: 1 1 auto !important; min-height: 0 !important; max-height: 100% !important; height: auto !important; overflow-y: auto !important; overflow-x: hidden !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y !important; overscroll-behavior-y: contain !important; padding-bottom: 72px !important; box-sizing: border-box !important; }',
                        'ytm-playlist-panel-renderer:not([hidden]):not([collapsed]):not(.collapsed) .playlist-items, ytm-playlist-panel-renderer:not([hidden]):not([collapsed]):not(.collapsed) #items, .playlist-panel:not([hidden]):not([collapsed]):not(.collapsed) .playlist-items { overflow-y: auto !important; overflow-x: hidden !important; -webkit-overflow-scrolling: touch !important; touch-action: pan-y !important; overscroll-behavior-y: contain !important; }',
                        '/* Optimize mobile YouTube rendering speed by disabling costly backdrop blurs & containing card layout */',
                        '#header-bar, ytm-mobile-topbar-renderer, ytm-pivot-bar-renderer, ytm-feed-filter-chip-bar-renderer, .ytp-popup, .ytp-settings-menu { backdrop-filter: none !important; -webkit-backdrop-filter: none !important; }',
                        'ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-playlist-panel-video-renderer, ytm-comment-thread-renderer { contain: layout style !important; }',
                        'html.browson-yt-watch #player-container-id { transform: translateZ(0); }'
                    ].join('\n');

                    var head = document.head || document.documentElement;
                    if (head) {
                        if (!document.getElementById('browson-yt-preconnect')) {
                            var preMarker = document.createElement('meta');
                            preMarker.id = 'browson-yt-preconnect';
                            head.appendChild(preMarker);
                            ['https://redirector.googlevideo.com', 'https://i.ytimg.com', 'https://yt3.ggpht.com', 'https://youtubei.googleapis.com'].forEach(function(origin) {
                                var dp = document.createElement('link');
                                dp.rel = 'dns-prefetch';
                                dp.href = origin;
                                head.appendChild(dp);
                                var pc = document.createElement('link');
                                pc.rel = 'preconnect';
                                pc.href = origin;
                                pc.crossOrigin = 'anonymous';
                                head.appendChild(pc);
                            });
                        }
                        var styleEl = document.getElementById(STYLE_ID);
                        if (!styleEl) {
                            styleEl = document.createElement('style');
                            styleEl.id = STYLE_ID;
                            head.appendChild(styleEl);
                        }
                        if (styleEl.textContent !== CSS_TEXT) {
                            styleEl.textContent = CSS_TEXT;
                        }
                    }

                    var hasActivePanelOffset = false;
                    var lastOutOfFlowFixed = false;

                    function clearPanelOffset(el) {
                        if (!el) return;
                        el.style.removeProperty('top');
                        el.style.removeProperty('bottom');
                        el.style.removeProperty('height');
                        el.style.removeProperty('max-height');
                        el.style.removeProperty('margin-top');
                        el.style.removeProperty('transform');
                        el.style.removeProperty('z-index');
                        el.style.removeProperty('overflow-y');
                        el.style.removeProperty('overflow-x');
                        el.style.removeProperty('touch-action');
                        el.style.removeProperty('overscroll-behavior-y');
                        delete el.dataset.browsonPanelOffset;
                        delete el.dataset.browsonPanelTop;
                        delete el.dataset.browsonPanelH;
                    }

                    function clearBelowPlayerSpacer() {
                        hasActivePanelOffset = false;
                        lastOutOfFlowFixed = false;
                        var spacers = document.querySelectorAll('.browson-yt-below-spacer');
                        for (var i = 0; i < spacers.length; i++) {
                            if (spacers[i].parentNode) {
                                spacers[i].parentNode.removeChild(spacers[i]);
                            } else {
                                spacers[i].style.height = '0px';
                            }
                        }
                        var fixedPanels = document.querySelectorAll('[data-browson-panel-offset="1"]');
                        for (var j = 0; j < fixedPanels.length; j++) {
                            clearPanelOffset(fixedPanels[j]);
                        }
                        var inflowPanels = document.querySelectorAll('[data-browson-inflow-margin]');
                        for (var k = 0; k < inflowPanels.length; k++) {
                            inflowPanels[k].style.removeProperty('margin-top');
                            delete inflowPanels[k].dataset.browsonInflowMargin;
                        }
                    }

                    function isVisibleHost(el) {
                        if (!el || el.hasAttribute('hidden')) return false;
                        var st = getComputedStyle(el);
                        return !!st && st.display !== 'none' && st.visibility !== 'hidden' && parseFloat(st.opacity || '1') > 0.02;
                    }

                    function isPanelCollapsed(el) {
                        if (!el) return true;
                        if (el.hasAttribute('hidden') || el.getAttribute('aria-hidden') === 'true') return true;
                        if (el.hasAttribute('collapsed') && el.getAttribute('collapsed') !== 'false') return true;
                        if (el.getAttribute('aria-expanded') === 'false') return true;
                        if (el.classList && (el.classList.contains('collapsed') || el.classList.contains('playlist-panel-collapsed'))) return true;
                        var vis = el.getAttribute('visibility');
                        if (vis === 'ENGAGEMENT_PANEL_VISIBILITY_HIDDEN' || vis === 'ENGAGEMENT_PANEL_VISIBILITY_COLLAPSED') return true;
                        return false;
                    }

                    function hasExpandedPlaylistContent(pl) {
                        if (!pl || isPanelCollapsed(pl) || !isVisibleHost(pl)) return false;
                        var itemsBox = pl.querySelector('.playlist-items, #items, .playlist-panel-content, ytm-playlist-panel-video-renderer');
                        if (!itemsBox || isPanelCollapsed(itemsBox) || !isVisibleHost(itemsBox)) return false;
                        if (!pl.dataset.browsonPanelOffset) {
                            var plRect = pl.getBoundingClientRect();
                            if (plRect && plRect.height > 0 && plRect.height < 130) return false;
                        }
                        var itemsRect = itemsBox.getBoundingClientRect();
                        if (itemsRect && itemsRect.height < 12) return false;
                        return true;
                    }

                    function findOverlayContainer(el) {
                        if (!el) return null;
                        if (el.tagName === 'YTM-ENGAGEMENT-PANEL') {
                            return el;
                        }
                        var cur = el;
                        var steps = 0;
                        while (cur && steps < 8 && cur !== document.body && cur !== document.documentElement) {
                            if (cur.id === 'player-container-id' || (cur.classList && cur.classList.contains('player-container'))) {
                                return null;
                            }
                            if (cur.tagName === 'YTM-ENGAGEMENT-PANEL') {
                                return cur;
                            }
                            var st = getComputedStyle(cur);
                            if (st && (st.position === 'fixed' || st.position === 'absolute')) {
                                return cur;
                            }
                            cur = cur.parentElement;
                            steps++;
                        }
                        return null;
                    }

                    function syncBelowPlayerSpacing(activeHeaderBottom, playerH) {
                        var watchHost = document.querySelector('ytm-watch');
                        var playerHost = document.querySelector('#player-container-id, .player-container.sticky-player, .player-container');
                        var playerSizeEl = document.querySelector('.player-container .player-size, ytm-watch .player-size, #player-container-id .player-size');
                        var measureBox = playerSizeEl || playerHost;
                        if (!measureBox || (playerHost && !isVisibleHost(playerHost))) {
                            clearBelowPlayerSpacer();
                            return;
                        }

                        var playerRect = measureBox.getBoundingClientRect();
                        var hostRect = playerHost ? playerHost.getBoundingClientRect() : playerRect;
                        var boxHeight = Math.max(playerRect.height || 0, hostRect.height || 0, playerH || 0);
                        if (boxHeight <= 20) {
                            clearBelowPlayerSpacer();
                            return;
                        }

                        var scrollY = window.scrollY || window.pageYOffset || 0;
                        var hostPos = playerHost ? getComputedStyle(playerHost).position : 'static';
                        var rawTop = Math.max(playerRect.top, hostRect.top);
                        var isOutOfFlowFixed = hostPos === 'fixed';
                        lastOutOfFlowFixed = isOutOfFlowFixed;
                        var playerTopAtZero = isOutOfFlowFixed
                            ? Math.max(0, Math.round(rawTop))
                            : (hostPos === 'sticky'
                                ? (scrollY <= 4 ? Math.max(0, Math.round(rawTop)) : Math.max(0, activeHeaderBottom))
                                : Math.max(0, Math.round(rawTop + scrollY)));
                        var docPlayerBottom = Math.ceil(playerTopAtZero + boxHeight);

                        var flowCandidates = document.querySelectorAll(
                            'ytm-watch .watch-below-the-player, ytm-watch ytm-single-column-watch-next-results-renderer, .watch-below-the-player, ytm-single-column-watch-next-results-renderer'
                        );
                        var belowTarget = null;
                        for (var c = 0; c < flowCandidates.length; c++) {
                            var cand = flowCandidates[c];
                            if (!isVisibleHost(cand)) continue;
                            if (findOverlayContainer(cand)) continue;
                            belowTarget = cand;
                            break;
                        }

                        if (belowTarget && belowTarget.parentNode) {
                            var spacer = document.querySelector('.browson-yt-below-spacer');
                            var currentSpacerH = (spacer && spacer.nextElementSibling === belowTarget)
                                ? (parseFloat(spacer.style.height) || spacer.getBoundingClientRect().height || 0)
                                : 0;
                            var belowDocTop = belowTarget.getBoundingClientRect().top + scrollY;
                            var naturalBelowDocTop = belowDocTop - currentSpacerH;
                            var neededSpacer = isOutOfFlowFixed
                                ? Math.max(0, Math.ceil((docPlayerBottom + 2) - naturalBelowDocTop))
                                : (scrollY <= 4
                                    ? (naturalBelowDocTop < docPlayerBottom - 4
                                        ? Math.max(0, Math.ceil((docPlayerBottom + 2) - naturalBelowDocTop))
                                        : 0)
                                    : currentSpacerH);
                            if (neededSpacer > 4) {
                                if (!spacer || spacer.nextElementSibling !== belowTarget) {
                                    if (spacer && spacer.parentNode) spacer.parentNode.removeChild(spacer);
                                    spacer = document.createElement('div');
                                    spacer.className = 'browson-yt-below-spacer';
                                    belowTarget.parentNode.insertBefore(spacer, belowTarget);
                                }
                                if (Math.abs(neededSpacer - currentSpacerH) >= 2) {
                                    spacer.style.height = neededSpacer + 'px';
                                }
                            } else if (spacer && spacer.parentNode && (isOutOfFlowFixed || scrollY <= 4)) {
                                spacer.parentNode.removeChild(spacer);
                            }
                        } else if (!watchHost) {
                            var existingSpacers = document.querySelectorAll('.browson-yt-below-spacer');
                            for (var s = 0; s < existingSpacers.length; s++) {
                                if (existingSpacers[s].parentNode) existingSpacers[s].parentNode.removeChild(existingSpacers[s]);
                            }
                        }

                        var fallbackBottom = (activeHeaderBottom > 0 && playerH > 20 && (scrollY <= 2 || hostPos === 'fixed' || hostPos === 'sticky'))
                            ? (activeHeaderBottom + playerH)
                            : 0;
                        var rawPlayerBottom = Math.max(playerRect.bottom || 0, hostRect.bottom || 0, fallbackBottom);
                        var vh = Math.max(1, window.innerHeight || document.documentElement.clientHeight || 640);
                        var targetPanelTop = Math.max(0, Math.ceil(rawPlayerBottom + 2));

                        var activePanelSet = [];
                        function addActivePanel(el) {
                            if (el && !isPanelCollapsed(el) && activePanelSet.indexOf(el) === -1) {
                                activePanelSet.push(el);
                            }
                        }
                        var engagementNodes = document.querySelectorAll('ytm-engagement-panel');
                        for (var eIdx = 0; eIdx < engagementNodes.length; eIdx++) {
                            var eng = engagementNodes[eIdx];
                            if (isPanelCollapsed(eng) || !isVisibleHost(eng)) continue;
                            if (eng.getAttribute('target-id') === 'engagement-panel-ads') continue;
                            var expandedSection = eng.querySelector('ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded');
                            var playlistChild = eng.querySelector('ytm-playlist-panel-renderer, .playlist-panel');
                            var playlistExpanded = playlistChild ? hasExpandedPlaylistContent(playlistChild) : false;
                            if (playlistChild && isPanelCollapsed(playlistChild) && !expandedSection) continue;
                            var isExpandedEng = eng.getAttribute('visibility') === 'ENGAGEMENT_PANEL_VISIBILITY_EXPANDED' ||
                                eng.classList.contains('engagement-panel-expanded') ||
                                !!expandedSection ||
                                playlistExpanded;
                            if (isExpandedEng) {
                                var engPos = getComputedStyle(eng).position;
                                if (engPos === 'fixed' || engPos === 'absolute') {
                                    addActivePanel(eng);
                                } else {
                                    if (expandedSection && !isPanelCollapsed(expandedSection)) {
                                        var secPos = getComputedStyle(expandedSection).position;
                                        if (secPos === 'fixed' || secPos === 'absolute') {
                                            addActivePanel(expandedSection);
                                        }
                                    }
                                    if (playlistExpanded) {
                                        addActivePanel(playlistChild);
                                    }
                                }
                            }
                        }
                        var expandedSecNodes = document.querySelectorAll('ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded');
                        for (var esIdx = 0; esIdx < expandedSecNodes.length; esIdx++) {
                            var secNode = expandedSecNodes[esIdx];
                            if (isPanelCollapsed(secNode) || !isVisibleHost(secNode)) continue;
                            if (secNode.getAttribute('target-id') === 'engagement-panel-ads') continue;
                            if (secNode.closest && secNode.closest('ytm-engagement-panel[data-browson-panel-offset="1"]')) continue;
                            var secNodePos = getComputedStyle(secNode).position;
                            if (secNodePos === 'fixed' || secNodePos === 'absolute') {
                                addActivePanel(secNode);
                            }
                        }
                        var playlistNodes = document.querySelectorAll('ytm-playlist-panel-renderer, .playlist-panel');
                        for (var plIdx = 0; plIdx < playlistNodes.length; plIdx++) {
                            var pl = playlistNodes[plIdx];
                            if (!hasExpandedPlaylistContent(pl)) continue;
                            if (pl.closest && pl.closest('ytm-engagement-panel')) continue;
                            addActivePanel(pl);
                        }

                        var prevFixed = document.querySelectorAll('[data-browson-panel-offset="1"]');
                        for (var pf = 0; pf < prevFixed.length; pf++) {
                            var prevEl = prevFixed[pf];
                            if (activePanelSet.indexOf(prevEl) === -1) {
                                clearPanelOffset(prevEl);
                            }
                        }

                        hasActivePanelOffset = activePanelSet.length > 0;
                        if (rawPlayerBottom > 20 && targetPanelTop < vh - 48) {
                            for (var ap = 0; ap < activePanelSet.length; ap++) {
                                var panel = activePanelSet[ap];
                                var pSt = getComputedStyle(panel);
                                var pRect = panel.getBoundingClientRect();
                                if (pSt.position === 'fixed' || pSt.position === 'absolute') {
                                    var availH = Math.max(120, Math.floor(vh - targetPanelTop));
                                    var resolvedTop = targetPanelTop;
                                    if (pSt.position === 'absolute' && panel.offsetParent) {
                                        var opRect = panel.offsetParent.getBoundingClientRect();
                                        resolvedTop = Math.max(0, Math.round(targetPanelTop - opRect.top));
                                    }
                                    if (pRect.top < targetPanelTop || panel.dataset.browsonPanelOffset === '1') {
                                        var prevPanelTop = parseFloat(panel.dataset.browsonPanelTop || '-9999');
                                        var prevPanelH = parseFloat(panel.dataset.browsonPanelH || '-9999');
                                        if (panel.dataset.browsonPanelOffset !== '1' ||
                                            Math.abs(prevPanelTop - resolvedTop) >= 2 ||
                                            Math.abs(prevPanelH - availH) >= 2
                                        ) {
                                            panel.style.setProperty('top', resolvedTop + 'px', 'important');
                                            panel.style.setProperty('bottom', '0px', 'important');
                                            panel.style.setProperty('height', availH + 'px', 'important');
                                            panel.style.setProperty('max-height', availH + 'px', 'important');
                                            panel.style.setProperty('margin-top', '0px', 'important');
                                            panel.style.setProperty('z-index', '24', 'important');
                                            panel.style.setProperty('overflow-y', 'auto', 'important');
                                            panel.style.setProperty('overflow-x', 'hidden', 'important');
                                            panel.style.setProperty('touch-action', 'pan-y', 'important');
                                            panel.style.setProperty('overscroll-behavior-y', 'contain', 'important');
                                            panel.dataset.browsonPanelOffset = '1';
                                            panel.dataset.browsonPanelTop = String(resolvedTop);
                                            panel.dataset.browsonPanelH = String(availH);
                                        }
                                    }
                                } else {
                                    var prevMargin = parseFloat(panel.dataset.browsonInflowMargin || '0') || 0;
                                    if (!isOutOfFlowFixed) {
                                        if (prevMargin > 0) {
                                            panel.style.removeProperty('margin-top');
                                            delete panel.dataset.browsonInflowMargin;
                                        }
                                    } else if (scrollY <= 4) {
                                        var naturalTop = pRect.top - prevMargin;
                                        var neededMargin = Math.max(0, Math.ceil(targetPanelTop - naturalTop));
                                        if (neededMargin > 4 && neededMargin < 360) {
                                            if (Math.abs(neededMargin - prevMargin) >= 1) {
                                                panel.style.setProperty('margin-top', neededMargin + 'px', 'important');
                                                panel.dataset.browsonInflowMargin = String(neededMargin);
                                            }
                                        } else if (prevMargin > 0) {
                                            panel.style.removeProperty('margin-top');
                                            delete panel.dataset.browsonInflowMargin;
                                        }
                                    }
                                }
                            }
                        }
                    }

                    function hideOpenAppButtons() {
                        try {
                            var header = document.querySelector('ytm-mobile-topbar-renderer, #header-bar');
                            if (!header) return;
                            var nodes = header.querySelectorAll('a, button, ytm-button-renderer');
                            for (var i = 0; i < nodes.length; i++) {
                                var el = nodes[i];
                                if (el.dataset && el.dataset.browsonHiddenOpenApp === '1') continue;
                                var href = (el.getAttribute && el.getAttribute('href')) || '';
                                var aria = (el.getAttribute && el.getAttribute('aria-label')) || '';
                                var txt = (el.textContent || '').replace(/\s+/g, ' ').trim().toLowerCase();
                                var isOpenApp = href.indexOf('intent:') === 0 ||
                                    href.indexOf('play.google.com') !== -1 ||
                                    txt === 'open app' ||
                                    txt === 'get app' ||
                                    /open app|get app/i.test(aria);
                                if (isOpenApp) {
                                    if (el.dataset) el.dataset.browsonHiddenOpenApp = '1';
                                    el.style.setProperty('display', 'none', 'important');
                                }
                            }
                        } catch (e) {}
                    }

                    function clearShortsStretch() {
                        var docEl = document.documentElement;
                        if (docEl) {
                            docEl.classList.remove('browson-yt-shorts-landscape');
                        }
                        var stretched = document.querySelectorAll('[data-browson-shorts-stretched="1"]');
                        for (var i = 0; i < stretched.length; i++) {
                            var el = stretched[i];
                            el.style.removeProperty('height');
                            el.style.removeProperty('min-height');
                            el.style.removeProperty('max-height');
                            el.style.removeProperty('bottom');
                            el.style.removeProperty('padding-bottom');
                            el.style.removeProperty('margin-bottom');
                            delete el.dataset.browsonShortsStretched;
                        }
                    }

                    function isEffectivelyVisible(el) {
                        if (!el || !el.getClientRects || el.getClientRects().length === 0) return false;
                        var cur = el;
                        var steps = 0;
                        while (cur && steps < 10 && cur !== document.documentElement) {
                            if (cur.hasAttribute && cur.hasAttribute('hidden')) return false;
                            var st = getComputedStyle(cur);
                            if (!st || st.display === 'none' || st.visibility === 'hidden' || parseFloat(st.opacity || '1') <= 0.02) {
                                return false;
                            }
                            cur = cur.parentElement;
                            steps++;
                        }
                        return true;
                    }

                    function syncPivotBarState(isShortsPage) {
                        var docEl = document.documentElement;
                        if (!docEl) return false;
                        var vw = Math.max(1, docEl.clientWidth || window.innerWidth || 360);
                        var vh = Math.max(1, window.innerHeight || docEl.clientHeight || 640);
                        if (vw < 120 || vh < 120) return false;
                        var pivots = document.querySelectorAll('ytm-pivot-bar-renderer');
                        var hadEmptyPivot = docEl.classList.contains('browson-yt-empty-pivot');
                        var hadNoPivot = docEl.classList.contains('browson-yt-shorts-no-pivot');
                        if (pivots.length > 0 && (hadEmptyPivot || hadNoPivot)) {
                            docEl.classList.remove('browson-yt-empty-pivot');
                            docEl.classList.remove('browson-yt-shorts-no-pivot');
                        }
                        var hasVisiblePivot = false;
                        for (var p = 0; p < pivots.length; p++) {
                            var pivot = pivots[p];
                            if (!isEffectivelyVisible(pivot)) continue;
                            var pRect = pivot.getBoundingClientRect();
                            if (!pRect || pRect.height < 16 || pRect.width < 40) continue;
                            if (pRect.bottom <= 4 || pRect.top >= vh - 2 || pRect.right <= 4 || pRect.left >= vw - 2) continue;
                            var items = pivot.querySelectorAll('ytm-pivot-bar-item-renderer, a[href], button, [role="tab"], [role="button"]');
                            for (var i = 0; i < items.length; i++) {
                                var item = items[i];
                                if (!isEffectivelyVisible(item)) continue;
                                var iRect = item.getBoundingClientRect();
                                if (!iRect || iRect.width < 8 || iRect.height < 8) continue;
                                if (iRect.bottom <= 4 || iRect.top >= vh - 2 || iRect.right <= 4 || iRect.left >= vw - 2) continue;
                                var iconEl = item.querySelector('svg, img, yt-icon, c3-icon');
                                var iconRect = iconEl ? iconEl.getBoundingClientRect() : null;
                                var hasRenderedIcon = !!(iconEl && isEffectivelyVisible(iconEl) && iconRect && iconRect.width >= 6 && iconRect.height >= 6);
                                var label = (item.textContent || '').replace(/\s+/g, '').trim();
                                if (hasRenderedIcon || label.length > 0) {
                                    hasVisiblePivot = true;
                                    break;
                                }
                            }
                            if (hasVisiblePivot) break;
                        }
                        docEl.classList.toggle('browson-yt-empty-pivot', !!(pivots.length > 0 && !hasVisiblePivot));
                        if (isShortsPage) {
                            var shortsNoPivot = !hasVisiblePivot;
                            docEl.classList.toggle('browson-yt-shorts-no-pivot', shortsNoPivot);
                            if (shortsNoPivot) {
                                var header = document.querySelector('#header-bar, ytm-mobile-topbar-renderer header, ytm-mobile-topbar-renderer');
                                var headerVisible = !!(header && isEffectivelyVisible(header));
                                var headerPos = headerVisible ? getComputedStyle(header).position : '';
                                var headerRect = headerVisible ? header.getBoundingClientRect() : null;
                                var inFlowHeaderH = (headerVisible && headerPos !== 'fixed' && headerPos !== 'sticky' && headerPos !== 'absolute' && headerRect && headerRect.height > 0 && headerRect.top <= 4)
                                    ? Math.round(headerRect.height)
                                    : 0;
                                var shortsH = Math.max(240, vh - inFlowHeaderH);
                                docEl.style.setProperty('--browson-shorts-h', shortsH + 'px');
                            } else {
                                docEl.style.removeProperty('--browson-shorts-h');
                            }
                        } else {
                            docEl.classList.remove('browson-yt-shorts-no-pivot');
                            docEl.style.removeProperty('--browson-shorts-h');
                        }
                        return hasVisiblePivot;
                    }

                    function syncShortsStretch() {
                        var docEl = document.documentElement;
                        if (!docEl) return;
                        var vw = Math.max(1, docEl.clientWidth || window.innerWidth || 360);
                        var vh = Math.max(1, window.innerHeight || docEl.clientHeight || 640);
                        var videos = document.querySelectorAll('ytm-reel-video-renderer video, .reel-video-renderer video, ytm-shorts video');
                        var activeVideo = null;
                        var bestScore = -1;
                        for (var v = 0; v < videos.length; v++) {
                            var vid = videos[v];
                            if (!vid.dataset.browsonShortsBound) {
                                vid.dataset.browsonShortsBound = '1';
                                ['loadedmetadata', 'resize', 'playing'].forEach(function(evt) {
                                    vid.addEventListener(evt, function() { applyPlayerFit(true); }, { passive: true });
                                });
                            }
                            var vr = vid.getBoundingClientRect();
                            var visH = Math.max(0, Math.min(vh, vr.bottom) - Math.max(0, vr.top));
                            var visW = Math.max(0, Math.min(vw, vr.right) - Math.max(0, vr.left));
                            var area = visH * visW;
                            if (area > bestScore) {
                                bestScore = area;
                                activeVideo = vid;
                            }
                        }
                        if (activeVideo && activeVideo.videoWidth > 0 && activeVideo.videoHeight > 0) {
                            var isLandscapeShort = activeVideo.videoWidth > activeVideo.videoHeight * 1.05;
                            docEl.classList.toggle('browson-yt-shorts-landscape', isLandscapeShort);
                        } else {
                            docEl.classList.remove('browson-yt-shorts-landscape');
                        }
                        if (!docEl.classList.contains('browson-yt-shorts-no-pivot')) return;
                        var targetRoot = activeVideo || document.querySelector('ytm-reel-video-renderer, .reel-video-renderer, ytm-reel-watch-sequence-renderer, ytm-shorts');
                        var cur = targetRoot;
                        var steps = 0;
                        while (cur && steps < 12 && cur !== document.body && cur !== docEl) {
                            var tag = (cur.tagName || '').toUpperCase();
                            var r = cur.getBoundingClientRect();
                            var isSequenceSlide = tag === 'REEL-VIDEO-IN-SEQUENCE' || tag === 'YTM-REEL-VIDEO-RENDERER' || tag === 'YTW-REEL-VIDEO-RENDERER';
                            if (r && r.height > vh * 0.45 && r.top >= -vh && r.top <= 48 && r.bottom < vh - 2) {
                                cur.dataset.browsonShortsStretched = '1';
                                cur.style.setProperty('height', 'var(--browson-shorts-h, 100%)', 'important');
                                cur.style.setProperty('min-height', 'var(--browson-shorts-h, 100%)', 'important');
                                cur.style.setProperty('max-height', 'none', 'important');
                                cur.style.setProperty('padding-bottom', '0', 'important');
                                cur.style.setProperty('margin-bottom', '0', 'important');
                                if (!isSequenceSlide) {
                                    cur.style.setProperty('bottom', '0', 'important');
                                }
                            }
                            cur = cur.parentElement;
                            steps++;
                        }
                    }

                    var lastFitKey = '';
                    var lastPivotSyncMs = 0;
                    var lastPivotPath = '';
                    var cachedHeaderH = 0;
                    var cachedHeaderBottom = 0;
                    var lastHeaderMeasureKey = '';
                    var lastHeaderMeasureMs = 0;
                    function applyPlayerFit(forceSpacing) {
                        var docEl = document.documentElement;
                        if (!docEl) return;
                        var path = (location && location.pathname) ? location.pathname : '';
                        var isShortsPage = (document.body && document.body.classList.contains('page-shorts')) ||
                            path.indexOf('/shorts') === 0;
                        docEl.classList.toggle('browson-yt-shorts', !!isShortsPage);

                        var ytAppEl = document.querySelector('ytm-app');
                        var plContEl = document.getElementById('player-container-id');
                        var movPlEl = document.getElementById('movie_player');
                        var inFs = !!(document.fullscreenElement || document.webkitFullscreenElement ||
                            (document.body && document.body.hasAttribute('faux-fullscreen') && document.body.getAttribute('faux-fullscreen') !== 'false') ||
                            (ytAppEl && ytAppEl.hasAttribute('faux-fullscreen') && ytAppEl.getAttribute('faux-fullscreen') !== 'false') ||
                            (plContEl && plContEl.hasAttribute('faux-fullscreen') && plContEl.getAttribute('faux-fullscreen') !== 'false') ||
                            (movPlEl && movPlEl.hasAttribute('faux-fullscreen') && movPlEl.getAttribute('faux-fullscreen') !== 'false') ||
                            document.querySelector('.html5-video-player.ytp-fullscreen'));
                        docEl.classList.toggle('browson-yt-fs', inFs);
                        if (window.__browsonLastYtFs !== inFs) {
                            window.__browsonLastYtFs = inFs;
                            if (window.BrowsonSecureBridge && typeof window.BrowsonSecureBridge.postMessage === 'function') {
                                window.BrowsonSecureBridge.postMessage(JSON.stringify({
                                    type: 'fullscreen_changed',
                                    inFullscreen: !!inFs
                                }));
                            } else if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                                window.BrowsonFsBridge.onFullscreenChanged(!!inFs);
                            }
                        }

                        var nowMs = Date.now();
                        if (!inFs && (forceSpacing || isShortsPage || path !== lastPivotPath || nowMs - lastPivotSyncMs > 1200)) {
                            lastPivotSyncMs = nowMs;
                            lastPivotPath = path;
                            syncPivotBarState(!!isShortsPage);
                        }

                        if (isShortsPage) {
                            if (lastFitKey !== 'shorts') {
                                lastFitKey = 'shorts';
                                docEl.classList.remove('browson-yt-watch');
                                docEl.classList.remove('browson-yt-edge-tall');
                                docEl.style.removeProperty('--browson-player-h');
                                docEl.style.removeProperty('--browson-player-pb');
                                clearBelowPlayerSpacer();
                            }
                            syncShortsStretch();
                            return;
                        }
                        if (docEl.classList.contains('browson-yt-shorts-landscape') || lastFitKey === 'shorts') {
                            clearShortsStretch();
                        }

                        var isWatchRoute = path.indexOf('/watch') === 0 ||
                            path.indexOf('/live/') === 0 ||
                            path.indexOf('/embed/') === 0;
                        var isSearchPage = !isShortsPage && !isWatchRoute && (
                            path.indexOf('/results') === 0 ||
                            !!document.querySelector('ytm-search:not([hidden]), ytd-search:not([hidden])')
                        );
                        docEl.classList.toggle('browson-yt-search', !!isSearchPage);

                        var video = isWatchRoute
                            ? document.querySelector('#player video.video-stream, .html5-video-player video.video-stream, ytm-watch video, #movie_player video.video-stream')
                            : null;
                        var watchHost = isWatchRoute
                            ? (plContEl || document.querySelector('.player-container.sticky-player, .player-container, ytm-watch, ytd-watch-flexy'))
                            : null;
                        var hasActiveWatchPlayer = isWatchRoute && (isVisibleHost(watchHost) || !!video);

                        if (!hasActiveWatchPlayer && !inFs) {
                            if (lastFitKey !== 'nonwatch') {
                                lastFitKey = 'nonwatch';
                                docEl.classList.remove('browson-yt-watch');
                                docEl.classList.remove('browson-yt-edge-tall');
                                docEl.style.removeProperty('--browson-player-h');
                                docEl.style.removeProperty('--browson-player-pb');
                                clearBelowPlayerSpacer();
                            }
                            return;
                        }

                        docEl.classList.add('browson-yt-watch');

                        var vw = Math.max(1, docEl.clientWidth || window.innerWidth || 360);
                        var vh = Math.max(1, window.innerHeight || 640);
                        if (vw < 120 || vh < 120) return;
                        if (video) {
                            if (video.preload !== 'auto') {
                                try { video.preload = 'auto'; } catch (e) {}
                            }
                            if (!video.playsInline) {
                                try { video.playsInline = true; } catch (e) {}
                            }
                            if (!video.dataset.browsonBound) {
                                video.dataset.browsonBound = '1';
                                ['loadedmetadata', 'resize'].forEach(function(evt) {
                                    video.addEventListener(evt, function() { applyPlayerFit(true); }, { passive: true });
                                });
                            }
                        }

                        if (inFs) {
                            var fsKey = 'fs|' + vh;
                            if (lastFitKey !== fsKey) {
                                lastFitKey = fsKey;
                                docEl.classList.remove('browson-yt-edge-tall');
                                docEl.style.setProperty('--browson-player-pb', '0px');
                                docEl.style.setProperty('--browson-player-h', vh + 'px');
                                clearBelowPlayerSpacer();
                            }
                            return;
                        }

                        var vidW = (video && video.videoWidth > 0) ? video.videoWidth : 16;
                        var vidH = (video && video.videoHeight > 0) ? video.videoHeight : 9;
                        var aspect = Math.max(0.25, Math.min(4.0, vidW / vidH));
                        var viewportKey = path + '|' + vw + 'x' + vh;
                        var curScrollY = window.scrollY || window.pageYOffset || 0;
                        if (forceSpacing || viewportKey !== lastHeaderMeasureKey || cachedHeaderH === 0 || (curScrollY <= 8 && nowMs - lastHeaderMeasureMs > 1500)) {
                            lastHeaderMeasureKey = viewportKey;
                            lastHeaderMeasureMs = nowMs;
                            var header = document.querySelector('#header-bar, ytm-mobile-topbar-renderer header, ytm-mobile-topbar-renderer');
                            var headerSt = header ? getComputedStyle(header) : null;
                            var headerVisible = !!(header && headerSt && headerSt.display !== 'none' && headerSt.visibility !== 'hidden');
                            var headerRect = headerVisible ? header.getBoundingClientRect() : null;
                            cachedHeaderH = headerVisible ? Math.round((headerRect && headerRect.height) || 48) : 0;
                            cachedHeaderBottom = (headerVisible && headerRect && headerRect.bottom > 2) ? Math.round(headerRect.bottom) : 0;
                        }
                        var headerH = cachedHeaderH;
                        var activeHeaderBottom = cachedHeaderBottom;
                        var maxWithHeader = Math.max(120, vh - headerH);
                        var fullWidthH = vw / aspect;
                        var resolvedPlayerH = Math.round(fullWidthH <= maxWithHeader ? fullWidthH : Math.min(fullWidthH, vh));
                        var edgeTall = !(fullWidthH <= maxWithHeader);
                        var fitKey = viewportKey + '|' + headerH + '|' + resolvedPlayerH + '|' + (edgeTall ? 1 : 0);
                        var hasPlaylistOrPanel = !!(
                            hasActivePanelOffset ||
                            (document.body && document.body.hasAttribute('engagement-panel-open')) ||
                            document.querySelector('ytm-playlist-panel-renderer:not([hidden]):not([collapsed]):not(.collapsed), .playlist-panel:not([hidden]):not([collapsed]):not(.collapsed), ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded')
                        );

                        if (fitKey !== lastFitKey) {
                            lastFitKey = fitKey;
                            docEl.classList.toggle('browson-yt-edge-tall', edgeTall);
                            docEl.style.setProperty('--browson-player-pb', '0px');
                            docEl.style.setProperty('--browson-player-h', resolvedPlayerH + 'px');
                            syncBelowPlayerSpacing(activeHeaderBottom, resolvedPlayerH);
                        } else if (forceSpacing || hasPlaylistOrPanel) {
                            syncBelowPlayerSpacing(activeHeaderBottom, resolvedPlayerH);
                        }
                    }

                    function applyShortsAndCards() {
                        try {
                            var docEl = document.documentElement;
                            if (!docEl || docEl.classList.contains('browson-yt-shorts')) return;
                            var MAX_SHORTS_PER_SHELF = 20;
                            var shelves = document.querySelectorAll('ytm-reel-shelf-renderer, grid-shelf-view-model, ytm-grid-shelf-view-model, yt-grid-shelf-view-model, .ytGridShelfViewModelHost, ytm-rich-section-renderer');
                            for (var s = 0; s < shelves.length; s++) {
                                var shelf = shelves[s];
                                if (!shelf || !shelf.isConnected) continue;
                                var tag = (shelf.tagName || '').toUpperCase();
                                if (tag === 'YTM-RICH-SECTION-RENDERER' &&
                                    shelf.querySelector('ytm-reel-shelf-renderer, grid-shelf-view-model, ytm-grid-shelf-view-model, yt-grid-shelf-view-model, .ytGridShelfViewModelHost')) {
                                    continue;
                                }
                                if (shelf.querySelector('ytm-video-with-context-renderer, a[href*="/watch?v="]')) {
                                    continue;
                                }
                                var rawCards = shelf.querySelectorAll('ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, yt-shorts-lockup-view-model, .shortsLockupViewModelHost, ytm-reel-item-renderer');
                                var cards = [];
                                for (var c = 0; c < rawCards.length; c++) {
                                    var node = rawCards[c];
                                    var richWrapper = node.closest ? node.closest('ytm-rich-item-renderer') : null;
                                    var cardEl = (richWrapper && shelf.contains(richWrapper)) ? richWrapper : node;
                                    if (cardEl.parentElement && cardEl.parentElement.closest &&
                                        cardEl.parentElement.closest('ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2, yt-shorts-lockup-view-model, .shortsLockupViewModelHost, ytm-reel-item-renderer')) {
                                        continue;
                                    }
                                    if (cards.indexOf(cardEl) === -1) {
                                        cards.push(cardEl);
                                    }
                                }
                                if (cards.length < 2 &&
                                    (tag === 'GRID-SHELF-VIEW-MODEL' || tag === 'YTM-GRID-SHELF-VIEW-MODEL' || tag === 'YT-GRID-SHELF-VIEW-MODEL' || tag === 'YTM-REEL-SHELF-RENDERER' ||
                                        (shelf.classList && shelf.classList.contains('ytGridShelfViewModelHost')))) {
                                    var fallbackNodes = shelf.querySelectorAll('.ytGridShelfViewModelGridShelfRow > *, .reel-shelf-items > *');
                                    for (var fnIdx = 0; fnIdx < fallbackNodes.length; fnIdx++) {
                                        var fNode = fallbackNodes[fnIdx];
                                        if (fNode && fNode.querySelector && fNode.querySelector('a[href*="/shorts/"]') && cards.indexOf(fNode) === -1) {
                                            cards.push(fNode);
                                        }
                                    }
                                }
                                if (cards.length < 2) continue;

                                var expandTries = parseInt(shelf.dataset.browsonShortsExpandTries || '0', 10) || 0;
                                var lastExpandMs = parseInt(shelf.dataset.browsonShortsExpandAt || '0', 10) || 0;
                                var nowExpandMs = Date.now();
                                if (cards.length <= 6 && expandTries < 3 && (nowExpandMs - lastExpandMs) > 1200) {
                                    var btns = shelf.querySelectorAll('button, [role="button"], yt-button-view-model button');
                                    for (var bIdx = 0; bIdx < btns.length; bIdx++) {
                                        var expBtn = btns[bIdx];
                                        if (!expBtn || (expBtn.closest && expBtn.closest('a[href]'))) continue;
                                        var expTxt = ((expBtn.textContent || '') + ' ' + (expBtn.getAttribute('aria-label') || '')).trim();
                                        if (/^(show\s*more|more\s*shorts|see\s*more|view\s*all|more)$/i.test(expTxt) || /show\s*more|more\s*shorts/i.test(expTxt)) {
                                            shelf.dataset.browsonShortsExpandTries = String(expandTries + 1);
                                            shelf.dataset.browsonShortsExpandAt = String(nowExpandMs);
                                            try { expBtn.click(); } catch (ignored) {}
                                            break;
                                        }
                                    }
                                }

                                var visibleLimit = Math.min(cards.length, MAX_SHORTS_PER_SHELF);
                                var cardCountStr = String(visibleLimit) + '/' + String(cards.length);
                                if (shelf.dataset.browsonShortsShelf === '1' &&
                                    shelf.dataset.browsonShortsCardCount === cardCountStr &&
                                    shelf.querySelector('[data-browson-shorts-track="1"]')) {
                                    continue;
                                }

                                shelf.dataset.browsonShortsShelf = '1';
                                shelf.dataset.browsonShortsCardCount = cardCountStr;
                                var track = null;
                                if (tag === 'YTM-REEL-SHELF-RENDERER') {
                                    track = shelf.querySelector('.reel-shelf-items');
                                }
                                if (!track) {
                                    var existingTrack = shelf.querySelector('[data-browson-shorts-track="1"]');
                                    if (existingTrack && existingTrack.contains(cards[0]) && existingTrack.contains(cards[cards.length - 1])) {
                                        track = existingTrack;
                                    }
                                }
                                if (!track) {
                                    var cand = shelf.querySelector('.ytGridShelfViewModelGridContainer, .ytGridShelfViewModelGridShelfContainer, .yt-grid-shelf-view-model__grid-container, #contents');
                                    if (cand && cand.contains(cards[0]) && cand.contains(cards[cards.length - 1]) &&
                                        !cand.querySelector('yt-shelf-header-layout, .ytShelfHeaderLayoutHost, .ytGridShelfViewModelGridShelfHeader, ytm-shelf-header-renderer, .reel-shelf-header, #rich-shelf-header')) {
                                        track = cand;
                                    }
                                }
                                if (!track) {
                                    var lca = cards[0].parentElement;
                                    while (lca && lca !== shelf) {
                                        var containsAll = true;
                                        for (var k = 1; k < cards.length; k++) {
                                            if (!lca.contains(cards[k])) {
                                                containsAll = false;
                                                break;
                                            }
                                        }
                                        if (containsAll) break;
                                        lca = lca.parentElement;
                                    }
                                    if (lca && lca !== shelf &&
                                        !lca.querySelector('yt-shelf-header-layout, .ytShelfHeaderLayoutHost, .ytGridShelfViewModelGridShelfHeader, ytm-shelf-header-renderer, .reel-shelf-header, #rich-shelf-header')) {
                                        track = lca;
                                    } else {
                                        var rowBuckets = [];
                                        for (var rIdx = 0; rIdx < cards.length; rIdx++) {
                                            var curChild = cards[rIdx];
                                            while (curChild && curChild.parentElement !== shelf) {
                                                curChild = curChild.parentElement;
                                            }
                                            if (curChild && rowBuckets.indexOf(curChild) === -1) {
                                                rowBuckets.push(curChild);
                                            }
                                        }
                                        if (rowBuckets.length === 1 && cards.indexOf(rowBuckets[0]) === -1) {
                                            track = rowBuckets[0];
                                        } else if (rowBuckets.length >= 1) {
                                            var customTrack = shelf.querySelector(':scope > .browson-yt-shorts-track');
                                            if (!customTrack) {
                                                customTrack = document.createElement('div');
                                                customTrack.className = 'browson-yt-shorts-track';
                                                shelf.insertBefore(customTrack, rowBuckets[0]);
                                            }
                                            for (var b = 0; b < rowBuckets.length; b++) {
                                                var bucket = rowBuckets[b];
                                                if (bucket !== customTrack) {
                                                    if (cards.indexOf(bucket) === -1) {
                                                        bucket.dataset.browsonShortsFlatten = '1';
                                                    }
                                                    if (bucket.parentElement !== customTrack) {
                                                        customTrack.appendChild(bucket);
                                                    }
                                                }
                                            }
                                            track = customTrack;
                                        }
                                    }
                                }
                                if (track) {
                                    track.dataset.browsonShortsTrack = '1';
                                    var firstCardRect = cards[0].getBoundingClientRect();
                                    var trackPadL = parseFloat(getComputedStyle(track).paddingLeft || '0') || 0;
                                    if (firstCardRect && firstCardRect.left < 4 && trackPadL < 4) {
                                        track.style.setProperty('padding-left', '12px', 'important');
                                        track.style.setProperty('padding-right', '12px', 'important');
                                    }
                                    for (var m = 0; m < cards.length; m++) {
                                        var card = cards[m];
                                        card.dataset.browsonShortsCard = '1';
                                        if (m < MAX_SHORTS_PER_SHELF) {
                                            card.removeAttribute('hidden');
                                            card.style.removeProperty('display');
                                            card.style.removeProperty('visibility');
                                            card.style.removeProperty('max-height');
                                            card.style.setProperty('opacity', '1', 'important');
                                            if (card.getAttribute('aria-hidden') === 'true') {
                                                card.removeAttribute('aria-hidden');
                                            }
                                            delete card.dataset.browsonShortsOverflow;
                                        } else {
                                            card.dataset.browsonShortsOverflow = '1';
                                        }
                                        var p = card.parentElement;
                                        var hops = 0;
                                        while (p && p !== track && hops < 4) {
                                            p.dataset.browsonShortsFlatten = '1';
                                            if (m < MAX_SHORTS_PER_SHELF) {
                                                p.removeAttribute('hidden');
                                                p.style.removeProperty('display');
                                                p.style.removeProperty('visibility');
                                                p.style.removeProperty('max-height');
                                            }
                                            p = p.parentElement;
                                            hops++;
                                        }
                                    }
                                }
                            }
                        } catch (e) {}
                    }

                    function syncAll() {
                        hideOpenAppButtons();
                        applyPlayerFit(false);
                        applyShortsAndCards();
                        if (typeof window.__browsonAudioModeSync === 'function') {
                            window.__browsonAudioModeSync();
                        }
                    }
                    window.__browsonYtSync = syncAll;

                    syncAll();

                    if (!window.__browsonYtLayoutHooked) {
                        window.__browsonYtLayoutHooked = true;
                        var layoutRaf = 0;
                        var pendingFullSync = false;
                        var isActivelyScrolling = false;
                        var scrollIdleTimer = null;
                        function scheduleLayoutSync(fullSync) {
                            if (fullSync) pendingFullSync = true;
                            if (layoutRaf) return;
                            layoutRaf = (window.requestAnimationFrame || function(cb) { return setTimeout(cb, 16); })(function() {
                                layoutRaf = 0;
                                var doFull = pendingFullSync;
                                pendingFullSync = false;
                                hideOpenAppButtons();
                                applyPlayerFit(doFull);
                                if (doFull) applyShortsAndCards();
                            });
                        }
                        ['resize', 'orientationchange', 'fullscreenchange', 'webkitfullscreenchange', 'yt-navigate-start', 'yt-navigate-finish', 'yt-page-data-updated', 'popstate', 'hashchange'].forEach(function(evt) {
                            var fullSync = evt === 'yt-navigate-start' || evt === 'yt-navigate-finish' || evt === 'yt-page-data-updated' || evt === 'popstate' || evt === 'hashchange';
                            var fn = function() {
                                scheduleLayoutSync(fullSync);
                            };
                            window.addEventListener(evt, fn, { passive: true });
                            document.addEventListener(evt, fn, true);
                        });
                        document.addEventListener('click', function(evt) {
                            var tgt = evt && evt.target;
                            if (tgt && tgt.closest && tgt.closest('ytm-engagement-panel, ytm-playlist-panel-renderer, .playlist-panel, ytm-watch-metadata')) {
                                setTimeout(function() { scheduleLayoutSync(false); }, 60);
                                setTimeout(function() { scheduleLayoutSync(false); }, 220);
                            }
                        }, { passive: true, capture: true });
                        var scrollSyncRaf = 0;
                        var lastSyncedStickyScrollY = -1;
                        var lastScrollMarkMs = 0;
                        function markActivelyScrolling() {
                            var nowMs = Date.now ? Date.now() : 0;
                            if (isActivelyScrolling && nowMs > 0 && nowMs - lastScrollMarkMs < 100) {
                                return;
                            }
                            lastScrollMarkMs = nowMs;
                            isActivelyScrolling = true;
                            if (scrollIdleTimer) clearTimeout(scrollIdleTimer);
                            scrollIdleTimer = setTimeout(function() { isActivelyScrolling = false; }, 350);
                        }
                        document.addEventListener('touchstart', function(ev) {
                            var tgt = ev && ev.target;
                            if (tgt && tgt.closest && tgt.closest('ytm-playlist-panel-renderer, .playlist-panel, ytm-engagement-panel, [data-browson-panel-offset="1"]')) {
                                markActivelyScrolling();
                            }
                        }, { passive: true, capture: true });
                        window.addEventListener('scroll', function() {
                            markActivelyScrolling();
                            if (scrollSyncRaf) return;
                            if ((!hasActivePanelOffset && !(document.body && document.body.hasAttribute('engagement-panel-open'))) || lastOutOfFlowFixed) {
                                return;
                            }
                            var curY = window.scrollY || window.pageYOffset || 0;
                            if (curY > 120 && lastSyncedStickyScrollY > 120 && hasActivePanelOffset) {
                                return;
                            }
                            scrollSyncRaf = (window.requestAnimationFrame || function(cb) { return setTimeout(cb, 16); })(function() {
                                scrollSyncRaf = 0;
                                lastSyncedStickyScrollY = window.scrollY || window.pageYOffset || 0;
                                applyPlayerFit(false);
                            });
                        }, { passive: true });
                        if (window.ResizeObserver) {
                            var lastObservedVw = window.innerWidth || 0;
                            var lastObservedVh = window.innerHeight || 0;
                            var ro = new ResizeObserver(function() {
                                var curVw = window.innerWidth || 0;
                                var curVh = window.innerHeight || 0;
                                if (curVw === lastObservedVw && curVh === lastObservedVh) return;
                                lastObservedVw = curVw;
                                lastObservedVh = curVh;
                                scheduleLayoutSync(false);
                            });
                            if (document.documentElement) ro.observe(document.documentElement);
                        }
                        if (window.MutationObserver) {
                            var timer = null;
                            var urgentAttrChange = false;
                            var runMutationWork = function() {
                                timer = null;
                                var wasUrgent = urgentAttrChange;
                                urgentAttrChange = false;
                                if (isActivelyScrolling && !wasUrgent) {
                                    timer = setTimeout(runMutationWork, 250);
                                    return;
                                }
                                hideOpenAppButtons();
                                applyPlayerFit(false);
                                if (!document.documentElement ||
                                    (!document.documentElement.classList.contains('browson-yt-fs') &&
                                        !document.documentElement.classList.contains('browson-yt-shorts'))) {
                                    applyShortsAndCards();
                                }
                            };
                            var mo = new MutationObserver(function(mutations) {
                                var relevant = false;
                                var needsFastPanelSync = false;
                                for (var m = 0; m < mutations.length; m++) {
                                    var mut = mutations[m];
                                    var target = mut.target;
                                    if (mut.type === 'attributes') {
                                        var attr = mut.attributeName || '';
                                        if (attr === 'visibility' || attr === 'collapsed' || attr === 'hidden' || attr === 'engagement-panel-open' || attr === 'faux-fullscreen' || attr === 'fullscreen') {
                                            needsFastPanelSync = true;
                                            relevant = true;
                                            break;
                                        }
                                    }
                                    if (target && target.classList && target.classList.contains('browson-yt-below-spacer')) {
                                        continue;
                                    }
                                    if (target && target.closest &&
                                        target.closest('#movie_player, .html5-video-player, .ytp-chrome-bottom, .ytp-progress-bar, .ytp-time-display, .ytp-tooltip, .ytp-bezel, yt-live-chat-app, ytm-comment-thread-renderer, ytd-comment-thread-renderer')) {
                                        continue;
                                    }
                                    relevant = true;
                                    break;
                                }
                                if (!relevant) return;
                                if (needsFastPanelSync) {
                                    urgentAttrChange = true;
                                    if (timer) {
                                        clearTimeout(timer);
                                        timer = null;
                                    }
                                    timer = setTimeout(runMutationWork, 50);
                                } else if (!timer) {
                                    timer = setTimeout(runMutationWork, 450);
                                }
                            });
                            mo.observe(document.documentElement || document.body, {
                                childList: true,
                                subtree: true,
                                attributes: true,
                                attributeFilter: ['faux-fullscreen', 'fullscreen', 'hidden', 'visibility', 'collapsed', 'engagement-panel-open']
                            });
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildNestedScrollDetectorJs(): String =
        WebViewScriptBuilders.buildNestedScrollDetectorJs()

    fun buildFullscreenObserverJs(): String =
        WebViewScriptBuilders.buildFullscreenObserverJs()

    fun buildExitFullscreenJs(): String =
        WebViewScriptBuilders.buildExitFullscreenJs()

    fun buildAntiTrackingFingerprintGuardJs(): String =
        WebViewScriptBuilders.buildAntiTrackingFingerprintGuardJs()

    fun resolvePreferredColorScheme(
        override: com.example.model.WebpageThemeOverride,
        forceDarkWeb: Boolean
    ): String? =
        WebViewScriptBuilders.resolvePreferredColorScheme(override, forceDarkWeb)

    fun buildPrivacyHeaders(
        antiTrackingStrict: Boolean,
        preferredColorScheme: String? = null,
        dataSavingEnabled: Boolean = false
    ): Map<String, String> =
        WebViewScriptBuilders.buildPrivacyHeaders(antiTrackingStrict, preferredColorScheme, dataSavingEnabled)

    fun loadUrlWithPrivacyHeaders(
        webView: WebView,
        url: String,
        antiTrackingStrict: Boolean,
        preferredColorScheme: String? = null,
        dataSavingEnabled: Boolean = false
    ) {
        WebViewScriptBuilders.loadUrlWithPrivacyHeaders(
            webView,
            url,
            antiTrackingStrict,
            preferredColorScheme,
            dataSavingEnabled
        )
    }

    fun buildColorSchemeHookJs(): String =
        WebViewScriptBuilders.buildColorSchemeHookJs()

    fun buildRuntimeFlagsSyncJs(
        antiTrackingStrict: Boolean,
        loginCaptureEnabled: Boolean,
        dataSavingEnabled: Boolean = false,
        mediaSniffingEnabled: Boolean = false
    ): String =
        WebViewScriptBuilders.buildRuntimeFlagsSyncJs(
            antiTrackingStrict,
            loginCaptureEnabled,
            dataSavingEnabled,
            mediaSniffingEnabled
        )

    fun buildWebZoomJs(zoomPercent: Int, forceEnablePinchZoom: Boolean = true): String =
        WebViewScriptBuilders.buildWebZoomJs(zoomPercent, forceEnablePinchZoom)

    fun buildTextWrapJs(enabled: Boolean): String =
        WebViewScriptBuilders.buildTextWrapJs(enabled)

    fun buildHitTestDetailsJs(cssX: Float, cssY: Float): String =
        WebViewScriptBuilders.buildHitTestDetailsJs(cssX, cssY)

    fun mergeLongPressTarget(
        hitType: Int,
        hitExtra: String?,
        jsJson: String?,
        pageUrl: String
    ): WebLongPressTarget? =
        WebViewScriptBuilders.mergeLongPressTarget(hitType, hitExtra, jsJson, pageUrl)

    fun supportsNativeForceDark(): Boolean =
        WebViewScriptBuilders.supportsNativeForceDark()

    fun parseScannedWebpageIsDark(rawJsResult: String?): Boolean =
        WebViewScriptBuilders.parseScannedWebpageIsDark(rawJsResult)

    fun buildScanWebpageThemeJs(): String =
        WebViewScriptBuilders.buildScanWebpageThemeJs()

    fun buildForceDarkFallbackJs(enabled: Boolean): String =
        WebViewScriptBuilders.buildForceDarkFallbackJs(enabled)

    fun buildWebpageThemeCssJs(
        mode: WebpageCssThemeMode,
        skipDarkIfAlreadyDark: Boolean = false
    ): String =
        WebViewScriptBuilders.buildWebpageThemeCssJs(mode, skipDarkIfAlreadyDark)
}

