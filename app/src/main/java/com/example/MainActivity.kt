package com.example

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.blocker.ContentBlockerEngine
import com.example.dns.CustomDnsStore
import com.example.network.SearchSettingsStore
import com.example.model.BookmarkItem
import com.example.ui.BookmarkScreen
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.DownloadScreen
import com.example.ui.HistoryScreen
import com.example.ui.HomeScreen
import com.example.ui.PrivacyDashboardScreen
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.AddBookmarkDialog
import com.example.ui.components.AddSpeedDialDialog
import com.example.ui.components.BottomToolbar
import com.example.ui.components.EditBookmarkDialog
import com.example.ui.components.EditSpeedDialDialog
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.TabBarOverlay
import com.example.ui.components.TabsBottomSheet
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import com.example.webview.BrowserTabInstanceRegistry
import com.example.webview.LocalBrowserInstanceRegistry
import com.example.webview.SystemWebViewEngine
import java.util.UUID

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private val tabRegistry = BrowserTabInstanceRegistry()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SystemWebViewEngine.warmUpSystemWebView(applicationContext)
        ContentBlockerEngine.init(applicationContext)
        CustomDnsStore.init(applicationContext)
        SearchSettingsStore.init(applicationContext)
        viewModel.attachPersistence(applicationContext)
        viewModel.loadPersistedDnsSettings()
        viewModel.loadPersistedSearchSettings()
        viewModel.setAdBlockEnabled(ContentBlockerEngine.state.value.adBlockerEnabled)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.tabs, uiState.incognitoTabs, uiState.lastClosedTab) {
                val keepIds = uiState.tabs.map { it.id }.toSet() +
                    uiState.incognitoTabs.map { it.id }.toSet() +
                    setOfNotNull(uiState.lastClosedTab?.takeIf { !it.isIncognito }?.id)
                val incogClear = setOfNotNull(uiState.lastClosedTab?.takeIf { it.isIncognito }?.id)
                tabRegistry.reconcile(
                    context = applicationContext,
                    keepTabIds = keepIds,
                    incognitoClearIds = incogClear
                )
            }

            LaunchedEffect(uiState.showTabsSheet, uiState.activeTabId) {
                if (uiState.showTabsSheet && uiState.activeTabId.isNotBlank()) {
                    val holder = tabRegistry.get(uiState.activeTabId)
                    if (holder != null && holder.hasPageCommitted && holder.pageError == null) {
                        SystemWebViewEngine.captureTabPreviewBitmap(holder.webView)?.let { bmp ->
                            viewModel.updateTabPreview(uiState.activeTabId, bmp)
                        }
                    }
                }
            }

            CompositionLocalProvider(LocalBrowserInstanceRegistry provides tabRegistry) {
            val isDarkTheme = when (uiState.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.LIGHT -> false
            }

            fun handleToolAction(toolId: String) {
                viewModel.closeMenuSheet()
                when (toolId) {
                    "history" -> viewModel.openHistoryScreen()
                    "downloads" -> viewModel.openDownloadScreen()
                    "bookmarks", "offline" -> viewModel.openBookmarkScreen()
                    "new_tab" -> viewModel.addNewTab()
                    "home" -> viewModel.goHome()
                    "desktop" -> {
                        viewModel.toggleDesktopMode()
                        Toast.makeText(this, if (!uiState.desktopMode) "Desktop site enabled" else "Mobile site enabled", Toast.LENGTH_SHORT).show()
                    }
                    "incognito" -> {
                        val next = !uiState.isIncognitoMode
                        if (next && uiState.incognitoTabs.isEmpty()) viewModel.addNewTab(true) else viewModel.setIncognitoMode(next)
                    }
                    "ad_block" -> {
                        val next = !uiState.adBlockEnabled
                        ContentBlockerEngine.setAdBlockerEnabled(next)
                        viewModel.setAdBlockEnabled(next)
                        Toast.makeText(this, if (next) "Ad Blocker enabled" else "Ad Blocker paused", Toast.LENGTH_SHORT).show()
                    }
                    "privacy_dashboard" -> viewModel.openPrivacyDashboardScreen()
                    "full_screen" -> viewModel.toggleFullscreen()
                    "find" -> {
                        if (uiState.isViewingWeb) viewModel.requestFindInPage(true)
                        else Toast.makeText(this, "Open a web page to find text", Toast.LENGTH_SHORT).show()
                    }
                    "clear_data" -> {
                        viewModel.clearBrowsingData()
                        Toast.makeText(this, "Cache & browsing history cleared", Toast.LENGTH_SHORT).show()
                    }
                    "dark_mode" -> {
                        val nextMode = when (uiState.themeMode) {
                            ThemeMode.LIGHT -> ThemeMode.DARK
                            ThemeMode.DARK -> ThemeMode.AMOLED
                            ThemeMode.AMOLED -> ThemeMode.LIGHT
                            ThemeMode.SYSTEM -> if (isDarkTheme) ThemeMode.LIGHT else ThemeMode.DARK
                        }
                        viewModel.setThemeMode(nextMode)
                    }
                    "night_light" -> {
                        val nextDark = !uiState.forceDarkWeb
                        viewModel.setForceDarkWeb(nextDark)
                        Toast.makeText(this, if (nextDark) "Force dark web enabled" else "Force dark web disabled", Toast.LENGTH_SHORT).show()
                    }
                    "reader" -> {
                        if (uiState.isViewingWeb) viewModel.toggleReaderMode()
                        else Toast.makeText(this, "Open an article to use Reader mode", Toast.LENGTH_SHORT).show()
                    }
                    "zoom" -> {
                        val nextZoom = viewModel.cycleTextZoomPercent()
                        Toast.makeText(this, "Text zoom: $nextZoom%", Toast.LENGTH_SHORT).show()
                    }
                    "cookie" -> {
                        viewModel.setBlockThirdPartyCookies(!uiState.blockThirdPartyCookies)
                        Toast.makeText(this, if (!uiState.blockThirdPartyCookies) "3rd-party cookies blocked" else "3rd-party cookies allowed", Toast.LENGTH_SHORT).show()
                    }
                    "share" -> {
                        SystemWebViewEngine.sharePageUrl(
                            context = this,
                            title = uiState.webPageTitle,
                            url = uiState.currentUrl.ifBlank { "https://www.google.com" }
                        )
                    }
                    "translate" -> {
                        val translated = SystemWebViewEngine.buildTranslateUrl(uiState.currentUrl, "en")
                        if (translated.isNotBlank()) {
                            viewModel.navigateToUrl(translated, "Translate")
                        } else {
                            Toast.makeText(this, "Open a web page to translate", Toast.LENGTH_SHORT).show()
                        }
                    }
                    "print" -> {
                        if (uiState.isViewingWeb) viewModel.requestPrintPage()
                        else Toast.makeText(this, "Open a web page to save as PDF", Toast.LENGTH_SHORT).show()
                    }
                    "view_source" -> {
                        if (uiState.currentUrl.isNotBlank()) {
                            viewModel.navigateToUrl("view-source:${uiState.currentUrl}", "Page Source")
                        } else {
                            Toast.makeText(this, "Open a web page to view source", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()

            val isSecondaryScreenOpen = uiState.showSettingsScreen ||
                uiState.showPrivacyDashboardScreen ||
                uiState.showHistoryScreen ||
                uiState.showDownloadScreen ||
                uiState.showBookmarkScreen

            BrowsonTheme(
                themeMode = uiState.themeMode,
                materialDesignUi = uiState.materialDesignUi,
                reduceAnimations = uiState.reduceAnimations,
                animationScale = uiState.animationScale,
                uiGradientId = uiState.uiGradientId,
                wallpaperMode = uiState.wallpaperMode,
                wallpaperStyle = uiState.wallpaperStyle,
                customPrimaryHex = uiState.customPrimaryHex,
                customIconBgHex = uiState.customIconBgHex,
                useTopBarForStatusBar = isSecondaryScreenOpen
            ) {
                when {
                    uiState.showSettingsScreen -> SettingsScreen(
                        uiState = uiState,
                        onBack = { viewModel.closeSettingsScreen() },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onToggleMaterialDesignUi = { viewModel.setMaterialDesignUi(it) },
                        onToggleReduceAnimations = { viewModel.setReduceAnimations(it) },
                        onAnimationScaleChange = { viewModel.setAnimationScale(it) },
                        onDefaultSearchEngineChange = { viewModel.setDefaultSearchEngine(it) },
                        onToggleSearchSuggestions = { viewModel.setSearchSuggestionsEnabled(it) },
                        onToggleSpeedDialsOnHome = { viewModel.setShowSpeedDialsOnHome(it) },
                        onToggleBookmarksOnHome = { viewModel.setShowBookmarksOnHome(it) },
                        onToggleRecentOnHome = { viewModel.setShowRecentOnHome(it) },
                        onToggleHideBarsOnScroll = { viewModel.setHideBarsOnScroll(it) },
                        onRemoveTool = { viewModel.removeToolFromMenu(it) },
                        onAddTool = { viewModel.addToolToMenu(it) },
                        onMoveTool = { from, to -> viewModel.moveToolInMenu(from, to) },
                        onResetTools = { viewModel.resetToolMenu() },
                        onRemoveToolbarTool = { viewModel.removeToolFromToolbar(it) },
                        onAddToolbarTool = { viewModel.addToolToToolbar(it) },
                        onMoveToolbarTool = { from, to -> viewModel.moveToolInToolbar(from, to) },
                        onResetToolbar = { viewModel.resetToolbar() },
                        onOpenBookmarks = { viewModel.closeSettingsScreen(); viewModel.openBookmarkScreen() },
                        onOpenDownloads = { viewModel.closeSettingsScreen(); viewModel.openDownloadScreen() },
                        onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
                        onClearAllDownloads = { viewModel.clearAllDownloads() },
                        onSelectUiGradient = { viewModel.setUiGradient(it) },
                        onSelectWallpaper = { mode, style -> viewModel.setHomeWallpaper(mode, style) },
                        onSelectNormalColor = { viewModel.setSingleAppColor(it) },
                        onSelectDualColor = { dark, light -> viewModel.setDualAppColor(dark, light) },
                        onResetColor = { viewModel.resetAppColor() },
                        onToggleDesktopMode = { viewModel.setDesktopMode(it) },
                        onToggleJavaScript = { viewModel.setJavaScriptEnabled(it) },
                        onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
                        onToggleAdBlock = { enabled ->
                            ContentBlockerEngine.setAdBlockerEnabled(enabled)
                            viewModel.setAdBlockEnabled(enabled)
                        },
                        onDnsProviderChange = { viewModel.setDnsProvider(it) },
                        onToggleSafeBrowsing = { viewModel.setSafeBrowsingEnabled(it) },
                        onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
                        onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
                        onTextZoomChange = { viewModel.setTextZoomPercent(it) },
                        onToggleFullscreen = { viewModel.toggleFullscreen() },
                        onClearBrowsingData = { viewModel.clearBrowsingData() },
                        onResetAllSettings = {
                            ContentBlockerEngine.resetToDefaults()
                            viewModel.resetAllSettings()
                        },
                        onAddCustomDns = { name, address, forceDoh -> viewModel.addCustomDns(name, address, forceDoh) },
                        onSelectCustomDns = { viewModel.selectCustomDns(it) },
                        onRemoveCustomDns = { viewModel.removeCustomDns(it) },
                        initialSubPage = uiState.initialSettingsSubPage,
                        onOpenPrivacyDashboard = {
                            viewModel.closeSettingsScreen()
                            viewModel.openPrivacyDashboardScreen()
                        },
                        onResetPrivacyStats = { viewModel.resetPrivacyStats() },
                        onToggleTabBarOverlay = { viewModel.setTabBarOverlay(it) },
                        onSelectWebViewProfile = { viewModel.setWebViewProfile(it) }
                    )

                    uiState.showPrivacyDashboardScreen -> PrivacyDashboardScreen(
                        uiState = uiState,
                        blockerState = blockerState,
                        onToggleAdBlocker = { enabled ->
                            ContentBlockerEngine.setAdBlockerEnabled(enabled)
                            viewModel.setAdBlockEnabled(enabled)
                        },
                        onSelectAdBlockerMode = { mode ->
                            ContentBlockerEngine.setAdBlockerMode(mode)
                        },
                        onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
                        onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
                        onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
                        onSyncFiltersNow = { ContentBlockerEngine.syncFilterLists(forceRefresh = true) },
                        onResetStats = { viewModel.resetPrivacyStats() },
                        onOpenAdBlockerSettings = { viewModel.openSettingsScreen(SettingsMenuPage.ADS_BLOCKER) },
                        onOpenDnsSettings = { viewModel.openSettingsScreen(SettingsMenuPage.DNS) },
                        onClose = { viewModel.closePrivacyDashboardScreen() }
                    )

                    uiState.showHistoryScreen -> HistoryScreen(
                        historyItems = uiState.historyItems,
                        onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
                        onDeleteHistory = { viewModel.deleteHistory(it) },
                        onClose = { viewModel.closeHistoryScreen() },
                        onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
                        onAddToSpeedDial = { title, url ->
                            viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
                        },
                        onDeleteSince = { viewModel.deleteHistorySince(it) }
                    )

                    uiState.showDownloadScreen -> DownloadScreen(
                        downloadItems = uiState.downloadItems,
                        onPauseOrResume = { viewModel.pauseOrResumeDownload(it) },
                        onDeleteDownload = { viewModel.deleteDownload(it) },
                        onPauseAll = { viewModel.pauseAllDownloads() },
                        onResumeAll = { viewModel.resumeAllDownloads() },
                        onClearCompleted = { viewModel.clearCompletedDownloads() },
                        onClearAllDownloads = { viewModel.clearAllDownloads() },
                        onOpenSettings = { viewModel.closeDownloadScreen(); viewModel.openSettingsScreen() },
                        onClose = { viewModel.closeDownloadScreen() }
                    )

                    uiState.showBookmarkScreen -> BookmarkScreen(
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
                        onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
                        onMoveBookmark = { bmId, fId, fName -> viewModel.moveBookmarkToFolder(bmId, fId, fName) },
                        onImportBookmarks = { data, fId, fName -> viewModel.importBookmarks(data, fId, fName) },
                        onExportJson = { viewModel.exportBookmarksAsJson() },
                        onExportHtml = { viewModel.exportBookmarksAsHtml() },
                        onClose = { viewModel.closeBookmarkScreen() }
                    )

                    else -> {
                        val appTheme = LocalAppTheme.current
                        val showBottomToolbar = !uiState.isViewingWeb ||
                            (!uiState.isFullscreen && (!uiState.hideBarsOnScroll || uiState.areWebBarsVisible))
                        val barAnimMs = if (appTheme.animationScale <= 0f) 0 else (210 * appTheme.animationScale).toInt().coerceAtLeast(70)
                        val switchAnimMs = if (appTheme.animationScale <= 0f) 0 else (220 * appTheme.animationScale).toInt().coerceAtLeast(70)

                        Scaffold(
                            modifier = Modifier.fillMaxSize().let {
                                appTheme.uiGradientBrush?.let { brush -> it.background(brush) } ?: it
                            },
                            containerColor = if (appTheme.uiGradientColors != null) Color.Transparent else appTheme.background,
                            bottomBar = {
                                AnimatedVisibility(
                                    visible = showBottomToolbar,
                                    enter = slideInVertically(tween(barAnimMs)) { it } +
                                        expandVertically(tween(barAnimMs), expandFrom = Alignment.Bottom) +
                                        fadeIn(tween(barAnimMs)),
                                    exit = slideOutVertically(tween(barAnimMs)) { it } +
                                        shrinkVertically(tween(barAnimMs), shrinkTowards = Alignment.Bottom) +
                                        fadeOut(tween(barAnimMs))
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        AnimatedVisibility(visible = uiState.showTabBarOverlay) {
                                            TabBarOverlay(
                                                tabs = uiState.tabs,
                                                incognitoTabs = uiState.incognitoTabs,
                                                isIncognitoMode = uiState.isIncognitoMode,
                                                activeTabId = uiState.activeTabId,
                                                onSelectTab = { viewModel.selectTab(it) },
                                                onCloseTab = { viewModel.closeTab(it) },
                                                onNewTab = { viewModel.addNewTab(it) },
                                                onToggleIncognito = { viewModel.setIncognitoMode(it) },
                                                onOpenTabsSheet = { viewModel.openTabsSheet() },
                                                onDismissOverlay = { viewModel.setTabBarOverlay(false) }
                                            )
                                        }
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
                                            onToolAction = ::handleToolAction
                                        )
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Box(modifier = Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
                                AnimatedContent(
                                    targetState = uiState.isViewingWeb,
                                    transitionSpec = {
                                        fadeIn(tween(switchAnimMs)) togetherWith fadeOut(tween(switchAnimMs))
                                    },
                                    label = "home_web_transition"
                                ) { viewingWeb ->
                                    if (viewingWeb) {
                                        BrowserScreen(
                                            url = uiState.currentUrl,
                                            navigationTriggerId = uiState.navigationTriggerId,
                                            webCommand = uiState.webCommand,
                                            onWebCommandHandled = { viewModel.clearWebCommand() },
                                            defaultSearchEngine = uiState.defaultSearchEngine,
                                            desktopMode = uiState.desktopMode,
                                            javaScriptEnabled = uiState.javaScriptEnabled,
                                            blockThirdPartyCookies = uiState.blockThirdPartyCookies,
                                            adBlockEnabled = uiState.adBlockEnabled,
                                            dnsProvider = uiState.dnsProvider,
                                            customDnsServers = uiState.customDnsServers,
                                            activeCustomDns = uiState.activeCustomDns,
                                            safeBrowsingEnabled = uiState.safeBrowsingEnabled,
                                            httpsOnlyMode = uiState.httpsOnlyMode,
                                            isIncognitoMode = uiState.isIncognitoMode,
                                            forceDarkWeb = uiState.forceDarkWeb,
                                            readerModeActive = uiState.readerModeActive,
                                            textZoomPercent = uiState.textZoomPercent,
                                            isFullscreen = uiState.isFullscreen,
                                            findInPageRequested = uiState.findInPageRequested,
                                            onFindInPageHandled = { viewModel.requestFindInPage(false) },
                                            clearCacheTrigger = uiState.clearCacheTrigger,
                                            hideBarsOnScroll = uiState.hideBarsOnScroll,
                                            areBarsVisible = uiState.areWebBarsVisible,
                                            onBarsVisibilityChange = { viewModel.setWebBarsVisible(it) },
                                            adsBlockedCount = uiState.adsBlockedCount,
                                            dnsBlockedCount = uiState.dnsBlockedCount,
                                            lastResolvedHost = uiState.lastResolvedHost,
                                            lastResolvedIp = uiState.lastResolvedIp,
                                            lastDnsLatencyMs = uiState.lastDnsLatencyMs,
                                            onNavigationUpdate = { url, title, canBack, canFwd, record ->
                                                viewModel.onWebPageNavigated(url, title, canBack, canFwd, record)
                                            },
                                            onAdBlocked = { viewModel.incrementAdsBlocked() },
                                            onDnsBlocked = { viewModel.incrementDnsBlocked() },
                                            onHostResolved = { host, ip, latency -> viewModel.recordResolvedDns(host, ip, latency) },
                                            onToggleAdBlock = { enabled ->
                                                ContentBlockerEngine.setAdBlockerEnabled(enabled)
                                                viewModel.setAdBlockEnabled(enabled)
                                            },
                                            onDnsProviderChange = { viewModel.setDnsProvider(it) },
                                            onSelectCustomDns = { viewModel.selectCustomDns(it) },
                                            onDownloadStarted = { name, dlUrl, bytes, ext -> viewModel.addDownloadItem(name, dlUrl, bytes, ext) },
                                            onClose = { viewModel.goHome() },
                                            onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
                                            onAddToSpeedDial = { title, url ->
                                                 viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
                                             },
                                            activeTabId = uiState.activeTabId,
                                            capturePreviewSignal = uiState.showTabsSheet,
                                            onTabPreviewCaptured = { tabId, bmp -> viewModel.updateTabPreview(tabId, bmp) },
                                            searchSuggestionsEnabled = uiState.searchSuggestionsEnabled,
                                            searchSuggestions = uiState.searchSuggestions,
                                            onSuggestionQueryChange = { viewModel.requestSearchSuggestions(it) },
                                            onClearSuggestions = { viewModel.clearSearchSuggestions() },
                                            onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
                                            tabNavToken = uiState.tabNavTriggers[uiState.activeTabId] ?: 0L,
                                            webViewProfile = uiState.webViewProfile,
                                            onWebViewProfileChange = { viewModel.setWebViewProfile(it) },
                                            onTabNavigationUpdate = { tabId, u, t, canBack, canFwd, record ->
                                                viewModel.onTabPageNavigated(tabId, u, t, canBack, canFwd, record)
                                            },
                                            onOpenUrlInNewTab = { targetUrl, incognito ->
                                                viewModel.openUrlInNewTab(targetUrl, isIncognito = incognito)
                                            },
                                            onToggleDesktopMode = { viewModel.toggleDesktopMode() },
                                            onToggleReaderMode = { viewModel.toggleReaderMode() }
                                        )
                                    } else {
                                        HomeScreen(
                                            searchQuery = uiState.searchInput,
                                            speedDials = uiState.speedDials,
                                            bookmarks = uiState.bookmarks.filter { it.showOnHomeScreen },
                                            onSearchQueryChange = { viewModel.updateSearchInput(it) },
                                            onSearchSubmit = { viewModel.submitSearch(it) },
                                            onSpeedDialClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onEditSpeedDial = { viewModel.openEditSpeedDialDialog(it) },
                                            onRemoveSpeedDial = { viewModel.removeSpeedDial(it) },
                                            onBookmarkClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
                                            onDeleteBookmark = { viewModel.removeBookmark(it) },
                                            onRemoveBookmark = { viewModel.removeBookmarkFromHomeScreen(it) },
                                            recentHistory = uiState.historyItems,
                                            onHistoryItemClick = { viewModel.navigateToUrl(it.url, it.title) },
                                            onOpenHistory = { viewModel.openHistoryScreen() },
                                            showSpeedDials = uiState.showSpeedDialsOnHome,
                                            showBookmarks = uiState.showBookmarksOnHome,
                                            showRecent = uiState.showRecentOnHome,
                                            searchSuggestions = uiState.searchSuggestions,
                                            searchSuggestionsEnabled = uiState.searchSuggestionsEnabled,
                                            onClearSuggestions = { viewModel.clearSearchSuggestions() }
                                        )
                                    }
                                }

                                if (uiState.showTabsSheet) {
                                    TabsBottomSheet(
                                        tabs = uiState.tabs,
                                        incognitoTabs = uiState.incognitoTabs,
                                        isIncognitoMode = uiState.isIncognitoMode,
                                        activeTabId = uiState.activeTabId,
                                        showClosedTabPopup = uiState.showClosedTabPopup,
                                        onSelectTab = { viewModel.selectTab(it) },
                                        onCloseTab = { viewModel.closeTab(it) },
                                        onNewTab = { viewModel.addNewTab(it) },
                                        onToggleIncognito = { viewModel.setIncognitoMode(it) },
                                        onUndoCloseTab = { viewModel.undoCloseTab() },
                                        onDismissClosedTabPopup = { viewModel.dismissClosedTabPopup() },
                                        onDismiss = { viewModel.closeTabsSheet() },
                                        isDarkTheme = isDarkTheme,
                                        tabPreviews = uiState.tabPreviews,
                                        showTabBarOverlay = uiState.showTabBarOverlay,
                                        onToggleTabBarOverlay = { viewModel.toggleTabBarOverlay() },
                                        onCloseOtherTabs = { viewModel.closeOtherTabs(it) },
                                        onCloseAllTabs = { viewModel.closeAllTabs(it) },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            if (uiState.showAddSpeedDialDialog) {
                                AddSpeedDialDialog(
                                    onDismiss = { viewModel.closeAddSpeedDialDialog() },
                                    onConfirm = { title, url -> viewModel.addSpeedDial(title, url) }
                                )
                            }
                            uiState.editingSpeedDialItem?.let { editing ->
                                EditSpeedDialDialog(
                                    item = editing,
                                    onDismiss = { viewModel.closeEditSpeedDialDialog() },
                                    onConfirm = { name, website -> viewModel.updateSpeedDial(editing.id, name, website) }
                                )
                            }
                            if (uiState.showAddBookmarkDialog) {
                                AddBookmarkDialog(
                                    onDismiss = { viewModel.closeAddBookmarkDialog() },
                                    onConfirm = { title, url -> viewModel.addBookmark(title, url) }
                                )
                            }
                            uiState.editingBookmarkItem?.let { editing ->
                                EditBookmarkDialog(
                                    item = editing,
                                    onDismiss = { viewModel.closeEditBookmarkDialog() },
                                    onConfirm = { name, website -> viewModel.updateBookmark(editing.id, name, website) }
                                )
                            }
                            if (uiState.showMenuSheet) {
                                MenuBottomSheet(
                                    themeMode = uiState.themeMode,
                                    onThemeModeChange = { viewModel.setThemeMode(it) },
                                    onAddSpeedDial = { viewModel.closeMenuSheet(); viewModel.openAddSpeedDialDialog() },
                                    onOpenSettings = { viewModel.openSettingsScreen() },
                                    onOpenBookmarks = { viewModel.openBookmarkScreen() },
                                    onToolSelected = ::handleToolAction,
                                    activeToolIds = uiState.activeToolMenuIds,
                                    desktopMode = uiState.desktopMode,
                                    isIncognito = uiState.isIncognitoMode,
                                    adBlockEnabled = uiState.adBlockEnabled,
                                    readerModeActive = uiState.readerModeActive,
                                    onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
                                    onDismiss = { viewModel.closeMenuSheet() }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.flushPersistence()
    }

    override fun onDestroy() {
        tabRegistry.destroyAll(this)
        super.onDestroy()
    }
}
