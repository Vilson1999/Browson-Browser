package com.example.ui

import android.graphics.Bitmap
import com.example.data.AutoBackupConfig
import com.example.data.CustomSearchEngine
import com.example.data.SessionRestoreMode
import com.example.data.SuggestionsPrivacyMode
import com.example.dns.CustomDnsServer
import com.example.downloads.BrowserDownloadManager
import com.example.media.TabMediaPlaybackState
import com.example.data.HomeWallpaperItem
import com.example.model.AnimationType
import com.example.model.AddressBarPosition
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.model.BrowserViewMode
import com.example.model.ClosedTabEntry
import com.example.model.DownloadItem
import com.example.model.ExternalAppLinkMode
import com.example.model.HistoryItem
import com.example.model.HomeIconFolder
import com.example.model.PendingDownloadRequest
import com.example.model.PendingDuplicateDownloadPrompt
import com.example.model.PendingSaveLoginPrompt
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.model.UiDesignTier
import com.example.model.WebpageThemeOverride
import com.example.network.DnsProvider
import com.example.webview.OfflinePageItem
import com.example.webview.SmartCacheStats
import com.example.webview.TabWebViewPool

enum class ThemeMode {
    SYSTEM, DARK, LIGHT
}

data class ClearDataSelection(
    val history: Boolean = false,
    val cache: Boolean = true,
    val downloads: Boolean = false,
    val cookies: Boolean = false,
    val recentSearches: Boolean = true,
    val formData: Boolean = false,
    val siteData: Boolean = false,
    val dnsCache: Boolean = true,
    val localStorage: Boolean = false,
    val httpAuth: Boolean = false
) {
    val selectedCount: Int
        get() = listOf(
            history,
            cache,
            downloads,
            cookies,
            recentSearches,
            formData,
            siteData,
            dnsCache,
            localStorage,
            httpAuth
        ).count { it }

    val hasAnySelection: Boolean
        get() = selectedCount > 0

    fun encodeKeys(): String = buildList {
        if (history) add("history")
        if (cache) add("cache")
        if (downloads) add("downloads")
        if (cookies) add("cookies")
        if (recentSearches) add("recentSearches")
        if (formData) add("formData")
        if (siteData) add("siteData")
        if (dnsCache) add("dnsCache")
        if (localStorage) add("localStorage")
        if (httpAuth) add("httpAuth")
    }.joinToString(",")

    companion object {
        val NONE = ClearDataSelection(
            history = false,
            cache = false,
            downloads = false,
            cookies = false,
            recentSearches = false,
            formData = false,
            siteData = false,
            dnsCache = false,
            localStorage = false,
            httpAuth = false
        )

        val ALL = ClearDataSelection(
            history = true,
            cache = true,
            downloads = true,
            cookies = true,
            recentSearches = true,
            formData = true,
            siteData = true,
            dnsCache = true,
            localStorage = true,
            httpAuth = true
        )

        fun decodeKeys(raw: String?): ClearDataSelection {
            if (raw.isNullOrBlank()) return NONE
            val tokens = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            return ClearDataSelection(
                history = "history" in tokens,
                cache = "cache" in tokens,
                downloads = "downloads" in tokens,
                cookies = "cookies" in tokens,
                recentSearches = "recentSearches" in tokens,
                formData = "formData" in tokens,
                siteData = "siteData" in tokens,
                dnsCache = "dnsCache" in tokens,
                localStorage = "localStorage" in tokens,
                httpAuth = "httpAuth" in tokens
            )
        }
    }
}

enum class BrowserDestination {
    NONE,
    SETTINGS,
    PRIVACY_DASHBOARD,
    HISTORY,
    DOWNLOADS,
    BOOKMARKS,
    OFFLINE_READING
}

val DEFAULT_BOOKMARK_FOLDERS = listOf(
    BookmarkFolder("folder-all", "All Bookmarks", 0xFF6366F1, isDefault = true),
    BookmarkFolder("folder-mobile", "Mobile Bookmarks", 0xFF10B981, isDefault = true),
    BookmarkFolder("folder-favorites", "Favorites", 0xFFF59E0B, isDefault = true),
    BookmarkFolder("folder-reading", "Reading List", 0xFF3B82F6, isDefault = true),
    BookmarkFolder("folder-tools", "Work & Tools", 0xFFEC4899, isDefault = true)
)

data class DownloadNotificationPill(
    val message: String,
    val showViewButton: Boolean,
    val isError: Boolean = false,
    val id: Long = System.nanoTime()
)

data class BrowserUiState(
    val currentUrl: String = "",
    val searchInput: String = "",
    val isViewingWeb: Boolean = false,
    val webPageTitle: String = "New Tab",
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val speedDials: List<SpeedDialItem> = emptyList(),
    val speedDialFolders: List<HomeIconFolder> = emptyList(),
    val bookmarks: List<BookmarkItem> = emptyList(),
    val homeBookmarkFolders: List<HomeIconFolder> = emptyList(),
    val homeRecentFolders: List<HomeIconFolder> = emptyList(),
    val homeBookmarkOrder: List<String> = emptyList(),
    val homeRecentOrder: List<String> = emptyList(),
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
    val closedTabsHistory: List<ClosedTabEntry> = emptyList(),
    val showClosedTabPopup: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledMode: Boolean = false,
    val materialDesignUi: Boolean = false,
    val uiDesignTier: UiDesignTier = UiDesignTier.NORMAL,
    val blurUiEnabled: Boolean = false,
    val floatingToolbarEnabled: Boolean = false,
    val pillAddressBarEnabled: Boolean = false,
    val floatingAddressBarEnabled: Boolean = false,
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val narrowBarsEnabled: Boolean = false,
    val activeDestination: BrowserDestination = BrowserDestination.NONE,
    val showSettingsScreen: Boolean = false,
    val initialSettingsSubPage: SettingsMenuPage? = null,
    val returnToMenuSheetOnSettingsClose: Boolean = false,
    val showPrivacyDashboardScreen: Boolean = false,
    val showHistoryScreen: Boolean = false,
    val showDownloadScreen: Boolean = false,
    val showBookmarkScreen: Boolean = false,
    val historyItems: List<HistoryItem> = emptyList(),
    val downloadItems: List<DownloadItem> = emptyList(),
    val activeToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    val availableToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
    val activeBottomToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_BOTTOM_TOOL_MENU_IDS,
    val availableBottomToolMenuIds: List<String> = BrowserToolCatalog.DEFAULT_AVAILABLE_BOTTOM_TOOL_MENU_IDS,
    val activeToolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    val availableToolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
    val reduceAnimations: Boolean = false,
    val animationScale: Float = 1f,
    val lastActiveAnimationScale: Float = 1f,
    val animationType: AnimationType = AnimationType.NORMAL,
    val defaultSearchEngine: String = "Google",
    val searchSuggestionsEnabled: Boolean = true,
    val searchSuggestions: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val uiGradientEnabled: Boolean = false,
    val uiGradientId: String? = null,
    val customPrimaryHex: Long? = null,
    val showSpeedDialsOnHome: Boolean = true,
    val showBookmarksOnHome: Boolean = true,
    val showRecentOnHome: Boolean = true,
    val desktopMode: Boolean = false,
    val viewMode: BrowserViewMode = BrowserViewMode.MOBILE,
    val javaScriptEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val forceDarkWeb: Boolean = false,
    val textZoomPercent: Int = 100,
    val webZoomPercent: Int = 100,
    val pinchToZoomEnabled: Boolean = true,
    val textWrapEnabled: Boolean = false,
    val zoomControlsRequested: Boolean = false,
    val isFullscreen: Boolean = false,
    val findInPageRequested: Boolean = false,
    val clearCacheTrigger: Int = 0,
    val clearDataEvent: Pair<Int, ClearDataSelection>? = null,
    val dnsEnabled: Boolean = true,
    val dnsProvider: DnsProvider = DnsProvider.CLOUDFLARE,
    val customDnsServers: List<CustomDnsServer> = emptyList(),
    val activeCustomDnsId: String? = null,
    val proxyEnabled: Boolean = false,
    val proxyServers: List<com.example.proxy.ProxyServer> = emptyList(),
    val activeProxyId: String? = null,
    val proxyBypassRules: String = com.example.proxy.ProxySettings.DEFAULT_BYPASS_RULES,
    val proxyRouteDownloads: Boolean = true,
    val proxyRouteSuggestions: Boolean = true,
    val proxyDirectFallback: Boolean = false,
    val proxyIncognitoOnly: Boolean = false,
    val safeBrowsingEnabled: Boolean = true,
    val httpsOnlyMode: Boolean = true,
    val antiTrackingStrictEnabled: Boolean = false,
    val dataSavingEnabled: Boolean = false,
    val adsBlockedCount: Int = 0,
    val dnsBlockedCount: Int = 0,
    val lastResolvedHost: String? = null,
    val lastResolvedIp: String? = null,
    val lastDnsLatencyMs: Long = 0L,
    val navigationTriggerId: Long = 0L,
    val webCommand: Pair<Long, String>? = null,
    val hideAddressBarOnScroll: Boolean = false,
    val hideToolbarOnScroll: Boolean = false,
    val areWebBarsVisible: Boolean = true,
    val skipAddressBarTransition: Boolean = false,
    val tabPreviews: Map<String, Bitmap> = emptyMap(),
    val wifiOnlyDownloads: Boolean = false,
    val showDownloadPreview: Boolean = true,
    val popupDownloadMenuEnabled: Boolean = true,
    val downloadSwipeGesturesEnabled: Boolean = true,
    val pendingDownloadRequest: PendingDownloadRequest? = null,
    val downloadDirectoryType: String = "Download",
    val downloadTreeUri: String? = null,
    val downloadLocationLabel: String = "Downloads/Browson",
    val maxConcurrentDownloads: Int = BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS,
    val multiThreadEnabled: Boolean = BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED,
    val multiThreadCount: Int = BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT,
    val downloadSpeedLimitKbps: Int = BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS,
    val turtleModeDownloadIds: Set<String> = emptySet(),
    val turtleExcludedDownloadIds: Set<String> = emptySet(),
    val waitForWifiDownloadIds: Set<String> = emptySet(),
    val liveRecordingIds: Set<String> = emptySet(),
    val perFileSpeedLimitsKbps: Map<String, Int> = emptyMap(),
    val pendingDuplicateDownloadPrompt: PendingDuplicateDownloadPrompt? = null,
    val downloadNotificationPill: DownloadNotificationPill? = null,
    val saveLoginDetailsEnabled: Boolean = true,
    val keepWebsitesLoggedIn: Boolean = true,
    val savedLogins: List<SavedLoginEntry> = emptyList(),
    val neverSaveDomains: Set<String> = emptySet(),
    val pendingSaveLoginPrompt: PendingSaveLoginPrompt? = null,
    val siteThemeColorBarEnabled: Boolean = true,
    val showTabPreviews: Boolean = true,
    val appSecurityEnabled: Boolean = true,
    val customSearchEngines: List<CustomSearchEngine> = emptyList(),
    val sessionRestoreMode: SessionRestoreMode = SessionRestoreMode.RESTORE_LAST,
    val suggestionsPrivacyMode: SuggestionsPrivacyMode = SuggestionsPrivacyMode.SEARCH_ENGINE,
    val lockIncognito: Boolean = false,
    val lockSavedLogins: Boolean = false,
    val offlinePages: List<OfflinePageItem> = emptyList(),
    val showOfflineReadingScreen: Boolean = false,
    val siteRulesVersion: Int = 0,
    val visitedDomains: List<String> = emptyList(),
    val externalAppLinkMode: ExternalAppLinkMode = ExternalAppLinkMode.ASK,
    val pullToRefreshEnabled: Boolean = true,
    val swipeToolbarToSwitchTabsEnabled: Boolean = true,
    val mediaGrabberEnabled: Boolean = true,
    val pageMediaSniffingEnabled: Boolean = false,
    val detectHlsStreamsEnabled: Boolean = true,
    val detectAudioMediaEnabled: Boolean = true,
    val mediaFilterEnabled: Boolean = false,
    val mediaFilterMinDurationSec: Int = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC,
    val mediaFilterMinSizeBytes: Long = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES,
    val mediaFilterMaxQualityP: Int = com.example.webview.PageMediaSniffer.DEFAULT_MEDIA_FILTER_MAX_QUALITY_P,
    val backgroundMediaPlaybackEnabled: Boolean = true,
    val isPlayingWebVideo: Boolean = false,
    val playingMediaByTab: Map<String, TabMediaPlaybackState> = emptyMap(),
    val smartTabControlEnabled: Boolean = true,
    val runningTabLimitEnabled: Boolean = false,
    val runningTabLimitCount: Int = 3,
    val tabGroupingEnabled: Boolean = true,
    val tabAnimationEnabled: Boolean = true,
    val tabAnimationScale: Float = 1f,
    val tabFreezeEnabled: Boolean = false,
    val tabFreezeTimeoutMinutes: Int = TabWebViewPool.DEFAULT_TAB_FREEZE_MINUTES,
    val manualFrozenTabIds: Set<String> = emptySet(),
    val timedFrozenTabIds: Set<String> = emptySet(),
    val recentTabOrder: List<String> = listOf("tab-1"),
    val frozenTabIds: Set<String> = emptySet(),
    val stoppedTabIds: Set<String> = emptySet(),
    val tabUsageStats: Map<String, TabWebViewPool.TabUsageMetrics> = emptyMap(),
    val smartCacheEnabled: Boolean = true,
    val clearUnnecessaryCacheOnExit: Boolean = true,
    val autoCleanCache24hEnabled: Boolean = true,
    val autoCleanCache7dEnabled: Boolean = true,
    val autoCleanCache14dEnabled: Boolean = false,
    val clearDataOnExitSelection: ClearDataSelection = ClearDataSelection.NONE,
    val smartCacheStats: SmartCacheStats = SmartCacheStats(),
    val lastCacheCleanupMessage: String? = null,
    val webpageThemeOverrides: Map<String, WebpageThemeOverride> = emptyMap(),
    val webpageNativeDarkByTab: Map<String, Boolean> = emptyMap(),
    val mediaGrabberWishlist: List<String> = emptyList(),
    val mediaGrabberBlacklist: List<String> = emptyList(),
    val autoBackupConfig: AutoBackupConfig = AutoBackupConfig(),
    val isRunningAutoBackup: Boolean = false,
    val homeWallpaperEnabled: Boolean = false,
    val homeWallpapers: List<HomeWallpaperItem> = emptyList(),
    val selectedHomeWallpaperId: String? = null
) {
    val activeHomeWallpaper: HomeWallpaperItem?
        get() = if (homeWallpaperEnabled && !selectedHomeWallpaperId.isNullOrBlank()) {
            homeWallpapers.firstOrNull { it.id == selectedHomeWallpaperId }
                ?: com.example.data.HomeWallpaperStore.findBuiltIn(selectedHomeWallpaperId)
        } else {
            null
        }
    val activeCustomDns: CustomDnsServer?
        get() = customDnsServers.firstOrNull { it.id == activeCustomDnsId }

    val activeDnsLabel: String
        get() = activeCustomDns?.name ?: if (dnsProvider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE.label else dnsProvider.label

    val activeProxyServer: com.example.proxy.ProxyServer?
        get() = proxyServers.firstOrNull { it.id == activeProxyId }

    val activeProxyLabel: String
        get() = activeProxyServer?.name ?: "None"

    val activeTabNavId: Long
        get() {
            val activeList = if (isIncognitoMode) incognitoTabs else tabs
            return activeList.firstOrNull { it.id == activeTabId }?.navId
                ?: (tabs.firstOrNull { it.id == activeTabId } ?: incognitoTabs.firstOrNull { it.id == activeTabId })?.navId
                ?: navigationTriggerId
        }

    val activeWebpageNativeIsDark: Boolean
        get() = webpageNativeDarkByTab[activeTabId] ?: false

    val activeWebpageThemeOverride: WebpageThemeOverride
        get() = webpageThemeOverrides[activeTabId] ?: WebpageThemeOverride.AUTO

    val effectiveWebpageIsDark: Boolean
        get() = when (activeWebpageThemeOverride) {
            WebpageThemeOverride.FORCE_DARK -> true
            WebpageThemeOverride.FORCE_LIGHT -> false
            WebpageThemeOverride.AUTO -> forceDarkWeb || activeWebpageNativeIsDark
        }

    val isAnySecondaryScreenOpen: Boolean
        get() = resolvedDestination != BrowserDestination.NONE

    val resolvedDestination: BrowserDestination
        get() = when {
            activeDestination != BrowserDestination.NONE -> activeDestination
            showSettingsScreen -> BrowserDestination.SETTINGS
            showPrivacyDashboardScreen -> BrowserDestination.PRIVACY_DASHBOARD
            showHistoryScreen -> BrowserDestination.HISTORY
            showDownloadScreen -> BrowserDestination.DOWNLOADS
            showBookmarkScreen -> BrowserDestination.BOOKMARKS
            showOfflineReadingScreen -> BrowserDestination.OFFLINE_READING
            else -> BrowserDestination.NONE
        }

    val isWebpageThemeForced: Boolean
        get() = when (activeWebpageThemeOverride) {
            WebpageThemeOverride.FORCE_DARK, WebpageThemeOverride.FORCE_LIGHT -> true
            WebpageThemeOverride.AUTO -> forceDarkWeb && !activeWebpageNativeIsDark
        }
}
