package com.example.ui

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.sync.withLock
import com.example.data.BackupRestoreManager
import com.example.data.BackupRestoreSummary
import com.example.data.BrowserPreferencesStore
import com.example.data.CustomSearchEngine
import com.example.data.HomeWallpaperItem
import com.example.data.HomeWallpaperStore
import com.example.data.SavedLoginStore
import com.example.data.SessionRestoreMode
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.data.SuggestionsPrivacyMode
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.downloads.DownloadRepository
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadForegroundService
import com.example.downloads.DownloadMetadataUtils
import com.example.data.history.BrowsonDatabase
import com.example.data.history.HistoryRepository
import com.example.media.BackgroundYouTubeMediaHost
import com.example.media.MediaPlaybackForegroundService
import com.example.media.TabMediaPlaybackState
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsStore
import com.example.dns.CustomDnsValidator
import com.example.model.AnimationType
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.model.ClosedTabEntry
import com.example.model.DownloadFolderPreset
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DownloadStreamHint
import com.example.model.DuplicateResolutionMode
import com.example.model.ExternalAppLinkMode
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.PendingDownloadRequest
import com.example.model.PendingDuplicateDownloadPrompt
import com.example.model.PendingSaveLoginPrompt
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.model.StreamQualityOption
import com.example.model.UiDesignTier
import com.example.model.presetForUiDesignTier
import com.example.model.WebpageThemeOverride
import com.example.model.applyCustomItemOrder
import com.example.model.buildUniqueRecentSiteItems
import com.example.model.COPIED_SPEED_DIAL_FOLDER_PREFIX
import com.example.model.extractRecentSiteHostKey
import com.example.model.MIRRORED_BOOKMARK_FOLDER_PREFIX
import com.example.model.reorderHomeGridItems
import com.example.model.shouldMirrorBookmarkFolderOnHome
import com.example.network.DnsProvider
import com.example.network.SearchSettingsStore
import com.example.network.SearchSuggestionService
import com.example.network.WebViewDnsResolver
import com.example.ui.components.extractDomain
import com.example.ui.components.normalizeUrl
import com.example.webview.OfflinePageItem
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private data class StartupIoPayload(
    val savedLogins: List<SavedLoginEntry>,
    val neverSaveDomains: Set<String>,
    val autoBackupConfig: com.example.data.AutoBackupConfig,
    val bmRepo: BookmarkRepository,
    val histRepo: HistoryRepository,
    val dlRepo: DownloadRepository,
    val offlinePages: List<OfflinePageItem>
)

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
    private val bookmarkDbMutex = kotlinx.coroutines.sync.Mutex()
    private val pendingBookmarkAdds = java.util.concurrent.ConcurrentHashMap<String, BookmarkItem>()
    private val pendingBookmarkRemoves = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var pendingBookmarkClearAll: Boolean = false

    private fun getOrCreateBookmarkRepository(): BookmarkRepository? {
        bookmarkRepository?.let { return it }
        val ctx = appContextRef ?: return null
        return synchronized(this) {
            bookmarkRepository ?: BookmarkRepository(BrowsonDatabase.getInstance(ctx).bookmarkDao()).also {
                bookmarkRepository = it
            }
        }
    }
    private var historyRepository: HistoryRepository? = null
    private var downloadRepository: DownloadRepository? = null
    private var downloadManager: BrowserDownloadManager? = null
    private var appContextRef: Context? = null
    private val previewBitmapCache = PreviewBitmapCache(maxBytes = MAX_TAB_PREVIEW_CACHE_BYTES)
    internal var clockMsProvider: () -> Long = { System.currentTimeMillis() }
    private val tabLastActiveAtMs = mutableMapOf<String, Long>()
    private val tabUsageStats = mutableMapOf<String, TabWebViewPool.TabUsageMetrics>()
    private var activeTabTrackedId: String? = null
    private var activeTabSessionStartedAtMs: Long? = null
    private var tabFreezeTickerJob: Job? = null
    private var scrollPersistJob: Job? = null
    private var hasPendingScrollPersist: Boolean = false
    private var isAppInForeground: Boolean = true
    @Volatile
    private var adBlockModifiedInSession: Boolean = false
    @Volatile
    private var searchSuggestionsModifiedInSession: Boolean = false
    @Volatile
    private var dnsSettingsModifiedInSession: Boolean = false
    @Volatile
    private var proxySettingsModifiedInSession: Boolean = false
    private val backgroundMediaHostListener = object : BackgroundYouTubeMediaHost.HostEventListener {
        override fun onHostMediaPlaybackChanged(
            tabId: String,
            playing: Boolean,
            pageUrl: String,
            pageTitle: String,
            isShorts: Boolean,
            mediaTitle: String,
            artist: String,
            artworkUrl: String,
            siteIconUrl: String
        ) {
            onTabMediaPlaybackChanged(
                tabId = tabId,
                playing = playing,
                pageUrl = pageUrl,
                pageTitle = pageTitle,
                isShortsHint = isShorts,
                mediaTitle = mediaTitle,
                artist = artist,
                artworkUrl = artworkUrl,
                siteIconUrl = siteIconUrl
            )
        }

        override fun onHostMediaDismissed() {
            dismissAllMediaPlayback()
        }
    }

    private val _uiState = MutableStateFlow(
        BrowserUiState(
            speedDials = listOf(
                SpeedDialItem("dial-1", "Google", "https://www.google.com", "G", 0xFF4285F4),
                SpeedDialItem("dial-2", "YouTube", "https://www.youtube.com", "Y", 0xFFFF0000),
                SpeedDialItem("dial-3", "Wikipedia", "https://www.wikipedia.org", "W", 0xFF2D3748),
                SpeedDialItem("dial-4", "GitHub", "https://github.com", "GH", 0xFF181717),
                SpeedDialItem("dial-5", "Reddit", "https://www.reddit.com", "R", 0xFFFF4500),
                SpeedDialItem("dial-6", "X / Twitter", "https://x.com", "X", 0xFF0F1419),
                SpeedDialItem("dial-7", "Amazon", "https://www.amazon.com", "A", 0xFFFF9900),
                SpeedDialItem("dial-8", "BBC News", "https://www.bbc.com", "B", 0xFFBB1919)
            ),
            bookmarks = listOf(
                BookmarkItem("bm-1", "Android Developers", "https://developer.android.com", "AD", 0xFF3DDC84, folderId = "folder-tools", folderName = "Work & Tools"),
                BookmarkItem("bm-2", "TechCrunch", "https://techcrunch.com", "TC", 0xFF0A9928, folderId = "folder-mobile", folderName = "Mobile Bookmarks"),
                BookmarkItem("bm-3", "Hacker News", "https://news.ycombinator.com", "HN", 0xFFFF6600, folderId = "folder-reading", folderName = "Reading List"),
                BookmarkItem("bm-4", "Medium", "https://medium.com", "M", 0xFF000000, folderId = "folder-reading", folderName = "Reading List"),
                BookmarkItem("bm-5", "Weather", "https://weather.com", "W", 0xFF1B73E8, folderId = "folder-favorites", folderName = "Favorites")
            ),
            tabs = listOf(BrowserTab("tab-1", "Home", "", isHome = true)),
            historyItems = listOf(
                HistoryItem("hist-1", "Google Search", "https://www.google.com", now - 5 * 60_000),
                HistoryItem("hist-2", "Android Developers - Jetpack Compose", "https://developer.android.com/jetpack/compose", now - 25 * 60_000),
                HistoryItem("hist-3", "GitHub - Browson Source Code", "https://github.com", now - 80 * 60_000),
                HistoryItem("hist-4", "Wikipedia - Material Design 3", "https://en.wikipedia.org/wiki/Material_Design", now - 180 * 60_000),
                HistoryItem("hist-5", "Reddit - r/AndroidDev Community", "https://www.reddit.com/r/androiddev", now - 24 * 3600_000L),
                HistoryItem("hist-6", "YouTube - Android 15 Full Review", "https://www.youtube.com", now - 36 * 3600_000L)
            )
        )
    )
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    private val _tabPreviews = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val tabPreviews: StateFlow<Map<String, Bitmap>> = _tabPreviews.asStateFlow()
    private val tabPreviewPageKeys = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun attachPersistence(context: Context) {
        if (persistenceAttached) return
        persistenceAttached = true
        val appContext = context.applicationContext
        appContextRef = appContext
        BrowserPreferencesStore.init(appContext)
        TabWebViewPool.initDeviceRam(appContext)
        SearchSettingsStore.init(appContext)
        SavedLoginStore.init(appContext)
        SiteSettingsStore.init(appContext)
        SystemWebViewEngine.schedulePersistentCookiesEnabled(acceptCookies = true)

        val restoreMode = SiteSettingsStore.getSessionRestoreMode()
        val shouldClearTabStatesOnStart = restoreMode == SessionRestoreMode.START_CLEAN_HOME
        var shouldPersistNormalTabsOnStart = false

        _uiState.update { state ->
            val snapshotBase = com.example.data.BrowserUiCacheManager.loadSnapshot(appContext, state) ?: state
            val appliedBase = BrowserPreferencesStore.applyFirstRunRamDefaults(
                appContext,
                BrowserPreferencesStore.applyToState(snapshotBase)
            )
            val validWallpapers = HomeWallpaperStore.pruneMissingWallpapers(appContext, appliedBase.homeWallpapers)
            val validSelectedWallpaperId = appliedBase.selectedHomeWallpaperId
                ?.takeIf { id ->
                    validWallpapers.any { it.id == id } || HomeWallpaperStore.findBuiltIn(id) != null
                }
            val applied = appliedBase.copy(
                customSearchEngines = SiteSettingsStore.getCustomSearchEngines(),
                visitedDomains = SiteSettingsStore.getVisitedDomains(),
                sessionRestoreMode = restoreMode,
                suggestionsPrivacyMode = SiteSettingsStore.getSuggestionsPrivacyMode(),
                lockIncognito = SiteSettingsStore.isLockIncognitoEnabled(),
                lockSavedLogins = SiteSettingsStore.isLockSavedLoginsEnabled(),
                offlinePages = state.offlinePages,
                historyItems = emptyList(),
                homeWallpapers = validWallpapers,
                selectedHomeWallpaperId = validSelectedWallpaperId,
                homeWallpaperEnabled = appliedBase.homeWallpaperEnabled && validSelectedWallpaperId != null
            ).also { restored ->
                com.example.security.AppSecurityGuard.isEnabled = restored.appSecurityEnabled
                WebViewDnsResolver.updateActiveConfig(
                    enabled = restored.dnsEnabled,
                    provider = restored.dnsProvider,
                    customDns = restored.activeCustomDns
                )
            }

            val restoredState = when (restoreMode) {
                SessionRestoreMode.START_CLEAN_HOME -> {
                    val freshHome = BrowserTab("tab-1", "Home", "", isHome = true)
                    applied.copy(
                        tabs = listOf(freshHome),
                        activeTabId = freshHome.id,
                        isIncognitoMode = false,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "New Tab",
                        canGoBack = false,
                        canGoForward = false
                    )
                }
                SessionRestoreMode.ALWAYS_OPEN_NEW_TAB -> {
                    val existingHomeTab = applied.tabs.firstOrNull { it.isHome || it.url.isBlank() }
                    if (existingHomeTab != null) {
                        if (applied.activeTabId != existingHomeTab.id) {
                            shouldPersistNormalTabsOnStart = true
                        }
                        applied.copy(
                            activeTabId = existingHomeTab.id,
                            isIncognitoMode = false,
                            isViewingWeb = false,
                            currentUrl = "",
                            searchInput = "",
                            webPageTitle = existingHomeTab.title.ifBlank { "New Tab" },
                            canGoBack = false,
                            canGoForward = false
                        )
                    } else {
                        val existingIds = (applied.tabs + applied.incognitoTabs).map { it.id }.toSet()
                        var newId: String
                        do {
                            newId = "tab-${UUID.randomUUID().toString().take(8)}"
                        } while (newId in existingIds)
                        val newHomeTab = BrowserTab(newId, "New Tab", "", isHome = true, isIncognito = false)
                        val updatedTabs = insertTabAfterActive(applied.tabs, applied.activeTabId, newHomeTab)
                        shouldPersistNormalTabsOnStart = true
                        applied.copy(
                            tabs = updatedTabs,
                            activeTabId = newHomeTab.id,
                            isIncognitoMode = false,
                            isViewingWeb = false,
                            currentUrl = "",
                            searchInput = "",
                            webPageTitle = "New Tab",
                            canGoBack = false,
                            canGoForward = false
                        )
                    }
                }
                SessionRestoreMode.RESTORE_LAST -> {
                    applied
                }
            }
            val liveSessions = BackgroundYouTubeMediaHost.webViewPool.activeSessionsSnapshot()
            val liveTabIds = liveSessions.keys
            val syncedState = if (liveTabIds.isNotEmpty()) {
                val hostPlaying = BackgroundYouTubeMediaHost.snapshotPlayingTabs()
                val updatedTabs = restoredState.tabs.map { tab ->
                    val liveSession = liveSessions[tab.id]
                    if (liveSession != null && !tab.isHome && liveSession.loadedNavId > 0L) {
                        val liveUrl = liveSession.currentDisplayUrl.takeIf { it.isNotBlank() } ?: tab.url
                        val liveTitle = liveSession.pageTitle.takeIf { it.isNotBlank() } ?: tab.title
                        tab.copy(url = liveUrl, title = liveTitle, navId = liveSession.loadedNavId)
                    } else {
                        tab
                    }
                }
                val validIds = (updatedTabs + restoredState.incognitoTabs).map { it.id }.toSet()
                val syncedPlaying = hostPlaying.filterKeys { it in validIds }
                val activeLive = updatedTabs.firstOrNull { it.id == restoredState.activeTabId }
                restoredState.copy(
                    tabs = updatedTabs,
                    currentUrl = if (activeLive != null && !activeLive.isHome) activeLive.url else restoredState.currentUrl,
                    searchInput = if (activeLive != null && !activeLive.isHome) activeLive.url else restoredState.searchInput,
                    webPageTitle = activeLive?.title ?: restoredState.webPageTitle,
                    playingMediaByTab = syncedPlaying,
                    isPlayingWebVideo = restoredState.activeTabId in syncedPlaying
                )
            } else {
                restoredState
            }
            recomputeTabPolicy(syncedState, bumpedTabId = syncedState.activeTabId)
        }
        if (shouldPersistNormalTabsOnStart) {
            persistNormalTabs()
        }
        syncTabFreezeTicker()
        BackgroundYouTubeMediaHost.setHostListener(backgroundMediaHostListener)
        syncBackgroundMediaHost()

        val defaultBookmarks = _uiState.value.bookmarks

        viewModelScope.launch {
            val dbPayload = try {
                withContext(Dispatchers.IO) {
                    val db = BrowsonDatabase.getInstance(appContext)
                    val bm = BookmarkRepository(db.bookmarkDao())
                    val hist = HistoryRepository(db.historyDao())
                    val dl = DownloadRepository(db.downloadDao())
                    bm.seedInitialDataIfNeeded(appContext, DEFAULT_BOOKMARK_FOLDERS, defaultBookmarks)
                    Triple(bm, hist, dl)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return@launch
            }
            val bmRepo = dbPayload.first
            val histRepo = dbPayload.second
            val dlRepo = dbPayload.third
            bookmarkRepository = bmRepo
            historyRepository = histRepo
            downloadRepository = dlRepo
            launch {
                bmRepo.allFolders
                    .catch { }
                    .collect { folders ->
                        if (folders.isNotEmpty() && _uiState.value.bookmarkFolders != folders) {
                            BrowserPreferencesStore.saveBookmarkFoldersCache(folders, sync = false)
                            _uiState.update { cur ->
                                if (cur.bookmarkFolders == folders) cur else cur.copy(bookmarkFolders = folders)
                            }
                            com.example.data.BrowserUiCacheManager.saveSnapshotIfChanged(appContext, _uiState.value)
                        }
                    }
            }
            launch {
                bmRepo.allBookmarks
                    .catch { }
                    .collect { items ->
                        val itemIds = items.mapTo(HashSet()) { it.id }
                        pendingBookmarkAdds.keys.removeAll { it in itemIds }
                        pendingBookmarkRemoves.removeAll { it !in itemIds }
                        if (pendingBookmarkClearAll && items.isEmpty()) {
                            pendingBookmarkClearAll = false
                        }
                        val base = if (pendingBookmarkClearAll) {
                            emptyList()
                        } else {
                            items.filterNot { it.id in pendingBookmarkRemoves }
                        }
                        val pendingToAdd = pendingBookmarkAdds.values.filter { it.id !in itemIds }
                        val reconciled = if (pendingToAdd.isEmpty()) base else base + pendingToAdd
                        if (_uiState.value.bookmarks != reconciled) {
                            BrowserPreferencesStore.saveBookmarksCache(reconciled, sync = false)
                            _uiState.update { cur ->
                                if (cur.bookmarks == reconciled) cur else cur.copy(bookmarks = reconciled)
                            }
                            com.example.data.BrowserUiCacheManager.saveSnapshotIfChanged(appContext, _uiState.value)
                        }
                    }
            }
            launch(Dispatchers.IO) {
                val normalWebTabs = _uiState.value.tabs.filter { !it.isIncognito && !it.isHome && it.url.isNotBlank() }
                val keepIds = normalWebTabs.map { it.id }.toSet()
                com.example.data.BrowserUiCacheManager.retainTabPreviews(appContext, keepIds)
                val restored = mutableMapOf<String, Bitmap>()
                normalWebTabs.forEach { tab ->
                    val cachedBmp = com.example.data.BrowserUiCacheManager.loadTabPreview(appContext, tab.id)
                    if (cachedBmp != null && !cachedBmp.isRecycled) {
                        val key = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(tab.url)
                        if (key.isNotBlank()) {
                            previewBitmapCache.put(tab.id, key, cachedBmp)
                            tabPreviewPageKeys[tab.id] = key
                        }
                        restored[tab.id] = cachedBmp
                    }
                }
                if (restored.isNotEmpty()) {
                    _tabPreviews.update { current -> restored + current }
                }
                com.example.data.BrowserUiCacheManager.saveSnapshotIfChanged(appContext, _uiState.value)
            }
            launch {
                histRepo.allHistory
                    .catch { }
                    .collect { items ->
                        _uiState.update { cur ->
                            if (cur.historyItems == items) cur else cur.copy(historyItems = items)
                        }
                    }
            }

            val startupData = try {
                withContext(Dispatchers.IO) {
                    if (shouldClearTabStatesOnStart) {
                        runCatching { com.example.webview.WebViewTabStateStore.clearAllStates(appContext) }
                    }
                    val loadedLogins = runCatching { SavedLoginStore.getAllLogins() }.getOrDefault(emptyList())
                    val loadedNeverSave = runCatching { SavedLoginStore.getNeverSaveDomains() }.getOrDefault(emptySet())
                    com.example.data.AutoBackupManager.init(appContext)
                    val loadedAutoBackup = com.example.data.AutoBackupManager.loadConfig()
                    runCatching { com.example.data.AutoBackupWorker.scheduleOrCancel(appContext, loadedAutoBackup) }
                    val offline = SystemWebViewEngine.loadOfflinePages(appContext)
                    StartupIoPayload(
                        savedLogins = loadedLogins,
                        neverSaveDomains = loadedNeverSave,
                        autoBackupConfig = loadedAutoBackup,
                        bmRepo = bmRepo,
                        histRepo = histRepo,
                        dlRepo = dlRepo,
                        offlinePages = offline
                    )
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                return@launch
            }
            _uiState.update { cur ->
                cur.copy(
                    savedLogins = startupData.savedLogins,
                    neverSaveDomains = startupData.neverSaveDomains,
                    autoBackupConfig = startupData.autoBackupConfig,
                    offlinePages = if (startupData.offlinePages.isNotEmpty()) startupData.offlinePages else cur.offlinePages
                )
            }

            val dlMgr = BrowserDownloadManager(
                context = appContext,
                repository = dlRepo,
                onStatusNotice = { notice -> handleDownloadStatusNotice(notice) }
            ).apply {
                wifiOnlyDownloads = _uiState.value.wifiOnlyDownloads
                mediaGrabberEnabled = _uiState.value.mediaGrabberEnabled
                detectHlsStreamsEnabled = _uiState.value.detectHlsStreamsEnabled
                setMaxConcurrentDownloads(_uiState.value.maxConcurrentDownloads)
                multiThreadEnabled = _uiState.value.multiThreadEnabled
                setMultiThreadCount(_uiState.value.multiThreadCount)
                setDownloadSpeedLimitKbps(_uiState.value.downloadSpeedLimitKbps)
                expiredLinkRefresher = { failedItem ->
                    resolveFreshDownloadLink(failedItem)
                }
            }
            downloadManager = dlMgr

            launch {
                dlRepo.allDownloads
                    .catch { }
                    .collect { items ->
                        _uiState.update { it.copy(downloadItems = items) }
                    }
            }
            launch {
                dlMgr.turtleModeDownloadIdsFlow
                    .catch { }
                    .collect { ids ->
                        _uiState.update { it.copy(turtleModeDownloadIds = ids) }
                    }
            }
            launch {
                dlMgr.turtleExcludedDownloadIdsFlow
                    .catch { }
                    .collect { excluded ->
                        _uiState.update { it.copy(turtleExcludedDownloadIds = excluded) }
                    }
            }
            launch {
                dlMgr.waitForWifiDownloadIdsFlow
                    .catch { }
                    .collect { wifiIds ->
                        _uiState.update { it.copy(waitForWifiDownloadIds = wifiIds) }
                    }
            }
            launch {
                dlMgr.liveRecordingIdsFlow
                    .catch { }
                    .collect { liveIds ->
                        _uiState.update { it.copy(liveRecordingIds = liveIds) }
                    }
            }
            launch {
                dlMgr.perFileSpeedLimitsFlow
                    .catch { }
                    .collect { limits ->
                        _uiState.update { it.copy(perFileSpeedLimitsKbps = limits) }
                    }
            }
        }
    }

    override fun onCleared() {
        BackgroundYouTubeMediaHost.clearListenerIfMatches(backgroundMediaHostListener)
        tabFreezeTickerJob?.cancel()
        tabFreezeTickerJob = null
        flushPendingScrollPersist()
        downloadManager?.release()
        previewBitmapCache.clear()
        tabLastActiveAtMs.clear()
        tabUsageStats.clear()
        activeTabTrackedId = null
        activeTabSessionStartedAtMs = null
        super.onCleared()
    }

    private fun persistSettings() {
        val snapshot = _uiState.value
        BrowserPreferencesStore.saveSettings(snapshot, sync = false)
        appContextRef?.let { ctx ->
            com.example.data.BrowserUiCacheManager.saveSnapshotIfChanged(ctx, snapshot)
        }
        com.example.sync.DeviceSyncStore.markLocalSettingsChanged()
    }

    private fun persistNormalTabs() {
        val state = _uiState.value
        BrowserPreferencesStore.saveNormalTabs(
            tabs = state.tabs,
            activeTabId = if (!state.isIncognitoMode) state.activeTabId else null
        )
        appContextRef?.let { ctx ->
            com.example.data.BrowserUiCacheManager.saveSnapshotIfChanged(ctx, state)
        }
    }

    private fun flushPendingScrollPersist() {
        scrollPersistJob?.cancel()
        scrollPersistJob = null
        if (hasPendingScrollPersist) {
            hasPendingScrollPersist = false
            persistNormalTabs()
        }
    }

    private fun recomputeTabPolicy(
        state: BrowserUiState,
        bumpedTabId: String? = null,
        unfreezeTabId: String? = null,
        previousActiveTabId: String? = null,
        nowMs: Long = clockMsProvider()
    ): BrowserUiState {
        val allTabs = state.tabs + state.incognitoTabs
        val allTabIds = allTabs.map { it.id }.toSet()
        val webTabIds = allTabs.filter { !it.isHome && it.url.isNotBlank() }.map { it.id }
        val webTabIdSet = webTabIds.toSet()

        tabLastActiveAtMs.keys.retainAll(webTabIdSet)
        tabUsageStats.keys.retainAll(webTabIdSet)

        // Flush dwell time for the tab that was just active.
        val trackedId = activeTabTrackedId
        val sessionStart = activeTabSessionStartedAtMs
        if (trackedId != null && sessionStart != null && trackedId in webTabIdSet && nowMs > sessionStart) {
            val existing = tabUsageStats[trackedId]
            if (existing != null) {
                tabUsageStats[trackedId] = existing.copy(
                    totalActiveMs = existing.totalActiveMs + (nowMs - sessionStart),
                    lastActiveAtMs = nowMs
                )
            }
            activeTabSessionStartedAtMs = if (trackedId == state.activeTabId && !state.showTabsSheet) nowMs else null
        }

        if (previousActiveTabId != null &&
            previousActiveTabId != state.activeTabId &&
            previousActiveTabId in webTabIdSet
        ) {
            tabLastActiveAtMs[previousActiveTabId] = nowMs
            tabUsageStats[previousActiveTabId]?.let { prev ->
                tabUsageStats[previousActiveTabId] = prev.copy(lastActiveAtMs = nowMs)
            }
        }
        val newlyTrackedIds = webTabIds.filterTo(HashSet()) { it !in tabUsageStats }
        val isActiveNewlyTracked = state.activeTabId in newlyTrackedIds
        webTabIds.forEach { id ->
            if (id !in tabLastActiveAtMs) {
                tabLastActiveAtMs[id] = nowMs
            }
            if (id !in tabUsageStats) {
                tabUsageStats[id] = TabWebViewPool.TabUsageMetrics(
                    tabId = id,
                    openedAtMs = nowMs,
                    lastActiveAtMs = nowMs,
                    totalActiveMs = 0L,
                    activationCount = 1
                )
            }
        }
        val isActiveBecomingFocused = !state.showTabsSheet &&
            state.activeTabId in webTabIdSet &&
            (trackedId != state.activeTabId || activeTabSessionStartedAtMs == null)
        var bumpedActiveTab = false
        if (!state.showTabsSheet && state.activeTabId in webTabIdSet) {
            tabLastActiveAtMs[state.activeTabId] = nowMs
            val currentMetrics = tabUsageStats[state.activeTabId]
            if (currentMetrics != null) {
                val shouldBumpRevisit = !isActiveNewlyTracked && isActiveBecomingFocused &&
                    (previousActiveTabId != null || (trackedId != null && trackedId != state.activeTabId))
                bumpedActiveTab = shouldBumpRevisit
                tabUsageStats[state.activeTabId] = currentMetrics.copy(
                    lastActiveAtMs = nowMs,
                    activationCount = if (shouldBumpRevisit) currentMetrics.activationCount + 1 else currentMetrics.activationCount
                )
            }
            activeTabTrackedId = state.activeTabId
            activeTabSessionStartedAtMs = nowMs
        } else if (state.showTabsSheet) {
            activeTabSessionStartedAtMs = null
        }
        if (unfreezeTabId != null &&
            unfreezeTabId in webTabIdSet &&
            unfreezeTabId !in newlyTrackedIds &&
            !(unfreezeTabId == state.activeTabId && bumpedActiveTab)
        ) {
            tabLastActiveAtMs[unfreezeTabId] = nowMs
            val wasInactiveOrFrozen = unfreezeTabId in state.frozenTabIds ||
                unfreezeTabId in state.stoppedTabIds ||
                unfreezeTabId in state.manualFrozenTabIds ||
                unfreezeTabId in state.timedFrozenTabIds
            if (wasInactiveOrFrozen) {
                tabUsageStats[unfreezeTabId]?.let { metrics ->
                    tabUsageStats[unfreezeTabId] = metrics.copy(
                        lastActiveAtMs = nowMs,
                        activationCount = metrics.activationCount + 1
                    )
                }
            }
        }

        val nextOrder = if (bumpedTabId != null && bumpedTabId in allTabIds) {
            (listOf(bumpedTabId) + state.recentTabOrder.filter { it != bumpedTabId && it in allTabIds })
        } else {
            state.recentTabOrder.filter { it in allTabIds }
        }

        val keepAliveIds = computeKeepAliveBackgroundMediaTabIds(state)
        val autoUnfreezeIds = buildSet {
            if (unfreezeTabId != null) add(unfreezeTabId)
            if (!state.showTabsSheet) add(state.activeTabId)
            addAll(keepAliveIds)
        }
        val prunedManual = (state.manualFrozenTabIds - autoUnfreezeIds).filter { it in webTabIdSet }.toSet()
        val prunedTimed = if (state.tabFreezeEnabled) {
            (state.timedFrozenTabIds - autoUnfreezeIds - state.activeTabId).filter { it in webTabIdSet }.toSet()
        } else {
            emptySet()
        }

        val usageSnapshot = tabUsageStats.toMap()
        val plan = TabWebViewPool.computeTabControlPolicy(
            allWebTabIds = webTabIds,
            activeTabId = state.activeTabId,
            orderedMruTabIds = nextOrder,
            smartTabControlEnabled = state.smartTabControlEnabled,
            runningTabLimitEnabled = state.runningTabLimitEnabled,
            runningTabLimitCount = state.runningTabLimitCount,
            forcedFrozenTabIds = prunedManual + prunedTimed,
            allowFreezeActiveTab = state.showTabsSheet,
            uiDesignTier = state.uiDesignTier,
            tabUsageById = usageSnapshot,
            nowMs = nowMs
        )
        val effectiveStopped = plan.stoppedTabIds - keepAliveIds
        val effectiveFrozen = (plan.frozenTabIds - keepAliveIds) - effectiveStopped
        return state.copy(
            recentTabOrder = nextOrder,
            manualFrozenTabIds = prunedManual,
            timedFrozenTabIds = prunedTimed,
            frozenTabIds = effectiveFrozen,
            stoppedTabIds = effectiveStopped,
            tabUsageStats = usageSnapshot
        )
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
            val snapshot = _uiState.value
            if (!snapshot.searchSuggestionsEnabled || activeSuggestionQuery != trimmed) {
                return@launch
            }
            if (snapshot.suggestionsPrivacyMode == SuggestionsPrivacyMode.LOCAL_ONLY) {
                val candidates = buildList {
                    addAll(snapshot.recentSearches)
                    snapshot.bookmarks.forEach { add(it.title); add(it.url) }
                    snapshot.historyItems.forEach { add(it.title); add(it.url) }
                }.distinct()
                val localResults = SearchSuggestionService.buildLocalSuggestions(trimmed, candidates)
                _uiState.update { state ->
                    if (!state.searchSuggestionsEnabled || activeSuggestionQuery != trimmed) {
                        state.copy(isLoadingSuggestions = false)
                    } else {
                        state.copy(searchSuggestions = localResults, isLoadingSuggestions = false)
                    }
                }
                return@launch
            }
            _uiState.update { it.copy(isLoadingSuggestions = true) }
            val results = suggestionService.fetchSuggestions(trimmed, snapshot.defaultSearchEngine)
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

    fun recordRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        if (SystemWebViewEngine.isValidWebsite(trimmed)) return
        val state = _uiState.value
        if (!state.isIncognitoMode) {
            val updatedRecent = (listOf(trimmed) + state.recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) }).take(30)
            _uiState.update { it.copy(recentSearches = updatedRecent) }
            persistSettings()
        }
    }

    fun submitSearch(query: String = _uiState.value.searchInput) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        clearSearchSuggestions()
        recordRecentSearch(trimmed)
        val state = _uiState.value
        val targetUrl = SystemWebViewEngine.formatAddressOrSearch(
            input = trimmed,
            engineName = state.defaultSearchEngine,
            httpsOnly = state.httpsOnlyMode,
            customEngines = state.customSearchEngines
        )
        val initialTitle = if (SystemWebViewEngine.isValidWebsite(trimmed)) extractDomain(targetUrl) else trimmed
        navigateToUrl(targetUrl, initialTitle)
    }

    fun removeRecentSearch(query: String) {
        _uiState.update { state ->
            state.copy(recentSearches = state.recentSearches.filterNot { it.equals(query, ignoreCase = true) })
        }
        persistSettings()
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        persistSettings()
    }

    fun navigateToUrl(
        url: String,
        title: String? = null,
        skipAddressBarTransition: Boolean = false
    ) {
        clearSearchSuggestions()
        val pageTitle = title ?: extractDomain(url)
        var shouldRecordHistory = false
        _uiState.update { state ->
            shouldRecordHistory = url.isNotBlank() && !state.isIncognitoMode
            val updatedHistory = if (shouldRecordHistory) {
                listOf(HistoryItem(UUID.randomUUID().toString(), pageTitle, url)) +
                    state.historyItems.filterNot { it.url == url }
            } else {
                state.historyItems
            }
            val nextTrigger = state.navigationTriggerId + 1L
            val prevHost = extractDomain(state.currentUrl)
            val nextHost = extractDomain(url)
            val hostChanged = prevHost.isBlank() || nextHost.isBlank() || !prevHost.equals(nextHost, ignoreCase = true)
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) {
                    tab.copy(title = pageTitle, url = url, isHome = false, navId = nextTrigger)
                } else {
                    tab
                }
            }
            val updated = state.copy(
                currentUrl = url,
                searchInput = url,
                isViewingWeb = true,
                webPageTitle = pageTitle,
                canGoBack = true,
                canGoForward = false,
                historyItems = updatedHistory,
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(updateTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(updateTab) else state.incognitoTabs,
                areWebBarsVisible = true,
                skipAddressBarTransition = skipAddressBarTransition,
                navigationTriggerId = nextTrigger,
                tabPreviews = state.tabPreviews - state.activeTabId,
                webpageThemeOverrides = if (hostChanged) state.webpageThemeOverrides - state.activeTabId else state.webpageThemeOverrides,
                webpageNativeDarkByTab = state.webpageNativeDarkByTab - state.activeTabId,
                playingMediaByTab = state.playingMediaByTab - state.activeTabId,
                isPlayingWebVideo = false
            )
            recomputeTabPolicy(updated, bumpedTabId = state.activeTabId, unfreezeTabId = state.activeTabId)
        }
        invalidateTabPreview(_uiState.value.activeTabId)
        syncBackgroundMediaHost()
        persistNormalTabs()
        appContextRef?.let { ctx ->
            val currentState = _uiState.value
            if (!currentState.isIncognitoMode) {
                com.example.webview.WebViewTabStateStore.deleteTabState(ctx, currentState.activeTabId)
            }
        }
        if (shouldRecordHistory) {
            if (SiteSettingsStore.recordVisitedDomainIfAllowed(url, savedBookmarkAndSpeedDialHosts())) {
                val updatedDomains = SiteSettingsStore.getVisitedDomains()
                _uiState.update { it.copy(visitedDomains = updatedDomains) }
            }
            viewModelScope.launch(Dispatchers.IO) {
                resolveHistoryRepository()?.recordVisit(url, pageTitle)
            }
        }
    }

    private fun resolveHistoryRepository(): HistoryRepository? =
        historyRepository ?: appContextRef?.let {
            HistoryRepository(BrowsonDatabase.getInstance(it).historyDao())
        }

    private fun sanitizeTabForDisplay(tab: BrowserTab): BrowserTab {
        val cleanUrl = tab.url.trim().takeUnless { it.equals("about:blank", ignoreCase = true) }.orEmpty()
        val resolvedHome = tab.isHome || cleanUrl.isBlank()
        return if (resolvedHome) {
            val cleanTitle = tab.title.takeUnless { it.equals("about:blank", ignoreCase = true) }.orEmpty().ifBlank { "Home" }
            tab.copy(title = cleanTitle, url = "", isHome = true)
        } else if (cleanUrl != tab.url) {
            tab.copy(url = cleanUrl)
        } else {
            tab
        }
    }

    fun onWebPageNavigated(
        url: String,
        title: String?,
        canGoBack: Boolean,
        canGoForward: Boolean,
        recordHistory: Boolean,
        sourceTabId: String? = null
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank() || cleanUrl.equals("about:blank", ignoreCase = true)) return
        val resolvedTitle = title?.takeIf {
            it.isNotBlank() && !it.equals("about:blank", ignoreCase = true)
        } ?: extractDomain(cleanUrl)
        var shouldRecord = false
        var didUpdateAnyState = false
        _uiState.update { state ->
            val targetTabId = sourceTabId ?: state.activeTabId
            val existingTarget = (state.tabs + state.incognitoTabs).firstOrNull { it.id == targetTabId }
            if (sourceTabId != null && existingTarget == null) {
                return@update state
            }
            if (sourceTabId != null && existingTarget != null && existingTarget.isHome &&
                (state.activeTabId != sourceTabId || !state.isViewingWeb)
            ) {
                return@update state
            }
            val isTargetActiveWeb = targetTabId == state.activeTabId &&
                (sourceTabId == null || state.isViewingWeb)
            val isTargetIncognito = existingTarget?.isIncognito ?: state.isIncognitoMode
            shouldRecord = recordHistory && !isTargetIncognito
            didUpdateAnyState = true
            val updatedHistory = if (shouldRecord) {
                listOf(HistoryItem(UUID.randomUUID().toString(), resolvedTitle, cleanUrl)) +
                    state.historyItems.filterNot { it.url == cleanUrl }
            } else {
                state.historyItems
            }
            val prevTabHost = extractDomain(existingTarget?.url.orEmpty())
            val nextTabHost = extractDomain(cleanUrl)
            val hostChanged = prevTabHost.isNotBlank() && nextTabHost.isNotBlank() && !prevTabHost.equals(nextTabHost, ignoreCase = true)
            val updateTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == targetTabId) {
                    val sameUrl = tab.url.equals(cleanUrl, ignoreCase = false)
                    tab.copy(
                        title = resolvedTitle,
                        url = cleanUrl,
                        isHome = false,
                        scrollY = if (sameUrl) tab.scrollY else 0
                    )
                } else {
                    tab
                }
            }
            val currentMedia = state.playingMediaByTab[targetTabId]
            val navigatedIsShorts = SystemWebViewEngine.isYouTubeShortsUrl(cleanUrl)
            val navigatedIsYouTubeNonWatch = SystemWebViewEngine.isYouTubeNonWatchPageUrl(cleanUrl)
            val isBgTarget = targetTabId != state.activeTabId || !state.isViewingWeb
            val shouldStopMediaOnNav = currentMedia != null && (
                navigatedIsYouTubeNonWatch ||
                    (isBgTarget && (
                        navigatedIsShorts ||
                            !state.backgroundMediaPlaybackEnabled ||
                            (SystemWebViewEngine.isYouTubeUrl(cleanUrl) && !(existingTarget?.youtubeBackgroundPlayEnabled ?: true))
                        ))
                )
            val nextMediaMap = when {
                shouldStopMediaOnNav -> state.playingMediaByTab - targetTabId
                currentMedia != null -> state.playingMediaByTab + (
                    targetTabId to currentMedia.copy(
                        url = cleanUrl,
                        title = resolvedTitle,
                        isShorts = navigatedIsShorts
                    )
                    )
                else -> state.playingMediaByTab
            }
            val nextState = state.copy(
                currentUrl = if (isTargetActiveWeb) cleanUrl else state.currentUrl,
                searchInput = if (isTargetActiveWeb) cleanUrl else state.searchInput,
                webPageTitle = if (isTargetActiveWeb) resolvedTitle else state.webPageTitle,
                canGoBack = if (isTargetActiveWeb) (canGoBack || state.isViewingWeb) else state.canGoBack,
                canGoForward = if (isTargetActiveWeb) canGoForward else state.canGoForward,
                historyItems = updatedHistory,
                tabs = if (isTargetIncognito) state.tabs else state.tabs.map(updateTab),
                incognitoTabs = if (isTargetIncognito) state.incognitoTabs.map(updateTab) else state.incognitoTabs,
                webpageThemeOverrides = if (hostChanged) state.webpageThemeOverrides - targetTabId else state.webpageThemeOverrides,
                webpageNativeDarkByTab = if (hostChanged) state.webpageNativeDarkByTab - targetTabId else state.webpageNativeDarkByTab,
                playingMediaByTab = nextMediaMap,
                isPlayingWebVideo = if (shouldStopMediaOnNav && isTargetActiveWeb) false else state.isPlayingWebVideo
            )
            if (shouldStopMediaOnNav) {
                BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(targetTabId)
                recomputeTabPolicy(nextState)
            } else {
                nextState
            }
        }
        if (!didUpdateAnyState) return
        if (SystemWebViewEngine.isYouTubeNonWatchPageUrl(cleanUrl)) {
            syncBackgroundMediaHost()
        }
        val resolvedTargetTabId = sourceTabId ?: _uiState.value.activeTabId
        val navPageKey = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(cleanUrl)
        val activePreviewKey = tabPreviewPageKeys[resolvedTargetTabId]
        if (navPageKey.isNotBlank() &&
            activePreviewKey != null &&
            !com.example.webview.SystemWebViewEngine.areSamePreviewPageIgnoreQuery(activePreviewKey, navPageKey)
        ) {
            tabPreviewPageKeys.remove(resolvedTargetTabId)
            _tabPreviews.update { previews ->
                if (resolvedTargetTabId in previews) previews - resolvedTargetTabId else previews
            }
            _uiState.update { state ->
                if (resolvedTargetTabId in state.tabPreviews) {
                    state.copy(tabPreviews = state.tabPreviews - resolvedTargetTabId)
                } else {
                    state
                }
            }
        }
        syncBackgroundMediaHost()
        persistNormalTabs()
        if (shouldRecord) {
            if (SiteSettingsStore.recordVisitedDomainIfAllowed(cleanUrl, savedBookmarkAndSpeedDialHosts())) {
                val updatedDomains = SiteSettingsStore.getVisitedDomains()
                _uiState.update { it.copy(visitedDomains = updatedDomains) }
            }
            viewModelScope.launch(Dispatchers.IO) {
                resolveHistoryRepository()?.recordVisit(cleanUrl, resolvedTitle)
            }
        }
    }

    fun updateTabScrollY(tabId: String, scrollY: Int) {
        if (tabId.isBlank()) return
        val clampedY = scrollY.coerceAtLeast(0)
        var changedNormalTab = false
        _uiState.update { state ->
            var mutated = false
            val nextNormal = state.tabs.map { tab ->
                if (tab.id == tabId && !tab.isHome && tab.scrollY != clampedY) {
                    mutated = true
                    changedNormalTab = true
                    tab.copy(scrollY = clampedY)
                } else {
                    tab
                }
            }
            val nextIncognito = if (!mutated) {
                state.incognitoTabs.map { tab ->
                    if (tab.id == tabId && !tab.isHome && tab.scrollY != clampedY) {
                        mutated = true
                        tab.copy(scrollY = clampedY)
                    } else {
                        tab
                    }
                }
            } else {
                state.incognitoTabs
            }
            if (!mutated) state else state.copy(tabs = nextNormal, incognitoTabs = nextIncognito)
        }
        if (changedNormalTab) {
            hasPendingScrollPersist = true
            scrollPersistJob?.cancel()
            scrollPersistJob = viewModelScope.launch {
                kotlinx.coroutines.delay(750L)
                if (hasPendingScrollPersist) {
                    hasPendingScrollPersist = false
                    persistNormalTabs()
                }
            }
        }
    }

    fun goHome() {
        clearSearchSuggestions()
        val tabLeavingWeb = _uiState.value.activeTabId
        BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabLeavingWeb)
        _uiState.update { state ->
            val resetTab: (BrowserTab) -> BrowserTab = { tab ->
                if (tab.id == state.activeTabId) {
                    tab.copy(title = "Home", url = "", isHome = true, navId = tab.navId + 1L)
                } else {
                    tab
                }
            }
            val updated = state.copy(
                currentUrl = "",
                searchInput = "",
                isViewingWeb = false,
                webPageTitle = "Home",
                canGoBack = false,
                canGoForward = false,
                areWebBarsVisible = true,
                skipAddressBarTransition = false,
                isPlayingWebVideo = false,
                playingMediaByTab = state.playingMediaByTab - state.activeTabId,
                tabs = if (state.isIncognitoMode) state.tabs else state.tabs.map(resetTab),
                incognitoTabs = if (state.isIncognitoMode) state.incognitoTabs.map(resetTab) else state.incognitoTabs,
                tabPreviews = state.tabPreviews - state.activeTabId,
                webpageThemeOverrides = state.webpageThemeOverrides - state.activeTabId,
                webpageNativeDarkByTab = state.webpageNativeDarkByTab - state.activeTabId
            )
            recomputeTabPolicy(updated, unfreezeTabId = state.activeTabId)
        }
        invalidateTabPreview(tabLeavingWeb)
        syncBackgroundMediaHost()
        appContextRef?.let { ctx ->
            val currentTabId = _uiState.value.activeTabId
            viewModelScope.launch(Dispatchers.IO) {
                com.example.webview.SmartCacheManager.removeTabCache(ctx, currentTabId)
                com.example.webview.WebViewTabStateStore.deleteTabState(ctx, currentTabId)
            }
        }
        persistNormalTabs()
    }

    fun goBack() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "back") }
        }
    }

    fun handleBackAtWebStart() {
        val state = _uiState.value
        val currentTabs = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        if (currentTabs.size > 1) {
            closeTab(state.activeTabId)
        } else {
            goHome()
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

    fun requestSaveOfflinePage() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "save_offline") }
        }
    }

    fun requestOpenMediaGrabber() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "media_grab") }
        }
    }

    fun requestTogglePageElementZapper() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "page_element") }
        }
    }

    fun requestScrollToTop() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "scroll_to_top") }
        }
    }

    fun requestToggleMediaPlayback() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "media_toggle_play") }
        }
    }

    fun requestMediaPrevious() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "media_previous") }
        }
    }

    fun requestMediaNext() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "media_next") }
        }
    }

    fun requestEnterPip() {
        if (_uiState.value.isViewingWeb) {
            _uiState.update { it.copy(webCommand = System.nanoTime() to "pip") }
        }
    }

    fun clearWebCommand(handledTimestamp: Long? = null) = _uiState.update {
        if (handledTimestamp == null || it.webCommand?.first == handledTimestamp) {
            it.copy(webCommand = null)
        } else {
            it
        }
    }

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
        SiteSettingsStore.recordVisitedDomain(newItem.url)
        _uiState.update { it.copy(visitedDomains = SiteSettingsStore.getVisitedDomains()) }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    fun removeSpeedDial(id: String) {
        _uiState.update { state ->
            val remaining = state.speedDials.filterNot { d -> d.id == id }
            val validIds = remaining.map { it.id }.toSet()
            state.copy(
                speedDials = remaining,
                speedDialFolders = pruneFolders(state.speedDialFolders, validIds, setOf(id))
            )
        }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
        BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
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

    private fun applySecondaryDestination(
        state: BrowserUiState,
        destination: BrowserDestination,
        settingsSubPage: SettingsMenuPage? = null,
        returnToMenuSheetOnClose: Boolean = false,
        reopenMenuSheet: Boolean = false
    ): BrowserUiState = state.copy(
        activeDestination = destination,
        showSettingsScreen = destination == BrowserDestination.SETTINGS,
        initialSettingsSubPage = if (destination == BrowserDestination.SETTINGS) settingsSubPage else null,
        returnToMenuSheetOnSettingsClose = if (destination == BrowserDestination.SETTINGS) returnToMenuSheetOnClose else false,
        showPrivacyDashboardScreen = destination == BrowserDestination.PRIVACY_DASHBOARD,
        showHistoryScreen = destination == BrowserDestination.HISTORY,
        showDownloadScreen = destination == BrowserDestination.DOWNLOADS,
        showBookmarkScreen = destination == BrowserDestination.BOOKMARKS,
        showOfflineReadingScreen = destination == BrowserDestination.OFFLINE_READING,
        showMenuSheet = when {
            destination != BrowserDestination.NONE -> false
            reopenMenuSheet -> true
            else -> state.showMenuSheet
        },
        showTabsSheet = if (destination != BrowserDestination.NONE) false else state.showTabsSheet
    )

    fun openSecondaryDestination(
        destination: BrowserDestination,
        settingsSubPage: SettingsMenuPage? = null
    ) {
        if (destination == BrowserDestination.OFFLINE_READING) {
            openOfflineReadingScreen()
            return
        }
        _uiState.update { applySecondaryDestination(it, destination, settingsSubPage) }
    }

    fun closeSecondaryDestination() = _uiState.update {
        applySecondaryDestination(it, BrowserDestination.NONE)
    }

    // Bookmark actions
    fun openBookmarkScreen() = _uiState.update {
        applySecondaryDestination(it, BrowserDestination.BOOKMARKS)
    }

    fun closeBookmarkScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.BOOKMARKS || it.showBookmarkScreen) {
            applySecondaryDestination(it, BrowserDestination.NONE)
        } else it
    }
    fun selectBookmarkFolder(folderId: String) = _uiState.update { it.copy(selectedBookmarkFolderId = folderId) }

    fun createBookmarkFolder(
        name: String,
        colorHex: Long,
        parentFolderId: String? = null,
        selectAfterCreate: Boolean = true
    ) {
        if (name.isBlank()) return
        val normalizedParent = parentFolderId?.takeIf { it.isNotBlank() && it != "folder-all" }
        val newFolder = BookmarkFolder(
            id = "folder-${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            colorHex = colorHex,
            isDefault = false,
            parentFolderId = normalizedParent
        )
        var updatedFolders: List<BookmarkFolder> = emptyList()
        _uiState.update { state ->
            updatedFolders = state.bookmarkFolders + newFolder
            state.copy(
                bookmarkFolders = updatedFolders,
                selectedBookmarkFolderId = if (selectAfterCreate) newFolder.id else state.selectedBookmarkFolderId
            )
        }
        BrowserPreferencesStore.saveBookmarkFoldersCache(updatedFolders, sync = false)
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                getOrCreateBookmarkRepository()?.saveFolder(newFolder)
            }
        }
    }

    fun renameBookmarkFolder(folderId: String, newName: String, newColorHex: Long) {
        val cleanName = newName.trim()
        if (cleanName.isBlank() || folderId == "folder-all") return
        var updatedFolders: List<BookmarkFolder> = emptyList()
        var updatedBookmarks: List<BookmarkItem> = emptyList()
        var updatedHomeFolders: List<HomeIconFolder> = emptyList()
        _uiState.update { state ->
            if (state.bookmarkFolders.none { it.id == folderId }) return@update state
            updatedFolders = state.bookmarkFolders.map { folder ->
                if (folder.id == folderId) folder.copy(name = cleanName, colorHex = newColorHex) else folder
            }
            updatedBookmarks = state.bookmarks.map { bm ->
                if (bm.folderId == folderId) bm.copy(folderName = cleanName) else bm
            }
            updatedHomeFolders = syncHomeBookmarkFoldersForFolderIds(
                existingFolders = state.homeBookmarkFolders,
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                affectedFolderIds = setOf(folderId)
            )
            state.copy(
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = updatedHomeFolders
            )
        }
        if (updatedFolders.isNotEmpty()) {
            BrowserPreferencesStore.saveBookmarkFoldersCache(updatedFolders, sync = false)
            BrowserPreferencesStore.saveBookmarksCache(updatedBookmarks, sync = false)
            BrowserPreferencesStore.saveHomeBookmarkFolders(updatedHomeFolders)
            viewModelScope.launch(Dispatchers.IO) {
                bookmarkDbMutex.withLock {
                    getOrCreateBookmarkRepository()?.renameFolder(folderId, cleanName, newColorHex)
                }
            }
        }
    }

    fun moveBookmarkFolder(folderId: String, newParentFolderId: String?) {
        if (folderId.isBlank() || folderId == "folder-all" || folderId == "folder-mobile") return
        val normalizedTarget = newParentFolderId?.takeIf { it.isNotBlank() && it != "folder-all" }
        var updatedFolders: List<BookmarkFolder> = emptyList()
        var didMove = false
        _uiState.update { state ->
            val targetExists = normalizedTarget == null || state.bookmarkFolders.any { it.id == normalizedTarget }
            if (!targetExists || normalizedTarget == folderId) return@update state
            // Guard against moving a folder inside one of its own descendants
            if (normalizedTarget != null) {
                val parentMap = state.bookmarkFolders.associate { it.id to it.parentFolderId }
                var cursor: String? = normalizedTarget
                val visited = mutableSetOf<String>()
                while (cursor != null && visited.add(cursor)) {
                    if (cursor == folderId) return@update state
                    cursor = parentMap[cursor]
                }
            }
            didMove = true
            updatedFolders = state.bookmarkFolders.map { folder ->
                if (folder.id == folderId) folder.copy(parentFolderId = normalizedTarget) else folder
            }
            state.copy(bookmarkFolders = updatedFolders)
        }
        if (didMove && updatedFolders.isNotEmpty()) {
            BrowserPreferencesStore.saveBookmarkFoldersCache(updatedFolders, sync = false)
            viewModelScope.launch(Dispatchers.IO) {
                bookmarkDbMutex.withLock {
                    getOrCreateBookmarkRepository()?.moveFolder(folderId, normalizedTarget)
                }
            }
        }
    }

    fun deleteBookmarkFolder(folderId: String) {
        deleteBookmarkFolders(setOf(folderId))
    }

    fun deleteBookmarkFolders(folderIds: Set<String>) {
        val deletableIds = folderIds.filter { it != "folder-all" && it != "folder-mobile" }.toSet()
        if (deletableIds.isEmpty()) return
        var fallbackId = "folder-mobile"
        var fallbackName = "Mobile Bookmarks"
        var updatedFolders: List<BookmarkFolder> = emptyList()
        var updatedBookmarks: List<BookmarkItem> = emptyList()
        var updatedHomeFolders: List<HomeIconFolder> = emptyList()
        _uiState.update { state ->
            val fallback = state.bookmarkFolders.firstOrNull { it.id == "folder-mobile" }
                ?: state.bookmarkFolders.firstOrNull { it.id != "folder-all" && it.id !in deletableIds }
            fallbackId = fallback?.id ?: "folder-mobile"
            fallbackName = fallback?.name ?: "Mobile Bookmarks"
            val effectiveDeleteIds = deletableIds - fallbackId
            updatedFolders = state.bookmarkFolders
                .filterNot { it.id in effectiveDeleteIds }
                .map { folder ->
                    if (folder.parentFolderId in effectiveDeleteIds) folder.copy(parentFolderId = null) else folder
                }
            updatedBookmarks = state.bookmarks.map {
                if (it.folderId in effectiveDeleteIds) it.copy(folderId = fallbackId, folderName = fallbackName) else it
            }
            updatedHomeFolders = syncHomeBookmarkFoldersForFolderIds(
                existingFolders = state.homeBookmarkFolders,
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                affectedFolderIds = effectiveDeleteIds
            )
            state.copy(
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = updatedHomeFolders,
                selectedBookmarkFolderId = if (state.selectedBookmarkFolderId in effectiveDeleteIds) "folder-all" else state.selectedBookmarkFolderId
            )
        }
        BrowserPreferencesStore.saveBookmarkFoldersCache(updatedFolders, sync = false)
        BrowserPreferencesStore.saveBookmarksCache(updatedBookmarks, sync = false)
        BrowserPreferencesStore.saveHomeBookmarkFolders(updatedHomeFolders)
        val effectiveIds = deletableIds - fallbackId
        if (effectiveIds.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                bookmarkDbMutex.withLock {
                    getOrCreateBookmarkRepository()?.deleteFolders(effectiveIds, fallbackId, fallbackName)
                }
            }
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
        var updatedBookmarks: List<BookmarkItem> = emptyList()
        var updatedHomeFolders: List<HomeIconFolder>? = null
        _uiState.update { state ->
            updatedBookmarks = state.bookmarks + newItem
            val nextHomeFolders = if (shouldMirrorBookmarkFolderOnHome(targetFolderId)) {
                syncHomeBookmarkFoldersForFolderIds(
                    existingFolders = state.homeBookmarkFolders,
                    bookmarkFolders = state.bookmarkFolders,
                    bookmarks = updatedBookmarks,
                    affectedFolderIds = setOf(targetFolderId)
                ).also { updatedHomeFolders = it }
            } else {
                state.homeBookmarkFolders
            }
            state.copy(
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = nextHomeFolders,
                showAddBookmarkDialog = false
            )
        }
        pendingBookmarkRemoves.remove(newItem.id)
        pendingBookmarkAdds[newItem.id] = newItem
        SiteSettingsStore.recordVisitedDomain(newItem.url)
        _uiState.update { it.copy(visitedDomains = SiteSettingsStore.getVisitedDomains()) }
        BrowserPreferencesStore.saveBookmarksCache(updatedBookmarks, sync = false)
        updatedHomeFolders?.let { BrowserPreferencesStore.saveHomeBookmarkFolders(it) }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                runCatching {
                    getOrCreateBookmarkRepository()?.saveBookmark(newItem)
                }.onFailure {
                    pendingBookmarkAdds.remove(newItem.id)
                }
            }
        }
    }

    fun addCurrentPageToBookmarks(title: String, url: String): Boolean {
        val normalized = normalizeUrl(url)
        if (normalized.isBlank()) return false
        if (_uiState.value.bookmarks.any { it.url.equals(normalized, ignoreCase = true) }) return false
        addBookmark(title.trim().ifBlank { normalized }, normalized)
        return true
    }

    fun removeBookmark(id: String) {
        pendingBookmarkAdds.remove(id)
        pendingBookmarkRemoves.add(id)
        _uiState.update { state ->
            val remaining = state.bookmarks.filterNot { b -> b.id == id }
            val validHomeIds = remaining.filter { it.showOnHomeScreen }.map { it.id }.toSet()
            state.copy(
                bookmarks = remaining,
                homeBookmarkFolders = pruneFolders(state.homeBookmarkFolders, validHomeIds, setOf(id)),
                homeBookmarkOrder = state.homeBookmarkOrder.filterNot { it == id }
            )
        }
        BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
        BrowserPreferencesStore.saveHomeBookmarkOrder(_uiState.value.homeBookmarkOrder)
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                getOrCreateBookmarkRepository()?.deleteBookmarkById(id)
            }
        }
    }

    fun deleteBookmarks(ids: Set<String>?) {
        val currentFolderId = _uiState.value.selectedBookmarkFolderId
        if (ids == null && currentFolderId == "folder-all") {
            pendingBookmarkClearAll = true
            pendingBookmarkAdds.clear()
            pendingBookmarkRemoves.clear()
        } else {
            val targetIds = ids ?: _uiState.value.bookmarks
                .filter { it.folderId == currentFolderId }
                .map { it.id }
                .toSet()
            pendingBookmarkAdds.keys.removeAll(targetIds)
            pendingBookmarkRemoves.addAll(targetIds)
        }
        _uiState.update { state ->
            val remaining = if (ids == null) {
                if (state.selectedBookmarkFolderId == "folder-all") emptyList()
                else state.bookmarks.filterNot { it.folderId == state.selectedBookmarkFolderId }
            } else {
                state.bookmarks.filterNot { it.id in ids }
            }
            val validHomeIds = remaining.filter { it.showOnHomeScreen }.map { it.id }.toSet()
            state.copy(
                bookmarks = remaining,
                homeBookmarkFolders = pruneFolders(state.homeBookmarkFolders, validHomeIds, ids.orEmpty()),
                homeBookmarkOrder = state.homeBookmarkOrder.filter { it in validHomeIds }
            )
        }
        BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
        BrowserPreferencesStore.saveHomeBookmarkOrder(_uiState.value.homeBookmarkOrder)
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                val repo = getOrCreateBookmarkRepository()
                if (ids == null) {
                    if (currentFolderId == "folder-all") repo?.clearAllBookmarks()
                    else repo?.deleteBookmarksByFolder(currentFolderId)
                } else {
                    repo?.deleteBookmarksByIds(ids)
                }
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

    fun addCurrentPageToSpeedDial(title: String, url: String): Boolean {
        val normalized = normalizeUrl(url)
        if (normalized.isBlank()) return false
        if (_uiState.value.speedDials.any { it.url.equals(normalized, ignoreCase = true) }) return false
        addSpeedDial(title.trim().ifBlank { normalized }, normalized)
        return true
    }

    fun moveBookmarkToFolder(bookmarkId: String, newFolderId: String, newFolderName: String) {
        var updatedBookmarks: List<BookmarkItem> = emptyList()
        var updatedHomeFolders: List<HomeIconFolder> = emptyList()
        _uiState.update { state ->
            val prevFolderId = state.bookmarks.firstOrNull { it.id == bookmarkId }?.folderId
            updatedBookmarks = state.bookmarks.map {
                if (it.id == bookmarkId) it.copy(folderId = newFolderId, folderName = newFolderName) else it
            }
            val affected = setOfNotNull(prevFolderId, newFolderId)
            updatedHomeFolders = syncHomeBookmarkFoldersForFolderIds(
                existingFolders = state.homeBookmarkFolders,
                bookmarkFolders = state.bookmarkFolders,
                bookmarks = updatedBookmarks,
                affectedFolderIds = affected
            )
            state.copy(
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = updatedHomeFolders
            )
        }
        BrowserPreferencesStore.saveBookmarksCache(updatedBookmarks, sync = false)
        BrowserPreferencesStore.saveHomeBookmarkFolders(updatedHomeFolders)
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                getOrCreateBookmarkRepository()?.moveBookmarkToFolder(bookmarkId, newFolderId, newFolderName)
            }
        }
    }

    fun copyHomeBookmarkFolderToSpeedDial(folderId: String): Int {
        var addedCount = 0
        var updatedDials: List<SpeedDialItem> = emptyList()
        var updatedFolders: List<HomeIconFolder> = emptyList()
        _uiState.update { state ->
            val sourceFolder = state.homeBookmarkFolders.firstOrNull { it.id == folderId } ?: return@update state
            val bookmarkMap = state.bookmarks.associateBy { it.id }
            val sourceItems = sourceFolder.itemIds.mapNotNull { bookmarkMap[it] }
            if (sourceItems.isEmpty()) return@update state

            val nextDials = state.speedDials.toMutableList()
            val dialIdByUrl = nextDials.associateBy({ normalizeUrl(it.url).lowercase() }, { it.id }).toMutableMap()
            val targetItemIds = mutableListOf<String>()
            val existingTargetFolder = state.speedDialFolders.firstOrNull {
                it.name.equals(sourceFolder.name, ignoreCase = true)
            }
            val existingTargetIds = existingTargetFolder?.itemIds?.toSet().orEmpty()

            sourceItems.forEach { bm ->
                val normUrl = normalizeUrl(bm.url).lowercase()
                val existingId = dialIdByUrl[normUrl]
                if (existingId != null) {
                    if (existingId !in targetItemIds) targetItemIds.add(existingId)
                    if (existingId !in existingTargetIds) addedCount++
                } else {
                    val created = SpeedDialItem(
                        id = UUID.randomUUID().toString(),
                        title = bm.title,
                        url = bm.url,
                        initial = bm.initial.ifBlank { bm.title.take(2).uppercase() },
                        colorHex = bm.colorHex,
                        customIconUrl = bm.customIconUrl
                    )
                    nextDials.add(created)
                    dialIdByUrl[normUrl] = created.id
                    targetItemIds.add(created.id)
                    addedCount++
                }
            }

            val nextFolders = if (existingTargetFolder != null) {
                val mergedIds = (existingTargetFolder.itemIds + targetItemIds).distinct()
                state.speedDialFolders.map { folder ->
                    if (folder.id == existingTargetFolder.id) {
                        folder.copy(itemIds = mergedIds)
                    } else {
                        val remaining = folder.itemIds.filterNot { it in targetItemIds }
                        folder.takeIf { remaining.size >= it.minDisplayItemCount() }?.copy(itemIds = remaining)
                    }
                }.filterNotNull()
            } else {
                val stripped = state.speedDialFolders.mapNotNull { folder ->
                    val remaining = folder.itemIds.filterNot { it in targetItemIds }
                    if (remaining.size >= folder.minDisplayItemCount()) folder.copy(itemIds = remaining) else null
                }
                stripped + HomeIconFolder(
                    id = "$COPIED_SPEED_DIAL_FOLDER_PREFIX${UUID.randomUUID().toString().take(8)}",
                    name = sourceFolder.name,
                    itemIds = targetItemIds.distinct(),
                    section = HomeFolderSection.SPEED_DIAL
                )
            }
            updatedDials = nextDials
            updatedFolders = nextFolders
            state.copy(speedDials = updatedDials, speedDialFolders = updatedFolders)
        }
        if (updatedDials.isNotEmpty() || updatedFolders.isNotEmpty()) {
            BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
            BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
        }
        return addedCount
    }

    fun copyHomeSpeedDialFolderToBookmarks(folderId: String): Int {
        var addedCount = 0
        var createdFolder: BookmarkFolder? = null
        val createdBookmarks = mutableListOf<BookmarkItem>()
        var updatedFolders: List<BookmarkFolder> = emptyList()
        var updatedBookmarks: List<BookmarkItem> = emptyList()
        var updatedHomeFolders: List<HomeIconFolder> = emptyList()
        _uiState.update { state ->
            val sourceFolder = state.speedDialFolders.firstOrNull { it.id == folderId } ?: return@update state
            val dialMap = state.speedDials.associateBy { it.id }
            val sourceItems = sourceFolder.itemIds.mapNotNull { dialMap[it] }
            if (sourceItems.isEmpty()) return@update state

            val existingBmFolder = state.bookmarkFolders.firstOrNull {
                shouldMirrorBookmarkFolderOnHome(it.id) && it.name.equals(sourceFolder.name, ignoreCase = true)
            }
            val targetFolder = existingBmFolder ?: BookmarkFolder(
                id = "folder-${UUID.randomUUID().toString().take(8)}",
                name = sourceFolder.name.trim().ifBlank { "Folder" },
                colorHex = 0xFF6366F1L
            ).also { createdFolder = it }

            val nextBmFolders = if (existingBmFolder != null) state.bookmarkFolders else state.bookmarkFolders + targetFolder
            val existingInTargetByUrl = state.bookmarks
                .filter { it.folderId == targetFolder.id }
                .associateBy { normalizeUrl(it.url).lowercase() }
            val nextBookmarks = state.bookmarks.toMutableList()
            sourceItems.forEach { dial ->
                val normUrl = normalizeUrl(dial.url).lowercase()
                if (normUrl !in existingInTargetByUrl) {
                    val created = BookmarkItem(
                        id = UUID.randomUUID().toString(),
                        title = dial.title,
                        url = dial.url,
                        initial = dial.initial.ifBlank { dial.title.take(2).uppercase() },
                        colorHex = dial.colorHex,
                        folderId = targetFolder.id,
                        folderName = targetFolder.name,
                        showOnHomeScreen = true,
                        customIconUrl = dial.customIconUrl
                    )
                    nextBookmarks.add(created)
                    createdBookmarks.add(created)
                    addedCount++
                }
            }

            updatedFolders = nextBmFolders
            updatedBookmarks = nextBookmarks
            updatedHomeFolders = syncHomeBookmarkFoldersForFolderIds(
                existingFolders = state.homeBookmarkFolders,
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                affectedFolderIds = setOf(targetFolder.id)
            )
            state.copy(
                bookmarkFolders = updatedFolders,
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = updatedHomeFolders
            )
        }
        if (updatedFolders.isNotEmpty()) {
            BrowserPreferencesStore.saveBookmarkFoldersCache(updatedFolders, sync = false)
            BrowserPreferencesStore.saveBookmarksCache(updatedBookmarks, sync = false)
            BrowserPreferencesStore.saveHomeBookmarkFolders(updatedHomeFolders)
            val folderToSave = createdFolder
            val itemsToSave = createdBookmarks.toList()
            if (folderToSave != null || itemsToSave.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    bookmarkDbMutex.withLock {
                        val repo = getOrCreateBookmarkRepository()
                        folderToSave?.let { repo?.saveFolder(it) }
                        if (itemsToSave.isNotEmpty()) repo?.saveBookmarks(itemsToSave)
                    }
                }
            }
        }
        return addedCount
    }

    fun exportBookmarksAsJson(): String {
        val esc: (String) -> String = {
            it.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t")
        }
        return _uiState.value.bookmarks.joinToString(",\n", "[\n", "\n]") { bm ->
            "  {\n    \"title\": \"${esc(bm.title)}\",\n    \"url\": \"${esc(bm.url)}\",\n    \"folder\": \"${esc(bm.folderName)}\",\n    \"folderId\": \"${esc(bm.folderId)}\",\n    \"colorHex\": ${bm.colorHex}\n  }"
        }
    }

    private fun escapeHtmlText(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun unescapeHtmlText(value: String): String = value
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&#x27;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

    fun exportBookmarksAsHtml(): String = buildString {
        append("<!DOCTYPE NETSCAPE-Bookmark-file-1>\n")
        append("<!-- This is an automatically generated file by Browson. -->\n")
        append("<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n")
        append("<TITLE>Browson Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n<DL><p>\n")
        _uiState.value.bookmarks.groupBy { it.folderName }.forEach { (folder, items) ->
            append("    <DT><H3>").append(escapeHtmlText(folder)).append("</H3>\n    <DL><p>\n")
            items.forEach {
                append("        <DT><A HREF=\"")
                    .append(escapeHtmlText(it.url))
                    .append("\">")
                    .append(escapeHtmlText(it.title))
                    .append("</A>\n")
            }
            append("    </DL><p>\n")
        }
        append("</DL><p>\n")
    }

    fun importBookmarks(content: String, targetFolderId: String, targetFolderName: String): Int {
        if (content.isBlank()) return 0
        val colors = listOf(0xFF10B981, 0xFFE53935, 0xFF6366F1, 0xFF06B6D4, 0xFFF97316, 0xFF14B8A6, 0xFF8B5CF6)
        val newBookmarks = mutableListOf<BookmarkItem>()
        val createdFolders = mutableListOf<BookmarkFolder>()
        val knownFolders = _uiState.value.bookmarkFolders
            .filter { it.id != "folder-all" }
            .toMutableList()
        val trimmed = content.trim()

        fun resolveOrCreateFolder(rawName: String?): Pair<String, String> {
            val clean = rawName?.trim()?.takeIf { it.isNotBlank() } ?: return targetFolderId to targetFolderName
            val existing = knownFolders.firstOrNull { it.name.equals(clean, ignoreCase = true) }
            if (existing != null) return existing.id to existing.name
            val created = BookmarkFolder(
                id = "folder-${UUID.randomUUID().toString().take(8)}",
                name = clean,
                colorHex = colors[(knownFolders.size + createdFolders.size) % colors.size]
            )
            knownFolders.add(created)
            createdFolders.add(created)
            return created.id to created.name
        }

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
                val rawFolderName = field("folder", block)
                val rawFolderId = field("folderId", block)
                val (resolvedId, resolvedName) = when {
                    rawFolderId.isNotBlank() && knownFolders.any { it.id == rawFolderId } -> {
                        val match = knownFolders.first { it.id == rawFolderId }
                        match.id to match.name
                    }
                    rawFolderName.isNotBlank() -> resolveOrCreateFolder(rawFolderName)
                    else -> targetFolderId to targetFolderName
                }
                addItem(
                    title = field("title", block).ifEmpty { "Bookmark" },
                    url = field("url", block),
                    folderId = resolvedId,
                    folderName = resolvedName
                )
            }
        }
        if (newBookmarks.isEmpty() && trimmed.contains("<a", ignoreCase = true)) {
            var activeFolderId = targetFolderId
            var activeFolderName = targetFolderName
            val tokenRegex = Regex(
                """<h3[^>]*>(.*?)</h3>|<a\s+(?:[^>]*?\s+)?href=["']([^"']*)["'][^>]*>(.*?)</a>""",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
            )
            tokenRegex.findAll(trimmed).forEach { m ->
                val folderGroup = m.groups[1]?.value
                if (folderGroup != null) {
                    val parsedFolderName = unescapeHtmlText(folderGroup.replace(Regex("<.*?>"), "").trim())
                    if (parsedFolderName.isNotBlank() && !parsedFolderName.equals("Bookmarks", ignoreCase = true)) {
                        val (resolvedId, resolvedName) = resolveOrCreateFolder(parsedFolderName)
                        activeFolderId = resolvedId
                        activeFolderName = resolvedName
                    }
                } else {
                    val rawHref = unescapeHtmlText(m.groups[2]?.value?.trim().orEmpty())
                    val rawTitle = unescapeHtmlText(m.groups[3]?.value?.replace(Regex("<.*?>"), "")?.trim().orEmpty())
                    addItem(rawTitle, rawHref, activeFolderId, activeFolderName)
                }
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
            val touchedFolderIds = newBookmarks.map { it.folderId }.filter { shouldMirrorBookmarkFolderOnHome(it) }.toSet()
            var updatedHomeFolders: List<HomeIconFolder>? = null
            _uiState.update { state ->
                val nextFolders = if (createdFolders.isNotEmpty()) state.bookmarkFolders + createdFolders else state.bookmarkFolders
                val nextBookmarks = state.bookmarks + newBookmarks
                val nextHomeFolders = if (touchedFolderIds.isNotEmpty()) {
                    syncHomeBookmarkFoldersForFolderIds(
                        existingFolders = state.homeBookmarkFolders,
                        bookmarkFolders = nextFolders,
                        bookmarks = nextBookmarks,
                        affectedFolderIds = touchedFolderIds
                    ).also { updatedHomeFolders = it }
                } else {
                    state.homeBookmarkFolders
                }
                state.copy(
                    bookmarkFolders = nextFolders,
                    bookmarks = nextBookmarks,
                    homeBookmarkFolders = nextHomeFolders
                )
            }
            newBookmarks.forEach { SiteSettingsStore.recordVisitedDomain(it.url) }
            _uiState.update { it.copy(visitedDomains = SiteSettingsStore.getVisitedDomains()) }
            updatedHomeFolders?.let { BrowserPreferencesStore.saveHomeBookmarkFolders(it) }
            viewModelScope.launch(Dispatchers.IO) {
                bookmarkDbMutex.withLock {
                    val repo = getOrCreateBookmarkRepository()
                    if (repo != null) {
                        createdFolders.forEach { repo.saveFolder(it) }
                        repo.saveBookmarks(newBookmarks)
                    }
                }
            }
        }
        return newBookmarks.size
    }

    fun removeBookmarkFromHomeScreen(id: String) {
        _uiState.update { state ->
            val updated = state.bookmarks.map { if (it.id == id) it.copy(showOnHomeScreen = false) else it }
            val validHomeIds = updated.filter { it.showOnHomeScreen }.map { it.id }.toSet()
            state.copy(
                bookmarks = updated,
                homeBookmarkFolders = pruneFolders(state.homeBookmarkFolders, validHomeIds, setOf(id)),
                homeBookmarkOrder = state.homeBookmarkOrder.filterNot { it == id }
            )
        }
        BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
        BrowserPreferencesStore.saveHomeBookmarkOrder(_uiState.value.homeBookmarkOrder)
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                getOrCreateBookmarkRepository()?.setShowOnHomeScreen(id, false)
            }
        }
    }

    // Home Speed Dial, Bookmark & Recent Folder / Order Management
    fun reorderSpeedDialEntry(sourceKey: String, targetKey: String, placeAfter: Boolean) {
        if (sourceKey == targetKey) return
        _uiState.update { state ->
            val reordered = reorderHomeGridItems(
                items = state.speedDials,
                folders = state.speedDialFolders,
                sourceKey = sourceKey,
                targetKey = targetKey,
                placeAfter = placeAfter,
                keySelector = { it.id }
            )
            if (reordered == state.speedDials) state else state.copy(speedDials = reordered)
        }
        BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
    }

    fun reorderHomeBookmarkEntry(sourceKey: String, targetKey: String, placeAfter: Boolean) {
        if (sourceKey == targetKey) return
        _uiState.update { state ->
            val homeBookmarks = state.bookmarks.filter { it.showOnHomeScreen }
            val orderedBookmarks = applyCustomItemOrder(
                items = homeBookmarks,
                customOrderKeys = state.homeBookmarkOrder,
                keySelector = { it.id }
            )
            val reordered = reorderHomeGridItems(
                items = orderedBookmarks,
                folders = state.homeBookmarkFolders,
                sourceKey = sourceKey,
                targetKey = targetKey,
                placeAfter = placeAfter,
                keySelector = { it.id }
            )
            val nextOrder = reordered.map { it.id }
            if (nextOrder == state.homeBookmarkOrder) state else state.copy(homeBookmarkOrder = nextOrder)
        }
        BrowserPreferencesStore.saveHomeBookmarkOrder(_uiState.value.homeBookmarkOrder)
    }

    fun reorderHomeRecentEntry(sourceKey: String, targetKey: String, placeAfter: Boolean) {
        if (sourceKey == targetKey) return
        _uiState.update { state ->
            val uniqueRecent = buildUniqueRecentSiteItems(state.historyItems)
            val orderedRecent = applyCustomItemOrder(
                items = uniqueRecent,
                customOrderKeys = state.homeRecentOrder,
                keySelector = { it.url }
            )
            val reordered = reorderHomeGridItems(
                items = orderedRecent,
                folders = state.homeRecentFolders,
                sourceKey = sourceKey,
                targetKey = targetKey,
                placeAfter = placeAfter,
                keySelector = { it.url }
            )
            val nextOrder = reordered.map { it.url }
            if (nextOrder == state.homeRecentOrder) state else state.copy(homeRecentOrder = nextOrder)
        }
        BrowserPreferencesStore.saveHomeRecentOrder(_uiState.value.homeRecentOrder)
    }

    fun mergeSpeedDialsIntoFolder(sourceId: String, targetId: String): String? {
        var resultFolderId: String? = null
        _uiState.update { state ->
            val validIds = state.speedDials.map { it.id }.toSet()
            val (updatedFolders, createdOrUpdatedId) = mergeIntoHomeFolders(
                existingFolders = state.speedDialFolders,
                validItemIds = validIds,
                sourceId = sourceId,
                targetId = targetId,
                section = HomeFolderSection.SPEED_DIAL
            )
            resultFolderId = createdOrUpdatedId
            if (createdOrUpdatedId == null) state else state.copy(speedDialFolders = updatedFolders)
        }
        if (resultFolderId != null) {
            BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
        }
        return resultFolderId
    }

    fun mergeHomeBookmarksIntoFolder(sourceId: String, targetId: String): String? {
        var resultFolderId: String? = null
        _uiState.update { state ->
            val validIds = state.bookmarks.filter { it.showOnHomeScreen }.map { it.id }.toSet()
            val (updatedFolders, createdOrUpdatedId) = mergeIntoHomeFolders(
                existingFolders = state.homeBookmarkFolders,
                validItemIds = validIds,
                sourceId = sourceId,
                targetId = targetId,
                section = HomeFolderSection.BOOKMARK
            )
            resultFolderId = createdOrUpdatedId
            if (createdOrUpdatedId == null) state else state.copy(homeBookmarkFolders = updatedFolders)
        }
        if (resultFolderId != null) {
            BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
        }
        return resultFolderId
    }

    fun mergeHomeRecentIntoFolder(sourceUrl: String, targetUrl: String): String? {
        var resultFolderId: String? = null
        _uiState.update { state ->
            val validUrls = buildUniqueRecentSiteItems(state.historyItems).map { it.url }.toSet()
            val (updatedFolders, createdOrUpdatedId) = mergeIntoHomeFolders(
                existingFolders = state.homeRecentFolders,
                validItemIds = validUrls,
                sourceId = sourceUrl,
                targetId = targetUrl,
                section = HomeFolderSection.RECENT
            )
            resultFolderId = createdOrUpdatedId
            if (createdOrUpdatedId == null) state else state.copy(homeRecentFolders = updatedFolders)
        }
        if (resultFolderId != null) {
            BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
        }
        return resultFolderId
    }

    fun renameHomeFolder(folderId: String, section: HomeFolderSection, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { state ->
            when (section) {
                HomeFolderSection.SPEED_DIAL -> state.copy(
                    speedDialFolders = state.speedDialFolders.map {
                        if (it.id == folderId) it.copy(name = trimmed) else it
                    }
                )
                HomeFolderSection.BOOKMARK -> state.copy(
                    homeBookmarkFolders = state.homeBookmarkFolders.map {
                        if (it.id == folderId) it.copy(name = trimmed) else it
                    }
                )
                HomeFolderSection.RECENT -> state.copy(
                    homeRecentFolders = state.homeRecentFolders.map {
                        if (it.id == folderId) it.copy(name = trimmed) else it
                    }
                )
            }
        }
        when (section) {
            HomeFolderSection.SPEED_DIAL -> BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
            HomeFolderSection.BOOKMARK -> BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
            HomeFolderSection.RECENT -> BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
        }
    }

    fun removeItemFromHomeFolder(folderId: String, itemId: String, section: HomeFolderSection) {
        _uiState.update { state ->
            val update: (List<HomeIconFolder>) -> List<HomeIconFolder> = { list ->
                list.mapNotNull { folder ->
                    if (folder.id != folderId) {
                        folder
                    } else {
                        val remaining = folder.itemIds.filterNot { it == itemId }
                        if (remaining.size >= folder.minDisplayItemCount()) folder.copy(itemIds = remaining) else null
                    }
                }
            }
            when (section) {
                HomeFolderSection.SPEED_DIAL -> state.copy(speedDialFolders = update(state.speedDialFolders))
                HomeFolderSection.BOOKMARK -> state.copy(homeBookmarkFolders = update(state.homeBookmarkFolders))
                HomeFolderSection.RECENT -> state.copy(homeRecentFolders = update(state.homeRecentFolders))
            }
        }
        when (section) {
            HomeFolderSection.SPEED_DIAL -> BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
            HomeFolderSection.BOOKMARK -> BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
            HomeFolderSection.RECENT -> BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
        }
    }

    fun ungroupHomeFolder(folderId: String, section: HomeFolderSection) {
        _uiState.update { state ->
            when (section) {
                HomeFolderSection.SPEED_DIAL -> state.copy(
                    speedDialFolders = state.speedDialFolders.filterNot { it.id == folderId }
                )
                HomeFolderSection.BOOKMARK -> state.copy(
                    homeBookmarkFolders = state.homeBookmarkFolders.filterNot { it.id == folderId }
                )
                HomeFolderSection.RECENT -> state.copy(
                    homeRecentFolders = state.homeRecentFolders.filterNot { it.id == folderId }
                )
            }
        }
        when (section) {
            HomeFolderSection.SPEED_DIAL -> BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
            HomeFolderSection.BOOKMARK -> BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
            HomeFolderSection.RECENT -> BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
        }
    }

    fun removeHomeFolderWithItems(folderId: String, section: HomeFolderSection) {
        var removedBookmarkIds: Set<String> = emptySet()
        _uiState.update { state ->
            when (section) {
                HomeFolderSection.SPEED_DIAL -> {
                    val targetFolder = state.speedDialFolders.firstOrNull { it.id == folderId } ?: return@update state
                    val removedIds = targetFolder.itemIds.toSet()
                    val remainingDials = state.speedDials.filterNot { it.id in removedIds }
                    val validIds = remainingDials.map { it.id }.toSet()
                    state.copy(
                        speedDials = remainingDials,
                        speedDialFolders = pruneFolders(
                            folders = state.speedDialFolders.filterNot { it.id == folderId },
                            validIds = validIds,
                            removedIds = removedIds
                        )
                    )
                }
                HomeFolderSection.BOOKMARK -> {
                    val targetFolder = state.homeBookmarkFolders.firstOrNull { it.id == folderId } ?: return@update state
                    val removedIds = targetFolder.itemIds.toSet()
                    removedBookmarkIds = removedIds
                    val remainingBookmarks = state.bookmarks.filterNot { it.id in removedIds }
                    val validHomeIds = remainingBookmarks.filter { it.showOnHomeScreen }.map { it.id }.toSet()
                    state.copy(
                        bookmarks = remainingBookmarks,
                        homeBookmarkFolders = pruneFolders(
                            folders = state.homeBookmarkFolders.filterNot { it.id == folderId },
                            validIds = validHomeIds,
                            removedIds = removedIds
                        ),
                        homeBookmarkOrder = state.homeBookmarkOrder.filterNot { it in removedIds }
                    )
                }
                HomeFolderSection.RECENT -> {
                    val targetFolder = state.homeRecentFolders.firstOrNull { it.id == folderId } ?: return@update state
                    val removedUrls = targetFolder.itemIds.toSet()
                    state.copy(
                        homeRecentFolders = state.homeRecentFolders.filterNot { it.id == folderId },
                        homeRecentOrder = state.homeRecentOrder.filterNot { it in removedUrls }
                    )
                }
            }
        }
        when (section) {
            HomeFolderSection.SPEED_DIAL -> {
                BrowserPreferencesStore.saveSpeedDials(_uiState.value.speedDials)
                BrowserPreferencesStore.saveSpeedDialFolders(_uiState.value.speedDialFolders)
            }
            HomeFolderSection.BOOKMARK -> {
                BrowserPreferencesStore.saveBookmarksCache(_uiState.value.bookmarks, sync = false)
                BrowserPreferencesStore.saveHomeBookmarkFolders(_uiState.value.homeBookmarkFolders)
                BrowserPreferencesStore.saveHomeBookmarkOrder(_uiState.value.homeBookmarkOrder)
                if (removedBookmarkIds.isNotEmpty()) {
                    viewModelScope.launch(Dispatchers.IO) {
                        bookmarkDbMutex.withLock {
                            getOrCreateBookmarkRepository()?.deleteBookmarksByIds(removedBookmarkIds)
                        }
                    }
                }
            }
            HomeFolderSection.RECENT -> {
                BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
                BrowserPreferencesStore.saveHomeRecentOrder(_uiState.value.homeRecentOrder)
            }
        }
    }

    private fun pruneFolders(
        folders: List<HomeIconFolder>,
        validIds: Set<String>,
        removedIds: Set<String>
    ): List<HomeIconFolder> = folders.mapNotNull { folder ->
        val filtered = folder.itemIds.filter { it in validIds && it !in removedIds }.distinct()
        if (filtered.size >= folder.minDisplayItemCount()) folder.copy(itemIds = filtered) else null
    }

    private fun syncHomeBookmarkFoldersForFolderIds(
        existingFolders: List<HomeIconFolder>,
        bookmarkFolders: List<BookmarkFolder>,
        bookmarks: List<BookmarkItem>,
        affectedFolderIds: Set<String>
    ): List<HomeIconFolder> {
        if (affectedFolderIds.isEmpty()) return existingFolders
        val folderNameMap = bookmarkFolders.associateBy({ it.id }, { it.name })
        val homeBookmarks = bookmarks.filter { it.showOnHomeScreen }
        val validHomeIds = homeBookmarks.map { it.id }.toSet()
        val homeByFolder = homeBookmarks.groupBy { it.folderId }

        val mirrorIdsToSync = affectedFolderIds
            .filter { shouldMirrorBookmarkFolderOnHome(it) }
            .associateWith { "$MIRRORED_BOOKMARK_FOLDER_PREFIX$it" }
        val removedSyncIds = affectedFolderIds
            .filter { folderId -> folderId !in folderNameMap || !shouldMirrorBookmarkFolderOnHome(folderId) }
            .map { "$MIRRORED_BOOKMARK_FOLDER_PREFIX$it" }
            .toSet()

        val idsClaimedBySyncedFolders = mirrorIdsToSync.keys.flatMap { fid ->
            homeByFolder[fid].orEmpty().map { it.id }
        }.toSet()

        val updated = existingFolders.mapNotNull { folder ->
            when {
                folder.id in removedSyncIds -> null
                folder.id in mirrorIdsToSync.values -> {
                    val realFolderId = folder.id.removePrefix(MIRRORED_BOOKMARK_FOLDER_PREFIX)
                    val targetBookmarks = homeByFolder[realFolderId].orEmpty()
                    if (targetBookmarks.isEmpty()) {
                        null
                    } else {
                        val keptOrder = folder.itemIds.filter { id -> targetBookmarks.any { it.id == id } }
                        val newIds = targetBookmarks.map { it.id }.filterNot { it in keptOrder }
                        folder.copy(
                            name = folderNameMap[realFolderId] ?: folder.name,
                            itemIds = (keptOrder + newIds).distinct()
                        )
                    }
                }
                else -> {
                    val remaining = folder.itemIds.filter { it in validHomeIds && it !in idsClaimedBySyncedFolders }.distinct()
                    if (remaining.size >= folder.minDisplayItemCount()) folder.copy(itemIds = remaining) else null
                }
            }
        }.toMutableList()

        val existingIds = updated.map { it.id }.toMutableSet()
        mirrorIdsToSync.forEach { (realFolderId, syncId) ->
            if (syncId in existingIds) return@forEach
            val targetBookmarks = homeByFolder[realFolderId].orEmpty()
            if (targetBookmarks.isNotEmpty()) {
                val resolvedName = folderNameMap[realFolderId]
                    ?: targetBookmarks.first().folderName.ifBlank { "Folder" }
                updated.add(
                    HomeIconFolder(
                        id = syncId,
                        name = resolvedName,
                        itemIds = targetBookmarks.map { it.id }.distinct(),
                        section = HomeFolderSection.BOOKMARK
                    )
                )
                existingIds.add(syncId)
            }
        }
        return updated
    }

    private fun mergeIntoHomeFolders(
        existingFolders: List<HomeIconFolder>,
        validItemIds: Set<String>,
        sourceId: String,
        targetId: String,
        section: HomeFolderSection
    ): Pair<List<HomeIconFolder>, String?> {
        if (sourceId.isBlank() || targetId.isBlank() || sourceId == targetId) return existingFolders to null

        val sourceOwningFolder = existingFolders.firstOrNull { it.id == sourceId }
        val sourceItemIds: List<String> = if (sourceOwningFolder != null) {
            sourceOwningFolder.itemIds.filter { it in validItemIds }
        } else if (sourceId in validItemIds) {
            listOf(sourceId)
        } else {
            emptyList()
        }
        if (sourceItemIds.isEmpty()) return existingFolders to null
        val sourceItemSet = sourceItemIds.toSet()

        val targetIsFolder = existingFolders.any { it.id == targetId }
        val targetOwningFolder = existingFolders.firstOrNull { targetId in it.itemIds }
        if (!targetIsFolder && targetId !in validItemIds) return existingFolders to null
        if (targetOwningFolder != null && sourceItemSet.any { it in targetOwningFolder.itemIds }) return existingFolders to null

        // Remove source items / source folder from any prior folder before adding to destination
        val stripped = existingFolders.mapNotNull { folder ->
            if (sourceOwningFolder != null && folder.id == sourceOwningFolder.id && targetIsFolder && folder.id != targetId) {
                null
            } else {
                val remaining = folder.itemIds.filterNot { it in sourceItemSet }
                if (remaining.size >= folder.minDisplayItemCount() || folder.id == targetId || folder.id == targetOwningFolder?.id) {
                    folder.copy(itemIds = remaining)
                } else {
                    null
                }
            }
        }

        val destFolderId = when {
            targetIsFolder -> targetId
            targetOwningFolder != null -> targetOwningFolder.id
            else -> null
        }

        if (destFolderId != null) {
            val updated = stripped.mapNotNull { folder ->
                val nextIds = if (folder.id == destFolderId) {
                    (folder.itemIds + sourceItemIds).filter { it in validItemIds }.distinct()
                } else {
                    folder.itemIds.filter { it in validItemIds }.distinct()
                }
                if (nextIds.size >= folder.minDisplayItemCount()) folder.copy(itemIds = nextIds) else null
            }
            return if (updated.any { it.id == destFolderId && sourceItemIds.all { id -> id in it.itemIds } }) {
                updated to destFolderId
            } else {
                existingFolders to null
            }
        }

        // If a folder was dropped onto a single ungrouped item, add the item into that folder
        if (sourceOwningFolder != null) {
            val nextIds = (sourceItemIds + targetId).filter { it in validItemIds }.distinct()
            if (nextIds.size < 2) return existingFolders to null
            val updatedFolder = sourceOwningFolder.copy(itemIds = nextIds)
            val cleaned = stripped.filter { it.id != sourceOwningFolder.id && it.itemIds.size >= it.minDisplayItemCount() } + updatedFolder
            return cleaned to updatedFolder.id
        }

        // Creating a brand-new folder from two single icons
        val prefix = when (section) {
            HomeFolderSection.SPEED_DIAL -> "sd-folder"
            HomeFolderSection.BOOKMARK -> "bm-folder"
            HomeFolderSection.RECENT -> "rc-folder"
        }
        val baseName = "Folder"
        val existingNames = stripped.map { it.name }.toSet()
        val folderName = if (baseName !in existingNames) {
            baseName
        } else {
            var n = 2
            while ("$baseName $n" in existingNames) n++
            "$baseName $n"
        }
        val newFolder = HomeIconFolder(
            id = "$prefix-${UUID.randomUUID().toString().take(8)}",
            name = folderName,
            itemIds = listOf(targetId, sourceId),
            section = section
        )
        val cleaned = stripped.filter { it.itemIds.size >= it.minDisplayItemCount() } + newFolder
        return cleaned to newFolder.id
    }

    fun openEditBookmarkDialog(item: BookmarkItem) = _uiState.update { it.copy(editingBookmarkItem = item) }
    fun closeEditBookmarkDialog() = _uiState.update { it.copy(editingBookmarkItem = null) }

    fun updateBookmark(id: String, newTitle: String, newUrl: String, folderId: String? = null, folderName: String? = null) {
        if (newTitle.isBlank() || newUrl.isBlank()) return
        val formattedUrl = normalizeUrl(newUrl)
        val initial = newTitle.trim().take(2).uppercase()
        var resolvedFolderId = folderId ?: "folder-mobile"
        var resolvedFolderName = folderName ?: "Mobile Bookmarks"
        var updatedHomeFolders: List<HomeIconFolder>? = null
        _uiState.update { state ->
            val prevFolderId = state.bookmarks.firstOrNull { it.id == id }?.folderId
            val updatedBookmarks = state.bookmarks.map {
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
            }
            val nextHomeFolders = if (folderId != null && prevFolderId != resolvedFolderId) {
                syncHomeBookmarkFoldersForFolderIds(
                    existingFolders = state.homeBookmarkFolders,
                    bookmarkFolders = state.bookmarkFolders,
                    bookmarks = updatedBookmarks,
                    affectedFolderIds = setOfNotNull(prevFolderId, resolvedFolderId)
                ).also { updatedHomeFolders = it }
            } else {
                state.homeBookmarkFolders
            }
            state.copy(
                bookmarks = updatedBookmarks,
                homeBookmarkFolders = nextHomeFolders,
                editingBookmarkItem = null
            )
        }
        updatedHomeFolders?.let { BrowserPreferencesStore.saveHomeBookmarkFolders(it) }
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDbMutex.withLock {
                getOrCreateBookmarkRepository()?.updateBookmark(
                    id = id,
                    title = newTitle.trim(),
                    url = formattedUrl,
                    initial = initial,
                    folderId = resolvedFolderId,
                    folderName = resolvedFolderName
                )
            }
        }
    }

    // Sheet & screen navigation
    fun openMenuSheet() = _uiState.update {
        it.copy(showMenuSheet = true, showTabsSheet = false, areWebBarsVisible = true)
    }
    fun closeMenuSheet() = _uiState.update { it.copy(showMenuSheet = false) }

    fun openSettingsScreen(
        subPage: SettingsMenuPage? = null,
        returnToMenuSheet: Boolean = false
    ) = _uiState.update {
        applySecondaryDestination(
            state = it,
            destination = BrowserDestination.SETTINGS,
            settingsSubPage = subPage,
            returnToMenuSheetOnClose = returnToMenuSheet
        )
    }

    fun closeSettingsScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.SETTINGS || it.showSettingsScreen) {
            applySecondaryDestination(
                state = it,
                destination = BrowserDestination.NONE,
                reopenMenuSheet = it.returnToMenuSheetOnSettingsClose
            )
        } else {
            it.copy(
                initialSettingsSubPage = null,
                returnToMenuSheetOnSettingsClose = false
            )
        }
    }

    fun openPrivacyDashboardScreen() = _uiState.update {
        applySecondaryDestination(it, BrowserDestination.PRIVACY_DASHBOARD)
    }

    fun closePrivacyDashboardScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.PRIVACY_DASHBOARD || it.showPrivacyDashboardScreen) {
            applySecondaryDestination(it, BrowserDestination.NONE)
        } else it
    }

    fun openHistoryScreen() = _uiState.update {
        applySecondaryDestination(it, BrowserDestination.HISTORY)
    }

    fun closeHistoryScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.HISTORY || it.showHistoryScreen) {
            applySecondaryDestination(it, BrowserDestination.NONE)
        } else it
    }

    fun deleteHistory(selectedIds: Set<String>? = null) {
        _uiState.update { state ->
            if (selectedIds.isNullOrEmpty()) {
                state.copy(
                    historyItems = emptyList(),
                    homeRecentFolders = emptyList(),
                    homeRecentOrder = emptyList()
                )
            } else {
                val remaining = state.historyItems.filterNot { it.id in selectedIds }
                val validUrls = buildUniqueRecentSiteItems(remaining).map { it.url }.toSet()
                val removedUrls = buildUniqueRecentSiteItems(state.historyItems.filter { it.id in selectedIds })
                    .map { it.url }
                    .toSet() - validUrls
                state.copy(
                    historyItems = remaining,
                    homeRecentFolders = pruneFolders(state.homeRecentFolders, validUrls, removedUrls),
                    homeRecentOrder = state.homeRecentOrder.filterNot { it in removedUrls }
                )
            }
        }
        BrowserPreferencesStore.saveHomeRecentFolders(_uiState.value.homeRecentFolders)
        BrowserPreferencesStore.saveHomeRecentOrder(_uiState.value.homeRecentOrder)
        viewModelScope.launch(Dispatchers.IO) {
            if (selectedIds.isNullOrEmpty()) historyRepository?.clearAll()
            else historyRepository?.deleteByIds(selectedIds)
        }
    }

    fun removeRecentSiteByUrl(url: String) {
        val target = url.trim()
        if (target.isEmpty()) return
        val targetHostKey = extractRecentSiteHostKey(target)
        val matchingIds = _uiState.value.historyItems
            .filter {
                it.url.equals(target, ignoreCase = true) ||
                    (targetHostKey.isNotBlank() && extractRecentSiteHostKey(it.url) == targetHostKey)
            }
            .map { it.id }
            .toSet()
        if (matchingIds.isNotEmpty()) {
            deleteHistory(matchingIds)
        }
    }

    fun openDownloadScreen() = _uiState.update {
        applySecondaryDestination(it, BrowserDestination.DOWNLOADS)
    }

    fun closeDownloadScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.DOWNLOADS || it.showDownloadScreen) {
            applySecondaryDestination(it, BrowserDestination.NONE)
        } else it
    }

    fun deleteDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id }
        _uiState.update { it.copy(downloadItems = it.downloadItems.filterNot { d -> d.id == id }) }
        val mgr = downloadManager
        if (mgr != null && target != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.deleteDownload(target) }
        } else {
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteById(id) }
        }
    }

    fun deleteDownloads(ids: Set<String>) {
        if (ids.isEmpty()) return
        val targets = _uiState.value.downloadItems.filter { it.id in ids }
        _uiState.update { it.copy(downloadItems = it.downloadItems.filterNot { d -> d.id in ids }) }
        val mgr = downloadManager
        viewModelScope.launch(Dispatchers.IO) {
            if (mgr != null) {
                targets.forEach { mgr.deleteDownload(it) }
                val remaining = ids - targets.map { it.id }.toSet()
                remaining.forEach { downloadRepository?.deleteById(it) }
            } else {
                ids.forEach { downloadRepository?.deleteById(it) }
            }
        }
    }

    fun removeDownloadsFromList(ids: Set<String>) {
        if (ids.isEmpty()) return
        val targets = _uiState.value.downloadItems.filter { it.id in ids }
        _uiState.update { it.copy(downloadItems = it.downloadItems.filterNot { d -> d.id in ids }) }
        val mgr = downloadManager
        viewModelScope.launch(Dispatchers.IO) {
            if (mgr != null) {
                targets.forEach { mgr.removeFromList(it) }
                val remaining = ids - targets.map { it.id }.toSet()
                remaining.forEach { downloadRepository?.deleteById(it) }
            } else {
                ids.forEach { downloadRepository?.deleteById(it) }
            }
        }
    }

    fun stopAndSaveLiveDownload(id: String) {
        val mgr = downloadManager ?: return
        viewModelScope.launch(Dispatchers.IO) { mgr.stopAndSaveLiveDownload(id) }
    }

    fun pauseOrResumeDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id }
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.pauseOrResumeById(id, target) }
            return
        }
        if (target == null) return
        var updatedItem: DownloadItem? = null
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.map {
                if (it.id == id) {
                    val isCurrentlyActive = it.isDownloading || it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED
                    val next = it.copy(
                        isDownloading = !isCurrentlyActive,
                        speedBytesPerSec = if (isCurrentlyActive) 0L else it.speedBytesPerSec,
                        status = if (isCurrentlyActive) DownloadStatus.PAUSED else DownloadStatus.RUNNING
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

    fun retryDownload(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id } ?: return
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.retryOrResume(target) }
        } else {
            pauseOrResumeDownload(id)
        }
    }

    fun updateDownloadUrlAndRetry(id: String, newUrl: String) {
        val trimmed = newUrl.trim()
        if (trimmed.isBlank()) return
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.updateUrlAndRetry(id, trimmed) }
            return
        }
        var updatedItem: DownloadItem? = null
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.map {
                if (it.id == id && !it.isCompleted) {
                    it.copy(
                        url = trimmed,
                        isDownloading = true,
                        status = DownloadStatus.RUNNING,
                        errorReason = null
                    ).also { next -> updatedItem = next }
                } else it
            })
        }
        updatedItem?.let { item ->
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.upsert(item) }
        }
    }

    fun startDownloadNow(id: String) {
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id }
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.startNowById(id, target) }
            return
        }
        if (target == null || target.isCompleted) return
        var updatedItem: DownloadItem? = null
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.map {
                if (it.id == id && !it.isCompleted) {
                    it.copy(
                        isDownloading = true,
                        status = DownloadStatus.RUNNING,
                        errorReason = null
                    ).also { next -> updatedItem = next }
                } else {
                    it
                }
            })
        }
        updatedItem?.let { item ->
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.upsert(item) }
        }
    }

    fun moveQueuedDownloadToTop(id: String) {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) {
                mgr.prioritizeQueuedDownload(id)
            }
            return
        }
        val target = _uiState.value.downloadItems.firstOrNull { it.id == id } ?: return
        if (target.status != DownloadStatus.QUEUED) return
        val maxTs = _uiState.value.downloadItems.maxOfOrNull { it.timestamp } ?: 0L
        val bumpedTs = maxOf(System.currentTimeMillis(), maxTs + 1L)
        var updatedItem: DownloadItem? = null
        _uiState.update { state ->
            state.copy(
                downloadItems = state.downloadItems.map {
                    if (it.id == id && it.status == DownloadStatus.QUEUED) {
                        it.copy(timestamp = bumpedTs, errorReason = "Next in queue")
                            .also { next -> updatedItem = next }
                    } else {
                        it
                    }
                }
            )
        }
        updatedItem?.let { item ->
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.upsert(item) }
        }
    }

    fun activeDownloadCount(items: List<DownloadItem> = _uiState.value.downloadItems): Int {
        return items.count {
            !it.isCompleted && (
                it.isDownloading ||
                    it.status == DownloadStatus.RUNNING ||
                    it.status == DownloadStatus.QUEUED
                )
        }
    }

    fun pauseAllDownloads() {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.pauseAll() }
            return
        }
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val list = state.downloadItems.map {
                if (!it.isCompleted && (it.isDownloading || it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED)) {
                    it.copy(isDownloading = false, speedBytesPerSec = 0L, status = DownloadStatus.PAUSED).also { u -> updated.add(u) }
                } else it
            }
            state.copy(downloadItems = list)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun resumeAllDownloads() {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.resumeAll() }
            return
        }
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val list = state.downloadItems.map {
                if (!it.isCompleted && !it.isDownloading && (it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.FAILED)) {
                    it.copy(isDownloading = true, status = DownloadStatus.RUNNING).also { u -> updated.add(u) }
                } else it
            }
            state.copy(downloadItems = list)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun retryAllFailedDownloads() {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.retryAllFailed() }
            return
        }
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val list = state.downloadItems.map {
                if (!it.isCompleted && it.status == DownloadStatus.FAILED) {
                    it.copy(isDownloading = true, status = DownloadStatus.RUNNING, errorReason = null).also { u -> updated.add(u) }
                } else it
            }
            state.copy(downloadItems = list)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun clearCompletedDownloads() {
        val mgr = downloadManager
        _uiState.update { state ->
            state.copy(downloadItems = state.downloadItems.filter { !it.isCompleted })
        }
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.clearCompleted() }
        } else {
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteCompleted() }
        }
    }

    fun clearAllDownloads() {
        val mgr = downloadManager
        _uiState.update { it.copy(downloadItems = emptyList()) }
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.clearAll() }
        } else {
            viewModelScope.launch(Dispatchers.IO) { downloadRepository?.deleteAll() }
        }
    }

    fun setWifiOnlyDownloads(enabled: Boolean) {
        downloadManager?.setWifiOnlyEnabled(enabled)
        _uiState.update { it.copy(wifiOnlyDownloads = enabled) }
        persistSettings()
    }

    fun setDownloadWaitForWifi(id: String, enabled: Boolean) {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.setDownloadWaitForWifi(id, enabled) }
            return
        }
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val nextIds = if (enabled) state.waitForWifiDownloadIds + id else state.waitForWifiDownloadIds - id
            val nextItems = state.downloadItems.map { item ->
                if (item.id == id && !item.isCompleted) {
                    if (enabled) {
                        item.copy(
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            speedBytesPerSec = 0L,
                            errorReason = BrowserDownloadManager.WAIT_FOR_WIFI_REASON
                        ).also { updated.add(it) }
                    } else if (item.errorReason == BrowserDownloadManager.WAIT_FOR_WIFI_REASON) {
                        item.copy(
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            errorReason = null
                        ).also { updated.add(it) }
                    } else {
                        item
                    }
                } else item
            }
            state.copy(waitForWifiDownloadIds = nextIds, downloadItems = nextItems)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun waitForWifiAllDownloads(enable: Boolean) {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) { mgr.waitForWifiAll(enable) }
            return
        }
        val updated = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val incompleteIds = state.downloadItems.filter { !it.isCompleted }.map { it.id }.toSet()
            val nextIds = if (enable) state.waitForWifiDownloadIds + incompleteIds else state.waitForWifiDownloadIds - incompleteIds
            val nextItems = state.downloadItems.map { item ->
                if (!item.isCompleted) {
                    if (enable) {
                        item.copy(
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            speedBytesPerSec = 0L,
                            errorReason = BrowserDownloadManager.WAIT_FOR_WIFI_REASON
                        ).also { updated.add(it) }
                    } else if (item.errorReason == BrowserDownloadManager.WAIT_FOR_WIFI_REASON) {
                        item.copy(
                            isDownloading = true,
                            status = DownloadStatus.QUEUED,
                            errorReason = null
                        ).also { updated.add(it) }
                    } else {
                        item
                    }
                } else item
            }
            state.copy(waitForWifiDownloadIds = nextIds, downloadItems = nextItems)
        }
        if (updated.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) { updated.forEach { downloadRepository?.upsert(it) } }
        }
    }

    fun setMediaGrabberEnabled(enabled: Boolean) {
        downloadManager?.mediaGrabberEnabled = enabled
        _uiState.update { it.copy(mediaGrabberEnabled = enabled) }
        persistSettings()
    }

    fun setPageMediaSniffingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(pageMediaSniffingEnabled = enabled) }
        persistSettings()
    }

    fun setDetectHlsStreamsEnabled(enabled: Boolean) {
        downloadManager?.detectHlsStreamsEnabled = enabled
        _uiState.update { it.copy(detectHlsStreamsEnabled = enabled) }
        persistSettings()
    }

    /**
     * Lightweight expired-link auto-refresh hook. Checks if the active tab or recent downloads
     * expose a fresher URL for the same file name/referer without forcing disruptive background reloads.
     */
    private fun resolveFreshDownloadLink(failedItem: DownloadItem): String? {
        val state = _uiState.value
        val candidate = state.downloadItems
            .asSequence()
            .filter { it.id != failedItem.id && it.isCompleted }
            .firstOrNull {
                !it.url.equals(failedItem.url, ignoreCase = true) &&
                    it.fileName.equals(failedItem.fileName, ignoreCase = true) &&
                    (it.url.startsWith("http://", ignoreCase = true) || it.url.startsWith("https://", ignoreCase = true))
            }
            ?.url
        return candidate
    }

    fun setDetectAudioMediaEnabled(enabled: Boolean) {
        _uiState.update { it.copy(detectAudioMediaEnabled = enabled) }
        persistSettings()
    }

    fun setMediaFilterEnabled(enabled: Boolean) {
        _uiState.update { it.copy(mediaFilterEnabled = enabled) }
        persistSettings()
    }

    fun setMediaFilterMinDurationSec(seconds: Int) {
        val sanitized = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(seconds)
        _uiState.update { it.copy(mediaFilterMinDurationSec = sanitized) }
        persistSettings()
    }

    fun setMediaFilterMinSizeBytes(bytes: Long) {
        val sanitized = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(bytes)
        _uiState.update { it.copy(mediaFilterMinSizeBytes = sanitized) }
        persistSettings()
    }

    fun setMediaFilterMaxQualityP(qualityP: Int) {
        val sanitized = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(qualityP)
        _uiState.update { it.copy(mediaFilterMaxQualityP = sanitized) }
        persistSettings()
    }

    fun setBackgroundMediaPlaybackEnabled(enabled: Boolean) {
        val pausedBgIds = mutableListOf<String>()
        _uiState.update { state ->
            val filteredMedia = if (enabled) {
                state.playingMediaByTab
            } else {
                state.playingMediaByTab.filterKeys { tabId ->
                    val keepForegroundOnly = tabId == state.activeTabId && state.isViewingWeb
                    if (!keepForegroundOnly) pausedBgIds.add(tabId)
                    keepForegroundOnly
                }
            }
            recomputeTabPolicy(
                state.copy(
                    backgroundMediaPlaybackEnabled = enabled,
                    playingMediaByTab = filteredMedia
                )
            )
        }
        pausedBgIds.forEach { tabId ->
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
        }
        val currentState = _uiState.value
        (currentState.tabs + currentState.incognitoTabs).forEach { tab ->
            if (!tab.isHome) {
                val isYouTube = SystemWebViewEngine.isYouTubeUrl(tab.url)
                val allowed = enabled && (!isYouTube || (tab.youtubeBackgroundPlayEnabled && !SystemWebViewEngine.isYouTubeShortsUrl(tab.url)))
                BackgroundYouTubeMediaHost.webViewPool.evaluateJavascriptOnTab(
                    tab.id,
                    SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(allowed)
                )
            }
        }
        syncBackgroundMediaHost()
        persistSettings()
    }

    private fun validateGrabberSiteDomain(rawSite: String): String? {
        val normalized = com.example.webview.PageMediaSniffer.normalizeSiteDomain(rawSite)
        if (normalized.isBlank() || normalized.contains(' ')) return null
        if (!normalized.contains('.') && normalized != "localhost") return null
        return normalized
    }

    fun addMediaGrabberWishlistSite(rawSite: String): Result<String> {
        val domain = validateGrabberSiteDomain(rawSite)
            ?: return Result.failure(IllegalArgumentException("Enter a valid website domain (e.g. youtube.com)"))
        _uiState.update { state ->
            state.copy(
                mediaGrabberWishlist = listOf(domain) + state.mediaGrabberWishlist.filterNot { it == domain },
                mediaGrabberBlacklist = state.mediaGrabberBlacklist.filterNot { it == domain }
            )
        }
        persistSettings()
        return Result.success(domain)
    }

    fun removeMediaGrabberWishlistSite(domain: String) {
        val normalized = com.example.webview.PageMediaSniffer.normalizeSiteDomain(domain)
        _uiState.update { state ->
            state.copy(
                mediaGrabberWishlist = state.mediaGrabberWishlist.filterNot {
                    it == domain || (normalized.isNotBlank() && it == normalized)
                }
            )
        }
        persistSettings()
    }

    fun clearMediaGrabberWishlist() {
        _uiState.update { it.copy(mediaGrabberWishlist = emptyList()) }
        persistSettings()
    }

    fun addMediaGrabberBlacklistSite(rawSite: String): Result<String> {
        val domain = validateGrabberSiteDomain(rawSite)
            ?: return Result.failure(IllegalArgumentException("Enter a valid website domain (e.g. example.com)"))
        _uiState.update { state ->
            state.copy(
                mediaGrabberBlacklist = listOf(domain) + state.mediaGrabberBlacklist.filterNot { it == domain },
                mediaGrabberWishlist = state.mediaGrabberWishlist.filterNot { it == domain }
            )
        }
        persistSettings()
        return Result.success(domain)
    }

    fun removeMediaGrabberBlacklistSite(domain: String) {
        val normalized = com.example.webview.PageMediaSniffer.normalizeSiteDomain(domain)
        _uiState.update { state ->
            state.copy(
                mediaGrabberBlacklist = state.mediaGrabberBlacklist.filterNot {
                    it == domain || (normalized.isNotBlank() && it == normalized)
                }
            )
        }
        persistSettings()
    }

    fun clearMediaGrabberBlacklist() {
        _uiState.update { it.copy(mediaGrabberBlacklist = emptyList()) }
        persistSettings()
    }

    fun setShowDownloadPreview(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                showDownloadPreview = enabled,
                downloadNotificationPill = if (enabled && state.downloadNotificationPill?.message == "Download start") {
                    null
                } else {
                    state.downloadNotificationPill
                }
            )
        }
        persistSettings()
    }

    fun setPopupDownloadMenuEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                popupDownloadMenuEnabled = enabled,
                pendingDownloadRequest = if (enabled) state.pendingDownloadRequest else null
            )
        }
        persistSettings()
    }

    fun setDownloadSwipeGesturesEnabled(enabled: Boolean) {
        _uiState.update { it.copy(downloadSwipeGesturesEnabled = enabled) }
        persistSettings()
    }

    fun dismissDownloadNotificationPill() {
        _uiState.update { it.copy(downloadNotificationPill = null) }
    }

    internal fun handleDownloadStatusNotice(notice: String) {
        val pill = when {
            notice.startsWith("Downloading ", ignoreCase = true) -> {
                if (_uiState.value.showDownloadPreview) return
                DownloadNotificationPill(message = "Download start", showViewButton = true)
            }
            notice.startsWith("Queued ", ignoreCase = true) ->
                DownloadNotificationPill(message = "Download queue", showViewButton = true)
            notice.startsWith("Downloaded ", ignoreCase = true) ->
                DownloadNotificationPill(message = "Downloaded", showViewButton = true)
            notice.startsWith("Download failed", ignoreCase = true) ->
                DownloadNotificationPill(message = "Download failed", showViewButton = true, isError = true)
            else -> return
        }
        _uiState.update { it.copy(downloadNotificationPill = pill) }
    }

    fun setMaxConcurrentDownloads(limit: Int) {
        val sanitized = BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(limit)
        downloadManager?.setMaxConcurrentDownloads(sanitized)
        _uiState.update { it.copy(maxConcurrentDownloads = sanitized) }
        persistSettings()
    }

    fun setMultiThreadEnabled(enabled: Boolean) {
        downloadManager?.multiThreadEnabled = enabled
        _uiState.update { it.copy(multiThreadEnabled = enabled) }
        persistSettings()
    }

    fun setMultiThreadCount(count: Int) {
        val sanitized = BrowserDownloadManager.sanitizeMultiThreadCount(count)
        downloadManager?.setMultiThreadCount(sanitized)
        _uiState.update { it.copy(multiThreadCount = sanitized) }
        persistSettings()
    }

    fun setDownloadSpeedLimitKbps(kbps: Int) {
        val sanitized = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(kbps)
        downloadManager?.setDownloadSpeedLimitKbps(sanitized)
        _uiState.update {
            it.copy(
                downloadSpeedLimitKbps = sanitized,
                turtleExcludedDownloadIds = emptySet()
            )
        }
        persistSettings()
    }

    fun setDownloadTurtleMode(downloadId: String, enabled: Boolean) {
        downloadManager?.setDownloadTurtleMode(downloadId, enabled)
    }

    fun setDownloadFileSpeedLimitKbps(downloadId: String, kbps: Int) {
        downloadManager?.setDownloadSpeedLimitForFile(downloadId, kbps)
    }

    fun toggleGlobalTurtleMode() {
        val nextKbps = if (_uiState.value.downloadSpeedLimitKbps == BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS) {
            BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS
        } else {
            BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS
        }
        setDownloadSpeedLimitKbps(nextKbps)
    }

    fun requestDownloadConfirmation(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L,
        referer: String? = null,
        thumbnailUrl: String? = null,
        streamHint: DownloadStreamHint = DownloadStreamHint.NORMAL
    ) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return
        val isExplicitStreamMime = DownloadMetadataUtils.isHlsMimeType(mimeType) ||
            DownloadMetadataUtils.isDashMimeType(mimeType) ||
            DownloadMetadataUtils.isMpegTsMimeType(mimeType)
        val isStream = when (streamHint) {
            DownloadStreamHint.MEDIA_GRABBER_HLS,
            DownloadStreamHint.MEDIA_GRABBER_DASH,
            DownloadStreamHint.MEDIA_GRABBER_MPEG_TS -> true
            DownloadStreamHint.MEDIA_GRABBER_DIRECT,
            DownloadStreamHint.NORMAL -> isExplicitStreamMime
        }
        val rawResolvedMime = BrowserDownloadManager.resolveMimeType(trimmedUrl, mimeType)
        val initialMime = if (
            !isStream &&
            streamHint == DownloadStreamHint.NORMAL &&
            (DownloadMetadataUtils.isHlsMimeType(rawResolvedMime) ||
                DownloadMetadataUtils.isDashMimeType(rawResolvedMime) ||
                DownloadMetadataUtils.isMpegTsMimeType(rawResolvedMime))
        ) {
            mimeType?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        } else {
            rawResolvedMime
        }
        val resolvedMime = if (isStream) "video/mp4" else initialMime
        val suggestedName = if (isStream) {
            BrowserDownloadManager.guessStreamSafeFileName(trimmedUrl, contentDisposition, initialMime)
        } else {
            BrowserDownloadManager.guessSafeFileName(trimmedUrl, contentDisposition, initialMime)
        }
        val initialLength = when {
            isStream -> -1L
            contentLength <= 0L && trimmedUrl.startsWith("data:", ignoreCase = true) ->
                BrowserDownloadManager.decodeDataUriByteLength(trimmedUrl)
            else -> contentLength
        }
        val mgr = downloadManager
        val isHttpUrl = trimmedUrl.startsWith("http://", ignoreCase = true) ||
            trimmedUrl.startsWith("https://", ignoreCase = true)
        val shouldProbeStreamQualities = mgr != null && isStream && isHttpUrl &&
            (streamHint == DownloadStreamHint.MEDIA_GRABBER_HLS ||
                streamHint == DownloadStreamHint.MEDIA_GRABBER_DASH ||
                DownloadMetadataUtils.isHlsMimeType(mimeType) ||
                DownloadMetadataUtils.isDashMimeType(mimeType))

        if (!_uiState.value.popupDownloadMenuEnabled) {
            enqueueWebDownload(
                url = trimmedUrl,
                userAgent = userAgent,
                contentDisposition = contentDisposition,
                mimeType = if (isStream) mimeType ?: resolvedMime else initialMime,
                contentLength = initialLength,
                referer = referer,
                overrideFileName = suggestedName,
                targetDirectoryType = _uiState.value.downloadDirectoryType,
                targetTreeUri = _uiState.value.downloadTreeUri,
                streamHint = streamHint
            )
            return
        }

        val reqId = UUID.randomUUID().toString()
        val resolvedThumbnail = thumbnailUrl?.takeIf { it.isNotBlank() }
            ?: _uiState.value.playingMediaByTab[_uiState.value.activeTabId]?.artworkUrl?.takeIf { it.isNotBlank() }
        val request = PendingDownloadRequest(
            id = reqId,
            url = trimmedUrl,
            fileName = suggestedName,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = resolvedMime,
            contentLength = initialLength,
            referer = referer,
            isStreamConversion = isStream,
            isProbingStreamQualities = shouldProbeStreamQualities,
            thumbnailUrl = resolvedThumbnail,
            streamHint = streamHint
        )
        _uiState.update { it.copy(pendingDownloadRequest = request) }

        if (shouldProbeStreamQualities) {
            val activeMgr = mgr ?: return
            viewModelScope.launch(Dispatchers.IO) {
                val rawOptions = runCatching {
                    activeMgr.probeStreamQualities(trimmedUrl, userAgent, referer, mimeType = initialMime)
                }.getOrDefault(emptyList())
                _uiState.update { state ->
                    val current = state.pendingDownloadRequest
                    if (current?.id == reqId) {
                        val activeFilter = com.example.webview.MediaFilterConfig(
                            enabled = state.mediaFilterEnabled,
                            minDurationSeconds = state.mediaFilterMinDurationSec,
                            minSizeBytes = state.mediaFilterMinSizeBytes,
                            maxQualityHeight = state.mediaFilterMaxQualityP
                        )
                        val options = com.example.webview.PageMediaSniffer.filterStreamQualityOptions(
                            rawOptions,
                            activeFilter
                        )
                        val defaultAudioId = current.selectedAudioOptionId
                            ?: options.firstOrNull { !it.isAudioOnly }?.let { opt ->
                                opt.selectedAudioOption?.id
                                    ?: opt.audioOptions.firstOrNull { it.isDefault }?.id
                                    ?: opt.audioOptions.firstOrNull()?.id
                            }
                            ?: options.firstOrNull()?.let { opt ->
                                opt.selectedAudioOption?.id
                                    ?: opt.audioOptions.firstOrNull { it.isDefault }?.id
                                    ?: opt.audioOptions.firstOrNull()?.id
                            }
                        val probedDuration = (options.ifEmpty { rawOptions }).firstOrNull { it.durationSeconds > 0.0 }?.durationSeconds ?: 0.0
                        state.copy(
                            pendingDownloadRequest = current.copy(
                                streamQualityOptions = options,
                                selectedAudioOptionId = defaultAudioId,
                                streamDurationSeconds = if (probedDuration > 0.0) probedDuration else current.streamDurationSeconds,
                                isProbingStreamQualities = false
                            )
                        )
                    } else {
                        state
                    }
                }
            }
        } else if (!isStream && mgr != null && initialLength <= 0L && isHttpUrl) {
            viewModelScope.launch(Dispatchers.IO) {
                val (probedLen, probedCd) = mgr.probeContentLength(trimmedUrl, userAgent, referer)
                if (probedLen > 0L || !probedCd.isNullOrBlank()) {
                    _uiState.update { state ->
                        val current = state.pendingDownloadRequest
                        if (current?.id == reqId) {
                            val updatedCd = current.contentDisposition ?: probedCd
                            val refinedName = if (!probedCd.isNullOrBlank() &&
                                (current.fileName.startsWith("download_") || current.fileName.endsWith(".bin"))
                            ) {
                                BrowserDownloadManager.guessSafeFileName(trimmedUrl, updatedCd, current.mimeType)
                            } else {
                                current.fileName
                            }
                            state.copy(
                                pendingDownloadRequest = current.copy(
                                    fileName = refinedName,
                                    contentDisposition = updatedCd,
                                    contentLength = if (probedLen > 0L) probedLen else current.contentLength
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
            }
        }
    }

    fun selectPendingStreamQuality(optionId: String?) {
        _uiState.update { state ->
            val current = state.pendingDownloadRequest ?: return@update state
            val option = current.streamQualityOptions.firstOrNull { it.id == optionId }
            val nextMime = when {
                option?.isAudioOnly == true -> "audio/mp4"
                current.isStreamConversion -> "video/mp4"
                else -> current.mimeType
            }
            val nextFileName = when {
                option?.isAudioOnly == true -> DownloadMetadataUtils.ensureM4aFileName(current.fileName)
                current.isStreamConversion -> DownloadMetadataUtils.ensureMp4FileName(current.fileName)
                else -> current.fileName
            }
            val currentAudioLabel = current.selectedAudioOptionId?.let { selId ->
                current.streamQualityOptions.asSequence()
                    .flatMap { it.audioOptions.asSequence() }
                    .firstOrNull { it.id == selId }
                    ?.label
            }
            val nextAudioId = when {
                option == null -> current.selectedAudioOptionId
                option.audioOptions.any { it.id == current.selectedAudioOptionId } -> current.selectedAudioOptionId
                currentAudioLabel != null -> option.audioOptions.firstOrNull {
                    it.label.equals(currentAudioLabel, ignoreCase = true)
                }?.id ?: option.selectedAudioOption?.id ?: option.audioOptions.firstOrNull()?.id
                else -> option.selectedAudioOption?.id ?: option.audioOptions.firstOrNull()?.id
            }
            state.copy(
                pendingDownloadRequest = current.copy(
                    selectedStreamOptionId = option?.id,
                    selectedAudioOptionId = nextAudioId,
                    mimeType = nextMime,
                    fileName = nextFileName
                )
            )
        }
    }

    fun selectPendingStreamAudio(audioOptionId: String?) {
        _uiState.update { state ->
            val current = state.pendingDownloadRequest ?: return@update state
            state.copy(
                pendingDownloadRequest = current.copy(
                    selectedAudioOptionId = audioOptionId
                )
            )
        }
    }

    private fun resolveSelectedStreamOption(req: PendingDownloadRequest): com.example.model.StreamQualityOption? {
        val explicitQuality = req.streamQualityOptions.firstOrNull { it.id == req.selectedStreamOptionId }
        val baseOption = explicitQuality ?: if (req.selectedAudioOptionId != null) {
            req.streamQualityOptions.filterNot { it.isAudioOnly }
                .maxWithOrNull(compareBy({ it.height }, { it.bandwidth }))
                ?: req.streamQualityOptions.firstOrNull()
        } else {
            null
        } ?: return null

        val chosenAudioId = req.selectedAudioOptionId
        if (chosenAudioId.isNullOrBlank()) return baseOption
        val chosenAudioLabel = req.streamQualityOptions.asSequence()
            .flatMap { it.audioOptions.asSequence() }
            .firstOrNull { it.id == chosenAudioId }
            ?.label
        val matchedAudio = baseOption.audioOptions.firstOrNull { it.id == chosenAudioId }
            ?: chosenAudioLabel?.let { label ->
                baseOption.audioOptions.firstOrNull { it.label.equals(label, ignoreCase = true) }
            }
            ?: baseOption.selectedAudioOption
            ?: baseOption.audioOptions.firstOrNull { it.isDefault }
            ?: baseOption.audioOptions.firstOrNull()
        return if (matchedAudio != null) {
            baseOption.copy(
                selectedAudioOption = matchedAudio,
                audioLabel = matchedAudio.label
            )
        } else {
            baseOption
        }
    }

    fun requestLocalFileDownloadConfirmation(
        tempFilePath: String,
        fileName: String,
        mimeType: String? = null,
        sourceUrl: String = "",
        fileSizeBytes: Long = -1L
    ) {
        val cleanPath = tempFilePath.trim()
        if (cleanPath.isBlank()) return
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        val resolvedSize = if (fileSizeBytes >= 0L) fileSizeBytes else runCatching { java.io.File(cleanPath).length() }.getOrDefault(-1L)
        if (!_uiState.value.popupDownloadMenuEnabled) {
            enqueueLocalFileDownload(
                tempFilePath = cleanPath,
                fileName = fileName,
                mimeType = resolvedMime,
                sourceUrl = sourceUrl,
                targetDirectoryType = _uiState.value.downloadDirectoryType,
                targetTreeUri = _uiState.value.downloadTreeUri
            )
            return
        }
        val reqId = UUID.randomUUID().toString()
        val request = PendingDownloadRequest(
            id = reqId,
            url = sourceUrl,
            fileName = fileName,
            mimeType = resolvedMime,
            contentLength = resolvedSize,
            localTempFilePath = cleanPath
        )
        _uiState.update { it.copy(pendingDownloadRequest = request) }
    }

    fun dismissPendingDownload() {
        val dismissedPath = _uiState.value.pendingDownloadRequest?.localTempFilePath
        _uiState.update { it.copy(pendingDownloadRequest = null) }
        val cacheDir = appContextRef?.cacheDir
        if (cacheDir != null && !dismissedPath.isNullOrBlank()) {
            com.example.webview.BlobDownloadHelper.safeDeleteTempFile(cacheDir, dismissedPath)
        }
    }

    fun selectDownloadPresetLocation(preset: DownloadFolderPreset) {
        _uiState.update {
            it.copy(
                downloadDirectoryType = preset.directoryType,
                downloadTreeUri = null,
                downloadLocationLabel = preset.label
            )
        }
        persistSettings()
    }

    fun selectCustomDownloadTreeUri(treeUri: String, displayName: String) {
        val cleanUri = treeUri.trim()
        if (cleanUri.isBlank()) return
        _uiState.update {
            it.copy(
                downloadTreeUri = cleanUri,
                downloadLocationLabel = displayName.trim().ifBlank { "Custom folder" }
            )
        }
        persistSettings()
    }

    fun confirmPendingDownload(editedFileName: String) {
        val state = _uiState.value
        val req = state.pendingDownloadRequest ?: return
        _uiState.update { it.copy(pendingDownloadRequest = null) }
        val selectedOption = resolveSelectedStreamOption(req)
        val baseName = editedFileName.trim().ifBlank { req.fileName }
        val finalName = when {
            selectedOption?.isAudioOnly == true -> DownloadMetadataUtils.ensureM4aFileName(baseName)
            req.isStreamConversion -> DownloadMetadataUtils.ensureMp4FileName(baseName)
            else -> baseName
        }
        val mgr = downloadManager
        val localTempPath = req.localTempFilePath?.takeIf { it.isNotBlank() }
        if (mgr == null) {
            if (localTempPath != null) {
                enqueueLocalFileDownload(
                    tempFilePath = localTempPath,
                    fileName = finalName,
                    mimeType = req.mimeType,
                    sourceUrl = req.url,
                    targetDirectoryType = state.downloadDirectoryType,
                    targetTreeUri = state.downloadTreeUri
                )
            } else {
                enqueueWebDownload(
                    url = req.url,
                    userAgent = req.userAgent,
                    contentDisposition = req.contentDisposition,
                    mimeType = req.mimeType,
                    contentLength = req.contentLength,
                    referer = req.referer,
                    overrideFileName = finalName,
                    targetDirectoryType = state.downloadDirectoryType,
                    targetTreeUri = state.downloadTreeUri,
                    selectedStreamOption = selectedOption,
                    streamHint = req.streamHint
                )
            }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val match = mgr.findExistingDownloadMatch(
                fileName = finalName,
                url = req.url,
                targetDirectoryType = state.downloadDirectoryType,
                targetTreeUri = state.downloadTreeUri
            )
            if (match != null) {
                val ctx = appContextRef
                val resolvedLabel = if (ctx != null) {
                    BrowserDownloadManager.formatStorageLocationDisplay(
                        context = ctx,
                        directoryType = state.downloadDirectoryType,
                        treeUri = state.downloadTreeUri,
                        locationLabel = state.downloadLocationLabel
                    )
                } else {
                    state.downloadLocationLabel
                }
                _uiState.update {
                    it.copy(
                        pendingDuplicateDownloadPrompt = PendingDuplicateDownloadPrompt(
                            request = req.copy(fileName = finalName),
                            finalFileName = finalName,
                            match = match,
                            resolvedLocationLabel = resolvedLabel
                        )
                    )
                }
            } else if (localTempPath != null) {
                enqueueLocalFileDownload(
                    tempFilePath = localTempPath,
                    fileName = finalName,
                    mimeType = req.mimeType,
                    sourceUrl = req.url,
                    targetDirectoryType = state.downloadDirectoryType,
                    targetTreeUri = state.downloadTreeUri
                )
            } else {
                enqueueWebDownload(
                    url = req.url,
                    userAgent = req.userAgent,
                    contentDisposition = req.contentDisposition,
                    mimeType = req.mimeType,
                    contentLength = req.contentLength,
                    referer = req.referer,
                    overrideFileName = finalName,
                    targetDirectoryType = state.downloadDirectoryType,
                    targetTreeUri = state.downloadTreeUri,
                    selectedStreamOption = selectedOption,
                    streamHint = req.streamHint
                )
            }
        }
    }

    fun dismissDuplicateDownloadPrompt() {
        val dismissedPath = _uiState.value.pendingDuplicateDownloadPrompt?.request?.localTempFilePath
        _uiState.update { it.copy(pendingDuplicateDownloadPrompt = null) }
        val cacheDir = appContextRef?.cacheDir
        if (cacheDir != null && !dismissedPath.isNullOrBlank()) {
            com.example.webview.BlobDownloadHelper.safeDeleteTempFile(cacheDir, dismissedPath)
        }
    }

    fun resolveDuplicateDownload(mode: DuplicateResolutionMode) {
        val state = _uiState.value
        val prompt = state.pendingDuplicateDownloadPrompt ?: return
        _uiState.update { it.copy(pendingDuplicateDownloadPrompt = null) }
        val req = prompt.request
        val localTempPath = req.localTempFilePath?.takeIf { it.isNotBlank() }
        if (localTempPath != null) {
            enqueueLocalFileDownload(
                tempFilePath = localTempPath,
                fileName = prompt.finalFileName,
                mimeType = req.mimeType,
                sourceUrl = req.url,
                targetDirectoryType = state.downloadDirectoryType,
                targetTreeUri = state.downloadTreeUri,
                duplicateMode = mode
            )
            return
        }
        val selectedOption = resolveSelectedStreamOption(req)
        enqueueWebDownload(
            url = req.url,
            userAgent = req.userAgent,
            contentDisposition = req.contentDisposition,
            mimeType = req.mimeType,
            contentLength = req.contentLength,
            referer = req.referer,
            overrideFileName = prompt.finalFileName,
            targetDirectoryType = state.downloadDirectoryType,
            targetTreeUri = state.downloadTreeUri,
            selectedStreamOption = selectedOption,
            duplicateMode = mode,
            streamHint = req.streamHint
        )
    }

    fun enqueueLocalFileDownload(
        tempFilePath: String,
        fileName: String,
        mimeType: String? = null,
        sourceUrl: String = "",
        targetDirectoryType: String? = _uiState.value.downloadDirectoryType,
        targetTreeUri: String? = _uiState.value.downloadTreeUri,
        duplicateMode: DuplicateResolutionMode = DuplicateResolutionMode.KEEP_BOTH
    ) {
        val mgr = downloadManager
        val tempFile = java.io.File(tempFilePath)
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) {
                mgr.enqueueLocalFileDownload(
                    tempFile = tempFile,
                    fileName = fileName,
                    mimeType = mimeType,
                    sourceUrl = sourceUrl,
                    targetDirectoryType = targetDirectoryType,
                    targetTreeUri = targetTreeUri,
                    duplicateMode = duplicateMode
                )
            }
        } else {
            val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }
            addDownloadItem(fileName, sourceUrl, runCatching { tempFile.length() }.getOrDefault(0L), ext)
            appContextRef?.cacheDir?.let { cacheDir ->
                com.example.webview.BlobDownloadHelper.safeDeleteTempFile(cacheDir, tempFilePath)
            }
        }
    }

    fun enqueueWebDownload(
        url: String,
        userAgent: String = "",
        contentDisposition: String? = null,
        mimeType: String? = null,
        contentLength: Long = -1L,
        referer: String? = null,
        overrideFileName: String? = null,
        targetDirectoryType: String? = _uiState.value.downloadDirectoryType,
        targetTreeUri: String? = _uiState.value.downloadTreeUri,
        selectedStreamOption: StreamQualityOption? = null,
        duplicateMode: DuplicateResolutionMode = DuplicateResolutionMode.KEEP_BOTH,
        streamHint: DownloadStreamHint = DownloadStreamHint.NORMAL
    ) {
        val mgr = downloadManager
        if (mgr != null) {
            viewModelScope.launch(Dispatchers.IO) {
                mgr.enqueueWebDownload(
                    url = url,
                    userAgent = userAgent,
                    contentDisposition = contentDisposition,
                    mimeType = mimeType,
                    contentLength = contentLength,
                    referer = referer,
                    overrideFileName = overrideFileName,
                    targetDirectoryType = targetDirectoryType,
                    targetTreeUri = targetTreeUri,
                    selectedStreamOption = selectedStreamOption,
                    duplicateMode = duplicateMode,
                    streamHint = streamHint
                )
            }
        } else {
            val fileName = overrideFileName?.trim()?.takeIf { it.isNotBlank() }
                ?: BrowserDownloadManager.guessSafeFileName(url, contentDisposition, mimeType)
            val ext = BrowserDownloadManager.extractDownloadExtension(fileName).ifBlank { "bin" }
            addDownloadItem(fileName, url, contentLength.coerceAtLeast(0L), ext)
        }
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
                val updatedAvailable = if (toolId in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS) {
                    (state.availableToolMenuIds - toolId) + toolId
                } else {
                    state.availableToolMenuIds - toolId
                }
                state.copy(
                    activeToolMenuIds = state.activeToolMenuIds - toolId,
                    availableToolMenuIds = updatedAvailable
                )
            } else state
        }
        persistSettings()
    }

    fun addToolToMenu(toolId: String) {
        _uiState.update { state ->
            if (toolId in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS && toolId in state.availableToolMenuIds) {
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

    // Bottom Tool Menu customization (Max 3 changeable slots; Settings & Close App stay locked)
    fun removeBottomToolFromMenu(toolId: String): Boolean {
        if (toolId in BrowserToolCatalog.LOCKED_BOTTOM_TOOL_MENU_IDS) return false
        var removed = false
        _uiState.update { state ->
            if (toolId in state.activeBottomToolMenuIds) {
                removed = true
                val updatedAvailable = if (toolId in BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET) {
                    (state.availableBottomToolMenuIds - toolId) + toolId
                } else {
                    state.availableBottomToolMenuIds - toolId
                }
                state.copy(
                    activeBottomToolMenuIds = state.activeBottomToolMenuIds - toolId,
                    availableBottomToolMenuIds = updatedAvailable
                )
            } else state
        }
        if (removed) persistSettings()
        return removed
    }

    fun addBottomToolToMenu(toolId: String): Boolean {
        if (toolId in BrowserToolCatalog.LOCKED_BOTTOM_TOOL_MENU_IDS) return false
        var added = false
        _uiState.update { state ->
            if (state.activeBottomToolMenuIds.size < 3 &&
                toolId in BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET &&
                toolId in state.availableBottomToolMenuIds
            ) {
                added = true
                state.copy(
                    availableBottomToolMenuIds = state.availableBottomToolMenuIds - toolId,
                    activeBottomToolMenuIds = state.activeBottomToolMenuIds + toolId
                )
            } else state
        }
        if (added) persistSettings()
        return added
    }

    fun moveBottomToolInMenu(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.activeBottomToolMenuIds.toMutableList()
            if (fromIndex in list.indices && toIndex in list.indices && fromIndex != toIndex) {
                list.add(toIndex, list.removeAt(fromIndex))
                state.copy(activeBottomToolMenuIds = list)
            } else state
        }
        persistSettings()
    }

    fun resetBottomToolMenu() {
        _uiState.update {
            it.copy(
                activeBottomToolMenuIds = BrowserToolCatalog.DEFAULT_BOTTOM_TOOL_MENU_IDS,
                availableBottomToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_BOTTOM_TOOL_MENU_IDS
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
                val updatedAvailable = if (toolId in BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS) {
                    (state.availableToolbarToolIds - toolId) + toolId
                } else {
                    state.availableToolbarToolIds - toolId
                }
                state.copy(
                    activeToolbarToolIds = state.activeToolbarToolIds - toolId,
                    availableToolbarToolIds = updatedAvailable
                )
            } else state
        }
        if (removed) persistSettings()
        return removed
    }

    fun addToolToToolbar(toolId: String): Boolean {
        var added = false
        _uiState.update { state ->
            if (state.activeToolbarToolIds.size < 6 &&
                toolId in BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS &&
                toolId in state.availableToolbarToolIds
            ) {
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

    // Tabs Sheet
    fun openTabsSheet() = _uiState.update {
        it.copy(showTabsSheet = true, showMenuSheet = false, areWebBarsVisible = true)
    }
    fun closeTabsSheet() = _uiState.update { state ->
        recomputeTabPolicy(
            state.copy(showTabsSheet = false),
            unfreezeTabId = state.activeTabId
        )
    }
    fun toggleTabsSheet() = _uiState.update { state ->
        val nextShow = !state.showTabsSheet
        val updated = state.copy(
            showTabsSheet = nextShow,
            showMenuSheet = false,
            areWebBarsVisible = if (nextShow) true else state.areWebBarsVisible
        )
        if (!nextShow) {
            recomputeTabPolicy(updated, unfreezeTabId = updated.activeTabId)
        } else {
            updated
        }
    }

    fun setIncognitoMode(isIncognito: Boolean) {
        _uiState.update { state ->
            val prevActiveId = state.activeTabId
            val targetTabs = if (isIncognito) state.incognitoTabs else state.tabs
            val targetTabIds = targetTabs.mapTo(HashSet()) { it.id }
            val recentTargetId = state.recentTabOrder.firstOrNull { it in targetTabIds }
            val rawTargetTab = targetTabs.firstOrNull { it.id == state.activeTabId }
                ?: recentTargetId?.let { id -> targetTabs.firstOrNull { it.id == id } }
                ?: targetTabs.lastOrNull()
            val targetTab = rawTargetTab?.let(::sanitizeTabForDisplay)
            val updated = if (targetTab != null) {
                state.copy(
                    isIncognitoMode = isIncognito,
                    activeTabId = targetTab.id,
                    isViewingWeb = !targetTab.isHome && targetTab.url.isNotBlank(),
                    currentUrl = if (targetTab.isHome) "" else targetTab.url,
                    searchInput = if (targetTab.isHome) "" else targetTab.url,
                    webPageTitle = targetTab.title,
                    tabs = if (!isIncognito && targetTab != rawTargetTab) {
                        state.tabs.map { if (it.id == targetTab.id) targetTab else it }
                    } else state.tabs,
                    incognitoTabs = if (isIncognito && targetTab != rawTargetTab) {
                        state.incognitoTabs.map { if (it.id == targetTab.id) targetTab else it }
                    } else state.incognitoTabs,
                    areWebBarsVisible = true,
                    navigationTriggerId = state.navigationTriggerId + 1
                )
            } else {
                state.copy(isIncognitoMode = isIncognito)
            }
            recomputeTabPolicy(
                updated,
                bumpedTabId = targetTab?.id,
                unfreezeTabId = targetTab?.id,
                previousActiveTabId = prevActiveId
            )
        }
    }

    private fun insertTabAfterActive(
        list: List<BrowserTab>,
        activeTabId: String,
        newTab: BrowserTab
    ): List<BrowserTab> {
        val activeIdx = list.indexOfFirst { it.id == activeTabId }
        return if (activeIdx >= 0) {
            list.toMutableList().apply { add(activeIdx + 1, newTab) }
        } else {
            list + newTab
        }
    }

    private fun insertTabBeforeActive(
        list: List<BrowserTab>,
        activeTabId: String,
        newTab: BrowserTab
    ): List<BrowserTab> {
        val activeIdx = list.indexOfFirst { it.id == activeTabId }
        return if (activeIdx >= 0) {
            list.toMutableList().apply { add(activeIdx, newTab) }
        } else {
            listOf(newTab) + list
        }
    }

    fun addNewTab(isIncognito: Boolean = _uiState.value.isIncognitoMode) {
        val existingIds = (_uiState.value.tabs + _uiState.value.incognitoTabs).map { it.id }.toSet()
        val prefix = if (isIncognito) "incog-tab" else "tab"
        var newId: String
        do {
            newId = "$prefix-${UUID.randomUUID().toString().take(8)}"
        } while (newId in existingIds)
        val newTab = BrowserTab(newId, "New Tab", "", isHome = true, isIncognito = isIncognito)
        _uiState.update { state ->
            val prevActiveId = state.activeTabId
            val sameMode = isIncognito == state.isIncognitoMode
            val nextIncognitoTabs = if (isIncognito) {
                if (sameMode) insertTabAfterActive(state.incognitoTabs, prevActiveId, newTab)
                else state.incognitoTabs + newTab
            } else {
                state.incognitoTabs
            }
            val nextNormalTabs = if (isIncognito) {
                state.tabs
            } else {
                if (sameMode) insertTabAfterActive(state.tabs, prevActiveId, newTab)
                else state.tabs + newTab
            }
            val updated = state.copy(
                incognitoTabs = nextIncognitoTabs,
                tabs = nextNormalTabs,
                activeTabId = newId,
                isIncognitoMode = isIncognito,
                isViewingWeb = false,
                currentUrl = "",
                searchInput = "",
                areWebBarsVisible = true,
                showTabsSheet = false,
                showMenuSheet = false
            )
            val prevTab = (updated.tabs + updated.incognitoTabs).firstOrNull { it.id == prevActiveId }
            val prevSession = BackgroundYouTubeMediaHost.webViewPool.peek(prevActiveId)
            val prevSessionPlaying = prevSession?.lastKnownMediaPlaying == true
            val prevActuallyPlaying = if (prevSession != null) prevSessionPlaying else updated.isPlayingWebVideo
            val withSynthesizedPrevMedia = if (
                prevActiveId != newId &&
                prevActiveId !in updated.playingMediaByTab &&
                prevActuallyPlaying &&
                updated.backgroundMediaPlaybackEnabled &&
                prevTab != null &&
                !prevTab.isHome &&
                !SystemWebViewEngine.isYouTubeShortsUrl(prevTab.url) &&
                (!SystemWebViewEngine.isYouTubeUrl(prevTab.url) || prevTab.youtubeBackgroundPlayEnabled)
            ) {
                updated.copy(
                    playingMediaByTab = updated.playingMediaByTab + (
                        prevActiveId to TabMediaPlaybackState(
                            tabId = prevActiveId,
                            url = prevTab.url,
                            title = prevTab.title,
                            isShorts = false
                        )
                        )
                )
            } else {
                updated
            }
            val nextMediaMap = if (prevActiveId != newId && prevActiveId !in computeKeepAliveBackgroundMediaTabIds(withSynthesizedPrevMedia)) {
                withSynthesizedPrevMedia.playingMediaByTab - prevActiveId
            } else {
                withSynthesizedPrevMedia.playingMediaByTab
            }
            recomputeTabPolicy(
                withSynthesizedPrevMedia.copy(
                    playingMediaByTab = nextMediaMap,
                    isPlayingWebVideo = false
                ),
                bumpedTabId = newId,
                unfreezeTabId = newId,
                previousActiveTabId = prevActiveId
            )
        }
        val prevIdAfter = _uiState.value.recentTabOrder.drop(1).firstOrNull()
        if (prevIdAfter != null && prevIdAfter !in computeKeepAliveBackgroundMediaTabIds()) {
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(prevIdAfter)
        }
        syncBackgroundMediaHost()
        if (!isIncognito) persistNormalTabs()
    }

    fun openExistingSessionInNewTab(
        tabId: String,
        url: String = "",
        isIncognito: Boolean = false
    ) {
        val cleanId = tabId.trim()
        if (cleanId.isBlank()) return
        val normalized = if (url.isNotBlank()) normalizeUrl(url) else "about:blank"
        val displayTitle = if (normalized == "about:blank") "Sign in" else normalized
        _uiState.update { state ->
            val existingTab = (state.tabs + state.incognitoTabs).firstOrNull { it.id == cleanId }
            if (existingTab != null) {
                return@update recomputeTabPolicy(
                    state.copy(
                        activeTabId = cleanId,
                        isIncognitoMode = existingTab.isIncognito,
                        isViewingWeb = true,
                        showTabsSheet = false,
                        showMenuSheet = false
                    ),
                    bumpedTabId = cleanId,
                    unfreezeTabId = cleanId,
                    previousActiveTabId = state.activeTabId
                )
            }
            val newTab = BrowserTab(
                id = cleanId,
                title = displayTitle,
                url = normalized,
                isHome = false,
                isIncognito = isIncognito,
                navId = System.nanoTime()
            )
            val prevActiveId = state.activeTabId
            val sameMode = isIncognito == state.isIncognitoMode
            val nextIncognitoTabs = if (isIncognito) {
                if (sameMode) insertTabBeforeActive(state.incognitoTabs, prevActiveId, newTab)
                else state.incognitoTabs + newTab
            } else {
                state.incognitoTabs
            }
            val nextNormalTabs = if (isIncognito) {
                state.tabs
            } else {
                if (sameMode) insertTabBeforeActive(state.tabs, prevActiveId, newTab)
                else state.tabs + newTab
            }
            val updated = state.copy(
                incognitoTabs = nextIncognitoTabs,
                tabs = nextNormalTabs,
                activeTabId = cleanId,
                isIncognitoMode = isIncognito,
                isViewingWeb = true,
                currentUrl = if (normalized == "about:blank") "" else normalized,
                searchInput = if (normalized == "about:blank") "" else normalized,
                webPageTitle = displayTitle,
                canGoBack = false,
                canGoForward = false,
                areWebBarsVisible = true,
                navigationTriggerId = state.navigationTriggerId + 1,
                showTabsSheet = false,
                showMenuSheet = false,
                isPlayingWebVideo = false
            )
            recomputeTabPolicy(
                updated,
                bumpedTabId = cleanId,
                unfreezeTabId = cleanId,
                previousActiveTabId = prevActiveId
            )
        }
        syncBackgroundMediaHost()
        if (!isIncognito) persistNormalTabs()
    }

    fun closePopupTab(tabId: String, openerTabId: String?) {
        _uiState.update { state ->
            val inIncog = state.incognitoTabs.any { it.id == tabId }
            val inNormal = state.tabs.any { it.id == tabId }
            if (!inIncog && !inNormal) return@update state
            previewBitmapCache.removeTab(tabId)
            tabPreviewPageKeys.remove(tabId)
            _tabPreviews.update { it - tabId }
            val updated = if (inIncog) {
                val remaining = dissolveSingleTabGroups(state.incognitoTabs.filterNot { it.id == tabId })
                if (remaining.isEmpty()) {
                    val freshTabId = "incog-tab-${UUID.randomUUID().toString().take(8)}"
                    val freshTab = BrowserTab(freshTabId, "New Tab", "", isHome = true, isIncognito = true)
                    state.copy(
                        incognitoTabs = listOf(freshTab),
                        activeTabId = freshTabId,
                        isIncognitoMode = true,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "New Tab",
                        areWebBarsVisible = true
                    )
                } else {
                    val rawNext = if (state.activeTabId == tabId) {
                        openerTabId?.let { opId -> remaining.firstOrNull { it.id == opId } }
                            ?: state.recentTabOrder.firstOrNull { id -> id != tabId && remaining.any { it.id == id } }
                                ?.let { id -> remaining.firstOrNull { it.id == id } }
                            ?: remaining.last()
                    } else {
                        remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last()
                    }
                    val nextTab = sanitizeTabForDisplay(rawNext)
                    state.copy(
                        incognitoTabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = nextTab.id,
                        isIncognitoMode = true,
                        isViewingWeb = !nextTab.isHome && nextTab.url.isNotBlank(),
                        currentUrl = if (nextTab.isHome) "" else nextTab.url,
                        searchInput = if (nextTab.isHome) "" else nextTab.url,
                        webPageTitle = nextTab.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId
                    )
                }
            } else {
                val remaining = dissolveSingleTabGroups(state.tabs.filterNot { it.id == tabId })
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
                        areWebBarsVisible = true
                    )
                } else {
                    val rawNext = if (state.activeTabId == tabId) {
                        openerTabId?.let { opId -> remaining.firstOrNull { it.id == opId } }
                            ?: state.recentTabOrder.firstOrNull { id -> id != tabId && remaining.any { it.id == id } }
                                ?.let { id -> remaining.firstOrNull { it.id == id } }
                            ?: remaining.last()
                    } else {
                        remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last()
                    }
                    val nextTab = sanitizeTabForDisplay(rawNext)
                    state.copy(
                        tabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = nextTab.id,
                        isViewingWeb = !nextTab.isHome && nextTab.url.isNotBlank(),
                        currentUrl = if (nextTab.isHome) "" else nextTab.url,
                        searchInput = if (nextTab.isHome) "" else nextTab.url,
                        webPageTitle = nextTab.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId
                    )
                }
            }
            recomputeTabPolicy(
                updated.copy(
                    webpageThemeOverrides = updated.webpageThemeOverrides - tabId,
                    webpageNativeDarkByTab = updated.webpageNativeDarkByTab - tabId,
                    playingMediaByTab = updated.playingMediaByTab - tabId,
                    isPlayingWebVideo = updated.isViewingWeb && (updated.activeTabId in (updated.playingMediaByTab - tabId))
                ),
                bumpedTabId = updated.activeTabId
            )
        }
        syncBackgroundMediaHost()
        persistNormalTabs()
    }

    fun openUrlInNewTab(
        url: String,
        isIncognito: Boolean = false,
        openInBackground: Boolean = false
    ) {
        val normalized = normalizeUrl(url)
        if (normalized.isBlank()) return
        val existingIds = (_uiState.value.tabs + _uiState.value.incognitoTabs).map { it.id }.toSet()
        val prefix = if (isIncognito) "incog-tab" else "tab"
        var newId: String
        do {
            newId = "$prefix-${UUID.randomUUID().toString().take(8)}"
        } while (newId in existingIds)
        val newTab = BrowserTab(
            id = newId,
            title = normalized,
            url = normalized,
            isHome = false,
            isIncognito = isIncognito,
            navId = System.nanoTime()
        )
        _uiState.update { state ->
            val prevActiveId = state.activeTabId
            val sameMode = isIncognito == state.isIncognitoMode
            val nextIncognitoTabs = if (isIncognito) {
                if (sameMode) insertTabBeforeActive(state.incognitoTabs, prevActiveId, newTab)
                else state.incognitoTabs + newTab
            } else {
                state.incognitoTabs
            }
            val nextNormalTabs = if (isIncognito) {
                state.tabs
            } else {
                if (sameMode) insertTabBeforeActive(state.tabs, prevActiveId, newTab)
                else state.tabs + newTab
            }
            if (openInBackground) {
                val updated = state.copy(
                    incognitoTabs = nextIncognitoTabs,
                    tabs = nextNormalTabs
                )
                recomputeTabPolicy(updated)
            } else {
                val prevTab = (state.tabs + state.incognitoTabs).firstOrNull { it.id == prevActiveId }
                val prevSession = BackgroundYouTubeMediaHost.webViewPool.peek(prevActiveId)
                val prevActuallyPlaying = if (prevSession != null) prevSession.lastKnownMediaPlaying else state.isPlayingWebVideo
                val synthesizedMap = if (
                    prevActiveId != newId &&
                    prevActiveId !in state.playingMediaByTab &&
                    prevActuallyPlaying &&
                    state.isViewingWeb &&
                    state.backgroundMediaPlaybackEnabled &&
                    prevTab != null &&
                    !prevTab.isHome &&
                    !SystemWebViewEngine.isYouTubeShortsUrl(prevTab.url) &&
                    (!SystemWebViewEngine.isYouTubeUrl(prevTab.url) || prevTab.youtubeBackgroundPlayEnabled)
                ) {
                    state.playingMediaByTab + (
                        prevActiveId to TabMediaPlaybackState(
                            tabId = prevActiveId,
                            url = prevTab.url,
                            title = prevTab.title,
                            isShorts = false
                        )
                        )
                } else {
                    state.playingMediaByTab
                }
                val updated = state.copy(
                    incognitoTabs = nextIncognitoTabs,
                    tabs = nextNormalTabs,
                    activeTabId = newId,
                    isIncognitoMode = isIncognito,
                    isViewingWeb = true,
                    currentUrl = normalized,
                    searchInput = normalized,
                    webPageTitle = normalized,
                    canGoBack = false,
                    canGoForward = false,
                    areWebBarsVisible = true,
                    navigationTriggerId = state.navigationTriggerId + 1,
                    showTabsSheet = false,
                    showMenuSheet = false,
                    playingMediaByTab = synthesizedMap,
                    isPlayingWebVideo = false
                )
                recomputeTabPolicy(
                    updated,
                    bumpedTabId = newId,
                    unfreezeTabId = newId,
                    previousActiveTabId = prevActiveId
                )
            }
        }
        syncBackgroundMediaHost()
        if (!isIncognito) {
            persistNormalTabs()
            if (!openInBackground) {
                viewModelScope.launch(Dispatchers.IO) {
                    if (SiteSettingsStore.recordVisitedDomainIfAllowed(normalized, savedBookmarkAndSpeedDialHosts())) {
                        val updatedDomains = SiteSettingsStore.getVisitedDomains()
                        _uiState.update { it.copy(visitedDomains = updatedDomains) }
                    }
                    resolveHistoryRepository()?.recordVisit(normalized, normalized)
                }
            }
        }
    }

    fun selectTab(tabId: String) {
        val state = _uiState.value
        val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        val rawTab = activeList.firstOrNull { it.id == tabId }
            ?: state.tabs.firstOrNull { it.id == tabId }
            ?: state.incognitoTabs.firstOrNull { it.id == tabId }
            ?: return
        val tab = sanitizeTabForDisplay(rawTab)
        var pausedPreviousTabId: String? = null
        _uiState.update {
            val prevActiveId = it.activeTabId
            val nextIsViewingWeb = !tab.isHome && tab.url.isNotBlank()
            val prevTab = (it.tabs + it.incognitoTabs).firstOrNull { t -> t.id == prevActiveId }
            val prevSession = BackgroundYouTubeMediaHost.webViewPool.peek(prevActiveId)
            val prevSessionPlaying = prevSession?.lastKnownMediaPlaying == true
            val prevActuallyPlaying = if (prevSession != null) prevSessionPlaying else it.isPlayingWebVideo
            val withSynthesizedPrevMedia = if (
                prevActiveId != tabId &&
                prevActiveId !in it.playingMediaByTab &&
                prevActuallyPlaying &&
                it.isViewingWeb &&
                it.backgroundMediaPlaybackEnabled &&
                prevTab != null &&
                !prevTab.isHome &&
                !SystemWebViewEngine.isYouTubeShortsUrl(prevTab.url) &&
                (!SystemWebViewEngine.isYouTubeUrl(prevTab.url) || prevTab.youtubeBackgroundPlayEnabled)
            ) {
                it.copy(
                    playingMediaByTab = it.playingMediaByTab + (
                        prevActiveId to TabMediaPlaybackState(
                            tabId = prevActiveId,
                            url = prevTab.url,
                            title = prevTab.title,
                            isShorts = false
                        )
                        )
                )
            } else {
                it
            }
            val keepIds = computeKeepAliveBackgroundMediaTabIds(withSynthesizedPrevMedia)
            val cleanedMedia = if (prevActiveId != tabId && prevActiveId !in keepIds && prevActiveId in withSynthesizedPrevMedia.playingMediaByTab) {
                pausedPreviousTabId = prevActiveId
                withSynthesizedPrevMedia.playingMediaByTab - prevActiveId
            } else {
                withSynthesizedPrevMedia.playingMediaByTab
            }
            val updated = it.copy(
                activeTabId = tabId,
                isIncognitoMode = tab.isIncognito,
                isViewingWeb = nextIsViewingWeb,
                currentUrl = if (tab.isHome) "" else tab.url,
                searchInput = if (tab.isHome) "" else tab.url,
                webPageTitle = tab.title,
                tabs = if (!tab.isIncognito && tab != rawTab) {
                    it.tabs.map { entry -> if (entry.id == tab.id) tab else entry }
                } else it.tabs,
                incognitoTabs = if (tab.isIncognito && tab != rawTab) {
                    it.incognitoTabs.map { entry -> if (entry.id == tab.id) tab else entry }
                } else it.incognitoTabs,
                areWebBarsVisible = true,
                navigationTriggerId = it.navigationTriggerId + 1,
                showTabsSheet = false,
                playingMediaByTab = cleanedMedia,
                isPlayingWebVideo = nextIsViewingWeb && (tabId in cleanedMedia)
            )
            recomputeTabPolicy(
                updated,
                bumpedTabId = tabId,
                unfreezeTabId = tabId,
                previousActiveTabId = prevActiveId
            )
        }
        pausedPreviousTabId?.let { BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(it) }
        syncBackgroundMediaHost()
        if (!tab.isIncognito) persistNormalTabs()
    }

    fun closeTab(tabId: String) {
        _uiState.update { state ->
            val closed = if (state.isIncognitoMode) {
                state.incognitoTabs.firstOrNull { it.id == tabId }
            } else {
                state.tabs.firstOrNull { it.id == tabId }
            }
            if (closed?.isPinned == true) return@update state
            val recordInClosedHistory = closed != null && !state.isIncognitoMode && !closed.isIncognito
            val updatedClosedHistory = if (recordInClosedHistory) {
                val latestMillis = state.closedTabsHistory.maxOfOrNull { it.closedAtMillis } ?: 0L
                val entry = ClosedTabEntry(
                    tab = closed!!,
                    closedAtMillis = maxOf(System.currentTimeMillis(), latestMillis + 1L)
                )
                (listOf(entry) + state.closedTabsHistory.filterNot { it.tab.id == closed.id }).take(30)
            } else {
                state.closedTabsHistory
            }
            val openIds = (state.tabs.map { it.id } + state.incognitoTabs.map { it.id }).toSet() - tabId
            val closedIds = updatedClosedHistory.map { it.tab.id }.toSet() - tabId
            val keepIds = openIds + closedIds
            previewBitmapCache.removeTab(tabId)
            previewBitmapCache.retainTabs(keepIds)
            tabPreviewPageKeys.remove(tabId)
            tabPreviewPageKeys.keys.retainAll(keepIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in keepIds && it != tabId } }
            appContextRef?.let { ctx ->
                com.example.data.BrowserUiCacheManager.deleteTabPreviewAsync(ctx, tabId)
            }

            val updated = if (state.isIncognitoMode) {
                val remaining = dissolveSingleTabGroups(state.incognitoTabs.filterNot { it.id == tabId })
                if (remaining.isEmpty()) {
                    val freshTabId = "incog-tab-${UUID.randomUUID().toString().take(8)}"
                    val freshTab = BrowserTab(freshTabId, "New Tab", "", isHome = true, isIncognito = true)
                    state.copy(
                        incognitoTabs = listOf(freshTab),
                        activeTabId = freshTabId,
                        isIncognitoMode = true,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "New Tab",
                        areWebBarsVisible = true,
                        navigationTriggerId = state.navigationTriggerId + 1
                    )
                } else {
                    val rawNextActive = if (state.activeTabId == tabId) {
                        val remainingIds = remaining.mapTo(HashSet()) { it.id }
                        val prevId = state.recentTabOrder.firstOrNull { it != tabId && it in remainingIds }
                        prevId?.let { id -> remaining.firstOrNull { it.id == id } } ?: remaining.last()
                    } else {
                        remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last()
                    }
                    val nextActiveTab = sanitizeTabForDisplay(rawNextActive)
                    state.copy(
                        incognitoTabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = nextActiveTab.id,
                        isIncognitoMode = true,
                        isViewingWeb = !nextActiveTab.isHome && nextActiveTab.url.isNotBlank(),
                        currentUrl = if (nextActiveTab.isHome) "" else nextActiveTab.url,
                        searchInput = if (nextActiveTab.isHome) "" else nextActiveTab.url,
                        webPageTitle = nextActiveTab.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId
                    )
                }
            } else {
                val remaining = dissolveSingleTabGroups(state.tabs.filterNot { it.id == tabId })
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
                        areWebBarsVisible = true,
                        lastClosedTab = if (recordInClosedHistory) closed else state.lastClosedTab,
                        closedTabsHistory = updatedClosedHistory,
                        showClosedTabPopup = recordInClosedHistory
                    )
                } else {
                    val rawActiveTab = if (state.activeTabId == tabId) {
                        val remainingIds = remaining.mapTo(HashSet()) { it.id }
                        val prevId = state.recentTabOrder.firstOrNull { it != tabId && it in remainingIds }
                        prevId?.let { id -> remaining.firstOrNull { it.id == id } } ?: remaining.last()
                    } else {
                        remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last()
                    }
                    val activeTab = sanitizeTabForDisplay(rawActiveTab)
                    state.copy(
                        tabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = activeTab.id,
                        isViewingWeb = !activeTab.isHome && activeTab.url.isNotBlank(),
                        currentUrl = if (activeTab.isHome) "" else activeTab.url,
                        searchInput = if (activeTab.isHome) "" else activeTab.url,
                        webPageTitle = activeTab.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId == tabId) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        lastClosedTab = if (recordInClosedHistory) closed else state.lastClosedTab,
                        closedTabsHistory = updatedClosedHistory,
                        showClosedTabPopup = recordInClosedHistory
                    )
                }
            }
            val cleanedOverrides = updated.webpageThemeOverrides - tabId
            val cleanedNativeDark = updated.webpageNativeDarkByTab - tabId
            val cleanedMedia = updated.playingMediaByTab - tabId
            val activeWasPlaying = updated.activeTabId in cleanedMedia
            recomputeTabPolicy(
                updated.copy(
                    webpageThemeOverrides = cleanedOverrides,
                    webpageNativeDarkByTab = cleanedNativeDark,
                    playingMediaByTab = cleanedMedia,
                    isPlayingWebVideo = updated.isViewingWeb && activeWasPlaying
                ),
                bumpedTabId = updated.activeTabId
            )
        }
        BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
        BackgroundYouTubeMediaHost.webViewPool.peek(tabId)?.invalidatePreviewForFreshCapture()
        invalidateTabPreview(tabId)
        syncBackgroundMediaHost()
        appContextRef?.let { ctx ->
            viewModelScope.launch(Dispatchers.IO) {
                com.example.webview.SmartCacheManager.removeTabCache(ctx, tabId)
                com.example.webview.WebViewTabStateStore.deleteTabState(ctx, tabId)
            }
        }
        persistNormalTabs()
    }

    fun undoCloseTab() {
        val target = _uiState.value.lastClosedTab ?: _uiState.value.closedTabsHistory.firstOrNull()?.tab ?: return
        if (target.isIncognito) return
        reopenClosedTab(target.id, fallbackTab = target)
    }

    fun reopenClosedTab(tabId: String, fallbackTab: BrowserTab? = null) {
        val closed = _uiState.value.closedTabsHistory.firstOrNull { it.tab.id == tabId }?.tab
            ?: fallbackTab
            ?: return
        if (closed.isIncognito) return
        _uiState.update { state ->
            val remainingClosed = state.closedTabsHistory.filterNot { it.tab.id == closed.id }
            val reopenedTab = sanitizeTabForDisplay(closed.copy(navId = closed.navId + 1L))
            val updated = state.copy(
                tabs = state.tabs.filterNot { it.id == reopenedTab.id } + reopenedTab,
                activeTabId = reopenedTab.id,
                isIncognitoMode = false,
                isViewingWeb = !reopenedTab.isHome && reopenedTab.url.isNotBlank(),
                currentUrl = if (reopenedTab.isHome) "" else reopenedTab.url,
                searchInput = if (reopenedTab.isHome) "" else reopenedTab.url,
                webPageTitle = reopenedTab.title,
                areWebBarsVisible = true,
                navigationTriggerId = state.navigationTriggerId + 1,
                lastClosedTab = remainingClosed.firstOrNull()?.tab,
                closedTabsHistory = remainingClosed,
                showClosedTabPopup = false,
                showTabsSheet = false
            )
            recomputeTabPolicy(updated, bumpedTabId = reopenedTab.id, unfreezeTabId = reopenedTab.id, previousActiveTabId = state.activeTabId)
        }
        persistNormalTabs()
    }

    fun removeClosedTab(tabId: String) {
        if (tabId.isBlank()) return
        var stillOpen = false
        _uiState.update { state ->
            val remainingClosed = state.closedTabsHistory.filterNot { it.tab.id == tabId }
            val openIds = (state.tabs.map { it.id } + state.incognitoTabs.map { it.id }).toSet()
            stillOpen = tabId in openIds
            val closedIds = remainingClosed.map { it.tab.id }.toSet()
            val keepIds = openIds + closedIds
            previewBitmapCache.retainTabs(keepIds)
            tabPreviewPageKeys.keys.retainAll(keepIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in keepIds } }
            state.copy(
                closedTabsHistory = remainingClosed,
                lastClosedTab = remainingClosed.firstOrNull()?.tab,
                showClosedTabPopup = if (state.lastClosedTab?.id == tabId) false else state.showClosedTabPopup
            )
        }
        if (!stillOpen) {
            appContextRef?.let { ctx ->
                com.example.data.BrowserUiCacheManager.deleteTabPreviewAsync(ctx, tabId)
            }
        }
    }

    fun clearClosedTabsHistory() {
        _uiState.update { state ->
            val openIds = (state.tabs.map { it.id } + state.incognitoTabs.map { it.id }).toSet()
            previewBitmapCache.retainTabs(openIds)
            tabPreviewPageKeys.keys.retainAll(openIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in openIds } }
            state.copy(
                closedTabsHistory = emptyList(),
                lastClosedTab = null,
                showClosedTabPopup = false
            )
        }
    }

    fun dismissClosedTabPopup() = _uiState.update { state ->
        state.copy(showClosedTabPopup = false)
    }

    fun getCachedTabPreview(tabId: String, pageUrl: String?): Bitmap? {
        if (tabId.isBlank()) return null
        val key = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(pageUrl)
        if (key.isBlank()) return null
        return previewBitmapCache.get(tabId, key)?.takeIf { !it.isRecycled }
    }

    fun restoreTabPreviewIfCached(tabId: String, pageUrl: String?): Boolean {
        val key = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(pageUrl)
        val cached = getCachedTabPreview(tabId, pageUrl) ?: return false
        if (key.isNotBlank()) {
            tabPreviewPageKeys[tabId] = key
        }
        _tabPreviews.update { previews -> previews + (tabId to cached) }
        return true
    }

    fun invalidateTabPreview(tabId: String) {
        if (tabId.isBlank()) return
        previewBitmapCache.removeTab(tabId)
        tabPreviewPageKeys.remove(tabId)
        _tabPreviews.update { previews ->
            if (tabId in previews) previews - tabId else previews
        }
        _uiState.update { state ->
            if (tabId in state.tabPreviews) state.copy(tabPreviews = state.tabPreviews - tabId) else state
        }
        appContextRef?.let { ctx ->
            com.example.data.BrowserUiCacheManager.deleteTabPreviewAsync(ctx, tabId)
        }
    }

    fun updateTabPreview(tabId: String, preview: Bitmap, pageUrl: String? = null) {
        if (tabId.isBlank() || preview.isRecycled) return
        val key = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(pageUrl)
        val currentTab = (_uiState.value.tabs + _uiState.value.incognitoTabs)
            .firstOrNull { it.id == tabId }
        if (key.isNotBlank()) {
            previewBitmapCache.put(tabId, key, preview)
            val currentTabKey = com.example.webview.SystemWebViewEngine.normalizePreviewPageKey(currentTab?.url)
            if (currentTabKey.isNotBlank() &&
                currentTabKey != key &&
                !com.example.webview.SystemWebViewEngine.areSamePreviewHost(currentTab?.url, pageUrl)
            ) {
                return
            }
            tabPreviewPageKeys[tabId] = key
        } else {
            tabPreviewPageKeys.remove(tabId)
        }
        _tabPreviews.update { previews -> previews + (tabId to preview) }
        if (currentTab != null && !currentTab.isIncognito && !currentTab.isHome && currentTab.url.isNotBlank()) {
            appContextRef?.let { ctx ->
                com.example.data.BrowserUiCacheManager.saveTabPreviewAsync(ctx, tabId, preview)
            }
        }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL -> {
                previewBitmapCache.clear()
                com.example.blocker.ContentBlockerEngine.trimMemory(
                    aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                )
                com.example.network.WebViewDnsResolver.trimMemory(
                    aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
                        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                )
                com.example.data.HomeWallpaperStore.trimMemory(
                    aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE ||
                        level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
                )
                val activeId = _uiState.value.activeTabId
                tabPreviewPageKeys.keys.retainAll(setOf(activeId))
                _tabPreviews.update { previews ->
                    val activePreview = previews[activeId]
                    if (activePreview != null) mapOf(activeId to activePreview) else emptyMap()
                }
            }
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                previewBitmapCache.trimToMaxBytes(MAX_TAB_PREVIEW_CACHE_BYTES / 3)
                com.example.blocker.ContentBlockerEngine.trimMemory(aggressive = false)
                com.example.network.WebViewDnsResolver.trimMemory(aggressive = false)
                com.example.data.HomeWallpaperStore.trimMemory(aggressive = false)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE -> {
                previewBitmapCache.trimToMaxBytes(MAX_TAB_PREVIEW_CACHE_BYTES / 2)
                com.example.blocker.ContentBlockerEngine.trimMemory(aggressive = false)
                com.example.network.WebViewDnsResolver.trimMemory(aggressive = false)
                com.example.data.HomeWallpaperStore.trimMemory(aggressive = false)
            }
        }
    }

    // Settings & Preferences
    fun setThemeMode(mode: ThemeMode) {
        _uiState.update { it.copy(themeMode = mode) }
        persistSettings()
    }

    fun setAmoledMode(enabled: Boolean) {
        _uiState.update { it.copy(amoledMode = enabled) }
        persistSettings()
    }

    fun setMaterialDesignUi(enabled: Boolean) {
        _uiState.update { it.copy(materialDesignUi = enabled) }
        persistSettings()
    }

    fun setUiDesignTier(tier: UiDesignTier) {
        val preset = presetForUiDesignTier(tier)
        _uiState.update { state ->
            val updated = state.copy(
                uiDesignTier = tier,
                animationScale = preset.animationScale,
                lastActiveAnimationScale = preset.animationScale,
                animationType = preset.animationType,
                reduceAnimations = preset.reduceAnimations,
                themeMode = if (preset.resetToDefaultThemeAndColor) ThemeMode.SYSTEM else state.themeMode,
                amoledMode = if (preset.resetToDefaultThemeAndColor) false else state.amoledMode,
                materialDesignUi = if (preset.resetToDefaultThemeAndColor) false else state.materialDesignUi,
                customPrimaryHex = if (preset.resetToDefaultThemeAndColor) null else state.customPrimaryHex,
                uiGradientId = if (preset.resetToDefaultThemeAndColor) null else state.uiGradientId,
                floatingToolbarEnabled = if (preset.disableFloatingBars) false else state.floatingToolbarEnabled,
                pillAddressBarEnabled = if (preset.disableFloatingBars) false else state.pillAddressBarEnabled,
                floatingAddressBarEnabled = if (preset.disableFloatingBars) false else state.floatingAddressBarEnabled
            )
            recomputeTabPolicy(updated)
        }
        persistSettings()
    }

    fun setBlurUiEnabled(enabled: Boolean) {
        _uiState.update { it.copy(blurUiEnabled = enabled) }
        persistSettings()
    }

    fun setFloatingToolbarEnabled(enabled: Boolean) {
        _uiState.update { it.copy(floatingToolbarEnabled = enabled) }
        persistSettings()
    }

    fun setPillAddressBarEnabled(enabled: Boolean) {
        _uiState.update { it.copy(pillAddressBarEnabled = enabled) }
        persistSettings()
    }

    fun setFloatingAddressBarEnabled(enabled: Boolean) {
        _uiState.update { it.copy(floatingAddressBarEnabled = enabled) }
        persistSettings()
    }

    fun setAddressBarPosition(position: com.example.model.AddressBarPosition) {
        _uiState.update { it.copy(addressBarPosition = position) }
        persistSettings()
    }

    fun setNarrowBarsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(narrowBarsEnabled = enabled) }
        persistSettings()
    }

    fun setReduceAnimations(reduce: Boolean) {
        _uiState.update { it.copy(reduceAnimations = reduce) }
        persistSettings()
    }

    fun setAnimationScale(scale: Float) {
        val clamped = scale.coerceIn(0f, 1f)
        _uiState.update {
            it.copy(
                animationScale = clamped,
                lastActiveAnimationScale = if (clamped > 0f) clamped else it.lastActiveAnimationScale,
                reduceAnimations = clamped in 0.01f..0.74f
            )
        }
        persistSettings()
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        _uiState.update { state ->
            if (enabled) {
                val restoredScale = state.lastActiveAnimationScale.takeIf { it > 0f } ?: 1f
                state.copy(
                    animationScale = restoredScale,
                    reduceAnimations = restoredScale < 0.75f
                )
            } else {
                val remembered = state.animationScale.takeIf { it > 0f } ?: state.lastActiveAnimationScale
                state.copy(
                    animationScale = 0f,
                    lastActiveAnimationScale = remembered.takeIf { it > 0f } ?: 1f,
                    reduceAnimations = false
                )
            }
        }
        persistSettings()
    }

    fun setAnimationType(type: AnimationType) {
        _uiState.update { it.copy(animationType = type) }
        persistSettings()
    }

    fun setDefaultSearchEngine(engine: String) {
        _uiState.update { it.copy(defaultSearchEngine = engine) }
        persistSettings()
    }

    fun loadPersistedSearchSettings() {
        if (searchSuggestionsModifiedInSession || !SearchSettingsStore.hasPersistedSuggestionsEnabled()) return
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
        searchSuggestionsModifiedInSession = true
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

    fun setUiGradientEnabled(enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                uiGradientEnabled = enabled,
                uiGradientId = if (enabled) {
                    state.uiGradientId ?: com.example.ui.theme.UiGradientPresets.first().id
                } else {
                    state.uiGradientId
                }
            )
        }
        persistSettings()
    }

    fun setUiGradient(gradientId: String?) {
        _uiState.update {
            it.copy(
                uiGradientEnabled = gradientId != null,
                uiGradientId = gradientId ?: it.uiGradientId
            )
        }
        persistSettings()
    }

    fun setSingleAppColor(colorHex: Long) {
        _uiState.update {
            it.copy(customPrimaryHex = colorHex)
        }
        persistSettings()
    }

    fun resetAppColor() {
        _uiState.update {
            it.copy(customPrimaryHex = null)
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

    fun setHideAddressBarOnScroll(hide: Boolean) {
        _uiState.update { state ->
            val keepVisible = if (!hide && !state.hideToolbarOnScroll) true else state.areWebBarsVisible
            state.copy(hideAddressBarOnScroll = hide, areWebBarsVisible = keepVisible)
        }
        persistSettings()
    }

    fun setHideToolbarOnScroll(hide: Boolean) {
        _uiState.update { state ->
            val keepVisible = if (!state.hideAddressBarOnScroll && !hide) true else state.areWebBarsVisible
            state.copy(hideToolbarOnScroll = hide, areWebBarsVisible = keepVisible)
        }
        persistSettings()
    }

    fun setWebBarsVisible(visible: Boolean) = _uiState.update { state ->
        val resolved = if (state.hideAddressBarOnScroll || state.hideToolbarOnScroll) visible else true
        if (state.areWebBarsVisible == resolved) state else state.copy(areWebBarsVisible = resolved)
    }

    fun setViewMode(mode: com.example.model.BrowserViewMode) {
        _uiState.update {
            it.copy(
                viewMode = mode,
                desktopMode = mode == com.example.model.BrowserViewMode.DESKTOP
            )
        }
        persistSettings()
    }

    fun toggleDesktopMode() {
        _uiState.update { state ->
            val nextMode = if (state.viewMode == com.example.model.BrowserViewMode.DESKTOP) {
                com.example.model.BrowserViewMode.MOBILE
            } else {
                com.example.model.BrowserViewMode.DESKTOP
            }
            state.copy(
                viewMode = nextMode,
                desktopMode = nextMode == com.example.model.BrowserViewMode.DESKTOP
            )
        }
        persistSettings()
    }

    fun setDesktopMode(enabled: Boolean) {
        val nextMode = if (enabled) com.example.model.BrowserViewMode.DESKTOP else com.example.model.BrowserViewMode.MOBILE
        _uiState.update {
            it.copy(
                viewMode = nextMode,
                desktopMode = enabled
            )
        }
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
        adBlockModifiedInSession = true
        com.example.blocker.ContentBlockerEngine.setAdBlockerEnabled(enabled)
        _uiState.update { it.copy(adBlockEnabled = enabled) }
        persistSettings()
    }

    fun syncAdBlockFromEngineOnStartup() {
        if (adBlockModifiedInSession) return
        if (com.example.blocker.ContentBlockerEngine.hasPersistedAdBlockerEnabled()) {
            val engineEnabled = com.example.blocker.ContentBlockerEngine.state.value.adBlockerEnabled
            if (_uiState.value.adBlockEnabled != engineEnabled) {
                _uiState.update { it.copy(adBlockEnabled = engineEnabled) }
                persistSettings()
            }
        } else {
            com.example.blocker.ContentBlockerEngine.setAdBlockerEnabled(_uiState.value.adBlockEnabled)
        }
    }

    fun setForceDarkWeb(enabled: Boolean) {
        _uiState.update {
            it.copy(
                forceDarkWeb = enabled,
                webpageThemeOverrides = emptyMap()
            )
        }
        persistSettings()
    }

    fun updateWebpageNativeTheme(tabId: String, isNativeDark: Boolean) {
        if (tabId.isBlank()) return
        _uiState.update { state ->
            if (state.webpageNativeDarkByTab[tabId] == isNativeDark) {
                state
            } else {
                state.copy(webpageNativeDarkByTab = state.webpageNativeDarkByTab + (tabId to isNativeDark))
            }
        }
    }

    fun toggleActiveWebpageTheme(): Boolean {
        var resultingIsDark = false
        _uiState.update { state ->
            if (!state.isViewingWeb) {
                val nextForceDark = !state.forceDarkWeb
                resultingIsDark = nextForceDark
                return@update state.copy(
                    forceDarkWeb = nextForceDark,
                    webpageThemeOverrides = emptyMap()
                )
            }
            val targetDark = !state.effectiveWebpageIsDark
            resultingIsDark = targetDark
            val autoIsDark = state.forceDarkWeb || state.activeWebpageNativeIsDark
            val nextOverride = when {
                targetDark == autoIsDark -> WebpageThemeOverride.AUTO
                targetDark -> WebpageThemeOverride.FORCE_DARK
                else -> WebpageThemeOverride.FORCE_LIGHT
            }
            val nextOverrides = if (nextOverride == WebpageThemeOverride.AUTO) {
                state.webpageThemeOverrides - state.activeTabId
            } else {
                state.webpageThemeOverrides + (state.activeTabId to nextOverride)
            }
            state.copy(webpageThemeOverrides = nextOverrides)
        }
        if (!_uiState.value.isViewingWeb) {
            persistSettings()
        }
        return resultingIsDark
    }

    fun setSiteThemeColorBarEnabled(enabled: Boolean) {
        _uiState.update { it.copy(siteThemeColorBarEnabled = enabled) }
        persistSettings()
    }

    fun setShowTabPreviews(enabled: Boolean) {
        _uiState.update { it.copy(showTabPreviews = enabled) }
        persistSettings()
    }

    private fun applyMatchedWallpaperTheme(state: BrowserUiState, wallpaper: HomeWallpaperItem): BrowserUiState {
        val matchedGradient = com.example.ui.theme.findClosestGradientPreset(wallpaper.dominantColorHex)
        val matchedColor = com.example.ui.theme.findClosestNormalColorPreset(wallpaper.dominantColorHex)
        return state.copy(
            uiGradientEnabled = true,
            uiGradientId = matchedGradient.id,
            customPrimaryHex = matchedColor.colorHex
        )
    }

    fun setHomeWallpaperEnabled(enabled: Boolean) {
        _uiState.update { state ->
            val targetId = if (enabled) {
                state.selectedHomeWallpaperId
                    ?: state.homeWallpapers.firstOrNull()?.id
                    ?: HomeWallpaperStore.BUILT_IN_WALLPAPERS.firstOrNull()?.id
            } else {
                state.selectedHomeWallpaperId
            }
            val next = state.copy(
                homeWallpaperEnabled = enabled && targetId != null,
                selectedHomeWallpaperId = targetId
            )
            if (enabled && targetId != null) {
                val wp = state.homeWallpapers.firstOrNull { it.id == targetId }
                    ?: HomeWallpaperStore.findBuiltIn(targetId)
                if (wp != null) applyMatchedWallpaperTheme(next, wp) else next
            } else {
                next
            }
        }
        persistSettings()
    }

    fun selectHomeWallpaper(wallpaperId: String?) {
        _uiState.update { state ->
            if (wallpaperId.isNullOrBlank()) {
                state.copy(
                    homeWallpaperEnabled = false,
                    selectedHomeWallpaperId = null
                )
            } else {
                val targetWallpaper = state.homeWallpapers.firstOrNull { it.id == wallpaperId }
                    ?: HomeWallpaperStore.findBuiltIn(wallpaperId)
                if (targetWallpaper == null) {
                    state
                } else {
                    applyMatchedWallpaperTheme(
                        state.copy(
                            homeWallpaperEnabled = true,
                            selectedHomeWallpaperId = wallpaperId
                        ),
                        targetWallpaper
                    )
                }
            }
        }
        persistSettings()
    }

    fun importHomeWallpaper(
        context: Context,
        uri: Uri,
        onComplete: (Result<HomeWallpaperItem>) -> Unit = {}
    ) {
        val appCtx = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            val result = HomeWallpaperStore.importWallpaperFromUri(appCtx, uri)
            result.onSuccess { item ->
                HomeWallpaperStore.getOrLoadWallpaperBitmapSync(appCtx, item, maxDimension = 1600)
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { item ->
                    _uiState.update { state ->
                        val updated = HomeWallpaperStore.sortWallpapersWithPinnedFirst(
                            listOf(item) + state.homeWallpapers.filterNot { it.id == item.id }
                        )
                        applyMatchedWallpaperTheme(
                            state.copy(
                                homeWallpapers = updated,
                                selectedHomeWallpaperId = item.id,
                                homeWallpaperEnabled = true
                            ),
                            item
                        )
                    }
                    persistSettings()
                }
                onComplete(result)
            }
        }
    }

    fun togglePinHomeWallpaper(wallpaperId: String) {
        _uiState.update { state ->
            val updated = HomeWallpaperStore.sortWallpapersWithPinnedFirst(
                state.homeWallpapers.map { item ->
                    if (item.id == wallpaperId) item.copy(isPinned = !item.isPinned) else item
                }
            )
            state.copy(homeWallpapers = updated)
        }
        persistSettings()
    }

    fun deleteHomeWallpaper(context: Context, wallpaperId: String) {
        val target = _uiState.value.homeWallpapers.firstOrNull { it.id == wallpaperId } ?: return
        val appCtx = context.applicationContext
        _uiState.update { state ->
            val remaining = state.homeWallpapers.filterNot { it.id == wallpaperId }
            val nextSelectedId = if (state.selectedHomeWallpaperId == wallpaperId) {
                null
            } else {
                state.selectedHomeWallpaperId
            }
            state.copy(
                homeWallpapers = remaining,
                selectedHomeWallpaperId = nextSelectedId,
                homeWallpaperEnabled = state.homeWallpaperEnabled && nextSelectedId != null
            )
        }
        persistSettings()
        viewModelScope.launch(Dispatchers.IO) {
            HomeWallpaperStore.deleteWallpaperFile(appCtx, target)
        }
    }

    fun clearActiveHomeWallpaper() {
        _uiState.update {
            it.copy(
                homeWallpaperEnabled = false,
                selectedHomeWallpaperId = null
            )
        }
        persistSettings()
    }

    fun setTextZoomPercent(percent: Int) {
        _uiState.update { it.copy(textZoomPercent = percent.coerceIn(70, 150)) }
        persistSettings()
    }

    fun setWebZoomPercent(percent: Int) {
        _uiState.update { it.copy(webZoomPercent = percent.coerceIn(70, 150)) }
        persistSettings()
    }

    fun zoomInWebPage() {
        setWebZoomPercent((_uiState.value.webZoomPercent + 5).coerceAtMost(150))
    }

    fun zoomOutWebPage() {
        setWebZoomPercent((_uiState.value.webZoomPercent - 5).coerceAtLeast(70))
    }

    fun resetWebZoom() {
        setWebZoomPercent(100)
    }

    fun setPinchToZoomEnabled(enabled: Boolean) {
        _uiState.update { it.copy(pinchToZoomEnabled = enabled) }
        persistSettings()
    }

    fun setTextWrapEnabled(enabled: Boolean) {
        _uiState.update { it.copy(textWrapEnabled = enabled) }
        persistSettings()
    }

    fun requestZoomControls(show: Boolean = true) {
        _uiState.update { it.copy(zoomControlsRequested = show) }
    }

    fun setSaveLoginDetailsEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                saveLoginDetailsEnabled = enabled,
                pendingSaveLoginPrompt = if (enabled) it.pendingSaveLoginPrompt else null
            )
        }
        persistSettings()
    }

    fun setKeepWebsitesLoggedIn(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        _uiState.update { it.copy(keepWebsitesLoggedIn = true) }
        SystemWebViewEngine.ensurePersistentCookiesEnabled(acceptCookies = true)
        SystemWebViewEngine.flushCookies()
        persistSettings()
    }

    fun matchingSavedLoginsForUrl(url: String): List<SavedLoginEntry> {
        val state = _uiState.value
        if (state.isIncognitoMode) return emptyList()
        if (SavedLoginStore.isInitialized()) {
            return SavedLoginStore.getLoginsForUrl(url)
        }
        return state.savedLogins.filter { SavedLoginStore.domainsMatch(it.domain, url) }
    }

    fun onLoginCredentialsSubmitted(url: String, username: String, password: String) {
        val state = _uiState.value
        if (state.isIncognitoMode || !state.saveLoginDetailsEnabled) return
        val cleanUser = username.trim()
        if (cleanUser.isEmpty() || password.isEmpty()) return
        val domain = SavedLoginStore.normalizeLoginDomain(url)
        if (domain.isEmpty()) return

        val blocked = if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.isNeverSaveSite(url)
        } else {
            val reg = SavedLoginStore.registrableDomain(url)
            domain in state.neverSaveDomains || reg in state.neverSaveDomains
        }
        if (blocked) return

        val existing = if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.findMatchingEntry(url, cleanUser)
        } else {
            state.savedLogins.firstOrNull {
                SavedLoginStore.domainsMatch(it.domain, domain) && it.username.equals(cleanUser, ignoreCase = true)
            }
        }
        if (existing != null && existing.password == password) {
            if (state.keepWebsitesLoggedIn) {
                SystemWebViewEngine.flushCookies()
            }
            return
        }

        _uiState.update {
            it.copy(
                pendingSaveLoginPrompt = PendingSaveLoginPrompt(
                    id = UUID.randomUUID().toString(),
                    domain = domain,
                    originUrl = url.trim().ifBlank { "https://$domain" },
                    username = cleanUser,
                    password = password,
                    isUpdate = existing != null
                )
            )
        }
        if (state.keepWebsitesLoggedIn) {
            SystemWebViewEngine.flushCookies(force = true)
        }
    }

    fun confirmSaveLoginPrompt(editedUsername: String? = null, editedPassword: String? = null) {
        val prompt = _uiState.value.pendingSaveLoginPrompt ?: return
        val finalUser = (editedUsername ?: prompt.username).trim()
        val finalPass = editedPassword ?: prompt.password
        if (finalUser.isEmpty() || finalPass.isEmpty()) {
            _uiState.update { it.copy(pendingSaveLoginPrompt = null) }
            return
        }
        val nextList = if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.saveLogin(
                originUrl = prompt.originUrl,
                username = finalUser,
                password = finalPass,
                sync = true
            )
            SavedLoginStore.getAllLogins()
        } else {
            val nowTs = System.currentTimeMillis()
            val cur = _uiState.value.savedLogins
            val existing = cur.firstOrNull {
                SavedLoginStore.domainsMatch(it.domain, prompt.domain) && it.username.equals(finalUser, ignoreCase = true)
            }
            val saved = existing?.copy(
                domain = prompt.domain,
                originUrl = prompt.originUrl,
                username = finalUser,
                password = finalPass,
                updatedAtMillis = nowTs
            ) ?: SavedLoginEntry(
                id = UUID.randomUUID().toString(),
                domain = prompt.domain,
                originUrl = prompt.originUrl,
                username = finalUser,
                password = finalPass,
                updatedAtMillis = nowTs
            )
            listOf(saved) + cur.filterNot { it.id == saved.id }
        }
        val nextNever = if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.getNeverSaveDomains()
        } else {
            _uiState.value.neverSaveDomains - prompt.domain - SavedLoginStore.registrableDomain(prompt.domain)
        }
        _uiState.update {
            it.copy(
                savedLogins = nextList,
                neverSaveDomains = nextNever,
                pendingSaveLoginPrompt = null
            )
        }
    }

    fun dismissSaveLoginPrompt(neverForThisSite: Boolean = false) {
        val prompt = _uiState.value.pendingSaveLoginPrompt
        if (neverForThisSite && prompt != null) {
            if (SavedLoginStore.isInitialized()) {
                SavedLoginStore.addNeverSaveSite(prompt.originUrl, sync = true)
            }
            val reg = SavedLoginStore.registrableDomain(prompt.originUrl).ifBlank { prompt.domain }
            _uiState.update { state ->
                val updatedNever = if (SavedLoginStore.isInitialized()) {
                    SavedLoginStore.getNeverSaveDomains()
                } else {
                    state.neverSaveDomains + reg
                }
                state.copy(
                    neverSaveDomains = updatedNever,
                    pendingSaveLoginPrompt = null
                )
            }
        } else {
            _uiState.update { it.copy(pendingSaveLoginPrompt = null) }
        }
    }

    fun deleteSavedLogin(id: String) {
        val next = if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.deleteLogin(id, sync = true)
        } else {
            _uiState.value.savedLogins.filterNot { it.id == id }
        }
        _uiState.update { it.copy(savedLogins = next) }
    }

    fun clearAllSavedLogins() {
        if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.clearAllLogins(sync = true)
        }
        _uiState.update { it.copy(savedLogins = emptyList(), pendingSaveLoginPrompt = null) }
    }

    fun clearNeverSaveDomains() {
        if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.clearNeverSaveSites(sync = true)
        }
        _uiState.update { it.copy(neverSaveDomains = emptySet()) }
    }

    fun saveAllStateOnExit(sync: Boolean = false) {
        val state = _uiState.value
        BrowserPreferencesStore.saveSettings(state, sync = sync)
        BrowserPreferencesStore.saveSpeedDials(state.speedDials, sync = sync)
        BrowserPreferencesStore.saveHomeFolders(
            speedDialFolders = state.speedDialFolders,
            homeBookmarkFolders = state.homeBookmarkFolders,
            homeRecentFolders = state.homeRecentFolders,
            sync = sync
        )
        BrowserPreferencesStore.saveHomeBookmarkOrder(state.homeBookmarkOrder, sync = sync)
        BrowserPreferencesStore.saveHomeRecentOrder(state.homeRecentOrder, sync = sync)
        BrowserPreferencesStore.saveNormalTabs(
            tabs = state.tabs,
            activeTabId = if (!state.isIncognitoMode) state.activeTabId else null,
            sync = sync
        )
        SearchSettingsStore.setSuggestionsEnabled(state.searchSuggestionsEnabled, sync = sync)
        CustomDnsStore.saveDnsEnabled(state.dnsEnabled, sync = sync)
        CustomDnsStore.saveProvider(state.dnsProvider, sync = sync)
        CustomDnsStore.saveActiveCustomId(state.activeCustomDnsId, sync = sync)
        com.example.proxy.ProxyStore.saveEnabled(state.proxyEnabled, sync = sync)
        com.example.proxy.ProxyStore.saveActiveId(state.activeProxyId, sync = sync)
        com.example.proxy.ProxyStore.saveGlobalBypassRules(state.proxyBypassRules, sync = sync)
        com.example.proxy.ProxyStore.saveRouteDownloads(state.proxyRouteDownloads, sync = sync)
        com.example.proxy.ProxyStore.saveRouteSuggestions(state.proxyRouteSuggestions, sync = sync)
        com.example.proxy.ProxyStore.saveDirectFallback(state.proxyDirectFallback, sync = sync)
        com.example.proxy.ProxyStore.saveIncognitoOnly(state.proxyIncognitoOnly, sync = sync)
        com.example.blocker.ContentBlockerEngine.setAdBlockerEnabled(state.adBlockEnabled, sync = sync)
        if (SavedLoginStore.isInitialized()) {
            SavedLoginStore.flush(sync = sync)
        }
        if (state.keepWebsitesLoggedIn) {
            SystemWebViewEngine.flushCookies()
        }
    }

    fun setSmartCacheEnabled(enabled: Boolean) {
        _uiState.update {
            it.copy(
                smartCacheEnabled = enabled,
                lastCacheCleanupMessage = null
            )
        }
        if (!enabled) {
            appContextRef?.let { ctx ->
                viewModelScope.launch(Dispatchers.IO) {
                    com.example.webview.SmartCacheManager.trimAllTabsToMinimalPreviousCache(ctx)
                    refreshSmartCacheStatsInternal(ctx)
                }
            }
        } else {
            refreshSmartCacheStats()
        }
        persistSettings()
    }

    fun setClearUnnecessaryCacheOnExit(enabled: Boolean) {
        _uiState.update { it.copy(clearUnnecessaryCacheOnExit = enabled) }
        persistSettings()
    }

    fun setAutoCleanCache24hEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoCleanCache24hEnabled = enabled) }
        persistSettings()
    }

    fun setAutoCleanCache7dEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoCleanCache7dEnabled = enabled) }
        persistSettings()
    }

    fun setAutoCleanCache14dEnabled(enabled: Boolean) {
        _uiState.update { it.copy(autoCleanCache14dEnabled = enabled) }
        persistSettings()
    }

    fun runForegroundScheduledCacheCleanupIfDue() {
        if (!isAppInForeground) return
        val ctx = appContextRef ?: return
        val state = _uiState.value
        if (!state.autoCleanCache24hEnabled &&
            !state.autoCleanCache7dEnabled &&
            !state.autoCleanCache14dEnabled
        ) {
            return
        }
        val activeIds = activeNormalWebTabIds(state)
        val retainSmart = state.sessionRestoreMode != SessionRestoreMode.START_CLEAN_HOME
        val nowMs = clockMsProvider()
        viewModelScope.launch(Dispatchers.IO) {
            if (!isAppInForeground) return@launch
            val report = com.example.webview.SmartCacheManager.runForegroundTieredCleanupIfDue(
                context = ctx,
                activeNormalTabIds = activeIds,
                retainActiveSmartCache = retainSmart,
                smartCacheEnabled = state.smartCacheEnabled,
                enable24h = state.autoCleanCache24hEnabled,
                enable7d = state.autoCleanCache7dEnabled,
                enable14d = state.autoCleanCache14dEnabled,
                nowMs = nowMs,
                onPruneUnsavedSites = { pruneUnsavedSiteSettingsAndStorage(_uiState.value) }
            )
            if (report != null) {
                val stats = com.example.webview.SmartCacheManager.inspectStats(ctx, activeIds)
                _uiState.update {
                    it.copy(
                        smartCacheStats = stats,
                        visitedDomains = SiteSettingsStore.getVisitedDomains()
                    )
                }
            }
        }
    }

    fun refreshSmartCacheStats() {
        val ctx = appContextRef ?: return
        viewModelScope.launch(Dispatchers.IO) {
            refreshSmartCacheStatsInternal(ctx)
        }
    }

    private fun activeNormalWebTabIds(state: BrowserUiState = _uiState.value): Set<String> =
        state.tabs
            .asSequence()
            .filter { !it.isHome && !it.isIncognito && it.url.isNotBlank() }
            .map { it.id }
            .toSet()

    private fun refreshSmartCacheStatsInternal(ctx: Context) {
        val stats = com.example.webview.SmartCacheManager.inspectStats(
            context = ctx,
            activeNormalTabIds = activeNormalWebTabIds()
        )
        _uiState.update { it.copy(smartCacheStats = stats) }
    }

    private fun savedBookmarkAndSpeedDialHosts(state: BrowserUiState = _uiState.value): Set<String> = buildSet {
        state.bookmarks.forEach { bookmark ->
            val host = SiteSettingsStore.normalizeHost(bookmark.url)
            if (host.isNotBlank() && host.contains('.')) add(host)
        }
        state.speedDials.forEach { dial ->
            val host = SiteSettingsStore.normalizeHost(dial.url)
            if (host.isNotBlank() && host.contains('.')) add(host)
        }
    }

    private fun pruneUnsavedSiteSettingsAndStorage(state: BrowserUiState = _uiState.value): Int {
        val removedHosts = SiteSettingsStore.pruneToSavedHosts(
            keepHosts = savedBookmarkAndSpeedDialHosts(state),
            clearRulesToo = true
        )
        removedHosts.forEach { domain ->
            clearOriginWebDataForDomain(domain)
        }
        if (removedHosts.isNotEmpty()) {
            val remaining = SiteSettingsStore.getVisitedDomains()
            _uiState.update {
                it.copy(
                    visitedDomains = remaining,
                    siteRulesVersion = it.siteRulesVersion + 1
                )
            }
        }
        return removedHosts.size
    }

    fun cleanUnnecessaryCacheNow(deepClean: Boolean = false) {
        val ctx = appContextRef ?: return
        val state = _uiState.value
        val activeIds = activeNormalWebTabIds(state)
        val maxPagesPerTab = if (state.smartCacheEnabled) {
            com.example.webview.SmartCacheManager.MAX_WINDOW_PAGES
        } else {
            com.example.webview.SmartCacheManager.MINIMAL_WINDOW_PAGES
        }
        viewModelScope.launch(Dispatchers.IO) {
            val report = com.example.webview.SmartCacheManager.cleanUnnecessaryCacheOnExit(
                context = ctx,
                activeNormalTabIds = activeIds,
                retainActiveSmartCache = true,
                clearUnnecessarySystemCache = true,
                maxPagesPerTab = maxPagesPerTab,
                deepClean = deepClean
            )
            val clearedUnsavedSites = pruneUnsavedSiteSettingsAndStorage(_uiState.value)
            val stats = com.example.webview.SmartCacheManager.inspectStats(ctx, activeIds)
            val freedLabel = formatSmartBytes(report.freedBytes)
            val pagesLabel = if (state.smartCacheEnabled) "smart pages" else "cached pages"
            val modeLabel = if (report.isDeepClean) "Deep Clean" else "Smart Clean"
            val sitesSuffix = if (clearedUnsavedSites > 0) " • Cleared $clearedUnsavedSites unsaved site(s)" else ""
            val msg = if (report.deletedFiles > 0) {
                "$modeLabel removed ${report.deletedFiles} files ($freedLabel)$sitesSuffix • Kept ${report.retainedPages} $pagesLabel"
            } else if (clearedUnsavedSites > 0) {
                "$modeLabel cleared $clearedUnsavedSites unsaved site(s) • Keeping ${report.retainedPages} $pagesLabel"
            } else {
                "$modeLabel: already clean • Keeping ${report.retainedPages} $pagesLabel"
            }
            _uiState.update {
                it.copy(
                    smartCacheStats = stats,
                    visitedDomains = SiteSettingsStore.getVisitedDomains(),
                    lastCacheCleanupMessage = msg
                )
            }
        }
    }

    fun deepCleanCacheNow() {
        cleanUnnecessaryCacheNow(deepClean = true)
    }

    @Volatile
    private var exitShutdownDone: Boolean = false

    fun cleanupCacheOnExit(sync: Boolean = true) {
        if (exitShutdownDone) return
        saveAllStateOnExit(sync = sync)
        val ctx = appContextRef ?: return
        val state = _uiState.value
        if (!state.clearUnnecessaryCacheOnExit && state.smartCacheEnabled) return
        val activeIds = activeNormalWebTabIds(state)
        val retainSmart = state.sessionRestoreMode != SessionRestoreMode.START_CLEAN_HOME
        val maxPagesPerTab = if (state.smartCacheEnabled) {
            com.example.webview.SmartCacheManager.MAX_WINDOW_PAGES
        } else {
            com.example.webview.SmartCacheManager.MINIMAL_WINDOW_PAGES
        }
        val action = {
            runCatching {
                com.example.webview.SmartCacheManager.cleanUnnecessaryCacheOnExit(
                    context = ctx,
                    activeNormalTabIds = activeIds,
                    retainActiveSmartCache = retainSmart,
                    clearUnnecessarySystemCache = state.clearUnnecessaryCacheOnExit,
                    maxPagesPerTab = maxPagesPerTab
                )
                pruneUnsavedSiteSettingsAndStorage(state)
                if (state.sessionRestoreMode == SessionRestoreMode.START_CLEAN_HOME) {
                    com.example.webview.WebViewTabStateStore.clearAllStates(ctx)
                } else {
                    com.example.webview.WebViewTabStateStore.retainOnlyTabs(ctx, activeIds)
                }
            }
            Unit
        }
        if (sync) {
            action()
        } else {
            viewModelScope.launch(Dispatchers.IO) { action() }
        }
    }

    fun shutdownAppCompletely() {
        val preClearState = _uiState.value
        val ctx = appContextRef
        val nowMs = clockMsProvider()
        val backupCfg = preClearState.autoBackupConfig
        val shouldRunBackup = ctx != null &&
            com.example.data.AutoBackupManager.shouldRunAutoBackup(backupCfg, nowMs, isAppExit = true)
        val savedLoginsSnapshot = if (shouldRunBackup && SavedLoginStore.isInitialized()) {
            SavedLoginStore.getAllLogins()
        } else {
            emptyList()
        }
        val neverSaveSnapshot = if (shouldRunBackup && SavedLoginStore.isInitialized()) {
            SavedLoginStore.getNeverSaveDomains()
        } else {
            emptySet()
        }

        val pausedFallback = mutableListOf<DownloadItem>()
        _uiState.update { state ->
            val updatedDownloads = state.downloadItems.map { item ->
                if (!item.isCompleted && (item.isDownloading || item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED)) {
                    item.copy(
                        isDownloading = false,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.PAUSED
                    ).also { pausedFallback.add(it) }
                } else {
                    item
                }
            }
            state.copy(
                showMenuSheet = false,
                isPlayingWebVideo = false,
                playingMediaByTab = emptyMap(),
                downloadItems = updatedDownloads
            )
        }
        BackgroundYouTubeMediaHost.shutdownEverything(ctx)
        tabFreezeTickerJob?.cancel()
        tabFreezeTickerJob = null
        hasPendingScrollPersist = false
        scrollPersistJob?.cancel()
        scrollPersistJob = null

        val exitClearSelection = preClearState.clearDataOnExitSelection
        if (exitClearSelection.hasAnySelection) {
            clearSelectedBrowsingData(
                selection = exitClearSelection,
                runSyncForExit = true,
                skipDbDiskAndPrefs = true
            )
        }

        val postClearState = _uiState.value
        val mgr = downloadManager
        downloadManager = null
        val runSmartCacheCleanup = ctx != null &&
            !exitClearSelection.cache &&
            (postClearState.clearUnnecessaryCacheOnExit || !postClearState.smartCacheEnabled)
        val activeIds = activeNormalWebTabIds(postClearState)
        val retainSmart = postClearState.sessionRestoreMode != SessionRestoreMode.START_CLEAN_HOME
        val maxPagesPerTab = if (postClearState.smartCacheEnabled) {
            com.example.webview.SmartCacheManager.MAX_WINDOW_PAGES
        } else {
            com.example.webview.SmartCacheManager.MINIMAL_WINDOW_PAGES
        }

        runCatching {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1_500L) {
                    val jobs = mutableListOf<Job>()
                    // 1. Auto-backup using pre-clear snapshot (runs in parallel with state save & cleanup)
                    if (shouldRunBackup && ctx != null) {
                        jobs += launch {
                            runCatching {
                                com.example.data.AutoBackupManager.runAutoBackupNow(
                                    context = ctx,
                                    uiState = preClearState,
                                    savedLogins = savedLoginsSnapshot,
                                    neverSaveDomains = neverSaveSnapshot,
                                    configOverride = backupCfg,
                                    skipIfRecentAtNowMs = nowMs,
                                    skipIfUnchanged = true
                                )
                            }
                        }
                    }
                    // 2. Persist final post-clear settings, tabs, menus & stores ONCE synchronously
                    jobs += launch {
                        runCatching {
                            saveAllStateOnExit(sync = true)
                        }
                    }
                    // 3. DB & disk clears for Clear Data on Exit
                    if (exitClearSelection.downloads || exitClearSelection.history || exitClearSelection.cache) {
                        jobs += launch {
                            runCatching {
                                if (exitClearSelection.downloads) {
                                    if (mgr != null) {
                                        mgr.clearAll(deleteCompletedFiles = true)
                                    } else {
                                        downloadRepository?.deleteAll()
                                    }
                                }
                                if (exitClearSelection.history) {
                                    historyRepository?.clearAll()
                                }
                                if (exitClearSelection.cache && ctx != null) {
                                    com.example.webview.SmartCacheManager.clearAllSmartCache(ctx)
                                    com.example.webview.WebViewTabStateStore.clearAllStates(ctx)
                                }
                            }
                        }
                    }
                    // 4. Pause active downloads without nested runBlocking
                    if (mgr != null) {
                        jobs += launch {
                            runCatching { mgr.shutdownForAppExitSuspend() }
                        }
                    } else if (pausedFallback.isNotEmpty() && downloadRepository != null) {
                        jobs += launch {
                            runCatching {
                                pausedFallback.forEach { downloadRepository?.upsert(it) }
                            }
                        }
                    }
                    // 5. Smart cache trim on exit (skip when Clear Data on Exit already wiped smart cache)
                    if (runSmartCacheCleanup && ctx != null) {
                        jobs += launch {
                            runCatching {
                                com.example.webview.SmartCacheManager.cleanUnnecessaryCacheOnExit(
                                    context = ctx,
                                    activeNormalTabIds = activeIds,
                                    retainActiveSmartCache = retainSmart,
                                    clearUnnecessarySystemCache = postClearState.clearUnnecessaryCacheOnExit,
                                    maxPagesPerTab = maxPagesPerTab
                                )
                                pruneUnsavedSiteSettingsAndStorage(postClearState)
                                if (postClearState.sessionRestoreMode == SessionRestoreMode.START_CLEAN_HOME) {
                                    com.example.webview.WebViewTabStateStore.clearAllStates(ctx)
                                } else {
                                    com.example.webview.WebViewTabStateStore.retainOnlyTabs(ctx, activeIds)
                                }
                            }
                        }
                    }
                    jobs.forEach { it.join() }
                }
            }
        }
        mgr?.release()
        if (shouldRunBackup && ctx != null) {
            _uiState.update { it.copy(autoBackupConfig = com.example.data.AutoBackupManager.loadConfig()) }
        }
        ctx?.let { appCtx ->
            DownloadForegroundService.stop(appCtx)
            MediaPlaybackForegroundService.stop(appCtx, clearNotificationState = true)
        }
        exitShutdownDone = true
    }

    private fun formatSmartBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L)
        return when {
            b >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
            b >= 1024L -> "${b / 1024L} KB"
            else -> "$b B"
        }
    }

    fun toggleFullscreen() {
        _uiState.update { it.copy(isFullscreen = !it.isFullscreen) }
        persistSettings()
    }

    fun setFullscreen(enabled: Boolean) {
        if (_uiState.value.isFullscreen == enabled) return
        _uiState.update { it.copy(isFullscreen = enabled) }
        persistSettings()
    }

    fun requestFindInPage(show: Boolean = true) = _uiState.update { it.copy(findInPageRequested = show) }
    private fun syncActiveDnsResolverConfig() {
        val s = _uiState.value
        WebViewDnsResolver.updateActiveConfig(
            enabled = s.dnsEnabled,
            provider = s.dnsProvider,
            customDns = s.activeCustomDns
        )
    }

    fun loadPersistedDnsSettings() {
        if (dnsSettingsModifiedInSession || !CustomDnsStore.isInitialized()) return
        val savedServers = CustomDnsStore.loadCustomServers()
        val savedActiveId = CustomDnsStore.loadActiveCustomId()?.takeIf { id ->
            savedServers.any { it.id == id }
        }
        val savedProvider = CustomDnsStore.loadProvider()
        val savedEnabled = CustomDnsStore.loadDnsEnabled()
        WebViewDnsResolver.clearCache()
        _uiState.update {
            it.copy(
                dnsEnabled = savedEnabled,
                dnsProvider = savedProvider,
                customDnsServers = savedServers,
                activeCustomDnsId = savedActiveId
            )
        }
        syncActiveDnsResolverConfig()
    }

    fun setDnsEnabled(enabled: Boolean) {
        dnsSettingsModifiedInSession = true
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveDnsEnabled(enabled)
        _uiState.update { it.copy(dnsEnabled = enabled) }
        syncActiveDnsResolverConfig()
    }

    fun setDnsProvider(provider: DnsProvider) {
        dnsSettingsModifiedInSession = true
        val effective = if (provider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE else provider
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveProvider(effective)
        CustomDnsStore.saveActiveCustomId(null)
        _uiState.update { it.copy(dnsProvider = effective, activeCustomDnsId = null) }
        syncActiveDnsResolverConfig()
    }

    fun addCustomDns(name: String, address: String, forceDoh: Boolean? = null): Result<CustomDnsServer> {
        dnsSettingsModifiedInSession = true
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
        syncActiveDnsResolverConfig()
        return Result.success(finalServer)
    }

    fun selectCustomDns(id: String) {
        val exists = _uiState.value.customDnsServers.any { it.id == id }
        if (!exists) return
        dnsSettingsModifiedInSession = true
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveActiveCustomId(id)
        _uiState.update { it.copy(activeCustomDnsId = id) }
        syncActiveDnsResolverConfig()
    }

    fun updateCustomDns(
        id: String,
        name: String,
        address: String,
        forceDoh: Boolean? = null
    ): Result<CustomDnsServer> {
        val parsed = CustomDnsValidator.parseAndValidate(name, address, forceDoh)
        val validated = parsed.getOrElse { return Result.failure(it) }
        val existing = _uiState.value.customDnsServers.firstOrNull { it.id == id }
            ?: return Result.failure(IllegalArgumentException("Custom DNS entry not found"))
        dnsSettingsModifiedInSession = true
        val updatedEntry = validated.copy(
            id = existing.id,
            name = if (name.isNotBlank()) validated.name else validated.address,
            createdAtMillis = existing.createdAtMillis
        )
        WebViewDnsResolver.clearCache()
        _uiState.update { state ->
            val updatedList = state.customDnsServers.map { if (it.id == id) updatedEntry else it }
            CustomDnsStore.saveCustomServers(updatedList)
            state.copy(customDnsServers = updatedList)
        }
        syncActiveDnsResolverConfig()
        return Result.success(updatedEntry)
    }

    fun removeCustomDns(id: String) {
        dnsSettingsModifiedInSession = true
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
        syncActiveDnsResolverConfig()
    }

    private fun syncActiveProxyConfig() {
        val s = _uiState.value
        com.example.proxy.ProxyManager.updateActiveSettings(
            com.example.proxy.ProxySettings(
                enabled = s.proxyEnabled,
                servers = s.proxyServers,
                activeProxyId = s.activeProxyId,
                globalBypassRules = s.proxyBypassRules,
                routeDownloads = s.proxyRouteDownloads,
                routeSuggestions = s.proxyRouteSuggestions,
                directFallback = s.proxyDirectFallback,
                incognitoOnly = s.proxyIncognitoOnly
            )
        )
    }

    fun loadPersistedProxySettings() {
        if (proxySettingsModifiedInSession || !com.example.proxy.ProxyStore.isInitialized()) return
        val saved = com.example.proxy.ProxyStore.loadSettings()
        _uiState.update {
            it.copy(
                proxyEnabled = saved.enabled,
                proxyServers = saved.servers,
                activeProxyId = saved.activeProxyId,
                proxyBypassRules = saved.globalBypassRules,
                proxyRouteDownloads = saved.routeDownloads,
                proxyRouteSuggestions = saved.routeSuggestions,
                proxyDirectFallback = saved.directFallback,
                proxyIncognitoOnly = saved.incognitoOnly
            )
        }
        syncActiveProxyConfig()
    }

    fun setProxyEnabled(enabled: Boolean) {
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveEnabled(enabled)
        _uiState.update { it.copy(proxyEnabled = enabled) }
        syncActiveProxyConfig()
    }

    fun selectProxy(id: String) {
        val exists = _uiState.value.proxyServers.any { it.id == id }
        if (!exists) return
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveActiveId(id)
        _uiState.update { it.copy(activeProxyId = id) }
        syncActiveProxyConfig()
    }

    fun addProxy(
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String = "",
        password: String = "",
        bypassRules: String = ""
    ): Result<com.example.proxy.ProxyServer> {
        val parsed = com.example.proxy.ProxyValidator.parseAndValidate(
            name = name,
            type = type,
            host = host,
            portText = portText,
            username = username,
            password = password,
            bypassRules = bypassRules
        )
        val newServer = parsed.getOrElse { return Result.failure(it) }
        proxySettingsModifiedInSession = true
        _uiState.update { state ->
            val updatedList = listOf(newServer) + state.proxyServers
            com.example.proxy.ProxyStore.saveServers(updatedList)
            com.example.proxy.ProxyStore.saveActiveId(newServer.id)
            com.example.proxy.ProxyStore.saveEnabled(true)
            state.copy(
                proxyEnabled = true,
                proxyServers = updatedList,
                activeProxyId = newServer.id
            )
        }
        syncActiveProxyConfig()
        return Result.success(newServer)
    }

    fun updateProxy(
        id: String,
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String = "",
        password: String = "",
        bypassRules: String = ""
    ): Result<com.example.proxy.ProxyServer> {
        val parsed = com.example.proxy.ProxyValidator.parseAndValidate(
            name = name,
            type = type,
            host = host,
            portText = portText,
            username = username,
            password = password,
            bypassRules = bypassRules
        )
        val validated = parsed.getOrElse { return Result.failure(it) }
        val existing = _uiState.value.proxyServers.firstOrNull { it.id == id }
            ?: return Result.failure(IllegalArgumentException("Proxy entry not found"))
        proxySettingsModifiedInSession = true
        val updatedEntry = validated.copy(
            id = existing.id,
            createdAtMillis = existing.createdAtMillis
        )
        _uiState.update { state ->
            val updatedList = state.proxyServers.map { if (it.id == id) updatedEntry else it }
            com.example.proxy.ProxyStore.saveServers(updatedList)
            state.copy(proxyServers = updatedList)
        }
        syncActiveProxyConfig()
        return Result.success(updatedEntry)
    }

    fun removeProxy(id: String) {
        proxySettingsModifiedInSession = true
        _uiState.update { state ->
            val updated = state.proxyServers.filterNot { it.id == id }
            val nextActive = if (state.activeProxyId == id) null else state.activeProxyId
            val nextEnabled = if (nextActive == null && updated.isEmpty()) false else state.proxyEnabled
            com.example.proxy.ProxyStore.saveServers(updated)
            com.example.proxy.ProxyStore.saveActiveId(nextActive)
            com.example.proxy.ProxyStore.saveEnabled(nextEnabled)
            state.copy(
                proxyEnabled = nextEnabled,
                proxyServers = updated,
                activeProxyId = nextActive
            )
        }
        syncActiveProxyConfig()
    }

    fun setProxyBypassRules(rules: String) {
        proxySettingsModifiedInSession = true
        val normalized = com.example.proxy.ProxyValidator.normalizeBypassRules(rules)
        com.example.proxy.ProxyStore.saveGlobalBypassRules(normalized)
        _uiState.update { it.copy(proxyBypassRules = normalized) }
        syncActiveProxyConfig()
    }

    fun setProxyRouteDownloads(enabled: Boolean) {
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveRouteDownloads(enabled)
        _uiState.update { it.copy(proxyRouteDownloads = enabled) }
        syncActiveProxyConfig()
    }

    fun setProxyRouteSuggestions(enabled: Boolean) {
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveRouteSuggestions(enabled)
        _uiState.update { it.copy(proxyRouteSuggestions = enabled) }
        syncActiveProxyConfig()
    }

    fun setProxyDirectFallback(enabled: Boolean) {
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveDirectFallback(enabled)
        _uiState.update { it.copy(proxyDirectFallback = enabled) }
        syncActiveProxyConfig()
    }

    fun setProxyIncognitoOnly(enabled: Boolean) {
        proxySettingsModifiedInSession = true
        com.example.proxy.ProxyStore.saveIncognitoOnly(enabled)
        _uiState.update { it.copy(proxyIncognitoOnly = enabled) }
        syncActiveProxyConfig()
    }

    fun setSafeBrowsingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(safeBrowsingEnabled = enabled) }
        persistSettings()
    }

    fun setAppSecurityEnabled(enabled: Boolean) {
        com.example.security.AppSecurityGuard.isEnabled = enabled
        _uiState.update { it.copy(appSecurityEnabled = enabled) }
        persistSettings()
    }

    fun setHttpsOnlyMode(enabled: Boolean) {
        _uiState.update { it.copy(httpsOnlyMode = enabled) }
        persistSettings()
    }

    fun setAntiTrackingStrictEnabled(enabled: Boolean) {
        _uiState.update { it.copy(antiTrackingStrictEnabled = enabled) }
        persistSettings()
    }

    fun setDataSavingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(dataSavingEnabled = enabled) }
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
        SiteSettingsStore.clearVisitedDomains()
        com.example.blocker.ContentBlockerEngine.resetBlockedCounters()
        previewBitmapCache.clear()
        tabPreviewPageKeys.clear()
        _tabPreviews.value = emptyMap()
        _uiState.update {
            it.copy(
                historyItems = emptyList(),
                recentSearches = emptyList(),
                visitedDomains = SiteSettingsStore.getVisitedDomains(),
                adsBlockedCount = 0,
                dnsBlockedCount = 0,
                clearCacheTrigger = it.clearCacheTrigger + 1
            )
        }
        persistSettings()
        appContextRef?.let { ctx ->
            viewModelScope.launch(Dispatchers.IO) {
                com.example.webview.SmartCacheManager.clearAllSmartCache(ctx)
                com.example.webview.WebViewTabStateStore.clearAllStates(ctx)
                refreshSmartCacheStatsInternal(ctx)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            historyRepository?.clearAll()
        }
    }

    fun setClearDataOnExitSelection(selection: ClearDataSelection) {
        _uiState.update { state ->
            if (state.clearDataOnExitSelection == selection) state
            else state.copy(clearDataOnExitSelection = selection)
        }
        persistSettings()
    }

    fun clearSelectedBrowsingDataOnExit(sync: Boolean = true): ClearDataSelection {
        val selection = _uiState.value.clearDataOnExitSelection
        if (!selection.hasAnySelection) return selection
        clearSelectedBrowsingData(selection, runSyncForExit = sync)
        return selection
    }

    fun clearSelectedBrowsingData(
        selection: ClearDataSelection,
        runSyncForExit: Boolean = false,
        skipDbDiskAndPrefs: Boolean = false
    ) {
        if (!selection.hasAnySelection) return
        if (selection.cache) {
            previewBitmapCache.clear()
            tabPreviewPageKeys.clear()
            _tabPreviews.value = emptyMap()
        }
        if (selection.dnsCache) {
            WebViewDnsResolver.clearCache()
            com.example.blocker.ContentBlockerEngine.resetBlockedCounters()
        }
        if (selection.siteData) {
            SiteSettingsStore.clearVisitedDomains()
            runCatching {
                android.webkit.GeolocationPermissions.getInstance().clearAll()
            }
        }
        if (selection.localStorage) {
            runCatching {
                android.webkit.WebStorage.getInstance().deleteAllData()
            }
        }
        if (selection.cookies) {
            runCatching {
                val cm = android.webkit.CookieManager.getInstance()
                cm.removeAllCookies { cm.flush() }
                if (runSyncForExit && !skipDbDiskAndPrefs) cm.flush()
            }
        }
        if (selection.formData || selection.httpAuth) {
            appContextRef?.let { ctx ->
                runCatching {
                    @Suppress("DEPRECATION")
                    val webDb = android.webkit.WebViewDatabase.getInstance(ctx)
                    if (selection.formData) {
                        @Suppress("DEPRECATION")
                        webDb?.clearFormData()
                    }
                    if (selection.httpAuth) {
                        @Suppress("DEPRECATION")
                        webDb?.clearHttpAuthUsernamePassword()
                    }
                }
            }
        }
        if (!skipDbDiskAndPrefs && (selection.downloads || selection.history || selection.cache)) {
            val runDbAndDiskCleanup: suspend () -> Unit = {
                if (selection.downloads) {
                    val mgr = downloadManager
                    if (mgr != null) {
                        mgr.clearAll(deleteCompletedFiles = true)
                    } else {
                        downloadRepository?.deleteAll()
                    }
                }
                if (selection.history) {
                    historyRepository?.clearAll()
                }
                if (selection.cache) {
                    appContextRef?.let { ctx ->
                        com.example.webview.SmartCacheManager.clearAllSmartCache(ctx)
                        com.example.webview.WebViewTabStateStore.clearAllStates(ctx)
                        if (!runSyncForExit) {
                            refreshSmartCacheStatsInternal(ctx)
                        }
                    }
                }
            }
            if (runSyncForExit) {
                runCatching {
                    runBlocking(Dispatchers.IO) {
                        withTimeoutOrNull(1200L) {
                            runDbAndDiskCleanup()
                        }
                    }
                }
            } else {
                viewModelScope.launch(Dispatchers.IO) {
                    runDbAndDiskCleanup()
                }
            }
        }
        _uiState.update { state ->
            val nextSeq = (state.clearDataEvent?.first ?: 0) + 1
            val triggersWebViewClear = selection.history || selection.cache ||
                selection.cookies || selection.localStorage ||
                selection.formData || selection.httpAuth
            state.copy(
                historyItems = if (selection.history) emptyList() else state.historyItems,
                homeRecentFolders = if (selection.history) emptyList() else state.homeRecentFolders,
                homeRecentOrder = if (selection.history) emptyList() else state.homeRecentOrder,
                recentSearches = if (selection.recentSearches) emptyList() else state.recentSearches,
                downloadItems = if (selection.downloads) emptyList() else state.downloadItems,
                visitedDomains = if (selection.siteData) SiteSettingsStore.getVisitedDomains() else state.visitedDomains,
                adsBlockedCount = if (selection.dnsCache) 0 else state.adsBlockedCount,
                dnsBlockedCount = if (selection.dnsCache) 0 else state.dnsBlockedCount,
                clearDataEvent = if (!runSyncForExit && triggersWebViewClear) {
                    nextSeq to selection
                } else {
                    state.clearDataEvent
                }
            )
        }
        if (!skipDbDiskAndPrefs) {
            if (selection.history) {
                BrowserPreferencesStore.saveHomeRecentFolders(emptyList(), sync = runSyncForExit)
                BrowserPreferencesStore.saveHomeRecentOrder(emptyList(), sync = runSyncForExit)
            }
            if (runSyncForExit) {
                BrowserPreferencesStore.saveSettings(_uiState.value, sync = true)
            } else {
                persistSettings()
            }
        }
    }

    fun clearCookiesForDomain(domain: String, isIncognito: Boolean = false) {
        val cleanDomain = SiteSettingsStore.normalizeHost(domain)
        if (cleanDomain.isBlank()) return
        com.example.webview.SystemWebViewEngine.clearSiteDataForOrigin(
            domain = cleanDomain,
            isIncognito = isIncognito,
            clearCookies = true,
            clearStorage = false,
            clearGeolocation = false
        )
    }

    fun clearStorageForDomain(domain: String, isIncognito: Boolean = false) {
        val cleanDomain = SiteSettingsStore.normalizeHost(domain)
        if (cleanDomain.isBlank()) return
        com.example.webview.SystemWebViewEngine.clearSiteDataForOrigin(
            domain = cleanDomain,
            isIncognito = isIncognito,
            clearCookies = false,
            clearStorage = true,
            clearGeolocation = false
        )
    }

    fun resetSitePermissionsForDomain(domain: String) {
        val cleanDomain = SiteSettingsStore.normalizeHost(domain)
        if (cleanDomain.isBlank()) return
        updateSiteRule(cleanDomain) { rule ->
            rule.copy(
                cameraAllowed = null,
                micAllowed = null,
                locationAllowed = null,
                cookiesAllowed = null,
                thirdPartyCookiesAllowed = null,
                popupsAllowed = null,
                autoplayAllowed = null,
                protectedMediaAllowed = null,
                allowHttpFallback = null
            )
        }
        com.example.webview.SystemWebViewEngine.clearSiteDataForOrigin(
            domain = cleanDomain,
            isIncognito = false,
            clearCookies = false,
            clearStorage = false,
            clearGeolocation = true
        )
    }

    fun clearSiteDataForDomain(domain: String) {
        val cleanDomain = SiteSettingsStore.normalizeHost(domain)
        if (cleanDomain.isBlank()) return
        clearOriginWebDataForDomain(cleanDomain)
        SiteSettingsStore.removeVisitedDomain(cleanDomain)
        _uiState.update { it.copy(visitedDomains = SiteSettingsStore.getVisitedDomains()) }
    }

    fun clearAllSiteData() {
        val domains = (uiState.value.visitedDomains + SiteSettingsStore.getAllRules().map { it.domain }).distinct()
        domains.forEach { clearOriginWebDataForDomain(it) }
        runCatching {
            android.webkit.GeolocationPermissions.getInstance().clearAll()
        }
        runCatching {
            android.webkit.WebStorage.getInstance().deleteAllData()
        }
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            cm.removeAllCookies(null)
            cm.flush()
        }
        com.example.webview.SystemWebViewEngine.clearHttpsFallbackSession()
        SiteSettingsStore.clearVisitedDomains()
        _uiState.update { it.copy(visitedDomains = SiteSettingsStore.getVisitedDomains()) }
    }

    private fun clearOriginWebDataForDomain(cleanDomain: String) {
        com.example.webview.SystemWebViewEngine.clearSiteDataForOrigin(
            domain = cleanDomain,
            isIncognito = false,
            clearCookies = true,
            clearStorage = true,
            clearGeolocation = true
        )
    }

    fun resetAllSettings() {
        WebViewDnsResolver.clearCache()
        CustomDnsStore.saveProvider(DnsProvider.CLOUDFLARE)
        CustomDnsStore.saveActiveCustomId(null)
        SearchSettingsStore.setSuggestionsEnabled(true)
        suggestionJob?.cancel()
        activeSuggestionQuery = ""
        com.example.security.AppSecurityGuard.isEnabled = true
        _uiState.update {
            it.copy(
                themeMode = ThemeMode.SYSTEM,
                amoledMode = false,
                materialDesignUi = false,
                uiDesignTier = UiDesignTier.NORMAL,
                blurUiEnabled = false,
                floatingToolbarEnabled = false,
                pillAddressBarEnabled = false,
                floatingAddressBarEnabled = false,
                addressBarPosition = com.example.model.AddressBarPosition.TOP,
                narrowBarsEnabled = false,
                reduceAnimations = false,
                animationScale = 1f,
                lastActiveAnimationScale = 1f,
                animationType = AnimationType.NORMAL,
                defaultSearchEngine = "Google",
                searchSuggestionsEnabled = true,
                searchSuggestions = emptyList(),
                isLoadingSuggestions = false,
                uiGradientEnabled = false,
                uiGradientId = null,
                customPrimaryHex = null,
                homeWallpaperEnabled = false,
                showSpeedDialsOnHome = true,
                showBookmarksOnHome = true,
                showRecentOnHome = true,
                hideAddressBarOnScroll = false,
                hideToolbarOnScroll = false,
                areWebBarsVisible = true,
                desktopMode = false,
                viewMode = com.example.model.BrowserViewMode.MOBILE,
                javaScriptEnabled = true,
                blockThirdPartyCookies = false,
                adBlockEnabled = true,
                dnsEnabled = true,
                dnsProvider = DnsProvider.CLOUDFLARE,
                activeCustomDnsId = null,
                proxyEnabled = false,
                activeProxyId = null,
                proxyBypassRules = com.example.proxy.ProxySettings.DEFAULT_BYPASS_RULES,
                proxyRouteDownloads = true,
                proxyRouteSuggestions = true,
                proxyDirectFallback = false,
                proxyIncognitoOnly = false,
                safeBrowsingEnabled = true,
                httpsOnlyMode = true,
                antiTrackingStrictEnabled = false,
                forceDarkWeb = false,
                textZoomPercent = 100,
                webZoomPercent = 100,
                pinchToZoomEnabled = true,
                textWrapEnabled = false,
                isFullscreen = false,
                activeToolMenuIds = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
                availableToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
                activeBottomToolMenuIds = BrowserToolCatalog.DEFAULT_BOTTOM_TOOL_MENU_IDS,
                availableBottomToolMenuIds = BrowserToolCatalog.DEFAULT_AVAILABLE_BOTTOM_TOOL_MENU_IDS,
                activeToolbarToolIds = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
                availableToolbarToolIds = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
                wifiOnlyDownloads = false,
                showDownloadPreview = true,
                popupDownloadMenuEnabled = true,
                downloadSwipeGesturesEnabled = true,
                pendingDownloadRequest = null,
                downloadDirectoryType = "Download",
                downloadTreeUri = null,
                downloadLocationLabel = "Downloads/Browson",
                maxConcurrentDownloads = BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS,
                multiThreadEnabled = BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED,
                multiThreadCount = BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT,
                downloadSpeedLimitKbps = BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS,
                pendingDuplicateDownloadPrompt = null,
                saveLoginDetailsEnabled = true,
                keepWebsitesLoggedIn = true,
                pendingSaveLoginPrompt = null,
                siteThemeColorBarEnabled = true,
                showTabPreviews = true,
                appSecurityEnabled = true,
                sessionRestoreMode = SessionRestoreMode.RESTORE_LAST,
                suggestionsPrivacyMode = SuggestionsPrivacyMode.SEARCH_ENGINE,
                lockIncognito = false,
                lockSavedLogins = false,
                externalAppLinkMode = ExternalAppLinkMode.ASK,
                pullToRefreshEnabled = true,
                swipeToolbarToSwitchTabsEnabled = true,
                mediaGrabberEnabled = true,
                pageMediaSniffingEnabled = false,
                detectHlsStreamsEnabled = true,
                detectAudioMediaEnabled = true,
                mediaFilterEnabled = false,
                mediaFilterMinDurationSec = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC,
                mediaFilterMinSizeBytes = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES,
                mediaFilterMaxQualityP = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MAX_QUALITY_P,
                backgroundMediaPlaybackEnabled = true,
                mediaGrabberWishlist = emptyList(),
                mediaGrabberBlacklist = emptyList(),
                smartTabControlEnabled = true,
                runningTabLimitEnabled = false,
                runningTabLimitCount = 3,
                tabFreezeEnabled = false,
                tabFreezeTimeoutMinutes = TabWebViewPool.DEFAULT_TAB_FREEZE_MINUTES,
                timedFrozenTabIds = emptySet(),
                smartCacheEnabled = true,
                clearUnnecessaryCacheOnExit = true,
                autoCleanCache24hEnabled = true,
                autoCleanCache7dEnabled = true,
                autoCleanCache14dEnabled = false,
                clearDataOnExitSelection = ClearDataSelection.NONE,
                lastCacheCleanupMessage = null
            ).let { resetState ->
                recomputeTabPolicy(resetState, bumpedTabId = resetState.activeTabId, unfreezeTabId = resetState.activeTabId)
            }
        }
        SiteSettingsStore.setSessionRestoreMode(SessionRestoreMode.RESTORE_LAST)
        SiteSettingsStore.setSuggestionsPrivacyMode(SuggestionsPrivacyMode.SEARCH_ENGINE)
        SiteSettingsStore.setLockIncognitoEnabled(false)
        SiteSettingsStore.setLockSavedLoginsEnabled(false)
        CustomDnsStore.saveDnsEnabled(true)
        syncActiveDnsResolverConfig()
        com.example.proxy.ProxyStore.saveEnabled(false)
        com.example.proxy.ProxyStore.saveActiveId(null)
        com.example.proxy.ProxyStore.saveGlobalBypassRules(com.example.proxy.ProxySettings.DEFAULT_BYPASS_RULES)
        com.example.proxy.ProxyStore.saveRouteDownloads(true)
        com.example.proxy.ProxyStore.saveRouteSuggestions(true)
        com.example.proxy.ProxyStore.saveDirectFallback(false)
        com.example.proxy.ProxyStore.saveIncognitoOnly(false)
        syncActiveProxyConfig()
        downloadManager?.mediaGrabberEnabled = true
        downloadManager?.detectHlsStreamsEnabled = true
        downloadManager?.setMaxConcurrentDownloads(BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS)
        downloadManager?.multiThreadEnabled = BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED
        downloadManager?.setMultiThreadCount(BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT)
        downloadManager?.setDownloadSpeedLimitKbps(BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS)
        syncTabFreezeTicker()
        persistSettings()
    }

    // Session restore, custom search engines, privacy & security locks,
    // per-site rules, offline reading list, tab groups, PiP playback state, backup export/import
    fun setSessionRestoreMode(mode: SessionRestoreMode) {
        SiteSettingsStore.setSessionRestoreMode(mode)
        _uiState.update { it.copy(sessionRestoreMode = mode) }
    }

    fun setSuggestionsPrivacyMode(mode: SuggestionsPrivacyMode) {
        SiteSettingsStore.setSuggestionsPrivacyMode(mode)
        _uiState.update { it.copy(suggestionsPrivacyMode = mode) }
    }

    fun addCustomSearchEngine(name: String, urlTemplate: String): Result<CustomSearchEngine> {
        val res = SiteSettingsStore.addCustomSearchEngine(name, urlTemplate)
        res.onSuccess { added ->
            _uiState.update {
                it.copy(
                    customSearchEngines = SiteSettingsStore.getCustomSearchEngines(),
                    defaultSearchEngine = added.name
                )
            }
            persistSettings()
        }
        return res
    }

    fun removeCustomSearchEngine(id: String) {
        val currentDefault = _uiState.value.defaultSearchEngine
        val removed = _uiState.value.customSearchEngines.firstOrNull { it.id == id }
        SiteSettingsStore.removeCustomSearchEngine(id)
        val remaining = SiteSettingsStore.getCustomSearchEngines()
        _uiState.update { state ->
            val fallbackEngine = if (removed != null && currentDefault.equals(removed.name, ignoreCase = true)) {
                "Google"
            } else {
                state.defaultSearchEngine
            }
            state.copy(
                customSearchEngines = remaining,
                defaultSearchEngine = fallbackEngine
            )
        }
        persistSettings()
    }

    fun setLockIncognito(enabled: Boolean) {
        SiteSettingsStore.setLockIncognitoEnabled(enabled)
        _uiState.update { it.copy(lockIncognito = enabled) }
    }

    fun setLockSavedLogins(enabled: Boolean) {
        SiteSettingsStore.setLockSavedLoginsEnabled(enabled)
        _uiState.update { it.copy(lockSavedLogins = enabled) }
    }

    fun updateSiteRule(urlOrHost: String, transform: (SiteRule) -> SiteRule) {
        val updated = SiteSettingsStore.updateRule(urlOrHost, transform)
        val cleanDomain = SiteSettingsStore.normalizeHost(urlOrHost)
        if (cleanDomain.isNotBlank() && updated?.locationAllowed != true) {
            runCatching {
                val gp = android.webkit.GeolocationPermissions.getInstance()
                gp.clear("https://$cleanDomain")
                gp.clear("http://$cleanDomain")
                gp.clear("https://www.$cleanDomain")
            }
        }
        _uiState.update {
            it.copy(
                visitedDomains = SiteSettingsStore.getVisitedDomains(),
                siteRulesVersion = it.siteRulesVersion + 1
            )
        }
    }

    fun resetSiteRule(urlOrHost: String) {
        val cleanDomain = SiteSettingsStore.normalizeHost(urlOrHost)
        SiteSettingsStore.clearRule(urlOrHost)
        if (cleanDomain.isNotBlank()) {
            runCatching {
                val gp = android.webkit.GeolocationPermissions.getInstance()
                gp.clear("https://$cleanDomain")
                gp.clear("http://$cleanDomain")
                gp.clear("https://www.$cleanDomain")
            }
        }
        _uiState.update {
            it.copy(
                visitedDomains = SiteSettingsStore.getVisitedDomains(),
                siteRulesVersion = it.siteRulesVersion + 1
            )
        }
    }

    fun addHiddenSelectorForSite(urlOrHost: String, selector: String) {
        SiteSettingsStore.addHiddenSelector(urlOrHost, selector)
        _uiState.update {
            it.copy(
                visitedDomains = SiteSettingsStore.getVisitedDomains(),
                siteRulesVersion = it.siteRulesVersion + 1
            )
        }
    }

    fun undoLastHiddenSelectorForSite(urlOrHost: String) {
        SiteSettingsStore.removeLastHiddenSelector(urlOrHost)
        _uiState.update { it.copy(siteRulesVersion = it.siteRulesVersion + 1) }
    }

    fun clearHiddenSelectorsForSite(urlOrHost: String) {
        SiteSettingsStore.clearHiddenSelectors(urlOrHost)
        _uiState.update { it.copy(siteRulesVersion = it.siteRulesVersion + 1) }
    }

    private fun dissolveSingleTabGroups(list: List<BrowserTab>): List<BrowserTab> {
        if (list.isEmpty()) return list
        val counts = mutableMapOf<String, Int>()
        list.forEach { tab ->
            val g = tab.groupName?.trim()?.takeIf { it.isNotBlank() }
            if (g != null) {
                counts[g] = (counts[g] ?: 0) + 1
            }
        }
        return list.map { tab ->
            val g = tab.groupName?.trim()?.takeIf { it.isNotBlank() }
            if (g != null && (counts[g] ?: 0) < 2) {
                tab.copy(groupName = null, groupColorHex = null)
            } else {
                tab
            }
        }
    }

    fun setTabGroup(tabId: String, groupName: String?, groupColorHex: Long? = null) {
        val normalizedName = groupName?.trim()?.takeIf { it.isNotBlank() }
        val resolvedColor = if (normalizedName != null) groupColorHex ?: 0xFF6366F1L else null
        _uiState.update { state ->
            fun applyGroup(list: List<BrowserTab>): List<BrowserTab> {
                if (normalizedName != null) {
                    val existingCount = list.count { it.id != tabId && it.groupName == normalizedName }
                    if (existingCount >= com.example.model.MAX_TABS_PER_GROUP) return list
                }
                val updated = list.map {
                    if (it.id == tabId) it.copy(groupName = normalizedName, groupColorHex = resolvedColor) else it
                }
                return dissolveSingleTabGroups(updated)
            }
            state.copy(
                tabs = applyGroup(state.tabs),
                incognitoTabs = applyGroup(state.incognitoTabs)
            )
        }
        persistNormalTabs()
    }

    fun applySyncedTabMenu(
        syncedTabs: List<BrowserTab>,
        tabGroupingEnabled: Boolean
    ) {
        val cleanNormalTabs = dissolveSingleTabGroups(
            syncedTabs
                .filter { !it.isIncognito }
                .map { it.copy(isIncognito = false) }
        )
        _uiState.update { state ->
            val finalTabs = if (cleanNormalTabs.isNotEmpty()) {
                cleanNormalTabs
            } else {
                listOf(BrowserTab(id = "tab-1", title = "Home", url = "", isHome = true))
            }
            val nextActiveTabId = when {
                state.isIncognitoMode -> state.activeTabId
                finalTabs.any { it.id == state.activeTabId } -> state.activeTabId
                else -> finalTabs.first().id
            }
            val updated = state.copy(
                tabs = finalTabs,
                activeTabId = nextActiveTabId,
                tabGroupingEnabled = tabGroupingEnabled
            )
            recomputeTabPolicy(updated, unfreezeTabId = if (!state.isIncognitoMode) nextActiveTabId else null)
        }
        persistNormalTabs()
        persistSettings()
    }

    fun clearTabGroup(tabId: String) = setTabGroup(tabId, null, null)

    fun renameTabGroup(oldName: String, newName: String, newColorHex: Long? = null) {
        val trimmedOld = oldName.trim()
        val trimmedNew = newName.trim()
        if (trimmedOld.isBlank() || trimmedNew.isBlank()) return
        _uiState.update { state ->
            fun renameInList(list: List<BrowserTab>): List<BrowserTab> {
                val oldTabs = list.filter { it.groupName == trimmedOld }
                if (oldTabs.isEmpty()) return list
                if (trimmedNew != trimmedOld) {
                    val existingTargetCount = list.count { it.groupName == trimmedNew }
                    if (existingTargetCount + oldTabs.size > com.example.model.MAX_TABS_PER_GROUP) {
                        return list
                    }
                }
                val resolvedColor = newColorHex ?: oldTabs.firstNotNullOfOrNull { it.groupColorHex } ?: 0xFF6366F1L
                return list.map { tab ->
                    if (tab.groupName == trimmedOld) {
                        tab.copy(groupName = trimmedNew, groupColorHex = resolvedColor)
                    } else {
                        tab
                    }
                }
            }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = renameInList(state.incognitoTabs))
            } else {
                state.copy(tabs = renameInList(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun ungroupTabGroup(groupName: String) {
        val trimmed = groupName.trim()
        if (trimmed.isBlank()) return
        _uiState.update { state ->
            fun ungroupInList(list: List<BrowserTab>): List<BrowserTab> =
                list.map { tab ->
                    if (tab.groupName == trimmed) tab.copy(groupName = null, groupColorHex = null) else tab
                }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = ungroupInList(state.incognitoTabs))
            } else {
                state.copy(tabs = ungroupInList(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun reorderTab(fromTabId: String, toTabId: String) {
        if (fromTabId == toTabId) return
        _uiState.update { state ->
            fun reorderList(list: List<BrowserTab>): List<BrowserTab> {
                val fromIndex = list.indexOfFirst { it.id == fromTabId }
                val toIndex = list.indexOfFirst { it.id == toTabId }
                if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) return list
                return list.toMutableList().apply {
                    val item = removeAt(fromIndex)
                    add(toIndex, item)
                }
            }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = reorderList(state.incognitoTabs))
            } else {
                state.copy(tabs = reorderList(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun reorderTabMenuEntry(sourceKey: String, targetKey: String, placeAfter: Boolean) {
        if (sourceKey == targetKey) return
        _uiState.update { state ->
            fun reorderEntries(list: List<BrowserTab>): List<BrowserTab> {
                val sourceBlock: List<BrowserTab> = when {
                    sourceKey.startsWith("group:") -> {
                        val g = sourceKey.removePrefix("group:")
                        list.filter { it.groupName == g }
                    }
                    sourceKey.startsWith("tab:") -> {
                        val id = sourceKey.removePrefix("tab:")
                        list.filter { it.id == id }
                    }
                    else -> emptyList()
                }
                if (sourceBlock.isEmpty()) return list
                val sourceIds = sourceBlock.map { it.id }.toSet()
                val remaining = list.filterNot { it.id in sourceIds }.toMutableList()

                val insertIdx = when {
                    targetKey.startsWith("group:") -> {
                        val tg = targetKey.removePrefix("group:")
                        if (placeAfter) {
                            remaining.indexOfLast { it.groupName == tg }.let { if (it >= 0) it + 1 else -1 }
                        } else {
                            remaining.indexOfFirst { it.groupName == tg }
                        }
                    }
                    targetKey.startsWith("tab:") -> {
                        val tid = targetKey.removePrefix("tab:")
                        val idx = remaining.indexOfFirst { it.id == tid }
                        if (idx >= 0 && placeAfter) idx + 1 else idx
                    }
                    else -> -1
                }
                if (insertIdx < 0) return list
                remaining.addAll(insertIdx.coerceIn(0, remaining.size), sourceBlock)
                return remaining
            }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = reorderEntries(state.incognitoTabs))
            } else {
                state.copy(tabs = reorderEntries(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun groupTabMenuEntries(sourceKey: String, targetKey: String) {
        if (sourceKey == targetKey) return
        val presetColors = listOf(0xFF6366F1L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFF3B82F6L)
        _uiState.update { state ->
            fun groupEntriesInList(list: List<BrowserTab>): List<BrowserTab> {
                fun resolveTabs(key: String): List<BrowserTab> = when {
                    key.startsWith("group:") -> {
                        val g = key.removePrefix("group:")
                        list.filter { it.groupName == g }
                    }
                    key.startsWith("tab:") -> {
                        val id = key.removePrefix("tab:")
                        list.filter { it.id == id }
                    }
                    else -> emptyList()
                }
                val sourceTabs = resolveTabs(sourceKey)
                val targetTabs = resolveTabs(targetKey)
                if (sourceTabs.isEmpty() || targetTabs.isEmpty()) return list
                val sourceIds = sourceTabs.map { it.id }.toSet()
                val targetIds = targetTabs.map { it.id }.toSet()
                if ((sourceIds intersect targetIds).isNotEmpty()) return list

                val totalSize = sourceTabs.size + targetTabs.size
                if (totalSize > com.example.model.MAX_TABS_PER_GROUP) return list

                val targetGroup = targetTabs.firstNotNullOfOrNull { it.groupName?.takeIf(String::isNotBlank) }
                val sourceGroup = sourceTabs.firstNotNullOfOrNull { it.groupName?.takeIf(String::isNotBlank) }
                val resolvedName = targetGroup ?: sourceGroup ?: run {
                    val usedNames = list.mapNotNull { it.groupName?.takeIf(String::isNotBlank) }.toSet()
                    var idx = 1
                    while ("Group $idx" in usedNames) idx++
                    "Group $idx"
                }
                val resolvedColor = targetTabs.firstNotNullOfOrNull { it.groupColorHex }
                    ?: sourceTabs.firstNotNullOfOrNull { it.groupColorHex }
                    ?: presetColors[(resolvedName.hashCode().and(Int.MAX_VALUE)) % presetColors.size]

                val updatedAll = list.map { tab ->
                    if (tab.id in sourceIds || tab.id in targetIds) {
                        tab.copy(groupName = resolvedName, groupColorHex = resolvedColor)
                    } else {
                        tab
                    }
                }
                val movingTabs = updatedAll.filter { it.id in sourceIds }
                val remaining = updatedAll.filterNot { it.id in sourceIds }.toMutableList()
                val insertIdx = remaining.indexOfLast { it.id in targetIds }
                    .let { if (it >= 0) (it + 1).coerceAtMost(remaining.size) else remaining.size }
                remaining.addAll(insertIdx, movingTabs)
                return dissolveSingleTabGroups(remaining)
            }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = groupEntriesInList(state.incognitoTabs))
            } else {
                state.copy(tabs = groupEntriesInList(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun groupTabs(sourceTabId: String, targetTabId: String) {
        if (sourceTabId == targetTabId) return
        val state = _uiState.value
        val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        val sourceTab = activeList.firstOrNull { it.id == sourceTabId } ?: return
        val targetTab = activeList.firstOrNull { it.id == targetTabId } ?: return
        val sourceGroupCount = sourceTab.groupName?.let { g -> activeList.count { it.groupName == g } } ?: 0
        val targetGroupCount = targetTab.groupName?.let { g -> activeList.count { it.groupName == g } } ?: 0
        val sourceKey = if (!sourceTab.groupName.isNullOrBlank() && sourceGroupCount >= 2) {
            "group:${sourceTab.groupName}"
        } else {
            "tab:$sourceTabId"
        }
        val targetKey = if (!targetTab.groupName.isNullOrBlank() && targetGroupCount >= 2) {
            "group:${targetTab.groupName}"
        } else {
            "tab:$targetTabId"
        }
        groupTabMenuEntries(sourceKey, targetKey)
    }

    fun toggleTabPinned(tabId: String) {
        _uiState.update { state ->
            fun transformList(list: List<BrowserTab>): List<BrowserTab> =
                list.map { if (it.id == tabId) it.copy(isPinned = !it.isPinned) else it }
            if (state.isIncognitoMode) {
                state.copy(incognitoTabs = transformList(state.incognitoTabs))
            } else {
                state.copy(tabs = transformList(state.tabs))
            }
        }
        persistNormalTabs()
    }

    fun toggleTabBackgroundPlay(tabId: String) {
        var newAllowedForTab = false
        var shouldPauseImmediately = false
        var isTargetIncognito = false
        _uiState.update { state ->
            val target = (state.tabs + state.incognitoTabs).firstOrNull { it.id == tabId }
                ?: return@update state
            isTargetIncognito = target.isIncognito
            val nextEnabled = !target.youtubeBackgroundPlayEnabled
            newAllowedForTab = nextEnabled &&
                state.backgroundMediaPlaybackEnabled &&
                !SystemWebViewEngine.isYouTubeShortsUrl(target.url)
            val isCurrentlyInBackground = tabId != state.activeTabId || !state.isViewingWeb
            shouldPauseImmediately = !nextEnabled && isCurrentlyInBackground

            fun updateList(list: List<BrowserTab>): List<BrowserTab> =
                list.map { if (it.id == tabId) it.copy(youtubeBackgroundPlayEnabled = nextEnabled) else it }

            val nextMediaMap = if (shouldPauseImmediately) {
                state.playingMediaByTab - tabId
            } else {
                state.playingMediaByTab
            }
            val updated = state.copy(
                tabs = if (target.isIncognito) state.tabs else updateList(state.tabs),
                incognitoTabs = if (target.isIncognito) updateList(state.incognitoTabs) else state.incognitoTabs,
                playingMediaByTab = nextMediaMap
            )
            recomputeTabPolicy(updated)
        }
        BackgroundYouTubeMediaHost.webViewPool.evaluateJavascriptOnTab(
            tabId,
            SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(newAllowedForTab)
        )
        if (shouldPauseImmediately) {
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
        }
        syncBackgroundMediaHost()
        if (!isTargetIncognito) {
            persistNormalTabs()
        }
    }

    fun toggleTabDirectPlayPause(tabId: String) {
        val state = _uiState.value
        val target = (state.tabs + state.incognitoTabs).firstOrNull { it.id == tabId } ?: return
        if (target.isHome) return

        val isPlaying = tabId in state.playingMediaByTab
        if (isPlaying) {
            _uiState.update { current ->
                recomputeTabPolicy(
                    current.copy(
                        playingMediaByTab = current.playingMediaByTab - tabId,
                        isPlayingWebVideo = if (tabId == current.activeTabId) false else current.isPlayingWebVideo
                    )
                )
            }
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
            syncBackgroundMediaHost()
            return
        }

        val isActiveTab = tabId == state.activeTabId
        val isYouTube = SystemWebViewEngine.isYouTubeUrl(target.url)
        if (!isActiveTab && (!state.backgroundMediaPlaybackEnabled || (isYouTube && !target.youtubeBackgroundPlayEnabled))) return
        if (SystemWebViewEngine.isYouTubeShortsUrl(target.url)) return

        val hasLiveSession = BackgroundYouTubeMediaHost.webViewPool.peek(tabId) != null
        if (!hasLiveSession) {
            selectTab(tabId)
            return
        }

        BackgroundYouTubeMediaHost.webViewPool.resumeSessionForMedia(tabId)
        _uiState.update { current ->
            val currentTab = (current.tabs + current.incognitoTabs).firstOrNull { it.id == tabId } ?: target
            val nextMediaMap = current.playingMediaByTab + (
                tabId to TabMediaPlaybackState(
                    tabId = tabId,
                    url = currentTab.url,
                    title = currentTab.title,
                    isShorts = false
                )
                )
            recomputeTabPolicy(
                current.copy(
                    playingMediaByTab = nextMediaMap,
                    isPlayingWebVideo = if (tabId == current.activeTabId) true else current.isPlayingWebVideo,
                    manualFrozenTabIds = current.manualFrozenTabIds - tabId,
                    timedFrozenTabIds = current.timedFrozenTabIds - tabId
                ),
                unfreezeTabId = tabId
            )
        }
        syncBackgroundMediaHost()
        if (isYouTube) {
            BackgroundYouTubeMediaHost.webViewPool.evaluateJavascriptOnTab(
                tabId,
                SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(true)
            )
        }
        BackgroundYouTubeMediaHost.webViewPool.evaluateJavascriptOnTab(
            tabId,
            SystemWebViewEngine.buildPlayMediaJs()
        ) { rawResult ->
            val cleaned = rawResult?.trim()?.trim('"')
            if (cleaned == "none" || cleaned == "err") {
                _uiState.update { current ->
                    recomputeTabPolicy(
                        current.copy(
                            playingMediaByTab = current.playingMediaByTab - tabId,
                            isPlayingWebVideo = if (tabId == current.activeTabId) false else current.isPlayingWebVideo
                        )
                    )
                }
                syncBackgroundMediaHost()
            }
        }
    }

    fun duplicateTab(tabId: String) {
        val state = _uiState.value
        val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        val rawSource = activeList.firstOrNull { it.id == tabId }
            ?: state.tabs.firstOrNull { it.id == tabId }
            ?: state.incognitoTabs.firstOrNull { it.id == tabId }
            ?: return
        val source = sanitizeTabForDisplay(rawSource)
        val existingIds = (state.tabs + state.incognitoTabs).map { it.id }.toSet()
        val prefix = if (source.isIncognito) "incog-tab" else "tab"
        var newId: String
        do {
            newId = "$prefix-${UUID.randomUUID().toString().take(8)}"
        } while (newId in existingIds)
        val sameModeList = if (source.isIncognito) state.incognitoTabs else state.tabs
        val sourceGroupName = source.groupName?.takeIf { it.isNotBlank() }
        val canStayInGroup = sourceGroupName != null &&
            sameModeList.count { it.groupName == sourceGroupName } < com.example.model.MAX_TABS_PER_GROUP
        val clone = source.copy(
            id = newId,
            navId = System.nanoTime(),
            isPinned = false,
            groupName = if (canStayInGroup) source.groupName else null,
            groupColorHex = if (canStayInGroup) source.groupColorHex else null
        )
        _uiState.update { current ->
            fun insertClone(list: List<BrowserTab>): List<BrowserTab> {
                val idx = list.indexOfFirst { it.id == source.id }
                return if (idx >= 0) {
                    list.toMutableList().apply { add(idx + 1, clone) }
                } else {
                    list + clone
                }
            }
            val updated = current.copy(
                tabs = if (source.isIncognito) current.tabs else insertClone(current.tabs),
                incognitoTabs = if (source.isIncognito) insertClone(current.incognitoTabs) else current.incognitoTabs,
                activeTabId = clone.id,
                isIncognitoMode = clone.isIncognito,
                isViewingWeb = !clone.isHome && clone.url.isNotBlank(),
                currentUrl = if (clone.isHome) "" else clone.url,
                searchInput = if (clone.isHome) "" else clone.url,
                webPageTitle = clone.title,
                areWebBarsVisible = true,
                navigationTriggerId = current.navigationTriggerId + 1L,
                showTabsSheet = false
            )
            recomputeTabPolicy(updated, bumpedTabId = clone.id)
        }
        if (!source.isIncognito) persistNormalTabs()
    }

    fun closeOtherTabs(keepTabId: String) {
        val closedIdsForCache = mutableListOf<String>()
        _uiState.update { state ->
            val currentList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
            val rawTarget = currentList.firstOrNull { it.id == keepTabId } ?: return@update state
            val target = sanitizeTabForDisplay(rawTarget)
            val kept = dissolveSingleTabGroups(currentList.filter { it.id == target.id || it.isPinned })
                .map { if (it.id == target.id) target else it }
            val toClose = currentList.filterNot { it.id == target.id || it.isPinned }
            if (toClose.isEmpty()) return@update state
            closedIdsForCache.addAll(toClose.map { it.id })
            val recordClosed = !state.isIncognitoMode
            val mergedClosed = if (recordClosed) {
                val baseMillis = maxOf(
                    System.currentTimeMillis(),
                    (state.closedTabsHistory.maxOfOrNull { it.closedAtMillis } ?: 0L) + 1L
                )
                val newEntries = toClose.filterNot { it.isIncognito }.mapIndexed { idx, tab ->
                    ClosedTabEntry(tab = tab, closedAtMillis = baseMillis + idx)
                }.reversed()
                (newEntries + state.closedTabsHistory)
                    .distinctBy { it.tab.id }
                    .take(30)
            } else {
                state.closedTabsHistory
            }
            val updated = if (state.isIncognitoMode) {
                state.copy(
                    incognitoTabs = kept,
                    activeTabId = target.id,
                    isViewingWeb = !target.isHome && target.url.isNotBlank(),
                    currentUrl = if (target.isHome) "" else target.url,
                    searchInput = if (target.isHome) "" else target.url,
                    webPageTitle = target.title
                )
            } else {
                state.copy(
                    tabs = kept,
                    activeTabId = target.id,
                    isViewingWeb = !target.isHome && target.url.isNotBlank(),
                    currentUrl = if (target.isHome) "" else target.url,
                    searchInput = if (target.isHome) "" else target.url,
                    webPageTitle = target.title,
                    lastClosedTab = toClose.lastOrNull { !it.isIncognito } ?: state.lastClosedTab,
                    closedTabsHistory = mergedClosed,
                    showClosedTabPopup = toClose.any { !it.isIncognito }
                )
            }
            val openIds = (updated.tabs.map { it.id } + updated.incognitoTabs.map { it.id }).toSet()
            val closedIds = updated.closedTabsHistory.map { it.tab.id }.toSet()
            val keepIds = openIds + closedIds
            previewBitmapCache.retainTabs(keepIds)
            tabPreviewPageKeys.keys.retainAll(keepIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in keepIds } }
            val closedIdSet = toClose.map { it.id }.toSet()
            val cleanedUpdated = updated.copy(
                playingMediaByTab = updated.playingMediaByTab - closedIdSet,
                isPlayingWebVideo = updated.isViewingWeb && (updated.activeTabId in (updated.playingMediaByTab - closedIdSet))
            )
            recomputeTabPolicy(cleanedUpdated, bumpedTabId = target.id)
        }
        closedIdsForCache.forEach { closedId ->
            if (closedId != keepTabId) {
                BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(closedId)
            }
        }
        syncBackgroundMediaHost()
        appContextRef?.let { ctx ->
            if (closedIdsForCache.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    closedIdsForCache.forEach { closedId ->
                        com.example.webview.SmartCacheManager.removeTabCache(ctx, closedId)
                        com.example.webview.WebViewTabStateStore.deleteTabState(ctx, closedId)
                    }
                }
            }
        }
        persistNormalTabs()
    }

    fun closeTabGroup(groupName: String) {
        val trimmed = groupName.trim()
        if (trimmed.isBlank()) return
        val closedIdsForCache = mutableListOf<String>()
        _uiState.update { state ->
            val currentList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
            val toClose = currentList.filter { it.groupName == trimmed && !it.isPinned }
            if (toClose.isEmpty()) return@update state
            val toCloseIdSet = toClose.mapTo(HashSet()) { it.id }
            closedIdsForCache.addAll(toCloseIdSet)
            val remaining = dissolveSingleTabGroups(currentList.filterNot { it.id in toCloseIdSet })
            val recordClosed = !state.isIncognitoMode
            val mergedClosed = if (recordClosed) {
                val baseMillis = maxOf(
                    System.currentTimeMillis(),
                    (state.closedTabsHistory.maxOfOrNull { it.closedAtMillis } ?: 0L) + 1L
                )
                val newEntries = toClose.filterNot { it.isIncognito }.mapIndexed { idx, tab ->
                    ClosedTabEntry(tab = tab, closedAtMillis = baseMillis + idx)
                }.reversed()
                (newEntries + state.closedTabsHistory)
                    .distinctBy { it.tab.id }
                    .take(30)
            } else {
                state.closedTabsHistory
            }

            val updated = if (state.isIncognitoMode) {
                if (remaining.isEmpty()) {
                    val freshTabId = "incog-tab-${UUID.randomUUID().toString().take(8)}"
                    val freshTab = BrowserTab(freshTabId, "New Tab", "", isHome = true, isIncognito = true)
                    state.copy(
                        incognitoTabs = listOf(freshTab),
                        activeTabId = freshTabId,
                        isIncognitoMode = true,
                        isViewingWeb = false,
                        currentUrl = "",
                        searchInput = "",
                        webPageTitle = "New Tab",
                        areWebBarsVisible = true,
                        navigationTriggerId = state.navigationTriggerId + 1
                    )
                } else {
                    val nextActive = sanitizeTabForDisplay(remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last())
                    state.copy(
                        incognitoTabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = nextActive.id,
                        isViewingWeb = !nextActive.isHome && nextActive.url.isNotBlank(),
                        currentUrl = if (nextActive.isHome) "" else nextActive.url,
                        searchInput = if (nextActive.isHome) "" else nextActive.url,
                        webPageTitle = nextActive.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId != nextActive.id) state.navigationTriggerId + 1 else state.navigationTriggerId
                    )
                }
            } else {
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
                        areWebBarsVisible = true,
                        navigationTriggerId = state.navigationTriggerId + 1,
                        lastClosedTab = toClose.lastOrNull { !it.isIncognito } ?: state.lastClosedTab,
                        closedTabsHistory = mergedClosed,
                        showClosedTabPopup = toClose.any { !it.isIncognito }
                    )
                } else {
                    val nextActive = sanitizeTabForDisplay(remaining.firstOrNull { it.id == state.activeTabId } ?: remaining.last())
                    state.copy(
                        tabs = remaining.map(::sanitizeTabForDisplay),
                        activeTabId = nextActive.id,
                        isViewingWeb = !nextActive.isHome && nextActive.url.isNotBlank(),
                        currentUrl = if (nextActive.isHome) "" else nextActive.url,
                        searchInput = if (nextActive.isHome) "" else nextActive.url,
                        webPageTitle = nextActive.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (state.activeTabId != nextActive.id) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        lastClosedTab = toClose.lastOrNull { !it.isIncognito } ?: state.lastClosedTab,
                        closedTabsHistory = mergedClosed,
                        showClosedTabPopup = toClose.any { !it.isIncognito }
                    )
                }
            }
            val openIds = (updated.tabs.map { it.id } + updated.incognitoTabs.map { it.id }).toSet()
            val closedIds = updated.closedTabsHistory.map { it.tab.id }.toSet()
            val keepIds = openIds + closedIds
            previewBitmapCache.retainTabs(keepIds)
            tabPreviewPageKeys.keys.retainAll(keepIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in keepIds } }
            val closedGroupIds = toClose.map { it.id }.toSet()
            val nextMediaMap = updated.playingMediaByTab - closedGroupIds
            recomputeTabPolicy(
                updated.copy(
                    playingMediaByTab = nextMediaMap,
                    isPlayingWebVideo = updated.isViewingWeb && (updated.activeTabId in nextMediaMap)
                ),
                bumpedTabId = updated.activeTabId
            )
        }
        closedIdsForCache.forEach { closedId ->
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(closedId)
        }
        syncBackgroundMediaHost()
        appContextRef?.let { ctx ->
            if (closedIdsForCache.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    closedIdsForCache.forEach { closedId ->
                        com.example.webview.SmartCacheManager.removeTabCache(ctx, closedId)
                        com.example.webview.WebViewTabStateStore.deleteTabState(ctx, closedId)
                    }
                }
            }
        }
        persistNormalTabs()
    }

    fun closeAllTabs() {
        val closedIdsForCache = mutableListOf<String>()
        _uiState.update { state ->
            val currentList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
            val pinnedTabs = dissolveSingleTabGroups(currentList.filter { it.isPinned })
                .map(::sanitizeTabForDisplay)
            val toClose = currentList.filterNot { it.isPinned }
            if (toClose.isEmpty()) return@update state
            closedIdsForCache.addAll(toClose.map { it.id })
            val recordClosed = !state.isIncognitoMode
            val mergedClosed = if (recordClosed) {
                val baseMillis = maxOf(
                    System.currentTimeMillis(),
                    (state.closedTabsHistory.maxOfOrNull { it.closedAtMillis } ?: 0L) + 1L
                )
                val newEntries = toClose.filterNot { it.isIncognito }.mapIndexed { idx, tab ->
                    ClosedTabEntry(tab = tab, closedAtMillis = baseMillis + idx)
                }.reversed()
                (newEntries + state.closedTabsHistory)
                    .distinctBy { it.tab.id }
                    .take(30)
            } else {
                state.closedTabsHistory
            }

            val updated = if (pinnedTabs.isNotEmpty()) {
                val nextActive = pinnedTabs.firstOrNull { it.id == state.activeTabId } ?: pinnedTabs.last()
                val activeChanged = state.activeTabId != nextActive.id
                if (state.isIncognitoMode) {
                    state.copy(
                        incognitoTabs = pinnedTabs,
                        activeTabId = nextActive.id,
                        isIncognitoMode = true,
                        isViewingWeb = !nextActive.isHome && nextActive.url.isNotBlank(),
                        currentUrl = if (nextActive.isHome) "" else nextActive.url,
                        searchInput = if (nextActive.isHome) "" else nextActive.url,
                        webPageTitle = nextActive.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (activeChanged) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        showTabsSheet = false
                    )
                } else {
                    state.copy(
                        tabs = pinnedTabs,
                        activeTabId = nextActive.id,
                        isViewingWeb = !nextActive.isHome && nextActive.url.isNotBlank(),
                        currentUrl = if (nextActive.isHome) "" else nextActive.url,
                        searchInput = if (nextActive.isHome) "" else nextActive.url,
                        webPageTitle = nextActive.title,
                        areWebBarsVisible = true,
                        navigationTriggerId = if (activeChanged) state.navigationTriggerId + 1 else state.navigationTriggerId,
                        lastClosedTab = toClose.lastOrNull { !it.isIncognito } ?: state.lastClosedTab,
                        closedTabsHistory = mergedClosed,
                        showClosedTabPopup = toClose.any { !it.isIncognito },
                        showTabsSheet = false
                    )
                }
            } else if (state.isIncognitoMode) {
                val freshTabId = "incog-tab-${UUID.randomUUID().toString().take(8)}"
                val freshTab = BrowserTab(freshTabId, "New Tab", "", isHome = true, isIncognito = true)
                state.copy(
                    incognitoTabs = listOf(freshTab),
                    activeTabId = freshTabId,
                    isIncognitoMode = true,
                    isViewingWeb = false,
                    currentUrl = "",
                    searchInput = "",
                    webPageTitle = "New Tab",
                    areWebBarsVisible = true,
                    navigationTriggerId = state.navigationTriggerId + 1,
                    showTabsSheet = false
                )
            } else {
                val freshTabId = "tab-${UUID.randomUUID().toString().take(8)}"
                val freshTab = BrowserTab(freshTabId, "Home", "", isHome = true)
                state.copy(
                    tabs = listOf(freshTab),
                    activeTabId = freshTabId,
                    isViewingWeb = false,
                    currentUrl = "",
                    searchInput = "",
                    webPageTitle = "New Tab",
                    areWebBarsVisible = true,
                    navigationTriggerId = state.navigationTriggerId + 1,
                    lastClosedTab = toClose.lastOrNull { !it.isIncognito } ?: state.lastClosedTab,
                    closedTabsHistory = mergedClosed,
                    showClosedTabPopup = toClose.any { !it.isIncognito },
                    showTabsSheet = false
                )
            }
            val openIds = (updated.tabs.map { it.id } + updated.incognitoTabs.map { it.id }).toSet()
            val closedIds = updated.closedTabsHistory.map { it.tab.id }.toSet()
            val keepIds = openIds + closedIds
            previewBitmapCache.retainTabs(keepIds)
            tabPreviewPageKeys.keys.retainAll(keepIds)
            _tabPreviews.update { previews -> previews.filterKeys { it in keepIds } }
            val closedAllSet = toClose.map { it.id }.toSet()
            val remainingMedia = updated.playingMediaByTab - closedAllSet
            recomputeTabPolicy(
                updated.copy(
                    playingMediaByTab = remainingMedia,
                    isPlayingWebVideo = updated.isViewingWeb && (updated.activeTabId in remainingMedia)
                ),
                bumpedTabId = updated.activeTabId
            )
        }
        closedIdsForCache.forEach { closedId ->
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(closedId)
        }
        syncBackgroundMediaHost()
        appContextRef?.let { ctx ->
            if (closedIdsForCache.isNotEmpty()) {
                viewModelScope.launch(Dispatchers.IO) {
                    closedIdsForCache.forEach { closedId ->
                        com.example.webview.SmartCacheManager.removeTabCache(ctx, closedId)
                        com.example.webview.WebViewTabStateStore.deleteTabState(ctx, closedId)
                    }
                }
            }
        }
        persistNormalTabs()
    }

    fun selectAdjacentTab(delta: Int) {
        if (delta == 0) return
        val state = _uiState.value
        val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
        if (activeList.size <= 1) return
        val idx = activeList.indexOfFirst { it.id == state.activeTabId }
        if (idx < 0) return
        val nextIdx = (idx + delta).coerceIn(0, activeList.lastIndex)
        if (nextIdx == idx) return
        selectTab(activeList[nextIdx].id)
    }

    fun setExternalAppLinkMode(mode: ExternalAppLinkMode) {
        _uiState.update { it.copy(externalAppLinkMode = mode) }
        persistSettings()
    }

    fun setPullToRefreshEnabled(enabled: Boolean) {
        _uiState.update { it.copy(pullToRefreshEnabled = enabled) }
        persistSettings()
    }

    fun setSwipeToolbarToSwitchTabsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(swipeToolbarToSwitchTabsEnabled = enabled) }
        persistSettings()
    }

    fun setSmartTabControlEnabled(enabled: Boolean) {
        _uiState.update { state ->
            recomputeTabPolicy(state.copy(smartTabControlEnabled = enabled))
        }
        persistSettings()
    }

    fun setRunningTabLimitEnabled(enabled: Boolean) {
        _uiState.update { state ->
            recomputeTabPolicy(state.copy(runningTabLimitEnabled = enabled))
        }
        persistSettings()
    }

    fun setRunningTabLimitCount(count: Int) {
        val clamped = count.coerceIn(TabWebViewPool.MIN_RUNNING_TABS, TabWebViewPool.MAX_RUNNING_TABS)
        _uiState.update { state ->
            recomputeTabPolicy(state.copy(runningTabLimitCount = clamped))
        }
        persistSettings()
    }

    fun setTabGroupingEnabled(enabled: Boolean) {
        _uiState.update { it.copy(tabGroupingEnabled = enabled) }
        persistSettings()
    }

    fun setTabAnimationEnabled(enabled: Boolean) {
        _uiState.update { it.copy(tabAnimationEnabled = enabled) }
        persistSettings()
    }

    fun setTabAnimationScale(scale: Float) {
        val clamped = scale.coerceIn(0.25f, 1f)
        _uiState.update { it.copy(tabAnimationScale = clamped) }
        persistSettings()
    }

    fun setTabFreezeEnabled(enabled: Boolean) {
        val nowMs = clockMsProvider()
        _uiState.update { state ->
            if (enabled) {
                val allTabs = state.tabs + state.incognitoTabs
                allTabs.filter { !it.isHome && it.url.isNotBlank() }.forEach { tab ->
                    if (tab.id !in tabLastActiveAtMs) {
                        tabLastActiveAtMs[tab.id] = nowMs
                    }
                }
                recomputeTabPolicy(state.copy(tabFreezeEnabled = true), nowMs = nowMs)
            } else {
                recomputeTabPolicy(
                    state.copy(tabFreezeEnabled = false, timedFrozenTabIds = emptySet()),
                    nowMs = nowMs
                )
            }
        }
        syncTabFreezeTicker()
        persistSettings()
    }

    fun setTabFreezeTimeoutMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(
            TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
            TabWebViewPool.MAX_TAB_FREEZE_MINUTES
        )
        _uiState.update { state ->
            state.copy(tabFreezeTimeoutMinutes = clamped)
        }
        if (_uiState.value.tabFreezeEnabled) {
            evaluateTimedTabFreeze(clockMsProvider())
        }
        persistSettings()
    }

    fun freezeTabManually(tabId: String): Boolean {
        var didFreeze = false
        val nowMs = clockMsProvider()
        _uiState.update { state ->
            val target = (state.tabs + state.incognitoTabs).firstOrNull { it.id == tabId }
            if (target == null || target.isHome || target.url.isBlank()) {
                return@update state
            }
            if (tabId in state.frozenTabIds && tabId in state.manualFrozenTabIds) {
                return@update state
            }
            if (!state.showTabsSheet && tabId == state.activeTabId) {
                return@update state
            }
            if (tabId in computeKeepAliveBackgroundMediaTabIds(state)) {
                return@update state
            }
            didFreeze = true
            recomputeTabPolicy(
                state = state.copy(manualFrozenTabIds = state.manualFrozenTabIds + tabId),
                nowMs = nowMs
            )
        }
        return didFreeze
    }

    fun unfreezeTabManually(tabId: String) {
        val nowMs = clockMsProvider()
        _uiState.update { state ->
            recomputeTabPolicy(
                state = state.copy(
                    manualFrozenTabIds = state.manualFrozenTabIds - tabId,
                    timedFrozenTabIds = state.timedFrozenTabIds - tabId
                ),
                unfreezeTabId = tabId,
                nowMs = nowMs
            )
        }
    }

    fun freezeWebTabsManually(): Int {
        var frozenCount = 0
        val nowMs = clockMsProvider()
        _uiState.update { state ->
            val activeList = if (state.isIncognitoMode) state.incognitoTabs else state.tabs
            val webTabs = activeList.filter { !it.isHome && it.url.isNotBlank() }
            val backgroundUnfrozen = webTabs.filter { it.id != state.activeTabId && it.id !in state.frozenTabIds }
            val candidates = if (backgroundUnfrozen.isNotEmpty()) {
                backgroundUnfrozen
            } else if (state.showTabsSheet) {
                webTabs.filter { it.id !in state.frozenTabIds }
            } else {
                emptyList()
            }
            if (candidates.isEmpty()) {
                return@update state
            }
            frozenCount = candidates.size
            val candidateIds = candidates.map { it.id }.toSet()
            recomputeTabPolicy(
                state = state.copy(manualFrozenTabIds = state.manualFrozenTabIds + candidateIds),
                nowMs = nowMs
            )
        }
        return frozenCount
    }

    fun evaluateTimedTabFreeze(nowMs: Long = clockMsProvider()) {
        _uiState.update { state ->
            val expiredIds = if (state.tabFreezeEnabled) {
                val timeoutMs = state.tabFreezeTimeoutMinutes.coerceIn(
                    TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                    TabWebViewPool.MAX_TAB_FREEZE_MINUTES
                ) * 60_000L
                val keepAliveIds = computeKeepAliveBackgroundMediaTabIds(state)
                val allTabs = state.tabs + state.incognitoTabs
                allTabs
                    .asSequence()
                    .filter { !it.isHome && it.url.isNotBlank() && it.id != state.activeTabId && it.id !in keepAliveIds }
                    .filter { tab ->
                        val leftAt = tabLastActiveAtMs[tab.id] ?: nowMs.also { tabLastActiveAtMs[tab.id] = it }
                        (nowMs - leftAt) >= timeoutMs
                    }
                    .map { it.id }
                    .toSet()
            } else {
                emptySet()
            }

            if (!state.tabFreezeEnabled && !state.smartTabControlEnabled) {
                if (state.timedFrozenTabIds.isEmpty()) return@update state
                return@update recomputeTabPolicy(
                    state.copy(timedFrozenTabIds = emptySet()),
                    nowMs = nowMs
                )
            }

            if (!state.smartTabControlEnabled &&
                expiredIds == state.timedFrozenTabIds &&
                state.timedFrozenTabIds.all { it in state.frozenTabIds }
            ) {
                return@update state
            }

            val updated = recomputeTabPolicy(
                state = state.copy(timedFrozenTabIds = expiredIds),
                nowMs = nowMs
            )
            // Avoid emitting redundant UI state snapshots on idle ticks when policy sets didn't change
            if (updated.frozenTabIds == state.frozenTabIds &&
                updated.stoppedTabIds == state.stoppedTabIds &&
                updated.timedFrozenTabIds == state.timedFrozenTabIds
            ) {
                state
            } else {
                updated
            }
        }
    }

    fun setAppInForeground(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        if (!inForeground) {
            tabFreezeTickerJob?.cancel()
            tabFreezeTickerJob = null
            flushPendingScrollPersist()
            if (!exitShutdownDone) {
                triggerAutoBackupIfDue(isAppExit = true, runSynchronously = false)
            }
        } else {
            exitShutdownDone = false
            if (_uiState.value.tabFreezeEnabled || _uiState.value.smartTabControlEnabled) {
                evaluateTimedTabFreeze(clockMsProvider())
            }
            syncTabFreezeTicker()
        }
    }

    private fun syncTabFreezeTicker() {
        tabFreezeTickerJob?.cancel()
        val state = _uiState.value
        if ((!state.tabFreezeEnabled && !state.smartTabControlEnabled) || !isAppInForeground) {
            tabFreezeTickerJob = null
            return
        }
        tabFreezeTickerJob = viewModelScope.launch {
            while (isActive) {
                delay(TAB_FREEZE_CHECK_INTERVAL_MS)
                evaluateTimedTabFreeze(clockMsProvider())
            }
        }
    }

    fun updateFrozenTabIds(frozenIds: Set<String>, stoppedIds: Set<String> = emptySet()) {
        _uiState.update { state ->
            val effectiveStopped = stoppedIds
                .filter { id -> state.showTabsSheet || id != state.activeTabId }
                .toSet()
            val mergedFrozen = ((frozenIds + state.manualFrozenTabIds + state.timedFrozenTabIds) - effectiveStopped)
                .filter { id -> state.showTabsSheet || id != state.activeTabId }
                .toSet()
            if (state.frozenTabIds == mergedFrozen && state.stoppedTabIds == effectiveStopped) {
                state
            } else {
                state.copy(frozenTabIds = mergedFrozen, stoppedTabIds = effectiveStopped)
            }
        }
    }

    fun exportEncryptedSavedLogins(passphrase: String): Result<String> {
        return SavedLoginStore.exportEncryptedLoginsPayload(passphrase)
    }

    fun importEncryptedSavedLogins(rawPayload: String, passphrase: String): Result<Int> {
        val res = SavedLoginStore.importEncryptedLoginsPayload(rawPayload, passphrase)
        res.onSuccess {
            _uiState.update {
                it.copy(
                    savedLogins = SavedLoginStore.getAllLogins(),
                    neverSaveDomains = SavedLoginStore.getNeverSaveDomains()
                )
            }
        }
        return res
    }

    fun openOfflineReadingScreen() {
        _uiState.update {
            applySecondaryDestination(it, BrowserDestination.OFFLINE_READING)
        }
        val ctx = appContextRef ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val refreshed = SystemWebViewEngine.loadOfflinePages(ctx)
            _uiState.update { it.copy(offlinePages = refreshed) }
        }
    }

    fun closeOfflineReadingScreen() = _uiState.update {
        if (it.resolvedDestination == BrowserDestination.OFFLINE_READING || it.showOfflineReadingScreen) {
            applySecondaryDestination(it, BrowserDestination.NONE)
        } else it
    }

    fun onOfflinePageSaved(item: OfflinePageItem) {
        _uiState.update { state ->
            state.copy(offlinePages = listOf(item) + state.offlinePages.filterNot { it.id == item.id })
        }
    }

    fun deleteOfflinePage(id: String) {
        val ctx = appContextRef
        val updated = if (ctx != null) {
            SystemWebViewEngine.deleteOfflinePage(ctx, id)
        } else {
            _uiState.value.offlinePages.filterNot { it.id == id }
        }
        _uiState.update { it.copy(offlinePages = updated) }
    }

    fun openSavedOfflinePage(item: OfflinePageItem) {
        _uiState.update {
            if (it.resolvedDestination == BrowserDestination.OFFLINE_READING || it.showOfflineReadingScreen) {
                applySecondaryDestination(it, BrowserDestination.NONE)
            } else it
        }
        navigateToUrl("file://${item.filePath}", item.title.ifBlank { "Offline Page" })
    }

    fun computeKeepAliveBackgroundMediaTabIds(state: BrowserUiState = _uiState.value): Set<String> {
        if (!state.backgroundMediaPlaybackEnabled) return emptySet()
        val allTabs = state.tabs + state.incognitoTabs
        return allTabs.asSequence()
            .filter { tab ->
                val isYouTube = SystemWebViewEngine.isYouTubeUrl(tab.url)
                !tab.isHome &&
                    (!isYouTube || tab.youtubeBackgroundPlayEnabled) &&
                    !SystemWebViewEngine.isYouTubeShortsUrl(tab.url) &&
                    !SystemWebViewEngine.isYouTubeNonWatchPageUrl(tab.url) &&
                    state.playingMediaByTab[tab.id]?.let { media ->
                        !media.isShorts &&
                            !SystemWebViewEngine.isYouTubeShortsUrl(media.url) &&
                            !SystemWebViewEngine.isYouTubeNonWatchPageUrl(media.url)
                    } == true
            }
            .map { it.id }
            .toSet()
    }

    private fun syncBackgroundMediaHost() {
        val state = _uiState.value
        val keepAliveIds = computeKeepAliveBackgroundMediaTabIds(state)
        BackgroundYouTubeMediaHost.syncFromViewModel(
            appContext = appContextRef,
            activeTabId = state.activeTabId,
            isViewingWeb = state.isViewingWeb,
            isPlayingWebVideo = state.isPlayingWebVideo,
            currentUrl = state.currentUrl,
            webPageTitle = state.webPageTitle,
            backgroundMediaPlaybackEnabled = state.backgroundMediaPlaybackEnabled,
            eligibleBackgroundTabIds = keepAliveIds,
            playingMediaByTab = state.playingMediaByTab,
            tabPreviews = _tabPreviews.value
        )
    }

    fun setPlayingWebVideo(playing: Boolean, sourceTabId: String? = null) {
        _uiState.update { state ->
            if (sourceTabId != null && sourceTabId != state.activeTabId) return@update state
            if (state.isPlayingWebVideo == playing) state else state.copy(isPlayingWebVideo = playing)
        }
        syncBackgroundMediaHost()
    }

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
    ) {
        if (tabId.isBlank()) return
        var pauseBackgroundShorts = false
        _uiState.update { state ->
            val tab = (state.tabs + state.incognitoTabs).firstOrNull { it.id == tabId }
            val resolvedUrl = pageUrl.ifBlank { tab?.url.orEmpty() }
            val resolvedTitle = pageTitle.ifBlank { tab?.title.orEmpty() }
            val resolvedIsShorts = isShortsHint || SystemWebViewEngine.isYouTubeShortsUrl(resolvedUrl)
            val resolvedIsYouTubeNonWatch = SystemWebViewEngine.isYouTubeNonWatchPageUrl(resolvedUrl)
            val isBgTab = tabId != state.activeTabId || !state.isViewingWeb
            val shouldRejectPlaying = playing && (
                resolvedIsYouTubeNonWatch ||
                    (isBgTab && (
                        resolvedIsShorts ||
                            !state.backgroundMediaPlaybackEnabled ||
                            tab == null ||
                            tab.isHome ||
                            (SystemWebViewEngine.isYouTubeUrl(resolvedUrl) && !tab.youtubeBackgroundPlayEnabled)
                        ))
                )
            if (shouldRejectPlaying) {
                pauseBackgroundShorts = true
            }
            val prevMedia = state.playingMediaByTab[tabId]?.takeIf { it.url == resolvedUrl }
            val nextMediaMap = if (playing && !shouldRejectPlaying) {
                state.playingMediaByTab + (
                    tabId to TabMediaPlaybackState(
                        tabId = tabId,
                        url = resolvedUrl,
                        title = resolvedTitle,
                        isShorts = resolvedIsShorts,
                        mediaTitle = mediaTitle.ifBlank { prevMedia?.mediaTitle.orEmpty() },
                        artist = artist.ifBlank { prevMedia?.artist.orEmpty() },
                        artworkUrl = artworkUrl.ifBlank { prevMedia?.artworkUrl.orEmpty() },
                        siteIconUrl = siteIconUrl.ifBlank { prevMedia?.siteIconUrl.orEmpty() }
                    )
                    )
            } else {
                state.playingMediaByTab - tabId
            }
            val nextActivePlaying = if (tabId == state.activeTabId) {
                playing && !shouldRejectPlaying
            } else {
                state.isPlayingWebVideo
            }
            recomputeTabPolicy(
                state.copy(
                    playingMediaByTab = nextMediaMap,
                    isPlayingWebVideo = nextActivePlaying
                )
            )
        }
        if (pauseBackgroundShorts) {
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
        }
        syncBackgroundMediaHost()
    }

    fun dismissAllMediaPlayback() {
        val currentIds = _uiState.value.playingMediaByTab.keys + _uiState.value.activeTabId
        currentIds.forEach { tabId ->
            BackgroundYouTubeMediaHost.webViewPool.pauseSessionMedia(tabId)
        }
        _uiState.update { state ->
            recomputeTabPolicy(
                state.copy(
                    isPlayingWebVideo = false,
                    playingMediaByTab = emptyMap()
                )
            )
        }
        syncBackgroundMediaHost()
    }

    fun exportHomeBackupJson(): String = BrowserBackupDelegate.exportHomeBackupJson(_uiState.value)

    fun importHomeBackupJson(rawJson: String): Result<com.example.data.HomeBackupRestoreSummary> {
        val payload = BackupRestoreManager.parseHomeBackupJson(rawJson).getOrElse {
            return Result.failure(it)
        }
        return Result.success(
            BrowserBackupDelegate.applyHomeBackupPayload(
                payload = payload,
                uiState = _uiState,
                bookmarkRepository = bookmarkRepository,
                scope = viewModelScope
            )
        )
    }

    fun exportFullBackupJson(): String = BrowserBackupDelegate.exportFullBackupJson(_uiState.value)

    fun exportEncryptedFullBackupJson(passphrase: String): Result<String> =
        BrowserBackupDelegate.exportEncryptedFullBackupJson(_uiState.value, passphrase)

    fun importFullBackupJson(rawJson: String): Result<BackupRestoreSummary> {
        val payload = BackupRestoreManager.parseBackupJson(rawJson).getOrElse {
            return Result.failure(it)
        }
        return Result.success(applyBackupPayloadInternal(payload))
    }

    fun importEncryptedFullBackupJson(rawPayload: String, passphrase: String): Result<BackupRestoreSummary> {
        val payload = BackupRestoreManager.importEncryptedBackupJson(rawPayload, passphrase).getOrElse {
            return Result.failure(it)
        }
        return Result.success(applyBackupPayloadInternal(payload))
    }

    private fun applyBackupPayloadInternal(payload: com.example.data.BackupPayload): BackupRestoreSummary =
        BrowserBackupDelegate.applyBackupPayload(
            payload = payload,
            uiState = _uiState,
            downloadManager = downloadManager,
            bookmarkRepository = bookmarkRepository,
            scope = viewModelScope,
            recomputeTabPolicy = { state, bumpedTabId ->
                recomputeTabPolicy(state, bumpedTabId = bumpedTabId)
            },
            syncTabFreezeTicker = ::syncTabFreezeTicker,
            syncActiveDnsResolverConfig = ::syncActiveDnsResolverConfig
        )

    fun exportMasterBackup(
        sections: Set<com.example.data.MasterBackupSection>,
        passphrase: String? = null
    ): Result<Pair<String, Boolean>> =
        BrowserBackupDelegate.exportMasterBackup(_uiState.value, sections, passphrase)

    fun parseMasterBackup(
        rawPayload: String,
        passphrase: String? = null
    ): Result<com.example.data.MasterBackupPayload> =
        if (!passphrase.isNullOrBlank()) {
            com.example.data.MasterBackupManager.importEncryptedMasterBackupJson(rawPayload, passphrase)
        } else {
            com.example.data.MasterBackupManager.parseMasterBackupJson(rawPayload)
        }

    fun applyMasterBackup(
        payload: com.example.data.MasterBackupPayload,
        selectedSections: Set<com.example.data.MasterBackupSection>
    ): com.example.data.MasterBackupRestoreSummary =
        BrowserBackupDelegate.applyMasterBackupPayload(
            payload = payload,
            selectedSections = selectedSections,
            uiState = _uiState,
            downloadManager = downloadManager,
            bookmarkRepository = bookmarkRepository,
            historyRepository = historyRepository,
            scope = viewModelScope,
            recomputeTabPolicy = { state, bumpedTabId ->
                recomputeTabPolicy(state, bumpedTabId = bumpedTabId)
            },
            syncTabFreezeTicker = ::syncTabFreezeTicker,
            syncActiveDnsResolverConfig = ::syncActiveDnsResolverConfig
        )

    private fun updateAndPersistAutoBackupConfig(
        transform: (com.example.data.AutoBackupConfig) -> com.example.data.AutoBackupConfig
    ) {
        val updated = transform(_uiState.value.autoBackupConfig)
        val saved = com.example.data.AutoBackupManager.saveConfig(updated)
        _uiState.update { it.copy(autoBackupConfig = saved) }
        appContextRef?.let { ctx ->
            com.example.data.AutoBackupWorker.scheduleOrCancel(ctx, saved)
        }
    }

    fun setAutoBackupEnabled(enabled: Boolean) {
        updateAndPersistAutoBackupConfig { it.copy(enabled = enabled) }
    }

    fun setAutoBackupFrequency(frequency: com.example.data.AutoBackupFrequency) {
        updateAndPersistAutoBackupConfig { it.copy(frequency = frequency) }
    }

    fun setAutoBackupCategories(
        includeSettings: Boolean? = null,
        includeSpeedDials: Boolean? = null,
        includeBookmarks: Boolean? = null,
        includePasswords: Boolean? = null,
        includeHomeBookmarks: Boolean? = null,
        includeHistory: Boolean? = null
    ) {
        updateAndPersistAutoBackupConfig { cfg ->
            cfg.copy(
                includeSettings = includeSettings ?: cfg.includeSettings,
                includeSpeedDials = includeSpeedDials ?: cfg.includeSpeedDials,
                includeBookmarks = includeBookmarks ?: cfg.includeBookmarks,
                includePasswords = includePasswords ?: cfg.includePasswords,
                includeHomeBookmarks = includeHomeBookmarks ?: cfg.includeHomeBookmarks,
                includeHistory = includeHistory ?: cfg.includeHistory
            )
        }
    }

    fun setAutoBackupFolder(treeUri: String?, folderLabel: String) {
        updateAndPersistAutoBackupConfig { cfg ->
            cfg.copy(
                folderTreeUri = treeUri?.takeIf { it.isNotBlank() },
                folderLabel = if (treeUri.isNullOrBlank()) {
                    com.example.data.AutoBackupManager.DEFAULT_FOLDER_LABEL
                } else {
                    folderLabel.trim().ifBlank { com.example.data.AutoBackupManager.DEFAULT_FOLDER_LABEL }
                }
            )
        }
    }

    fun resetAutoBackupFolder() {
        setAutoBackupFolder(null, com.example.data.AutoBackupManager.DEFAULT_FOLDER_LABEL)
    }

    fun setAutoBackupPassphrase(passphrase: String): Result<Unit> {
        val res = com.example.data.AutoBackupManager.savePassphrase(passphrase)
        if (res.isSuccess) {
            updateAndPersistAutoBackupConfig { it.copy(hasPassphrase = true) }
        }
        return res
    }

    fun clearAutoBackupPassphrase() {
        com.example.data.AutoBackupManager.clearPassphrase()
        updateAndPersistAutoBackupConfig { it.copy(hasPassphrase = false) }
    }

    fun runAutoBackupNow(
        onComplete: ((Result<com.example.data.AutoBackupResult>) -> Unit)? = null
    ) {
        val ctx = appContextRef ?: run {
            val err = IllegalStateException("App context unavailable")
            onComplete?.invoke(Result.failure(err))
            return
        }
        if (_uiState.value.isRunningAutoBackup) return
        _uiState.update { it.copy(isRunningAutoBackup = true) }
        val snapshot = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val result = com.example.data.AutoBackupManager.runAutoBackupNow(
                context = ctx,
                uiState = snapshot
            )
            val refreshed = com.example.data.AutoBackupManager.loadConfig()
            withContext(Dispatchers.Main) {
                _uiState.update {
                    it.copy(
                        autoBackupConfig = refreshed,
                        isRunningAutoBackup = false
                    )
                }
                onComplete?.invoke(result)
            }
        }
    }

    fun triggerAutoBackupIfDue(
        isAppExit: Boolean,
        runSynchronously: Boolean = false,
        skipIfUnchanged: Boolean = true
    ) {
        val ctx = appContextRef ?: return
        val cfg = _uiState.value.autoBackupConfig
        val nowMs = clockMsProvider()
        if (!com.example.data.AutoBackupManager.shouldRunAutoBackup(cfg, nowMs, isAppExit)) return
        val snapshot = _uiState.value
        if (runSynchronously) {
            runCatching {
                runBlocking(Dispatchers.IO) {
                    withTimeoutOrNull(2_000L) {
                        com.example.data.AutoBackupManager.runAutoBackupNow(
                            context = ctx,
                            uiState = snapshot,
                            configOverride = cfg,
                            skipIfRecentAtNowMs = nowMs,
                            skipIfUnchanged = skipIfUnchanged
                        )
                    }
                }
            }
            _uiState.update { it.copy(autoBackupConfig = com.example.data.AutoBackupManager.loadConfig()) }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                com.example.data.AutoBackupManager.runAutoBackupNow(
                    context = ctx,
                    uiState = snapshot,
                    configOverride = cfg,
                    skipIfRecentAtNowMs = nowMs,
                    skipIfUnchanged = skipIfUnchanged
                )
                val refreshed = com.example.data.AutoBackupManager.loadConfig()
                withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(autoBackupConfig = refreshed) }
                }
            }
        }
    }

    companion object {
        private const val MAX_TAB_PREVIEW_CACHE_BYTES = 6 * 1024 * 1024 // 6 MB cap across all tab previews
        private const val TAB_FREEZE_CHECK_INTERVAL_MS = 30_000L
    }
}
