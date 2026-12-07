package com.example.blocker

enum class AdBlockerMode(
    val label: String,
    val subtitle: String,
    val tierOrder: Int
) {
    NORMAL(
        label = "Normal",
        subtitle = "Normal filters • 4 lists (Ads, Trackers, Privacy, Popups)",
        tierOrder = 0
    ),
    HIGH(
        label = "High",
        subtitle = "High filters • 8 cumulative lists (Normal + High)",
        tierOrder = 1
    ),
    EXTREME(
        label = "Extreme",
        subtitle = "Extreme filters • All 12 cumulative lists (Normal + High + Extreme)",
        tierOrder = 2
    )
}

enum class BlockerCategory(val label: String) {
    ADS("Ad Blocker"),
    TRACKERS("Tracker Blocker"),
    MALWARE("Privacy Protection"),
    POPUPS("Pop-ups & Annoyances")
}

data class FilterListSource(
    val id: String,
    val name: String,
    val url: String,
    val category: BlockerCategory,
    val adMode: AdBlockerMode? = null
)

object BlockerFilterCatalog {
    // 1. ADS BLOCKER (Normal -> High -> Extreme)
    const val URL_EASYLIST = "https://easylist.to/easylist/easylist.txt"
    const val URL_ADGUARD_EXTREME_2 = "https://filters.adtidy.org/extension/chromium/filters/2.txt"
    const val URL_ADGUARD_MOBILE_11 = "https://filters.adtidy.org/extension/ublock/filters/11.txt"

    // 2. TRACKING BLOCKER (Normal -> High -> Extreme)
    const val URL_PETER_LOWE = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=adblockplus&showintro=0&mimetype=plaintext"
    const val URL_EASYPRIVACY = "https://easylist.to/easylist/easyprivacy.txt"
    const val URL_DISCONNECT_TRACKING = "https://s3.amazonaws.com/lists.disconnect.me/simple_tracking.txt"

    // 3. PRIVACY PROTECTION (Normal -> High -> Extreme)
    const val URL_ADGUARD_URL_TRACKING_17 = "https://filters.adtidy.org/extension/ublock/filters/17.txt"
    const val URL_STEVENBLACK_HOSTS = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    const val URL_MALWARE_DOMAIN_BLOCKLIST = "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-agh.txt"

    // 4. POPUPS & ANNOYANCES (Normal -> High -> Extreme)
    const val URL_FANBOY_ANNOYANCE = "https://easylist.to/easylist/fanboy-annoyance.txt"
    const val URL_UBLOCK_ANNOYANCES = "https://ublockorigin.github.io/uAssets/filters/annoyances-others.txt"
    const val URL_UBLOCK_FILTERS = "https://ublockorigin.github.io/uAssets/filters/filters.txt"

    // Legacy constants retained for backward source-reference compatibility
    const val URL_ADGUARD_TRACKER_3 = "https://filters.adtidy.org/extension/ublock/filters/3.txt"
    const val URL_UBLOCK_PRIVACY = "https://ublockorigin.github.io/uAssets/filters/privacy.txt"
    const val URL_URLHAUS_MALWARE = URL_MALWARE_DOMAIN_BLOCKLIST
    const val URL_UBLOCK_BADWARE = "https://ublockorigin.github.io/uAssets/filters/badware.txt"
    const val URL_PHISHING_ARMY = "https://phishing.army/download/phishing_army_blocklist.txt"
    const val URL_ADGUARD_ANNOYANCES_14 = "https://filters.adtidy.org/extension/ublock/filters/14.txt"

    // ADS BLOCKER SOURCES
    private val SOURCE_AD_NORMAL_EASYLIST = FilterListSource(
        id = "ad_easylist",
        name = "EasyList (General Ads)",
        url = URL_EASYLIST,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.NORMAL
    )
    private val SOURCE_AD_HIGH_ADGUARD_BASE = FilterListSource(
        id = "ad_filter_2_high",
        name = "AdGuard Base Filter",
        url = URL_ADGUARD_EXTREME_2,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.HIGH
    )
    private val SOURCE_AD_EXTREME_ADGUARD_MOBILE = FilterListSource(
        id = "ad_filter_11_extreme",
        name = "AdGuard Mobile Ads Filter",
        url = URL_ADGUARD_MOBILE_11,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.EXTREME
    )

    // TRACKING BLOCKER SOURCES
    private val SOURCE_TRACKER_NORMAL_PETER_LOWE = FilterListSource(
        id = "tracker_peter_lowe",
        name = "Peter Lowe's Ad & Tracking List",
        url = URL_PETER_LOWE,
        category = BlockerCategory.TRACKERS,
        adMode = AdBlockerMode.NORMAL
    )
    private val SOURCE_TRACKER_HIGH_EASYPRIVACY = FilterListSource(
        id = "tracker_easyprivacy",
        name = "EasyPrivacy",
        url = URL_EASYPRIVACY,
        category = BlockerCategory.TRACKERS,
        adMode = AdBlockerMode.HIGH
    )
    private val SOURCE_TRACKER_EXTREME_DISCONNECT = FilterListSource(
        id = "tracker_disconnect",
        name = "Disconnect.me Privacy List",
        url = URL_DISCONNECT_TRACKING,
        category = BlockerCategory.TRACKERS,
        adMode = AdBlockerMode.EXTREME
    )

    // PRIVACY PROTECTION SOURCES
    private val SOURCE_PRIVACY_NORMAL_URL_TRACKING = FilterListSource(
        id = "privacy_adguard_url_17",
        name = "AdGuard URL Tracking Protection",
        url = URL_ADGUARD_URL_TRACKING_17,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.NORMAL
    )
    private val SOURCE_PRIVACY_HIGH_STEVENBLACK = FilterListSource(
        id = "privacy_stevenblack",
        name = "Steven Black's Unified Hosts",
        url = URL_STEVENBLACK_HOSTS,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.HIGH
    )
    private val SOURCE_PRIVACY_EXTREME_MALWARE = FilterListSource(
        id = "privacy_malware_blocklist",
        name = "Malware Domain Blocklist",
        url = URL_MALWARE_DOMAIN_BLOCKLIST,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.EXTREME
    )

    // POPUPS & ANNOYANCES SOURCES
    private val SOURCE_POPUP_NORMAL_FANBOY = FilterListSource(
        id = "popup_fanboy_annoyance",
        name = "Fanboy's Annoyance List",
        url = URL_FANBOY_ANNOYANCE,
        category = BlockerCategory.POPUPS,
        adMode = AdBlockerMode.NORMAL
    )
    private val SOURCE_POPUP_HIGH_UBLOCK_ANNOYANCES = FilterListSource(
        id = "popup_ublock_annoyances",
        name = "uBlock Annoyances",
        url = URL_UBLOCK_ANNOYANCES,
        category = BlockerCategory.POPUPS,
        adMode = AdBlockerMode.HIGH
    )
    private val SOURCE_POPUP_EXTREME_UBLOCK_MAIN = FilterListSource(
        id = "popup_ublock_main_filters",
        name = "uBlock Origin Main Filter List",
        url = URL_UBLOCK_FILTERS,
        category = BlockerCategory.POPUPS,
        adMode = AdBlockerMode.EXTREME
    )

    val ADS_SOURCES = listOf(
        SOURCE_AD_NORMAL_EASYLIST,
        SOURCE_AD_HIGH_ADGUARD_BASE,
        SOURCE_AD_EXTREME_ADGUARD_MOBILE
    )

    val TRACKER_SOURCES = listOf(
        SOURCE_TRACKER_NORMAL_PETER_LOWE,
        SOURCE_TRACKER_HIGH_EASYPRIVACY,
        SOURCE_TRACKER_EXTREME_DISCONNECT
    )

    val MALWARE_SOURCES = listOf(
        SOURCE_PRIVACY_NORMAL_URL_TRACKING,
        SOURCE_PRIVACY_HIGH_STEVENBLACK,
        SOURCE_PRIVACY_EXTREME_MALWARE
    )

    val POPUP_SOURCES = listOf(
        SOURCE_POPUP_NORMAL_FANBOY,
        SOURCE_POPUP_HIGH_UBLOCK_ANNOYANCES,
        SOURCE_POPUP_EXTREME_UBLOCK_MAIN
    )

    fun sourcesForCategory(category: BlockerCategory): List<FilterListSource> = when (category) {
        BlockerCategory.ADS -> ADS_SOURCES
        BlockerCategory.TRACKERS -> TRACKER_SOURCES
        BlockerCategory.MALWARE -> MALWARE_SOURCES
        BlockerCategory.POPUPS -> POPUP_SOURCES
    }

    fun sourcesForCategoryAndMode(category: BlockerCategory, mode: AdBlockerMode): List<FilterListSource> {
        return sourcesForCategory(category).filter { (it.adMode?.tierOrder ?: 0) <= mode.tierOrder }
    }

    fun sourcesForAdMode(mode: AdBlockerMode): List<FilterListSource> {
        return sourcesForCategoryAndMode(BlockerCategory.ADS, mode)
    }

    fun activeSources(
        adBlockerEnabled: Boolean,
        adBlockerMode: AdBlockerMode,
        trackerEnabled: Boolean,
        malwareEnabled: Boolean,
        popupEnabled: Boolean,
        useAllFilterLists: Boolean = false
    ): List<FilterListSource> {
        val effectiveMode = if (useAllFilterLists) AdBlockerMode.EXTREME else adBlockerMode
        val result = mutableListOf<FilterListSource>()
        if (adBlockerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.ADS, effectiveMode)
        if (trackerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.TRACKERS, effectiveMode)
        if (malwareEnabled) result += sourcesForCategoryAndMode(BlockerCategory.MALWARE, effectiveMode)
        if (popupEnabled) result += sourcesForCategoryAndMode(BlockerCategory.POPUPS, effectiveMode)
        return result
    }

    val ALL_UNIQUE_SOURCES: List<FilterListSource> = (
        ADS_SOURCES +
            TRACKER_SOURCES +
            MALWARE_SOURCES +
            POPUP_SOURCES
        ).distinctBy { it.id }
}

enum class BlockerResourceType(val mask: Int) {
    OTHER(1 shl 0),
    SCRIPT(1 shl 1),
    STYLESHEET(1 shl 2),
    IMAGE(1 shl 3),
    XHR(1 shl 4),
    SUBDOCUMENT(1 shl 5);

    companion object {
        const val MASK_ALL: Int = (1 shl 6) - 1
    }
}

data class CustomFilterList(
    val id: String,
    val name: String,
    val category: BlockerCategory = BlockerCategory.ADS,
    val ruleCount: Int = 0,
    val enabled: Boolean = true,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class FilterSourceStatus(
    val source: FilterListSource,
    val ruleCount: Int = 0,
    val isCached: Boolean = false,
    val lastUpdatedMillis: Long = 0L,
    val isUpdating: Boolean = false,
    val errorMessage: String? = null
)

data class BlockerSettingsState(
    val adBlockerEnabled: Boolean = true,
    val adBlockerMode: AdBlockerMode = AdBlockerMode.NORMAL,
    val trackerBlockerEnabled: Boolean = true,
    val malwareBlockerEnabled: Boolean = true,
    val popupBlockerEnabled: Boolean = true,
    val autoUpdateFilters: Boolean = true,
    val useAllFilterLists: Boolean = false,
    val isSyncing: Boolean = false,
    val totalRulesLoaded: Int = 0,
    val adsRulesCount: Int = 0,
    val trackerRulesCount: Int = 0,
    val malwareRulesCount: Int = 0,
    val popupRulesCount: Int = 0,
    val blockedAdsCount: Int = 0,
    val blockedYouTubeAdsCount: Int = 0,
    val blockedTrackersCount: Int = 0,
    val blockedMalwareCount: Int = 0,
    val blockedPopupsCount: Int = 0,
    val youTubeAdBlockerAlwaysOn: Boolean = YouTubeAdBlocker.ALWAYS_ENABLED,
    val lastSyncMillis: Long = 0L,
    val syncStatusMessage: String = "Baseline rules active",
    val sourceStatuses: List<FilterSourceStatus> = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map {
        FilterSourceStatus(source = it)
    },
    val customFilterLists: List<CustomFilterList> = emptyList(),
    val recentBlockedEvents: List<PrivacyBlockEvent> = emptyList()
) {
    val totalBlockedCount: Int
        get() = blockedAdsCount + blockedTrackersCount + blockedMalwareCount + blockedPopupsCount

    val anyBlockerEnabled: Boolean
        get() = adBlockerEnabled || trackerBlockerEnabled || malwareBlockerEnabled || popupBlockerEnabled
}

data class PrivacyBlockEvent(
    val id: String,
    val timestampMs: Long,
    val host: String,
    val pageHost: String,
    val categoryLabel: String,
    val category: BlockerCategory?,
    val matchedRule: String
)

data class BlockDecision(
    val category: BlockerCategory,
    val matchedRule: String,
    val matchedHost: String,
    val resourceType: BlockerResourceType = BlockerResourceType.OTHER
)
