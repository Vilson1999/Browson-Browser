package com.example.blocker

enum class AdBlockerMode(
    val label: String,
    val subtitle: String,
    val ramEstimate: String,
    val tierOrder: Int
) {
    NORMAL(
        label = "Normal",
        subtitle = "Lite (~5–10 MB RAM) • Instant lookup, zero lag",
        ramEstimate = "~5–10 MB RAM. Instant lookup, zero lag.",
        tierOrder = 0
    ),
    HIGH(
        label = "High",
        subtitle = "Balanced (~20–30 MB RAM) • Best daily driver balance",
        ramEstimate = "~20–30 MB RAM. Best daily driver balance.",
        tierOrder = 1
    ),
    EXTREME(
        label = "Extreme",
        subtitle = "Heavy-Lite (~40–55 MB RAM) • Maximum mobile protection",
        ramEstimate = "~40–55 MB RAM. Maximum mobile protection without crashing low-RAM devices.",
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
    val adMode: AdBlockerMode? = null,
    val cssInjected: Boolean = false
)

/**
 * Curated, non-duplicative filter list catalog tailored specifically for Android WebView.
 *
 * Excludes desktop/extension-only or redundant heavy lists (e.g., StevenBlack multi-hundred-thousand hosts,
 * uBlock Main filter scriptlets) that either duplicate coverage or rely on unsupported WebView hooks.
 */
object BlockerFilterCatalog {
    // Normal (Lite): Peter Lowe + AdGuard Mobile Ads + Disconnect.me Privacy (Popups rely on WebView popup blocker)
    const val URL_PETER_LOWE = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext"
    const val URL_ADGUARD_MOBILE_11 = "https://filters.adtidy.org/extension/ublock/filters/11.txt"
    const val URL_DISCONNECT_TRACKING = "https://s3.amazonaws.com/lists.disconnect.me/simple_tracking.txt"

    // High (Balanced): EasyList + AdGuard Mobile Ads + uBlock Annoyances (CSS) + EasyPrivacy + AdGuard URL Tracking
    const val URL_EASYLIST = "https://easylist.to/easylist/easylist.txt"
    const val URL_UBLOCK_ANNOYANCES = "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/annoyances.txt"
    const val URL_EASYPRIVACY = "https://easylist.to/easylist/easyprivacy.txt"
    const val URL_ADGUARD_URL_TRACKING_17 = "https://filters.adtidy.org/extension/ublock/filters/17.txt"

    // Extreme (Heavy-Lite): AdGuard Base + AdGuard Mobile Ads + Fanboy's Annoyance + EasyPrivacy + URL Tracking + AdGuard Malware
    const val URL_ADGUARD_EXTREME_2 = "https://filters.adtidy.org/extension/chromium/filters/2.txt"
    const val URL_FANBOY_ANNOYANCE = "https://easylist.to/easylist/fanboy-annoyance.txt"
    const val URL_ADGUARD_MALWARE_4 = "https://filters.adtidy.org/extension/ublock/filters/4.txt"
    const val URL_MALWARE_DOMAIN_BLOCKLIST = URL_ADGUARD_MALWARE_4

    private val SOURCE_PETER_LOWE_ADS = FilterListSource(
        id = "ads_peter_lowe",
        name = "Peter Lowe’s Ad & Tracking List",
        url = URL_PETER_LOWE,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.NORMAL
    )

    private val SOURCE_PETER_LOWE_TRACKER_FALLBACK = FilterListSource(
        id = "tracker_peter_lowe",
        name = "Peter Lowe’s Ad & Tracking List",
        url = URL_PETER_LOWE,
        category = BlockerCategory.TRACKERS,
        adMode = AdBlockerMode.NORMAL
    )

    private val SOURCE_ADGUARD_MOBILE_ADS = FilterListSource(
        id = "ads_adguard_mobile_11",
        name = "AdGuard Mobile Ads",
        url = URL_ADGUARD_MOBILE_11,
        category = BlockerCategory.ADS,
        adMode = null // Included across all modes cleanly without duplication
    )

    private val SOURCE_EASYLIST_ADS = FilterListSource(
        id = "ads_easylist",
        name = "EasyList",
        url = URL_EASYLIST,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.HIGH
    )

    private val SOURCE_ADGUARD_BASE_ADS = FilterListSource(
        id = "ads_adguard_base_2",
        name = "AdGuard Base (filters/2.txt)",
        url = URL_ADGUARD_EXTREME_2,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.EXTREME
    )

    private val SOURCE_UBLOCK_ANNOYANCES = FilterListSource(
        id = "popup_ublock_annoyances",
        name = "uBlock Annoyances (CSS-injected)",
        url = URL_UBLOCK_ANNOYANCES,
        category = BlockerCategory.POPUPS,
        adMode = AdBlockerMode.HIGH,
        cssInjected = true
    )

    private val SOURCE_FANBOY_ANNOYANCE = FilterListSource(
        id = "popup_fanboy_annoyance",
        name = "Fanboy's Annoyance List",
        url = URL_FANBOY_ANNOYANCE,
        category = BlockerCategory.POPUPS,
        adMode = AdBlockerMode.EXTREME,
        cssInjected = true
    )

    private val SOURCE_EASYPRIVACY = FilterListSource(
        id = "tracker_easyprivacy",
        name = "EasyPrivacy",
        url = URL_EASYPRIVACY,
        category = BlockerCategory.TRACKERS,
        adMode = AdBlockerMode.HIGH
    )

    private val SOURCE_DISCONNECT_PRIVACY = FilterListSource(
        id = "privacy_disconnect",
        name = "Disconnect.me Privacy",
        url = URL_DISCONNECT_TRACKING,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.NORMAL
    )

    private val SOURCE_ADGUARD_URL_TRACKING = FilterListSource(
        id = "privacy_adguard_url_17",
        name = "AdGuard URL Tracking (filters/17.txt)",
        url = URL_ADGUARD_URL_TRACKING_17,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.HIGH
    )

    private val SOURCE_ADGUARD_MALWARE = FilterListSource(
        id = "privacy_adguard_malware_4",
        name = "AdGuard Malware (filters/4.txt)",
        url = URL_ADGUARD_MALWARE_4,
        category = BlockerCategory.MALWARE,
        adMode = AdBlockerMode.EXTREME
    )

    val ADS_SOURCES = listOf(
        SOURCE_PETER_LOWE_ADS,
        SOURCE_EASYLIST_ADS,
        SOURCE_ADGUARD_BASE_ADS,
        SOURCE_ADGUARD_MOBILE_ADS
    )

    val TRACKER_SOURCES = listOf(
        SOURCE_PETER_LOWE_TRACKER_FALLBACK,
        SOURCE_EASYPRIVACY
    )

    val MALWARE_SOURCES = listOf(
        SOURCE_DISCONNECT_PRIVACY,
        SOURCE_ADGUARD_URL_TRACKING,
        SOURCE_ADGUARD_MALWARE
    )

    val POPUP_SOURCES = listOf(
        SOURCE_UBLOCK_ANNOYANCES,
        SOURCE_FANBOY_ANNOYANCE
    )

    fun sourcesForCategory(category: BlockerCategory): List<FilterListSource> = when (category) {
        BlockerCategory.ADS -> ADS_SOURCES
        BlockerCategory.TRACKERS -> TRACKER_SOURCES
        BlockerCategory.MALWARE -> MALWARE_SOURCES
        BlockerCategory.POPUPS -> POPUP_SOURCES
    }

    /**
     * Exact WebView-tuned sources for a given category and mode (non-duplicative).
     */
    fun sourcesForCategoryAndMode(category: BlockerCategory, mode: AdBlockerMode): List<FilterListSource> {
        return when (category) {
            BlockerCategory.ADS -> when (mode) {
                AdBlockerMode.NORMAL -> listOf(SOURCE_PETER_LOWE_ADS, SOURCE_ADGUARD_MOBILE_ADS)
                AdBlockerMode.HIGH -> listOf(SOURCE_EASYLIST_ADS, SOURCE_ADGUARD_MOBILE_ADS)
                AdBlockerMode.EXTREME -> listOf(SOURCE_ADGUARD_BASE_ADS, SOURCE_ADGUARD_MOBILE_ADS)
            }
            BlockerCategory.POPUPS -> when (mode) {
                // Normal relies on Android WebView popup blocker without heavy annoyance lists
                AdBlockerMode.NORMAL -> emptyList()
                AdBlockerMode.HIGH -> listOf(SOURCE_UBLOCK_ANNOYANCES)
                AdBlockerMode.EXTREME -> listOf(SOURCE_FANBOY_ANNOYANCE)
            }
            BlockerCategory.TRACKERS -> when (mode) {
                // Covered by Peter Lowe in Normal mode; EasyPrivacy in High & Extreme
                AdBlockerMode.NORMAL -> listOf(SOURCE_PETER_LOWE_TRACKER_FALLBACK)
                AdBlockerMode.HIGH, AdBlockerMode.EXTREME -> listOf(SOURCE_EASYPRIVACY)
            }
            BlockerCategory.MALWARE -> when (mode) {
                AdBlockerMode.NORMAL -> listOf(SOURCE_DISCONNECT_PRIVACY)
                AdBlockerMode.HIGH -> listOf(SOURCE_ADGUARD_URL_TRACKING)
                AdBlockerMode.EXTREME -> listOf(SOURCE_ADGUARD_URL_TRACKING, SOURCE_ADGUARD_MALWARE)
            }
        }
    }

    fun sourcesForAdMode(mode: AdBlockerMode): List<FilterListSource> {
        return sourcesForCategoryAndMode(BlockerCategory.ADS, mode)
    }

    /**
     * Returns deduplicated active filter list sources for the selected mode and enabled toggles.
     * Each filter URL appears at most once (e.g., Peter Lowe covers both Ads & Trackers in Normal mode
     * without downloading or storing a duplicate copy).
     */
    fun activeSources(
        adBlockerEnabled: Boolean,
        adBlockerMode: AdBlockerMode,
        trackerEnabled: Boolean,
        malwareEnabled: Boolean,
        popupEnabled: Boolean,
        @Suppress("UNUSED_PARAMETER") useAllFilterLists: Boolean = false
    ): List<FilterListSource> {
        val result = mutableListOf<FilterListSource>()
        if (adBlockerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.ADS, adBlockerMode)
        if (trackerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.TRACKERS, adBlockerMode)
        if (malwareEnabled) result += sourcesForCategoryAndMode(BlockerCategory.MALWARE, adBlockerMode)
        if (popupEnabled) result += sourcesForCategoryAndMode(BlockerCategory.POPUPS, adBlockerMode)
        return result.distinctBy { it.url }
    }

    val ALL_UNIQUE_SOURCES: List<FilterListSource> = (
        ADS_SOURCES +
            TRACKER_SOURCES +
            MALWARE_SOURCES +
            POPUP_SOURCES
        ).distinctBy { it.url }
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
    val syncStatusMessage: String = "Protection active",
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
