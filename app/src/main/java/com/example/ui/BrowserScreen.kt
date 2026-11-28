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
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.dns.CustomDnsServer
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.components.SearchSuggestionsDropdown
import com.example.ui.components.WebContextMenuSheet
import com.example.ui.components.WebLongPressTarget
import com.example.ui.components.extractDomain
import com.example.ui.theme.LocalAppTheme
import com.example.webview.BrowserTabInstanceRegistry
import com.example.webview.LocalBrowserInstanceRegistry
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewHolder
import com.example.webview.WebViewOptimizationProfile
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.delay
import org.json.JSONObject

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
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun BrowserScreen(
    url: String,
    navigationTriggerId: Long = 0L,
    webCommand: Pair<Long, String>? = null,
    onWebCommandHandled: () -> Unit = {},
    defaultSearchEngine: String = "Google",
    desktopMode: Boolean = false,
    javaScriptEnabled: Boolean = true,
    blockThirdPartyCookies: Boolean = true,
    adBlockEnabled: Boolean = true,
    dnsProvider: DnsProvider = DnsProvider.ADGUARD,
    customDnsServers: List<CustomDnsServer> = emptyList(),
    activeCustomDns: CustomDnsServer? = null,
    safeBrowsingEnabled: Boolean = true,
    httpsOnlyMode: Boolean = false,
    isIncognitoMode: Boolean = false,
    forceDarkWeb: Boolean = false,
    readerModeActive: Boolean = false,
    textZoomPercent: Int = 100,
    isFullscreen: Boolean = false,
    findInPageRequested: Boolean = false,
    onFindInPageHandled: () -> Unit = {},
    clearCacheTrigger: Int = 0,
    hideBarsOnScroll: Boolean = true,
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
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToBookmarks: (String, String) -> Unit = { _, _ -> },
    onAddToSpeedDial: (String, String) -> Unit = { _, _ -> },
    activeTabId: String = "",
    capturePreviewSignal: Boolean = false,
    onTabPreviewCaptured: (String, Bitmap) -> Unit = { _, _ -> },
    searchSuggestionsEnabled: Boolean = true,
    searchSuggestions: List<String> = emptyList(),
    onSuggestionQueryChange: (String) -> Unit = {},
    onClearSuggestions: () -> Unit = {},
    onOpenPrivacyDashboard: () -> Unit = {},
    tabNavToken: Long = navigationTriggerId,
    webViewProfile: WebViewOptimizationProfile = WebViewOptimizationProfile.BALANCED,
    onWebViewProfileChange: (WebViewOptimizationProfile) -> Unit = {},
    onTabNavigationUpdate: ((tabId: String, url: String, title: String?, canGoBack: Boolean, canGoForward: Boolean, recordHistory: Boolean) -> Unit)? = null,
    onOpenUrlInNewTab: (url: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onToggleDesktopMode: () -> Unit = {},
    onToggleReaderMode: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()

    val tabKey = activeTabId.ifBlank { "default-tab" }
    val providedRegistry = LocalBrowserInstanceRegistry.current
    val fallbackRegistry = remember(providedRegistry == null) {
        if (providedRegistry == null) BrowserTabInstanceRegistry() else null
    }
    val registry = providedRegistry ?: fallbackRegistry!!
    DisposableEffect(fallbackRegistry) {
        onDispose {
            fallbackRegistry?.destroyAll(context)
        }
    }

    val webViewBgArgb = if (appTheme.isDark || appTheme.isAmoled || forceDarkWeb) {
        appTheme.background.toArgb()
    } else {
        android.graphics.Color.WHITE
    }

    val effectiveHttpsOnly = httpsOnlyMode || webViewProfile == WebViewOptimizationProfile.STRICT_PRIVACY
    val runtimeConfig = WebViewRuntimeConfig(
        isDesktopSite = desktopMode,
        isDarkWeb = forceDarkWeb,
        textZoomPercent = textZoomPercent,
        javaScriptEnabled = javaScriptEnabled,
        acceptCookies = true,
        blockThirdPartyCookies = blockThirdPartyCookies,
        safeBrowsingEnabled = safeBrowsingEnabled,
        isIncognito = isIncognitoMode,
        httpsOnlyMode = effectiveHttpsOnly,
        allowFileAccess = false,
        optimizationProfile = webViewProfile
    )
    val shouldBlockPopups = adBlockEnabled || blockerState.popupBlockerEnabled

    val latestAdBlock by rememberUpdatedState(adBlockEnabled)
    val latestPopupBlock by rememberUpdatedState(shouldBlockPopups)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestCustomDns by rememberUpdatedState(activeCustomDns)
    val latestHttpsOnly by rememberUpdatedState(effectiveHttpsOnly)
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestReaderMode by rememberUpdatedState(readerModeActive)
    val latestHideBarsOnScroll by rememberUpdatedState(hideBarsOnScroll)
    val latestBarsVisible by rememberUpdatedState(areBarsVisible)
    val latestWebViewBgArgb by rememberUpdatedState(webViewBgArgb)
    val latestTabKey by rememberUpdatedState(tabKey)
    val latestActiveTabId by rememberUpdatedState(activeTabId)
    val latestOnTabPreviewCaptured by rememberUpdatedState(onTabPreviewCaptured)
    val latestOnTabNavigationUpdate by rememberUpdatedState(onTabNavigationUpdate)
    val latestOnNavigationUpdate by rememberUpdatedState(onNavigationUpdate)
    val latestOnAdBlocked by rememberUpdatedState(onAdBlocked)
    val latestOnDnsBlocked by rememberUpdatedState(onDnsBlocked)
    val latestOnHostResolved by rememberUpdatedState(onHostResolved)
    val latestOnBarsVisibilityChange by rememberUpdatedState(onBarsVisibilityChange)
    val latestOnDownloadStarted by rememberUpdatedState(onDownloadStarted)

    var showMenu by remember { mutableStateOf(false) }
    var showProtectionDialog by remember { mutableStateOf(false) }
    var showFindInPage by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var isEditingUrl by remember { mutableStateOf(false) }
    var editedUrlText by remember { mutableStateOf(url) }
    var longPressTarget by remember { mutableStateOf<WebLongPressTarget?>(null) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val addressFocusRequester = remember { FocusRequester() }
    var lastTouchX by remember { mutableFloatStateOf(-1f) }
    var lastTouchY by remember { mutableFloatStateOf(-1f) }

    val latestIsEditingUrl by rememberUpdatedState(isEditingUrl)
    val latestShowFindInPage by rememberUpdatedState(showFindInPage)

    fun captureHolderPreview(holder: TabWebViewHolder) {
        val targetId = holder.tabId.takeIf { it != "default-tab" } ?: latestActiveTabId
        if (targetId.isBlank() || holder.pageError != null || !holder.hasPageCommitted) return
        SystemWebViewEngine.captureTabPreviewBitmap(
            webView = holder.webView,
            maxWidthPx = 360,
            jpegQuality = 65,
            backgroundColor = latestWebViewBgArgb
        )?.let { preview ->
            latestOnTabPreviewCaptured(targetId, preview)
        }
    }

    fun enqueueDownload(dlUrl: String, userAgent: String?, contentDisposition: String?, mimetype: String?) {
        val cleanUrl = dlUrl.trim()
        if (cleanUrl.isBlank()) return
        val fileName = URLUtil.guessFileName(cleanUrl, contentDisposition, mimetype)
        val ext = fileName.substringAfterLast('.', "bin").lowercase()
        if (cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
            runCatching {
                val req = DownloadManager.Request(Uri.parse(cleanUrl)).apply {
                    if (!mimetype.isNullOrBlank()) setMimeType(mimetype)
                    if (!userAgent.isNullOrBlank()) addRequestHeader("User-Agent", userAgent)
                    setTitle(fileName)
                    setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    } else {
                        setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                }
                (context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager)?.enqueue(req)
            }
        }
        latestOnDownloadStarted(fileName, cleanUrl, 0L, ext)
        Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
    }

    fun navigateWebViewSafely(targetUrl: String, holder: TabWebViewHolder) {
        val securityDecision = ContentBlockerEngine.shouldBlockMainFrameSecurity(targetUrl)
        if (securityDecision != null) {
            holder.blockedSecurityTarget = targetUrl to securityDecision
            holder.pageError = null
            holder.progress = 0f
            holder.isLoading = false
            holder.hasPageCommitted = true
            holder.currentDisplayUrl = targetUrl
            latestOnAdBlocked()
        } else {
            holder.blockedSecurityTarget = null
            holder.pageError = null
            holder.progress = 0f
            holder.isLoading = true
            holder.hasPageCommitted = false
            holder.lastCommittedUrlHolder.set(null)
            holder.currentDisplayUrl = targetUrl
            holder.pageUrlHolder.set(targetUrl)
            latestOnBarsVisibilityChange(true)
            holder.webView.loadUrl(targetUrl)
        }
    }

    fun notifyTabNavigation(
        holderTabId: String,
        navUrl: String,
        navTitle: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        recordHistory: Boolean
    ) {
        val tabCallback = latestOnTabNavigationUpdate
        if (tabCallback != null) {
            tabCallback(holderTabId, navUrl, navTitle, canGoBack, canGoForward, recordHistory)
        } else if (holderTabId == latestTabKey) {
            latestOnNavigationUpdate(navUrl, navTitle, canGoBack, canGoForward, recordHistory)
        }
    }

    fun getOrCreateTabHolder(targetTabId: String, incognito: Boolean, initialUrl: String): TabWebViewHolder {
        return registry.getOrCreate(targetTabId, incognito) {
            val webView = WebView(context)
            val holder = TabWebViewHolder(
                tabId = targetTabId,
                isIncognito = incognito,
                webView = webView,
                initialUrl = initialUrl
            )
            holder.pageHostHolder.set(runCatching { Uri.parse(initialUrl).host }.getOrNull())
            holder.pageUrlHolder.set(initialUrl)

            webView.apply {
                setBackgroundColor(latestWebViewBgArgb)
                SystemWebViewEngine.applySettings(this, runtimeConfig)
                settings.setSupportMultipleWindows(false)
                settings.javaScriptCanOpenWindowsAutomatically = !latestPopupBlock
                holder.lastAppliedConfig = runtimeConfig to latestPopupBlock
                holder.lastAppliedBgArgb = latestWebViewBgArgb
                holder.lastDesktopMode = desktopMode

                var accumulatedScrollDy = 0
                setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                    if (!latestHideBarsOnScroll || latestIsEditingUrl || latestShowFindInPage) {
                        accumulatedScrollDy = 0
                        return@setOnScrollChangeListener
                    }
                    val dy = scrollY - oldScrollY
                    if (scrollY <= 12) {
                        accumulatedScrollDy = 0
                        if (!latestBarsVisible) latestOnBarsVisibilityChange(true)
                        return@setOnScrollChangeListener
                    }
                    if ((dy > 0 && accumulatedScrollDy < 0) || (dy < 0 && accumulatedScrollDy > 0)) {
                        accumulatedScrollDy = 0
                    }
                    accumulatedScrollDy += dy
                    if (accumulatedScrollDy > 36 && scrollY > 48) {
                        accumulatedScrollDy = 0
                        if (latestBarsVisible) latestOnBarsVisibilityChange(false)
                    } else if (accumulatedScrollDy < -28) {
                        accumulatedScrollDy = 0
                        if (!latestBarsVisible) latestOnBarsVisibilityChange(true)
                    }
                }

                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN || event.actionMasked == MotionEvent.ACTION_MOVE) {
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                    false
                }

                setOnLongClickListener {
                    val hit = hitTestResult
                    if (hit.type == WebView.HitTestResult.EDIT_TEXT_TYPE) {
                        return@setOnLongClickListener false
                    }
                    val extra = hit.extra?.trim().takeIf { !it.isNullOrBlank() }
                    var linkUrl: String? = null
                    var imageUrl: String? = null
                    when (hit.type) {
                        WebView.HitTestResult.SRC_ANCHOR_TYPE -> linkUrl = extra
                        WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> imageUrl = extra
                        WebView.HitTestResult.IMAGE_TYPE -> imageUrl = extra
                        WebView.HitTestResult.EMAIL_TYPE -> linkUrl = extra?.let { if (it.startsWith("mailto:")) it else "mailto:$it" }
                        WebView.HitTestResult.PHONE_TYPE -> linkUrl = extra?.let { if (it.startsWith("tel:")) it else "tel:$it" }
                        WebView.HitTestResult.GEO_TYPE -> linkUrl = extra?.let { "geo:0,0?q=${Uri.encode(it)}" }
                    }
                    val pageUrlNow = holder.currentDisplayUrl.ifBlank { url }
                    val pageTitleNow = holder.pageTitle.ifBlank { pageUrlNow }
                    val initialTarget = WebLongPressTarget(
                        pageUrl = pageUrlNow,
                        pageTitle = pageTitleNow,
                        linkUrl = linkUrl,
                        imageUrl = imageUrl,
                        hitType = hit.type
                    )
                    longPressTarget = initialTarget

                    // Enrich link/image/selected text asynchronously when real WebView JS engine is running
                    val density = resources.displayMetrics.density.coerceAtLeast(1f)
                    val cssX = (lastTouchX / density).toInt().coerceAtLeast(0)
                    val cssY = (lastTouchY / density).toInt().coerceAtLeast(0)
                    val inspectJs = """
                        (function() {
                            try {
                                var sel = window.getSelection ? String(window.getSelection()).trim() : '';
                                var el = document.elementFromPoint($cssX, $cssY);
                                var a = el ? (el.closest ? el.closest('a') : null) : null;
                                var img = el ? (el.tagName === 'IMG' ? el : (el.closest ? el.closest('img') : null)) : null;
                                return JSON.stringify({
                                    sel: sel,
                                    href: a && a.href ? a.href : '',
                                    src: img && img.src ? img.src : ''
                                });
                            } catch (e) { return ''; }
                        })();
                    """.trimIndent()
                    evaluateJavascript(inspectJs) { raw ->
                        val decoded = SystemWebViewEngine.decodeJsStringResult(raw)
                        if (decoded.isNotBlank() && longPressTarget != null) {
                            runCatching {
                                val obj = JSONObject(decoded)
                                val jsSel = obj.optString("sel").trim().takeIf { it.isNotBlank() }
                                val jsHref = obj.optString("href").trim().takeIf { it.isNotBlank() }
                                val jsSrc = obj.optString("src").trim().takeIf { it.isNotBlank() }
                                longPressTarget?.let { current ->
                                    longPressTarget = current.copy(
                                        linkUrl = current.linkUrl ?: jsHref,
                                        imageUrl = current.imageUrl ?: jsSrc,
                                        selectedText = jsSel ?: current.selectedText
                                    )
                                }
                            }
                        }
                    }
                    true
                }

                setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                    val fileName = URLUtil.guessFileName(dlUrl, contentDisposition, mimetype)
                    val ext = fileName.substringAfterLast('.', "bin").lowercase()
                    if (dlUrl.startsWith("http://") || dlUrl.startsWith("https://")) {
                        runCatching {
                            val req = DownloadManager.Request(Uri.parse(dlUrl)).apply {
                                setMimeType(mimetype)
                                addRequestHeader("User-Agent", userAgent)
                                setTitle(fileName)
                                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                                } else {
                                    setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                                }
                            }
                            (context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager)?.enqueue(req)
                        }
                    }
                    latestOnDownloadStarted(fileName, dlUrl, contentLength.coerceAtLeast(0L), ext)
                    Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        val reqUri = request?.url ?: return false
                        val reqUrl = reqUri.toString()
                        val scheme = reqUri.scheme?.lowercase().orEmpty()
                        val host = reqUri.host?.lowercase()

                        if (scheme == "http" || scheme == "https") {
                            val currentPageUrl = holder.pageUrlHolder.get().orEmpty()
                            ContentBlockerEngine.shouldBlockNavigation(reqUrl, currentPageUrl)?.let { decision ->
                                latestOnAdBlocked()
                                if (decision.category == BlockerCategory.MALWARE) {
                                    view?.post {
                                        holder.blockedSecurityTarget = reqUrl to decision
                                        holder.isLoading = false
                                        holder.hasPageCommitted = true
                                    }
                                }
                                return true
                            }
                            if (latestAdBlock && WebViewAdBlocker.isBlockedRequest(reqUrl, host, holder.pageHostHolder.get())) {
                                ContentBlockerEngine.recordFallbackAdBlocked(
                                    host = host.orEmpty(),
                                    pageHost = holder.pageHostHolder.get().orEmpty(),
                                    rule = "WebViewAdBlocker"
                                )
                                latestOnAdBlocked()
                                return true
                            }
                            if (latestHttpsOnly && scheme == "http") {
                                view?.loadUrl(reqUrl.replaceFirst("http://", "https://"))
                                return true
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
                                if (intent.resolveActivity(context.packageManager) != null) {
                                    context.startActivity(intent)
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
                            if (intent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(intent)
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
                        val pageHost = holder.pageHostHolder.get()
                        val pageUrl = holder.pageUrlHolder.get().orEmpty()

                        if (request.isForMainFrame) {
                            ContentBlockerEngine.shouldBlockMainFrameSecurity(reqUrl)?.let { decision ->
                                latestOnAdBlocked()
                                view?.post {
                                    holder.blockedSecurityTarget = reqUrl to decision
                                    holder.isLoading = false
                                    holder.hasPageCommitted = true
                                }
                                return ContentBlockerEngine.buildSecurityBlockedHtmlResponse(decision)
                            }
                        }

                        ContentBlockerEngine.shouldInterceptWebResource(request, pageUrl)?.let { blocked ->
                            latestOnAdBlocked()
                            return blocked
                        }

                        if (latestAdBlock && WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHost)) {
                            ContentBlockerEngine.recordFallbackAdBlocked(
                                host = host.orEmpty(),
                                pageHost = pageHost.orEmpty(),
                                rule = "WebViewAdBlocker"
                            )
                            latestOnAdBlocked()
                            return WebViewAdBlocker.blockedResponse(reqUrl)
                        }

                        val provider = latestDnsProvider
                        val customDns = latestCustomDns
                        val usesCustomOrDohDns = provider != DnsProvider.SYSTEM || customDns != null
                        if (!host.isNullOrBlank()) {
                            if (!usesCustomOrDohDns) {
                                if (request.isForMainFrame) {
                                    WebViewDnsResolver.prefetchHostAsync(host, provider, customDns) { dnsResult ->
                                        holder.lastReportedHost.set(host)
                                        latestOnHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                    }
                                }
                            } else if (request.isForMainFrame) {
                                val dnsResult = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                    ?: WebViewDnsResolver.resolveHost(host, provider, customDns)
                                holder.lastReportedHost.set(host)
                                latestOnHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                if (dnsResult.isBlocked) {
                                    val providerLabel = customDns?.name ?: provider.label
                                    ContentBlockerEngine.recordDnsBlockedEvent(
                                        host = host,
                                        pageHost = pageHost.orEmpty(),
                                        providerLabel = providerLabel
                                    )
                                    latestOnDnsBlocked()
                                    return ContentBlockerEngine.buildDnsBlockedHtmlResponse(host, providerLabel)
                                }
                            } else {
                                val cached = WebViewDnsResolver.getCachedResult(host, provider, customDns)
                                if (cached != null) {
                                    if (holder.lastReportedHost.get() == null) {
                                        holder.lastReportedHost.set(host)
                                        latestOnHostResolved(host, cached.ips.firstOrNull(), cached.latencyMs)
                                    }
                                    if (cached.isBlocked) {
                                        ContentBlockerEngine.recordDnsBlockedEvent(
                                            host = host,
                                            pageHost = pageHost.orEmpty(),
                                            providerLabel = customDns?.name ?: provider.label
                                        )
                                        latestOnDnsBlocked()
                                        return WebViewAdBlocker.blockedResponse(reqUrl)
                                    }
                                } else {
                                    WebViewDnsResolver.prefetchHostAsync(host, provider, customDns)
                                }
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }

                    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                        holder.isLoading = true
                        holder.pageError = null
                        if (url != null && url != holder.lastCommittedUrlHolder.get()) {
                            holder.hasPageCommitted = false
                            holder.progress = 0f
                            if (holder.tabId == latestTabKey) {
                                latestOnBarsVisibilityChange(true)
                            }
                        }
                        url?.let {
                            holder.pageUrlHolder.set(it)
                            holder.pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                            holder.currentDisplayUrl = it
                            notifyTabNavigation(
                                holderTabId = holder.tabId,
                                navUrl = it,
                                navTitle = view?.title,
                                canGoBack = view?.canGoBack() == true,
                                canGoForward = view?.canGoForward() == true,
                                recordHistory = false
                            )
                        }
                    }

                    override fun onPageCommitVisible(view: WebView?, url: String?) {
                        super.onPageCommitVisible(view, url)
                        url?.let { holder.lastCommittedUrlHolder.set(it) }
                        holder.hasPageCommitted = true
                        view?.postDelayed({
                            captureHolderPreview(holder)
                        }, 240L)
                    }

                    override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                        url?.let {
                            val prevUrl = holder.lastCommittedUrlHolder.getAndSet(it)
                            holder.pageUrlHolder.set(it)
                            holder.pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                            holder.currentDisplayUrl = it
                            val isSpaNavigation = !isReload &&
                                prevUrl != null &&
                                !prevUrl.equals(it, ignoreCase = true) &&
                                (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true))
                            notifyTabNavigation(
                                holderTabId = holder.tabId,
                                navUrl = it,
                                navTitle = view?.title,
                                canGoBack = view?.canGoBack() == true,
                                canGoForward = view?.canGoForward() == true,
                                recordHistory = isSpaNavigation
                            )
                        }
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        holder.isLoading = false
                        holder.hasPageCommitted = true
                        url?.let {
                            holder.lastCommittedUrlHolder.set(it)
                            holder.pageUrlHolder.set(it)
                            holder.pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                            holder.currentDisplayUrl = it
                            notifyTabNavigation(
                                holderTabId = holder.tabId,
                                navUrl = it,
                                navTitle = view?.title,
                                canGoBack = view?.canGoBack() == true,
                                canGoForward = view?.canGoForward() == true,
                                recordHistory = true
                            )
                        }
                        view?.title?.let { holder.pageTitle = it }
                        if (latestAdBlock) {
                            view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                        }
                        if (latestForceDark) {
                            view?.evaluateJavascript("document.documentElement.style.filter='invert(0.92) hue-rotate(180deg)';", null)
                        }
                        if (latestReaderMode) {
                            view?.evaluateJavascript(READER_MODE_JS, null)
                        }
                        captureHolderPreview(holder)
                        view?.postDelayed({
                            captureHolderPreview(holder)
                        }, 320L)
                    }

                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                        if (request?.isForMainFrame == true) {
                            holder.isLoading = false
                            holder.hasPageCommitted = true
                            holder.pageError = error?.description?.toString() ?: "Unable to load page"
                        }
                    }

                    override fun onReceivedSslError(view: WebView?, handler: SslErrorHandler?, error: SslError?) {
                        handler?.cancel()
                        holder.isLoading = false
                        holder.hasPageCommitted = true
                        holder.pageError = "Secure connection failed (SSL certificate error)"
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                        holder.progress = newProgress / 100f
                        if (newProgress >= 35) {
                            holder.hasPageCommitted = true
                        }
                        if (newProgress == 100) {
                            holder.isLoading = false
                            holder.hasPageCommitted = true
                        }
                    }

                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: return
                        holder.pageTitle = cleanTitle
                        val currentUrl = holder.pageUrlHolder.get() ?: holder.currentDisplayUrl
                        if (holder.hasPageCommitted &&
                            (currentUrl.startsWith("http://", ignoreCase = true) || currentUrl.startsWith("https://", ignoreCase = true))
                        ) {
                            notifyTabNavigation(
                                holderTabId = holder.tabId,
                                navUrl = currentUrl,
                                navTitle = cleanTitle,
                                canGoBack = view?.canGoBack() == true,
                                canGoForward = view?.canGoForward() == true,
                                recordHistory = true
                            )
                        }
                    }

                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                        customFullscreenView = view
                        customViewCallback = callback
                    }

                    override fun onHideCustomView() {
                        customFullscreenView = null
                        customViewCallback = null
                    }
                }
            }
            holder
        }
    }

    val activeHolder = remember(tabKey, isIncognitoMode, registry) {
        getOrCreateTabHolder(tabKey, isIncognitoMode, url)
    }

    LaunchedEffect(tabKey, registry) {
        registry.setActiveTab(tabKey)
        isEditingUrl = false
        showFindInPage = false
        longPressTarget = null
    }

    var morphedToClassic by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        morphedToClassic = true
    }

    LaunchedEffect(hideBarsOnScroll) {
        if (!hideBarsOnScroll) {
            onBarsVisibilityChange(true)
        }
    }

    LaunchedEffect(capturePreviewSignal, tabKey, activeHolder) {
        if (capturePreviewSignal) {
            captureHolderPreview(activeHolder)
        }
    }

    DisposableEffect(tabKey, activeHolder) {
        onDispose {
            captureHolderPreview(activeHolder)
        }
    }

    LaunchedEffect(tabKey, tabNavToken, url, activeHolder) {
        val target = if (effectiveHttpsOnly && url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring(7)
        } else {
            url
        }
        if (target.isNotBlank() &&
            (activeHolder.lastNavToken != tabNavToken || activeHolder.lastDispatchedUrl.isBlank())
        ) {
            activeHolder.lastNavToken = tabNavToken
            activeHolder.lastDispatchedUrl = target
            navigateWebViewSafely(target, activeHolder)
        }
    }

    LaunchedEffect(isEditingUrl) {
        if (isEditingUrl) {
            runCatching { addressFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(activeHolder.isLoading, activeHolder.hasPageCommitted, tabKey, tabNavToken, url) {
        if (!activeHolder.hasPageCommitted && activeHolder.isLoading) {
            delay(4500L)
            activeHolder.hasPageCommitted = true
        }
    }

    LaunchedEffect(desktopMode, activeHolder) {
        if (activeHolder.lastDesktopMode != desktopMode) {
            activeHolder.lastDesktopMode = desktopMode
            if (activeHolder.currentDisplayUrl.isNotBlank()) {
                val rewritten = if (desktopMode) {
                    SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain(activeHolder.currentDisplayUrl)
                } else {
                    null
                }
                if (rewritten != null) {
                    navigateWebViewSafely(rewritten, activeHolder)
                } else {
                    activeHolder.webView.reload()
                }
            }
        }
    }

    LaunchedEffect(webCommand, activeHolder) {
        val cmd = webCommand?.second ?: return@LaunchedEffect
        val wv = activeHolder.webView
        when (cmd) {
            "back" -> if (wv.canGoBack()) wv.goBack() else onClose()
            "forward" -> if (wv.canGoForward()) wv.goForward()
            "reload" -> wv.reload()
            "print" -> SystemWebViewEngine.printOrSaveAsPdf(context, wv, activeHolder.pageTitle)
        }
        onWebCommandHandled()
    }

    LaunchedEffect(findInPageRequested) {
        if (findInPageRequested) {
            showFindInPage = true
            onFindInPageHandled()
        }
    }

    LaunchedEffect(clearCacheTrigger) {
        if (clearCacheTrigger > 0) {
            registry.clearAllWebData(clearCache = true, clearCookies = true)
        }
    }

    LaunchedEffect(readerModeActive, activeHolder) {
        if (readerModeActive) {
            activeHolder.wasReaderApplied = true
            activeHolder.webView.evaluateJavascript(READER_MODE_JS, null)
        } else if (activeHolder.wasReaderApplied) {
            activeHolder.wasReaderApplied = false
            activeHolder.webView.reload()
        }
    }

    LaunchedEffect(forceDarkWeb, activeHolder) {
        SystemWebViewEngine.applySettings(activeHolder.webView, runtimeConfig)
        if (forceDarkWeb) {
            activeHolder.webView.evaluateJavascript(
                "document.documentElement.style.filter='invert(0.92) hue-rotate(180deg)';",
                null
            )
        } else {
            activeHolder.webView.evaluateJavascript("document.documentElement.style.filter='';", null)
        }
    }

    BackHandler {
        when {
            longPressTarget != null -> longPressTarget = null
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            isEditingUrl -> {
                isEditingUrl = false
                onClearSuggestions()
            }
            showFindInPage -> {
                showFindInPage = false
                activeHolder.webView.clearMatches()
            }
            activeHolder.webView.canGoBack() -> activeHolder.webView.goBack()
            else -> onClose()
        }
    }

    fun attachHolderToFrame(container: FrameLayout, holder: TabWebViewHolder) {
        val targetWebView = holder.webView
        if (container.childCount != 1 || container.getChildAt(0) !== targetWebView) {
            container.removeAllViews()
            (targetWebView.parent as? ViewGroup)?.removeView(targetWebView)
            container.addView(
                targetWebView,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }
        if (holder.lastAppliedBgArgb != webViewBgArgb) {
            holder.lastAppliedBgArgb = webViewBgArgb
            targetWebView.setBackgroundColor(webViewBgArgb)
        }
        val desiredConfigKey = runtimeConfig to shouldBlockPopups
        if (holder.lastAppliedConfig != desiredConfigKey) {
            holder.lastAppliedConfig = desiredConfigKey
            SystemWebViewEngine.applySettings(targetWebView, runtimeConfig)
            targetWebView.settings.javaScriptCanOpenWindowsAutomatically = !shouldBlockPopups
        }
    }

    val barBg = appTheme.searchBarBg
    val barBorder = appTheme.searchBarBorder
    val animDurationMs = if (appTheme.animationScale <= 0f) 0 else (260 * appTheme.animationScale).toInt().coerceAtLeast(80)
    val barToggleDurationMs = if (appTheme.animationScale <= 0f) 0 else (210 * appTheme.animationScale).toInt().coerceAtLeast(70)

    val morphTopPad by animateDpAsState(
        targetValue = if (morphedToClassic) 0.dp else 14.dp,
        animationSpec = tween(animDurationMs, easing = FastOutSlowInEasing),
        label = "morphTopPad"
    )
    val morphHorizPad by animateDpAsState(
        targetValue = if (morphedToClassic) 0.dp else 16.dp,
        animationSpec = tween(animDurationMs, easing = FastOutSlowInEasing),
        label = "morphHorizPad"
    )
    val morphCornerRadius by animateDpAsState(
        targetValue = if (morphedToClassic) 0.dp else 28.dp,
        animationSpec = tween(animDurationMs, easing = FastOutSlowInEasing),
        label = "morphCornerRadius"
    )
    val classicBarHeight by animateDpAsState(
        targetValue = if (morphedToClassic) 48.5.dp else 56.dp,
        animationSpec = tween(animDurationMs, easing = FastOutSlowInEasing),
        label = "classicBarHeight"
    )

    val showTopAddressBar = !isFullscreen && (!hideBarsOnScroll || areBarsVisible || isEditingUrl || showFindInPage)
    val activeDisplayUrl = activeHolder.currentDisplayUrl
    val activePageTitle = activeHolder.pageTitle

    Column(modifier = modifier.fillMaxSize().background(appTheme.background)) {
        if (!isFullscreen) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(barBg)
            )
        }

        AnimatedVisibility(
            visible = showTopAddressBar,
            enter = slideInVertically(tween(barToggleDurationMs)) { -it } +
                expandVertically(tween(barToggleDurationMs), expandFrom = Alignment.Top) +
                fadeIn(tween(barToggleDurationMs)),
            exit = slideOutVertically(tween(barToggleDurationMs)) { -it } +
                shrinkVertically(tween(barToggleDurationMs), shrinkTowards = Alignment.Top) +
                fadeOut(tween(barToggleDurationMs))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = morphTopPad, start = morphHorizPad, end = morphHorizPad)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(classicBarHeight)
                        .testTag("classic_top_address_bar"),
                    shape = RoundedCornerShape(morphCornerRadius),
                    color = barBg,
                    border = if (morphedToClassic) null else BorderStroke(1.dp, barBorder)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isHttps = activeDisplayUrl.startsWith("https://")
                        Surface(
                            shape = CircleShape,
                            color = if (isHttps && (adBlockEnabled || dnsProvider.blocksAds)) {
                                Color(0xFF10B981).copy(alpha = 0.16f)
                            } else if (isHttps) {
                                appTheme.primary.copy(alpha = 0.14f)
                            } else {
                                Color(0xFFF59E0B).copy(alpha = 0.18f)
                            },
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable { showProtectionDialog = true }
                                .testTag("webview_protection_shield")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                    contentDescription = "Site Security, AdBlocker & DNS",
                                    tint = if (isHttps) Color(0xFF10B981) else Color(0xFFD97706),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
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
                                    httpsOnly = effectiveHttpsOnly
                                )
                                activeHolder.lastDispatchedUrl = resolved
                                navigateWebViewSafely(resolved, activeHolder)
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
                                textStyle = TextStyle(color = appTheme.onSurface, fontSize = 14.sp),
                                cursorBrush = SolidColor(appTheme.primary),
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
                                        tint = appTheme.onSurfaceVariant,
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
                                        tint = appTheme.primary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        editedUrlText = activeDisplayUrl
                                        isEditingUrl = true
                                    }
                                    .testTag("browser_address_display"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = activeDisplayUrl,
                                    fontSize = 14.sp,
                                    color = appTheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                if (activeHolder.isLoading) {
                                    activeHolder.webView.stopLoading()
                                    activeHolder.isLoading = false
                                    activeHolder.hasPageCommitted = true
                                } else {
                                    activeHolder.pageError = null
                                    activeHolder.webView.reload()
                                }
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (activeHolder.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = if (activeHolder.isLoading) "Stop Loading" else "Reload Page",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { showMenu = true },
                                modifier = Modifier.size(36.dp).testTag("browser_more_options_button")
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More Options", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }

                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                modifier = Modifier.testTag("browser_options_dropdown")
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Protection, WebView & DNS", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp)) },
                                    onClick = { showMenu = false; showProtectionDialog = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Privacy Dashboard", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Security, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                    onClick = { showMenu = false; onOpenPrivacyDashboard() },
                                    modifier = Modifier.testTag("menu_option_privacy_dashboard")
                                )
                                DropdownMenuItem(
                                    text = { Text("Share", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Share, contentDescription = "Share", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showMenu = false
                                        SystemWebViewEngine.sharePageUrl(context, activePageTitle, activeDisplayUrl)
                                    },
                                    modifier = Modifier.testTag("menu_option_share")
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Bookmark", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Bookmark, contentDescription = "Bookmark", tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showMenu = false
                                        onAddToBookmarks(activePageTitle.ifBlank { activeDisplayUrl }, activeDisplayUrl)
                                        Toast.makeText(context, "Added to Bookmarks", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.testTag("menu_option_add_bookmark")
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = "Speed Dial", tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showMenu = false
                                        onAddToSpeedDial(activePageTitle.ifBlank { activeDisplayUrl }, activeDisplayUrl)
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
                                    text = { Text("Copy Link", fontSize = 14.sp) },
                                    leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        showMenu = false
                                        clipboardManager.setText(AnnotatedString(activeDisplayUrl))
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
            }
        }

        if (showTopAddressBar && morphedToClassic) {
            HorizontalDivider(thickness = 1.dp, color = barBorder)
        }

        AnimatedVisibility(visible = showFindInPage, enter = fadeIn(), exit = fadeOut()) {
            Surface(modifier = Modifier.fillMaxWidth().height(48.dp), color = barBg, border = BorderStroke(1.dp, barBorder)) {
                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FindInPage, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            if (it.isNotEmpty()) activeHolder.webView.findAllAsync(it) else activeHolder.webView.clearMatches()
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        textStyle = TextStyle(color = appTheme.onSurface, fontSize = 13.sp),
                        cursorBrush = SolidColor(appTheme.primary),
                        decorationBox = { innerTextField ->
                            if (findQuery.isEmpty()) Text("Find in page...", fontSize = 13.sp, color = appTheme.onSurfaceVariant)
                            innerTextField()
                        }
                    )
                    IconButton(onClick = { activeHolder.webView.findNext(false) }, modifier = Modifier.size(32.dp)) { Text("▲", fontSize = 12.sp, color = appTheme.onSurface) }
                    IconButton(onClick = { activeHolder.webView.findNext(true) }, modifier = Modifier.size(32.dp)) { Text("▼", fontSize = 12.sp, color = appTheme.onSurface) }
                    IconButton(
                        onClick = { showFindInPage = false; findQuery = ""; activeHolder.webView.clearMatches() },
                        modifier = Modifier.size(32.dp)
                    ) { Icon(Icons.Filled.Close, contentDescription = "Close Find", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(16.dp)) }
                }
            }
        }

        if (activeHolder.isLoading && activeHolder.progress < 1f) {
            LinearProgressIndicator(progress = { activeHolder.progress }, modifier = Modifier.fillMaxWidth().height(2.5.dp), color = appTheme.primary, trackColor = barBg)
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f).background(appTheme.background)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("system_webview_engine"),
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        attachHolderToFrame(this, activeHolder)
                    }
                },
                update = { container ->
                    attachHolderToFrame(container, activeHolder)
                }
            )

            androidx.compose.animation.AnimatedVisibility(
                visible = !activeHolder.hasPageCommitted && activeHolder.pageError == null && activeHolder.blockedSecurityTarget == null,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.fillMaxSize()
            ) {
                WebPageLoadingScreen(
                    url = activeDisplayUrl,
                    progress = activeHolder.progress,
                    isIncognito = isIncognitoMode
                )
            }

            activeHolder.blockedSecurityTarget?.let { (unsafeUrl, decision) ->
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
                            text = "${decision.matchedHost} matched Browson's Malware & Phishing security list (${decision.matchedRule}).",
                            fontSize = 13.sp,
                            color = appTheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = {
                                activeHolder.blockedSecurityTarget = null
                                if (activeHolder.webView.canGoBack()) {
                                    activeHolder.webView.goBack()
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
                                activeHolder.blockedSecurityTarget = null
                                navigateWebViewSafely(unsafeUrl, activeHolder)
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

            activeHolder.pageError?.let { errMsg ->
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
                            activeHolder.pageError = null
                            activeHolder.hasPageCommitted = false
                            activeHolder.isLoading = true
                            activeHolder.progress = 0f
                            activeHolder.webView.reload()
                        }) { Text("Retry") }
                    }
                }
            }

            customFullscreenView?.let { fsView ->
                AndroidView(
                    modifier = Modifier.fillMaxSize().background(Color.Black),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            (fsView.parent as? ViewGroup)?.removeView(fsView)
                            addView(fsView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                        }
                    }
                )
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
                            httpsOnly = effectiveHttpsOnly
                        )
                        activeHolder.lastDispatchedUrl = resolved
                        navigateWebViewSafely(resolved, activeHolder)
                    }
                },
                onInsertSuggestion = { suggestion ->
                    editedUrlText = suggestion
                    onSuggestionQueryChange(suggestion)
                },
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .zIndex(20f)
            )
        }
    }

    longPressTarget?.let { target ->
        WebContextMenuSheet(
            target = target,
            desktopMode = desktopMode,
            readerModeActive = readerModeActive,
            webViewProfile = webViewProfile,
            onDismiss = { longPressTarget = null },
            onOpenInNewTab = { targetUrl, incognito ->
                if (targetUrl.isNotBlank()) {
                    onOpenUrlInNewTab(targetUrl, incognito)
                }
            },
            onCopyText = { label, value ->
                clipboardManager.setText(AnnotatedString(value))
                Toast.makeText(context, label, Toast.LENGTH_SHORT).show()
            },
            onShareUrl = { title, shareUrl ->
                SystemWebViewEngine.sharePageUrl(context, title, shareUrl)
            },
            onDownloadUrl = { dlUrl, suggestedExt ->
                enqueueDownload(dlUrl, activeHolder.webView.settings.userAgentString, null, if (suggestedExt == "jpg") "image/jpeg" else null)
            },
            onSearchSelectedText = { query ->
                val searchUrl = SystemWebViewEngine.buildSearchUrl(query, defaultSearchEngine)
                onOpenUrlInNewTab(searchUrl, isIncognitoMode)
            },
            onReloadPage = {
                activeHolder.pageError = null
                activeHolder.webView.reload()
            },
            onAddBookmark = {
                onAddToBookmarks(activePageTitle.ifBlank { activeDisplayUrl }, activeDisplayUrl)
                Toast.makeText(context, "Added to Bookmarks", Toast.LENGTH_SHORT).show()
            },
            onAddSpeedDial = {
                onAddToSpeedDial(activePageTitle.ifBlank { activeDisplayUrl }, activeDisplayUrl)
                Toast.makeText(context, "Added to Speed Dial", Toast.LENGTH_SHORT).show()
            },
            onToggleDesktop = onToggleDesktopMode,
            onToggleReader = onToggleReaderMode,
            onFindInPage = { showFindInPage = true },
            onOpenProtectionAndProfile = { showProtectionDialog = true },
            onSaveOfflinePage = {
                SystemWebViewEngine.saveOfflineArchive(
                    context = context,
                    webView = activeHolder.webView,
                    title = activePageTitle,
                    url = activeDisplayUrl
                ) { saved ->
                    val msg = if (saved != null) "Saved offline: ${saved.title}" else "Unable to save page offline"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    if (showProtectionDialog) {
        val osDnsStatus = remember(showProtectionDialog) { WebViewDnsResolver.inspectSystemPrivateDns(context) }
        AlertDialog(
            onDismissRequest = { showProtectionDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF10B981))
                    Text("WebView Protection & DNS", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (activeDisplayUrl.startsWith("https://")) "Encrypted HTTPS • ${extractDomain(activeDisplayUrl)}"
                        else "Not Encrypted (HTTP) • ${extractDomain(activeDisplayUrl)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeDisplayUrl.startsWith("https://")) Color(0xFF10B981) else Color(0xFFD97706)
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
                        Icon(Icons.Filled.Tune, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                        Text("WebView Mode (${webViewProfile.label})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WebViewOptimizationProfile.entries.forEach { profile ->
                            FilterChip(
                                selected = webViewProfile == profile,
                                onClick = {
                                    onWebViewProfileChange(profile)
                                    Toast.makeText(context, "WebView set to ${profile.label}", Toast.LENGTH_SHORT).show()
                                },
                                label = { Text(profile.label, fontSize = 11.sp) },
                                modifier = Modifier.testTag("dialog_webview_profile_${profile.id}")
                            )
                        }
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Dns, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                        val activeLabel = activeCustomDns?.name ?: dnsProvider.label
                        Text("WebView DNS ($activeLabel)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = "$osDnsStatus • DNS sinkholed: $dnsBlockedCount",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!lastResolvedHost.isNullOrBlank()) {
                        Text(
                            text = "Last DNS: $lastResolvedHost → ${lastResolvedIp ?: "Blocked"} (${lastDnsLatencyMs}ms)",
                            fontSize = 11.sp,
                            color = appTheme.primary
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        customDnsServers.forEach { custom ->
                            FilterChip(
                                selected = activeCustomDns?.id == custom.id,
                                onClick = {
                                    onSelectCustomDns(custom.id)
                                    activeHolder.webView.reload()
                                },
                                label = { Text(custom.name, fontSize = 11.sp) }
                            )
                        }
                        DnsProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = activeCustomDns == null && dnsProvider == provider,
                                onClick = {
                                    onDnsProviderChange(provider)
                                    activeHolder.webView.reload()
                                },
                                label = { Text(provider.label.substringBefore(" ("), fontSize = 11.sp) }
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
}

@Composable
private fun WebPageLoadingScreen(
    url: String,
    progress: Float,
    isIncognito: Boolean
) {
    val appTheme = LocalAppTheme.current
    val domain = remember(url) { extractDomain(url).ifBlank { url } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(appTheme.background)
            .testTag("webview_loading_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(68.dp)) {
                CircularProgressIndicator(
                    modifier = Modifier.size(68.dp),
                    color = appTheme.primary,
                    trackColor = appTheme.primary.copy(alpha = 0.14f),
                    strokeWidth = 3.5.dp
                )
                Surface(
                    shape = CircleShape,
                    color = appTheme.cardBg,
                    border = BorderStroke(1.dp, appTheme.cardBorder),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isIncognito) Icons.Filled.Shield else Icons.Filled.Language,
                            contentDescription = "Loading page",
                            tint = appTheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = domain.ifBlank { "Loading page" },
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = appTheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = url.ifBlank { "Connecting..." },
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (progress > 0.05f) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = appTheme.primary,
                    trackColor = appTheme.primary.copy(alpha = 0.16f)
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .height(5.dp)
                        .clip(CircleShape),
                    color = appTheme.primary,
                    trackColor = appTheme.primary.copy(alpha = 0.16f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (progress > 0.05f) "Loading ${(progress * 100).toInt()}%" else "Connecting...",
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant
            )
        }
    }
}
