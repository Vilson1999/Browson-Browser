package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import com.example.downloads.BrowserDownloadManager
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BookmarkScreen
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.HistoryScreen
import com.example.ui.HomeScreen
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.AddSpeedDialDialog
import com.example.ui.components.BottomToolbar
import com.example.ui.components.ClearBrowsingDataDialog
import com.example.ui.components.CookiesPermissionsDialog
import com.example.ui.components.EditBookmarkDialog
import com.example.ui.components.EditSpeedDialDialog
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.NavigationBarCustomizeSheet
import com.example.ui.components.OfflinePagesDialog
import com.example.ui.components.QrScannerDialog
import com.example.ui.components.ScreenshotPreviewDialog
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.TranslateLanguageDialog
import com.example.ui.components.ViewSourceDialog
import com.example.ui.components.VoiceSearchFallbackDialog
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewRuntimeConfig

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(BrowserDownloadManager.EXTRA_OPEN_DOWNLOADS, false)) {
            viewModel.openDownloadScreen()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemWebViewEngine.warmUpSystemWebView(applicationContext)
        com.example.blocker.ContentBlockerEngine.init(applicationContext)
        viewModel.initHistoryDatabase(applicationContext)
        viewModel.initBookmarksDatabase(applicationContext)
        viewModel.initDownloadsManager(applicationContext)
        viewModel.initThemePreferences(applicationContext)
        viewModel.refreshOfflinePages(applicationContext)
        if (intent?.getBooleanExtra(BrowserDownloadManager.EXTRA_OPEN_DOWNLOADS, false) == true) {
            viewModel.openDownloadScreen()
        }
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val blockerState by viewModel.blockerState.collectAsStateWithLifecycle()
            val webViewEngineInfo by SystemWebViewEngine.engineInfo.collectAsStateWithLifecycle()

            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { /* Notification posts automatically when granted */ }

            val voiceLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val spoken = result.data
                        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                        ?.firstOrNull()
                        ?.trim()
                    if (!spoken.isNullOrBlank()) {
                        viewModel.submitSearch(spoken)
                    }
                }
            }

            val qrLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val scanned = result.data?.getStringExtra("SCAN_RESULT")
                        ?: result.data?.dataString
                    if (!scanned.isNullOrBlank()) {
                        viewModel.dismissQrScannerDialog()
                        viewModel.submitSearch(scanned)
                    }
                }
            }

            LaunchedEffect(Unit) {
                viewModel.voiceSearchRequests.collect {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to search the web")
                    }
                    runCatching {
                        voiceLauncher.launch(intent)
                    }.onFailure {
                        viewModel.setVoiceSearchFallbackVisible(true)
                    }
                }
            }

            LaunchedEffect(uiState.pendingShareRequest) {
                val req = uiState.pendingShareRequest ?: return@LaunchedEffect
                SystemWebViewEngine.sharePageUrl(this@MainActivity, req.first, req.second)
                viewModel.consumePendingShareRequest()
            }

            LaunchedEffect(uiState.statusNotice) {
                val msg = uiState.statusNotice ?: return@LaunchedEffect
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                viewModel.consumeStatusNotice()
            }

            LaunchedEffect(uiState.isFullScreenMode) {
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (uiState.isFullScreenMode) {
                    controller.hide(WindowInsetsCompat.Type.systemBars())
                } else {
                    controller.show(WindowInsetsCompat.Type.systemBars())
                }
            }

            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.AMOLED -> true
            }

            BrowsonTheme(
                themeMode = uiState.themeMode,
                reduceAnimations = uiState.reduceAnimations,
                animationScale = uiState.animationScale,
                uiGradientId = uiState.uiGradientId,
                wallpaperMode = uiState.wallpaperMode,
                wallpaperStyle = uiState.wallpaperStyle,
                customPrimaryHex = uiState.customPrimaryHex,
                customIconBgHex = uiState.customIconBgHex,
                useDynamicColors = uiState.useDynamicColors,
                useDynamicIcons = uiState.useDynamicIcons
            ) {
                if (uiState.showSettingsScreen) {
                    SettingsScreen(
                        themeMode = uiState.themeMode,
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        useDynamicColors = uiState.useDynamicColors,
                        onToggleDynamicColors = { viewModel.setUseDynamicColors(it) },
                        useDynamicIcons = uiState.useDynamicIcons,
                        onToggleDynamicIcons = { viewModel.setUseDynamicIcons(it) },
                        onBack = { viewModel.closeSettingsScreen() },
                        reduceAnimations = uiState.reduceAnimations,
                        onToggleReduceAnimations = { viewModel.setReduceAnimations(it) },
                        animationScale = uiState.animationScale,
                        onAnimationScaleChange = { viewModel.setAnimationScale(it) },
                        defaultSearchEngine = uiState.defaultSearchEngine,
                        onDefaultSearchEngineChange = { viewModel.setDefaultSearchEngine(it) },
                        activeToolIds = uiState.activeToolMenuIds,
                        availableToolIds = uiState.availableToolMenuIds,
                        onRemoveTool = { viewModel.removeToolFromMenu(it) },
                        onAddTool = { viewModel.addToolToMenu(it) },
                        onMoveTool = { from, to -> viewModel.moveToolInMenu(from, to) },
                        onSwapTools = { i1, i2 -> viewModel.swapToolsInMenu(i1, i2) },
                        onResetTools = { viewModel.resetToolMenu() },
                        activeToolbarToolIds = uiState.activeToolbarToolIds,
                        availableToolbarToolIds = uiState.availableToolbarToolIds,
                        onRemoveToolbarTool = { viewModel.removeToolFromToolbar(it) },
                        onAddToolbarTool = { viewModel.addToolToToolbar(it) },
                        onMoveToolbarTool = { from, to -> viewModel.moveToolInToolbar(from, to) },
                        onResetToolbar = { viewModel.resetToolbar() },
                        toolbarPosition = uiState.toolbarPosition,
                        onToolbarPositionChange = { viewModel.setToolbarPosition(it) },
                        showNavBarLabels = uiState.showNavBarLabels,
                        onToggleNavBarLabels = { viewModel.setShowNavBarLabels(it) },
                        showContextualRefresh = uiState.showContextualRefresh,
                        onToggleContextualRefresh = { viewModel.setShowContextualRefresh(it) },
                        showTabCounterBadge = uiState.showTabCounterBadge,
                        onToggleTabCounterBadge = { viewModel.setShowTabCounterBadge(it) },
                        alwaysShowForwardButton = uiState.alwaysShowForwardButton,
                        onToggleAlwaysShowForward = { viewModel.setAlwaysShowForwardButton(it) },
                        onOpenBookmarks = {
                            viewModel.closeSettingsScreen()
                            viewModel.openBookmarkScreen()
                        },
                        uiGradientId = uiState.uiGradientId,
                        onSelectUiGradient = { viewModel.setUiGradient(it) },
                        wallpaperMode = uiState.wallpaperMode,
                        wallpaperStyle = uiState.wallpaperStyle,
                        onSelectWallpaper = { mode, style -> viewModel.setHomeWallpaper(mode, style) },
                        customPrimaryHex = uiState.customPrimaryHex,
                        customIconBgHex = uiState.customIconBgHex,
                        isDualColorActive = uiState.isDualColorActive,
                        onSelectNormalColor = { viewModel.setSingleAppColor(it) },
                        onSelectDualColor = { dark, light -> viewModel.setDualAppColor(dark, light) },
                        onResetColor = { viewModel.resetAppColor() },
                        initialSubPage = uiState.initialSettingsPage,
                        blockerState = blockerState,
                        onToggleAdBlocker = { viewModel.setAdBlockerEnabled(it) },
                        onSelectAdBlockerMode = { viewModel.setAdBlockerMode(it) },
                        onToggleTrackerBlocker = { viewModel.setTrackerBlockerEnabled(it) },
                        onToggleMalwareBlocker = { viewModel.setMalwareBlockerEnabled(it) },
                        onTogglePopupBlocker = { viewModel.setPopupBlockerEnabled(it) },
                        onToggleAutoUpdateFilters = { viewModel.setAutoUpdateFilters(it) },
                        onToggleUseAllFilterLists = { viewModel.setUseAllFilterLists(it) },
                        onImportCustomFilterList = { uri, cat -> viewModel.importCustomFilterList(applicationContext, uri, cat) },
                        onToggleCustomFilterList = { id, enabled -> viewModel.setCustomFilterListEnabled(id, enabled) },
                        onRemoveCustomFilterList = { id -> viewModel.removeCustomFilterList(id) },
                        onSyncBlockerFilters = { viewModel.syncBlockerFilters() },
                        onResetBlockerCounters = { viewModel.resetBlockerCounters() },
                        onClearAllHistory = { viewModel.performClearBrowsingData(clearHistory = true, clearCookies = true, clearCache = true) },
                        forceDarkWeb = uiState.forceDarkWeb,
                        onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
                        javaScriptEnabled = uiState.javaScriptEnabled,
                        onToggleJavaScript = { viewModel.setJavaScriptEnabled(it) },
                        blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                        onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
                        isDesktopSite = uiState.isDesktopSite,
                        onToggleDesktopSite = { viewModel.setDesktopSite(it) },
                        webTextZoomPercent = uiState.webTextZoomPercent,
                        onWebTextZoomChange = { viewModel.setWebTextZoom(it) },
                        forceEnableZoom = uiState.forceEnableZoom,
                        onToggleForceEnableZoom = { viewModel.setForceEnableZoom(it) },
                        safeBrowsingEnabled = uiState.safeBrowsingEnabled,
                        onToggleSafeBrowsing = { viewModel.setSafeBrowsingEnabled(it) },
                        httpsOnlyMode = uiState.httpsOnlyMode,
                        onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                        webViewEngineInfo = webViewEngineInfo,
                        onDownloadDirectApk = { apkUrl, fileName ->
                            viewModel.startWebDownload(
                                url = apkUrl,
                                contentDisposition = "attachment; filename=\"$fileName\"",
                                mimeType = "application/vnd.android.package-archive"
                            )
                            viewModel.closeSettingsScreen()
                            viewModel.openDownloadScreen()
                        }
                    )
                } else if (uiState.showHistoryScreen) {
                    HistoryScreen(
                        historyItems = uiState.historyItems,
                        onNavigateToUrl = { url, title ->
                            viewModel.navigateToUrl(url, title)
                        },
                        onDeleteHistory = { ids ->
                            viewModel.deleteHistory(ids)
                        },
                        onClose = { viewModel.closeHistoryScreen() },
                        onAddToBookmarks = { title, url ->
                            viewModel.addBookmark(title, url)
                        },
                        onAddToSpeedDial = { title, url ->
                            viewModel.addBookmarkToSpeedDial(
                                com.example.model.BookmarkItem(
                                    id = java.util.UUID.randomUUID().toString(),
                                    title = title,
                                    url = url
                                )
                            )
                        },
                        isIncognitoMode = uiState.isIncognitoMode
                    )
                } else if (uiState.showDownloadScreen) {
                    DownloadScreen(
                        downloadItems = uiState.downloadItems,
                        onPauseOrResume = { viewModel.pauseOrResumeDownload(it) },
                        onDeleteDownload = { viewModel.deleteDownload(it) },
                        onPauseAll = { viewModel.pauseAllDownloads() },
                        onResumeAll = { viewModel.resumeAllDownloads() },
                        onClearCompleted = { viewModel.clearCompletedDownloads() },
                        onClearAllDownloads = { viewModel.clearAllDownloads() },
                        onOpenDownload = { item -> viewModel.openDownloadedFile(this@MainActivity, item) },
                        onRetryDownload = { viewModel.retryDownload(it) },
                        onOpenSettings = {
                            viewModel.closeDownloadScreen()
                            viewModel.openSettingsScreen()
                        },
                        onClose = { viewModel.closeDownloadScreen() }
                    )
                } else if (uiState.showBookmarkScreen) {
                    BookmarkScreen(
                        bookmarks = uiState.bookmarks,
                        folders = uiState.bookmarkFolders,
                        selectedFolderId = uiState.selectedBookmarkFolderId,
                        onSelectFolder = { viewModel.selectBookmarkFolder(it) },
                        onCreateFolder = { name, color -> viewModel.createBookmarkFolder(name, color) },
                        onDeleteFolder = { viewModel.deleteBookmarkFolder(it) },
                        onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
                        onDeleteBookmarks = { viewModel.deleteBookmarks(it) },
                        onAddToSpeedDial = { viewModel.addBookmarkToSpeedDial(it) },
                        onAddBookmark = { title, url, fId, fName -> viewModel.addBookmark(title, url, fId, fName) },
                        onEditBookmark = { item -> viewModel.openEditBookmarkDialog(item) },
                        onMoveBookmark = { bmId, fId, fName -> viewModel.moveBookmarkToFolder(bmId, fId, fName) },
                        onImportBookmarks = { data, fId, fName -> viewModel.importBookmarks(data, fId, fName) },
                        onExportJson = { viewModel.exportBookmarksAsJson() },
                        onExportHtml = { viewModel.exportBookmarksAsHtml() },
                        onClose = { viewModel.closeBookmarkScreen() },
                        isIncognitoMode = uiState.isIncognitoMode
                    )
                } else {
                    val appTheme = LocalAppTheme.current
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (appTheme.uiGradientBrush != null) {
                                    Modifier.background(appTheme.uiGradientBrush!!)
                                } else {
                                    Modifier
                                }
                            ),
                        containerColor = if (appTheme.uiGradientColors != null) Color.Transparent else MaterialTheme.colorScheme.background,
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        topBar = {
                            if (!uiState.isFullScreenMode && uiState.toolbarPosition == "Top") {
                                BottomToolbar(
                                    canGoBack = uiState.canGoBack,
                                    canGoForward = uiState.canGoForward,
                                    tabsCount = if (uiState.isIncognitoMode) uiState.incognitoTabs.size else uiState.tabs.size,
                                    onBackClick = { viewModel.goBack() },
                                    onForwardClick = { viewModel.goForward() },
                                    onHomeClick = { viewModel.goHome() },
                                    onTabsClick = { viewModel.toggleTabsSheet() },
                                    onMenuClick = { viewModel.openMenuSheet() },
                                    toolbarToolIds = uiState.activeToolbarToolIds,
                                    onHistoryClick = { viewModel.openHistoryScreen() },
                                    onDownloadsClick = { viewModel.openDownloadScreen() },
                                    onBookmarksClick = { viewModel.openBookmarkScreen() },
                                    onNewTabClick = { viewModel.addNewTab() },
                                    onShareClick = { viewModel.executeBrowserTool("share") },
                                    onDarkModeClick = { viewModel.executeBrowserTool("dark_mode") },
                                    onOtherToolClick = { toolId -> viewModel.executeBrowserTool(toolId) },
                                    isViewingWeb = uiState.isViewingWeb,
                                    isPageLoading = uiState.isPageLoading,
                                    onRefreshClick = { viewModel.reloadOrStopCurrentPage() },
                                    showLabels = uiState.showNavBarLabels,
                                    showContextualRefresh = uiState.showContextualRefresh,
                                    showTabCounterBadge = uiState.showTabCounterBadge,
                                    alwaysShowForwardButton = uiState.alwaysShowForwardButton,
                                    isTopPlacement = true,
                                    onCustomizeToolbarClick = { viewModel.openToolbarCustomizeSheet() }
                                )
                            }
                        },
                        bottomBar = {
                            if (!uiState.isFullScreenMode && uiState.toolbarPosition != "Top") {
                                BottomToolbar(
                                    canGoBack = uiState.canGoBack,
                                    canGoForward = uiState.canGoForward,
                                    tabsCount = if (uiState.isIncognitoMode) uiState.incognitoTabs.size else uiState.tabs.size,
                                    onBackClick = { viewModel.goBack() },
                                    onForwardClick = { viewModel.goForward() },
                                    onHomeClick = { viewModel.goHome() },
                                    onTabsClick = { viewModel.toggleTabsSheet() },
                                    onMenuClick = { viewModel.openMenuSheet() },
                                    toolbarToolIds = uiState.activeToolbarToolIds,
                                    onHistoryClick = { viewModel.openHistoryScreen() },
                                    onDownloadsClick = { viewModel.openDownloadScreen() },
                                    onBookmarksClick = { viewModel.openBookmarkScreen() },
                                    onNewTabClick = { viewModel.addNewTab() },
                                    onShareClick = { viewModel.executeBrowserTool("share") },
                                    onDarkModeClick = { viewModel.executeBrowserTool("dark_mode") },
                                    onOtherToolClick = { toolId -> viewModel.executeBrowserTool(toolId) },
                                    isViewingWeb = uiState.isViewingWeb,
                                    isPageLoading = uiState.isPageLoading,
                                    onRefreshClick = { viewModel.reloadOrStopCurrentPage() },
                                    showLabels = uiState.showNavBarLabels,
                                    showContextualRefresh = uiState.showContextualRefresh,
                                    showTabCounterBadge = uiState.showTabCounterBadge,
                                    alwaysShowForwardButton = uiState.alwaysShowForwardButton,
                                    isTopPlacement = false,
                                    onCustomizeToolbarClick = { viewModel.openToolbarCustomizeSheet() }
                                )
                            }
                        }
                    ) { innerPadding ->
                        val isTopToolbar = !uiState.isFullScreenMode && uiState.toolbarPosition == "Top"
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    top = innerPadding.calculateTopPadding(),
                                    bottom = innerPadding.calculateBottomPadding()
                                )
                                .then(
                                    if (isTopToolbar) Modifier.navigationBarsPadding() else Modifier
                                )
                                .consumeWindowInsets(innerPadding)
                        ) {
                            if (uiState.isViewingWeb) {
                                val effectiveDarkWeb = isDarkTheme || uiState.forceDarkWeb
                                val runtimeConfig = WebViewRuntimeConfig(
                                    isDesktopSite = uiState.isDesktopSite,
                                    isDarkWeb = effectiveDarkWeb,
                                    textZoomPercent = uiState.webTextZoomPercent,
                                    javaScriptEnabled = uiState.javaScriptEnabled,
                                    acceptCookies = uiState.acceptCookies,
                                    blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                                    safeBrowsingEnabled = uiState.safeBrowsingEnabled,
                                    isIncognito = uiState.isIncognitoMode,
                                    forceEnableZoom = uiState.forceEnableZoom
                                )
                                BrowserScreen(
                                    url = uiState.currentUrl,
                                    onUrlChange = { newUrl ->
                                        viewModel.updateSearchInput(newUrl)
                                    },
                                    onClose = { viewModel.goHome() },
                                    applyStatusBarPadding = !isTopToolbar && !uiState.isFullScreenMode,
                                    tabId = uiState.activeTabId,
                                    defaultSearchEngine = uiState.defaultSearchEngine,
                                    httpsOnlyMode = uiState.httpsOnlyMode,
                                    webViewConfig = runtimeConfig,
                                    blockerState = blockerState,
                                    webViewCommands = viewModel.webViewCommands,
                                    showFindInPage = uiState.showFindInPage,
                                    onSetFindInPage = { viewModel.setFindInPageVisible(it) },
                                    showZoomBar = uiState.showZoomBar,
                                    onZoomChange = { viewModel.setWebTextZoom(it) },
                                    onDismissZoomBar = { viewModel.dismissZoomBar() },
                                    isFullScreenMode = uiState.isFullScreenMode,
                                    onExitFullScreen = { viewModel.setFullScreenMode(false) },
                                    isReaderModeActive = uiState.isReaderModeActive,
                                    readerArticle = uiState.readerArticle,
                                    onReaderContentExtracted = { viewModel.onReaderContentExtracted(it) },
                                    onCloseReaderMode = { viewModel.closeReaderMode() },
                                    onHtmlSourceExtracted = { viewModel.onHtmlSourceExtracted(it) },
                                    onOfflinePageSaved = { viewModel.onOfflinePageSaved(applicationContext, it) },
                                    onScreenshotCaptured = { viewModel.onScreenshotCaptured(it) },
                                    onNavigationStateChanged = { navUrl, navTitle, back, forward ->
                                        viewModel.updateWebNavigationState(navUrl, navTitle, back, forward)
                                    },
                                    onDownloadTriggered = { fileName, dlUrl, totalBytes, ext ->
                                        viewModel.addDownloadItem(fileName, dlUrl, totalBytes, ext)
                                    },
                                    onWebDownloadRequested = { dlUrl, userAgent, contentDisposition, mimetype, contentLength ->
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !BrowserDownloadManager.canPostNotifications(this@MainActivity)
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        viewModel.startWebDownload(
                                            url = dlUrl,
                                            userAgent = userAgent,
                                            contentDisposition = contentDisposition,
                                            mimeType = mimetype,
                                            contentLength = contentLength
                                        )
                                    },
                                    onOpenAdBlockerSettings = {
                                        viewModel.openSettingsScreen(com.example.ui.SettingsMenuPage.ADS_BLOCKER)
                                    },
                                    onPageVisited = { visitedUrl, title ->
                                        viewModel.recordWebVisit(visitedUrl, title)
                                    },
                                    isCurrentPageBookmarked = uiState.bookmarks.any {
                                        it.url.equals(uiState.searchInput.ifBlank { uiState.currentUrl }.trim(), ignoreCase = true)
                                    },
                                    onAddToBookmarks = { title, url ->
                                        viewModel.addBookmark(title, url)
                                    },
                                    onRemoveBookmark = { url ->
                                        viewModel.removeBookmarkByUrl(url)
                                    },
                                    onOpenBookmarks = {
                                        viewModel.openBookmarkScreen()
                                    },
                                    onAddToSpeedDial = { title, url ->
                                        viewModel.addBookmarkToSpeedDial(
                                            com.example.model.BookmarkItem(
                                                id = java.util.UUID.randomUUID().toString(),
                                                title = title,
                                                url = url
                                            )
                                        )
                                    },
                                    onLoadingChanged = { loading ->
                                        viewModel.setPageLoading(loading)
                                    },
                                    onTabPreviewCaptured = { capturedTabId, preview ->
                                        viewModel.updateTabPreview(capturedTabId, preview)
                                    }
                                )
                            } else {
                                HomeScreen(
                                    searchQuery = uiState.searchInput,
                                    speedDials = uiState.speedDials,
                                    bookmarks = uiState.bookmarks.filter { it.showOnHomeScreen },
                                    onSearchQueryChange = { viewModel.updateSearchInput(it) },
                                    onSearchSubmit = { viewModel.submitSearch(it) },
                                    onSpeedDialClick = { item ->
                                        viewModel.navigateToUrl(item.url, item.title)
                                    },
                                    onAddSpeedDialClick = { viewModel.openAddSpeedDialDialog() },
                                    onEditSpeedDial = { item -> viewModel.openEditSpeedDialDialog(item) },
                                    onRemoveSpeedDial = { id -> viewModel.removeSpeedDial(id) },
                                    onBookmarkClick = { item ->
                                        viewModel.navigateToUrl(item.url, item.title)
                                    },
                                    onAddBookmarkClick = { viewModel.openAddBookmarkDialog() },
                                    onEditBookmark = { item -> viewModel.openEditBookmarkDialog(item) },
                                    onDeleteBookmark = { id -> viewModel.removeBookmark(id) },
                                    onRemoveBookmark = { id -> viewModel.removeBookmarkFromHomeScreen(id) },
                                    recentHistory = uiState.historyItems,
                                    onHistoryItemClick = { item -> viewModel.navigateToUrl(item.url, item.title) },
                                    onOpenBookmarkMenu = { viewModel.openBookmarkScreen() },
                                    onOpenHistory = { viewModel.openHistoryScreen() },
                                    onOpenDownloads = { viewModel.openDownloadScreen() },
                                    onOpenSettings = { viewModel.openSettingsScreen() },
                                    isIncognito = uiState.isIncognitoMode,
                                    onExitIncognito = { viewModel.exitIncognitoSession() },
                                    defaultSearchEngine = uiState.defaultSearchEngine,
                                    httpsOnlyMode = uiState.httpsOnlyMode,
                                    onVoiceSearchClick = { viewModel.executeBrowserTool("voice_search") },
                                    onQrScanClick = { viewModel.executeBrowserTool("qr_code") },
                                    applyStatusBarPadding = !isTopToolbar && !uiState.isFullScreenMode
                                )
                            }

                            // 11. Tabs Menu anchored directly above bottom toolbar (toolbar always visible)
                            if (uiState.showTabsSheet) {
                                TabsBottomSheet(
                                    tabs = uiState.tabs,
                                    incognitoTabs = uiState.incognitoTabs,
                                    isIncognitoMode = uiState.isIncognitoMode,
                                    activeTabId = uiState.activeTabId,
                                    showClosedTabPopup = uiState.showClosedTabPopup,
                                    onSelectTab = { viewModel.selectTab(it) },
                                    onCloseTab = { viewModel.closeTab(it) },
                                    onNewTab = { isIncog -> viewModel.addNewTab(isIncog) },
                                    onToggleIncognito = { isIncog -> viewModel.setIncognitoMode(isIncog) },
                                    onUndoCloseTab = { viewModel.undoCloseTab() },
                                    onDismissClosedTabPopup = { viewModel.dismissClosedTabPopup() },
                                    onDismiss = { viewModel.closeTabsSheet() },
                                    isDarkTheme = isDarkTheme,
                                    isDesktopSite = uiState.isDesktopSite,
                                    onToggleDesktopSite = { viewModel.executeBrowserTool("desktop") },
                                    onCloseAllTabs = { viewModel.closeAllTabs(uiState.isIncognitoMode) },
                                    onCloseOtherTabs = { viewModel.closeOtherTabs(uiState.activeTabId, uiState.isIncognitoMode) },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        // Add Speed Dial Dialog
                        if (uiState.showAddSpeedDialDialog) {
                            AddSpeedDialDialog(
                                onDismiss = { viewModel.closeAddSpeedDialDialog() },
                                onConfirm = { title, url ->
                                    viewModel.addSpeedDial(title, url)
                                }
                            )
                        }

                        // Edit Speed Dial Dialog (with Name and Website boxes)
                        uiState.editingSpeedDialItem?.let { editingItem ->
                            EditSpeedDialDialog(
                                item = editingItem,
                                onDismiss = { viewModel.closeEditSpeedDialDialog() },
                                onConfirm = { name, website ->
                                    viewModel.updateSpeedDial(editingItem.id, name, website)
                                }
                            )
                        }

                        // Add Bookmark Dialog
                        if (uiState.showAddBookmarkDialog) {
                            AddBookmarkDialog(
                                onDismiss = { viewModel.closeAddBookmarkDialog() },
                                onConfirm = { title, url ->
                                    viewModel.addBookmark(title, url)
                                }
                            )
                        }

                        // Edit Bookmark Dialog (with Name and Website boxes)
                        uiState.editingBookmarkItem?.let { editingItem ->
                            EditBookmarkDialog(
                                item = editingItem,
                                onDismiss = { viewModel.closeEditBookmarkDialog() },
                                onConfirm = { name, website ->
                                    viewModel.updateBookmark(editingItem.id, name, website)
                                }
                            )
                        }

                        // Menu Bottom Sheet (Tool Menu)
                        if (uiState.showMenuSheet) {
                            MenuBottomSheet(
                                themeMode = uiState.themeMode,
                                onThemeModeChange = { viewModel.setThemeMode(it) },
                                onAddBookmark = {
                                    viewModel.closeMenuSheet()
                                    viewModel.openAddBookmarkDialog()
                                },
                                onAddSpeedDial = {
                                    viewModel.closeMenuSheet()
                                    viewModel.openAddSpeedDialDialog()
                                },
                                onCloseApp = {
                                    viewModel.closeMenuSheet()
                                    finish()
                                },
                                onOpenSettings = {
                                    viewModel.openSettingsScreen()
                                },
                                onOpenHistory = {
                                    viewModel.openHistoryScreen()
                                },
                                onOpenDownloads = {
                                    viewModel.openDownloadScreen()
                                },
                                onOpenBookmarks = {
                                    viewModel.openBookmarkScreen()
                                },
                                onOpenAdBlockerSettings = {
                                    viewModel.openSettingsScreen(com.example.ui.SettingsMenuPage.ADS_BLOCKER)
                                },
                                onClearBrowsingData = {
                                    viewModel.performClearBrowsingData(clearHistory = true, clearCookies = true, clearCache = true)
                                },
                                onExecuteTool = { toolId ->
                                    viewModel.executeBrowserTool(toolId)
                                },
                                isDesktopSite = uiState.isDesktopSite,
                                isIncognitoMode = uiState.isIncognitoMode,
                                isFullScreenMode = uiState.isFullScreenMode,
                                isBlueLightFilterEnabled = uiState.isBlueLightFilterEnabled,
                                isReaderModeActive = uiState.isReaderModeActive,
                                webTextZoomPercent = uiState.webTextZoomPercent,
                                adBlockerEnabled = blockerState.anyBlockerEnabled,
                                activeToolIds = uiState.activeToolMenuIds,
                                currentUrl = uiState.currentUrl,
                                onCustomizeToolbar = { viewModel.openToolbarCustomizeSheet() },
                                onDismiss = { viewModel.closeMenuSheet() }
                            )
                        }

                        if (uiState.showToolbarCustomizeSheet) {
                            NavigationBarCustomizeSheet(
                                activeToolIds = uiState.activeToolbarToolIds,
                                availableToolIds = uiState.availableToolbarToolIds,
                                showLabels = uiState.showNavBarLabels,
                                showContextualRefresh = uiState.showContextualRefresh,
                                showTabCounterBadge = uiState.showTabCounterBadge,
                                alwaysShowForward = uiState.alwaysShowForwardButton,
                                toolbarPosition = uiState.toolbarPosition,
                                onMoveTool = { from, to -> viewModel.moveToolInToolbar(from, to) },
                                onRemoveTool = { viewModel.removeToolFromToolbar(it) },
                                onAddTool = { viewModel.addToolToToolbar(it) },
                                onToggleLabels = { viewModel.setShowNavBarLabels(it) },
                                onToggleContextualRefresh = { viewModel.setShowContextualRefresh(it) },
                                onToggleTabCounterBadge = { viewModel.setShowTabCounterBadge(it) },
                                onToggleAlwaysShowForward = { viewModel.setAlwaysShowForwardButton(it) },
                                onSelectPosition = { viewModel.setToolbarPosition(it) },
                                onReset = { viewModel.resetToolbar() },
                                onDismiss = { viewModel.closeToolbarCustomizeSheet() }
                            )
                        }

                        // Tool Dialogs & Overlays mapped across the browser
                        if (uiState.showViewSourceDialog) {
                            ViewSourceDialog(
                                url = uiState.currentUrl,
                                htmlSource = uiState.pageHtmlSource,
                                onDismiss = { viewModel.dismissViewSourceDialog() }
                            )
                        }

                        if (uiState.showTranslateDialog) {
                            TranslateLanguageDialog(
                                currentUrl = uiState.currentUrl,
                                onSelectLanguage = { langCode -> viewModel.translateCurrentPage(langCode) },
                                onDismiss = { viewModel.dismissTranslateDialog() }
                            )
                        }

                        if (uiState.showCookieManagerDialog) {
                            CookiesPermissionsDialog(
                                currentUrl = uiState.currentUrl,
                                acceptCookies = uiState.acceptCookies,
                                blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                                onToggleAcceptCookies = { viewModel.setAcceptCookies(it) },
                                onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
                                onClearAllCookies = {
                                    viewModel.performClearBrowsingData(clearHistory = false, clearCookies = true, clearCache = false)
                                },
                                onDismiss = { viewModel.dismissCookieManagerDialog() }
                            )
                        }

                        if (uiState.showOfflinePagesDialog) {
                            OfflinePagesDialog(
                                offlinePages = uiState.offlinePages,
                                canSaveCurrentPage = uiState.isViewingWeb,
                                onSaveCurrentPage = { viewModel.requestSaveCurrentPageOffline() },
                                onOpenOfflinePage = { item -> viewModel.openOfflinePage(item) },
                                onDeleteOfflinePage = { id -> viewModel.deleteOfflinePage(applicationContext, id) },
                                onDismiss = { viewModel.dismissOfflinePagesDialog() }
                            )
                        }

                        if (uiState.showQrScannerDialog) {
                            QrScannerDialog(
                                onLaunchExternalScanner = {
                                    val scanIntent = Intent("com.google.zxing.client.android.SCAN")
                                    runCatching {
                                        qrLauncher.launch(scanIntent)
                                    }.onFailure {
                                        viewModel.postStatusNotice("No scanner app found; paste or enter URL below")
                                    }
                                },
                                onOpenUrl = { input -> viewModel.submitSearch(input) },
                                onDismiss = { viewModel.dismissQrScannerDialog() }
                            )
                        }

                        if (uiState.showClearDataDialog) {
                            ClearBrowsingDataDialog(
                                onConfirmClear = { h, c, cache ->
                                    viewModel.performClearBrowsingData(h, c, cache)
                                },
                                onDismiss = { viewModel.dismissClearDataDialog() }
                            )
                        }

                        uiState.capturedScreenshot?.let { shot ->
                            ScreenshotPreviewDialog(
                                result = shot,
                                onDismiss = { viewModel.dismissScreenshotPreview() }
                            )
                        }

                        if (uiState.showVoiceSearchDialog) {
                            VoiceSearchFallbackDialog(
                                onSearch = { query -> viewModel.submitSearch(query) },
                                onDismiss = { viewModel.setVoiceSearchFallbackVisible(false) }
                            )
                        }
                    }
                }
                if (uiState.isBlueLightFilterEnabled) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x2EFF9800))
                    )
                }
            }
        }
    }
}
