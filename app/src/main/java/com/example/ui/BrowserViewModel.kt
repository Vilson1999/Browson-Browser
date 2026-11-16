package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.downloads.BrowserDownloadManager
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.webview.OfflinePageItem
import com.example.webview.ReaderArticle
import com.example.webview.ScreenshotResult
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewCommand
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT,
    AMOLED
}

val DEFAULT_BOOKMARK_FOLDERS = listOf(
    BookmarkFolder("folder-all", "All Bookmarks", 0xFF6366F1, isDefault = true),
    BookmarkFolder("folder-mobile", "Mobile Bookmarks", 0xFF10B981, isDefault = true),
    BookmarkFolder("folder-favorites", "Favorites", 0xFFF59E0B, isDefault = true),
    BookmarkFolder("folder-reading", "Reading List", 0xFF3B82F6, isDefault = true),
    BookmarkFolder("folder-tools", "Work & Tools", 0xFFEC4899, isDefault = true)
)

data class BrowserUiState(
    val currentUrl: String = "",
    val searchInput: String = "",
    val isViewingWeb: Boolean = false,
    val webPageTitle: String = "New Tab",
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val speedDials: List<SpeedDialItem> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val bookmarkFolders: List<BookmarkFolder> = DEFAULT_BOOKMARK_FOLDERS,
    val selectedBookmarkFolderId: String = "folder-all",
    val tabs: List<BrowserTab> = emptyList(),
    val incognitoTabs: List<BrowserTab> = emptyList(),
    val isIncognitoMode: Boolean = false,
    val activeTabId: String = "tab-1",
    val showAddSpeedDialDialog: Boolean = false,
    val showAddBookmarkDialog: Boolean = false,
    val editingSpeedDialItem: SpeedDialItem? = null,
    val editingBookmarkItem: BookmarkItem? = null,
    val showMenuSheet: Boolean = false,
    val showTabsSheet: Boolean = false,
    val lastClosedTab: BrowserTab? = null,
    val showClosedTabPopup: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColors: Boolean = true,
    val useDynamicIcons: Boolean = true,
    val showSettingsScreen: Boolean = false,
    val initialSettingsPage: SettingsMenuPage? = null,
    val showHistoryScreen: Boolean = false,
    val showDownloadScreen: Boolean = false,
    val showBookmarkScreen: Boolean = false,
    val historyItems: List<HistoryItem> = emptyList(),
    val downloadItems: List<DownloadItem> = emptyList(),
    val activeToolMenuIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    val availableToolMenuIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
    val activeToolbarToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    val availableToolbarToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
    val reduceAnimations: Boolean = false,
    val animationScale: Float = 0.75f,
    val defaultSearchEngine: String = "Google",
    val uiGradientId: String? = null,
    val wallpaperMode: String = "SYSTEM",
    val wallpaperStyle: String = "mesh_prism",
    val customPrimaryHex: Long? = null,
    val customIconBgHex: Long? = null,
    val isDualColorActive: Boolean = false,
    // System WebView engine & browser tools state
    val isDesktopSite: Boolean = false,
    val isFullScreenMode: Boolean = false,
    val isBlueLightFilterEnabled: Boolean = false,
    val webTextZoomPercent: Int = 100,
    val showZoomBar: Boolean = false,
    val showFindInPage: Boolean = false,
    val isReaderModeActive: Boolean = false,
    val readerArticle: ReaderArticle? = null,
    val isReaderLoading: Boolean = false,
    val showViewSourceDialog: Boolean = false,
    val pageHtmlSource: String = "",
    val showTranslateDialog: Boolean = false,
    val showCookieManagerDialog: Boolean = false,
    val showQrScannerDialog: Boolean = false,
    val showOfflinePagesDialog: Boolean = false,
    val offlinePages: List<OfflinePageItem> = emptyList(),
    val showClearDataDialog: Boolean = false,
    val showVoiceSearchDialog: Boolean = false,
    val capturedScreenshot: ScreenshotResult? = null,
    val javaScriptEnabled: Boolean = true,
    val acceptCookies: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val safeBrowsingEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val forceEnableZoom: Boolean = true,
    val pendingShareRequest: Pair<String, String>? = null,
    val statusNotice: String? = null,
    // Bottom navigation bar state & customization
    val isPageLoading: Boolean = false,
    val showNavBarLabels: Boolean = true,
    val showContextualRefresh: Boolean = true,
    val showTabCounterBadge: Boolean = true,
    val alwaysShowForwardButton: Boolean = true,
    val toolbarPosition: String = "Bottom",
    val showToolbarCustomizeSheet: Boolean = false
)

class BrowserViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            speedDials = listOf(
                SpeedDialItem(UUID.randomUUID().toString(), "Google", "https://www.google.com", "G", 0xFF4285F4),
                SpeedDialItem(UUID.randomUUID().toString(), "YouTube", "https://www.youtube.com", "Y", 0xFFFF0000),
                SpeedDialItem(UUID.randomUUID().toString(), "Wikipedia", "https://www.wikipedia.org", "W", 0xFF2D3748),
                SpeedDialItem(UUID.randomUUID().toString(), "GitHub", "https://github.com", "GH", 0xFF181717),
                SpeedDialItem(UUID.randomUUID().toString(), "Reddit", "https://www.reddit.com", "R", 0xFFFF4500),
                SpeedDialItem(UUID.randomUUID().toString(), "X / Twitter", "https://x.com", "X", 0xFF0F1419),
                SpeedDialItem(UUID.randomUUID().toString(), "Amazon", "https://www.amazon.com", "A", 0xFFFF9900),
                SpeedDialItem(UUID.randomUUID().toString(), "BBC News", "https://www.bbc.com", "B", 0xFFBB1919)
            ),
            bookmarks = listOf(
                BookmarkItem(UUID.randomUUID().toString(), "Android Developers", "https://developer.android.com", "AD", 0xFF3DDC84, folderId = "folder-tools", folderName = "Work & Tools"),
                BookmarkItem(UUID.randomUUID().toString(), "TechCrunch", "https://techcrunch.com", "TC", 0xFF0A9928, folderId = "folder-mobile", folderName = "Mobile Bookmarks"),
                BookmarkItem(UUID.randomUUID().toString(), "Hacker News", "https://news.ycombinator.com", "HN", 0xFFFF6600, folderId = "folder-reading", folderName = "Reading List"),
                BookmarkItem(UUID.randomUUID().toString(), "Medium", "https://medium.com", "M", 0xFF000000, folderId = "folder-reading", folderName = "Reading List"),
                BookmarkItem(UUID.randomUUID().toString(), "Weather", "https://weather.com", "W", 0xFF1B73E8, folderId = "folder-favorites", folderName = "Favorites")
            ),
            tabs = listOf(
                BrowserTab("tab-1", "Home", "", isHome = true)
            ),
            historyItems = listOf(
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "Google Search",
                    url = "https://www.google.com",
                    timestamp = System.currentTimeMillis() - 5 * 60 * 1000
                ),
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "Android Developers - Jetpack Compose",
                    url = "https://developer.android.com/jetpack/compose",
                    timestamp = System.currentTimeMillis() - 25 * 60 * 1000
                ),
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "GitHub - Browson Source Code",
                    url = "https://github.com",
                    timestamp = System.currentTimeMillis() - 80 * 60 * 1000
                ),
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "Wikipedia - Material Design 3",
                    url = "https://en.wikipedia.org/wiki/Material_Design",
                    timestamp = System.currentTimeMillis() - 180 * 60 * 1000
                ),
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "Reddit - r/AndroidDev Community",
                    url = "https://www.reddit.com/r/androiddev",
                    timestamp = System.currentTimeMillis() - 24 * 3600 * 1000
                ),
                HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = "YouTube - Android 15 Full Review",
                    url = "https://www.youtube.com",
                    timestamp = System.currentTimeMillis() - 36 * 3600 * 1000
                )
            ),
            downloadItems = emptyList()
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()
    val blockerState: StateFlow<com.example.blocker.BlockerSettingsState> =
        com.example.blocker.ContentBlockerEngine.state

    private val _webViewCommands = MutableSharedFlow<WebViewCommand>(extraBufferCapacity = 16)
    val webViewCommands: SharedFlow<WebViewCommand> = _webViewCommands.asSharedFlow()

    private val _voiceSearchRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val voiceSearchRequests: SharedFlow<Unit> = _voiceSearchRequests.asSharedFlow()

    private var historyRepository: HistoryRepository? = null
    private var historyCollectJob: Job? = null
    private var bookmarkRepository: BookmarkRepository? = null
    private var bookmarksCollectJob: Job? = null
    private var foldersCollectJob: Job? = null
    private var downloadRepository: DownloadRepository? = null
    private var downloadsCollectJob: Job? = null
    private var downloadManager: BrowserDownloadManager? = null
    private var themePrefs: android.content.SharedPreferences? = null

    private var themeAppContext: Context? = null

    fun initThemePreferences(context: Context) {
        if (themePrefs != null) return
        themeAppContext = context.applicationContext
        val prefs = context.applicationContext.getSharedPreferences("browson_theme_prefs", Context.MODE_PRIVATE)
        themePrefs = prefs
        val savedMode = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val savedDynamic = prefs.getBoolean("use_dynamic_colors", true)
        val savedDynamicIcons = prefs.getBoolean("use_dynamic_icons", true)
        com.example.ui.theme.DynamicIconManager.applyDynamicLauncherIcon(context.applicationContext, savedDynamicIcons)
        val savedActiveToolsRaw = prefs.getString("active_toolbar_tool_ids", null)
        val allKnownToolIds = com.example.model.BrowserToolCatalog.ALL_TOOLS.map { it.id }.toSet()
        val parsedActiveTools = savedActiveToolsRaw
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() && it in allKnownToolIds }
            ?.distinct()
            ?.takeIf { it.size in 4..6 }
        val defaultPool = (com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS +
            com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS).distinct()
        val restoredActiveTools = parsedActiveTools ?: com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS
        val restoredAvailableTools = defaultPool.filterNot { it in restoredActiveTools }
        val savedShowLabels = prefs.getBoolean("show_nav_bar_labels", true)
        val savedContextualRefresh = prefs.getBoolean("show_contextual_refresh", true)
        val savedShowTabBadge = prefs.getBoolean("show_tab_counter_badge", true)
        val savedAlwaysForward = prefs.getBoolean("always_show_forward", true)
        val savedPosition = prefs.getString("toolbar_position", "Bottom")
            ?.takeIf { it == "Bottom" || it == "Top" }
            ?: "Bottom"
        val savedDesktopSite = prefs.getBoolean("is_desktop_site", false)
        _uiState.update {
            it.copy(
                themeMode = savedMode,
                useDynamicColors = savedDynamic,
                useDynamicIcons = savedDynamicIcons,
                activeToolbarToolIds = restoredActiveTools,
                availableToolbarToolIds = restoredAvailableTools,
                showNavBarLabels = savedShowLabels,
                showContextualRefresh = savedContextualRefresh,
                showTabCounterBadge = savedShowTabBadge,
                alwaysShowForwardButton = savedAlwaysForward,
                toolbarPosition = savedPosition,
                isDesktopSite = savedDesktopSite
            )
        }
    }

    fun initDownloadsManager(context: Context) {
        if (downloadManager != null) return
        val db = BrowsonDatabase.getInstance(context)
        val repo = DownloadRepository(db.downloadDao())
        attachDownloadRepository(repo)
        downloadManager = BrowserDownloadManager(
            context = context.applicationContext,
            repository = repo,
            onStatusNotice = { notice -> postStatusNotice(notice) }
        )
    }

    fun attachDownloadRepository(repository: DownloadRepository) {
        downloadRepository = repository
        downloadsCollectJob?.cancel()
        downloadsCollectJob = viewModelScope.launch {
            repository.allDownloads.collect { items ->
                _uiState.update { it.copy(downloadItems = items) }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        downloadManager?.release()
    }

    fun initHistoryDatabase(context: Context) {
        if (historyRepository != null) return
        val db = BrowsonDatabase.getInstance(context)
        val repo = HistoryRepository(db.historyDao())
        val seedDefaults = _uiState.value.historyItems
        attachHistoryRepository(repo)
        viewModelScope.launch {
            repo.seedInitialHistoryIfNeeded(context, seedDefaults)
        }
    }

    fun attachHistoryRepository(repository: HistoryRepository) {
        historyRepository = repository
        historyCollectJob?.cancel()
        historyCollectJob = viewModelScope.launch {
            repository.allHistory.collect { items ->
                _uiState.update { it.copy(historyItems = items) }
            }
        }
    }

    fun initBookmarksDatabase(context: Context) {
        if (bookmarkRepository != null) return
        val db = BrowsonDatabase.getInstance(context)
        val repo = BookmarkRepository(db.bookmarkDao())
        val seedFolders = DEFAULT_BOOKMARK_FOLDERS
        val seedBookmarks = _uiState.value.bookmarks
        attachBookmarkRepository(repo)
        viewModelScope.launch {
            repo.seedInitialDataIfNeeded(context, seedFolders, seedBookmarks)
        }
    }

    fun attachBookmarkRepository(repository: BookmarkRepository) {
        bookmarkRepository = repository
        bookmarksCollectJob?.cancel()
        foldersCollectJob?.cancel()
        bookmarksCollectJob = viewModelScope.launch {
            repository.allBookmarks.collect { items ->
                _uiState.update { it.copy(bookmarks = items) }
            }
        }
        foldersCollectJob = viewModelScope.launch {
            repository.allFolders.collect { folders ->
                if (folders.isNotEmpty()) {
                    _uiState.update { it.copy(bookmarkFolders = folders) }
                }
            }
        }
    }

    fun updateSearchInput(query: String) {
        _uiState.update { it.copy(searchInput = query) }
    }

    fun submitSearch(query: String = _uiState.value.searchInput) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val formattedUrl = SystemWebViewEngine.formatAddressOrSearch(
            input = trimmed,
            engineName = state.defaultSearchEngine,
            httpsOnly = state.httpsOnlyMode
        )
        navigateToUrl(formattedUrl, trimmed)
    }

    fun navigateToUrl(url: String, title: String? = null) {
        val pageTitle = title?.takeIf { it.isNotBlank() }
            ?: url.removePrefix("https://").removePrefix("http://").split("/").firstOrNull()
            ?: "Web"
        val isIncognito = _uiState.value.isIncognitoMode
        val repo = historyRepository

        if (repo != null) {
            if (url.isNotBlank() && !isIncognito && !url.startsWith("file://")) {
                viewModelScope.launch {
                    repo.recordVisit(url = url, title = pageTitle)
                }
            }
            _uiState.update { state ->
                updateActiveTabInState(state, url = url, title = pageTitle, isHome = false).copy(
                    currentUrl = url,
                    searchInput = url,
                    isViewingWeb = true,
                    webPageTitle = pageTitle,
                    canGoBack = true,
                    canGoForward = false,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false
                )
            }
        } else {
            _uiState.update { state ->
                val newHistoryItem = HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = pageTitle,
                    url = url,
                    timestamp = System.currentTimeMillis()
                )
                val updatedHistory = if (url.isNotBlank() && !isIncognito && !url.startsWith("file://")) {
                    listOf(newHistoryItem) + state.historyItems.filterNot { it.url == url }
                } else {
                    state.historyItems
                }
                updateActiveTabInState(state, url = url, title = pageTitle, isHome = false).copy(
                    currentUrl = url,
                    searchInput = url,
                    isViewingWeb = true,
                    webPageTitle = pageTitle,
                    canGoBack = true,
                    canGoForward = false,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false,
                    historyItems = updatedHistory
                )
            }
        }
    }

    private fun updateActiveTabInState(
        state: BrowserUiState,
        url: String,
        title: String,
        isHome: Boolean,
        clearPreview: Boolean = false
    ): BrowserUiState {
        val tabId = state.activeTabId
        return if (state.isIncognitoMode) {
            state.copy(
                incognitoTabs = state.incognitoTabs.map {
                    if (it.id == tabId) {
                        it.copy(
                            url = url,
                            title = title,
                            isHome = isHome,
                            previewBitmap = if (clearPreview) null else it.previewBitmap,
                            isDesktopSite = if (isHome) false else state.isDesktopSite
                        )
                    } else it
                }
            )
        } else {
            state.copy(
                tabs = state.tabs.map {
                    if (it.id == tabId) {
                        it.copy(
                            url = url,
                            title = title,
                            isHome = isHome,
                            previewBitmap = if (clearPreview) null else it.previewBitmap,
                            isDesktopSite = if (isHome) false else state.isDesktopSite
                        )
                    } else it
                }
            )
        }
    }

    fun updateWebNavigationState(
        url: String,
        title: String,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        _uiState.update { state ->
            val resolvedTitle = title.ifBlank { state.webPageTitle }
            updateActiveTabInState(state, url = url, title = resolvedTitle, isHome = false).copy(
                currentUrl = url,
                searchInput = url,
                webPageTitle = resolvedTitle,
                canGoBack = true, // Either WebView history or return to Home
                canGoForward = canGoForward
            )
        }
    }

    fun recordWebVisit(url: String, title: String?) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl.equals("about:blank", ignoreCase = true) || cleanUrl.startsWith("file://")) return
        if (_uiState.value.isIncognitoMode) return

        val resolvedTitle = title?.trim()?.takeIf { it.isNotBlank() }
            ?: cleanUrl.removePrefix("https://").removePrefix("http://").split("/").firstOrNull()
            ?: cleanUrl
        val repo = historyRepository
        if (repo != null) {
            viewModelScope.launch {
                repo.recordVisit(url = cleanUrl, title = resolvedTitle)
            }
        } else {
            _uiState.update { state ->
                val item = HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = resolvedTitle,
                    url = cleanUrl,
                    timestamp = System.currentTimeMillis()
                )
                state.copy(
                    historyItems = listOf(item) + state.historyItems.filterNot { it.url == cleanUrl }
                )
            }
        }
    }

    fun goHome() {
        _uiState.update { state ->
            updateActiveTabInState(state, url = "", title = "Home", isHome = true, clearPreview = true).copy(
                currentUrl = "",
                searchInput = "",
                isViewingWeb = false,
                webPageTitle = "Home",
                canGoBack = false,
                canGoForward = false,
                isReaderModeActive = false,
                readerArticle = null,
                showFindInPage = false,
                showZoomBar = false,
                isFullScreenMode = false
            )
        }
    }

    fun goBack() {
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.GoBack)
        }
    }

    fun goForward() {
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.GoForward)
        }
    }

    fun reloadCurrentPage() {
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.Reload)
        }
    }

    fun reloadOrStopCurrentPage() {
        if (_uiState.value.isViewingWeb) {
            if (_uiState.value.isPageLoading) {
                _webViewCommands.tryEmit(WebViewCommand.StopLoading)
                _uiState.update { it.copy(isPageLoading = false) }
            } else {
                _webViewCommands.tryEmit(WebViewCommand.Reload)
            }
        }
    }

    fun setPageLoading(loading: Boolean) {
        _uiState.update { state ->
            if (state.isPageLoading == loading) state else state.copy(isPageLoading = loading)
        }
    }

    // Speed Dial actions
    fun openAddSpeedDialDialog() {
        _uiState.update { it.copy(showAddSpeedDialDialog = true) }
    }

    fun closeAddSpeedDialDialog() {
        _uiState.update { it.copy(showAddSpeedDialDialog = false) }
    }

    fun addSpeedDial(title: String, url: String) {
        if (title.isBlank() || url.isBlank()) return
        val formattedUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val initial = title.trim().take(2).uppercase()
        val colors = listOf(0xFFE53935, 0xFF10B981, 0xFF3B82F6, 0xFF8B5CF6, 0xFFF59E0B, 0xFFEC4899)
        val randomColor = colors[(_uiState.value.speedDials.size) % colors.size]
        val newItem = SpeedDialItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            url = formattedUrl,
            initial = initial,
            colorHex = randomColor
        )
        _uiState.update {
            it.copy(
                speedDials = it.speedDials + newItem,
                showAddSpeedDialDialog = false
            )
        }
    }

    fun removeSpeedDial(id: String) {
        _uiState.update { state ->
            state.copy(speedDials = state.speedDials.filterNot { it.id == id })
        }
    }

    fun openEditSpeedDialDialog(item: SpeedDialItem) {
        _uiState.update { it.copy(editingSpeedDialItem = item) }
    }

    fun closeEditSpeedDialDialog() {
        _uiState.update { it.copy(editingSpeedDialItem = null) }
    }

    fun updateSpeedDial(id: String, newTitle: String, newUrl: String) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = if (!newUrl.startsWith("http://") && !newUrl.startsWith("https://")) "https://$newUrl" else newUrl
        val initial = newTitle.trim().take(2).uppercase()
        _uiState.update { state ->
            state.copy(
                speedDials = state.speedDials.map { item ->
                    if (item.id == id) {
                        item.copy(
                            title = newTitle.trim(),
                            url = formattedUrl,
                            initial = initial
                        )
                    } else {
                        item
                    }
                },
                editingSpeedDialItem = null
            )
        }
    }

    // Bookmark actions and screen management
    fun openBookmarkScreen() {
        _uiState.update {
            it.copy(
                showBookmarkScreen = true,
                showMenuSheet = false,
                showTabsSheet = false
            )
        }
    }

    fun closeBookmarkScreen() {
        _uiState.update { it.copy(showBookmarkScreen = false) }
    }

    fun selectBookmarkFolder(folderId: String) {
        _uiState.update { it.copy(selectedBookmarkFolderId = folderId) }
    }

    fun createBookmarkFolder(name: String, colorHex: Long) {
        if (name.isBlank()) return
        val newFolder = BookmarkFolder(
            id = "folder-" + UUID.randomUUID().toString().take(8),
            name = name.trim(),
            colorHex = colorHex,
            isDefault = false
        )
        val repo = bookmarkRepository
        if (repo != null) {
            _uiState.update { it.copy(selectedBookmarkFolderId = newFolder.id) }
            viewModelScope.launch {
                repo.saveFolder(newFolder)
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    bookmarkFolders = state.bookmarkFolders + newFolder,
                    selectedBookmarkFolderId = newFolder.id
                )
            }
        }
    }

    fun deleteBookmarkFolder(folderId: String) {
        val state = _uiState.value
        val targetFolder = state.bookmarkFolders.firstOrNull { it.id == folderId }
        if (targetFolder?.isDefault == true) return

        val fallbackFolder = state.bookmarkFolders.firstOrNull { it.id == "folder-mobile" }
            ?: state.bookmarkFolders.firstOrNull { it.id != "folder-all" }
        val fallbackId = fallbackFolder?.id ?: "folder-mobile"
        val fallbackName = fallbackFolder?.name ?: "Mobile Bookmarks"

        val repo = bookmarkRepository
        if (repo != null) {
            if (state.selectedBookmarkFolderId == folderId) {
                _uiState.update { it.copy(selectedBookmarkFolderId = "folder-all") }
            }
            viewModelScope.launch {
                repo.deleteFolder(folderId, fallbackId, fallbackName)
            }
        } else {
            _uiState.update { current ->
                current.copy(
                    bookmarkFolders = current.bookmarkFolders.filterNot { it.id == folderId && !it.isDefault },
                    bookmarks = current.bookmarks.map { bm ->
                        if (bm.folderId == folderId) bm.copy(folderId = fallbackId, folderName = fallbackName) else bm
                    },
                    selectedBookmarkFolderId = if (current.selectedBookmarkFolderId == folderId) "folder-all" else current.selectedBookmarkFolderId
                )
            }
        }
    }

    fun openAddBookmarkDialog() {
        if (_uiState.value.isIncognitoMode) {
            postStatusNotice("Bookmark saving is disabled in Incognito mode")
            return
        }
        _uiState.update { it.copy(showAddBookmarkDialog = true) }
    }

    fun closeAddBookmarkDialog() {
        _uiState.update { it.copy(showAddBookmarkDialog = false) }
    }

    fun addBookmark(
        title: String,
        url: String,
        folderId: String? = null,
        folderName: String? = null
    ) {
        if (_uiState.value.isIncognitoMode) {
            _uiState.update {
                it.copy(
                    showAddBookmarkDialog = false,
                    statusNotice = "Bookmark saving is disabled in Incognito mode"
                )
            }
            return
        }
        if (title.isBlank() || url.isBlank()) return
        val formattedUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
        val initial = title.trim().take(2).uppercase()
        val colors = listOf(0xFF10B981, 0xFFE53935, 0xFF6366F1, 0xFF06B6D4, 0xFFF97316, 0xFF14B8A6)
        val randomColor = colors[(_uiState.value.bookmarks.size) % colors.size]

        val targetFolderId = folderId
            ?: if (_uiState.value.selectedBookmarkFolderId != "folder-all") _uiState.value.selectedBookmarkFolderId else "folder-mobile"
        val targetFolderName = folderName
            ?: _uiState.value.bookmarkFolders.firstOrNull { it.id == targetFolderId }?.name ?: "Mobile Bookmarks"

        val newItem = BookmarkItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            url = formattedUrl,
            initial = initial,
            colorHex = randomColor,
            folderId = targetFolderId,
            folderName = targetFolderName
        )
        val repo = bookmarkRepository
        if (repo != null) {
            _uiState.update { it.copy(showAddBookmarkDialog = false) }
            viewModelScope.launch {
                repo.saveBookmark(newItem)
            }
        } else {
            _uiState.update {
                it.copy(
                    bookmarks = it.bookmarks + newItem,
                    showAddBookmarkDialog = false
                )
            }
        }
    }

    fun removeBookmark(id: String) {
        val repo = bookmarkRepository
        if (repo != null) {
            viewModelScope.launch {
                repo.deleteBookmarkById(id)
            }
        } else {
            _uiState.update { state ->
                state.copy(bookmarks = state.bookmarks.filterNot { it.id == id })
            }
        }
    }

    fun removeBookmarkByUrl(url: String) {
        val normalized = url.trim()
        val matchingIds = _uiState.value.bookmarks
            .filter { it.url.equals(normalized, ignoreCase = true) }
            .map { it.id }
            .toSet()
        if (matchingIds.isNotEmpty()) {
            deleteBookmarks(matchingIds)
        }
    }

    fun deleteBookmarks(ids: Set<String>?) {
        val repo = bookmarkRepository
        if (repo != null) {
            val activeFolder = _uiState.value.selectedBookmarkFolderId
            viewModelScope.launch {
                if (ids == null) {
                    if (activeFolder == "folder-all") {
                        repo.clearAllBookmarks()
                    } else {
                        repo.deleteBookmarksByFolder(activeFolder)
                    }
                } else {
                    repo.deleteBookmarksByIds(ids)
                }
            }
        } else {
            _uiState.update { state ->
                if (ids == null) {
                    val activeFolder = state.selectedBookmarkFolderId
                    if (activeFolder == "folder-all") {
                        state.copy(bookmarks = emptyList())
                    } else {
                        state.copy(bookmarks = state.bookmarks.filterNot { it.folderId == activeFolder })
                    }
                } else {
                    state.copy(bookmarks = state.bookmarks.filterNot { it.id in ids })
                }
            }
        }
    }

    fun addBookmarkToSpeedDial(bookmark: BookmarkItem): Boolean {
        val existing = _uiState.value.speedDials.any { it.url.equals(bookmark.url.trim(), ignoreCase = true) }
        if (existing) {
            return false
        }
        val newSpeedDial = SpeedDialItem(
            id = UUID.randomUUID().toString(),
            title = bookmark.title,
            url = bookmark.url,
            initial = bookmark.initial.ifBlank { bookmark.title.take(2).uppercase() },
            colorHex = bookmark.colorHex,
            customIconUrl = bookmark.customIconUrl
        )
        _uiState.update { it.copy(speedDials = it.speedDials + newSpeedDial) }
        return true
    }

    fun moveBookmarkToFolder(bookmarkId: String, newFolderId: String, newFolderName: String) {
        val repo = bookmarkRepository
        if (repo != null) {
            viewModelScope.launch {
                repo.moveBookmarkToFolder(bookmarkId, newFolderId, newFolderName)
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    bookmarks = state.bookmarks.map { bm ->
                        if (bm.id == bookmarkId) bm.copy(folderId = newFolderId, folderName = newFolderName) else bm
                    }
                )
            }
        }
    }

    fun exportBookmarksAsJson(): String {
        val items = _uiState.value.bookmarks.map { bm ->
            """  {
    "title": "${escapeJson(bm.title)}",
    "url": "${escapeJson(bm.url)}",
    "folder": "${escapeJson(bm.folderName)}",
    "folderId": "${escapeJson(bm.folderId)}",
    "colorHex": ${bm.colorHex}
  }"""
        }
        return "[\n" + items.joinToString(",\n") + "\n]"
    }

    private fun escapeJson(str: String): String {
        return str.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }

    fun exportBookmarksAsHtml(): String {
        val sb = StringBuilder()
        sb.append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        sb.append("<!-- This is an automatically generated file by Browson. -->\n")
        sb.append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        sb.append("<TITLE>Browson Bookmarks</TITLE>\n")
        sb.append("<H1>Bookmarks</H1>\n")
        sb.append("<DL><p>\n")

        val grouped = _uiState.value.bookmarks.groupBy { it.folderName }
        grouped.forEach { (folderName, items) ->
            sb.append("    <DT><H3>").append(folderName).append("</H3>\n")
            sb.append("    <DL><p>\n")
            items.forEach { bm ->
                sb.append("        <DT><A HREF=\"").append(bm.url).append("\">").append(bm.title).append("</A>\n")
            }
            sb.append("    </DL><p>\n")
        }
        sb.append("</DL><p>\n")
        return sb.toString()
    }

    fun importBookmarks(content: String, targetFolderId: String, targetFolderName: String): Int {
        if (_uiState.value.isIncognitoMode) {
            postStatusNotice("Bookmark saving is disabled in Incognito mode")
            return 0
        }
        if (content.isBlank()) return 0
        val newBookmarks = mutableListOf<BookmarkItem>()
        val colors = listOf(0xFF10B981, 0xFFE53935, 0xFF6366F1, 0xFF06B6D4, 0xFFF97316, 0xFF14B8A6, 0xFF8B5CF6)

        val trimmed = content.trim()
        // Try JSON array first via pure regex parser
        if (trimmed.startsWith("[")) {
            val objectRegex = java.util.regex.Pattern.compile("\\{([^{}]+)\\}")
            val objMatcher = objectRegex.matcher(trimmed)
            while (objMatcher.find()) {
                val block = objMatcher.group(1) ?: ""
                val titleMatcher = java.util.regex.Pattern.compile("\"title\"\\s*:\\s*\"([^\"]*)\"").matcher(block)
                val urlMatcher = java.util.regex.Pattern.compile("\"url\"\\s*:\\s*\"([^\"]*)\"").matcher(block)
                val folderMatcher = java.util.regex.Pattern.compile("\"folder\"\\s*:\\s*\"([^\"]*)\"").matcher(block)
                val folderIdMatcher = java.util.regex.Pattern.compile("\"folderId\"\\s*:\\s*\"([^\"]*)\"").matcher(block)

                val url = if (urlMatcher.find()) urlMatcher.group(1)?.trim() ?: "" else ""
                val title = if (titleMatcher.find()) titleMatcher.group(1)?.trim() ?: "" else "Bookmark"
                val folder = if (folderMatcher.find()) folderMatcher.group(1)?.trim() ?: targetFolderName else targetFolderName
                val folderId = if (folderIdMatcher.find()) folderIdMatcher.group(1)?.trim() ?: targetFolderId else targetFolderId

                if (url.isNotBlank()) {
                    val formattedUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
                    newBookmarks.add(
                        BookmarkItem(
                            id = UUID.randomUUID().toString(),
                            title = if (title.isBlank()) url else title,
                            url = formattedUrl,
                            initial = (if (title.isBlank()) url else title).take(2).uppercase(),
                            colorHex = colors[newBookmarks.size % colors.size],
                            folderId = if (folderId.isNotBlank()) folderId else targetFolderId,
                            folderName = if (folder.isNotBlank()) folder else targetFolderName
                        )
                    )
                }
            }
        }

        // If not JSON or JSON was empty, try regex for HTML <a href="...">...</a>
        if (newBookmarks.isEmpty() && (trimmed.contains("<a", ignoreCase = true) || trimmed.contains("<A", ignoreCase = true))) {
            val pattern = java.util.regex.Pattern.compile("<a\\s+(?:[^>]*?\\s+)?href=[\"']([^\"']*)[\"'][^>]*>(.*?)<\\/a>", java.util.regex.Pattern.CASE_INSENSITIVE)
            val matcher = pattern.matcher(trimmed)
            while (matcher.find()) {
                val url = matcher.group(1)?.trim() ?: ""
                var title = matcher.group(2)?.trim() ?: ""
                title = title.replace(Regex("<.*?>"), "").trim()
                if (url.isNotBlank()) {
                    val formattedUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
                    newBookmarks.add(
                        BookmarkItem(
                            id = UUID.randomUUID().toString(),
                            title = if (title.isBlank()) url else title,
                            url = formattedUrl,
                            initial = (if (title.isBlank()) url else title).take(2).uppercase(),
                            colorHex = colors[newBookmarks.size % colors.size],
                            folderId = targetFolderId,
                            folderName = targetFolderName
                        )
                    )
                }
            }
        }

        // If still empty, parse line-by-line URLs
        if (newBookmarks.isEmpty()) {
            trimmed.lines().forEach { line ->
                val clean = line.trim()
                if (clean.isNotBlank()) {
                    val parts = clean.split(",", "|", "\t", limit = 2)
                    val urlCandidate = if (parts.size > 1) parts[1].trim() else parts[0].trim()
                    val titleCandidate = if (parts.size > 1) parts[0].trim() else clean
                    if (urlCandidate.contains(".") && !urlCandidate.contains(" ")) {
                        val formattedUrl = if (!urlCandidate.startsWith("http://") && !urlCandidate.startsWith("https://")) "https://$urlCandidate" else urlCandidate
                        newBookmarks.add(
                            BookmarkItem(
                                id = UUID.randomUUID().toString(),
                                title = titleCandidate,
                                url = formattedUrl,
                                initial = titleCandidate.take(2).uppercase(),
                                colorHex = colors[newBookmarks.size % colors.size],
                                folderId = targetFolderId,
                                folderName = targetFolderName
                            )
                        )
                    }
                }
            }
        }

        if (newBookmarks.isNotEmpty()) {
            val repo = bookmarkRepository
            if (repo != null) {
                viewModelScope.launch {
                    repo.saveBookmarks(newBookmarks)
                }
            } else {
                _uiState.update { state ->
                    state.copy(bookmarks = state.bookmarks + newBookmarks)
                }
            }
        }
        return newBookmarks.size
    }

    fun removeBookmarkFromHomeScreen(id: String) {
        val repo = bookmarkRepository
        if (repo != null) {
            viewModelScope.launch {
                repo.setShowOnHomeScreen(id, false)
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    bookmarks = state.bookmarks.map { item ->
                        if (item.id == id) item.copy(showOnHomeScreen = false) else item
                    }
                )
            }
        }
    }

    fun openEditBookmarkDialog(item: BookmarkItem) {
        _uiState.update { it.copy(editingBookmarkItem = item) }
    }

    fun closeEditBookmarkDialog() {
        _uiState.update { it.copy(editingBookmarkItem = null) }
    }

    fun updateBookmark(
        id: String,
        newTitle: String,
        newUrl: String,
        folderId: String? = null,
        folderName: String? = null
    ) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = if (!newUrl.startsWith("http://") && !newUrl.startsWith("https://")) "https://$newUrl" else newUrl
        val initial = newTitle.trim().take(2).uppercase()
        val existing = _uiState.value.bookmarks.firstOrNull { it.id == id }
        val resolvedFolderId = folderId ?: existing?.folderId ?: "folder-mobile"
        val resolvedFolderName = folderName ?: existing?.folderName ?: "Mobile Bookmarks"
        val repo = bookmarkRepository
        if (repo != null) {
            _uiState.update { it.copy(editingBookmarkItem = null) }
            viewModelScope.launch {
                repo.updateBookmark(
                    id = id,
                    title = newTitle.trim(),
                    url = formattedUrl,
                    initial = initial,
                    folderId = resolvedFolderId,
                    folderName = resolvedFolderName
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    bookmarks = state.bookmarks.map { item ->
                        if (item.id == id) {
                            item.copy(
                                title = newTitle.trim(),
                                url = formattedUrl,
                                initial = initial,
                                folderId = resolvedFolderId,
                                folderName = resolvedFolderName
                            )
                        } else {
                            item
                        }
                    },
                    editingBookmarkItem = null
                )
            }
        }
    }

    // Bottom Sheet Menu
    fun openMenuSheet() {
        _uiState.update { it.copy(showMenuSheet = true, showTabsSheet = false) }
    }

    fun closeMenuSheet() {
        _uiState.update { it.copy(showMenuSheet = false) }
    }

    // Settings Screen
    fun openSettingsScreen(initialPage: SettingsMenuPage? = null) {
        _uiState.update {
            it.copy(
                showSettingsScreen = true,
                initialSettingsPage = initialPage,
                showMenuSheet = false,
                showTabsSheet = false
            )
        }
    }

    fun closeSettingsScreen() {
        _uiState.update { it.copy(showSettingsScreen = false, initialSettingsPage = null) }
    }

    // History Screen
    fun openHistoryScreen() {
        _uiState.update { it.copy(showHistoryScreen = true, showMenuSheet = false, showTabsSheet = false) }
    }

    fun closeHistoryScreen() {
        _uiState.update { it.copy(showHistoryScreen = false) }
    }

    fun deleteHistory(selectedIds: Set<String>? = null) {
        val repo = historyRepository
        if (repo != null) {
            viewModelScope.launch {
                if (selectedIds.isNullOrEmpty()) {
                    repo.clearAll()
                } else {
                    repo.deleteByIds(selectedIds)
                }
            }
        } else {
            _uiState.update { state ->
                if (selectedIds.isNullOrEmpty()) {
                    state.copy(historyItems = emptyList())
                } else {
                    state.copy(historyItems = state.historyItems.filterNot { it.id in selectedIds })
                }
            }
        }
    }

    fun deleteHistoryItem(id: String) {
        val repo = historyRepository
        if (repo != null) {
            viewModelScope.launch {
                repo.deleteById(id)
            }
        } else {
            _uiState.update { state ->
                state.copy(historyItems = state.historyItems.filterNot { it.id == id })
            }
        }
    }

    // Download Screen & Download Manager
    fun openDownloadScreen() {
        _uiState.update { it.copy(showDownloadScreen = true, showMenuSheet = false, showTabsSheet = false) }
        viewModelScope.launch {
            downloadManager?.syncActiveDownloads()
        }
    }

    fun closeDownloadScreen() {
        _uiState.update { it.copy(showDownloadScreen = false) }
    }

    fun startWebDownload(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L
    ) {
        val dm = downloadManager
        if (dm != null) {
            viewModelScope.launch {
                dm.enqueueWebDownload(
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    contentLength = contentLength
                )
            }
        } else {
            val guessedName = BrowserDownloadManager.guessSafeFileName(url, contentDisposition, mimeType)
            val ext = guessedName.substringAfterLast('.', "").lowercase()
            addDownloadItem(guessedName, url, contentLength.coerceAtLeast(0L), ext)
        }
    }

    fun openDownloadedFile(context: Context, item: DownloadItem) {
        if (!item.isCompleted) {
            postStatusNotice("Download is still in progress")
            return
        }
        val opened = BrowserDownloadManager.openDownloadedFile(context, item)
        if (!opened) {
            postStatusNotice("No app available to open ${item.fileName}")
        }
    }

    fun deleteDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id }
        val dm = downloadManager
        val repo = downloadRepository
        if (dm != null && target != null) {
            viewModelScope.launch { dm.deleteDownload(target) }
        } else if (repo != null) {
            viewModelScope.launch { repo.deleteById(id) }
        } else {
            _uiState.update { state ->
                state.copy(downloadItems = state.downloadItems.filterNot { it.id == id })
            }
        }
    }

    fun pauseOrResumeDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id } ?: return
        val dm = downloadManager
        if (dm != null) {
            viewModelScope.launch { dm.pauseOrResume(target) }
            return
        }
        val repo = downloadRepository
        val nextDownloading = !target.isDownloading
        val nextStatus = if (nextDownloading) DownloadStatus.RUNNING else DownloadStatus.PAUSED
        if (repo != null) {
            viewModelScope.launch {
                repo.updateProgress(
                    id = id,
                    downloadedBytes = target.downloadedBytes,
                    totalBytes = target.totalBytes,
                    speedBytesPerSec = if (nextDownloading) target.speedBytesPerSec else 0L,
                    isDownloading = nextDownloading,
                    status = nextStatus,
                    localUri = target.localUri,
                    errorReason = null
                )
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    downloadItems = state.downloadItems.map { item ->
                        if (item.id == id) {
                            item.copy(
                                isDownloading = nextDownloading,
                                speedBytesPerSec = if (nextDownloading) item.speedBytesPerSec else 0L,
                                status = nextStatus
                            )
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    fun retryDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id } ?: return
        val dm = downloadManager
        if (dm != null) {
            viewModelScope.launch { dm.retryOrResume(target) }
        } else {
            pauseOrResumeDownload(id)
        }
    }

    fun pauseAllDownloads() {
        val dm = downloadManager
        if (dm != null) {
            viewModelScope.launch { dm.pauseAll() }
            return
        }
        val repo = downloadRepository
        if (repo != null) {
            viewModelScope.launch {
                _uiState.value.downloadItems.filter { !it.isCompleted }.forEach { item ->
                    repo.updateProgress(
                        id = item.id,
                        downloadedBytes = item.downloadedBytes,
                        totalBytes = item.totalBytes,
                        speedBytesPerSec = 0L,
                        isDownloading = false,
                        status = DownloadStatus.PAUSED,
                        localUri = item.localUri,
                        errorReason = item.errorReason
                    )
                }
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    downloadItems = state.downloadItems.map {
                        if (!it.isCompleted) it.copy(isDownloading = false, speedBytesPerSec = 0L, status = DownloadStatus.PAUSED) else it
                    }
                )
            }
        }
    }

    fun resumeAllDownloads() {
        val dm = downloadManager
        if (dm != null) {
            viewModelScope.launch { dm.resumeAll() }
            return
        }
        val repo = downloadRepository
        if (repo != null) {
            viewModelScope.launch {
                _uiState.value.downloadItems.filter { !it.isCompleted }.forEach { item ->
                    repo.updateProgress(
                        id = item.id,
                        downloadedBytes = item.downloadedBytes,
                        totalBytes = item.totalBytes,
                        speedBytesPerSec = item.speedBytesPerSec,
                        isDownloading = true,
                        status = DownloadStatus.RUNNING,
                        localUri = item.localUri,
                        errorReason = null
                    )
                }
            }
        } else {
            _uiState.update { state ->
                state.copy(
                    downloadItems = state.downloadItems.map {
                        if (!it.isCompleted) it.copy(isDownloading = true, status = DownloadStatus.RUNNING) else it
                    }
                )
            }
        }
    }

    fun clearCompletedDownloads() {
        val dm = downloadManager
        val repo = downloadRepository
        if (dm != null) {
            viewModelScope.launch { dm.clearCompleted() }
        } else if (repo != null) {
            viewModelScope.launch { repo.deleteCompleted() }
        } else {
            _uiState.update { state ->
                state.copy(downloadItems = state.downloadItems.filterNot { it.isCompleted })
            }
        }
    }

    fun clearAllDownloads() {
        val dm = downloadManager
        val repo = downloadRepository
        if (dm != null) {
            viewModelScope.launch { dm.clearAll() }
        } else if (repo != null) {
            viewModelScope.launch { repo.deleteAll() }
        } else {
            _uiState.update { state ->
                state.copy(downloadItems = emptyList())
            }
        }
    }

    fun addDownloadItem(
        fileName: String,
        url: String,
        totalBytes: Long,
        extension: String,
        downloadedBytes: Long = 0L,
        speedBytesPerSec: Long = 0L,
        isDownloading: Boolean = true,
        status: DownloadStatus = if (totalBytes > 0L && downloadedBytes >= totalBytes) DownloadStatus.COMPLETED else if (isDownloading) DownloadStatus.RUNNING else DownloadStatus.PAUSED,
        localUri: String? = null,
        mimeType: String = "*/*"
    ): String {
        val id = UUID.randomUUID().toString()
        val item = DownloadItem(
            id = id,
            fileName = fileName,
            url = url,
            totalBytes = totalBytes,
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = speedBytesPerSec,
            isDownloading = isDownloading,
            extension = extension,
            localUri = localUri,
            mimeType = mimeType,
            status = status
        )
        val repo = downloadRepository
        if (repo != null) {
            viewModelScope.launch { repo.upsert(item) }
        } else {
            _uiState.update { state ->
                state.copy(downloadItems = listOf(item) + state.downloadItems)
            }
        }
        return id
    }

    // Tool Menu Customization
    fun removeToolFromMenu(toolId: String) {
        _uiState.update { state ->
            if (toolId in state.activeToolMenuIds) {
                state.copy(
                    activeToolMenuIds = state.activeToolMenuIds - toolId,
                    availableToolMenuIds = (state.availableToolMenuIds - toolId) + toolId
                )
            } else {
                state
            }
        }
    }

    fun addToolToMenu(toolId: String) {
        _uiState.update { state ->
            if (toolId in state.availableToolMenuIds) {
                state.copy(
                    availableToolMenuIds = state.availableToolMenuIds - toolId,
                    activeToolMenuIds = state.activeToolMenuIds + toolId
                )
            } else {
                state
            }
        }
    }

    fun moveToolInMenu(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeToolMenuIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
                state.copy(activeToolMenuIds = list)
            } else {
                state
            }
        }
    }

    fun swapToolsInMenu(index1: Int, index2: Int) {
        _uiState.update { state ->
            val list = state.activeToolMenuIds.toMutableList()
            if (index1 in list.indices && index2 in list.indices && index1 != index2) {
                val temp = list[index1]
                list[index1] = list[index2]
                list[index2] = temp
                state.copy(activeToolMenuIds = list)
            } else {
                state
            }
        }
    }

    fun resetToolMenu() {
        _uiState.update { state ->
            state.copy(
                activeToolMenuIds = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
                availableToolMenuIds = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS
            )
        }
    }

    // Toolbar Customization (Min 4, Max 6)
    private fun persistToolbarPreferences() {
        val state = _uiState.value
        themePrefs?.edit()
            ?.putString("active_toolbar_tool_ids", state.activeToolbarToolIds.joinToString(","))
            ?.putBoolean("show_nav_bar_labels", state.showNavBarLabels)
            ?.putBoolean("show_contextual_refresh", state.showContextualRefresh)
            ?.putBoolean("show_tab_counter_badge", state.showTabCounterBadge)
            ?.putBoolean("always_show_forward", state.alwaysShowForwardButton)
            ?.putString("toolbar_position", state.toolbarPosition)
            ?.apply()
    }

    fun openToolbarCustomizeSheet() {
        _uiState.update { it.copy(showToolbarCustomizeSheet = true, showMenuSheet = false, showTabsSheet = false) }
    }

    fun closeToolbarCustomizeSheet() {
        _uiState.update { it.copy(showToolbarCustomizeSheet = false) }
    }

    fun setShowNavBarLabels(enabled: Boolean) {
        _uiState.update { it.copy(showNavBarLabels = enabled) }
        persistToolbarPreferences()
    }

    fun setShowContextualRefresh(enabled: Boolean) {
        _uiState.update { it.copy(showContextualRefresh = enabled) }
        persistToolbarPreferences()
    }

    fun setShowTabCounterBadge(enabled: Boolean) {
        _uiState.update { it.copy(showTabCounterBadge = enabled) }
        persistToolbarPreferences()
    }

    fun setAlwaysShowForwardButton(enabled: Boolean) {
        _uiState.update { it.copy(alwaysShowForwardButton = enabled) }
        persistToolbarPreferences()
    }

    fun setToolbarPosition(position: String) {
        val normalized = if (position.equals("Top", ignoreCase = true)) "Top" else "Bottom"
        _uiState.update { it.copy(toolbarPosition = normalized) }
        persistToolbarPreferences()
    }

    fun removeToolFromToolbar(toolId: String): Boolean {
        var removed = false
        _uiState.update { state ->
            if (state.activeToolbarToolIds.size > 4 && toolId in state.activeToolbarToolIds) {
                removed = true
                state.copy(
                    activeToolbarToolIds = state.activeToolbarToolIds - toolId,
                    availableToolbarToolIds = (state.availableToolbarToolIds - toolId) + toolId
                )
            } else {
                state
            }
        }
        if (removed) persistToolbarPreferences()
        return removed
    }

    fun addToolToToolbar(toolId: String): Boolean {
        var added = false
        _uiState.update { state ->
            if (state.activeToolbarToolIds.size < 6 && toolId in state.availableToolbarToolIds) {
                added = true
                state.copy(
                    availableToolbarToolIds = state.availableToolbarToolIds - toolId,
                    activeToolbarToolIds = state.activeToolbarToolIds + toolId
                )
            } else {
                state
            }
        }
        if (added) persistToolbarPreferences()
        return added
    }

    fun moveToolInToolbar(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeToolbarToolIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                val item = list.removeAt(fromIndex)
                list.add(toIndex, item)
                state.copy(activeToolbarToolIds = list)
            } else {
                state
            }
        }
        persistToolbarPreferences()
    }

    fun resetToolbar() {
        _uiState.update { state ->
            state.copy(
                activeToolbarToolIds = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
                availableToolbarToolIds = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
                showNavBarLabels = true,
                showContextualRefresh = true,
                showTabCounterBadge = true,
                alwaysShowForwardButton = true,
                toolbarPosition = "Bottom"
            )
        }
        persistToolbarPreferences()
    }

    // Tabs Sheet
    fun openTabsSheet() {
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.CaptureTabPreview)
        }
        _uiState.update { it.copy(showTabsSheet = true, showMenuSheet = false) }
    }

    fun closeTabsSheet() {
        _uiState.update { it.copy(showTabsSheet = false) }
    }

    fun toggleTabsSheet() {
        val opening = !_uiState.value.showTabsSheet
        if (opening && _uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.CaptureTabPreview)
        }
        _uiState.update { state ->
            val nextState = !state.showTabsSheet
            state.copy(showTabsSheet = nextState, showMenuSheet = false)
        }
    }

    fun updateTabPreview(tabId: String, preview: android.graphics.Bitmap) {
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId && !tab.isHome) tab.copy(previewBitmap = preview) else tab
                },
                incognitoTabs = state.incognitoTabs.map { tab ->
                    if (tab.id == tabId && !tab.isHome) tab.copy(previewBitmap = preview) else tab
                }
            )
        }
    }

    fun closeAllTabs(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        if (isIncognito) {
            exitIncognitoSession(clearTabs = true)
            _uiState.update { it.copy(showTabsSheet = false) }
            return
        }
        val freshTab = BrowserTab("tab-1-${UUID.randomUUID().toString().take(4)}", "Home", "", isHome = true)
        _uiState.update { state ->
            state.copy(
                tabs = listOf(freshTab),
                activeTabId = freshTab.id,
                isViewingWeb = false,
                currentUrl = "",
                searchInput = "",
                webPageTitle = "Home",
                canGoBack = false,
                canGoForward = false,
                isReaderModeActive = false,
                readerArticle = null,
                showFindInPage = false,
                showTabsSheet = false,
                lastClosedTab = null,
                showClosedTabPopup = false
            )
        }
    }

    fun closeOtherTabs(keepTabId: String = _uiState.value.activeTabId, isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        _uiState.update { state ->
            if (isIncognito) {
                val kept = state.incognitoTabs.firstOrNull { it.id == keepTabId } ?: state.incognitoTabs.lastOrNull()
                val updated = if (kept != null) listOf(kept) else emptyList()
                if (kept == null) {
                    state
                } else {
                    state.copy(
                        incognitoTabs = updated,
                        activeTabId = kept.id,
                        isViewingWeb = !kept.isHome,
                        currentUrl = kept.url,
                        searchInput = kept.url,
                        webPageTitle = kept.title
                    )
                }
            } else {
                val kept = state.tabs.firstOrNull { it.id == keepTabId } ?: state.tabs.lastOrNull()
                if (kept == null) {
                    state
                } else {
                    state.copy(
                        tabs = listOf(kept),
                        activeTabId = kept.id,
                        isViewingWeb = !kept.isHome,
                        currentUrl = kept.url,
                        searchInput = kept.url,
                        webPageTitle = kept.title
                    )
                }
            }
        }
    }

    fun setIncognitoMode(isIncognito: Boolean) {
        if (isIncognito) {
            val state = _uiState.value
            if (state.incognitoTabs.isEmpty()) {
                addNewTab(isIncognito = true)
                return
            }
            val targetTab = state.incognitoTabs.firstOrNull { it.id == state.activeTabId }
                ?: state.incognitoTabs.last()
            _uiState.update { current ->
                current.copy(
                    isIncognitoMode = true,
                    activeTabId = targetTab.id,
                    isViewingWeb = !targetTab.isHome,
                    currentUrl = targetTab.url,
                    searchInput = targetTab.url,
                    webPageTitle = targetTab.title,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false
                )
            }
        } else {
            val state = _uiState.value
            val targetTab = state.tabs.firstOrNull { it.id == state.activeTabId }
                ?: state.tabs.lastOrNull()
                ?: BrowserTab("tab-1", "Home", "", isHome = true)
            _uiState.update { current ->
                current.copy(
                    isIncognitoMode = false,
                    activeTabId = targetTab.id,
                    isViewingWeb = !targetTab.isHome,
                    currentUrl = targetTab.url,
                    searchInput = targetTab.url,
                    webPageTitle = targetTab.title,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false
                )
            }
        }
    }

    fun addNewTab(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        val count = if (isIncognito) _uiState.value.incognitoTabs.size + 1 else _uiState.value.tabs.size + 1
        val newId = if (isIncognito) "incog-tab-$count-${UUID.randomUUID().toString().take(4)}" else "tab-$count-${UUID.randomUUID().toString().take(4)}"
        val newTab = BrowserTab(newId, "New Tab", "", isHome = true, isIncognito = isIncognito)
        _uiState.update { state ->
            if (isIncognito) {
                state.copy(
                    incognitoTabs = state.incognitoTabs + newTab,
                    activeTabId = newId,
                    isIncognitoMode = true,
                    isViewingWeb = false,
                    currentUrl = "",
                    searchInput = "",
                    webPageTitle = "New Tab",
                    showTabsSheet = false
                )
            } else {
                state.copy(
                    tabs = state.tabs + newTab,
                    activeTabId = newId,
                    isIncognitoMode = false,
                    isViewingWeb = false,
                    currentUrl = "",
                    searchInput = "",
                    webPageTitle = "New Tab",
                    showTabsSheet = false
                )
            }
        }
    }

    fun selectTab(tabId: String) {
        val currentList = if (_uiState.value.isIncognitoMode) _uiState.value.incognitoTabs else _uiState.value.tabs
        val tab = currentList.firstOrNull { it.id == tabId }
            ?: _uiState.value.tabs.firstOrNull { it.id == tabId }
            ?: _uiState.value.incognitoTabs.firstOrNull { it.id == tabId }
            ?: return
        _uiState.update {
            it.copy(
                activeTabId = tabId,
                isIncognitoMode = tab.isIncognito,
                isViewingWeb = !tab.isHome,
                currentUrl = tab.url,
                searchInput = tab.url,
                webPageTitle = tab.title,
                isReaderModeActive = false,
                readerArticle = null,
                showFindInPage = false,
                showTabsSheet = false
            )
        }
    }

    fun closeTab(tabId: String) {
        var clearedAllIncognito = false
        _uiState.update { state ->
            val targetIsIncognito = state.incognitoTabs.any { it.id == tabId }
            if (targetIsIncognito || state.isIncognitoMode) {
                val remaining = state.incognitoTabs.filterNot { it.id == tabId }
                if (remaining.isEmpty()) {
                    clearedAllIncognito = true
                    val normalTab = state.tabs.lastOrNull() ?: BrowserTab("tab-1", "Home", "", isHome = true)
                    val ensuredTabs = if (state.tabs.isEmpty()) listOf(normalTab) else state.tabs
                    state.copy(
                        tabs = ensuredTabs,
                        incognitoTabs = emptyList(),
                        activeTabId = normalTab.id,
                        isIncognitoMode = false,
                        isViewingWeb = !normalTab.isHome,
                        currentUrl = normalTab.url,
                        searchInput = normalTab.url,
                        webPageTitle = normalTab.title,
                        isReaderModeActive = false,
                        readerArticle = null,
                        showFindInPage = false,
                        lastClosedTab = null,
                        showClosedTabPopup = false
                    )
                } else {
                    val nextActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                    val activeTab = remaining.firstOrNull { it.id == nextActive } ?: remaining.last()
                    state.copy(
                        incognitoTabs = remaining,
                        activeTabId = activeTab.id,
                        isIncognitoMode = true,
                        isViewingWeb = !activeTab.isHome,
                        currentUrl = activeTab.url,
                        searchInput = activeTab.url,
                        webPageTitle = activeTab.title,
                        lastClosedTab = null,
                        showClosedTabPopup = false
                    )
                }
            } else {
                val closed = state.tabs.firstOrNull { it.id == tabId }
                val remaining = state.tabs.filterNot { it.id == tabId }
                if (remaining.isEmpty()) {
                    val freshTab = BrowserTab(
                        id = "tab-${UUID.randomUUID().toString().take(8)}",
                        title = "Home",
                        url = "",
                        isHome = true
                    )
                    state.copy(
                        tabs = listOf(freshTab),
                        activeTabId = freshTab.id,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "Home",
                        canGoBack = false,
                        canGoForward = false,
                        isReaderModeActive = false,
                        readerArticle = null,
                        showFindInPage = false,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null
                    )
                } else {
                    val nextActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                    val activeTab = remaining.firstOrNull { it.id == nextActive } ?: remaining.last()
                    state.copy(
                        tabs = remaining,
                        activeTabId = activeTab.id,
                        isViewingWeb = !activeTab.isHome,
                        currentUrl = activeTab.url,
                        searchInput = activeTab.url,
                        webPageTitle = activeTab.title,
                        isDesktopSite = activeTab.isDesktopSite,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null
                    )
                }
            }
        }
        if (clearedAllIncognito) {
            _webViewCommands.tryEmit(WebViewCommand.ClearPrivateSession)
        }
    }

    fun undoCloseTab() {
        val closed = _uiState.value.lastClosedTab ?: return
        _uiState.update { state ->
            if (closed.isIncognito) {
                val updatedIncognito = state.incognitoTabs.filterNot { it.id == closed.id } + closed
                state.copy(
                    incognitoTabs = updatedIncognito,
                    activeTabId = closed.id,
                    isIncognitoMode = true,
                    isViewingWeb = !closed.isHome,
                    currentUrl = closed.url,
                    searchInput = closed.url,
                    webPageTitle = closed.title,
                    isDesktopSite = closed.isDesktopSite,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false,
                    lastClosedTab = null,
                    showClosedTabPopup = false
                )
            } else {
                val updatedTabs = state.tabs.filterNot { it.id == closed.id } + closed
                state.copy(
                    tabs = updatedTabs,
                    activeTabId = closed.id,
                    isIncognitoMode = false,
                    isViewingWeb = !closed.isHome,
                    currentUrl = closed.url,
                    searchInput = closed.url,
                    webPageTitle = closed.title,
                    isDesktopSite = closed.isDesktopSite,
                    isReaderModeActive = false,
                    readerArticle = null,
                    showFindInPage = false,
                    lastClosedTab = null,
                    showClosedTabPopup = false
                )
            }
        }
    }

    fun dismissClosedTabPopup() {
        _uiState.update { it.copy(showClosedTabPopup = false) }
    }

    fun setThemeMode(mode: ThemeMode) {
        themePrefs?.edit()?.putString("theme_mode", mode.name)?.apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun setUseDynamicColors(enabled: Boolean) {
        themePrefs?.edit()?.putBoolean("use_dynamic_colors", enabled)?.apply()
        _uiState.update { it.copy(useDynamicColors = enabled) }
    }

    fun setUseDynamicIcons(enabled: Boolean) {
        themePrefs?.edit()?.putBoolean("use_dynamic_icons", enabled)?.apply()
        themeAppContext?.let { ctx ->
            com.example.ui.theme.DynamicIconManager.applyDynamicLauncherIcon(ctx, enabled)
        }
        _uiState.update { it.copy(useDynamicIcons = enabled) }
    }

    fun setReduceAnimations(reduce: Boolean) {
        _uiState.update { it.copy(reduceAnimations = reduce) }
    }

    fun setAnimationScale(scale: Float) {
        _uiState.update { it.copy(animationScale = scale) }
    }

    fun setDefaultSearchEngine(engine: String) {
        _uiState.update { it.copy(defaultSearchEngine = engine) }
    }

    fun setUiGradient(gradientId: String?) {
        _uiState.update { it.copy(uiGradientId = gradientId) }
    }

    fun setHomeWallpaper(mode: String, style: String = _uiState.value.wallpaperStyle) {
        _uiState.update { it.copy(wallpaperMode = mode, wallpaperStyle = style) }
    }

    fun setSingleAppColor(colorHex: Long) {
        _uiState.update {
            it.copy(
                customPrimaryHex = colorHex,
                customIconBgHex = null,
                isDualColorActive = false
            )
        }
    }

    fun setDualAppColor(darkHex: Long, lightHex: Long) {
        _uiState.update {
            it.copy(
                customPrimaryHex = darkHex,
                customIconBgHex = lightHex,
                isDualColorActive = true
            )
        }
    }

    fun resetAppColor() {
        _uiState.update {
            it.copy(
                customPrimaryHex = null,
                customIconBgHex = null,
                isDualColorActive = false
            )
        }
    }

    // Content Blocker Settings Actions
    fun setAdBlockerEnabled(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setAdBlockerEnabled(enabled)
    }

    fun setAdBlockerMode(mode: com.example.blocker.AdBlockerMode) {
        com.example.blocker.ContentBlockerEngine.setAdBlockerMode(mode)
    }

    fun setTrackerBlockerEnabled(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setTrackerBlockerEnabled(enabled)
    }

    fun setMalwareBlockerEnabled(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setMalwareBlockerEnabled(enabled)
    }

    fun setPopupBlockerEnabled(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setPopupBlockerEnabled(enabled)
    }

    fun setAutoUpdateFilters(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setAutoUpdateFilters(enabled)
    }

    fun setUseAllFilterLists(enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setUseAllFilterLists(enabled)
    }

    fun importCustomFilterList(
        context: android.content.Context,
        uri: android.net.Uri,
        category: com.example.blocker.BlockerCategory
    ) {
        val result = com.example.blocker.ContentBlockerEngine.importCustomFilterList(context, uri, category)
        result.onSuccess { imported ->
            postStatusNotice("Imported ${imported.name} (${imported.ruleCount} rules)")
        }.onFailure { err ->
            postStatusNotice(err.message ?: "Failed to import filter list")
        }
    }

    fun setCustomFilterListEnabled(id: String, enabled: Boolean) {
        com.example.blocker.ContentBlockerEngine.setCustomFilterListEnabled(id, enabled)
    }

    fun removeCustomFilterList(id: String) {
        com.example.blocker.ContentBlockerEngine.removeCustomFilterList(id)
    }

    fun syncBlockerFilters() {
        com.example.blocker.ContentBlockerEngine.syncFilterLists(forceRefresh = true)
    }

    fun resetBlockerCounters() {
        com.example.blocker.ContentBlockerEngine.resetBlockedCounters()
    }

    // Unified Browser Tool Dispatcher (shared by MenuBottomSheet & BottomToolbar)
    fun executeBrowserTool(toolId: String) {
        val state = _uiState.value
        when (toolId) {
            "history" -> openHistoryScreen()
            "offline" -> openOfflinePagesDialog()
            "downloads" -> openDownloadScreen()
            "bookmarks" -> openBookmarkScreen()
            "desktop" -> {
                toggleDesktopSite()
                closeMenuSheet()
            }
            "find" -> {
                closeMenuSheet()
                if (state.isViewingWeb) {
                    _uiState.update { it.copy(showFindInPage = true) }
                } else {
                    postStatusNotice("Open a webpage to use Find in page")
                }
            }
            "share" -> {
                closeMenuSheet()
                if (state.isViewingWeb && state.currentUrl.isNotBlank()) {
                    val targetUrl = state.currentUrl.trim()
                    val targetTitle = state.webPageTitle.ifBlank { "Browson Browser" }
                    _uiState.update { it.copy(pendingShareRequest = targetTitle to targetUrl) }
                } else {
                    postStatusNotice("Open a webpage to share its URL")
                }
            }
            "dark_mode" -> {
                val nextMode = when (state.themeMode) {
                    ThemeMode.LIGHT -> ThemeMode.DARK
                    ThemeMode.DARK -> ThemeMode.AMOLED
                    ThemeMode.AMOLED -> ThemeMode.LIGHT
                    ThemeMode.SYSTEM -> ThemeMode.DARK
                }
                setThemeMode(nextMode)
            }
            "translate" -> {
                closeMenuSheet()
                if (state.isViewingWeb && state.currentUrl.isNotBlank()) {
                    _uiState.update { it.copy(showTranslateDialog = true) }
                } else {
                    postStatusNotice("Open a webpage to translate")
                }
            }
            "incognito" -> {
                closeMenuSheet()
                toggleIncognitoBrowsing()
            }
            "reader" -> {
                closeMenuSheet()
                if (!state.isViewingWeb) {
                    postStatusNotice("Open a webpage to use Reader mode")
                } else if (state.isReaderModeActive) {
                    _uiState.update { it.copy(isReaderModeActive = false, readerArticle = null) }
                } else {
                    _uiState.update { it.copy(isReaderLoading = true) }
                    _webViewCommands.tryEmit(WebViewCommand.ExtractReaderContent)
                }
            }
            "print" -> {
                closeMenuSheet()
                if (state.isViewingWeb) {
                    _webViewCommands.tryEmit(WebViewCommand.SaveAsPdf)
                } else {
                    postStatusNotice("Open a webpage to save as PDF")
                }
            }
            "screenshot" -> {
                closeMenuSheet()
                if (state.isViewingWeb) {
                    _webViewCommands.tryEmit(WebViewCommand.CaptureScreenshot)
                } else {
                    postStatusNotice("Open a webpage to capture a screenshot")
                }
            }
            "clear_data" -> {
                closeMenuSheet()
                _uiState.update { it.copy(showClearDataDialog = true) }
            }
            "zoom" -> {
                closeMenuSheet()
                _uiState.update { it.copy(showZoomBar = !it.showZoomBar) }
            }
            "qr_code" -> {
                closeMenuSheet()
                _uiState.update { it.copy(showQrScannerDialog = true) }
            }
            "ad_block" -> openSettingsScreen(SettingsMenuPage.ADS_BLOCKER)
            "full_screen" -> {
                closeMenuSheet()
                _uiState.update {
                    val next = !it.isFullScreenMode
                    it.copy(
                        isFullScreenMode = next,
                        statusNotice = if (next) "Full screen enabled" else "Full screen exited"
                    )
                }
            }
            "cookie" -> {
                closeMenuSheet()
                _uiState.update { it.copy(showCookieManagerDialog = true) }
            }
            "view_source" -> {
                closeMenuSheet()
                if (state.isViewingWeb) {
                    _uiState.update { it.copy(showViewSourceDialog = true, pageHtmlSource = "Loading HTML source...") }
                    _webViewCommands.tryEmit(WebViewCommand.ExtractHtmlSource)
                } else {
                    postStatusNotice("Open a webpage to inspect HTML source")
                }
            }
            "voice_search" -> {
                closeMenuSheet()
                _voiceSearchRequests.tryEmit(Unit)
            }
            "night_light" -> {
                closeMenuSheet()
                _uiState.update {
                    val next = !it.isBlueLightFilterEnabled
                    it.copy(
                        isBlueLightFilterEnabled = next,
                        statusNotice = if (next) "Blue light filter enabled" else "Blue light filter disabled"
                    )
                }
            }
            "new_tab" -> {
                closeMenuSheet()
                addNewTab()
            }
            "home" -> {
                closeMenuSheet()
                goHome()
            }
            "nav_back" -> goBack()
            "nav_forward" -> goForward()
            "nav_refresh" -> reloadOrStopCurrentPage()
            "nav_home" -> goHome()
            "nav_tabs" -> toggleTabsSheet()
            "nav_menu" -> openMenuSheet()
        }
    }

    fun toggleDesktopSite() {
        val next = !_uiState.value.isDesktopSite
        themePrefs?.edit()?.putBoolean("is_desktop_site", next)?.apply()
        _uiState.update { state ->
            val updatedTabs = if (state.isIncognitoMode) {
                state
            } else {
                state.copy(
                    tabs = state.tabs.map { tab ->
                        if (tab.id == state.activeTabId && !tab.isHome) tab.copy(isDesktopSite = next) else tab
                    }
                )
            }
            val syncedState = if (state.isIncognitoMode) {
                updatedTabs.copy(
                    incognitoTabs = state.incognitoTabs.map { tab ->
                        if (tab.id == state.activeTabId && !tab.isHome) tab.copy(isDesktopSite = next) else tab
                    }
                )
            } else {
                updatedTabs
            }
            syncedState.copy(
                isDesktopSite = next,
                statusNotice = if (next) "Desktop site enabled" else "Mobile site enabled"
            )
        }
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.Reload)
        }
    }

    fun setDesktopSite(enabled: Boolean) {
        themePrefs?.edit()?.putBoolean("is_desktop_site", enabled)?.apply()
        _uiState.update { state ->
            state.copy(
                isDesktopSite = enabled,
                tabs = state.tabs.map { tab ->
                    if (tab.id == state.activeTabId && !tab.isHome) tab.copy(isDesktopSite = enabled) else tab
                },
                incognitoTabs = state.incognitoTabs.map { tab ->
                    if (tab.id == state.activeTabId && !tab.isHome) tab.copy(isDesktopSite = enabled) else tab
                }
            )
        }
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.Reload)
        }
    }

    fun toggleIncognitoBrowsing() {
        val currentlyIncognito = _uiState.value.isIncognitoMode
        if (!currentlyIncognito) {
            if (_uiState.value.incognitoTabs.isEmpty()) {
                addNewTab(isIncognito = true)
            } else {
                setIncognitoMode(true)
            }
            postStatusNotice("Incognito mode enabled (History & bookmarks disabled)")
        } else {
            exitIncognitoSession(clearTabs = true)
        }
    }

    fun exitIncognitoSession(clearTabs: Boolean = true) {
        _uiState.update { state ->
            val normalTab = state.tabs.lastOrNull() ?: BrowserTab("tab-1", "Home", "", isHome = true)
            val ensuredTabs = if (state.tabs.isEmpty()) listOf(normalTab) else state.tabs
            state.copy(
                tabs = ensuredTabs,
                incognitoTabs = if (clearTabs) emptyList() else state.incognitoTabs,
                isIncognitoMode = false,
                activeTabId = normalTab.id,
                isViewingWeb = !normalTab.isHome,
                currentUrl = normalTab.url,
                searchInput = normalTab.url,
                webPageTitle = normalTab.title,
                isReaderModeActive = false,
                readerArticle = null,
                showFindInPage = false,
                showAddBookmarkDialog = false,
                statusNotice = "Exited Incognito mode"
            )
        }
        _webViewCommands.tryEmit(WebViewCommand.ClearPrivateSession)
    }

    fun setFindInPageVisible(visible: Boolean) {
        _uiState.update { it.copy(showFindInPage = visible) }
    }

    fun setWebTextZoom(percent: Int) {
        val clamped = percent.coerceIn(50, 200)
        _uiState.update { it.copy(webTextZoomPercent = clamped) }
    }

    fun dismissZoomBar() {
        _uiState.update { it.copy(showZoomBar = false) }
    }

    fun setFullScreenMode(enabled: Boolean) {
        _uiState.update { it.copy(isFullScreenMode = enabled) }
    }

    fun onReaderContentExtracted(article: ReaderArticle?) {
        if (article != null) {
            _uiState.update {
                it.copy(
                    isReaderLoading = false,
                    isReaderModeActive = true,
                    readerArticle = article
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isReaderLoading = false,
                    isReaderModeActive = false,
                    statusNotice = "Reader view unavailable for this page"
                )
            }
        }
    }

    fun closeReaderMode() {
        _uiState.update { it.copy(isReaderModeActive = false, readerArticle = null, isReaderLoading = false) }
    }

    fun onHtmlSourceExtracted(html: String) {
        _uiState.update {
            it.copy(
                pageHtmlSource = html.ifBlank { "<!-- Empty HTML document -->" }
            )
        }
    }

    fun dismissViewSourceDialog() {
        _uiState.update { it.copy(showViewSourceDialog = false, pageHtmlSource = "") }
    }

    fun translateCurrentPage(targetLangCode: String) {
        val currentUrl = _uiState.value.currentUrl
        _uiState.update { it.copy(showTranslateDialog = false) }
        if (currentUrl.isNotBlank()) {
            val translatedUrl = SystemWebViewEngine.buildTranslateUrl(currentUrl, targetLangCode)
            if (translatedUrl.isNotBlank()) {
                navigateToUrl(translatedUrl, "Translated Page")
            }
        }
    }

    fun dismissTranslateDialog() {
        _uiState.update { it.copy(showTranslateDialog = false) }
    }

    fun dismissCookieManagerDialog() {
        _uiState.update { it.copy(showCookieManagerDialog = false) }
    }

    fun dismissQrScannerDialog() {
        _uiState.update { it.copy(showQrScannerDialog = false) }
    }

    fun openOfflinePagesDialog() {
        closeMenuSheet()
        _uiState.update { it.copy(showOfflinePagesDialog = true) }
    }

    fun dismissOfflinePagesDialog() {
        _uiState.update { it.copy(showOfflinePagesDialog = false) }
    }

    fun refreshOfflinePages(context: Context) {
        val list = SystemWebViewEngine.loadOfflinePages(context)
        _uiState.update { it.copy(offlinePages = list) }
    }

    fun requestSaveCurrentPageOffline() {
        if (_uiState.value.isViewingWeb) {
            _webViewCommands.tryEmit(WebViewCommand.SaveOfflineArchive)
        } else {
            postStatusNotice("Open a webpage to save it offline")
        }
    }

    fun onOfflinePageSaved(context: Context, saved: OfflinePageItem?) {
        refreshOfflinePages(context)
        postStatusNotice(if (saved != null) "Saved \"${saved.title}\" for offline reading" else "Could not save offline page")
    }

    fun openOfflinePage(item: OfflinePageItem) {
        _uiState.update { it.copy(showOfflinePagesDialog = false) }
        navigateToUrl("file://${item.filePath}", item.title)
    }

    fun deleteOfflinePage(context: Context, id: String) {
        val updated = SystemWebViewEngine.deleteOfflinePage(context, id)
        _uiState.update { it.copy(offlinePages = updated) }
    }

    fun dismissClearDataDialog() {
        _uiState.update { it.copy(showClearDataDialog = false) }
    }

    fun performClearBrowsingData(clearHistory: Boolean, clearCookies: Boolean, clearCache: Boolean) {
        _uiState.update { it.copy(showClearDataDialog = false) }
        if (clearHistory) {
            deleteHistory(null)
        }
        if (clearCookies || clearCache) {
            if (_uiState.value.isViewingWeb) {
                _webViewCommands.tryEmit(WebViewCommand.ClearWebData(clearCache = clearCache, clearCookies = clearCookies))
            } else {
                SystemWebViewEngine.clearAllWebViewData(
                    webView = null,
                    clearCache = clearCache,
                    clearCookies = clearCookies
                )
            }
        }
        postStatusNotice("Selected browsing data cleared")
    }

    fun onScreenshotCaptured(result: ScreenshotResult?) {
        if (result != null) {
            _uiState.update { it.copy(capturedScreenshot = result) }
        } else {
            postStatusNotice("Unable to capture screenshot")
        }
    }

    fun dismissScreenshotPreview() {
        _uiState.update { it.copy(capturedScreenshot = null) }
    }

    fun setVoiceSearchFallbackVisible(visible: Boolean) {
        _uiState.update { it.copy(showVoiceSearchDialog = visible) }
    }

    fun consumePendingShareRequest() {
        _uiState.update { it.copy(pendingShareRequest = null) }
    }

    fun postStatusNotice(message: String) {
        _uiState.update { it.copy(statusNotice = message) }
    }

    fun consumeStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    // Engine & Privacy Settings synchronized with SettingsScreen and SystemWebViewEngine
    fun setJavaScriptEnabled(enabled: Boolean) {
        _uiState.update { it.copy(javaScriptEnabled = enabled) }
    }

    fun setAcceptCookies(enabled: Boolean) {
        _uiState.update { it.copy(acceptCookies = enabled) }
    }

    fun setBlockThirdPartyCookies(enabled: Boolean) {
        _uiState.update { it.copy(blockThirdPartyCookies = enabled) }
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(safeBrowsingEnabled = enabled) }
    }

    fun setHttpsOnlyMode(enabled: Boolean) {
        _uiState.update { it.copy(httpsOnlyMode = enabled) }
    }

    fun setForceDarkWeb(enabled: Boolean) {
        _uiState.update { it.copy(forceDarkWeb = enabled) }
    }

    fun setForceEnableZoom(enabled: Boolean) {
        _uiState.update { it.copy(forceEnableZoom = enabled) }
    }
}
