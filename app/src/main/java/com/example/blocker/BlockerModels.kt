package com.example.blocker

enum class AdBlockerMode(
    val label: String,
    val subtitle: String
) {
    NORMAL(
        label = "Normal",
        subtitle = "EasyList"
    ),
    HIGH(
        label = "High",
        subtitle = "EasyList + uBlock"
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
    const val URL_ADGUARD_TRACKER_17 = "https://filters.adtidy.org/extension/ublock/filters/17.txt"
    const val URL_STEVENBLACK_HOSTS = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts"
    const val URL_ADGUARD_MALWARE_4 = "https://filters.adtidy.org/extension/ublock/filters/4.txt"
    const val URL_ADGUARD_POPUPS_3 = "https://filters.adtidy.org/extension/ublock/filters/3.txt"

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
        adMode = AdBlockerMode.HIGH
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

    val AD_HIGH_SOURCES = listOf(SOURCE_EASYLIST, SOURCE_UBLOCK)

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
            id = "tracker_filter_17",
            name = "AdGuard Tracking Filter 17",
            url = URL_ADGUARD_TRACKER_17,
            category = BlockerCategory.TRACKERS
        )
    )

    val MALWARE_SOURCES = listOf(
        FilterListSource(
            id = "malware_stevenblack",
            name = "StevenBlack Hosts",
            url = URL_STEVENBLACK_HOSTS,
            category = BlockerCategory.MALWARE
        ),
        FilterListSource(
            id = "malware_filter_4",
            name = "AdGuard Malware Filter 4",
            url = URL_ADGUARD_MALWARE_4,
            category = BlockerCategory.MALWARE
        )
    )

    val POPUP_SOURCES = listOf(
        FilterListSource(
            id = "popup_filter_3",
            name = "AdGuard Pop-ups Filter 3",
            url = URL_ADGUARD_POPUPS_3,
            category = BlockerCategory.POPUPS
        )
    )

    fun sourcesForAdMode(mode: AdBlockerMode): List<FilterListSource> {
        return when (mode) {
            AdBlockerMode.NORMAL -> AD_NORMAL_SOURCES
            AdBlockerMode.HIGH -> AD_HIGH_SOURCES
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
                result += (AD_NORMAL_SOURCES + AD_HIGH_SOURCES + AD_EXTREME_SOURCES).distinctBy { it.url }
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
            AD_HIGH_SOURCES +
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
    val customFilterLists: List<CustomFilterList> = emptyList()
) {
    val totalBlockedCount: Int
        get() = blockedAdsCount + blockedTrackersCount + blockedMalwareCount + blockedPopupsCount

    val anyBlockerEnabled: Boolean
        get() = adBlockerEnabled || trackerBlockerEnabled || malwareBlockerEnabled || popupBlockerEnabled
}

data class BlockDecision(
    val category: BlockerCategory,
    val matchedRule: String,
    val matchedHost: String,
    val resourceType: BlockerResourceType = BlockerResourceType.OTHER
)
