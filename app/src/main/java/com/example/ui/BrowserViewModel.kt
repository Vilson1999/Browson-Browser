package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BrowserPreferencesStore
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsStore
import com.example.dns.CustomDnsValidator
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.network.DnsProvider
import com.example.network.SearchSettingsStore
import com.example.network.SearchSuggestionService
import com.example.network.WebViewDnsResolver
import com.example.ui.components.extractDomain
import com.example.ui.components.normalizeUrl
import com.example.ui.components.resolveSearchOrUrl
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewOptimizationProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class ThemeMode {
    SYSTEM, DARK, LIGHT, AMOLED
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
    val materialDesignUi: Boolean = false,
    val showSettingsScreen: Boolean = false,
    val initialSettingsSubPage: SettingsMenuPage? = null,
    val showPrivacyDashboardScreen: Boolean = false,
    val showHistoryScreen: Boolean = false,
    val showDownloadScreen: Boolean = false,
    val showBookmarkScreen: Boolean = false,
    val historyItems: List<HistoryItem> = emptyList(),
    val downloadItems: List<DownloadItem> = emptyList(),
    val activeToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    val availableToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
    val activeToolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    val availableToolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
    val reduceAnimations: Boolean = false,
    val animationScale: Float = 0.75f,
    val defaultSearchEngine: String = "Google",
    val searchSuggestionsEnabled: Boolean = true,
    val searchSuggestions: List<String> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val uiGradientId: String? = null,
    val wallpaperMode: String = "SYSTEM",
    val wallpaperStyle: String = "mesh_prism",
    val customPrimaryHex: Long? = null,
    val customIconBgHex: Long? = null,
    val isDualColorActive: Boolean = false,
    val showSpeedDialsOnHome: Boolean = true,
    val showBookmarksOnHome: Boolean = true,
    val showRecentOnHome: Boolean = true,
    val desktopMode: Boolean = false,
    val javaScriptEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val adBlockEnabled: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val textZoomPercent: Int = 100,
    val isFullscreen: Boolean = false,
    val findInPageRequested: Boolean = false,
    val readerModeActive: Boolean = false,
    val clearCacheTrigger: Int = 0,
    val dnsProvider: DnsProvider = DnsProvider.ADGUARD,
    val customDnsServers: List<CustomDnsServer> = emptyList(),
    val activeCustomDnsId: String? = null,
    val safeBrowsingEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = false,
    val adsBlockedCount: Int = 0,
    val dnsBlockedCount: Int = 0,
    val lastResolvedHost: String? = null,
    val lastResolvedIp: String? = null,
    val lastDnsLatencyMs: Long = 0L,
    val navigationTriggerId: Long = 0L,
    val tabNavTriggers: Map<String, Long> = emptyMap(),
    val webCommand: Pair<Long, String>? = null,
    val hideBarsOnScroll: Boolean = true,
    val areWebBarsVisible: Boolean = true,
    val showTabBarOverlay: Boolean = false,
    val webViewProfile: WebViewOptimizationProfile = WebViewOptimizationProfile.BALANCED,
    val tabPreviews: Map<String, Bitmap> = emptyMap()
) {
    val activeCustomDns: CustomDnsServer?
        get() = customDnsServers.firstOrNull { it.id == activeCustomDnsId }

    val activeDnsLabel: String
        get() = activeCustomDns?.name ?: dnsProvider.label
}

class BrowserViewModel(
    private val suggestionService: SearchSuggestionService,
    private val suggestionDebounceMs: Long = 220L
) : ViewModel() {

    constructor() : this(SearchSuggestionService(), 220L)

    private val now = System.currentTimeMillis()
    private var suggestionJob: Job? = null
    private var activeSuggestionQuery: String = ""
    private var persistenceAttached = false
    private var bookmarkRepository: BookmarkRepository? = null
    private var historyRepository: HistoryRepository? = null
    private var downloadRepository: DownloadRepository? = null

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
            tabs = listOf(BrowserTab("tab-1", "Home", "", isHome = true)),
            historyItems = listOf(
                HistoryItem(UUID.randomUUID().toString(), "Google Search", "https://www.google.com", now - 5 * 60_000),
                HistoryItem(UUID.randomUUID().toString(), "Android Developers - Jetpack Compose", "https://developer.android.com/jetpack/compose", now - 25 * 60_000),
                HistoryItem(UUID.randomUUID().toString(), "GitHub - Browson Source Code", "https://github.com", now - 80 * 60_000),
                HistoryItem(UUID.randomUUID().toString(), "Wikipedia - Material Design 3", "https://en.wikipedia.org/wiki/Material_Design", now - 180 * 60_000),
                HistoryItem(UUID.randomUUID().toString(), "Reddit - r/AndroidDev Community", "https://www.reddit.com/r/androiddev", now - 24 * 3600_000L),
                HistoryItem(UUID.randomUUID().toString(), "YouTube - Android 15 Full Review", "https://www.youtube.com", now - 36 * 3600_000L)
            )
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    fun attachPersistence(context: Context) {
        if (persistenceAttached) return
        persistenceAttached = true
        val appContext = context.applicationContext
        BrowserPreferencesStore.init(appContext)
        SearchSettingsStore.init(appContext)

        _uiState.update { BrowserPreferencesStore.applyToState(it) }

        val db = BrowsonDatabase.getInstance(appContext)
        val bmRepo = BookmarkRepository(db.bookmarkDao()).also { bookmarkRepository = it }
        val histRepo = HistoryRepository(db.historyDao()).also { historyRepository = it }
        val dlRepo = DownloadRepository(db.downloadDao()).also { downloadRepository = it }

        val defaultBookmarks = _uiState.value.bookmarks
        val defaultHistory = _uiState.value.historyItems

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                bmRepo.seedInitialDataIfNeeded(appContext, DEFAULT_BOOKMARK_FOLDERS, defaultBookmarks)
            }
            launch {
                bmRepo.allFolders.collect { folders ->
                    if (folders.isNotEmpty()) {
                        _uiState.update { it.copy(bookmarkFolders = folders) }
                    }
                }
            }
            launch {
                bmRepo.allBookmarks.collect { items ->
                    _uiState.update { it.copy(bookmarks = items) }
                }
            }
        }

        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                histRepo.seedInitialHistoryIfNeeded(appContext, defaultHistory)
            }
            histRepo.allHistory.collect { items ->
                _uiState.update { it.copy(historyItems = items) }
            }
        }

        viewModelScope.launch {
            dlRepo.allDownloads.collect { items ->
                _uiState.update { it.copy(downloadItems = items) }
            }
        }
    }

    private fun persistSettings() {
        BrowserPreferencesStore.saveSettings(_uiState.value)
    }

    private fun persistNormalTabs() {
        val state = _uiState.value
        BrowserPreferencesStore.saveNormalTabs(
            tabs = state.tabs,
            activeTabId = if (!state.isIncognitoMode) state.activeTabId else null
        )
    }

    fun flushPersistence() {
        persistSettings()
        persistNormalTabs()
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    fun updateSearchInput(query: String) {
        _uiState.update { it.copy(searchInput = query) }
        requestSearchSuggestions(query)
    }

    fun requestSearchSuggestions(query: String) {
        suggestionJob?.cancel()
        val trimmed = query.trim()
        val enabled = _uiState.value.searchSuggestionsEnabled
        if (!enabled ||
            trimmed.isEmpty() ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("view-source:", ignoreCase = true)
        ) {
            activeSuggestionQuery = ""
            _uiState.update { it.copy(searchSuggestions = emptyList(), isLoadingSuggestions = false) }
            return
        }

        activeSuggestionQuery = trimmed
        suggestionJob = viewModelScope.launch {
            if (suggestionDebounceMs > 0L) {
                delay(suggestionDebounceMs)
            }
            if (!_uiState.value.searchSuggestionsEnabled || activeSuggestionQuery != trimmed) {
                return@launch
            }
            _uiState.update { it.copy(isLoadingSuggestions = true) }
            val results = suggestionService.fetchSuggestions(trimmed)
            _uiState.update { state ->
                if (!state.searchSuggestionsEnabled || activeSuggestionQuery != trimmed) {
                    state.copy(
                        searchSuggestions = if (!state.searchSuggestionsEnabled) emptyList() else state.searchSuggestions,
                        isLoadingSuggestions = false
                    )
                } else {
                    state.copy(searchSuggestions = results, isLoadingSuggestions = false)
                }
            }
        }
    }

    fun clearSearchSuggestions() {
        suggestionJob?.cancel()
        activeSuggestionQuery = ""
        _uiState.update { it.copy(searchSuggestions = emptyList(), isLoadingSuggestions = false) }
    }

    fun submitSearch(query: String = _uiState.value.searchInput) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        clearSearchSuggestions()
        val state = _uiState.value
        val targetUrl = SystemWebViewEngine.formatAddressOrSearch(
            input = trimmed,
            engineName = state.defaultSearchEngine,
            httpsOnly = state.httpsOnlyMode
        )
        val initialTitle = if (SystemWebViewEngine.isValidWebsite(trimmed)) extractDomain(targetUrl) else trimmed
        navigateToUrl(targetUrl, initialTitle)
    }

    fun navigateToUrl(url: String, title: String? = null) {
        clearSearchSuggestions()
        val pageTitle = title ?: extractDomain(url)
        val visitId = UUID.randomUUID().toString()
        val visitTimestamp = System.currentTimeMillis()
        var shouldRecordHistory = false
        _uiState.update { state ->
            shouldRecordHistory = url.isNotBlank() && !state.isIncognitoMode
            val updatedHistory = if (shouldRecordHistory) {
                listOf(HistoryItem(visitId, pageTitle, url, visitTimestamp)) +
                    state.historyItems.filterNot { it.url == url }
            } else {
                state.historyItems
            }
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) {
                    tab.copy(title = pageTitle, url = url, isHome = false, canGoBack = true, canGoForward = false)
                } else tab
            }
            val nextTabTrigger = (state.tabNavTriggers[state.activeTabId] ?: 0L) + 1L
            state.copy(
                currentUrl = url,
                searchInput = url,
                isViewingWeb = true,
                webPageTitle = pageTitle,
                canGoBack = true,
                canGoForward = false,
                historyItems = updatedHistory,
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(updateTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(updateTab) else state.incognitoTabs,
                readerModeActive = false,
                areWebBarsVisible = true,
                navigationTriggerId = state.navigationTriggerId + 1,
                tabNavTriggers = state.tabNavTriggers + (state.activeTabId to nextTabTrigger),
                tabPreviews = state.tabPreviews - state.activeTabId
            )
        }
        persistNormalTabs()
        if (shouldRecordHistory) {
            viewModelScope.launch(Dispatchers.IO) {
                historyRepository?.recordVisit(url, pageTitle, timestamp = visitTimestamp, id = visitId)
            }
        }
    }

    fun onWebPageNavigated(
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        recordHistory: Boolean
    ) {
        onTabPageNavigated(
            tabId = _uiState.value.activeTabId,
            url = url,
            title = title,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            recordHistory = recordHistory
        )
    }

    fun onTabPageNavigated(
        tabId: String,
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        recordHistory: Boolean
    ) {
        if (url.isBlank()) return
        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: extractDomain(url)
        val visitId = UUID.randomUUID().toString()
        val visitTimestamp = System.currentTimeMillis()
        var shouldRecord = false
        _uiState.update { state ->
            val targetIsIncognito = when {
                state.incognitoTabs.any { it.id == tabId } -> true
                state.tabs.any { it.id == tabId } -> false
                else -> state.isIncognitoMode
            }
            shouldRecord = recordHistory && !targetIsIncognito
            val updatedHistory = if (shouldRecord) {
                listOf(HistoryItem(visitId, resolvedTitle, url, visitTimestamp)) +
                    state.historyItems.filterNot { it.url == url }
            } else {
                state.historyItems
            }
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        title = resolvedTitle,
                        url = url,
                        isHome = false,
                        canGoBack = canGoBack || !tab.isHome,
                        canGoForward = canGoForward
                    )
                } else tab
            }
            val isCurrentActive = state.activeTabId == tabId
            state.copy(
                currentUrl = if (isCurrentActive) url else state.currentUrl,
                searchInput = if (isCurrentActive) url else state.searchInput,
                webPageTitle = if (isCurrentActive) resolvedTitle else state.webPageTitle,
                canGoBack = if (isCurrentActive) (canGoBack || state.isViewingWeb) else state.canGoBack,
                canGoForward = if (isCurrentActive) canGoForward else state.canGoForward,
                historyItems = updatedHistory,
                tabs = if (targetIsIncognito) state.tabs else state.tabs.map(updateTab),
                incognitoTabs = if (targetIsIncognito) state.incognitoTabs.map(updateTab) else state.incognitoTabs
            )
        }
        persistNormalTabs()
        if (shouldRecord) {
            viewModelScope.launch(Dispatchers.IO) {
                historyRepository?.recordVisit(url, resolvedTitle, timestamp = visitTimestamp, id = visitId)
            }
        }
    }

    fun goHome() {
        clearSearchSuggestions()
        _uiState.update { state ->
            val resetTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) {
                    tab.copy(title = "Home", url = "", isHome = true, canGoBack = false, canGoForward = false)
                } else tab
            }
            val nextTabTrigger = (state.tabNavTriggers[state.activeTabId] ?: 0L) + 1L
            state.copy(
                currentUrl = "",
                searchInput = "",
                isViewingWeb = false,
                webPageTitle = "Home",
                canGoBack = false,
                canGoForward = false,
                readerModeActive = false,
                areWebBarsVisible = true,
                tabNavTriggers = state.tabNavTriggers + (state.activeTabId to nextTabTrigger),
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(resetTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(resetTab) else state.incognitoTabs,
                tabPreviews = state.tabPreviews - state.activeTabId
            )
        }
        persistNormalTabs()
    }

    fun goBack() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "back") }
        }
    }

    fun goForward() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "forward") }
        }
    }

    fun requestPrintPage() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "print") }
        }
    }

    fun clearWebCommand() = _uiState.update { it.copy(webCommand = null) }

    // Speed Dial actions
    fun openAddSpeedDialDialog() = _uiState.update { it.copy(showAddSpeedDialDialog = true) }
    fun closeAddSpeedDialDialog() = _uiState.update { it.copy(showAddSpeedDialDialog = false) }

    fun addSpeedDial(title: String, url: String) {
        if (title.isBlank() || url.isBlank()) return
        val colors = listOf(0xFFE53935, 0xFF10B981, 0xFF3B82F6, 0xFF8B5CF6, 0xFFF59E0B, 0xFFEC4899)
        val newItem = SpeedDialItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            url = normalizeUrl(url),
            initial = title.trim().take(2).uppercase(),
            colorHex = colors[_uiState.value.speedDials.size % colors.size]
        )
        _uiState.update { it.copy(speedDials = it.speedDials + newItem, showAddSpeedDialDialog = false) }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    fun removeSpeedDial(id: String) {
        _uiState.update { it.copy(speedDials = it.speedDials.filterNot { d -> d.id == id }) }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    fun openEditSpeedDialDialog(item: SpeedDialItem) = _uiState.update { it.copy(editingSpeedDialItem = item) }
    fun closeEditSpeedDialDialog() = _uiState.update { it.copy(editingSpeedDialItem = null) }

    fun updateSpeedDial(id: String, newTitle: String, newUrl: String) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = normalizeUrl(newUrl)
        val initial = newTitle.trim().take(2).uppercase()
        _uiState.update { state ->
            state.copy(
                speedDials = state.speedDials.map {
                    if (it.id == id) it.copy(title = newTitle.trim(), url = formattedUrl, initial = initial) else it
                },
                editingSpeedDialItem = null
            )
        }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    // Bookmark actions
    fun openBookmarkScreen() = _uiState.update {
        it.copy(showBookmarkScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeBookmarkScreen() = _uiState.update { it.copy(showBookmarkScreen = false) }
    fun selectBookmarkFolder(folderId: String) = _uiState.update { it.copy(selectedBookmarkFolderId = folderId) }

    fun createBookmarkFolder(name: String, colorHex: Long) {
        if (name.isBlank()) return
        val newFolder = BookmarkFolder("folder-${UUID.randomUUID().toString().take(8)}", name.trim(), colorHex)
        _uiState.update { it.copy(bookmarkFolders = it.bookmarkFolders + newFolder, selectedBookmarkFolderId = newFolder.id) }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.saveFolder(newFolder)
        }
    }

    fun deleteBookmarkFolder(folderId: String) {
        var fallbackId = "folder-mobile"
        var fallbackName = "Mobile Bookmarks"
        _uiState.update { state ->
            val fallback = state.bookmarkFolders.firstOrNull { it.id == "folder-mobile" }
                ?: state.bookmarkFolders.firstOrNull { it.id != "folder-all" }
            fallbackId = fallback?.id ?: "folder-mobile"
            fallbackName = fallback?.name ?: "Mobile Bookmarks"
            state.copy(
                bookmarkFolders = state.bookmarkFolders.filterNot { it.id == folderId && !it.isDefault },
                bookmarks = state.bookmarks.map { if (it.folderId == folderId) it.copy(folderId = fallbackId, folderName = fallbackName) else it },
                selectedBookmarkFolderId = if (state.selectedBookmarkFolderId == folderId) "folder-all" else state.selectedBookmarkFolderId
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.deleteFolder(folderId, fallbackId, fallbackName)
        }
    }

    fun openAddBookmarkDialog() = _uiState.update { it.copy(showAddBookmarkDialog = true) }
    fun closeAddBookmarkDialog() = _uiState.update { it.copy(showAddBookmarkDialog = false) }

    fun addBookmark(title: String, url: String, folderId: String? = null, folderName: String? = null) {
        if (title.isBlank() || url.isBlank()) return
        val colors = listOf(0xFF10B981, 0xFFE53935, 0xFF6366F1, 0xFF06B6D4, 0xFFF97316, 0xFF14B8A6)
        val state = _uiState.value
        val targetFolderId = folderId ?: if (state.selectedBookmarkFolderId != "folder-all") state.selectedBookmarkFolderId else "folder-mobile"
        val targetFolderName = folderName ?: state.bookmarkFolders.firstOrNull { it.id == targetFolderId }?.name ?: "Mobile Bookmarks"
        val newItem = BookmarkItem(
            id = UUID.randomUUID().toString(),
            title = title.trim(),
            url = normalizeUrl(url),
            initial = title.trim().take(2).uppercase(),
            colorHex = colors[state.bookmarks.size % colors.size],
            folderId = targetFolderId,
            folderName = targetFolderName
        )
        _uiState.update { it.copy(bookmarks = it.bookmarks + newItem, showAddBookmarkDialog = false) }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.saveBookmark(newItem)
        }
    }

    fun removeBookmark(id: String) {
        _uiState.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.deleteBookmarkById(id)
        }
    }

    fun deleteBookmarks(ids: Set<String>?) {
        val currentFolderId = _uiState.value.selectedBookmarkFolderId
        _uiState.update { state ->
            val remaining = if (ids == null) {
                if (state.selectedBookmarkFolderId == "folder-all") emptyList()
                else state.bookmarks.filterNot { it.folderId == state.selectedBookmarkFolderId }
            } else {
                state.bookmarks.filterNot { it.id in ids }
            }
            state.copy(bookmarks = remaining)
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (ids == null) {
                if (currentFolderId == "folder-all") bookmarkRepository?.clearAllBookmarks()
                else bookmarkRepository?.deleteBookmarksByFolder(currentFolderId)
            } else {
                bookmarkRepository?.deleteBookmarksByIds(ids)
            }
        }
    }

    fun addBookmarkToSpeedDial(bookmark: BookmarkItem): Boolean {
        if (_uiState.value.speedDials.any { it.url.equals(bookmark.url.trim(), ignoreCase = true) }) return false
        val newDial = SpeedDialItem(
            id = UUID.randomUUID().toString(),
            title = bookmark.title,
            url = bookmark.url,
            initial = bookmark.initial.ifBlank { bookmark.title.take(2).uppercase() },
            colorHex = bookmark.colorHex,
            customIconUrl = bookmark.customIconUrl
        )
        _uiState.update { it.copy(speedDials = it.speedDials + newDial) }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
        return true
    }

    fun moveBookmarkToFolder(bookmarkId: String, newFolderId: String, newFolderName: String) {
        _uiState.update { state ->
            state.copy(
                bookmarks = state.bookmarks.map {
                    if (it.id == bookmarkId) it.copy(folderId = newFolderId, folderName = newFolderName) else it
                }
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.moveBookmarkToFolder(bookmarkId, newFolderId, newFolderName)
        }
    }

    fun exportBookmarksAsJson(): String {
        val esc: (String) -> String = {
            it.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")
        }
        return _uiState.value.bookmarks.joinToString(",\n", "[\n", "\n]") { bm ->
            "  {\n    \"title\": \"${esc(bm.title)}\",\n    \"url\": \"${esc(bm.url)}\",\n    \"folder\": \"${esc(bm.folderName)}\",\n    \"folderId\": \"${esc(bm.folderId)}\",\n    \"colorHex\": ${bm.colorHex}\n  }"
        }
    }

    fun exportBookmarksAsHtml(): String = buildString {
        append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        append("<!-- This is an automatically generated file by Browson. -->\n")
        append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        append("<TITLE>Browson Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        _uiState.value.bookmarks.groupBy { it.folderName }.forEach { (folder, items) ->
            append("    <DT><H3>").append(folder).append("</H3>\n    <DL><p>\n")
            items.forEach { append("        <DT><A HREF=\"").append(it.url).append("\">").append(it.title).append("</A>\n") }
            append("    </DL><p>\n")
        }
        append("</DL><p>\n")
    }

    fun importBookmarks(content: String, targetFolderId: String, targetFolderName: String): Int {
        if (content.isBlank()) return 0
        val colors = listOf(0xFF10B981, 0xFFE53935, 0xFF6366F1, 0xFF06B6D4, 0xFFF97316, 0xFF14B8A6, 0xFF8B5CF6)
        val newBookmarks = mutableListOf<BookmarkItem>()
        val trimmed = content.trim()

        fun addItem(title: String, url: String, folderId: String = targetFolderId, folderName: String = targetFolderName) {
            if (url.isBlank()) return
            val label = title.ifBlank { url }
            newBookmarks.add(
                BookmarkItem(
                    id = UUID.randomUUID().toString(),
                    title = label,
                    url = normalizeUrl(url),
                    initial = label.take(2).uppercase(),
                    colorHex = colors[newBookmarks.size % colors.size],
                    folderId = folderId.ifBlank { targetFolderId },
                    folderName = folderName.ifBlank { targetFolderName }
                )
            )
        }

        if (trimmed.startsWith("[")) {
            val field = { key: String, block: String ->
                Regex("\"$key\"\\s*:\\s*\"([^\"]*)\"").find(block)?.groupValues?.get(1)?.trim().orEmpty()
            }
            Regex("\\{([^{}]+)\\}").findAll(trimmed).forEach { m ->
                val block = m.groupValues[1]
                addItem(
                    title = field("title", block).ifEmpty { "Bookmark" },
                    url = field("url", block),
                    folderId = field("folderId", block).ifEmpty { targetFolderId },
                    folderName = field("folder", block).ifEmpty { targetFolderName }
                )
            }
        }
        if (newBookmarks.isEmpty() && trimmed.contains("<a", ignoreCase = true)) {
            Regex("<a\\s+(?:[^>]*?\\s+)?href=[\"']([^\"']*)[\"'][^>]*>(.*?)</a>", RegexOption.IGNORE_CASE)
                .findAll(trimmed).forEach { m ->
                    val title = m.groupValues[2].replace(Regex("<.*?>"), "").trim()
                    addItem(title, m.groupValues[1].trim())
                }
        }
        if (newBookmarks.isEmpty()) {
            trimmed.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                val parts = line.split(",", "|", "\t", limit = 2)
                val url = (if (parts.size > 1) parts[1] else parts[0]).trim()
                val title = (if (parts.size > 1) parts[0] else line).trim()
                if (url.contains(".") && !url.contains(" ")) addItem(title, url)
            }
        }
        if (newBookmarks.isNotEmpty()) {
            _uiState.update { it.copy(bookmarks = it.bookmarks + newBookmarks) }
            viewModelScope.launch(Dispatchers.IO) {
                bookmarkRepository?.saveBookmarks(newBookmarks)
            }
        }
        return newBookmarks.size
    }

    fun removeBookmarkFromHomeScreen(id: String) {
        _uiState.update { state ->
            state.copy(bookmarks = state.bookmarks.map { if (it.id == id) it.copy(showOnHomeScreen = false) else it })
        }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.setShowOnHomeScreen(id, false)
        }
    }

    fun openEditBookmarkDialog(item: BookmarkItem) = _uiState.update { it.copy(editingBookmarkItem = item) }
    fun closeEditBookmarkDialog() = _uiState.update { it.copy(editingBookmarkItem = null) }

    fun updateBookmark(id: String, newTitle: String, newUrl: String, folderId: String? = null, folderName: String? = null) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = normalizeUrl(newUrl)
        val initial = newTitle.trim().take(2).uppercase()
        var resolvedFolderId = folderId ?: "folder-mobile"
        var resolvedFolderName = folderName ?: "Mobile Bookmarks"
        _uiState.update { state ->
            state.copy(
                bookmarks = state.bookmarks.map {
                    if (it.id == id) {
                        resolvedFolderId = folderId ?: it.folderId
                        resolvedFolderName = folderName ?: it.folderName
                        it.copy(
                            title = newTitle.trim(),
                            url = formattedUrl,
                            initial = initial,
                            folderId = resolvedFolderId,
                            folderName = resolvedFolderName
                        )
                    } else it
                },
                editingBookmarkItem = null
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkRepository?.updateBookmark(
                id = id,
                title = newTitle.trim(),
                url = formattedUrl,
                initial = initial,
                folderId = resolvedFolderId,
                folderName = resolvedFolderName
            )
        }
    }

    // Sheet & screen navigation
    fun openMenuSheet() = _uiState.update { it.copy(showMenuSheet = true, showTabsSheet = false) }
    fun closeMenuSheet() = _uiState.update { it.copy(showMenuSheet = false) }

    fun openSettingsScreen(subPage: SettingsMenuPage? = null) = _uiState.update {
        it.copy(
            showSettingsScreen = true,
            initialSettingsSubPage = subPage,
            showPrivacyDashboardScreen = false,
            showMenuSheet = false,
            showTabsSheet = false
        )
    }

    fun closeSettingsScreen() = _uiState.update {
        it.copy(showSettingsScreen = false, initialSettingsSubPage = null)
    }

    fun openPrivacyDashboardScreen() = _uiState.update {
        it.copy(
            showPrivacyDashboardScreen = true,
            showSettingsScreen = false,
            showMenuSheet = false,
            showTabsSheet = false
        )
    }

    fun closePrivacyDashboardScreen() = _uiState.update {
        it.copy(showPrivacyDashboardScreen = false)
    }

    fun openHistoryScreen() = _uiState.update {
        it.copy(showHistoryScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeHistoryScreen() = _uiState.update { it.copy(showHistoryScreen = false) }

    fun deleteHistory(selectedIds: Set<String>? = null) {
        if (selectedIds != null && selectedIds.isEmpty()) return
        _uiState.update { state ->
            if (selectedIds == null) state.copy(historyItems = emptyList())
            else state.copy(historyItems = state.historyItems.filterNot { it.id in selectedIds })
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (selectedIds == null) historyRepository?.clearAll()
            else historyRepository?.deleteByIds(selectedIds)
        }
    }

    fun deleteHistorySince(sinceTimestamp: Long) {
        _uiState.update { state ->
            state.copy(historyItems = state.historyItems.filter { it.timestamp < sinceTimestamp })
        }
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository?.deleteSince(sinceTimestamp)
        }
    }

    fun deleteHistoryByUrl(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        _uiState.update { state ->
            state.copy(historyItems = state.historyItems.filterNot { it.url == clean })
        }
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository?.deleteByUrl(clean)
        }
    }

    fun openDownloadScreen() = _uiState.update {
        it.copy(showDownloadScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeDownloadScreen() = _uiState.update { it.copy(showDownloadScreen = false) }

    fun deleteDownload(id: String) {
        _uiState.update { it.copy(downloadItems = it.downloadItems.filterNot { d -> d.id == id }) }
        viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteById(id) }
    }

    fun pauseOrResumeDownload(id: String) {
        var updatedItem: DownloadItem? = null
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.map {
                if (it.id == id) {
                    val next = it.copy(
                        isDownloading = !it.isDownloading,
                        status = if (!it.isDownloading) DownloadStatus.RUNNING else DownloadStatus.PAUSED
                    )
                    updatedItem = next
                    next
                } else it
            })
        }
        updatedItem?.let { item ->
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.upsert(item) }
        }
    }

    fun pauseAllDownloads() {
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val list = state.downloadItems.map {
                if (it.isDownloading) {
                    it.copy(isDownloading = false, status = DownloadStatus.PAUSED).also { u -> updated.add(u) }
                } else it
            }
            state.copy(downloadItems = list)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun resumeAllDownloads() {
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val list = state.downloadItems.map {
                if (it.downloadedBytes < it.totalBytes && !it.isDownloading) {
                    it.copy(isDownloading = true, status = DownloadStatus.RUNNING).also { u -> updated.add(u) }
                } else it
            }
            state.copy(downloadItems = list)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun clearCompletedDownloads() {
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.filter { it.downloadedBytes < it.totalBytes })
        }
        viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteCompleted() }
    }

    fun clearAllDownloads() {
        _uiState.update { it.copy(downloadItems = emptyList()) }
        viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteAll() }
    }

    fun addDownloadItem(fileName: String, url: String, totalBytes: Long, extension: String): String {
        val id = UUID.randomUUID().toString()
        val item = DownloadItem(
            id = id,
            fileName = fileName,
            url = url,
            totalBytes = totalBytes,
            downloadedBytes = 0L,
            speedBytesPerSec = 1_500_000L,
            isDownloading = true,
            extension = extension,
            status = DownloadStatus.RUNNING
        )
        _uiState.update { it.copy(downloadItems = listOf(item) + it.downloadItems) }
        viewModelScope.launch(Dispatchers.IO) { downloadRepository?.upsert(item) }
        return id
    }

    // Tool Menu customization
    fun removeToolFromMenu(toolId: String) {
        _uiState.update { state ->
            if (toolId in state.activeToolMenuIds) {
                state.copy(
                    activeToolMenuIds = state.activeToolMenuIds - toolId,
                    availableToolMenuIds = (state.availableToolMenuIds - toolId) + toolId
                )
            } else state
        }
        persistSettings()
    }

    fun addToolToMenu(toolId: String) {
        _uiState.update { state ->
            if (toolId in state.availableToolMenuIds) {
                state.copy(
                    availableToolMenuIds = state.availableToolMenuIds - toolId,
                    activeToolMenuIds = state.activeToolMenuIds + toolId
                )
            } else state
        }
        persistSettings()
    }

    fun moveToolInMenu(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeToolMenuIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                list.add(toIndex, list.removeAt(fromIndex))
                state.copy(activeToolMenuIds = list)
            } else state
        }
        persistSettings()
    }

    fun swapToolsInMenu(index1: Int, index2: Int) {
        _uiState.update { state ->
            val list = state.activeToolMenuIds.toMutableList()
            if (index1 in list.indices && index2 in list.indices && index1 != index2) {
                val tmp = list[index1]
                list[index1] = list[index2]
                list[index2] = tmp
                state.copy(activeToolMenuIds = list)
            } else state
        }
        persistSettings()
    }

    fun resetToolMenu() {
        _uiState.update {
            it.copy(
                activeToolMenuIds = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
                availableToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS
            )
        }
        persistSettings()
    }

    // Toolbar customization (Min 4, Max 6)
    fun removeToolFromToolbar(toolId: String): Boolean {
        var removed = false
        _uiState.update { state ->
            if (state.activeToolbarToolIds.size > 4 && toolId in state.activeToolbarToolIds) {
                removed = true
                state.copy(
                    activeToolbarToolIds = state.activeToolbarToolIds - toolId,
                    availableToolbarToolIds = (state.availableToolbarToolIds - toolId) + toolId
                )
            } else state
        }
        if (removed) persistSettings()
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
            } else state
        }
        if (added) persistSettings()
        return added
    }

    fun moveToolInToolbar(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeToolbarToolIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                list.add(toIndex, list.removeAt(fromIndex))
                state.copy(activeToolbarToolIds = list)
            } else state
        }
        persistSettings()
    }

    fun resetToolbar() {
        _uiState.update {
            it.copy(
                activeToolbarToolIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
                availableToolbarToolIds = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS
            )
        }
        persistSettings()
    }

    // Tabs Sheet & Tab Bar Overlay
    fun openTabsSheet() = _uiState.update { it.copy(showTabsSheet = true, showMenuSheet = false) }
    fun closeTabsSheet() = _uiState.update { it.copy(showTabsSheet = false) }
    fun toggleTabsSheet() = _uiState.update { it.copy(showTabsSheet = !it.showTabsSheet, showMenuSheet = false) }

    fun toggleTabBarOverlay() {
        _uiState.update { it.copy(showTabBarOverlay = !it.showTabBarOverlay) }
        persistSettings()
    }

    fun setTabBarOverlay(visible: Boolean) {
        _uiState.update { it.copy(showTabBarOverlay = visible) }
        persistSettings()
    }

    fun setIncognitoMode(isIncognito: Boolean) {
        _uiState.update { state ->
            val targetTabs = if (isIncognito) state.incognitoTabs else state.tabs
            val targetTab = targetTabs.firstOrNull { it.id == state.activeTabId } ?: targetTabs.firstOrNull()
            if (targetTab != null) {
                state.copy(
                    isIncognitoMode = isIncognito,
                    activeTabId = targetTab.id,
                    isViewingWeb = !targetTab.isHome,
                    currentUrl = targetTab.url,
                    searchInput = targetTab.url,
                    webPageTitle = targetTab.title,
                    canGoBack = targetTab.canGoBack,
                    canGoForward = targetTab.canGoForward,
                    readerModeActive = false,
                    areWebBarsVisible = true,
                    navigationTriggerId = state.navigationTriggerId + 1
                )
            } else {
                state.copy(isIncognitoMode = isIncognito)
            }
        }
    }

    fun addNewTab(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        val newId = if (isIncognito) "incog-tab-$uniqueSuffix" else "tab-$uniqueSuffix"
        val newTab = BrowserTab(newId, "New Tab", "", isHome = true, isIncognito = isIncognito)
        _uiState.update { state ->
            state.copy(
                incognitoTabs = if (isIncognito) state.incognitoTabs + newTab else state.incognitoTabs,
                tabs = if (isIncognito) state.tabs else state.tabs + newTab,
                activeTabId = newId,
                isIncognitoMode = isIncognito,
                isViewingWeb = false,
                currentUrl = "",
                searchInput = "",
                webPageTitle = "New Tab",
                canGoBack = false,
                canGoForward = false,
                readerModeActive = false,
                areWebBarsVisible = true,
                showTabsSheet = false,
                showMenuSheet = false
            )
        }
        if (!isIncognito) persistNormalTabs()
    }

    fun openUrlInNewTab(
        url: String,
        title: String? = null,
        isIncognito: Boolean = _uiState.value.isIncognitoMode
    ) {
        val normalized = normalizeUrl(url)
        if (normalized.isBlank()) return
        val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: extractDomain(normalized)
        val uniqueSuffix = UUID.randomUUID().toString().take(8)
        val newId = if (isIncognito) "incog-tab-$uniqueSuffix" else "tab-$uniqueSuffix"
        val newTab = BrowserTab(
            id = newId,
            title = resolvedTitle,
            url = normalized,
            isHome = false,
            isIncognito = isIncognito,
            canGoBack = true,
            canGoForward = false
        )
        val visitId = UUID.randomUUID().toString()
        val visitTimestamp = System.currentTimeMillis()
        var shouldRecordHistory = false
        _uiState.update { state ->
            shouldRecordHistory = !isIncognito
            val updatedHistory = if (shouldRecordHistory) {
                listOf(HistoryItem(visitId, resolvedTitle, normalized, visitTimestamp)) +
                    state.historyItems.filterNot { it.url == normalized }
            } else {
                state.historyItems
            }
            state.copy(
                incognitoTabs = if (isIncognito) state.incognitoTabs + newTab else state.incognitoTabs,
                tabs = if (isIncognito) state.tabs else state.tabs + newTab,
                activeTabId = newId,
                isIncognitoMode = isIncognito,
                isViewingWeb = true,
                currentUrl = normalized,
                searchInput = normalized,
                webPageTitle = resolvedTitle,
                canGoBack = true,
                canGoForward = false,
                historyItems = updatedHistory,
                readerModeActive = false,
                areWebBarsVisible = true,
                navigationTriggerId = state.navigationTriggerId + 1,
                tabNavTriggers = state.tabNavTriggers + (newId to 1L),
                showTabsSheet = false,
                showMenuSheet = false
            )
        }
        if (!isIncognito) persistNormalTabs()
        if (shouldRecordHistory) {
            viewModelScope.launch(Dispatchers.IO) {
                historyRepository?.recordVisit(normalized, resolvedTitle, timestamp = visitTimestamp, id = visitId)
            }
        }
    }

    fun selectTab(tabId: String) {
        val state = _uiState.value
        val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        val tab = activeList.firstOrNull { it.id == tabId }
            ?: state.tabs.firstOrNull { it.id == tabId }
            ?: state.incognitoTabs.firstOrNull { it.id == tabId }
            ?: return
        _uiState.update {
            it.copy(
                activeTabId = tabId,
                isIncognitoMode = tab.isIncognito,
                isViewingWeb = !tab.isHome,
                currentUrl = tab.url,
                searchInput = tab.url,
                webPageTitle = tab.title,
                canGoBack = tab.canGoBack,
                canGoForward = tab.canGoForward,
                readerModeActive = false,
                areWebBarsVisible = true,
                navigationTriggerId = it.navigationTriggerId + 1,
                showTabsSheet = false
            )
        }
        if (!tab.isIncognito) persistNormalTabs()
    }

    fun closeTab(tabId: String) {
        _uiState.update { state ->
            val staleClosedId = state.lastClosedTab?.id?.takeIf { it != tabId }
            val prunedPreviews = if (staleClosedId != null) state.tabPreviews - staleClosedId else state.tabPreviews
            val isTargetIncognito = state.incognitoTabs.any { it.id == tabId } ||
                (state.isIncognitoMode && state.tabs.none { it.id == tabId })
            if (isTargetIncognito) {
                val closed = state.incognitoTabs.firstOrNull { it.id == tabId }
                val remaining = state.incognitoTabs.filterNot { it.id == tabId }
                if (remaining.isEmpty()) {
                    val fallbackTab = state.tabs.lastOrNull() ?: state.tabs.firstOrNull()
                    state.copy(
                        incognitoTabs = emptyList(),
                        activeTabId = fallbackTab?.id ?: "tab-1",
                        isIncognitoMode = false,
                        isViewingWeb = fallbackTab?.isHome == false,
                        currentUrl = fallbackTab?.url ?: "",
                        searchInput = fallbackTab?.url ?: "",
                        webPageTitle = fallbackTab?.title ?: "Home",
                        canGoBack = fallbackTab?.canGoBack ?: false,
                        canGoForward = fallbackTab?.canGoForward ?: false,
                        readerModeActive = false,
                        areWebBarsVisible = true,
                        navigationTriggerId = state.navigationTriggerId + 1,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
                    )
                } else {
                    val nextActiveTab = if (state.activeTabId == tabId) {
                        remaining.last()
                    } else {
                        remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last()
                    }
                    state.copy(
                        incognitoTabs = remaining,
                        activeTabId = nextActiveTab.id,
                        isIncognitoMode = true,
                        isViewingWeb = !nextActiveTab.isHome,
                        currentUrl = nextActiveTab.url,
                        searchInput = nextActiveTab.url,
                        webPageTitle = nextActiveTab.title,
                        canGoBack = nextActiveTab.canGoBack,
                        canGoForward = nextActiveTab.canGoForward,
                        readerModeActive = false,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
                    )
                }
            } else {
                val closed = state.tabs.firstOrNull { it.id == tabId }
                val remaining = state.tabs.filterNot { it.id == tabId }
                if (remaining.isEmpty()) {
                    val freshTabId = "tab-${UUID.randomUUID().toString().take(8)}"
                    val freshTab = BrowserTab(freshTabId, "Home", "", isHome = true)
                    state.copy(
                        tabs = listOf(freshTab),
                        activeTabId = freshTabId,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "New Tab",
                        canGoBack = false,
                        canGoForward = false,
                        readerModeActive = false,
                        areWebBarsVisible = true,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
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
                        canGoBack = activeTab.canGoBack,
                        canGoForward = activeTab.canGoForward,
                        readerModeActive = false,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
                    )
                }
            }
        }
        persistNormalTabs()
    }

    fun closeOtherTabs(keepTabId: String = _uiState.value.activeTabId) {
        _uiState.update { state ->
            if (state.isIncognitoMode) {
                val target = state.incognitoTabs.firstOrNull { it.id == keepTabId }
                    ?: state.incognitoTabs.firstOrNull()
                    ?: return@update state
                val removedIds = state.incognitoTabs.filterNot { it.id == target.id }.map { it.id }.toSet()
                state.copy(
                    incognitoTabs = listOf(target),
                    activeTabId = target.id,
                    isViewingWeb = !target.isHome,
                    currentUrl = target.url,
                    searchInput = target.url,
                    webPageTitle = target.title,
                    canGoBack = target.canGoBack,
                    canGoForward = target.canGoForward,
                    lastClosedTab = null,
                    showClosedTabPopup = false,
                    tabPreviews = state.tabPreviews - removedIds
                )
            } else {
                val target = state.tabs.firstOrNull { it.id == keepTabId }
                    ?: state.tabs.firstOrNull()
                    ?: return@update state
                val removedIds = state.tabs.filterNot { it.id == target.id }.map { it.id }.toSet()
                state.copy(
                    tabs = listOf(target),
                    activeTabId = target.id,
                    isViewingWeb = !target.isHome,
                    currentUrl = target.url,
                    searchInput = target.url,
                    webPageTitle = target.title,
                    canGoBack = target.canGoBack,
                    canGoForward = target.canGoForward,
                    lastClosedTab = null,
                    showClosedTabPopup = false,
                    tabPreviews = state.tabPreviews - removedIds
                )
            }
        }
        persistNormalTabs()
    }

    fun closeAllTabs(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        _uiState.update { state ->
            if (isIncognito) {
                val removedIds = state.incognitoTabs.map { it.id }.toSet()
                val fallbackTab = state.tabs.lastOrNull() ?: state.tabs.firstOrNull()
                state.copy(
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = fallbackTab?.id ?: "tab-1",
                    isViewingWeb = fallbackTab?.isHome == false,
                    currentUrl = fallbackTab?.url ?: "",
                    searchInput = fallbackTab?.url ?: "",
                    webPageTitle = fallbackTab?.title ?: "Home",
                    canGoBack = fallbackTab?.canGoBack ?: false,
                    canGoForward = fallbackTab?.canGoForward ?: false,
                    readerModeActive = false,
                    areWebBarsVisible = true,
                    lastClosedTab = null,
                    showClosedTabPopup = false,
                    showTabsSheet = false,
                    navigationTriggerId = state.navigationTriggerId + 1,
                    tabPreviews = state.tabPreviews - removedIds
                )
            } else {
                val removedIds = state.tabs.map { it.id }.toSet()
                val freshTabId = "tab-${UUID.randomUUID().toString().take(8)}"
                val freshTab = BrowserTab(freshTabId, "Home", "", isHome = true)
                state.copy(
                    tabs = listOf(freshTab),
                    activeTabId = freshTabId,
                    isIncognitoMode = false,
                    isViewingWeb = false,
                    currentUrl = "",
                    searchInput = "",
                    webPageTitle = "New Tab",
                    canGoBack = false,
                    canGoForward = false,
                    readerModeActive = false,
                    areWebBarsVisible = true,
                    lastClosedTab = null,
                    showClosedTabPopup = false,
                    showTabsSheet = false,
                    navigationTriggerId = state.navigationTriggerId + 1,
                    tabPreviews = state.tabPreviews - removedIds
                )
            }
        }
        persistNormalTabs()
    }

    fun undoCloseTab() {
        val closed = _uiState.value.lastClosedTab ?: return
        _uiState.update { state ->
            state.copy(
                incognitoTabs = if (closed.isIncognito) (state.incognitoTabs.filterNot { it.id == closed.id } + closed) else state.incognitoTabs,
                tabs = if (closed.isIncognito) state.tabs else (state.tabs.filterNot { it.id == closed.id } + closed),
                activeTabId = closed.id,
                isIncognitoMode = closed.isIncognito,
                isViewingWeb = !closed.isHome,
                currentUrl = closed.url,
                searchInput = closed.url,
                webPageTitle = closed.title,
                canGoBack = closed.canGoBack,
                canGoForward = closed.canGoForward,
                readerModeActive = false,
                areWebBarsVisible = true,
                navigationTriggerId = state.navigationTriggerId + 1,
                lastClosedTab = null,
                showClosedTabPopup = false
            )
        }
        if (!closed.isIncognito) persistNormalTabs()
    }

    fun dismissClosedTabPopup() = _uiState.update { state ->
        val closedId = state.lastClosedTab?.id
        val isStillOpen = closedId != null && (state.tabs.any { it.id == closedId } || state.incognitoTabs.any { it.id == closedId })
        state.copy(
            showClosedTabPopup = false,
            lastClosedTab = null,
            tabPreviews = if (closedId != null && !isStillOpen) state.tabPreviews - closedId else state.tabPreviews
        )
    }

    fun updateTabPreview(tabId: String, preview: Bitmap) {
        if (tabId.isBlank()) return
        _uiState.update { state ->
            state.copy(tabPreviews = state.tabPreviews + (tabId to preview))
        }
    }

    // Settings & Preferences
    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        persistSettings()
    }

    fun setMaterialDesignUi(enabled: Boolean) {
        _uiState.update { it.copy(materialDesignUi = enabled) }
        persistSettings()
    }

    fun setReduceAnimations(reduce: Boolean) {
        _uiState.update { it.copy(reduceAnimations = reduce) }
        persistSettings()
    }

    fun setAnimationScale(scale: Float) {
        _uiState.update { it.copy(animationScale = scale) }
        persistSettings()
    }

    fun setDefaultSearchEngine(engine: String) {
        _uiState.update { it.copy(defaultSearchEngine = engine) }
        persistSettings()
    }

    fun loadPersistedSearchSettings() {
        val enabled = SearchSettingsStore.isSuggestionsEnabled()
        _uiState.update {
            it.copy(
                searchSuggestionsEnabled = enabled,
                searchSuggestions = if (enabled) it.searchSuggestions else emptyList(),
                isLoadingSuggestions = false
            )
        }
    }

    fun setSearchSuggestionsEnabled(enabled: Boolean) {
        SearchSettingsStore.setSuggestionsEnabled(enabled)
        if (!enabled) {
            suggestionJob?.cancel()
            activeSuggestionQuery = ""
        }
        _uiState.update {
            it.copy(
                searchSuggestionsEnabled = enabled,
                searchSuggestions = if (enabled) it.searchSuggestions else emptyList(),
                isLoadingSuggestions = false
            )
        }
        persistSettings()
    }

    fun setUiGradient(gradientId: String?) {
        _uiState.update { it.copy(uiGradientId = gradientId) }
        persistSettings()
    }

    fun setHomeWallpaper(mode: String, style: String = _uiState.value.wallpaperStyle) {
        _uiState.update { it.copy(wallpaperMode = mode, wallpaperStyle = style) }
        persistSettings()
    }

    fun setSingleAppColor(colorHex: Long) {
        _uiState.update {
            it.copy(customPrimaryHex = colorHex, customIconBgHex = null, isDualColorActive = false)
        }
        persistSettings()
    }

    fun setDualAppColor(darkHex: Long, lightHex: Long) {
        _uiState.update {
            it.copy(customPrimaryHex = darkHex, customIconBgHex = lightHex, isDualColorActive = true)
        }
        persistSettings()
    }

    fun resetAppColor() {
        _uiState.update {
            it.copy(customPrimaryHex = null, customIconBgHex = null, isDualColorActive = false)
        }
        persistSettings()
    }

    fun setShowSpeedDialsOnHome(show: Boolean) {
        _uiState.update { it.copy(showSpeedDialsOnHome = show) }
        persistSettings()
    }

    fun setShowBookmarksOnHome(show: Boolean) {
        _uiState.update { it.copy(showBookmarksOnHome = show) }
        persistSettings()
    }

    fun setShowRecentOnHome(show: Boolean) {
        _uiState.update { it.copy(showRecentOnHome = show) }
        persistSettings()
    }

    fun setHideBarsOnScroll(hide: Boolean) {
        _uiState.update {
            it.copy(hideBarsOnScroll = hide, areWebBarsVisible = if (!hide) true else it.areWebBarsVisible)
        }
        persistSettings()
    }

    fun setWebBarsVisible(visible: Boolean) = _uiState.update { state ->
        val resolved = if (state.hideBarsOnScroll) visible else true
        if (state.areWebBarsVisible == resolved) state else state.copy(areWebBarsVisible = resolved)
    }

    fun toggleDesktopMode() {
        _uiState.update { it.copy(desktopMode = !it.desktopMode) }
        persistSettings()
    }

    fun setDesktopMode(enabled: Boolean) {
        _uiState.update { it.copy(desktopMode = enabled) }
        persistSettings()
    }

    fun setJavaScriptEnabled(enabled: Boolean) {
        _uiState.update { it.copy(javaScriptEnabled = enabled) }
        persistSettings()
    }

    fun setBlockThirdPartyCookies(block: Boolean) {
        _uiState.update { it.copy(blockThirdPartyCookies = block) }
        persistSettings()
    }

    fun setAdBlockEnabled(enabled: Boolean) {
        _uiState.update { it.copy(adBlockEnabled = enabled) }
        persistSettings()
    }

    fun setWebViewProfile(profile: WebViewOptimizationProfile) {
        _uiState.update { state ->
            state.copy(
                webViewProfile = profile,
                httpsOnlyMode = if (profile == WebViewOptimizationProfile.STRICT_PRIVACY) true else state.httpsOnlyMode,
                blockThirdPartyCookies = if (profile == WebViewOptimizationProfile.STRICT_PRIVACY) true else state.blockThirdPartyCookies
            )
        }
        persistSettings()
    }

    fun setForceDarkWeb(enabled: Boolean) {
        _uiState.update { it.copy(forceDarkWeb = enabled) }
        persistSettings()
    }

    fun setTextZoomPercent(percent: Int) {
        _uiState.update { it.copy(textZoomPercent = percent.coerceIn(50, 250)) }
        persistSettings()
    }

    fun cycleTextZoomPercent(): Int {
        var nextZoom = 100
        _uiState.update { current ->
            nextZoom = when (current.textZoomPercent) {
                100 -> 125
                125 -> 150
                else -> 100
            }
            current.copy(textZoomPercent = nextZoom)
        }
        persistSettings()
        return nextZoom
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
        persistSettings()
    }

    fun requestFindInPage(show: Boolean = true) = _uiState.update { it.copy(findInPageRequested = show) }
    fun toggleReaderMode() = _uiState.update { it.copy(readerModeActive = !it.readerModeActive) }
    fun loadPersistedDnsSettings() {
        if (!CustomDnsStore.isInitialized()) return
        val savedServers = CustomDnsStore.loadCustomServers()
        val savedActiveId = CustomDnsStore.loadActiveCustomId()?.takeIf { id ->
            savedServers.any { it.id == id }
        }
        val savedProvider = CustomDnsStore.loadProvider()
        WebViewDnsResolver.clearCache()
        _uiState.update {
            it.copy(
                dnsProvider = savedProvider,
                customDnsServers = savedServers,
                activeCustomDnsId = savedActiveId
            )
        }
    }

    fun setDnsProvider(provider: DnsProvider) {
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveProvider(provider)
        CustomDnsStore.saveActiveCustomId(null)
        _uiState.update { it.copy(dnsProvider = provider, activeCustomDnsId = null) }
    }

    fun addCustomDns(name: String, address: String, forceDoh: Boolean? = null): Result<CustomDnsServer> {
        val parsed = CustomDnsValidator.parseAndValidate(name, address, forceDoh)
        val newServer = parsed.getOrElse { return Result.failure(it) }
        val existing = _uiState.value.customDnsServers.firstOrNull {
            it.address.equals(newServer.address, ignoreCase = true)
        }
        val finalServer = existing?.copy(name = if (name.isNotBlank()) newServer.name else existing.name) ?: newServer
        WebViewDnsResolver.clearCache()
        _uiState.update { state ->
            val updatedList = if (existing != null) {
                state.customDnsServers.map { if (it.id == existing.id) finalServer else it }
            } else {
                listOf(finalServer) + state.customDnsServers
            }
            CustomDnsStore.saveCustomServers(updatedList)
            CustomDnsStore.saveActiveCustomId(finalServer.id)
            state.copy(
                customDnsServers = updatedList,
                activeCustomDnsId = finalServer.id
            )
        }
        return Result.success(finalServer)
    }

    fun selectCustomDns(id: String) {
        val exists = _uiState.value.customDnsServers.any { it.id == id }
        if (!exists) return
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveActiveCustomId(id)
        _uiState.update { it.copy(activeCustomDnsId = id) }
    }

    fun removeCustomDns(id: String) {
        WebViewDnsResolver.clearCache()
        _uiState.update { state ->
            val updated = state.customDnsServers.filterNot { it.id == id }
            val nextActive = if (state.activeCustomDnsId == id) null else state.activeCustomDnsId
            CustomDnsStore.saveCustomServers(updated)
            CustomDnsStore.saveActiveCustomId(nextActive)
            state.copy(
                customDnsServers = updated,
                activeCustomDnsId = nextActive
            )
        }
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(safeBrowsingEnabled = enabled) }
        persistSettings()
    }

    fun setHttpsOnlyMode(enabled: Boolean) {
        _uiState.update { it.copy(httpsOnlyMode = enabled) }
        persistSettings()
    }

    fun incrementAdsBlocked() = _uiState.update { it.copy(adsBlockedCount = it.adsBlockedCount + 1) }
    fun incrementDnsBlocked() = _uiState.update { it.copy(dnsBlockedCount = it.dnsBlockedCount + 1) }
    fun recordResolvedDns(host: String, ip: String?, latencyMs: Long) = _uiState.update {
        it.copy(lastResolvedHost = host, lastResolvedIp = ip, lastDnsLatencyMs = latencyMs)
    }

    fun resetPrivacyStats() {
        com.example.blocker.ContentBlockerEngine.resetBlockedCounters()
        _uiState.update { it.copy(adsBlockedCount = 0, dnsBlockedCount = 0) }
    }

    fun clearBrowsingData() {
        WebViewDnsResolver.clearCache()
        com.example.blocker.ContentBlockerEngine.resetBlockedCounters()
        _uiState.update {
            it.copy(
                historyItems = emptyList(),
                adsBlockedCount = 0,
                dnsBlockedCount = 0,
                tabPreviews = emptyMap(),
                clearCacheTrigger = it.clearCacheTrigger + 1
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository?.clearAll()
        }
    }

    fun resetAllSettings() {
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveProvider(DnsProvider.ADGUARD)
        CustomDnsStore.saveActiveCustomId(null)
        SearchSettingsStore.setSuggestionsEnabled(true)
        suggestionJob?.cancel()
        activeSuggestionQuery = ""
        _uiState.update {
            it.copy(
                themeMode = ThemeMode.SYSTEM,
                materialDesignUi = false,
                reduceAnimations = false,
                animationScale = 0.75f,
                defaultSearchEngine = "Google",
                searchSuggestionsEnabled = true,
                searchSuggestions = emptyList(),
                isLoadingSuggestions = false,
                uiGradientId = null,
                wallpaperMode = "SYSTEM",
                wallpaperStyle = "mesh_prism",
                customPrimaryHex = null,
                customIconBgHex = null,
                isDualColorActive = false,
                showSpeedDialsOnHome = true,
                showBookmarksOnHome = true,
                showRecentOnHome = true,
                hideBarsOnScroll = true,
                areWebBarsVisible = true,
                desktopMode = false,
                javaScriptEnabled = true,
                blockThirdPartyCookies = true,
                adBlockEnabled = true,
                dnsProvider = DnsProvider.ADGUARD,
                activeCustomDnsId = null,
                safeBrowsingEnabled = true,
                httpsOnlyMode = false,
                forceDarkWeb = false,
                textZoomPercent = 100,
                isFullscreen = false,
                showTabBarOverlay = false,
                webViewProfile = WebViewOptimizationProfile.BALANCED,
                activeToolMenuIds = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
                availableToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
                activeToolbarToolIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
                availableToolbarToolIds = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS
            )
        }
        persistSettings()
    }
}
