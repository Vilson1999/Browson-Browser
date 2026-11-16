package com.example.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.os.Message
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import com.example.R
import com.example.blocker.BlockDecision
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerSettingsState
import com.example.blocker.ContentBlockerEngine
import com.example.ui.components.ReaderModeOverlay
import com.example.ui.components.TextZoomBar
import com.example.ui.components.TopSearchBar
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import com.example.webview.ReaderArticle
import com.example.webview.ScreenshotResult
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import com.example.webview.WebViewRuntimeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.io.ByteArrayInputStream

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    url: String,
    onUrlChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    tabId: String = "tab-1",
    defaultSearchEngine: String = "Google",
    httpsOnlyMode: Boolean = true,
    webViewConfig: WebViewRuntimeConfig = WebViewRuntimeConfig(),
    blockerState: BlockerSettingsState = BlockerSettingsState(),
    webViewCommands: Flow<WebViewCommand> = emptyFlow(),
    showFindInPage: Boolean = false,
    onSetFindInPage: (Boolean) -> Unit = {},
    showZoomBar: Boolean = false,
    onZoomChange: (Int) -> Unit = {},
    onDismissZoomBar: () -> Unit = {},
    isFullScreenMode: Boolean = false,
    onExitFullScreen: () -> Unit = {},
    isReaderModeActive: Boolean = false,
    readerArticle: ReaderArticle? = null,
    onReaderContentExtracted: (ReaderArticle?) -> Unit = {},
    onCloseReaderMode: () -> Unit = {},
    onHtmlSourceExtracted: (String) -> Unit = {},
    onOfflinePageSaved: (OfflinePageItem?) -> Unit = {},
    onScreenshotCaptured: (ScreenshotResult?) -> Unit = {},
    onNavigationStateChanged: (String, String, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    onDownloadTriggered: (String, String, Long, String) -> Unit = { _, _, _, _ -> },
    onWebDownloadRequested: ((url: String, userAgent: String, contentDisposition: String?, mimetype: String?, contentLength: Long) -> Unit)? = null,
    onOpenAdBlockerSettings: () -> Unit = {},
    onPageVisited: (String, String) -> Unit = { _, _ -> },
    isCurrentPageBookmarked: Boolean = false,
    onAddToBookmarks: (String, String) -> Unit = { _, _ -> },
    onRemoveBookmark: (String) -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onAddToSpeedDial: (String, String) -> Unit = { _, _ -> },
    onLoadingChanged: (Boolean) -> Unit = {},
    onTabPreviewCaptured: (String, Bitmap) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val appTheme = LocalAppTheme.current

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var pageTitle by remember { mutableStateOf(url) }
    var currentDisplayUrl by remember { mutableStateOf(url) }
    val savedTabStates = remember { mutableStateMapOf<String, android.os.Bundle>() }
    var activeAttachedTabId by remember { mutableStateOf(tabId) }
    var appliedDesktopSite by remember { mutableStateOf(webViewConfig.isDesktopSite) }

    val latestPopupBlockingEnabled by rememberUpdatedState(blockerState.popupBlockerEnabled)
    val latestWebViewConfig by rememberUpdatedState(webViewConfig)
    val latestDownloadTriggered by rememberUpdatedState(onDownloadTriggered)
    val latestWebDownloadRequested by rememberUpdatedState(onWebDownloadRequested)
    val latestOnTabPreviewCaptured by rememberUpdatedState(onTabPreviewCaptured)
    val latestPageUrlHolder = remember { object { @Volatile var value: String = url } }
    latestPageUrlHolder.value = currentDisplayUrl

    var malwareWarningTarget by remember { mutableStateOf<Pair<BlockDecision, String>?>(null) }
    var allowedMalwareHostOnce by remember { mutableStateOf<String?>(null) }

    var progress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }

    // 3-dot dropdown menu state
    var showMenu by remember { mutableStateOf(false) }

    // Find in page query
    var findQuery by remember { mutableStateOf("") }

    // Editing URL mode state
    var isUrlFieldFocused by remember { mutableStateOf(false) }
    var editedUrlText by remember { mutableStateOf(url) }
    var lastRequestedPropUrl by remember { mutableStateOf(url) }

    LaunchedEffect(currentDisplayUrl, isUrlFieldFocused) {
        if (!isUrlFieldFocused) {
            editedUrlText = currentDisplayUrl
        }
    }

    LaunchedEffect(isLoading) {
        onLoadingChanged(isLoading)
    }

    LaunchedEffect(webViewCommands, webViewInstance) {
        val wv = webViewInstance ?: return@LaunchedEffect
        webViewCommands.collect { command ->
            when (command) {
                WebViewCommand.GoBack -> {
                    if (wv.canGoBack()) {
                        wv.goBack()
                    } else {
                        onClose()
                    }
                }
                WebViewCommand.GoForward -> {
                    if (wv.canGoForward()) {
                        wv.goForward()
                    }
                }
                WebViewCommand.Reload -> {
                    SystemWebViewEngine.applySettings(wv, latestWebViewConfig)
                    appliedDesktopSite = latestWebViewConfig.isDesktopSite
                    val targetDesktopUrl = if (latestWebViewConfig.isDesktopSite) {
                        SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain(wv.url)
                    } else null
                    if (targetDesktopUrl != null) {
                        wv.loadUrl(targetDesktopUrl)
                    } else {
                        wv.reload()
                    }
                }
                WebViewCommand.StopLoading -> {
                    wv.stopLoading()
                    isLoading = false
                }
                WebViewCommand.SaveAsPdf -> {
                    val ok = SystemWebViewEngine.printOrSaveAsPdf(context, wv, pageTitle)
                    if (!ok) {
                        Toast.makeText(context, "Print / PDF unavailable", Toast.LENGTH_SHORT).show()
                    }
                }
                WebViewCommand.CaptureScreenshot -> {
                    val shot = SystemWebViewEngine.captureViewportScreenshot(context, wv)
                    onScreenshotCaptured(shot)
                }
                WebViewCommand.CaptureTabPreview -> {
                    SystemWebViewEngine.captureTabPreviewBitmap(wv)?.let { bmp ->
                        latestOnTabPreviewCaptured(activeAttachedTabId, bmp)
                    }
                }
                WebViewCommand.ExtractReaderContent -> {
                    SystemWebViewEngine.extractReaderContent(wv, currentDisplayUrl) { article ->
                        onReaderContentExtracted(article)
                    }
                }
                WebViewCommand.ExtractHtmlSource -> {
                    SystemWebViewEngine.extractHtmlSource(wv) { html ->
                        onHtmlSourceExtracted(html)
                    }
                }
                WebViewCommand.SaveOfflineArchive -> {
                    SystemWebViewEngine.saveOfflineArchive(context, wv, pageTitle, currentDisplayUrl) { item ->
                        onOfflinePageSaved(item)
                    }
                }
                is WebViewCommand.ClearWebData -> {
                    SystemWebViewEngine.clearAllWebViewData(
                        webView = wv,
                        clearCache = command.clearCache,
                        clearCookies = command.clearCookies
                    )
                }
                WebViewCommand.ClearPrivateSession -> {
                    savedTabStates.keys.removeAll { it.startsWith("incog-") }
                    SystemWebViewEngine.clearPrivateBrowsingSession(context, wv)
                }
            }
        }
    }

    DisposableEffect(webViewConfig.isPrivateSession) {
        val wasPrivate = webViewConfig.isPrivateSession
        onDispose {
            webViewInstance?.let { wv ->
                val outgoingTabId = activeAttachedTabId
                SystemWebViewEngine.captureTabPreviewBitmap(wv)?.let { bmp ->
                    latestOnTabPreviewCaptured(outgoingTabId, bmp)
                }
                if (!wasPrivate) {
                    val bundle = android.os.Bundle()
                    runCatching { WebViewCompat.saveState(wv, bundle, 512 * 1024, true) }
                    savedTabStates[outgoingTabId] = bundle
                } else {
                    savedTabStates.keys.removeAll { it.startsWith("incog-") }
                    SystemWebViewEngine.clearPrivateBrowsingSession(context, wv)
                }
                wv.stopLoading()
                wv.destroy()
                webViewInstance = null
            }
        }
    }

    BackHandler {
        if (isReaderModeActive) {
            onCloseReaderMode()
        } else if (isFullScreenMode) {
            onExitFullScreen()
        } else if (showFindInPage) {
            onSetFindInPage(false)
            findQuery = ""
            webViewInstance?.clearMatches()
        } else if (webViewInstance?.canGoBack() == true) {
            webViewInstance?.goBack()
        } else {
            onClose()
        }
    }

    // Classic style address bar container styling
    val barBg = when {
        appTheme.isAmoled -> Color(0xE6000000)
        appTheme.isDark -> Color(0xE6000000)
        else -> Color(0xE6FFFFFF)
    }
    val barBorder = when {
        appTheme.isAmoled -> Color(0xFF27272A)
        appTheme.isDark -> Color(0xFF334155)
        else -> Color(0xFFE2E8F0)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
    ) {
        // MATERIAL 3 TOP SEARCH / ADDRESS BAR (hidden in immersive fullscreen mode)
        AnimatedVisibility(visible = !isFullScreenMode) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("classic_top_address_bar"),
            color = barBg
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TopSearchBar(
                    query = if (isUrlFieldFocused) editedUrlText else currentDisplayUrl,
                    onQueryChange = { editedUrlText = it },
                    onSubmitUrl = { resolvedUrl ->
                        currentDisplayUrl = resolvedUrl
                        editedUrlText = resolvedUrl
                        lastRequestedPropUrl = resolvedUrl
                        latestPageUrlHolder.value = resolvedUrl
                        onUrlChange(resolvedUrl)
                        webViewInstance?.loadUrl(resolvedUrl)
                    },
                    placeholderText = stringResource(R.string.browser_url_hint),
                    defaultSearchEngine = defaultSearchEngine,
                    httpsOnlyMode = httpsOnlyMode,
                    allowSearchQueries = true,
                    showEditActionsOnlyWhenFocused = true,
                    inputTestTag = "browser_address_input",
                    goButtonTestTag = "browser_address_go_btn",
                    clearButtonTestTag = "browser_address_clear_btn",
                    errorTestTag = "browser_address_error_text",
                    onFocusChanged = { focused ->
                        isUrlFieldFocused = focused
                        if (focused) {
                            editedUrlText = currentDisplayUrl
                        }
                    },
                    modifier = Modifier.weight(1f),
                    leadingContent = {
                        Row(
                            modifier = Modifier.padding(start = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            webViewConfig.isIncognito -> Color(0xFF7C3AED).copy(alpha = 0.2f)
                                            currentDisplayUrl.startsWith("https://") -> Color(0xFF10B981).copy(alpha = 0.15f)
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (webViewConfig.isPrivateSession) Icons.Filled.VisibilityOff else Icons.Filled.Lock,
                                    contentDescription = if (webViewConfig.isPrivateSession) "Incognito Tab" else "Secure Connection",
                                    tint = when {
                                        webViewConfig.isPrivateSession -> Color(0xFF7C3AED)
                                        currentDisplayUrl.startsWith("https://") -> Color(0xFF10B981)
                                        else -> appTheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(14.dp)
                                )
                            }

                            if (webViewConfig.isPrivateSession) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFF7C3AED).copy(alpha = 0.16f),
                                    modifier = Modifier.testTag("incognito_address_badge")
                                ) {
                                    Text(
                                        text = "Incognito",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF8B5CF6),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            if (webViewConfig.isDesktopSite) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Filled.DesktopWindows,
                                    contentDescription = "Desktop Site Active",
                                    tint = appTheme.primary,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .testTag("browser_desktop_mode_indicator")
                                )
                            }
                        }
                    },
                    trailingIdleContent = {
                        IconButton(
                            onClick = {
                                if (isLoading) {
                                    webViewInstance?.stopLoading()
                                    isLoading = false
                                } else {
                                    webViewInstance?.reload()
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                )

                // 3-DOT MORE MENU ICON
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("browser_more_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More Options",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // 3-Dot Dropdown Options
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        modifier = Modifier.testTag("browser_options_dropdown")
                    ) {
                        // 1. Share Option
                        DropdownMenuItem(
                            text = { Text("Share", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = "Share",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                val shareIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, currentDisplayUrl)
                                    putExtra(Intent.EXTRA_SUBJECT, pageTitle)
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share URL"))
                            },
                            modifier = Modifier.testTag("menu_option_share")
                        )

                        // 2. Add or Remove Bookmark (disabled in Incognito)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = when {
                                        webViewConfig.isPrivateSession -> "Bookmark (Disabled in Incognito)"
                                        isCurrentPageBookmarked -> "Remove Bookmark"
                                        else -> "Add to Bookmark"
                                    },
                                    fontSize = 14.sp,
                                    color = if (webViewConfig.isPrivateSession) appTheme.onSurfaceVariant else appTheme.onSurface
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = when {
                                        webViewConfig.isPrivateSession -> Icons.Filled.VisibilityOff
                                        isCurrentPageBookmarked -> Icons.Filled.Bookmark
                                        else -> Icons.Filled.BookmarkBorder
                                    },
                                    contentDescription = if (webViewConfig.isPrivateSession) "Disabled in Incognito" else if (isCurrentPageBookmarked) "Remove Bookmark" else "Add to Bookmark",
                                    tint = if (webViewConfig.isPrivateSession) appTheme.onSurfaceVariant else Color(0xFF16A34A),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = !webViewConfig.isPrivateSession,
                            onClick = {
                                showMenu = false
                                if (webViewConfig.isPrivateSession) {
                                    Toast.makeText(context, "Bookmark saving is disabled in Incognito mode", Toast.LENGTH_SHORT).show()
                                } else if (isCurrentPageBookmarked) {
                                    onRemoveBookmark(currentDisplayUrl)
                                    Toast.makeText(context, "Removed from Bookmarks", Toast.LENGTH_SHORT).show()
                                } else {
                                    onAddToBookmarks(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                    Toast.makeText(context, "Added to Bookmarks", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("menu_option_add_bookmark")
                        )

                        // 2b. Open Bookmarks
                        DropdownMenuItem(
                            text = { Text("Bookmarks", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Bookmarks,
                                    contentDescription = "Open Bookmarks",
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onOpenBookmarks()
                            },
                            modifier = Modifier.testTag("menu_option_open_bookmarks")
                        )

                        // 3. Add to Speed Dial
                        DropdownMenuItem(
                            text = { Text("Add to Speed Dial", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Speed,
                                    contentDescription = "Speed Dial",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onAddToSpeedDial(pageTitle.ifBlank { currentDisplayUrl }, currentDisplayUrl)
                                Toast.makeText(context, "Added to Speed Dial", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("menu_option_add_speed_dial")
                        )

                        // 4. Find in Page
                        DropdownMenuItem(
                            text = { Text("Find in Page", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.FindInPage,
                                    contentDescription = "Find",
                                    tint = Color(0xFF2563EB),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onSetFindInPage(true)
                            },
                            modifier = Modifier.testTag("menu_option_find_in_page")
                        )

                        // 5. Copy Link
                        DropdownMenuItem(
                            text = { Text("Copy Link", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                clipboardManager.setText(AnnotatedString(currentDisplayUrl))
                                Toast.makeText(context, "URL copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("menu_option_copy_link")
                        )

                        // 5b. Ad Blocker Shield Status -> Opens Ad Blocker Settings
                        DropdownMenuItem(
                            text = {
                                val label = if (blockerState.anyBlockerEnabled) {
                                    "Ad Blocker (${blockerState.totalBlockedCount} blocked)"
                                } else {
                                    "Ad Blocker (Off)"
                                }
                                Text(label, fontSize = 14.sp)
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Ad Blocker Shield",
                                    tint = if (blockerState.anyBlockerEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onOpenAdBlockerSettings()
                            },
                            modifier = Modifier.testTag("menu_option_ad_blocker")
                        )

                        // 6. Close to Home
                        DropdownMenuItem(
                            text = { Text("Close Page", fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showMenu = false
                                onClose()
                            },
                            modifier = Modifier.testTag("menu_option_close")
                        )
                    }
                }
            }
        }
        }

        // FIND IN PAGE FLOATING TOOLBAR
        AnimatedVisibility(
            visible = showFindInPage,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                color = barBg,
                border = androidx.compose.foundation.BorderStroke(1.dp, barBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.FindInPage,
                        contentDescription = null,
                        tint = appTheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    BasicTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            if (it.isNotEmpty()) {
                                webViewInstance?.findAllAsync(it)
                            } else {
                                webViewInstance?.clearMatches()
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("find_in_page_input"),
                        singleLine = true,
                        textStyle = TextStyle(
                            color = appTheme.onSurface,
                            fontSize = 13.sp
                        ),
                        cursorBrush = SolidColor(appTheme.primary),
                        decorationBox = { innerTextField ->
                            if (findQuery.isEmpty()) {
                                Text(
                                    text = "Find in page...",
                                    fontSize = 13.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    )
                    IconButton(
                        onClick = { webViewInstance?.findNext(false) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("▲", fontSize = 12.sp, color = appTheme.onSurface)
                    }
                    IconButton(
                        onClick = { webViewInstance?.findNext(true) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Text("▼", fontSize = 12.sp, color = appTheme.onSurface)
                    }
                    IconButton(
                        onClick = {
                            onSetFindInPage(false)
                            findQuery = ""
                            webViewInstance?.clearMatches()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Find",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        // TEXT ZOOM BAR
        AnimatedVisibility(visible = showZoomBar) {
            TextZoomBar(
                zoomPercent = webViewConfig.textZoomPercent,
                onZoomChange = onZoomChange,
                onClose = onDismissZoomBar
            )
        }

        // Web Loading Progress
        if (isLoading && progress < 1f) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = appTheme.primary,
                trackColor = barBg
            )
        }

        // Google Android System WebView integration (isolated WebView instance for Incognito vs Normal)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(MaterialTheme.colorScheme.background)
        ) {
            key(webViewConfig.isPrivateSession) {
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("system_webview_engine"),
                factory = { ctx ->
                    WebView(ctx).apply {
                        SystemWebViewEngine.applySettings(this, latestWebViewConfig)
                        settings.javaScriptCanOpenWindowsAutomatically = !latestPopupBlockingEnabled
                        settings.setSupportMultipleWindows(latestPopupBlockingEnabled)

                        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
                            WebViewCompat.setWebViewRenderProcessClient(
                                this,
                                object : WebViewRenderProcessClient() {
                                    override fun onRenderProcessUnresponsive(view: WebView, renderer: WebViewRenderProcess?) {
                                        renderer?.terminate()
                                    }
                                    override fun onRenderProcessResponsive(view: WebView, renderer: WebViewRenderProcess?) {}
                                }
                            )
                        }

                        setDownloadListener { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                            val handler = latestWebDownloadRequested
                            if (handler != null) {
                                handler(dlUrl, userAgent, contentDisposition, mimetype, contentLength)
                            } else {
                                val guessedName = URLUtil.guessFileName(dlUrl, contentDisposition, mimetype)
                                val ext = guessedName.substringAfterLast('.', "").lowercase()
                                latestDownloadTriggered(guessedName, dlUrl, contentLength.coerceAtLeast(0L), ext)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                                url?.let {
                                    currentDisplayUrl = it
                                    latestPageUrlHolder.value = it
                                    onUrlChange(it)
                                    onNavigationStateChanged(
                                        it,
                                        view?.title ?: pageTitle,
                                        view?.canGoBack() ?: false,
                                        view?.canGoForward() ?: false
                                    )
                                }
                            }

                            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                                super.doUpdateVisitedHistory(view, url, isReload)
                                url?.let {
                                    currentDisplayUrl = it
                                    latestPageUrlHolder.value = it
                                    onNavigationStateChanged(
                                        it,
                                        view?.title ?: pageTitle,
                                        view?.canGoBack() ?: false,
                                        view?.canGoForward() ?: false
                                    )
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                val resolvedTitle = view?.title?.takeIf { it.isNotBlank() } ?: pageTitle
                                pageTitle = resolvedTitle
                                url?.let {
                                    currentDisplayUrl = it
                                    latestPageUrlHolder.value = it
                                    onUrlChange(it)
                                    onNavigationStateChanged(
                                        it,
                                        resolvedTitle,
                                        view?.canGoBack() ?: false,
                                        view?.canGoForward() ?: false
                                    )
                                    if (!latestWebViewConfig.isPrivateSession) {
                                        onPageVisited(it, resolvedTitle)
                                    }
                                    if (view != null && !it.equals("about:blank", ignoreCase = true)) {
                                        val finishedTabId = activeAttachedTabId
                                        view.postDelayed({
                                            if (webViewInstance === view) {
                                                SystemWebViewEngine.captureTabPreviewBitmap(view)?.let { bmp ->
                                                    latestOnTabPreviewCaptured(finishedTabId, bmp)
                                                }
                                            }
                                        }, 150L)
                                    }
                                }
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                if (request == null) return null
                                ContentBlockerEngine.shouldInterceptWebResource(
                                    request = request,
                                    pageUrl = latestPageUrlHolder.value
                                )?.let { blockedResponse ->
                                    return blockedResponse
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val targetUrl = request?.url?.toString() ?: return false
                                val decision = ContentBlockerEngine.shouldBlockNavigation(
                                    targetUrl = targetUrl,
                                    currentPageUrl = latestPageUrlHolder.value
                                )
                                if (decision != null) {
                                    if (decision.category == BlockerCategory.MALWARE) {
                                        if (allowedMalwareHostOnce == decision.matchedHost) {
                                            allowedMalwareHostOnce = null
                                            return false
                                        }
                                        malwareWarningTarget = decision to targetUrl
                                        return true
                                    }
                                    if (decision.category == BlockerCategory.POPUPS) {
                                        Toast.makeText(context, "Popup blocked by Browson Shield", Toast.LENGTH_SHORT).show()
                                        return true
                                    }
                                }
                                return false
                            }
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                if (latestPopupBlockingEnabled) {
                                    ContentBlockerEngine.recordPopupBlocked()
                                    Toast.makeText(context, "Popup window blocked", Toast.LENGTH_SHORT).show()
                                    return false
                                }
                                return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
                            }

                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress / 100f
                                if (newProgress == 100) {
                                    isLoading = false
                                }
                            }

                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                super.onReceivedTitle(view, title)
                                title?.let {
                                    pageTitle = it
                                    onNavigationStateChanged(
                                        currentDisplayUrl,
                                        it,
                                        view?.canGoBack() ?: false,
                                        view?.canGoForward() ?: false
                                    )
                                }
                            }
                        }
                        val restored = savedTabStates[tabId]
                        if (restored != null && !restored.isEmpty) {
                            restoreState(restored)
                        } else {
                            loadUrl(url)
                        }
                        webViewInstance = this
                    }
                },
                update = { webView ->
                    val desktopChanged = appliedDesktopSite != webViewConfig.isDesktopSite
                    SystemWebViewEngine.applySettings(webView, webViewConfig)
                    webView.settings.javaScriptCanOpenWindowsAutomatically = !latestPopupBlockingEnabled
                    webView.settings.setSupportMultipleWindows(latestPopupBlockingEnabled)

                    if (activeAttachedTabId != tabId) {
                        val previousTabId = activeAttachedTabId
                        SystemWebViewEngine.captureTabPreviewBitmap(webView)?.let { bmp ->
                            latestOnTabPreviewCaptured(previousTabId, bmp)
                        }
                        if (!webViewConfig.isPrivateSession && !previousTabId.startsWith("incog-")) {
                            val previousBundle = android.os.Bundle()
                            runCatching { WebViewCompat.saveState(webView, previousBundle, 512 * 1024, true) }
                            savedTabStates[previousTabId] = previousBundle
                        }
                        activeAttachedTabId = tabId
                        appliedDesktopSite = webViewConfig.isDesktopSite

                        val nextBundle = if (webViewConfig.isPrivateSession) null else savedTabStates[tabId]
                        if (nextBundle != null && !nextBundle.isEmpty) {
                            webView.restoreState(nextBundle)
                        } else if (url.isNotBlank()) {
                            lastRequestedPropUrl = url
                            webView.loadUrl(url)
                        }
                    } else if (desktopChanged) {
                        appliedDesktopSite = webViewConfig.isDesktopSite
                        val targetDesktopUrl = if (webViewConfig.isDesktopSite) {
                            SystemWebViewEngine.resolveDesktopUrlIfMobileSubdomain(webView.url)
                        } else null
                        if (targetDesktopUrl != null) {
                            webView.loadUrl(targetDesktopUrl)
                        } else {
                            webView.reload()
                        }
                    } else if (url.isNotBlank() && url != lastRequestedPropUrl) {
                        lastRequestedPropUrl = url
                        if (url != currentDisplayUrl && webView.url != url) {
                            webView.loadUrl(url)
                        }
                    }
                }
            )
            }

            // Reader Mode Overlay
            if (isReaderModeActive && readerArticle != null) {
                ReaderModeOverlay(
                    article = readerArticle,
                    onClose = onCloseReaderMode
                )
            }

            // Floating Exit Fullscreen Pill
            if (isFullScreenMode) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .testTag("exit_fullscreen_pill")
                ) {
                    IconButton(
                        onClick = onExitFullScreen,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FullscreenExit,
                            contentDescription = "Exit Full Screen",
                            tint = appTheme.primary
                        )
                    }
                }
            }
        }
    }

    malwareWarningTarget?.let { (decision, targetUrl) ->
        AlertDialog(
            onDismissRequest = { malwareWarningTarget = null },
            title = {
                Text(
                    text = "Malware & Security Warning",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFDC2626)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Browson Malware & Security Shield blocked navigation to a flagged host:",
                        fontSize = 13.sp
                    )
                    Text(
                        text = decision.matchedHost,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = Color(0xFFDC2626)
                    )
                    Text(
                        text = "Matched rule: ${decision.matchedRule}",
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { malwareWarningTarget = null },
                    colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary)
                ) {
                    Text("Back to Safety")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        allowedMalwareHostOnce = decision.matchedHost
                        malwareWarningTarget = null
                        webViewInstance?.loadUrl(targetUrl)
                    }
                ) {
                    Text("Proceed Anyway")
                }
            }
        )
    }
}
