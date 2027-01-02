package com.example.ui

import com.example.data.BackupPayload
import com.example.data.BackupRestoreManager
import com.example.data.BackupRestoreSummary
import com.example.data.BrowserPreferencesStore
import com.example.data.HomeBackupPayload
import com.example.data.HomeBackupRestoreSummary
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupRestoreSummary
import com.example.data.MasterBackupSection
import com.example.data.SavedLoginStore
import com.example.data.SiteSettingsStore
import com.example.data.bookmarks.BookmarkRepository
import com.example.data.history.HistoryRepository
import com.example.dns.CustomDnsStore
import com.example.downloads.BrowserDownloadManager
import com.example.model.BrowserToolCatalog
import com.example.network.SearchSettingsStore
import com.example.network.WebViewDnsResolver
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal object BrowserBackupDelegate {

    fun exportHomeBackupJson(state: BrowserUiState): String =
        BackupRestoreManager.exportHomeBackupJson(state)

    fun applyHomeBackupPayload(
        payload: HomeBackupPayload,
        uiState: MutableStateFlow<BrowserUiState>,
        bookmarkRepository: BookmarkRepository?,
        scope: CoroutineScope
    ): HomeBackupRestoreSummary {
        uiState.update { state ->
            state.copy(
                speedDials = if (payload.speedDials.isNotEmpty()) payload.speedDials else state.speedDials,
                speedDialFolders = payload.speedDialFolders,
                homeBookmarkFolders = payload.homeBookmarkFolders,
                homeBookmarkOrder = payload.homeBookmarkOrder,
                bookmarks = payload.bookmarks,
                bookmarkFolders = if (payload.bookmarkFolders.isNotEmpty()) payload.bookmarkFolders else DEFAULT_BOOKMARK_FOLDERS
            )
        }

        val current = uiState.value
        BrowserPreferencesStore.saveSpeedDials(current.speedDials, sync = true)
        BrowserPreferencesStore.saveHomeFolders(
            speedDialFolders = current.speedDialFolders,
            homeBookmarkFolders = current.homeBookmarkFolders,
            homeRecentFolders = current.homeRecentFolders,
            sync = true
        )
        BrowserPreferencesStore.saveHomeBookmarkOrder(current.homeBookmarkOrder, sync = true)

        if (bookmarkRepository != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    bookmarkRepository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
                    payload.bookmarkFolders.forEach { bookmarkRepository.saveFolder(it) }
                    bookmarkRepository.clearAllBookmarks()
                    if (payload.bookmarks.isNotEmpty()) {
                        bookmarkRepository.saveBookmarks(payload.bookmarks)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {}
            }
        }

        return HomeBackupRestoreSummary(
            speedDialsCount = payload.speedDials.size,
            bookmarksCount = payload.bookmarks.size,
            homeFoldersCount = payload.speedDialFolders.size + payload.homeBookmarkFolders.size
        )
    }

    fun exportFullBackupJson(state: BrowserUiState): String =
        BackupRestoreManager.exportBackupJson(state)

    fun exportEncryptedFullBackupJson(state: BrowserUiState, passphrase: String): Result<String> =
        BackupRestoreManager.exportEncryptedBackupJson(state, passphrase)

    fun applyBackupPayload(
        payload: BackupPayload,
        uiState: MutableStateFlow<BrowserUiState>,
        downloadManager: BrowserDownloadManager?,
        bookmarkRepository: BookmarkRepository?,
        scope: CoroutineScope,
        recomputeTabPolicy: (BrowserUiState, String?) -> BrowserUiState,
        syncTabFreezeTicker: () -> Unit,
        syncActiveDnsResolverConfig: () -> Unit
    ): BackupRestoreSummary {
        SiteSettingsStore.replaceCustomSearchEngines(payload.customSearchEngines)
        SiteSettingsStore.replaceAllRules(payload.siteRules)
        SiteSettingsStore.setSessionRestoreMode(payload.sessionRestoreMode)
        SiteSettingsStore.setSuggestionsPrivacyMode(payload.suggestionsPrivacyMode)
        CustomDnsStore.saveProvider(payload.dnsProvider)
        CustomDnsStore.saveCustomServers(payload.customDnsServers)
        SearchSettingsStore.setSuggestionsEnabled(payload.searchSuggestionsEnabled)
        WebViewDnsResolver.clearCache()

        uiState.update { state ->
            state.copy(
                speedDials = if (payload.speedDials.isNotEmpty()) payload.speedDials else state.speedDials,
                speedDialFolders = payload.speedDialFolders,
                homeBookmarkFolders = payload.homeBookmarkFolders,
                homeRecentFolders = payload.homeRecentFolders,
                homeBookmarkOrder = payload.homeBookmarkOrder,
                homeRecentOrder = payload.homeRecentOrder,
                bookmarks = payload.bookmarks,
                bookmarkFolders = if (payload.bookmarkFolders.isNotEmpty()) payload.bookmarkFolders else DEFAULT_BOOKMARK_FOLDERS,
                customDnsServers = payload.customDnsServers,
                customSearchEngines = SiteSettingsStore.getCustomSearchEngines(),
                siteRulesVersion = state.siteRulesVersion + 1,
                themeMode = payload.themeMode,
                amoledMode = payload.amoledMode,
                materialDesignUi = payload.materialDesignUi,
                defaultSearchEngine = payload.defaultSearchEngine,
                searchSuggestionsEnabled = payload.searchSuggestionsEnabled,
                suggestionsPrivacyMode = payload.suggestionsPrivacyMode,
                sessionRestoreMode = payload.sessionRestoreMode,
                desktopMode = payload.desktopMode,
                viewMode = if (payload.desktopMode) com.example.model.BrowserViewMode.DESKTOP else com.example.model.BrowserViewMode.MOBILE,
                javaScriptEnabled = payload.javaScriptEnabled,
                blockThirdPartyCookies = payload.blockThirdPartyCookies,
                adBlockEnabled = payload.adBlockEnabled,
                dnsProvider = payload.dnsProvider,
                safeBrowsingEnabled = payload.safeBrowsingEnabled,
                httpsOnlyMode = payload.httpsOnlyMode,
                antiTrackingStrictEnabled = payload.antiTrackingStrictEnabled,
                forceDarkWeb = payload.forceDarkWeb,
                textZoomPercent = payload.textZoomPercent,
                webZoomPercent = payload.webZoomPercent,
                pinchToZoomEnabled = payload.pinchToZoomEnabled,
                textWrapEnabled = payload.textWrapEnabled,
                hideAddressBarOnScroll = payload.hideAddressBarOnScroll,
                hideToolbarOnScroll = payload.hideToolbarOnScroll,
                siteThemeColorBarEnabled = payload.siteThemeColorBarEnabled,
                wifiOnlyDownloads = payload.wifiOnlyDownloads,
                downloadSwipeGesturesEnabled = payload.downloadSwipeGesturesEnabled,
                maxConcurrentDownloads = BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(payload.maxConcurrentDownloads),
                multiThreadEnabled = payload.multiThreadEnabled,
                multiThreadCount = BrowserDownloadManager.sanitizeMultiThreadCount(payload.multiThreadCount),
                downloadSpeedLimitKbps = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(payload.downloadSpeedLimitKbps),
                externalAppLinkMode = payload.externalAppLinkMode,
                pullToRefreshEnabled = payload.pullToRefreshEnabled,
                swipeToolbarToSwitchTabsEnabled = payload.swipeToolbarToSwitchTabsEnabled,
                smartTabControlEnabled = payload.smartTabControlEnabled,
                runningTabLimitEnabled = payload.runningTabLimitEnabled,
                runningTabLimitCount = payload.runningTabLimitCount.coerceIn(1, 20),
                tabFreezeEnabled = payload.tabFreezeEnabled,
                tabFreezeTimeoutMinutes = payload.tabFreezeTimeoutMinutes.coerceIn(
                    TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                    TabWebViewPool.MAX_TAB_FREEZE_MINUTES
                ),
                smartCacheEnabled = payload.smartCacheEnabled,
                clearUnnecessaryCacheOnExit = payload.clearUnnecessaryCacheOnExit,
                mediaGrabberWishlist = payload.mediaGrabberWishlist,
                mediaGrabberBlacklist = payload.mediaGrabberBlacklist,
                mediaFilterEnabled = payload.mediaFilterEnabled,
                mediaFilterMinDurationSec = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(payload.mediaFilterMinDurationSec),
                mediaFilterMinSizeBytes = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(payload.mediaFilterMinSizeBytes),
                mediaFilterMaxQualityP = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(payload.mediaFilterMaxQualityP)
            ).let { imported ->
                recomputeTabPolicy(imported, imported.activeTabId)
            }
        }
        syncTabFreezeTicker()
        syncActiveDnsResolverConfig()

        val current = uiState.value
        downloadManager?.setMaxConcurrentDownloads(current.maxConcurrentDownloads)
        downloadManager?.multiThreadEnabled = current.multiThreadEnabled
        downloadManager?.setMultiThreadCount(current.multiThreadCount)
        downloadManager?.setDownloadSpeedLimitKbps(current.downloadSpeedLimitKbps)
        BrowserPreferencesStore.saveSettings(current, sync = true)
        BrowserPreferencesStore.saveSpeedDials(current.speedDials, sync = true)
        BrowserPreferencesStore.saveHomeFolders(
            speedDialFolders = current.speedDialFolders,
            homeBookmarkFolders = current.homeBookmarkFolders,
            homeRecentFolders = current.homeRecentFolders,
            sync = true
        )
        BrowserPreferencesStore.saveHomeBookmarkOrder(current.homeBookmarkOrder, sync = true)
        BrowserPreferencesStore.saveHomeRecentOrder(current.homeRecentOrder, sync = true)

        if (bookmarkRepository != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    bookmarkRepository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
                    payload.bookmarkFolders.forEach { bookmarkRepository.saveFolder(it) }
                    bookmarkRepository.clearAllBookmarks()
                    if (payload.bookmarks.isNotEmpty()) {
                        bookmarkRepository.saveBookmarks(payload.bookmarks)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {}
            }
        }

        return BackupRestoreSummary(
            speedDialsCount = payload.speedDials.size,
            bookmarksCount = payload.bookmarks.size,
            customDnsCount = payload.customDnsServers.size,
            searchEnginesCount = payload.customSearchEngines.size,
            siteRulesCount = payload.siteRules.size
        )
    }

    fun exportMasterBackup(
        state: BrowserUiState,
        sections: Set<MasterBackupSection>,
        passphrase: String? = null
    ): Result<Pair<String, Boolean>> = MasterBackupManager.exportMasterBackupJson(
        uiState = state,
        sections = sections,
        passphrase = passphrase
    )

    fun applyMasterBackupPayload(
        payload: MasterBackupPayload,
        selectedSections: Set<MasterBackupSection>,
        uiState: MutableStateFlow<BrowserUiState>,
        downloadManager: BrowserDownloadManager?,
        bookmarkRepository: BookmarkRepository?,
        historyRepository: HistoryRepository?,
        scope: CoroutineScope,
        recomputeTabPolicy: (BrowserUiState, String?) -> BrowserUiState,
        syncTabFreezeTicker: () -> Unit,
        syncActiveDnsResolverConfig: () -> Unit
    ): MasterBackupRestoreSummary {
        val effectiveSections = selectedSections.intersect(payload.includedSections)
        val restoreBrowser = MasterBackupSection.BROWSER in effectiveSections && payload.browserPayload != null
        val restoreSpeedDials = MasterBackupSection.SPEED_DIALS in effectiveSections
        val restoreBookmarks = MasterBackupSection.BOOKMARKS in effectiveSections
        val restoreHomeBookmarks = MasterBackupSection.HOME_BOOKMARKS in effectiveSections
        val restorePasswords = MasterBackupSection.PASSWORDS in effectiveSections
        val restoreHistory = MasterBackupSection.HISTORY in effectiveSections

        if (restoreBrowser) {
            val bp = payload.browserPayload!!
            SiteSettingsStore.replaceCustomSearchEngines(bp.customSearchEngines)
            SiteSettingsStore.replaceAllRules(bp.siteRules)
            SiteSettingsStore.setSessionRestoreMode(bp.sessionRestoreMode)
            SiteSettingsStore.setSuggestionsPrivacyMode(bp.suggestionsPrivacyMode)
            CustomDnsStore.saveProvider(bp.dnsProvider)
            CustomDnsStore.saveCustomServers(bp.customDnsServers)
            SearchSettingsStore.setSuggestionsEnabled(bp.searchSuggestionsEnabled)
            WebViewDnsResolver.clearCache()
        }

        val importedPasswordsCount = if (restorePasswords) {
            SavedLoginStore.mergeImportedLoginsAndNeverDomains(
                entries = payload.savedLogins.orEmpty(),
                neverDomains = payload.neverSaveDomains.orEmpty(),
                sync = true
            )
        } else {
            0
        }

        var mergedHomeBookmarksToPersist: List<com.example.model.BookmarkItem> = emptyList()

        uiState.update { state ->
            var next = state
            if (restoreBrowser) {
                val bp = payload.browserPayload!!
                val allowedMenuIds = BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS
                val nextActiveMenu = payload.activeToolMenuIds
                    ?.filter { it in allowedMenuIds }
                    ?: next.activeToolMenuIds
                val nextAvailableMenuBase = (payload.availableToolMenuIds ?: next.availableToolMenuIds)
                    .filter { it in allowedMenuIds && it !in nextActiveMenu }
                val knownMenu = (nextActiveMenu + nextAvailableMenuBase).toSet()
                val nextAvailableMenu = nextAvailableMenuBase + BrowserToolCatalog.ALL_TOOLS
                    .map { it.id }
                    .filter { it in allowedMenuIds && it !in knownMenu }

                val allowedToolbarIds = BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS
                val rawToolbar = payload.activeToolbarToolIds?.filter { it in allowedToolbarIds }
                val nextActiveToolbar = when {
                    rawToolbar == null -> next.activeToolbarToolIds
                    rawToolbar.size in 4..6 -> rawToolbar
                    else -> (rawToolbar + BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS.filter { it !in rawToolbar }).take(5)
                }
                val nextAvailableToolbarBase = (payload.availableToolbarToolIds ?: next.availableToolbarToolIds)
                    .filter { it in allowedToolbarIds && it !in nextActiveToolbar }
                val knownToolbar = (nextActiveToolbar + nextAvailableToolbarBase).toSet()
                val nextAvailableToolbar = nextAvailableToolbarBase +
                    (BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS + BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS)
                        .filter { it !in knownToolbar }

                next = next.copy(
                    customDnsServers = bp.customDnsServers,
                    customSearchEngines = SiteSettingsStore.getCustomSearchEngines(),
                    siteRulesVersion = next.siteRulesVersion + 1,
                    themeMode = bp.themeMode,
                    amoledMode = bp.amoledMode,
                    materialDesignUi = bp.materialDesignUi,
                    defaultSearchEngine = bp.defaultSearchEngine,
                    searchSuggestionsEnabled = bp.searchSuggestionsEnabled,
                    suggestionsPrivacyMode = bp.suggestionsPrivacyMode,
                    sessionRestoreMode = bp.sessionRestoreMode,
                    desktopMode = bp.desktopMode,
                    viewMode = if (bp.desktopMode) com.example.model.BrowserViewMode.DESKTOP else com.example.model.BrowserViewMode.MOBILE,
                    javaScriptEnabled = bp.javaScriptEnabled,
                    blockThirdPartyCookies = bp.blockThirdPartyCookies,
                    adBlockEnabled = bp.adBlockEnabled,
                    dnsProvider = bp.dnsProvider,
                    safeBrowsingEnabled = bp.safeBrowsingEnabled,
                    httpsOnlyMode = bp.httpsOnlyMode,
                    antiTrackingStrictEnabled = bp.antiTrackingStrictEnabled,
                    forceDarkWeb = bp.forceDarkWeb,
                    textZoomPercent = bp.textZoomPercent,
                    webZoomPercent = bp.webZoomPercent,
                    pinchToZoomEnabled = bp.pinchToZoomEnabled,
                    textWrapEnabled = bp.textWrapEnabled,
                    hideAddressBarOnScroll = bp.hideAddressBarOnScroll,
                    hideToolbarOnScroll = bp.hideToolbarOnScroll,
                    siteThemeColorBarEnabled = bp.siteThemeColorBarEnabled,
                    wifiOnlyDownloads = bp.wifiOnlyDownloads,
                    maxConcurrentDownloads = BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(bp.maxConcurrentDownloads),
                    multiThreadEnabled = bp.multiThreadEnabled,
                    multiThreadCount = BrowserDownloadManager.sanitizeMultiThreadCount(bp.multiThreadCount),
                    downloadSpeedLimitKbps = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(bp.downloadSpeedLimitKbps),
                    externalAppLinkMode = bp.externalAppLinkMode,
                    pullToRefreshEnabled = bp.pullToRefreshEnabled,
                    swipeToolbarToSwitchTabsEnabled = bp.swipeToolbarToSwitchTabsEnabled,
                    smartTabControlEnabled = bp.smartTabControlEnabled,
                    runningTabLimitEnabled = bp.runningTabLimitEnabled,
                    runningTabLimitCount = bp.runningTabLimitCount.coerceIn(1, 20),
                    tabFreezeEnabled = bp.tabFreezeEnabled,
                    tabFreezeTimeoutMinutes = bp.tabFreezeTimeoutMinutes.coerceIn(
                        TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                        TabWebViewPool.MAX_TAB_FREEZE_MINUTES
                    ),
                    smartCacheEnabled = bp.smartCacheEnabled,
                    clearUnnecessaryCacheOnExit = bp.clearUnnecessaryCacheOnExit,
                    mediaGrabberWishlist = bp.mediaGrabberWishlist,
                    mediaGrabberBlacklist = bp.mediaGrabberBlacklist,
                    mediaFilterEnabled = bp.mediaFilterEnabled,
                    mediaFilterMinDurationSec = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(bp.mediaFilterMinDurationSec),
                    mediaFilterMinSizeBytes = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(bp.mediaFilterMinSizeBytes),
                    mediaFilterMaxQualityP = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(bp.mediaFilterMaxQualityP),
                    activeToolMenuIds = nextActiveMenu,
                    availableToolMenuIds = nextAvailableMenu,
                    activeToolbarToolIds = nextActiveToolbar,
                    availableToolbarToolIds = nextAvailableToolbar,
                    customPrimaryHex = payload.customPrimaryHex ?: next.customPrimaryHex,
                    reduceAnimations = payload.reduceAnimations ?: next.reduceAnimations,
                    animationScale = (payload.animationScale ?: next.animationScale).coerceIn(0f, 1f),
                    showSpeedDialsOnHome = payload.showSpeedDialsOnHome ?: next.showSpeedDialsOnHome,
                    showBookmarksOnHome = payload.showBookmarksOnHome ?: next.showBookmarksOnHome,
                    showRecentOnHome = payload.showRecentOnHome ?: next.showRecentOnHome
                ).let { imported ->
                    recomputeTabPolicy(imported, imported.activeTabId)
                }
            }

            if (restoreSpeedDials) {
                next = next.copy(
                    speedDials = if (!payload.speedDials.isNullOrEmpty()) payload.speedDials else next.speedDials,
                    speedDialFolders = payload.speedDialFolders ?: next.speedDialFolders,
                    homeRecentFolders = payload.homeRecentFolders ?: next.homeRecentFolders,
                    homeBookmarkOrder = payload.homeBookmarkOrder ?: next.homeBookmarkOrder,
                    homeRecentOrder = payload.homeRecentOrder ?: next.homeRecentOrder,
                    showSpeedDialsOnHome = payload.showSpeedDialsOnHome ?: next.showSpeedDialsOnHome
                )
            }

            if (restoreBookmarks) {
                val restoredFolders = payload.bookmarkFolders
                next = next.copy(
                    bookmarks = payload.bookmarks ?: next.bookmarks,
                    bookmarkFolders = if (!restoredFolders.isNullOrEmpty()) restoredFolders else DEFAULT_BOOKMARK_FOLDERS,
                    homeBookmarkFolders = payload.homeBookmarkFolders ?: next.homeBookmarkFolders,
                    homeBookmarkOrder = payload.homeBookmarkOrder ?: next.homeBookmarkOrder,
                    showBookmarksOnHome = payload.showBookmarksOnHome ?: next.showBookmarksOnHome
                )
            }

            if (restoreHomeBookmarks) {
                val incomingHomeBookmarks = payload.homeBookmarks
                val updatedBookmarks = if (incomingHomeBookmarks != null) {
                    val map = LinkedHashMap<String, com.example.model.BookmarkItem>()
                    next.bookmarks.forEach { item ->
                        val key = item.url.trim().lowercase(java.util.Locale.US).ifBlank { item.id }
                        if (!map.containsKey(key)) map[key] = item
                    }
                    val upserted = mutableListOf<com.example.model.BookmarkItem>()
                    incomingHomeBookmarks.forEach { item ->
                        val key = item.url.trim().lowercase(java.util.Locale.US).ifBlank { item.id }
                        val existing = map[key]
                        val pinned = if (existing == null) {
                            item.copy(showOnHomeScreen = true)
                        } else {
                            existing.copy(showOnHomeScreen = true)
                        }
                        map[key] = pinned
                        upserted.add(pinned)
                    }
                    mergedHomeBookmarksToPersist = upserted
                    map.values.toList()
                } else {
                    next.bookmarks
                }
                next = next.copy(
                    bookmarks = updatedBookmarks,
                    homeBookmarkFolders = payload.homeBookmarkFolders ?: next.homeBookmarkFolders,
                    homeBookmarkOrder = payload.homeBookmarkOrder ?: next.homeBookmarkOrder,
                    showBookmarksOnHome = payload.showBookmarksOnHome ?: next.showBookmarksOnHome
                )
            }

            if (restorePasswords) {
                next = next.copy(
                    savedLogins = SavedLoginStore.getAllLogins(),
                    neverSaveDomains = SavedLoginStore.getNeverSaveDomains()
                )
            }

            if (restoreHistory) {
                val restoredRecentSearches = (payload.recentSearches ?: next.recentSearches)
                    .filterNot { SystemWebViewEngine.isValidWebsite(it) }
                next = next.copy(
                    historyItems = payload.historyItems ?: next.historyItems,
                    recentSearches = restoredRecentSearches
                )
            }

            next
        }

        val current = uiState.value
        if (restoreBrowser) {
            syncTabFreezeTicker()
            syncActiveDnsResolverConfig()
            downloadManager?.setMaxConcurrentDownloads(current.maxConcurrentDownloads)
            downloadManager?.multiThreadEnabled = current.multiThreadEnabled
            downloadManager?.setMultiThreadCount(current.multiThreadCount)
            downloadManager?.setDownloadSpeedLimitKbps(current.downloadSpeedLimitKbps)
        }
        if (restoreBrowser || restoreSpeedDials || restoreBookmarks || restoreHomeBookmarks || restoreHistory) {
            BrowserPreferencesStore.saveSettings(current, sync = true)
        }
        if (restoreSpeedDials) {
            BrowserPreferencesStore.saveSpeedDials(current.speedDials, sync = true)
            BrowserPreferencesStore.saveHomeRecentOrder(current.homeRecentOrder, sync = true)
        }
        if (restoreSpeedDials || restoreBookmarks || restoreHomeBookmarks) {
            BrowserPreferencesStore.saveHomeFolders(
                speedDialFolders = current.speedDialFolders,
                homeBookmarkFolders = current.homeBookmarkFolders,
                homeRecentFolders = current.homeRecentFolders,
                sync = true
            )
            BrowserPreferencesStore.saveHomeBookmarkOrder(current.homeBookmarkOrder, sync = true)
        }
        if (restoreBookmarks && bookmarkRepository != null) {
            val restoredBookmarks = current.bookmarks
            val restoredFolders = payload.bookmarkFolders.orEmpty()
            scope.launch(Dispatchers.IO) {
                try {
                    bookmarkRepository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
                    restoredFolders.forEach { bookmarkRepository.saveFolder(it) }
                    bookmarkRepository.clearAllBookmarks()
                    if (restoredBookmarks.isNotEmpty()) {
                        bookmarkRepository.saveBookmarks(restoredBookmarks)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {}
            }
        } else if (restoreHomeBookmarks && mergedHomeBookmarksToPersist.isNotEmpty() && bookmarkRepository != null) {
            val toSave = mergedHomeBookmarksToPersist
            scope.launch(Dispatchers.IO) {
                try {
                    bookmarkRepository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
                    bookmarkRepository.saveBookmarks(toSave)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {}
            }
        }
        if (restoreHistory && payload.historyItems != null && historyRepository != null) {
            val restoredHistory = payload.historyItems
            scope.launch(Dispatchers.IO) {
                try {
                    historyRepository.replaceAllHistory(restoredHistory)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {}
            }
        }

        return MasterBackupRestoreSummary(
            restoredSections = effectiveSections,
            browserRestored = restoreBrowser,
            speedDialsCount = if (restoreSpeedDials) current.speedDials.size else 0,
            bookmarksCount = when {
                restoreBookmarks -> current.bookmarks.size
                restoreHomeBookmarks -> payload.homeBookmarks?.size ?: 0
                else -> 0
            },
            passwordsCount = importedPasswordsCount,
            historyCount = if (restoreHistory) (payload.historyItems?.size ?: 0) else 0
        )
    }
}
