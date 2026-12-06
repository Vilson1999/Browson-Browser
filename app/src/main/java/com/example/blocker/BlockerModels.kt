package com.example.blocker

enum class AdBlockerMode(
    val label: String,
    val subtitle: String
) {
    BALANCED(
        label = "Balanced",
        subtitle = "EasyList + uBlock"
    ),
    NORMAL(
        label = "Normal",
        subtitle = "EasyList"
    ),
    EXTREME(
        label = "Extreme",
        subtitle = "uBlock + EasyList + AdGuard"
    )
}

enum class BlockerCategory(val label: String) {
    ADS("Ad Blocker"),
    TRACKERS("Tracker Blocker"),
    MALWARE("Malware & Security"),
    POPUPS("Pop-ups Blocker")
}

data class FilterListSource(
    val id: String,
    val name: String,
    val url: String,
    val category: BlockerCategory,
    val adMode: AdBlockerMode? = null
)

object BlockerFilterCatalog {
    const val URL_EASYLIST = "https://easylist.to/easylist/easylist.txt"
    const val URL_UBLOCK_FILTERS = "https://ublockorigin.github.io/uAssets/filters/filters.txt"
    const val URL_ADGUARD_MOBILE_11 = "https://filters.adtidy.org/extension/ublock/filters/11.txt"
    const val URL_ADGUARD_EXTREME_2 = "https://filters.adtidy.org/extension/chromium/filters/2.txt"

    const val URL_EASYPRIVACY = "https://easylist.to/easylist/easyprivacy.txt"
    const val URL_ADGUARD_TRACKER_3 = "https://filters.adtidy.org/extension/ublock/filters/3.txt"
    const val URL_UBLOCK_PRIVACY = "https://ublockorigin.github.io/uAssets/filters/privacy.txt"

    const val URL_URLHAUS_MALWARE = "https://malware-filter.gitlab.io/malware-filter/urlhaus-filter-agh.txt"
    const val URL_UBLOCK_BADWARE = "https://ublockorigin.github.io/uAssets/filters/badware.txt"
    const val URL_PHISHING_ARMY = "https://phishing.army/download/phishing_army_blocklist.txt"
    const val URL_STEVENBLACK_HOSTS = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"

    const val URL_ADGUARD_ANNOYANCES_14 = "https://filters.adtidy.org/extension/ublock/filters/14.txt"
    const val URL_UBLOCK_ANNOYANCES = "https://ublockorigin.github.io/uAssets/filters/annoyances-others.txt"

    private val SOURCE_EASYLIST = FilterListSource(
        id = "ad_easylist",
        name = "EasyList",
        url = URL_EASYLIST,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.NORMAL
    )

    private val SOURCE_UBLOCK = FilterListSource(
        id = "ad_ublock_filters",
        name = "uBlock Origin Filters",
        url = URL_UBLOCK_FILTERS,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.BALANCED
    )

    private val SOURCE_ADGUARD_BASE_2 = FilterListSource(
        id = "ad_filter_2_extreme",
        name = "AdGuard Base Filter",
        url = URL_ADGUARD_EXTREME_2,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.EXTREME
    )

    private val SOURCE_ADGUARD_MOBILE_11 = FilterListSource(
        id = "ad_filter_11_extreme",
        name = "AdGuard Mobile Ads Filter",
        url = URL_ADGUARD_MOBILE_11,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.EXTREME
    )

    val AD_NORMAL_SOURCES = listOf(SOURCE_EASYLIST)

    val AD_BALANCED_SOURCES = listOf(SOURCE_EASYLIST, SOURCE_UBLOCK)

    val AD_EXTREME_SOURCES = listOf(
        SOURCE_UBLOCK,
        SOURCE_EASYLIST,
        SOURCE_ADGUARD_BASE_2,
        SOURCE_ADGUARD_MOBILE_11
    )

    val TRACKER_SOURCES = listOf(
        FilterListSource(
            id = "tracker_easyprivacy",
            name = "EasyPrivacy",
            url = URL_EASYPRIVACY,
            category = BlockerCategory.TRACKERS
        ),
        FilterListSource(
            id = "tracker_adguard_3",
            name = "AdGuard Tracking Protection",
            url = URL_ADGUARD_TRACKER_3,
            category = BlockerCategory.TRACKERS
        ),
        FilterListSource(
            id = "tracker_ublock_privacy",
            name = "uBlock Origin Privacy",
            url = URL_UBLOCK_PRIVACY,
            category = BlockerCategory.TRACKERS
        )
    )

    val MALWARE_SOURCES = listOf(
        FilterListSource(
            id = "malware_urlhaus",
            name = "URLhaus Malicious URLs",
            url = URL_URLHAUS_MALWARE,
            category = BlockerCategory.MALWARE
        ),
        FilterListSource(
            id = "malware_ublock_badware",
            name = "uBlock Origin Badware Risks",
            url = URL_UBLOCK_BADWARE,
            category = BlockerCategory.MALWARE
        ),
        FilterListSource(
            id = "malware_phishing_army",
            name = "Phishing Army Blocklist",
            url = URL_PHISHING_ARMY,
            category = BlockerCategory.MALWARE
        ),
        FilterListSource(
            id = "malware_stevenblack",
            name = "StevenBlack Hosts",
            url = URL_STEVENBLACK_HOSTS,
            category = BlockerCategory.MALWARE
        )
    )

    val POPUP_SOURCES = listOf(
        FilterListSource(
            id = "popup_adguard_14",
            name = "AdGuard Annoyances & Pop-ups",
            url = URL_ADGUARD_ANNOYANCES_14,
            category = BlockerCategory.POPUPS
        ),
        FilterListSource(
            id = "popup_ublock_annoyances",
            name = "uBlock Origin Annoyances",
            url = URL_UBLOCK_ANNOYANCES,
            category = BlockerCategory.POPUPS
        )
    )

    fun sourcesForAdMode(mode: AdBlockerMode): List<FilterListSource> {
        return when (mode) {
            AdBlockerMode.BALANCED -> AD_BALANCED_SOURCES
            AdBlockerMode.NORMAL -> AD_NORMAL_SOURCES
            AdBlockerMode.EXTREME -> AD_EXTREME_SOURCES
        }
    }

    fun activeSources(
        adBlockerEnabled: Boolean,
        adBlockerMode: AdBlockerMode,
        trackerEnabled: Boolean,
        malwareEnabled: Boolean,
        popupEnabled: Boolean,
        useAllFilterLists: Boolean = false
    ): List<FilterListSource> {
        val result = mutableListOf<FilterListSource>()
        if (adBlockerEnabled) {
            if (useAllFilterLists) {
                result += (AD_NORMAL_SOURCES + AD_BALANCED_SOURCES + AD_EXTREME_SOURCES).distinctBy { it.url }
            } else {
                result += sourcesForAdMode(adBlockerMode)
            }
        }
        if (trackerEnabled) result += TRACKER_SOURCES
        if (malwareEnabled) result += MALWARE_SOURCES
        if (popupEnabled) result += POPUP_SOURCES
        return result
    }

    val ALL_UNIQUE_SOURCES: List<FilterListSource> = (
        AD_NORMAL_SOURCES +
            AD_BALANCED_SOURCES +
            AD_EXTREME_SOURCES +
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
    val blockedTrackersCount: Int = 0,
    val blockedMalwareCount: Int = 0,
    val blockedPopupsCount: Int = 0,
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
