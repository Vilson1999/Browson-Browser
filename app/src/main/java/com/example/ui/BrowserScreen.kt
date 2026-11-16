package com.example.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.components.extractDomain
import com.example.ui.components.resolveSearchOrUrl
import com.example.ui.theme.LocalAppTheme

private const val DESKTOP_USER_AGENT =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Safari/537.36"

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
    blockThirdPartyCookies: Boolean = true,
    adBlockEnabled: Boolean = true,
    dnsProvider: DnsProvider = DnsProvider.ADGUARD,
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
    onDownloadStarted: (fileName: String, url: String, totalBytes: Long, ext: String) -> Unit = { _, _, _, _ -> },
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onAddToBookmarks: (String, String) -> Unit = { _, _ -> },
    onAddToSpeedDial: (String, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val appTheme = LocalAppTheme.current

    val latestAdBlock by rememberUpdatedState(adBlockEnabled)
    val latestDnsProvider by rememberUpdatedState(dnsProvider)
    val latestHttpsOnly by rememberUpdatedState(httpsOnlyMode)
    val latestForceDark by rememberUpdatedState(forceDarkWeb)
    val latestReaderMode by rememberUpdatedState(readerModeActive)

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf(url) }
    var currentDisplayUrl by remember { mutableStateOf(url) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showProtectionDialog by remember { mutableStateOf(false) }
    var showFindInPage by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var isEditingUrl by remember { mutableStateOf(false) }
    var editedUrlText by remember { mutableStateOf(url) }
    var wasReaderApplied by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }
    val pageHostHolder = remember { java.util.concurrent.atomic.AtomicReference<String?>(runCatching { Uri.parse(url).host }.getOrNull()) }
    val lastReportedHost = remember { java.util.concurrent.atomic.AtomicReference<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewInstance?.apply {
                stopLoading()
                destroy()
            }
            webViewInstance = null
        }
    }

    LaunchedEffect(navigationTriggerId) {
        val target = if (httpsOnlyMode && url.startsWith("http://")) url.replaceFirst("http://", "https://") else url
        if (target.isNotBlank()) {
            pageError = null
            currentDisplayUrl = target
            webViewInstance?.loadUrl(target)
        }
    }

    LaunchedEffect(webCommand) {
        val cmd = webCommand?.second ?: return@LaunchedEffect
        val wv = webViewInstance
        when (cmd) {
            "back" -> if (wv?.canGoBack() == true) wv.goBack() else onClose()
            "forward" -> if (wv?.canGoForward() == true) wv.goForward()
            "reload" -> wv?.reload()
            "print" -> wv?.let { view ->
                val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                val jobName = pageTitle.ifBlank { "Browson_Page" }
                pm?.print(jobName, view.createPrintDocumentAdapter(jobName), PrintAttributes.Builder().build())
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

    LaunchedEffect(clearCacheTrigger) {
        if (clearCacheTrigger > 0) {
            webViewInstance?.clearCache(true)
            webViewInstance?.clearHistory()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    LaunchedEffect(readerModeActive) {
        if (readerModeActive) {
            wasReaderApplied = true
            webViewInstance?.evaluateJavascript(READER_MODE_JS, null)
        } else if (wasReaderApplied) {
            wasReaderApplied = false
            webViewInstance?.reload()
        }
    }

    LaunchedEffect(forceDarkWeb) {
        val wv = webViewInstance ?: return@LaunchedEffect
        applyWebDarkMode(wv, forceDarkWeb)
        if (forceDarkWeb) {
            wv.evaluateJavascript(
                "document.documentElement.style.filter='invert(0.92) hue-rotate(180deg)';",
                null
            )
        } else {
            wv.evaluateJavascript("document.documentElement.style.filter='';", null)
        }
    }

    BackHandler {
        when {
            customFullscreenView != null -> {
                customViewCallback?.onCustomViewHidden()
                customFullscreenView = null
                customViewCallback = null
            }
            showFindInPage -> {
                showFindInPage = false
                webViewInstance?.clearMatches()
            }
            webViewInstance?.canGoBack() == true -> webViewInstance?.goBack()
            else -> onClose()
        }
    }

    val barBg = if (appTheme.isDark || appTheme.isAmoled) Color(0xE6000000) else Color(0xE6FFFFFF)
    val barBorder = when {
        appTheme.isAmoled -> Color(0xFF27272A)
        appTheme.isDark -> Color(0xFF334155)
        else -> Color(0xFFE2E8F0)
    }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
        if (!isFullscreen) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(44.dp).testTag("classic_top_address_bar"),
                color = barBg,
                border = BorderStroke(1.dp, barBorder)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isHttps = currentDisplayUrl.startsWith("https://")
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
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable { showProtectionDialog = true }
                            .testTag("webview_protection_shield")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = "Site Security, AdBlocker & DNS",
                                tint = if (isHttps) Color(0xFF10B981) else Color(0xFFD97706),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    if (isEditingUrl) {
                        BasicTextField(
                            value = editedUrlText,
                            onValueChange = { editedUrlText = it },
                            modifier = Modifier.weight(1f).testTag("browser_address_input"),
                            singleLine = true,
                            textStyle = TextStyle(color = appTheme.onSurface, fontSize = 13.sp),
                            cursorBrush = SolidColor(appTheme.primary),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    keyboardController?.hide()
                                    isEditingUrl = false
                                    val target = editedUrlText.trim()
                                    if (target.isNotEmpty()) {
                                        var resolved = resolveSearchOrUrl(target, defaultSearchEngine)
                                        if (latestHttpsOnly && resolved.startsWith("http://")) {
                                            resolved = resolved.replaceFirst("http://", "https://")
                                        }
                                        pageError = null
                                        webViewInstance?.loadUrl(resolved)
                                    }
                                }
                            )
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    editedUrlText = currentDisplayUrl
                                    isEditingUrl = true
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = currentDisplayUrl,
                                fontSize = 13.sp,
                                color = appTheme.onSurface,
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
                            } else {
                                pageError = null
                                webViewInstance?.reload()
                            }
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                            contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.size(32.dp).testTag("browser_more_options_button")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More Options", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }

                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.testTag("browser_options_dropdown")
                        ) {
                            DropdownMenuItem(
                                text = { Text("Protection & DNS", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp)) },
                                onClick = { showMenu = false; showProtectionDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Share", fontSize = 14.sp) },
                                leadingIcon = { Icon(Icons.Filled.Share, contentDescription = "Share", tint = appTheme.primary, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showMenu = false
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        putExtra(Intent.EXTRA_TEXT, currentDisplayUrl)
                                        putExtra(Intent.EXTRA_SUBJECT, pageTitle)
                                        type = "text/plain"
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share URL"))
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
        }

        AnimatedVisibility(visible = showFindInPage, enter = fadeIn(), exit = fadeOut()) {
            Surface(modifier = Modifier.fillMaxWidth().height(44.dp), color = barBg, border = BorderStroke(1.dp, barBorder)) {
                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.FindInPage, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            if (it.isNotEmpty()) webViewInstance?.findAllAsync(it) else webViewInstance?.clearMatches()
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
                    IconButton(onClick = { webViewInstance?.findNext(false) }, modifier = Modifier.size(32.dp)) { Text("▲", fontSize = 12.sp, color = appTheme.onSurface) }
                    IconButton(onClick = { webViewInstance?.findNext(true) }, modifier = Modifier.size(32.dp)) { Text("▼", fontSize = 12.sp, color = appTheme.onSurface) }
                    IconButton(
                        onClick = { showFindInPage = false; findQuery = ""; webViewInstance?.clearMatches() },
                        modifier = Modifier.size(32.dp)
                    ) { Icon(Icons.Filled.Close, contentDescription = "Close Find", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(16.dp)) }
                }
            }
        }

        if (isLoading && progress < 1f) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.5.dp), color = appTheme.primary, trackColor = barBg)
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.background)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().testTag("system_webview_engine"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = !isIncognitoMode
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = true
                        settings.setSupportMultipleWindows(false)
                        settings.javaScriptCanOpenWindowsAutomatically = !adBlockEnabled
                        settings.safeBrowsingEnabled = safeBrowsingEnabled
                        settings.cacheMode = if (isIncognitoMode) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                        settings.mixedContentMode = if (httpsOnlyMode) WebSettings.MIXED_CONTENT_NEVER_ALLOW else WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        applyWebDarkMode(this, forceDarkWeb)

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
                                            setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, fileName)
                                        }
                                    }
                                    (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager)?.enqueue(req)
                                }
                            }
                            onDownloadStarted(fileName, dlUrl, contentLength.coerceAtLeast(0L), ext)
                            Toast.makeText(ctx, "Downloading $fileName", Toast.LENGTH_SHORT).show()
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val reqUri = request?.url ?: return false
                                val reqUrl = reqUri.toString()
                                val scheme = reqUri.scheme?.lowercase().orEmpty()
                                val host = reqUri.host?.lowercase()

                                if (scheme == "http" || scheme == "https") {
                                    if (latestAdBlock && WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHostHolder.get())) {
                                        onAdBlocked()
                                        return true
                                    }
                                    if (latestHttpsOnly && scheme == "http") {
                                        view?.loadUrl(reqUrl.replaceFirst("http://", "https://"))
                                        return true
                                    }
                                    return false
                                }

                                if (scheme == "about" || scheme == "data" || scheme == "view-source") return false

                                runCatching {
                                    val intent = if (scheme == "intent") Intent.parseUri(reqUrl, Intent.URI_INTENT_SCHEME)
                                    else Intent(Intent.ACTION_VIEW, reqUri)
                                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    ctx.startActivity(intent)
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

                                if (latestAdBlock && WebViewAdBlocker.isBlockedRequest(reqUrl, host, pageHost)) {
                                    onAdBlocked()
                                    return WebViewAdBlocker.blockedResponse(reqUrl)
                                }

                                val provider = latestDnsProvider
                                if (!host.isNullOrBlank()) {
                                    val dnsResult = WebViewDnsResolver.resolveHost(host, provider)
                                    if (request.isForMainFrame || lastReportedHost.get() == null) {
                                        lastReportedHost.set(host)
                                        onHostResolved(host, dnsResult.ips.firstOrNull(), dnsResult.latencyMs)
                                    }
                                    if (dnsResult.isBlocked) {
                                        onDnsBlocked()
                                        return WebViewAdBlocker.blockedResponse(reqUrl)
                                    }
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                isLoading = true
                                pageError = null
                                url?.let {
                                    pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                    currentDisplayUrl = it
                                    onNavigationUpdate(it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                url?.let {
                                    pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                    currentDisplayUrl = it
                                    onNavigationUpdate(it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, false)
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                isLoading = false
                                url?.let {
                                    pageHostHolder.set(runCatching { Uri.parse(it).host }.getOrNull())
                                    currentDisplayUrl = it
                                    onNavigationUpdate(it, view?.title, view?.canGoBack() == true, view?.canGoForward() == true, true)
                                }
                                view?.title?.let { pageTitle = it }
                                if (latestAdBlock) {
                                    view?.evaluateJavascript(WebViewAdBlocker.COSMETIC_FILTER_JS, null)
                                }
                                if (latestForceDark) {
                                    view?.evaluateJavascript("document.documentElement.style.filter='invert(0.92) hue-rotate(180deg)';", null)
                                }
                                if (latestReaderMode) {
                                    view?.evaluateJavascript(READER_MODE_JS, null)
                                }
                            }

                            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    pageError = error?.description?.toString() ?: "Unable to load page"
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress / 100f
                                if (newProgress == 100) isLoading = false
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                title?.let { pageTitle = it }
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

                        val startUrl = if (httpsOnlyMode && url.startsWith("http://")) url.replaceFirst("http://", "https://") else url
                        loadUrl(startUrl)
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    webView.settings.javaScriptEnabled = javaScriptEnabled
                    webView.settings.javaScriptCanOpenWindowsAutomatically = !adBlockEnabled
                    webView.settings.textZoom = textZoomPercent
                    webView.settings.userAgentString = if (desktopMode) DESKTOP_USER_AGENT else null
                    webView.settings.safeBrowsingEnabled = safeBrowsingEnabled
                    webView.settings.cacheMode = if (isIncognitoMode) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                    webView.settings.mixedContentMode = if (httpsOnlyMode) WebSettings.MIXED_CONTENT_NEVER_ALLOW else WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    CookieManager.getInstance().apply {
                        setAcceptCookie(!isIncognitoMode)
                        setAcceptThirdPartyCookies(webView, !blockThirdPartyCookies && !isIncognitoMode)
                    }
                }
            )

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
                        Button(onClick = { pageError = null; webViewInstance?.reload() }) { Text("Retry") }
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
        }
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
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (currentDisplayUrl.startsWith("https://")) "Encrypted HTTPS • ${extractDomain(currentDisplayUrl)}"
                        else "Not Encrypted (HTTP) • ${extractDomain(currentDisplayUrl)}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (currentDisplayUrl.startsWith("https://")) Color(0xFF10B981) else Color(0xFFD97706)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ad & Tracker Blocker", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Blocked this session: $adsBlockedCount", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = adBlockEnabled, onCheckedChange = onToggleAdBlock)
                    }
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Dns, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(18.dp))
                        Text("WebView DNS (${dnsProvider.label})", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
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
                        DnsProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = dnsProvider == provider,
                                onClick = {
                                    onDnsProviderChange(provider)
                                    webViewInstance?.reload()
                                },
                                label = { Text(provider.label.substringBefore(" ("), fontSize = 11.sp) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProtectionDialog = false }) { Text("Done") }
            }
        )
    }
}

@Suppress("DEPRECATION")
private fun applyWebDarkMode(webView: WebView, enabled: Boolean) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        webView.settings.isAlgorithmicDarkeningAllowed = enabled
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        webView.settings.forceDark = if (enabled) WebSettings.FORCE_DARK_ON else WebSettings.FORCE_DARK_OFF
    }
}
