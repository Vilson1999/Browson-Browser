package com.example.blocker

enum class AdBlockerMode(
    val label: String,
    val subtitle: String,
    val ramEstimate: String,
    val tierOrder: Int
) {
    LITE(
        label = "Lite",
        subtitle = "Diamond Lite (85%–90% ads) • ~5–7 MB RAM, fast & light",
        ramEstimate = "~5–7 MB RAM. Fast lookup, light footprint.",
        tierOrder = 0
    ),
    NORMAL(
        label = "Normal",
        subtitle = "Diamond Normal (90%–95% ads) • ~10–14 MB RAM, balanced",
        ramEstimate = "~10–14 MB RAM. Best daily driver balance.",
        tierOrder = 1
    ),
    HIGH(
        label = "High",
        subtitle = "Diamond High (95%–99% ads) • ~14–24 MB RAM, maximum shield",
        ramEstimate = "~14–24 MB RAM. Maximum mobile WebView protection.",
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
    val assetPath: String,
    val category: BlockerCategory,
    val adMode: AdBlockerMode? = null,
    val cssInjected: Boolean = false
)

/**
 * Bundled, pre-compacted Diamond Filter Suite catalog tailored for Android WebView.
 *
 * Uses parent-domain subsumption, domain-first URL pruning, and 100% WebView-compatible rules
 * with zero redundant legacy lists or unsupported extension scriptlets.
 */
object BlockerFilterCatalog {
    const val ASSET_DIAMOND_ADS_LITE = "diamond_filters/diamond_ads_lite.txt"
    const val ASSET_DIAMOND_ADS_NORMAL = "diamond_filters/diamond_ads_normal.txt"
    const val ASSET_DIAMOND_ADS_HIGH = "diamond_filters/diamond_ads_high.txt"
    const val ASSET_DIAMOND_POPUPS = "diamond_filters/diamond_popups.txt"
    const val ASSET_DIAMOND_TRACKERS = "diamond_filters/diamond_trackers.txt"
    const val ASSET_DIAMOND_PRIVACY = "diamond_filters/diamond_privacy.txt"

    const val ASSET_DIAMOND_ADS_SHARED_GZ = "diamond_filters/diamond_ads_shared.gzbin"
    const val ASSET_DIAMOND_ADS_NH_GZ = "diamond_filters/diamond_ads_nh.gzbin"

    fun assetChunksFor(assetPath: String): List<String> = when (assetPath) {
        ASSET_DIAMOND_ADS_LITE -> listOf(ASSET_DIAMOND_ADS_SHARED_GZ, "diamond_filters/diamond_ads_lite.gzbin")
        ASSET_DIAMOND_ADS_NORMAL -> listOf(ASSET_DIAMOND_ADS_SHARED_GZ, ASSET_DIAMOND_ADS_NH_GZ, "diamond_filters/diamond_ads_normal.gzbin")
        ASSET_DIAMOND_ADS_HIGH -> listOf(ASSET_DIAMOND_ADS_SHARED_GZ, ASSET_DIAMOND_ADS_NH_GZ, "diamond_filters/diamond_ads_high.gzbin")
        ASSET_DIAMOND_POPUPS -> listOf("diamond_filters/diamond_popups.gzbin")
        ASSET_DIAMOND_TRACKERS -> listOf("diamond_filters/diamond_trackers.gzbin")
        ASSET_DIAMOND_PRIVACY -> listOf("diamond_filters/diamond_privacy.gzbin")
        else -> listOf(assetPath)
    }

    fun openAssetChunks(context: android.content.Context, assetPath: String): List<java.io.BufferedReader> =
        assetChunksFor(assetPath).map { chunkPath ->
            val stream = context.assets.open(chunkPath)
            val decoded = if (chunkPath.endsWith(".gzbin", ignoreCase = true) || chunkPath.endsWith(".gz", ignoreCase = true)) {
                java.util.zip.GZIPInputStream(stream)
            } else {
                stream
            }
            decoded.bufferedReader(Charsets.UTF_8)
        }

    const val URL_DIAMOND_ADS_LITE = "asset://$ASSET_DIAMOND_ADS_LITE"
    const val URL_DIAMOND_ADS_NORMAL = "asset://$ASSET_DIAMOND_ADS_NORMAL"
    const val URL_DIAMOND_ADS_HIGH = "asset://$ASSET_DIAMOND_ADS_HIGH"
    const val URL_DIAMOND_POPUPS = "asset://$ASSET_DIAMOND_POPUPS"
    const val URL_DIAMOND_TRACKERS = "asset://$ASSET_DIAMOND_TRACKERS"
    const val URL_DIAMOND_PRIVACY = "asset://$ASSET_DIAMOND_PRIVACY"

    private val SOURCE_DIAMOND_ADS_LITE = FilterListSource(
        id = "diamond_ads_lite",
        name = "Diamond Ads Filter (Lite)",
        url = URL_DIAMOND_ADS_LITE,
        assetPath = ASSET_DIAMOND_ADS_LITE,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.LITE,
        cssInjected = true
    )

    private val SOURCE_DIAMOND_ADS_NORMAL = FilterListSource(
        id = "diamond_ads_normal",
        name = "Diamond Ads Filter (Normal)",
        url = URL_DIAMOND_ADS_NORMAL,
        assetPath = ASSET_DIAMOND_ADS_NORMAL,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.NORMAL,
        cssInjected = true
    )

    private val SOURCE_DIAMOND_ADS_HIGH = FilterListSource(
        id = "diamond_ads_high",
        name = "Diamond Ads Filter (High)",
        url = URL_DIAMOND_ADS_HIGH,
        assetPath = ASSET_DIAMOND_ADS_HIGH,
        category = BlockerCategory.ADS,
        adMode = AdBlockerMode.HIGH,
        cssInjected = true
    )

    private val SOURCE_DIAMOND_POPUPS = FilterListSource(
        id = "diamond_popups",
        name = "Diamond Pop-up Filter",
        url = URL_DIAMOND_POPUPS,
        assetPath = ASSET_DIAMOND_POPUPS,
        category = BlockerCategory.POPUPS,
        adMode = null,
        cssInjected = true
    )

    private val SOURCE_DIAMOND_TRACKERS = FilterListSource(
        id = "diamond_trackers",
        name = "Diamond Tracker Filter",
        url = URL_DIAMOND_TRACKERS,
        assetPath = ASSET_DIAMOND_TRACKERS,
        category = BlockerCategory.TRACKERS,
        adMode = null,
        cssInjected = false
    )

    private val SOURCE_DIAMOND_PRIVACY = FilterListSource(
        id = "diamond_privacy",
        name = "Diamond Privacy Filter",
        url = URL_DIAMOND_PRIVACY,
        assetPath = ASSET_DIAMOND_PRIVACY,
        category = BlockerCategory.MALWARE,
        adMode = null,
        cssInjected = false
    )

    val ADS_SOURCES = listOf(
        SOURCE_DIAMOND_ADS_LITE,
        SOURCE_DIAMOND_ADS_NORMAL,
        SOURCE_DIAMOND_ADS_HIGH
    )

    val TRACKER_SOURCES = listOf(SOURCE_DIAMOND_TRACKERS)
    val MALWARE_SOURCES = listOf(SOURCE_DIAMOND_PRIVACY)
    val POPUP_SOURCES = listOf(SOURCE_DIAMOND_POPUPS)

    fun sourcesForCategory(category: BlockerCategory): List<FilterListSource> = when (category) {
        BlockerCategory.ADS -> ADS_SOURCES
        BlockerCategory.TRACKERS -> TRACKER_SOURCES
        BlockerCategory.MALWARE -> MALWARE_SOURCES
        BlockerCategory.POPUPS -> POPUP_SOURCES
    }

    fun sourcesForCategoryAndMode(category: BlockerCategory, mode: AdBlockerMode): List<FilterListSource> {
        return when (category) {
            BlockerCategory.ADS -> when (mode) {
                AdBlockerMode.LITE -> listOf(SOURCE_DIAMOND_ADS_LITE)
                AdBlockerMode.NORMAL -> listOf(SOURCE_DIAMOND_ADS_NORMAL)
                AdBlockerMode.HIGH -> listOf(SOURCE_DIAMOND_ADS_HIGH)
            }
            BlockerCategory.POPUPS -> listOf(SOURCE_DIAMOND_POPUPS)
            BlockerCategory.TRACKERS -> listOf(SOURCE_DIAMOND_TRACKERS)
            BlockerCategory.MALWARE -> listOf(SOURCE_DIAMOND_PRIVACY)
        }
    }

    fun sourcesForAdMode(mode: AdBlockerMode): List<FilterListSource> {
        return sourcesForCategoryAndMode(BlockerCategory.ADS, mode)
    }

    fun activeSources(
        adBlockerEnabled: Boolean,
        adBlockerMode: AdBlockerMode,
        trackerEnabled: Boolean,
        malwareEnabled: Boolean,
        popupEnabled: Boolean
    ): List<FilterListSource> {
        val result = mutableListOf<FilterListSource>()
        if (adBlockerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.ADS, adBlockerMode)
        if (trackerEnabled) result += sourcesForCategoryAndMode(BlockerCategory.TRACKERS, adBlockerMode)
        if (malwareEnabled) result += sourcesForCategoryAndMode(BlockerCategory.MALWARE, adBlockerMode)
        if (popupEnabled) result += sourcesForCategoryAndMode(BlockerCategory.POPUPS, adBlockerMode)
        return result.distinctBy { it.assetPath }
    }

    val ALL_UNIQUE_SOURCES: List<FilterListSource> = (
        ADS_SOURCES +
            TRACKER_SOURCES +
            MALWARE_SOURCES +
            POPUP_SOURCES
        ).distinctBy { it.assetPath }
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
    val isCached: Boolean = true,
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
    val adultBlockerEnabled: Boolean = true,
    val autoUpdateFilters: Boolean = true,
    val isSyncing: Boolean = false,
    val totalRulesLoaded: Int = 0,
    val adsRulesCount: Int = 0,
    val trackerRulesCount: Int = 0,
    val malwareRulesCount: Int = 0,
    val popupRulesCount: Int = 0,
    val adultRulesCount: Int = 0,
    val blockedAdsCount: Int = 0,
    val blockedTrackersCount: Int = 0,
    val blockedMalwareCount: Int = 0,
    val blockedPopupsCount: Int = 0,
    val blockedAdultCount: Int = 0,
    val lastSyncMillis: Long = 0L,
    val syncStatusMessage: String = "Diamond Shield active",
    val sourceStatuses: List<FilterSourceStatus> = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map {
        FilterSourceStatus(source = it)
    },
    val customFilterLists: List<CustomFilterList> = emptyList(),
    val recentBlockedEvents: List<PrivacyBlockEvent> = emptyList()
) {
    val totalBlockedCount: Int
        get() = blockedAdsCount + blockedTrackersCount + blockedMalwareCount + blockedPopupsCount + blockedAdultCount

    val anyBlockerEnabled: Boolean
        get() = adBlockerEnabled || trackerBlockerEnabled || malwareBlockerEnabled || popupBlockerEnabled || adultBlockerEnabled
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
