package com.example.ui

import com.example.data.BackupPayload
import com.example.data.BackupRestoreManager
import com.example.data.BackupRestoreSummary
import com.example.data.BrowserPreferencesStore
import com.example.data.SiteSettingsStore
import com.example.data.bookmarks.BookmarkRepository
import com.example.dns.CustomDnsStore
import com.example.downloads.BrowserDownloadManager
import com.example.network.SearchSettingsStore
import com.example.network.WebViewDnsResolver
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal object BrowserBackupDelegate {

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
                javaScriptEnabled = payload.javaScriptEnabled,
                blockThirdPartyCookies = payload.blockThirdPartyCookies,
                adBlockEnabled = payload.adBlockEnabled,
                dnsProvider = payload.dnsProvider,
                safeBrowsingEnabled = payload.safeBrowsingEnabled,
                httpsOnlyMode = payload.httpsOnlyMode,
                forceDarkWeb = payload.forceDarkWeb,
                textZoomPercent = payload.textZoomPercent,
                webZoomPercent = payload.webZoomPercent,
                pinchToZoomEnabled = payload.pinchToZoomEnabled,
                hideAddressBarOnScroll = payload.hideAddressBarOnScroll,
                hideToolbarOnScroll = payload.hideToolbarOnScroll,
                siteThemeColorBarEnabled = payload.siteThemeColorBarEnabled,
                wifiOnlyDownloads = payload.wifiOnlyDownloads,
                maxConcurrentDownloads = BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(payload.maxConcurrentDownloads),
                multiThreadEnabled = payload.multiThreadEnabled,
                multiThreadCount = BrowserDownloadManager.sanitizeMultiThreadCount(payload.multiThreadCount),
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
                mediaGrabberBlacklist = payload.mediaGrabberBlacklist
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
                bookmarkRepository.ensureDefaultFolders(DEFAULT_BOOKMARK_FOLDERS)
                payload.bookmarkFolders.forEach { bookmarkRepository.saveFolder(it) }
                bookmarkRepository.clearAllBookmarks()
                if (payload.bookmarks.isNotEmpty()) {
                    bookmarkRepository.saveBookmarks(payload.bookmarks)
                }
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
}
