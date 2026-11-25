package com.example.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsStore
import com.example.dns.CustomDnsValidator
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadItem
import com.example.model.HistoryItem
import com.example.model.SpeedDialItem
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import com.example.ui.components.extractDomain
import com.example.ui.components.normalizeUrl
import com.example.ui.components.resolveSearchOrUrl
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val webCommand: Pair<Long, String>? = null,
    val hideBarsOnScroll: Boolean = true,
    val areWebBarsVisible: Boolean = true,
    val tabPreviews: Map<String, Bitmap> = emptyMap()
) {
    val activeCustomDns: CustomDnsServer?
        get() = customDnsServers.firstOrNull { it.id == activeCustomDnsId }

    val activeDnsLabel: String
        get() = activeCustomDns?.name ?: dnsProvider.label
}

class BrowserViewModel : ViewModel() {

    private val now = System.currentTimeMillis()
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

    fun updateSearchInput(query: String) {
        _uiState.update { it.copy(searchInput = query) }
    }

    fun submitSearch(query: String = _uiState.value.searchInput) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        navigateToUrl(resolveSearchOrUrl(trimmed, _uiState.value.defaultSearchEngine), trimmed)
    }

    fun navigateToUrl(url: String, title: String? = null) {
        _uiState.update { state ->
            val pageTitle = title ?: extractDomain(url)
            val updatedHistory = if (url.isNotBlank() && !state.isIncognitoMode) {
                listOf(HistoryItem(UUID.randomUUID().toString(), pageTitle, url)) +
                    state.historyItems.filterNot { it.url == url }
            } else {
                state.historyItems
            }
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) tab.copy(title = pageTitle, url = url, isHome = false) else tab
            }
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
                tabPreviews = state.tabPreviews - state.activeTabId
            )
        }
    }

    fun onWebPageNavigated(
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        recordHistory: Boolean
    ) {
        if (url.isBlank()) return
        _uiState.update { state ->
            val resolvedTitle = title?.takeIf { it.isNotBlank() } ?: extractDomain(url)
            val updatedHistory = if (recordHistory && !state.isIncognitoMode) {
                listOf(HistoryItem(UUID.randomUUID().toString(), resolvedTitle, url)) +
                    state.historyItems.filterNot { it.url == url }
            } else {
                state.historyItems
            }
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) tab.copy(title = resolvedTitle, url = url, isHome = false) else tab
            }
            state.copy(
                currentUrl = url,
                searchInput = url,
                webPageTitle = resolvedTitle,
                canGoBack = canGoBack || state.isViewingWeb,
                canGoForward = canGoForward,
                historyItems = updatedHistory,
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(updateTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(updateTab) else state.incognitoTabs
            )
        }
    }

    fun goHome() {
        _uiState.update { state ->
            val resetTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) tab.copy(title = "Home", url = "", isHome = true) else tab
            }
            state.copy(
                currentUrl = "",
                searchInput = "",
                isViewingWeb = false,
                webPageTitle = "Home",
                canGoBack = false,
                canGoForward = false,
                readerModeActive = false,
                areWebBarsVisible = true,
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(resetTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(resetTab) else state.incognitoTabs,
                tabPreviews = state.tabPreviews - state.activeTabId
            )
        }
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
    }

    fun removeSpeedDial(id: String) = _uiState.update { it.copy(speedDials = it.speedDials.filterNot { d -> d.id == id }) }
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
    }

    fun deleteBookmarkFolder(folderId: String) {
        _uiState.update { state ->
            val fallback = state.bookmarkFolders.firstOrNull { it.id == "folder-mobile" }
                ?: state.bookmarkFolders.firstOrNull { it.id != "folder-all" }
            val fallbackId = fallback?.id ?: "folder-mobile"
            val fallbackName = fallback?.name ?: "Mobile Bookmarks"
            state.copy(
                bookmarkFolders = state.bookmarkFolders.filterNot { it.id == folderId && !it.isDefault },
                bookmarks = state.bookmarks.map { if (it.folderId == folderId) it.copy(folderId = fallbackId, folderName = fallbackName) else it },
                selectedBookmarkFolderId = if (state.selectedBookmarkFolderId == folderId) "folder-all" else state.selectedBookmarkFolderId
            )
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
    }

    fun removeBookmark(id: String) = _uiState.update { it.copy(bookmarks = it.bookmarks.filterNot { b -> b.id == id }) }

    fun deleteBookmarks(ids: Set<String>?) {
        _uiState.update { state ->
            val remaining = if (ids == null) {
                if (state.selectedBookmarkFolderId == "folder-all") emptyList()
                else state.bookmarks.filterNot { it.folderId == state.selectedBookmarkFolderId }
            } else {
                state.bookmarks.filterNot { it.id in ids }
            }
            state.copy(bookmarks = remaining)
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
        }
        return newBookmarks.size
    }

    fun removeBookmarkFromHomeScreen(id: String) {
        _uiState.update { state ->
            state.copy(bookmarks = state.bookmarks.map { if (it.id == id) it.copy(showOnHomeScreen = false) else it })
        }
    }

    fun openEditBookmarkDialog(item: BookmarkItem) = _uiState.update { it.copy(editingBookmarkItem = item) }
    fun closeEditBookmarkDialog() = _uiState.update { it.copy(editingBookmarkItem = null) }

    fun updateBookmark(id: String, newTitle: String, newUrl: String, folderId: String? = null, folderName: String? = null) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = normalizeUrl(newUrl)
        val initial = newTitle.trim().take(2).uppercase()
        _uiState.update { state ->
            state.copy(
                bookmarks = state.bookmarks.map {
                    if (it.id == id) it.copy(
                        title = newTitle.trim(),
                        url = formattedUrl,
                        initial = initial,
                        folderId = folderId ?: it.folderId,
                        folderName = folderName ?: it.folderName
                    ) else it
                },
                editingBookmarkItem = null
            )
        }
    }

    // Sheet & screen navigation
    fun openMenuSheet() = _uiState.update { it.copy(showMenuSheet = true, showTabsSheet = false) }
    fun closeMenuSheet() = _uiState.update { it.copy(showMenuSheet = false) }

    fun openSettingsScreen() = _uiState.update {
        it.copy(showSettingsScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeSettingsScreen() = _uiState.update { it.copy(showSettingsScreen = false) }

    fun openHistoryScreen() = _uiState.update {
        it.copy(showHistoryScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeHistoryScreen() = _uiState.update { it.copy(showHistoryScreen = false) }

    fun deleteHistory(selectedIds: Set<String>? = null) {
        _uiState.update { state ->
            if (selectedIds.isNullOrEmpty()) state.copy(historyItems = emptyList())
            else state.copy(historyItems = state.historyItems.filterNot { it.id in selectedIds })
        }
    }

    fun openDownloadScreen() = _uiState.update {
        it.copy(showDownloadScreen = true, showMenuSheet = false, showTabsSheet = false)
    }

    fun closeDownloadScreen() = _uiState.update { it.copy(showDownloadScreen = false) }

    fun deleteDownload(id: String) = _uiState.update { it.copy(downloadItems = it.downloadItems.filterNot { d -> d.id == id }) }

    fun pauseOrResumeDownload(id: String) {
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.map { if (it.id == id) it.copy(isDownloading = !it.isDownloading) else it })
        }
    }

    fun pauseAllDownloads() = _uiState.update { state ->
        state.copy(downloadItems = state.downloadItems.map { it.copy(isDownloading = false) })
    }

    fun resumeAllDownloads() = _uiState.update { state ->
        state.copy(downloadItems = state.downloadItems.map { if (it.downloadedBytes < it.totalBytes) it.copy(isDownloading = true) else it })
    }

    fun clearCompletedDownloads() = _uiState.update { state ->
        state.copy(downloadItems = state.downloadItems.filter { it.downloadedBytes < it.totalBytes })
    }

    fun clearAllDownloads() = _uiState.update { it.copy(downloadItems = emptyList()) }

    fun addDownloadItem(fileName: String, url: String, totalBytes: Long, extension: String): String {
        val id = UUID.randomUUID().toString()
        val item = DownloadItem(id, fileName, url, totalBytes, 0L, 1_500_000L, isDownloading = true, extension = extension)
        _uiState.update { it.copy(downloadItems = listOf(item) + it.downloadItems) }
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
    }

    fun moveToolInMenu(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeToolMenuIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                list.add(toIndex, list.removeAt(fromIndex))
                state.copy(activeToolMenuIds = list)
            } else state
        }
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
    }

    fun resetToolMenu() = _uiState.update {
        it.copy(
            activeToolMenuIds = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
            availableToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS
        )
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
    }

    fun resetToolbar() = _uiState.update {
        it.copy(
            activeToolbarToolIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
            availableToolbarToolIds = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS
        )
    }

    // Tabs Sheet
    fun openTabsSheet() = _uiState.update { it.copy(showTabsSheet = true, showMenuSheet = false) }
    fun closeTabsSheet() = _uiState.update { it.copy(showTabsSheet = false) }
    fun toggleTabsSheet() = _uiState.update { it.copy(showTabsSheet = !it.showTabsSheet, showMenuSheet = false) }

    fun setIncognitoMode(isIncognito: Boolean) {
        _uiState.update { state ->
            val targetTabs = if (isIncognito) state.incognitoTabs else state.tabs
            state.copy(isIncognitoMode = isIncognito, activeTabId = targetTabs.firstOrNull()?.id ?: state.activeTabId)
        }
    }

    fun addNewTab(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        val count = if (isIncognito) _uiState.value.incognitoTabs.size + 1 else _uiState.value.tabs.size + 1
        val newId = if (isIncognito) "incog-tab-$count" else "tab-$count"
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
                areWebBarsVisible = true,
                showTabsSheet = false,
                showMenuSheet = false
            )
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
                areWebBarsVisible = true,
                navigationTriggerId = it.navigationTriggerId + 1,
                showTabsSheet = false
            )
        }
    }

    fun closeTab(tabId: String) {
        _uiState.update { state ->
            val staleClosedId = state.lastClosedTab?.id?.takeIf { it != tabId }
            val prunedPreviews = if (staleClosedId != null) state.tabPreviews - staleClosedId else state.tabPreviews
            if (state.isIncognitoMode) {
                val closed = state.incognitoTabs.firstOrNull { it.id == tabId }
                val remaining = state.incognitoTabs.filterNot { it.id == tabId }
                val nextActive = if (state.activeTabId == tabId) remaining.lastOrNull()?.id ?: "tab-1" else state.activeTabId
                state.copy(
                    incognitoTabs = remaining,
                    activeTabId = nextActive,
                    isIncognitoMode = remaining.isNotEmpty(),
                    lastClosedTab = closed,
                    showClosedTabPopup = closed != null,
                    tabPreviews = prunedPreviews
                )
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
                        webPageTitle = "New Tab",
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
                    )
                } else {
                    val nextActive = if (state.activeTabId == tabId) remaining.last().id else state.activeTabId
                    val activeTab = remaining.firstOrNull { it.id == nextActive }
                    state.copy(
                        tabs = remaining,
                        activeTabId = nextActive,
                        isViewingWeb = activeTab?.isHome == false,
                        currentUrl = activeTab?.url ?: "",
                        lastClosedTab = closed,
                        showClosedTabPopup = closed != null,
                        tabPreviews = prunedPreviews
                    )
                }
            }
        }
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
                webPageTitle = closed.title,
                areWebBarsVisible = true,
                lastClosedTab = null,
                showClosedTabPopup = false
            )
        }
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
    fun setThemeMode(mode: ThemeMode) = _uiState.update { it.copy(themeMode = mode) }
    fun setMaterialDesignUi(enabled: Boolean) = _uiState.update { it.copy(materialDesignUi = enabled) }
    fun setReduceAnimations(reduce: Boolean) = _uiState.update { it.copy(reduceAnimations = reduce) }
    fun setAnimationScale(scale: Float) = _uiState.update { it.copy(animationScale = scale) }
    fun setDefaultSearchEngine(engine: String) = _uiState.update { it.copy(defaultSearchEngine = engine) }
    fun setUiGradient(gradientId: String?) = _uiState.update { it.copy(uiGradientId = gradientId) }
    fun setHomeWallpaper(mode: String, style: String = _uiState.value.wallpaperStyle) =
        _uiState.update { it.copy(wallpaperMode = mode, wallpaperStyle = style) }

    fun setSingleAppColor(colorHex: Long) = _uiState.update {
        it.copy(customPrimaryHex = colorHex, customIconBgHex = null, isDualColorActive = false)
    }

    fun setDualAppColor(darkHex: Long, lightHex: Long) = _uiState.update {
        it.copy(customPrimaryHex = darkHex, customIconBgHex = lightHex, isDualColorActive = true)
    }

    fun resetAppColor() = _uiState.update {
        it.copy(customPrimaryHex = null, customIconBgHex = null, isDualColorActive = false)
    }

    fun setShowSpeedDialsOnHome(show: Boolean) = _uiState.update { it.copy(showSpeedDialsOnHome = show) }
    fun setShowBookmarksOnHome(show: Boolean) = _uiState.update { it.copy(showBookmarksOnHome = show) }
    fun setShowRecentOnHome(show: Boolean) = _uiState.update { it.copy(showRecentOnHome = show) }
    fun setHideBarsOnScroll(hide: Boolean) = _uiState.update {
        it.copy(hideBarsOnScroll = hide, areWebBarsVisible = if (!hide) true else it.areWebBarsVisible)
    }
    fun setWebBarsVisible(visible: Boolean) = _uiState.update { state ->
        val resolved = if (state.hideBarsOnScroll) visible else true
        if (state.areWebBarsVisible == resolved) state else state.copy(areWebBarsVisible = resolved)
    }
    fun toggleDesktopMode() = _uiState.update { it.copy(desktopMode = !it.desktopMode) }
    fun setDesktopMode(enabled: Boolean) = _uiState.update { it.copy(desktopMode = enabled) }
    fun setJavaScriptEnabled(enabled: Boolean) = _uiState.update { it.copy(javaScriptEnabled = enabled) }
    fun setBlockThirdPartyCookies(block: Boolean) = _uiState.update { it.copy(blockThirdPartyCookies = block) }
    fun setAdBlockEnabled(enabled: Boolean) = _uiState.update { it.copy(adBlockEnabled = enabled) }
    fun setForceDarkWeb(enabled: Boolean) = _uiState.update { it.copy(forceDarkWeb = enabled) }
    fun setTextZoomPercent(percent: Int) = _uiState.update { it.copy(textZoomPercent = percent) }
    fun toggleFullscreen() = _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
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

    fun setSafeBrowsingEnabled(enabled: Boolean) = _uiState.update { it.copy(safeBrowsingEnabled = enabled) }
    fun setHttpsOnlyMode(enabled: Boolean) = _uiState.update { it.copy(httpsOnlyMode = enabled) }
    fun incrementAdsBlocked() = _uiState.update { it.copy(adsBlockedCount = it.adsBlockedCount + 1) }
    fun incrementDnsBlocked() = _uiState.update { it.copy(dnsBlockedCount = it.dnsBlockedCount + 1) }
    fun recordResolvedDns(host: String, ip: String?, latencyMs: Long) = _uiState.update {
        it.copy(lastResolvedHost = host, lastResolvedIp = ip, lastDnsLatencyMs = latencyMs)
    }

    fun clearBrowsingData() {
        WebViewDnsResolver.clearCache()
        _uiState.update {
            it.copy(
                historyItems = emptyList(),
                adsBlockedCount = 0,
                dnsBlockedCount = 0,
                tabPreviews = emptyMap(),
                clearCacheTrigger = it.clearCacheTrigger + 1
            )
        }
    }

    fun resetAllSettings() {
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveProvider(DnsProvider.ADGUARD)
        CustomDnsStore.saveActiveCustomId(null)
        _uiState.update {
            it.copy(
                themeMode = ThemeMode.SYSTEM,
                materialDesignUi = false,
                reduceAnimations = false,
                animationScale = 0.75f,
                defaultSearchEngine = "Google",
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
                activeToolMenuIds = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
                availableToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
                activeToolbarToolIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
                availableToolbarToolIds = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS
            )
        }
    }
}
