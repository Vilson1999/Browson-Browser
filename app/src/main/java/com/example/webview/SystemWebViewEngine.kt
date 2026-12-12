package com.example.webview

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewDatabase
import androidx.core.content.FileProvider
import kotlin.math.abs
import androidx.webkit.ServiceWorkerClientCompat
import androidx.webkit.ServiceWorkerControllerCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewStartUpConfig
import androidx.webkit.WebViewStartUpResult
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.network.WebViewAdBlocker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.InetAddress
import java.net.URLEncoder
import java.util.Collections
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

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
    val httpsOnlyMode: Boolean = false,
    val allowFileAccess: Boolean = false
) {
    val isPrivateSession: Boolean
        get() = isIncognito || privateBrowsingEnabled
}

data class ReaderArticle(
    val title: String,
    val byline: String,
    val siteName: String,
    val url: String,
    val paragraphs: List<String>,
    val wordCount: Int,
    val readMinutes: Int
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
    data object ExtractReaderContent : WebViewCommand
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
    var wasReaderApplied: Boolean = false,
    var lastAppliedBgArgb: Int? = null,
    var lastAppliedConfig: Pair<WebViewRuntimeConfig, Boolean>? = null,
    var lastDesktopMode: Boolean? = null,
    @Volatile var previewCapturedPageKey: String? = null,
    @Volatile var previewLockedForCurrentPage: Boolean = false,
    @Volatile var pendingBackForwardPreviewUpdate: Boolean = false,
    @Volatile var previewCaptureGeneration: Long = 0L,
    @Volatile var isDestroyed: Boolean = false,
    @Volatile var isFrozen: Boolean = false,
    @Volatile var wasStoppedBeforeCommit: Boolean = false,
    var lastTouchedAtMs: Long = System.currentTimeMillis(),
    var siteThemeColorArgb: Int? = null
) {
    fun markBackForwardNavigationPending() {
        pendingBackForwardPreviewUpdate = true
        previewLockedForCurrentPage = false
        previewCaptureGeneration++
    }
}

class TabWebViewPool(
    private val maxPoolSize: Int = 5
) {
    private val sessions = linkedMapOf<String, TabWebViewSession>()
    private var dynamicMaxPoolSize: Int = maxPoolSize.coerceAtLeast(1)

    val activeSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed }

    val runningSessionCount: Int
        get() = sessions.count { !it.value.isDestroyed && !it.value.isFrozen }

    val frozenSessionIds: Set<String>
        get() = sessions.filterValues { !it.isDestroyed && it.isFrozen }.keys.toSet()

    fun get(tabId: String): TabWebViewSession? {
        val session = sessions[tabId]?.takeIf { !it.isDestroyed } ?: return null
        // Touch entry in LRU order
        session.lastTouchedAtMs = System.currentTimeMillis()
        sessions.remove(tabId)
        sessions[tabId] = session
        return session
    }

    fun getOrCreate(tabId: String, factory: () -> WebView): TabWebViewSession {
        val existing = sessions[tabId]
        if (existing != null && !existing.isDestroyed) {
            existing.lastTouchedAtMs = System.currentTimeMillis()
            sessions.remove(tabId)
            sessions[tabId] = existing
            return existing
        }
        if (existing != null) {
            sessions.remove(tabId)
        }
        evictOldestIfNeeded(excludingTabId = tabId)
        return TabWebViewSession(webView = factory()).also { sessions[tabId] = it }
    }

    private fun evictOldestIfNeeded(excludingTabId: String) {
        val cap = dynamicMaxPoolSize.coerceAtLeast(1)
        while (sessions.size >= cap) {
            val candidateKey = sessions.entries
                .firstOrNull { (id, s) -> id != excludingTabId && s.isFrozen }?.key
                ?: sessions.keys.firstOrNull { it != excludingTabId }
                ?: break
            sessions.remove(candidateKey)?.let { destroySessionSafely(it) }
        }
    }

    fun remove(tabId: String) {
        val session = sessions.remove(tabId) ?: return
        destroySessionSafely(session)
    }

    fun retainOnlyTabs(activeWebTabIds: Set<String>) {
        val toRemove = sessions.keys.filter { it !in activeWebTabIds }
        toRemove.forEach { id ->
            sessions.remove(id)?.let { destroySessionSafely(it) }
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

    fun pauseOthers(activeTabId: String?) {
        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            if (id == activeTabId) {
                session.isFrozen = false
                runCatching {
                    session.webView.onResume()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                    }
                }
            } else {
                runCatching {
                    session.webView.keepScreenOn = false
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
        isSecondaryScreenOpen: Boolean
    ): Set<String> {
        val plan = computeTabControlPolicy(
            allWebTabIds = allWebTabIds,
            activeTabId = activeTabId,
            orderedMruTabIds = orderedMruTabIds,
            smartTabControlEnabled = smartTabControlEnabled,
            runningTabLimitEnabled = runningTabLimitEnabled,
            runningTabLimitCount = runningTabLimitCount
        )
        dynamicMaxPoolSize = plan.maxLivePoolSize.coerceAtLeast(1)

        sessions.forEach { (id, session) ->
            if (session.isDestroyed) return@forEach
            if (id in plan.frozenTabIds) {
                freezeSession(session)
            } else {
                session.isFrozen = false
                if (!isSecondaryScreenOpen && isViewingWeb && id == activeTabId) {
                    runCatching {
                        session.webView.onResume()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                    }
                } else if (!isSecondaryScreenOpen && id in plan.activeTabIds && (runningTabLimitEnabled || smartTabControlEnabled)) {
                    runCatching {
                        session.webView.keepScreenOn = false
                        session.webView.onResume()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, false)
                        }
                    }
                } else {
                    runCatching {
                        session.webView.keepScreenOn = false
                        session.webView.onPause()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true)
                        }
                    }
                }
            }
        }

        val maxLive = dynamicMaxPoolSize
        while (sessions.size > maxLive) {
            val candidateKey = sessions.keys.firstOrNull { it != activeTabId && it in plan.frozenTabIds }
                ?: sessions.keys.firstOrNull { it != activeTabId && it !in plan.activeTabIds }
                ?: sessions.keys.firstOrNull { it != activeTabId }
                ?: break
            sessions.remove(candidateKey)?.let { destroySessionSafely(it) }
        }

        return plan.frozenTabIds
    }

    private fun freezeSession(session: TabWebViewSession) {
        session.isFrozen = true
        if (!session.hasPageCommitted && session.isLoading) {
            session.wasStoppedBeforeCommit = true
            session.isLoading = false
        }
        runCatching {
            session.webView.keepScreenOn = false
            session.webView.stopLoading()
            session.webView.onPause()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                session.webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_WAIVED, true)
            }
        }
    }

    fun destroyAll() {
        val all = sessions.values.toList()
        sessions.clear()
        all.forEach { destroySessionSafely(it) }
    }

    private fun destroySessionSafely(session: TabWebViewSession) {
        if (session.isDestroyed) return
        session.isDestroyed = true
        runCatching {
            val wv = session.webView
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            wv.destroy()
        }
    }

    companion object {
        const val MIN_RUNNING_TABS = 1
        const val MAX_RUNNING_TABS = 20

        fun computeTabControlPolicy(
            allWebTabIds: List<String>,
            activeTabId: String?,
            orderedMruTabIds: List<String>,
            smartTabControlEnabled: Boolean,
            runningTabLimitEnabled: Boolean,
            runningTabLimitCount: Int
        ): TabControlPolicyPlan {
            val distinctWebIds = allWebTabIds.distinct()
            val webSet = distinctWebIds.toSet()
            val prioritized = buildList {
                if (activeTabId != null && activeTabId in webSet) {
                    add(activeTabId)
                }
                orderedMruTabIds.forEach { id ->
                    if (id in webSet && id !in this) {
                        add(id)
                    }
                }
                distinctWebIds.asReversed().forEach { id ->
                    if (id !in this) {
                        add(id)
                    }
                }
            }

            val totalWebTabs = prioritized.size
            val clampedRunningLimit = runningTabLimitCount.coerceIn(MIN_RUNNING_TABS, MAX_RUNNING_TABS)

            val (allowedActiveCount, maxLivePoolSize) = when {
                runningTabLimitEnabled -> {
                    clampedRunningLimit to clampedRunningLimit
                }
                smartTabControlEnabled -> {
                    when {
                        totalWebTabs >= 20 -> 1 to 2
                        totalWebTabs >= 10 -> 2 to 3
                        else -> 3 to 4
                    }
                }
                else -> {
                    totalWebTabs.coerceAtLeast(1) to 20
                }
            }

            val activeTabIds = prioritized.take(allowedActiveCount).toSet()
            val frozenTabIds = prioritized.drop(allowedActiveCount).toSet()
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
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val MOBILE_CHROME_FALLBACK_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val _engineInfo = MutableStateFlow(WebViewEngineInfo())
    val engineInfo: StateFlow<WebViewEngineInfo> = _engineInfo.asStateFlow()

    @Volatile
    private var cachedDefaultMobileUserAgent: String? = null
    private val lastYouTubeDnsWarmupMs = AtomicLong(0L)
    private val activeServiceWorkerPageUrl = AtomicReference("")
    private val serviceWorkerHookInstalled = AtomicBoolean(false)
    private val documentStartScriptWebViews = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<WebView, Boolean>())
    )
    private val backgroundIoExecutor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "browson-webview-io").apply { isDaemon = true }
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
                            if (WebViewAdBlocker.isBlockedRequest(reqUrl, reqHost, pageHost)) {
                                val inferred = ContentBlockerEngine.inferResourceType(reqUrl, headers)
                                return WebViewAdBlocker.blockedResponse(reqUrl, inferred)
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
                    YouTubeAdBlocker.buildDocumentStartScript(),
                    YouTubeAdBlocker.DOCUMENT_START_ORIGINS
                )
            }
        }.onFailure {
            Log.d(TAG, "addDocumentStartJavaScript setup skipped: ${it.message}")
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

        runCatching {
            val config = WebViewStartUpConfig.Builder(backgroundIoExecutor).build()
            WebViewCompat.startUpWebView(
                appContext,
                config,
                WebViewCompat.WebViewStartUpCallback { _ ->
                    _engineInfo.value = _engineInfo.value.copy(isWarmedUp = true)
                    installServiceWorkerBlocker()
                }
            )
        }.onFailure {
            Log.d(TAG, "startUpWebView not supported on host runtime: ${it.message}")
            installServiceWorkerBlocker()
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
        settings.javaScriptEnabled = config.javaScriptEnabled
        applyPrivateBrowsingFlags(webView, settings, isPrivate)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.setSupportZoom(config.forceEnableZoom)
        settings.builtInZoomControls = config.forceEnableZoom
        settings.displayZoomControls = false
        settings.textZoom = config.textZoomPercent.coerceIn(70, 150)
        settings.mixedContentMode = if (config.httpsOnlyMode) {
            WebSettings.MIXED_CONTENT_NEVER_ALLOW
        } else {
            WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.allowFileAccess = config.allowFileAccess
        settings.allowContentAccess = true

        val desiredUa = if (config.isDesktopSite) {
            DESKTOP_USER_AGENT
        } else {
            cachedDefaultMobileUserAgent ?: settings.userAgentString
        }
        if (settings.userAgentString != desiredUa) {
            settings.userAgentString = desiredUa
        }
        settings.layoutAlgorithm = WebSettings.LayoutAlgorithm.NORMAL
        runCatching { webView.setInitialScale(0) }

        // Keep WebView default LAYER_TYPE_NONE so hardware-accelerated <video> and WebGL/WebGPU surfaces compose cleanly
        webView.setLayerType(View.LAYER_TYPE_NONE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
        }
        webView.isVerticalScrollBarEnabled = true
        webView.isHorizontalScrollBarEnabled = true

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
            val cookieManager = CookieManager.getInstance()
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
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.importantForAutofill = if (privateBrowsingEnabled) {
                View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
            } else {
                View.IMPORTANT_FOR_AUTOFILL_AUTO
            }
        }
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

    fun isBitmapVisuallyBlank(bitmap: Bitmap): Boolean {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return true
        val w = bitmap.width
        val h = bitmap.height
        val stepX = (w / 12).coerceAtLeast(1)
        val stepY = (h / 16).coerceAtLeast(1)
        var refColor = 0
        var hasRef = false
        var nonUniformCount = 0
        var y = 0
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
                        if (nonUniformCount >= 3) return false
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
        if (shouldCancel() || webView.width <= 0 || webView.height <= 0 || webView.scrollY > 4) {
            onCaptured(null)
            return
        }

        val fallbackDraw = {
            if (shouldCancel() || webView.scrollY > 4) {
                onCaptured(null)
            } else {
                val drawn = captureTabPreviewBitmap(
                    webView = webView,
                    maxWidthPx = maxWidthPx,
                    jpegQuality = jpegQuality,
                    backgroundColor = backgroundColor,
                    requireAtTop = true
                )
                val valid = drawn?.takeIf { !isBitmapVisuallyBlank(it) }
                if (valid == null && drawn != null && !drawn.isRecycled) {
                    drawn.recycle()
                }
                onCaptured(valid)
            }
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
                                if (shouldCancel() || webView.scrollY > 4) {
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
                                fallbackDraw()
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

        fallbackDraw()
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

    fun extractReaderContent(webView: WebView, currentUrl: String, onExtracted: (ReaderArticle?) -> Unit) {
        val script = """
            (function() {
                try {
                    var title = document.title || '';
                    var article = document.querySelector('article') || document.querySelector('main') || document.body;
                    var bylineEl = document.querySelector('[rel="author"], .author, .byline, meta[name="author"]');
                    var byline = bylineEl ? (bylineEl.content || bylineEl.innerText || '') : '';
                    var siteEl = document.querySelector('meta[property="og:site_name"]');
                    var siteName = siteEl ? (siteEl.content || '') : (window.location.hostname || '');
                    var nodes = article ? article.querySelectorAll('h1, h2, h3, p, li, blockquote') : [];
                    var paragraphs = [];
                    for (var i = 0; i < nodes.length; i++) {
                        var text = (nodes[i].innerText || '').trim().replace(/\s+/g, ' ');
                        if (text.length >= 20 && paragraphs.indexOf(text) === -1) {
                            paragraphs.push(text);
                        }
                    }
                    if (paragraphs.length === 0 && article) {
                        var fallback = (article.innerText || '').split(/\n+/).map(function(s){ return s.trim(); }).filter(function(s){ return s.length > 20; });
                        paragraphs = fallback.slice(0, 120);
                    }
                    return JSON.stringify({
                        title: title,
                        byline: byline.trim(),
                        siteName: siteName.trim(),
                        paragraphs: paragraphs.slice(0, 150)
                    });
                } catch (e) {
                    return '';
                }
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            val jsonStr = decodeJsStringResult(raw)
            val parsed = parseReaderJson(jsonStr, currentUrl)
            onExtracted(parsed)
        }
    }

    internal fun parseReaderJson(jsonStr: String, currentUrl: String): ReaderArticle? {
        if (jsonStr.isBlank()) return null
        return runCatching {
            val obj = JSONObject(jsonStr)
            val title = obj.optString("title").ifBlank { currentUrl }
            val byline = obj.optString("byline")
            val siteName = obj.optString("siteName")
            val array = obj.optJSONArray("paragraphs") ?: JSONArray()
            val paragraphs = buildList {
                for (i in 0 until array.length()) {
                    val p = array.optString(i).trim()
                    if (p.isNotEmpty()) add(p)
                }
            }
            if (paragraphs.isEmpty()) return null
            val wordCount = paragraphs.sumOf { it.split(Regex("\\s+")).size }
            val readMinutes = ((wordCount / 200.0).let { kotlin.math.ceil(it).toInt() }).coerceAtLeast(1)
            ReaderArticle(
                title = title,
                byline = byline,
                siteName = siteName,
                url = currentUrl,
                paragraphs = paragraphs,
                wordCount = wordCount,
                readMinutes = readMinutes
            )
        }.getOrNull()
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

    fun ensurePersistentCookiesEnabled(acceptCookies: Boolean = true) {
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(acceptCookies)
        }
    }

    fun flushCookies() {
        backgroundIoExecutor.execute {
            runCatching {
                CookieManager.getInstance().flush()
            }
        }
    }

    fun warmUpYouTubeHosts() {
        val now = android.os.SystemClock.uptimeMillis()
        val prev = lastYouTubeDnsWarmupMs.get()
        if (now - prev < 60_000L && prev != 0L) return
        if (!lastYouTubeDnsWarmupMs.compareAndSet(prev, now)) return
        backgroundIoExecutor.execute {
            listOf(
                "m.youtube.com",
                "www.youtube.com",
                "i.ytimg.com",
                "yt3.ggpht.com",
                "redirector.googlevideo.com",
                "youtubei.googleapis.com"
            ).forEach { host ->
                runCatching { InetAddress.getByName(host) }
            }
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
            WebStorage.getInstance().deleteAllData()
            @Suppress("DEPRECATION")
            val webDb = WebViewDatabase.getInstance(context.applicationContext)
            @Suppress("DEPRECATION")
            webDb?.clearFormData()
            @Suppress("DEPRECATION")
            webDb?.clearHttpAuthUsernamePassword()
        }
        runCatching {
            val cookieManager = CookieManager.getInstance()
            cookieManager.removeSessionCookies {
                cookieManager.flush()
                onComplete()
            }
            return
        }
        onComplete()
    }

    fun isPureBenchmarkHost(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val host = runCatching { Uri.parse(raw).host?.lowercase() }.getOrNull() ?: return false
        return host == "browserbench.org" ||
            host.endsWith(".browserbench.org") ||
            host == "gpuscore.com" ||
            host.endsWith(".gpuscore.com")
    }

    fun isYouTubeUrl(url: String?): Boolean {
        val raw = url?.trim() ?: return false
        if (raw.isBlank()) return false
        val host = runCatching { Uri.parse(raw).host?.lowercase() }.getOrNull() ?: return false
        return host == "youtube.com" ||
            host == "m.youtube.com" ||
            host == "www.youtube.com" ||
            host == "youtu.be" ||
            (host.endsWith(".youtube.com") && host != "studio.youtube.com" && host != "accounts.youtube.com")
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
                        '/* Simple default YouTube home, card, thumbnail, and player poster background */',
                        'html, body, ytm-app, ytm-browse, ytm-search, ytm-watch, ytm-section-list-renderer, ytm-rich-grid-renderer, ytd-app, ytd-browse, ytd-two-column-browse-results-renderer, ytd-rich-grid-renderer { background-image: none !important; }',
                        'ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-media-item, .ytLockupViewModelHost, .YtmCompactMediaItemHost, ytm-playlist-panel-renderer { background: transparent !important; box-shadow: none !important; }',
                        'html.browson-yt-watch .html5-video-player, html.browson-yt-watch .ytp-cued-thumbnail-overlay, #player-container-id .html5-video-player { background-color: #000000 !important; background-image: none !important; }',
                        '.ytp-cued-thumbnail-overlay-image { background-size: contain !important; background-position: center center !important; background-repeat: no-repeat !important; background-color: #000000 !important; }',
                        '.ytThumbnailViewModelBlurredImage { display: none !important; }',
                        '.video-thumbnail-container-large, .video-thumbnail-container-compact, .ytLockupViewModelContentImage, .shortsLockupViewModelHostThumbnailContainer, .reel-item-thumbnail-container, yt-thumbnail-view-model { background-color: rgba(128, 128, 128, 0.12) !important; background-image: none !important; box-shadow: none !important; border: none !important; border-radius: 8px !important; }',
                        '',
                        '/* Uncapped edge-to-edge player sized to video aspect ratio (active watch pages only) */',
                        'html.browson-yt-watch .player-container, html.browson-yt-watch .player-container.sticky-player, html.browson-yt-watch #player-container-id { left: 0 !important; right: 0 !important; width: 100% !important; max-width: none !important; height: auto !important; min-height: var(--browson-player-h, 0px) !important; max-height: none !important; overflow: visible !important; z-index: 25 !important; }',
                        '#header-bar, ytm-mobile-topbar-renderer, ytm-header { z-index: 40 !important; }',
                        'html.browson-yt-watch #player, html.browson-yt-watch ytm-player, html.browson-yt-watch ytm-watch .player-size, html.browson-yt-watch .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player ytm-watch .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .mweb-phone-metadata-split-view .player-container .player-size, html.browson-yt-watch .mweb-landscape-full-size-player .mweb-phone-metadata-split-view ytm-watch .player-size { width: 100% !important; max-width: none !important; max-height: none !important; aspect-ratio: auto !important; padding-bottom: var(--browson-player-pb, 56.25%) !important; height: var(--browson-player-h, auto) !important; overflow: hidden !important; }',
                        'html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) #player-container-id[hidden], html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container[hidden], html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) ytm-watch[hidden] { display: none !important; height: 0 !important; min-height: 0 !important; padding: 0 !important; }',
                        'html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) #player-container-id:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]), html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container.sticky-player:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]), html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts) .player-container:not(.ytp-miniplayer):not(.miniplayer):not([miniplayer]) .player-size { min-height: 0 !important; padding-bottom: 0 !important; }',
                        'body.page-shorts .player-container, body.page-shorts #player-container-id, html.browson-yt-shorts .player-container, html.browson-yt-shorts #player-container-id { min-height: 0 !important; z-index: auto !important; }',
                        'body.page-shorts .player-container .player-size, body.page-shorts ytm-watch .player-size, html.browson-yt-shorts .player-container .player-size, html.browson-yt-shorts ytm-watch .player-size { padding-bottom: 0 !important; height: 100% !important; }',
                        'html.browson-yt-watch .player-container .html5-video-player, html.browson-yt-watch .player-container .html5-video-container, html.browson-yt-watch #player-container-id .html5-video-player, html.browson-yt-watch #player-container-id .html5-video-container { width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; left: 0 !important; top: 0 !important; right: 0 !important; bottom: 0 !important; }',
                        '.html5-video-player video.video-stream, ytm-watch video.video-stream, ytm-reel-video-renderer video, ytd-player video.video-stream, #movie_player video.video-stream { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100% !important; height: 100% !important; max-width: none !important; max-height: none !important; margin: auto !important; object-fit: contain !important; transform: none !important; }',
                        'ytm-watch, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer, .watch-below-the-player, ytm-playlist-panel-renderer, .playlist-panel, ytm-search, ytm-section-list-renderer, ytm-rich-grid-renderer:not(.is-shorts) { width: 100% !important; max-width: none !important; margin-left: 0 !important; margin-right: 0 !important; }',
                        '.watch-below-the-player, ytm-single-column-watch-next-results-renderer, ytm-watch-next-secondary-results-renderer { position: relative !important; z-index: 1 !important; clear: both !important; }',
                        'ytm-playlist-panel-renderer, .playlist-panel { z-index: 10 !important; clear: both !important; }',
                        'body[engagement-panel-open] ytm-engagement-panel.force-fullscreen { z-index: 50 !important; }',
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
                        '/* Home, Search, Channel, Playlist, and Related Videos: 16:9 posters/thumbnails everywhere */',
                        'ytm-rich-grid-renderer:not(.is-shorts) .rich-grid-renderer-contents { display: block !important; margin: 0 !important; padding: 0 !important; }',
                        'ytm-rich-grid-renderer:not(.is-shorts) ytm-rich-item-renderer:not(.is-shorts):not(.browson-shorts-card) { display: block !important; width: 100% !important; max-width: 100% !important; margin-left: 0 !important; margin-right: 0 !important; }',
                        'ytm-video-with-context-renderer:not(.browson-shorts-card), ytm-compact-video-renderer:not(.browson-shorts-card), ytm-grid-video-renderer:not(.browson-shorts-card), ytm-playlist-video-renderer:not(.browson-shorts-card), ytm-compact-playlist-renderer, ytm-playlist-renderer { display: block !important; width: 100% !important; max-width: 100% !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton), .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) { display: block !important; width: 100% !important; max-width: 100% !important; padding: 0 12px 16px !important; margin: 0 !important; box-sizing: border-box !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .media-item-thumbnail-container { display: block !important; width: 100% !important; max-width: 100% !important; margin: 0 0 10px 0 !important; padding: 0 !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .video-thumbnail-container-large, .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) .video-thumbnail-container-compact, ytm-grid-video-renderer:not(.browson-shorts-card) .video-thumbnail-container-compact, ytm-playlist-video-renderer:not(.browson-shorts-card) .video-thumbnail-container-compact { display: block !important; width: 100% !important; max-width: 100% !important; height: 0 !important; min-height: 0 !important; padding-top: 0 !important; padding-bottom: 56.25% !important; margin: 0 0 10px 0 !important; border-radius: 8px !important; overflow: hidden !important; position: relative !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .video-thumbnail-container-large:before, .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) .video-thumbnail-container-compact:before { display: none !important; content: none !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-card):not(.big-shorts-singleton) .media-item-thumbnail-container .video-thumbnail-img, ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .video-thumbnail-container-large .video-thumbnail-img, ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .video-thumbnail-container-compact .video-thumbnail-img, .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) .video-thumbnail-container-compact .video-thumbnail-img { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; width: 100% !important; height: 100% !important; min-height: 100% !important; aspect-ratio: 16 / 9 !important; object-fit: cover !important; margin: auto !important; }',
                        'ytm-media-item:not(.browson-shorts-card):not(.big-shorts-singleton) .media-item-details, .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) .YtmCompactMediaItemMetadata { display: flex !important; width: 100% !important; margin: 0 !important; padding: 0 !important; }',
                        'ytm-rich-item-renderer:not(.is-shorts):not(.browson-shorts-card) .ytLockupViewModelHost:not(.browson-shorts-card), ytm-item-section-renderer .ytLockupViewModelHost:not(.browson-shorts-card), ytm-browse .ytLockupViewModelHost:not(.browson-shorts-card), ytm-watch .ytLockupViewModelHost:not(.browson-shorts-card), .ytLockupViewModelHost:not(.browson-shorts-card) { display: block !important; width: 100% !important; max-width: 100% !important; padding: 0 12px 16px !important; box-sizing: border-box !important; }',
                        '.ytLockupViewModelHost:not(.browson-shorts-card) .ytLockupViewModelWrapper { display: flex !important; flex-direction: column !important; width: 100% !important; }',
                        '.ytLockupViewModelHost:not(.browson-shorts-card) .ytLockupViewModelContentImage { display: block !important; width: 100% !important; max-width: 100% !important; margin: 0 0 10px 0 !important; padding: 0 !important; box-sizing: border-box !important; border-radius: 8px !important; overflow: visible !important; }',
                        '.ytLockupViewModelHost:not(.browson-shorts-card) yt-thumbnail-view-model, ytm-rich-item-renderer:not(.is-shorts):not(.browson-shorts-card) yt-thumbnail-view-model, ytm-video-with-context-renderer:not(.browson-shorts-card) yt-thumbnail-view-model, ytm-compact-video-renderer:not(.browson-shorts-card) yt-thumbnail-view-model, ytm-grid-video-renderer:not(.browson-shorts-card) yt-thumbnail-view-model, ytm-playlist-video-renderer:not(.browson-shorts-card) yt-thumbnail-view-model { position: relative !important; display: block !important; width: 100% !important; aspect-ratio: 16 / 9 !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; overflow: hidden !important; border-radius: 8px !important; }',
                        '.ytLockupViewModelHost:not(.browson-shorts-card) yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage), ytm-rich-item-renderer:not(.is-shorts):not(.browson-shorts-card) yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage), ytm-video-with-context-renderer:not(.browson-shorts-card) yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage), ytm-compact-video-renderer:not(.browson-shorts-card) yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage) { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; transform: none !important; width: 100% !important; height: 100% !important; aspect-ratio: 16 / 9 !important; object-fit: cover !important; }',
                        'ytm-playlist-panel-video-renderer .YtmCompactMediaItemHost, ytm-playlist-panel-video-renderer .ytLockupViewModelHost { display: flex !important; padding: 8px 12px !important; }',
                        'ytm-playlist-panel-video-renderer .ytLockupViewModelWrapper { flex-direction: row !important; align-items: flex-start !important; }',
                        'ytm-playlist-panel-video-renderer .ytLockupViewModelContentImage { width: 120px !important; min-width: 120px !important; max-width: 120px !important; flex: 0 0 120px !important; margin: 0 12px 0 0 !important; padding: 0 !important; }',
                        'ytm-playlist-panel-video-renderer .YtmCompactMediaItemHost:not([data-has-subscribe-button="true"]):not(.browson-shorts-card) .video-thumbnail-container-compact, ytm-playlist-panel-video-renderer .video-thumbnail-container-compact, ytm-playlist-panel-video-renderer .ytLockupViewModelHost yt-thumbnail-view-model, ytm-playlist-panel-video-renderer yt-thumbnail-view-model { display: block !important; width: 120px !important; min-width: 120px !important; max-width: 120px !important; flex: 0 0 120px !important; aspect-ratio: 16 / 9 !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; margin: 0 12px 0 0 !important; position: relative !important; overflow: hidden !important; border-radius: 6px !important; }',
                        'ytm-playlist-panel-video-renderer .video-thumbnail-img, ytm-playlist-panel-video-renderer yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage) { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; transform: none !important; width: 100% !important; height: 100% !important; aspect-ratio: 16 / 9 !important; object-fit: cover !important; }',
                        'ytd-rich-grid-renderer { --ytd-rich-grid-items-per-row: 1 !important; }',
                        'ytd-search ytd-video-renderer #dismissible, ytd-watch-flexy #related ytd-compact-video-renderer #dismissible { display: block !important; width: 100% !important; }',
                        'ytd-rich-item-renderer:not([is-shorts]):not(.browson-shorts-card) ytd-thumbnail, ytd-search ytd-video-renderer:not(.browson-shorts-card) ytd-thumbnail, ytd-watch-flexy #related ytd-compact-video-renderer:not(.browson-shorts-card) ytd-thumbnail, ytd-grid-video-renderer:not(.browson-shorts-card) ytd-thumbnail, ytd-playlist-video-renderer ytd-thumbnail { width: 100% !important; max-width: 100% !important; height: auto !important; aspect-ratio: 16 / 9 !important; margin: 0 0 10px 0 !important; border-radius: 8px !important; overflow: hidden !important; }',
                        'ytd-playlist-panel-video-renderer ytd-thumbnail { aspect-ratio: 16 / 9 !important; height: auto !important; border-radius: 6px !important; overflow: hidden !important; }',
                        '',
                        '/* Shorts: single-row left/right scrollable list and 9:16 portrait thumbnails everywhere */',
                        '.browson-shorts-shelf .ytGridLayoutContainer, .browson-shorts-shelf .ytGridLayoutV2Container, .browson-shorts-shelf .browson-shorts-row-track, .browson-shorts-shelf .reel-shelf-items, .browson-shorts-shelf .rich-shelf-items, ytm-reel-shelf-renderer .reel-shelf-items, ytd-reel-shelf-renderer #items, ytd-rich-shelf-renderer[is-shorts] #contents { display: flex !important; flex-direction: row !important; flex-wrap: nowrap !important; align-items: flex-start !important; overflow-x: auto !important; overflow-y: hidden !important; gap: 10px !important; padding: 4px 12px 12px !important; margin: 0 !important; width: 100% !important; box-sizing: border-box !important; -webkit-overflow-scrolling: touch !important; scrollbar-width: none !important; scroll-snap-type: x proximity !important; }',
                        '.browson-shorts-shelf .ytGridLayoutContainer::-webkit-scrollbar, .browson-shorts-shelf .ytGridLayoutV2Container::-webkit-scrollbar, .browson-shorts-shelf .browson-shorts-row-track::-webkit-scrollbar, .browson-shorts-shelf .reel-shelf-items::-webkit-scrollbar, .browson-shorts-shelf .rich-shelf-items::-webkit-scrollbar, ytm-reel-shelf-renderer .reel-shelf-items::-webkit-scrollbar { display: none !important; }',
                        '.browson-shorts-shelf .ytGridLayoutRow, .browson-shorts-row-track > .ytGridShelfViewModelGridShelfRow { display: contents !important; }',
                        '.browson-shorts-shelf .ytGridLayoutContainer > .ytGridLayoutRow > div, .browson-shorts-shelf .ytGridLayoutV2Container > div, .browson-shorts-row-track .ytGridShelfViewModelGridShelfItem, .browson-shorts-row-track .ytGridShelfViewModelGridShelfItemV2, .browson-shorts-shelf .reel-shelf-items > *, .browson-shorts-shelf .rich-shelf-items > *, ytm-reel-shelf-renderer .reel-shelf-items > *, .browson-shorts-shelf .browson-shorts-card, ytd-reel-shelf-renderer #items > *, ytd-rich-shelf-renderer[is-shorts] #contents > * { flex: 0 0 144px !important; width: 144px !important; min-width: 144px !important; max-width: 144px !important; height: auto !important; white-space: normal !important; margin: 0 !important; scroll-snap-align: start !important; }',
                        '.browson-shorts-shelf .ytGridShelfViewModelGridShelfBottomButtonContainer { display: none !important; }',
                        '.browson-shorts-shelf.ytGridShelfViewModelHostHasBottomButton { padding-bottom: 8px !important; margin-bottom: 16px !important; }',
                        '.browson-shorts-shelf .shortsLockupViewModelHost { width: 100% !important; display: block !important; }',
                        '.browson-shorts-standalone { display: block !important; width: 100% !important; max-width: 100% !important; padding: 0 12px 14px !important; box-sizing: border-box !important; }',
                        '.browson-shorts-standalone .media-item-thumbnail-container, .browson-shorts-standalone .ytLockupViewModelContentImage, .browson-shorts-standalone .shortsLockupViewModelHostThumbnailContainer, .browson-shorts-standalone .shortsLockupViewModelHostThumbnailParentContainer, .browson-shorts-standalone .reel-item-thumbnail-container, .browson-shorts-standalone yt-thumbnail-view-model, .browson-shorts-standalone ytd-thumbnail { width: 156px !important; max-width: 156px !important; aspect-ratio: 9 / 16 !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; margin: 0 0 8px 0 !important; position: relative !important; overflow: hidden !important; border-radius: 8px !important; }',
                        '.browson-shorts-shelf .shortsLockupViewModelHostThumbnailContainer, .browson-shorts-shelf .shortsLockupViewModelHostThumbnailParentContainer, .browson-shorts-shelf yt-thumbnail-view-model, .browson-shorts-card .shortsLockupViewModelHostThumbnailContainer, .browson-shorts-card .shortsLockupViewModelHostThumbnailParentContainer, .browson-shorts-card .reel-item-thumbnail-container, .browson-shorts-card .media-item-thumbnail-container, .browson-shorts-card .video-thumbnail-container-large, .browson-shorts-card .video-thumbnail-container-compact, .browson-shorts-card yt-thumbnail-view-model, .browson-shorts-card .ytLockupViewModelContentImage, .shortsLockupViewModelHost .shortsLockupViewModelHostThumbnailContainer, .shortsLockupViewModelHost .shortsLockupViewModelHostThumbnailParentContainer, .shortsLockupViewModelHost yt-thumbnail-view-model, ytm-reel-item-renderer .reel-item-thumbnail-container, ytd-reel-item-renderer ytd-thumbnail { position: relative !important; width: 100% !important; aspect-ratio: 9 / 16 !important; height: auto !important; padding-top: 0 !important; padding-bottom: 0 !important; overflow: hidden !important; border-radius: 8px !important; }',
                        '.shortsLockupViewModelHostThumbnailContainer:before, .browson-shorts-card .video-thumbnail-container-large:before, .browson-shorts-card .video-thumbnail-container-compact:before { display: none !important; content: none !important; }',
                        '.shortsLockupViewModelHost .shortsLockupViewModelHostThumbnail { position: relative !important; inset: auto !important; width: 100% !important; height: auto !important; aspect-ratio: 9 / 16 !important; }',
                        '.browson-shorts-shelf yt-thumbnail-view-model img:not(.ytThumbnailViewModelBlurredImage), .browson-shorts-card img:not(.ytThumbnailViewModelBlurredImage), .shortsLockupViewModelHost img:not(.ytThumbnailViewModelBlurredImage), ytm-shorts-lockup-view-model img:not(.ytThumbnailViewModelBlurredImage), ytm-reel-item-renderer img:not(.ytThumbnailViewModelBlurredImage), .reel-item-thumbnail-container img:not(.ytThumbnailViewModelBlurredImage) { position: absolute !important; inset: 0 !important; top: 0 !important; left: 0 !important; right: 0 !important; bottom: 0 !important; transform: none !important; width: 100% !important; height: 100% !important; min-height: 100% !important; aspect-ratio: 9 / 16 !important; object-fit: cover !important; margin: auto !important; }'
                    ].join('\n');

                    var head = document.head || document.documentElement;
                    if (head) {
                        if (!document.getElementById('browson-yt-preconnect')) {
                            var preMarker = document.createElement('meta');
                            preMarker.id = 'browson-yt-preconnect';
                            head.appendChild(preMarker);
                            ['https://redirector.googlevideo.com', 'https://i.ytimg.com', 'https://yt3.ggpht.com'].forEach(function(origin) {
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

                    function clearBelowPlayerSpacer() {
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
                            fixedPanels[j].style.removeProperty('top');
                            fixedPanels[j].style.removeProperty('bottom');
                            fixedPanels[j].style.removeProperty('height');
                            fixedPanels[j].style.removeProperty('max-height');
                            fixedPanels[j].style.removeProperty('transform');
                            fixedPanels[j].style.removeProperty('z-index');
                            fixedPanels[j].style.removeProperty('overflow-y');
                            delete fixedPanels[j].dataset.browsonPanelOffset;
                        }
                    }

                    function isVisibleHost(el) {
                        if (!el || el.hasAttribute('hidden')) return false;
                        var st = getComputedStyle(el);
                        return !!st && st.display !== 'none' && st.visibility !== 'hidden' && parseFloat(st.opacity || '1') > 0.02;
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
                        var playerTopAtZero = hostPos === 'fixed'
                            ? Math.max(0, Math.round(rawTop))
                            : Math.max(0, Math.round(rawTop + scrollY));
                        var docPlayerBottom = Math.ceil(playerTopAtZero + boxHeight);

                        var flowCandidates = document.querySelectorAll(
                            'ytm-playlist-panel-renderer, .playlist-panel, ytm-watch .watch-below-the-player, ytm-watch ytm-single-column-watch-next-results-renderer, .watch-below-the-player, ytm-single-column-watch-next-results-renderer'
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
                            if (!spacer || spacer.nextElementSibling !== belowTarget) {
                                if (spacer && spacer.parentNode) spacer.parentNode.removeChild(spacer);
                                spacer = document.createElement('div');
                                spacer.className = 'browson-yt-below-spacer';
                                belowTarget.parentNode.insertBefore(spacer, belowTarget);
                            }
                            var currentSpacerH = spacer ? (parseFloat(spacer.style.height) || spacer.getBoundingClientRect().height || 0) : 0;
                            var belowDocTop = belowTarget.getBoundingClientRect().top + scrollY;
                            var naturalBelowDocTop = belowDocTop - currentSpacerH;
                            var neededSpacer = Math.max(0, Math.ceil(docPlayerBottom - naturalBelowDocTop));
                            if (spacer && Math.abs(neededSpacer - currentSpacerH) >= 2) {
                                spacer.style.height = neededSpacer + 'px';
                            }
                        } else if (!watchHost) {
                            var existingSpacers = document.querySelectorAll('.browson-yt-below-spacer');
                            for (var s = 0; s < existingSpacers.length; s++) {
                                if (existingSpacers[s].parentNode) existingSpacers[s].parentNode.removeChild(existingSpacers[s]);
                            }
                        }

                        var engagementOpen = !!(document.body && document.body.hasAttribute('engagement-panel-open'));
                        var overlaySelectors = engagementOpen
                            ? 'ytm-engagement-panel:not(.force-fullscreen):not(.is-shorts-style), ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded, ytm-playlist-panel-renderer, .playlist-panel'
                            : 'ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded, ytm-playlist-panel-renderer, .playlist-panel';
                        var overlayPanels = document.querySelectorAll(overlaySelectors);
                        var viewportBottomLimit = hostPos === 'fixed'
                            ? Math.ceil(Math.max(playerRect.bottom, hostRect.bottom, (activeHeaderBottom || 0) + boxHeight))
                            : Math.ceil(Math.max(playerRect.bottom, hostRect.bottom, activeHeaderBottom || 0));
                        for (var k = 0; k < overlayPanels.length; k++) {
                            var panel = overlayPanels[k];
                            var parentEngagementPanel = panel.closest ? panel.closest('ytm-engagement-panel') : null;
                            if (parentEngagementPanel && !engagementOpen) continue;
                            if (parentEngagementPanel && (parentEngagementPanel.classList.contains('force-fullscreen') || parentEngagementPanel.classList.contains('is-shorts-style'))) continue;
                            var overlayTarget = findOverlayContainer(panel);
                            if (overlayTarget && isVisibleHost(overlayTarget)) {
                                if (overlayTarget.classList && (overlayTarget.classList.contains('force-fullscreen') || overlayTarget.classList.contains('is-shorts-style'))) continue;
                                var panelRect = overlayTarget.getBoundingClientRect();
                                var alreadyOffset = overlayTarget.dataset.browsonPanelOffset === '1';
                                if (panelRect.top < viewportBottomLimit - 2 || (alreadyOffset && Math.abs(panelRect.top - viewportBottomLimit) > 2)) {
                                    var overlayStyle = getComputedStyle(overlayTarget);
                                    var targetTop = viewportBottomLimit;
                                    if (overlayStyle.position === 'absolute' && overlayTarget.offsetParent &&
                                        overlayTarget.offsetParent !== document.body &&
                                        overlayTarget.offsetParent !== document.documentElement) {
                                        targetTop = Math.ceil(viewportBottomLimit - overlayTarget.offsetParent.getBoundingClientRect().top);
                                    }
                                    overlayTarget.dataset.browsonPanelOffset = '1';
                                    overlayTarget.style.setProperty('top', targetTop + 'px', 'important');
                                    overlayTarget.style.setProperty('bottom', '0px', 'important');
                                    overlayTarget.style.setProperty('height', 'auto', 'important');
                                    overlayTarget.style.setProperty('max-height', 'none', 'important');
                                    overlayTarget.style.setProperty('transform', 'none', 'important');
                                    overlayTarget.style.setProperty('z-index', '30', 'important');
                                    overlayTarget.style.setProperty('overflow-y', 'auto', 'important');
                                }
                            }
                        }
                    }

                    var lastFitKey = '';
                    function applyPlayerFit(forceSpacing) {
                        var docEl = document.documentElement;
                        if (!docEl) return;
                        var path = (location && location.pathname) ? location.pathname : '';
                        var isShortsPage = (document.body && document.body.classList.contains('page-shorts')) ||
                            path.indexOf('/shorts') === 0;
                        docEl.classList.toggle('browson-yt-shorts', !!isShortsPage);

                        var inFs = !!(document.fullscreenElement || document.webkitFullscreenElement ||
                            (document.body && document.body.hasAttribute('faux-fullscreen') && document.body.getAttribute('faux-fullscreen') !== 'false') ||
                            document.querySelector('[faux-fullscreen]:not([faux-fullscreen="false"])') ||
                            document.querySelector('.html5-video-player.ytp-fullscreen'));
                        docEl.classList.toggle('browson-yt-fs', inFs);
                        if (window.__browsonLastYtFs !== inFs) {
                            window.__browsonLastYtFs = inFs;
                            if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                                window.BrowsonFsBridge.onFullscreenChanged(!!inFs);
                            }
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
                            return;
                        }

                        var isWatchRoute = path.indexOf('/watch') === 0 ||
                            path.indexOf('/live/') === 0 ||
                            path.indexOf('/embed/') === 0;
                        var video = isWatchRoute
                            ? document.querySelector('#player video.video-stream, .html5-video-player video.video-stream, ytm-watch video, #movie_player video.video-stream')
                            : null;
                        var watchHost = isWatchRoute
                            ? document.querySelector('#player-container-id, .player-container.sticky-player, .player-container, ytm-watch, ytd-watch-flexy')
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
                        if (video) {
                            if (video.preload !== 'auto') {
                                try { video.preload = 'auto'; } catch (e) {}
                            }
                            if (!video.playsInline) {
                                try { video.playsInline = true; } catch (e) {}
                            }
                            if (!video.dataset.browsonBound) {
                                video.dataset.browsonBound = '1';
                                ['loadedmetadata', 'resize', 'playing', 'canplay'].forEach(function(evt) {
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
                        var header = document.querySelector('#header-bar, ytm-mobile-topbar-renderer header, ytm-mobile-topbar-renderer');
                        var headerVisible = header && getComputedStyle(header).display !== 'none' && getComputedStyle(header).visibility !== 'hidden';
                        var headerRect = headerVisible ? header.getBoundingClientRect() : null;
                        var headerH = headerVisible ? Math.round((headerRect && headerRect.height) || 48) : 0;
                        var activeHeaderBottom = (headerVisible && headerRect && headerRect.bottom > 2) ? Math.round(headerRect.bottom) : 0;
                        var maxWithHeader = Math.max(120, vh - headerH);
                        var fullWidthH = vw / aspect;
                        var resolvedPlayerH = Math.round(fullWidthH <= maxWithHeader ? fullWidthH : Math.min(fullWidthH, vh));
                        var edgeTall = !(fullWidthH <= maxWithHeader);
                        var fitKey = path + '|' + vw + 'x' + vh + '|' + headerH + '|' + resolvedPlayerH + '|' + (edgeTall ? 1 : 0);
                        var hasPlaylistOrPanel = !!(
                            (document.body && document.body.hasAttribute('engagement-panel-open')) ||
                            document.querySelector('ytm-playlist-panel-renderer, .playlist-panel, ytm-engagement-panel-section-list-renderer[visibility="ENGAGEMENT_PANEL_VISIBILITY_EXPANDED"], ytm-engagement-panel-section-list-renderer.engagement-panel-section-list-expanded')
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
                        var shelves = document.querySelectorAll('grid-shelf-view-model, ytm-reel-shelf-renderer, ytm-rich-shelf-renderer, ytd-reel-shelf-renderer, ytd-rich-shelf-renderer');
                        for (var i = 0; i < shelves.length; i++) {
                            var shelf = shelves[i];
                            var hasShorts = shelf.tagName === 'YTM-REEL-SHELF-RENDERER' ||
                                shelf.tagName === 'YTD-REEL-SHELF-RENDERER' ||
                                shelf.hasAttribute('is-shorts') ||
                                !!shelf.querySelector('ytm-shorts-lockup-view-model, .shortsLockupViewModelHost, a[href*="/shorts/"]');
                            if (!hasShorts) continue;
                            shelf.classList.add('browson-shorts-shelf');

                            var shortsItems = shelf.querySelectorAll('ytm-rich-item-renderer, ytd-rich-item-renderer, ytm-shorts-lockup-view-model, .shortsLockupViewModelHost, ytm-reel-item-renderer');
                            for (var j = 0; j < shortsItems.length; j++) {
                                shortsItems[j].classList.add('browson-shorts-card');
                            }

                            if (shelf.tagName === 'GRID-SHELF-VIEW-MODEL' && !shelf.querySelector('.ytGridLayoutContainer, .ytGridLayoutV2Container')) {
                                var directRows = shelf.querySelectorAll(':scope > .ytGridShelfViewModelGridShelfRow');
                                if (directRows.length > 0) {
                                    var track = shelf.querySelector(':scope > .browson-shorts-row-track');
                                    if (!track) {
                                        track = document.createElement('div');
                                        track.className = 'browson-shorts-row-track';
                                        shelf.insertBefore(track, directRows[0]);
                                    }
                                    for (var r = 0; r < directRows.length; r++) {
                                        track.appendChild(directRows[r]);
                                    }
                                }
                            }
                        }

                        var shortNodes = document.querySelectorAll('ytm-shorts-lockup-view-model, .shortsLockupViewModelHost, ytm-reel-item-renderer, a[href*="/shorts/"]');
                        for (var sIdx = 0; sIdx < shortNodes.length; sIdx++) {
                            var node = shortNodes[sIdx];
                            var rendererCard = node.closest ? node.closest('ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer, ytm-media-item, ytm-grid-video-renderer, ytm-playlist-video-renderer, ytm-playlist-panel-video-renderer, ytd-rich-item-renderer, ytd-video-renderer, ytd-grid-video-renderer, ytd-compact-video-renderer, .ytLockupViewModelHost, .YtmCompactMediaItemHost') : null;
                            var card = rendererCard;
                            if (!card) {
                                if (node.tagName === 'A') {
                                    if (node.closest && node.closest('ytm-comment-renderer, ytm-structured-description-content-renderer, ytm-expandable-video-description-body-renderer, ytm-pivot-bar-renderer, #header-bar, ytm-mobile-topbar-renderer')) {
                                        continue;
                                    }
                                    if (!node.querySelector('img, yt-thumbnail-view-model, .video-thumbnail-container-large, .video-thumbnail-container-compact, .shortsLockupViewModelHostThumbnailContainer')) {
                                        continue;
                                    }
                                }
                                card = node;
                            }
                            if (card && card.classList) {
                                card.classList.add('browson-shorts-card');
                                if (!card.closest || !card.closest('.browson-shorts-shelf')) {
                                    card.classList.add('browson-shorts-standalone');
                                } else {
                                    card.classList.remove('browson-shorts-standalone');
                                }
                            }
                        }
                    }

                    function syncAll(includeCards) {
                        applyPlayerFit(false);
                        if (includeCards !== false) {
                            applyShortsAndCards();
                        }
                    }
                    window.__browsonYtSync = function() { syncAll(true); };

                    syncAll(true);

                    if (!window.__browsonYtLayoutHooked) {
                        window.__browsonYtLayoutHooked = true;
                        ['resize', 'orientationchange', 'fullscreenchange', 'webkitfullscreenchange', 'yt-navigate-finish', 'yt-page-data-updated', 'popstate', 'hashchange'].forEach(function(evt) {
                            var fullSync = evt === 'yt-navigate-finish' || evt === 'yt-page-data-updated' || evt === 'popstate' || evt === 'hashchange';
                            var fn = function() {
                                syncAll(fullSync);
                                if (fullSync) applyPlayerFit(true);
                            };
                            window.addEventListener(evt, fn, { passive: true });
                            document.addEventListener(evt, fn, true);
                        });
                        if (window.ResizeObserver) {
                            var ro = new ResizeObserver(function() { applyPlayerFit(false); });
                            if (document.documentElement) ro.observe(document.documentElement);
                        }
                        if (window.MutationObserver) {
                            var timer = null;
                            var pendingCards = false;
                            var mo = new MutationObserver(function(mutations) {
                                var relevant = false;
                                for (var m = 0; m < mutations.length; m++) {
                                    var mut = mutations[m];
                                    var target = mut.target;
                                    if (target && target.closest &&
                                        target.closest('.ytp-chrome-bottom, .ytp-progress-bar, .ytp-time-display, yt-live-chat-app')) {
                                        continue;
                                    }
                                    relevant = true;
                                    if (mut.type === 'childList' && mut.addedNodes && mut.addedNodes.length > 0) {
                                        pendingCards = true;
                                    }
                                }
                                if (!relevant || timer) return;
                                timer = setTimeout(function() {
                                    var runCards = pendingCards;
                                    pendingCards = false;
                                    timer = null;
                                    syncAll(runCards);
                                }, 220);
                            });
                            mo.observe(document.documentElement || document.body, {
                                childList: true,
                                subtree: true,
                                attributes: true,
                                attributeFilter: ['faux-fullscreen', 'fullscreen', 'hidden', 'visibility', 'engagement-panel-open']
                            });
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildFullscreenObserverJs(): String = """
        (function() {
            try {
                function notifyFs() {
                    var inFs = !!(document.fullscreenElement ||
                        document.webkitFullscreenElement ||
                        (document.body && document.body.hasAttribute('faux-fullscreen') && document.body.getAttribute('faux-fullscreen') !== 'false') ||
                        document.querySelector('[faux-fullscreen]:not([faux-fullscreen="false"])'));
                    if (window.__browsonLastDomFs !== inFs) {
                        window.__browsonLastDomFs = inFs;
                        if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                            window.BrowsonFsBridge.onFullscreenChanged(!!inFs);
                        }
                    }
                }
                if (!window.__browsonFsObserverAttached) {
                    window.__browsonFsObserverAttached = true;
                    document.addEventListener('fullscreenchange', notifyFs, true);
                    document.addEventListener('webkitfullscreenchange', notifyFs, true);
                    window.addEventListener('fullscreenchange', notifyFs, true);
                    window.addEventListener('webkitfullscreenchange', notifyFs, true);
                }
                notifyFs();
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildExitFullscreenJs(): String = """
        (function() {
            try {
                if (document.fullscreenElement && document.exitFullscreen) {
                    document.exitFullscreen().catch(function() {});
                } else if (document.webkitFullscreenElement && document.webkitExitFullscreen) {
                    document.webkitExitFullscreen();
                }
                var fauxEls = document.querySelectorAll('[faux-fullscreen="true"]');
                if (fauxEls.length > 0) {
                    var exitBtn = document.querySelector(
                        'button.fullscreen-icon[aria-pressed="true"], button[aria-label*="Exit full screen" i], button[title*="Exit full screen" i]'
                    );
                    if (exitBtn) {
                        exitBtn.click();
                    }
                    for (var i = 0; i < fauxEls.length; i++) {
                        fauxEls[i].removeAttribute('faux-fullscreen');
                    }
                }
                if (document.documentElement) {
                    document.documentElement.classList.remove('browson-yt-fs');
                }
                window.__browsonLastYtFs = false;
                window.__browsonLastDomFs = false;
                if (window.BrowsonFsBridge && typeof window.BrowsonFsBridge.onFullscreenChanged === 'function') {
                    window.BrowsonFsBridge.onFullscreenChanged(false);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    fun buildWebZoomJs(zoomPercent: Int, forceEnablePinchZoom: Boolean = true): String {
        val clampedZoom = zoomPercent.coerceIn(70, 150)
        val zoomValue = if (clampedZoom == 100) "" else "$clampedZoom%"
        val allowPinch = if (forceEnablePinchZoom) "true" else "false"
        val isCustomZoom = if (clampedZoom != 100) "true" else "false"
        return """
            (function() {
                try {
                    var docEl = document.documentElement;
                    if (docEl) {
                        if ($isCustomZoom) {
                            docEl.dataset.browsonZoom = '1';
                            docEl.style.zoom = '$zoomValue';
                        } else if (docEl.dataset.browsonZoom === '1') {
                            delete docEl.dataset.browsonZoom;
                            docEl.style.zoom = '';
                        }
                    }
                    if ($allowPinch) {
                        var meta = document.querySelector('meta[name="viewport"]');
                        if (meta) {
                            var content = meta.getAttribute('content') || '';
                            var blocksZoom = /user-scalable\s*=\s*(no|0)/i.test(content) ||
                                /maximum-scale\s*=\s*1(\.0+)?(\s|,|$)/i.test(content);
                            if ($isCustomZoom || blocksZoom) {
                                var parts = content.split(',').map(function(p) { return p.trim(); }).filter(function(p) {
                                    return p && !/^user-scalable\s*=/i.test(p) && !/^maximum-scale\s*=/i.test(p);
                                });
                                parts.push('user-scalable=yes');
                                parts.push('maximum-scale=5.0');
                                meta.setAttribute('content', parts.join(', '));
                            }
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun buildHitTestDetailsJs(cssX: Float, cssY: Float): String = """
        (function() {
            try {
                var x = Math.max(0, Math.min(window.innerWidth - 1, ${cssX.toInt()}));
                var y = Math.max(0, Math.min(window.innerHeight - 1, ${cssY.toInt()}));
                var el = document.elementFromPoint(x, y);
                if (!el) return '';
                var linkEl = el.closest ? el.closest('a[href]') : null;
                var linkUrl = linkEl && linkEl.href ? linkEl.href : '';
                var linkText = linkEl ? ((linkEl.innerText || linkEl.getAttribute('aria-label') || linkEl.title || '').trim()) : '';

                var imgEl = el.tagName === 'IMG' ? el : (el.closest ? el.closest('img') : null);
                var videoEl = el.tagName === 'VIDEO' ? el : (el.closest ? el.closest('video') : null);
                if (!videoEl && el.parentElement) {
                    videoEl = el.parentElement.querySelector('video');
                }
                var audioEl = el.tagName === 'AUDIO' ? el : (el.closest ? el.closest('audio') : null);

                var mediaUrl = '';
                var mediaKind = 'NONE';
                var altText = '';

                if (videoEl) {
                    mediaUrl = videoEl.currentSrc || videoEl.src || '';
                    if (!mediaUrl) {
                        var srcEl = videoEl.querySelector('source[src]');
                        if (srcEl) mediaUrl = srcEl.src || srcEl.getAttribute('src') || '';
                    }
                    mediaKind = mediaUrl ? 'VIDEO' : 'NONE';
                    altText = videoEl.getAttribute('aria-label') || videoEl.getAttribute('title') || '';
                } else if (imgEl) {
                    mediaUrl = imgEl.currentSrc || imgEl.src || imgEl.getAttribute('data-src') || '';
                    mediaKind = mediaUrl ? 'IMAGE' : 'NONE';
                    altText = imgEl.alt || imgEl.getAttribute('aria-label') || imgEl.title || '';
                } else if (audioEl) {
                    mediaUrl = audioEl.currentSrc || audioEl.src || '';
                    mediaKind = mediaUrl ? 'AUDIO' : 'NONE';
                }

                return JSON.stringify({
                    linkUrl: linkUrl,
                    mediaUrl: mediaUrl,
                    mediaKind: mediaKind,
                    linkText: (linkText || altText || '').slice(0, 140)
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    fun mergeLongPressTarget(
        hitType: Int,
        hitExtra: String?,
        jsJson: String?,
        pageUrl: String
    ): WebLongPressTarget? {
        val cleanExtra = hitExtra?.trim()?.takeIf { it.isNotBlank() }
        val decoded = decodeJsStringResult(jsJson)
        var jsLinkUrl: String? = null
        var jsMediaUrl: String? = null
        var jsMediaKind = WebMediaKind.NONE
        var jsLinkText: String? = null

        if (decoded.isNotBlank() && decoded.startsWith("{")) {
            runCatching {
                val obj = JSONObject(decoded)
                jsLinkUrl = obj.optString("linkUrl").trim().takeIf { it.isNotBlank() }
                jsMediaUrl = obj.optString("mediaUrl").trim().takeIf { it.isNotBlank() }
                jsMediaKind = runCatching {
                    WebMediaKind.valueOf(obj.optString("mediaKind", "NONE").uppercase())
                }.getOrDefault(WebMediaKind.NONE)
                jsLinkText = obj.optString("linkText").trim().takeIf { it.isNotBlank() }
            }
        }

        val hitLinkUrl = when (hitType) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> cleanExtra
            else -> null
        }
        val hitImageUrl = when (hitType) {
            WebView.HitTestResult.IMAGE_TYPE,
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> cleanExtra
            else -> null
        }

        val resolvedLinkUrl = (jsLinkUrl ?: hitLinkUrl)?.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true)
        }
        val resolvedMediaUrl = (jsMediaUrl ?: hitImageUrl)?.takeIf {
            it.startsWith("http://", ignoreCase = true) ||
                it.startsWith("https://", ignoreCase = true) ||
                it.startsWith("data:", ignoreCase = true) ||
                it.startsWith("blob:", ignoreCase = true)
        }
        val resolvedKind = when {
            resolvedMediaUrl == null -> WebMediaKind.NONE
            jsMediaKind != WebMediaKind.NONE -> jsMediaKind
            hitImageUrl != null -> WebMediaKind.IMAGE
            else -> WebMediaKind.NONE
        }

        if (resolvedLinkUrl == null && resolvedMediaUrl == null) return null
        return WebLongPressTarget(
            linkUrl = resolvedLinkUrl,
            mediaUrl = resolvedMediaUrl,
            mediaKind = resolvedKind,
            linkText = jsLinkText,
            pageUrl = pageUrl
        )
    }

    fun supportsNativeForceDark(): Boolean = runCatching {
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) ||
            WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)
    }.getOrDefault(false)

    fun buildForceDarkFallbackJs(enabled: Boolean): String {
        if (!enabled) {
            return """
                (function() {
                    try {
                        var s = document.getElementById('browson-force-dark-style');
                        if (s) s.remove();
                        if (document.documentElement) document.documentElement.style.filter = '';
                    } catch (e) {}
                })();
            """.trimIndent()
        }
        return """
            (function() {
                try {
                    var host = (location && location.hostname ? location.hostname : '').toLowerCase();
                    if (host === 'browserbench.org' || host.endsWith('.browserbench.org') ||
                        host === 'gpuscore.com' || host.endsWith('.gpuscore.com')) {
                        var existing = document.getElementById('browson-force-dark-style');
                        if (existing) existing.remove();
                        if (document.documentElement) document.documentElement.style.filter = '';
                        return;
                    }
                    var targetBgEl = document.body || document.documentElement;
                    var bodyBg = targetBgEl ? (window.getComputedStyle(targetBgEl).backgroundColor || '') : '';
                    if (!bodyBg || bodyBg === 'transparent' || /rgba\(\s*0\s*,\s*0\s*,\s*0\s*,\s*0\s*\)/i.test(bodyBg)) {
                        bodyBg = document.documentElement ? (window.getComputedStyle(document.documentElement).backgroundColor || '') : '';
                    }
                    var m = bodyBg.match(/rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?/);
                    var alreadyDark = false;
                    if (m) {
                        var alpha = m[4] !== undefined ? Number(m[4]) : 1;
                        var lum = (0.2126 * Number(m[1]) + 0.7152 * Number(m[2]) + 0.0722 * Number(m[3])) / 255;
                        alreadyDark = alpha > 0.15 && lum < 0.35;
                    }
                    var scheme = document.documentElement && window.getComputedStyle(document.documentElement).colorScheme;
                    if (alreadyDark || (scheme && scheme.indexOf('dark') !== -1 && alreadyDark)) {
                        var s0 = document.getElementById('browson-force-dark-style');
                        if (s0) s0.remove();
                        if (document.documentElement) document.documentElement.style.filter = '';
                        return;
                    }
                    var st = document.getElementById('browson-force-dark-style');
                    if (!st) {
                        st = document.createElement('style');
                        st.id = 'browson-force-dark-style';
                        (document.head || document.documentElement).appendChild(st);
                    }
                    st.textContent = 'html { filter: invert(0.92) hue-rotate(180deg) !important; background: #121212 !important; } ' +
                        'img, video, picture, canvas, iframe, svg image, [style*="background-image"] { filter: invert(1) hue-rotate(180deg) !important; }';
                } catch (e) {}
            })();
        """.trimIndent()
    }
}

