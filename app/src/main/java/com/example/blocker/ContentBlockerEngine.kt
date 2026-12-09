package com.example.blocker

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileReader
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

private data class CachedParsedFile(
    val length: Long,
    val lastModified: Long,
    val bucket: ParsedFilterBucket
)

private data class ActiveBucketsSnapshot(
    val adsBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL),
    val trackerBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.NORMAL),
    val malwareBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.NORMAL),
    val popupBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.NORMAL)
)

object ContentBlockerEngine {
    private const val PREFS_NAME = "browson_blocker_prefs"
    private const val KEY_AD_ENABLED = "ad_blocker_enabled"
    private const val KEY_AD_MODE = "ad_blocker_mode"
    private const val KEY_TRACKER_ENABLED = "tracker_blocker_enabled"
    private const val KEY_MALWARE_ENABLED = "malware_blocker_enabled"
    private const val KEY_POPUP_ENABLED = "popup_blocker_enabled"
    private const val KEY_AUTO_UPDATE = "auto_update_filters"
    private const val KEY_USE_ALL_FILTERS = "use_all_filter_lists"
    private const val KEY_CUSTOM_LISTS_JSON = "custom_filter_lists_json"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L
    private const val MAX_CUSTOM_FILTER_BYTES = 15L * 1024L * 1024L
    private const val MAX_RECENT_EVENTS = 50

    // 1x1 transparent GIF so blocked ad image slots collapse cleanly without broken-image icons
    private val TRANSPARENT_GIF_BYTES = byteArrayOf(
        0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00,
        0x01, 0x00, 0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00,
        0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(), 0x21, 0xF9.toByte(), 0x04, 0x01, 0x00,
        0x00, 0x00, 0x00, 0x2C, 0x00, 0x00, 0x00, 0x00,
        0x01, 0x00, 0x01, 0x00, 0x00, 0x02, 0x02, 0x44,
        0x01, 0x00, 0x3B
    )
    private val EMPTY_BYTES = ByteArray(0)
    private val EMPTY_JSON_BYTES = "{}".toByteArray(Charsets.UTF_8)
    private val EMPTY_HTML_BYTES = "<html></html>".toByteArray(Charsets.UTF_8)
    private val CORS_HEADERS = mapOf(
        "Access-Control-Allow-Origin" to "*",
        "Cache-Control" to "no-store"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()
    private val reloadLock = Any()
    private val reloadTriggerLock = Any()
    private val reloadPending = AtomicBoolean(false)

    @Volatile
    private var activeReloadJob: Job? = null

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var filtersDir: File? = null
    private var customFiltersDir: File? = null

    // Fallback in-memory storage when called in unit tests before init(context)
    private val inMemoryCustomContents = ConcurrentHashMap<String, String>()
    private val parsedFileCache = ConcurrentHashMap<String, CachedParsedFile>()
    private val sessionAllowedUnsafeHosts = ConcurrentHashMap.newKeySet<String>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    @Volatile
    private var snapshot = ActiveBucketsSnapshot()

    private val _state = MutableStateFlow(buildInitialBaselineState())
    val state: StateFlow<BlockerSettingsState> = _state.asStateFlow()

    private fun buildInitialBaselineState(): BlockerSettingsState {
        val baseAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL)
        val baseTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS)
        val baseMalware = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE)
        val basePopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS)
        val total = baseAds.totalRuleCount + baseTrackers.totalRuleCount +
            baseMalware.totalRuleCount + basePopups.totalRuleCount
        return BlockerSettingsState(
            totalRulesLoaded = total,
            adsRulesCount = baseAds.totalRuleCount,
            trackerRulesCount = baseTrackers.totalRuleCount,
            malwareRulesCount = baseMalware.totalRuleCount,
            popupRulesCount = basePopups.totalRuleCount,
            syncStatusMessage = "Baseline protection active"
        )
    }

    fun init(context: Context) {
        if (appContext != null) return
        val ctx = context.applicationContext
        appContext = ctx
        prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        filtersDir = File(ctx.filesDir, "blocker_filters").apply {
            if (!exists()) mkdirs()
        }
        customFiltersDir = File(filtersDir, "custom").apply {
            if (!exists()) mkdirs()
        }

        val p = prefs!!
        val savedMode = when (val raw = p.getString(KEY_AD_MODE, AdBlockerMode.NORMAL.name)) {
            "BALANCED", "HIGH" -> AdBlockerMode.HIGH
            null -> AdBlockerMode.NORMAL
            else -> runCatching { AdBlockerMode.valueOf(raw) }.getOrDefault(AdBlockerMode.NORMAL)
        }
        val savedCustomLists = loadCustomListsMetadata(p)

        _state.update {
            it.copy(
                adBlockerEnabled = p.getBoolean(KEY_AD_ENABLED, true),
                adBlockerMode = savedMode,
                trackerBlockerEnabled = p.getBoolean(KEY_TRACKER_ENABLED, true),
                malwareBlockerEnabled = p.getBoolean(KEY_MALWARE_ENABLED, true),
                popupBlockerEnabled = p.getBoolean(KEY_POPUP_ENABLED, true),
                autoUpdateFilters = p.getBoolean(KEY_AUTO_UPDATE, true),
                useAllFilterLists = false,
                lastSyncMillis = p.getLong(KEY_LAST_SYNC, 0L),
                customFilterLists = savedCustomLists
            )
        }

        scope.launch {
            reloadFromCacheAndMaybeSync()
        }
    }

    fun setAdBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_AD_ENABLED, enabled)?.apply()
        _state.update { it.copy(adBlockerEnabled = enabled) }
        scheduleReload()
        if (filtersDir != null && enabled && _state.value.autoUpdateFilters) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setAdBlockerMode(mode: AdBlockerMode) {
        if (_state.value.adBlockerMode == mode) return
        prefs?.edit()?.putString(KEY_AD_MODE, mode.name)?.apply()
        _state.update { it.copy(adBlockerMode = mode) }
        scheduleReload()
        if (filtersDir != null && _state.value.adBlockerEnabled && _state.value.autoUpdateFilters) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setTrackerBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_TRACKER_ENABLED, enabled)?.apply()
        _state.update { it.copy(trackerBlockerEnabled = enabled) }
        scheduleReload()
        if (filtersDir != null && enabled && _state.value.autoUpdateFilters) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setMalwareBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_MALWARE_ENABLED, enabled)?.apply()
        _state.update { it.copy(malwareBlockerEnabled = enabled) }
        scheduleReload()
        if (filtersDir != null && enabled && _state.value.autoUpdateFilters) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setPopupBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_POPUP_ENABLED, enabled)?.apply()
        _state.update { it.copy(popupBlockerEnabled = enabled) }
        scheduleReload()
        if (filtersDir != null && enabled && _state.value.autoUpdateFilters) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setAutoUpdateFilters(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_AUTO_UPDATE, enabled)?.apply()
        _state.update { it.copy(autoUpdateFilters = enabled) }
        if (enabled) {
            scope.launch { syncMissingActiveSources() }
        }
    }

    fun setUseAllFilterLists(@Suppress("UNUSED_PARAMETER") enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_USE_ALL_FILTERS, false)?.apply()
        _state.update { it.copy(useAllFilterLists = false) }
        scheduleReload()
    }

    fun importCustomFilterList(
        context: Context,
        uri: Uri,
        category: BlockerCategory = BlockerCategory.ADS
    ): Result<CustomFilterList> {
        return try {
            init(context.applicationContext)
            val resolver = context.contentResolver
            var displayName = "Custom Filter List"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx)
                        if (!raw.isNullOrBlank()) displayName = raw
                    }
                }
            }

            val contentBytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(16 * 1024)
                val out = java.io.ByteArrayOutputStream()
                var totalRead = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalRead += read
                    if (totalRead > MAX_CUSTOM_FILTER_BYTES) {
                        return Result.failure(IllegalArgumentException("Filter file exceeds 15 MB limit"))
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return Result.failure(IllegalStateException("Unable to open filter file"))

            val text = contentBytes.toString(Charsets.UTF_8)
            val created = importCustomFilterListText(
                name = displayName,
                content = text,
                category = category
            )
            Result.success(created)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun importCustomFilterListText(
        name: String,
        content: String,
        category: BlockerCategory = BlockerCategory.ADS
    ): CustomFilterList {
        val cleanName = name.trim().ifBlank { "Custom Filter List" }
        val id = "custom_${UUID.randomUUID().toString().take(8)}"
        val parsed = FilterListParser.parseText(content)
        val item = CustomFilterList(
            id = id,
            name = cleanName,
            category = category,
            ruleCount = parsed.totalRuleCount,
            enabled = true,
            addedAtMillis = System.currentTimeMillis()
        )

        val customDir = customFiltersDir
        if (customDir != null) {
            if (!customDir.exists()) customDir.mkdirs()
            File(customDir, "$id.txt").writeText(content, Charsets.UTF_8)
        } else {
            inMemoryCustomContents[id] = content
        }

        val updatedList = (_state.value.customFilterLists + item)
        prefs?.let { saveCustomListsMetadata(it, updatedList) }
        _state.update { it.copy(customFilterLists = updatedList) }
        scheduleReload()
        return item
    }

    fun setCustomFilterListEnabled(id: String, enabled: Boolean) {
        val updatedList = _state.value.customFilterLists.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        prefs?.let { saveCustomListsMetadata(it, updatedList) }
        _state.update { it.copy(customFilterLists = updatedList) }
        scheduleReload()
    }

    fun removeCustomFilterList(id: String) {
        inMemoryCustomContents.remove(id)
        customFiltersDir?.let { dir ->
            val diskFile = File(dir, "$id.txt")
            parsedFileCache.remove(diskFile.absolutePath)
            diskFile.delete()
        }
        val updatedList = _state.value.customFilterLists.filterNot { it.id == id }
        prefs?.let { saveCustomListsMetadata(it, updatedList) }
        _state.update { it.copy(customFilterLists = updatedList) }
        scheduleReload()
    }

    fun syncFilterLists(forceRefresh: Boolean = true) {
        scope.launch {
            performSync(forceRefresh = forceRefresh)
        }
    }

    fun resetBlockedCounters() {
        _state.update {
            it.copy(
                blockedAdsCount = 0,
                blockedYouTubeAdsCount = 0,
                blockedTrackersCount = 0,
                blockedMalwareCount = 0,
                blockedPopupsCount = 0,
                recentBlockedEvents = emptyList()
            )
        }
    }

    @JvmOverloads
    fun recordPopupBlocked(
        host: String = "popup-window",
        pageHost: String = "",
        rule: String = "popup-blocker"
    ) {
        val event = buildEvent(
            host = host,
            pageHost = pageHost,
            categoryLabel = "Pop-up",
            category = BlockerCategory.POPUPS,
            matchedRule = rule
        )
        _state.update {
            it.copy(
                blockedPopupsCount = it.blockedPopupsCount + 1,
                recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
            )
        }
    }

    fun recordFallbackAdBlocked(host: String, pageHost: String = "", rule: String = "WebViewAdBlocker") {
        val cleanHost = host.ifBlank { "ad-resource" }
        val event = buildEvent(
            host = cleanHost,
            pageHost = pageHost,
            categoryLabel = "Ad",
            category = BlockerCategory.ADS,
            matchedRule = rule
        )
        _state.update {
            it.copy(
                blockedAdsCount = it.blockedAdsCount + 1,
                recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
            )
        }
    }

    fun recordDnsBlockedEvent(host: String, pageHost: String = "", providerLabel: String = "DNS") {
        val cleanHost = host.ifBlank { "dns-blocked" }
        val event = buildEvent(
            host = cleanHost,
            pageHost = pageHost,
            categoryLabel = "DNS",
            category = null,
            matchedRule = providerLabel
        )
        _state.update {
            it.copy(
                recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
            )
        }
    }

    private fun buildEvent(
        host: String,
        pageHost: String,
        categoryLabel: String,
        category: BlockerCategory?,
        matchedRule: String
    ): PrivacyBlockEvent {
        return PrivacyBlockEvent(
            id = UUID.randomUUID().toString(),
            timestampMs = System.currentTimeMillis(),
            host = host,
            pageHost = pageHost,
            categoryLabel = categoryLabel,
            category = category,
            matchedRule = matchedRule
        )
    }

    fun allowUnsafeHostForSession(hostOrUrl: String) {
        val host = if (hostOrUrl.contains("://")) FilterListParser.extractHost(hostOrUrl) else hostOrUrl.lowercase(Locale.US).removePrefix("www.")
        if (host.isNotBlank()) {
            sessionAllowedUnsafeHosts.add(host)
        }
    }

    fun isUnsafeHostAllowedForSession(host: String): Boolean {
        val normalized = host.lowercase(Locale.US).removePrefix("www.")
        return normalized in sessionAllowedUnsafeHosts
    }

    fun clearSessionUnsafeHosts() {
        sessionAllowedUnsafeHosts.clear()
    }

    fun resetToDefaults() {
        sessionAllowedUnsafeHosts.clear()
        prefs?.edit()
            ?.putBoolean(KEY_AD_ENABLED, true)
            ?.putString(KEY_AD_MODE, AdBlockerMode.NORMAL.name)
            ?.putBoolean(KEY_TRACKER_ENABLED, true)
            ?.putBoolean(KEY_MALWARE_ENABLED, true)
            ?.putBoolean(KEY_POPUP_ENABLED, true)
            ?.putBoolean(KEY_AUTO_UPDATE, true)
            ?.putBoolean(KEY_USE_ALL_FILTERS, false)
            ?.apply()
        _state.update {
            it.copy(
                adBlockerEnabled = true,
                adBlockerMode = AdBlockerMode.NORMAL,
                trackerBlockerEnabled = true,
                malwareBlockerEnabled = true,
                popupBlockerEnabled = true,
                autoUpdateFilters = true,
                useAllFilterLists = false
            )
        }
        scheduleReload()
    }

    /**
     * Full WebResourceRequest interception entry point for WebViewClient.shouldInterceptRequest.
     * Inspects URL, main-frame flag, Referer/Origin headers, and Sec-Fetch-Dest / Accept resource hints,
     * returning a MIME-matched, CORS-safe empty WebResourceResponse when blocked to speed up page loads.
     */
    @JvmOverloads
    fun shouldInterceptWebResource(
        request: WebResourceRequest,
        pageUrl: String,
        precomputedResourceType: BlockerResourceType? = null
    ): WebResourceResponse? {
        if (request.isForMainFrame) return null
        val reqUrl = request.url?.toString() ?: return null
        val headers = request.requestHeaders
        val effectivePageUrl = resolveEffectivePageUrl(pageUrl, headers)
        val resourceType = precomputedResourceType ?: inferResourceType(reqUrl, headers)
        val decision = shouldBlockResource(
            requestUrl = reqUrl,
            pageUrl = effectivePageUrl,
            resourceType = resourceType
        ) ?: return null
        return buildBlockedResponse(decision.resourceType)
    }

    internal fun resolveEffectivePageUrl(pageUrl: String, headers: Map<String, String>?): String {
        if (pageUrl.isNotBlank() && !pageUrl.equals("about:blank", ignoreCase = true)) {
            return pageUrl
        }
        if (headers.isNullOrEmpty()) return pageUrl
        for ((key, value) in headers) {
            if (key.equals("Referer", ignoreCase = true) || key.equals("Origin", ignoreCase = true)) {
                if (value.isNotBlank()) return value
            }
        }
        return pageUrl
    }

    internal fun inferResourceType(requestUrl: String, headers: Map<String, String>?): BlockerResourceType {
        if (!headers.isNullOrEmpty()) {
            var fetchDest: String? = null
            var accept: String? = null
            var xRequestedWith: String? = null
            for ((k, v) in headers) {
                when {
                    k.equals("Sec-Fetch-Dest", ignoreCase = true) -> fetchDest = v.lowercase(Locale.US)
                    k.equals("Accept", ignoreCase = true) -> accept = v.lowercase(Locale.US)
                    k.equals("X-Requested-With", ignoreCase = true) -> xRequestedWith = v
                }
            }
            when (fetchDest) {
                "script" -> return BlockerResourceType.SCRIPT
                "style" -> return BlockerResourceType.STYLESHEET
                "image" -> return BlockerResourceType.IMAGE
                "iframe", "frame" -> return BlockerResourceType.SUBDOCUMENT
                "empty" -> return BlockerResourceType.XHR
            }
            if (!xRequestedWith.isNullOrBlank()) return BlockerResourceType.XHR
            if (accept != null) {
                when {
                    accept.contains("text/css") -> return BlockerResourceType.STYLESHEET
                    accept.contains("image/") -> return BlockerResourceType.IMAGE
                    accept.contains("application/json") -> return BlockerResourceType.XHR
                    accept.contains("javascript") -> return BlockerResourceType.SCRIPT
                }
            }
        }

        val path = requestUrl.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return when {
            path.endsWith(".js") || path.endsWith(".mjs") -> BlockerResourceType.SCRIPT
            path.endsWith(".css") -> BlockerResourceType.STYLESHEET
            path.endsWith(".png") || path.endsWith(".jpg") || path.endsWith(".jpeg") ||
                path.endsWith(".gif") || path.endsWith(".webp") || path.endsWith(".svg") ||
                path.endsWith(".ico") -> BlockerResourceType.IMAGE
            path.contains("/collect") || path.contains("/beacon") || path.contains("/telemetry") ->
                BlockerResourceType.XHR
            else -> BlockerResourceType.OTHER
        }
    }

    internal fun buildBlockedResponse(resourceType: BlockerResourceType): WebResourceResponse {
        return when (resourceType) {
            BlockerResourceType.SCRIPT -> WebResourceResponse(
                "application/javascript",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
            BlockerResourceType.STYLESHEET -> WebResourceResponse(
                "text/css",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
            BlockerResourceType.IMAGE -> WebResourceResponse(
                "image/gif",
                null,
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(TRANSPARENT_GIF_BYTES)
            )
            BlockerResourceType.XHR -> WebResourceResponse(
                "application/json",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_JSON_BYTES)
            )
            BlockerResourceType.SUBDOCUMENT -> WebResourceResponse(
                "text/html",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_HTML_BYTES)
            )
            BlockerResourceType.OTHER -> WebResourceResponse(
                "text/plain",
                "UTF-8",
                200,
                "OK",
                CORS_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
        }
    }

    /**
     * Checks sub-resource requests (scripts, images, XHR, frames) from WebView.shouldInterceptRequest.
     */
    @JvmOverloads
    fun shouldBlockResource(
        requestUrl: String,
        pageUrl: String,
        resourceType: BlockerResourceType = BlockerResourceType.OTHER
    ): BlockDecision? {
        if (requestUrl.isBlank()) return null
        val lowerUrl = requestUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val reqHost = FilterListParser.extractHost(requestUrl)
        if (reqHost.isBlank()) return null
        val pageHost = FilterListParser.extractHost(pageUrl)

        // 0. Always-on dedicated YouTube Ad Blocker (blocks only YouTube ads even if general blockers are OFF)
        YouTubeAdBlocker.shouldBlockRequest(requestUrl, pageUrl, resourceType)?.let { ytDecision ->
            val event = buildEvent(reqHost, pageHost, "Ad", BlockerCategory.ADS, ytDecision.matchedRule)
            _state.update {
                it.copy(
                    blockedAdsCount = it.blockedAdsCount + 1,
                    blockedYouTubeAdsCount = it.blockedYouTubeAdsCount + 1,
                    recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                )
            }
            return ytDecision
        }

        // Never allow downloaded community filter lists to break core non-ad YouTube playback, artwork, or APIs
        if (YouTubeAdBlocker.isEssentialNonAdYouTubeRequest(requestUrl, pageUrl)) {
            return null
        }

        val current = _state.value
        if (!current.anyBlockerEnabled) return null

        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        // Fast-path first-party benchmark & compute assets (WebGL/WebGPU shaders, WASM, Speedometer/MotionMark suites)
        if (!isThirdParty && (
                pageHost == "browserbench.org" || pageHost.endsWith(".browserbench.org") ||
                    pageHost == "gpuscore.com" || pageHost.endsWith(".gpuscore.com")
                )
        ) {
            return null
        }

        // Fast-path pure static fonts / 3D graphics binaries when first-party so heavy WebGL/WASM pages avoid substring scans
        if (!isThirdParty) {
            val cleanPath = lowerUrl.substringBefore('?').substringBefore('#')
            if (cleanPath.endsWith(".wasm") || cleanPath.endsWith(".wgsl") || cleanPath.endsWith(".glsl") ||
                cleanPath.endsWith(".glb") || cleanPath.endsWith(".gltf") || cleanPath.endsWith(".ktx2") ||
                cleanPath.endsWith(".woff2") || cleanPath.endsWith(".ttf") || cleanPath.endsWith(".otf")
            ) {
                return null
            }
        }
        val snap = snapshot

        // 1. Ad Blocker (checked before unified hosts/malware feeds so ad domains report as ADS)
        if (current.adBlockerEnabled) {
            snap.adsBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = isThirdParty,
                resourceType = resourceType,
                isPopupContext = false
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Ad", BlockerCategory.ADS, rule)
                _state.update {
                    it.copy(
                        blockedAdsCount = it.blockedAdsCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.ADS, rule, reqHost, resourceType)
            }
        }

        // 2. Tracker Blocker
        if (current.trackerBlockerEnabled) {
            snap.trackerBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = isThirdParty,
                resourceType = resourceType,
                isPopupContext = false
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Tracker", BlockerCategory.TRACKERS, rule)
                _state.update {
                    it.copy(
                        blockedTrackersCount = it.blockedTrackersCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.TRACKERS, rule, reqHost, resourceType)
            }
        }

        // 3. Malware & Security (applies to 1st & 3rd party)
        if (current.malwareBlockerEnabled && !isUnsafeHostAllowedForSession(reqHost)) {
            snap.malwareBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = isThirdParty,
                resourceType = resourceType,
                isPopupContext = false
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Security", BlockerCategory.MALWARE, rule)
                _state.update {
                    it.copy(
                        blockedMalwareCount = it.blockedMalwareCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, rule, reqHost, resourceType)
            }
        }

        // 4. Pop-ups Blocker (domain-level ad/popup scripts)
        if (current.popupBlockerEnabled) {
            snap.popupBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = isThirdParty,
                resourceType = resourceType,
                isPopupContext = false
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Pop-up", BlockerCategory.POPUPS, rule)
                _state.update {
                    it.copy(
                        blockedPopupsCount = it.blockedPopupsCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.POPUPS, rule, reqHost, resourceType)
            }
        }

        return null
    }

    /**
     * Checks main-frame navigations / redirects against Security/Malware lists (including direct URL entry).
     */
    fun shouldBlockMainFrameSecurity(targetUrl: String): BlockDecision? {
        if (targetUrl.isBlank()) return null
        val lowerUrl = targetUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val current = _state.value
        if (!current.malwareBlockerEnabled) return null

        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank() || isUnsafeHostAllowedForSession(reqHost)) return null

        snapshot.malwareBucket.matches(
            requestHost = reqHost,
            requestUrlLower = lowerUrl,
            pageHost = reqHost,
            isThirdParty = false,
            resourceType = BlockerResourceType.OTHER,
            isPopupContext = false
        )?.let { rule ->
            val event = buildEvent(reqHost, reqHost, "Security", BlockerCategory.MALWARE, rule)
            _state.update {
                it.copy(
                    blockedMalwareCount = it.blockedMalwareCount + 1,
                    recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                )
            }
            return BlockDecision(BlockerCategory.MALWARE, rule, reqHost)
        }
        return null
    }

    fun buildSecurityBlockedHtmlResponse(decision: BlockDecision): WebResourceResponse {
        val safeHost = decision.matchedHost.replace("<", "").replace(">", "")
        val safeRule = decision.matchedRule.replace("<", "").replace(">", "")
        val html = """
            <!doctype html>
            <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{font-family:sans-serif;background:#1a1114;color:#f8e8ea;display:flex;align-items:center;justify-content:center;min-height:90vh;margin:0;padding:24px;}
            .card{max-width:420px;background:#2a171c;border:1px solid #dc2626;border-radius:16px;padding:24px;text-align:center;}
            h2{color:#f87171;margin:0 0 8px;}p{font-size:14px;line-height:1.5;color:#e5d0d4;}</style></head>
            <body><div class="card"><h2>Blocked Unsafe Site</h2>
            <p>Browson Security blocked <strong>$safeHost</strong> because it matched a Malware &amp; Phishing rule ($safeRule).</p>
            </div></body></html>
        """.trimIndent()
        return WebResourceResponse(
            "text/html",
            "UTF-8",
            403,
            "Forbidden",
            CORS_HEADERS,
            ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
        )
    }

    /**
     * Strips tracking query parameters (e.g. from AdGuard URL Tracking filters/17.txt)
     * on HTTP/HTTPS navigations when Privacy Protection is active, preserving playback & auth flows.
     */
    fun stripTrackingQueryParams(url: String): String {
        if (url.isBlank() || !_state.value.malwareBlockerEnabled) return url
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return url

        val paramsToStrip = snapshot.malwareBucket.trackingQueryParams
        if (paramsToStrip.isEmpty()) return url

        val host = FilterListParser.extractHost(url)
        if (host == "accounts.google.com" || host.startsWith("auth.") || host.startsWith("login.") || host.contains("oauth")) {
            return url
        }

        val base = url.substring(0, qIdx)
        val afterQ = url.substring(qIdx + 1)
        val hashIdx = afterQ.indexOf('#')
        val query = if (hashIdx >= 0) afterQ.substring(0, hashIdx) else afterQ
        val fragment = if (hashIdx >= 0) afterQ.substring(hashIdx) else ""
        if (query.isEmpty()) return url

        val parts = query.split('&')
        val kept = ArrayList<String>(parts.size)
        val strippedNames = ArrayList<String>(2)
        for (part in parts) {
            if (part.isEmpty()) continue
            val eqIdx = part.indexOf('=')
            val key = (if (eqIdx >= 0) part.substring(0, eqIdx) else part)
            val keyLower = key.lowercase(Locale.US)
            if (key in paramsToStrip || keyLower in paramsToStrip) {
                strippedNames.add(keyLower)
            } else {
                kept.add(part)
            }
        }
        if (strippedNames.isEmpty()) return url

        val event = buildEvent(
            host = host.ifBlank { "url-tracking" },
            pageHost = host,
            categoryLabel = "Privacy",
            category = BlockerCategory.MALWARE,
            matchedRule = "removeparam=${strippedNames.first()}"
        )
        _state.update {
            it.copy(
                blockedMalwareCount = it.blockedMalwareCount + 1,
                recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
            )
        }

        return buildString(url.length) {
            append(base)
            if (kept.isNotEmpty()) {
                append('?')
                append(kept.joinToString("&"))
            }
            append(fragment)
        }
    }

    /**
     * Builds a compact CSS-injection script for Android WebView using parsed element-hiding selectors
     * from uBlock Annoyances (High mode), Fanboy's Annoyance List (Extreme mode), and active ad lists.
     */
    fun buildCosmeticFilterJs(pageUrl: String): String? {
        val current = _state.value
        if (current.adBlockerMode == AdBlockerMode.NORMAL) return null
        if (!current.popupBlockerEnabled && !current.adBlockerEnabled) return null
        val pageHost = FilterListParser.extractHost(pageUrl)
        if (pageHost == "browserbench.org" || pageHost.endsWith(".browserbench.org") ||
            pageHost == "gpuscore.com" || pageHost.endsWith(".gpuscore.com")
        ) {
            return null
        }
        val snap = snapshot

        val selectors = ArrayList<String>(200)
        val seen = HashSet<String>()

        if (current.popupBlockerEnabled) {
            snap.popupBucket.cosmeticSelectorsForHost(pageHost, limit = 140).forEach { sel ->
                if (selectors.size < 200 && seen.add(sel)) {
                    selectors.add(sel)
                }
            }
        }
        if (current.adBlockerEnabled) {
            snap.adsBucket.cosmeticSelectorsForHost(pageHost, limit = 80).forEach { sel ->
                if (selectors.size < 200 && seen.add(sel)) {
                    selectors.add(sel)
                }
            }
        }
        if (selectors.isEmpty()) return null

        val cssText = selectors.joinToString(",") + "{display:none!important;height:0!important;min-height:0!important;}"
        val quotedCss = JSONObject.quote(cssText)
        return """
            (function() {
                var css = $quotedCss;
                var style = document.getElementById('browson-cosmetic-css');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'browson-cosmetic-css';
                    (document.head || document.documentElement).appendChild(style);
                }
                if (style.textContent !== css) {
                    style.textContent = css;
                }
            })();
        """.trimIndent()
    }

    fun buildDnsBlockedHtmlResponse(host: String, providerLabel: String): WebResourceResponse {
        val safeHost = host.replace("<", "").replace(">", "")
        val safeProvider = providerLabel.replace("<", "").replace(">", "")
        val html = """
            <!doctype html>
            <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{font-family:sans-serif;background:#0f172a;color:#e2e8f0;display:flex;align-items:center;justify-content:center;min-height:90vh;margin:0;padding:24px;}
            .card{max-width:420px;background:#1e293b;border:1px solid #38bdf8;border-radius:16px;padding:24px;text-align:center;}
            h2{color:#38bdf8;margin:0 0 8px;}p{font-size:14px;line-height:1.5;color:#cbd5e1;}</style></head>
            <body><div class="card"><h2>Blocked by DNS Filter</h2>
            <p><strong>$safeHost</strong> was blocked by <strong>$safeProvider</strong>.</p>
            </div></body></html>
        """.trimIndent()
        return WebResourceResponse(
            "text/html",
            "UTF-8",
            403,
            "Blocked by DNS",
            CORS_HEADERS,
            ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
        )
    }

    /**
     * Checks main-frame navigations / redirects in WebView.shouldOverrideUrlLoading.
     */
    fun shouldBlockNavigation(targetUrl: String, currentPageUrl: String): BlockDecision? {
        if (targetUrl.isBlank()) return null
        val lowerUrl = targetUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val current = _state.value
        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank()) return null
        val pageHost = FilterListParser.extractHost(currentPageUrl)

        // 0. Always-on YouTube ad navigation blocker
        YouTubeAdBlocker.shouldBlockNavigation(targetUrl, currentPageUrl)?.let { ytDecision ->
            val event = buildEvent(reqHost, pageHost, "Ad", BlockerCategory.ADS, ytDecision.matchedRule)
            _state.update {
                it.copy(
                    blockedAdsCount = it.blockedAdsCount + 1,
                    blockedYouTubeAdsCount = it.blockedYouTubeAdsCount + 1,
                    recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                )
            }
            return ytDecision
        }

        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        val snap = snapshot

        // 1. Malware & Security main-frame protection
        if (current.malwareBlockerEnabled && !isUnsafeHostAllowedForSession(reqHost)) {
            snap.malwareBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = isThirdParty,
                resourceType = BlockerResourceType.OTHER,
                isPopupContext = true
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Security", BlockerCategory.MALWARE, rule)
                _state.update {
                    it.copy(
                        blockedMalwareCount = it.blockedMalwareCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, rule, reqHost)
            }
        }

        // 2. Pop-ups filter main-frame / redirect protection
        if (current.popupBlockerEnabled && isThirdParty) {
            snap.popupBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = true,
                resourceType = BlockerResourceType.OTHER,
                isPopupContext = true
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Pop-up", BlockerCategory.POPUPS, rule)
                _state.update {
                    it.copy(
                        blockedPopupsCount = it.blockedPopupsCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.POPUPS, rule, reqHost)
            }
        }

        // 3. Ad-click & tracker redirect main-frame protection (3rd-party click redirects only)
        if (current.adBlockerEnabled && isThirdParty) {
            snap.adsBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = true,
                resourceType = BlockerResourceType.OTHER,
                isPopupContext = true
            )?.let { rule ->
                val event = buildEvent(reqHost, pageHost, "Ad", BlockerCategory.ADS, rule)
                _state.update {
                    it.copy(
                        blockedAdsCount = it.blockedAdsCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.ADS, rule, reqHost)
            }
        }

        return null
    }

    private suspend fun reloadFromCacheAndMaybeSync() {
        reloadFromCache()
        val current = _state.value
        if (current.autoUpdateFilters) {
            val now = System.currentTimeMillis()
            val needsSync = (now - current.lastSyncMillis) > AUTO_UPDATE_INTERVAL_MS ||
                hasMissingCacheForActiveSources()
            if (needsSync) {
                performSync(forceRefresh = false)
            }
        }
    }

    private suspend fun syncMissingActiveSources() {
        if (hasMissingCacheForActiveSources()) {
            performSync(forceRefresh = false)
        }
    }

    private fun hasMissingCacheForActiveSources(): Boolean {
        val dir = filtersDir ?: return false
        val s = _state.value
        val active = BlockerFilterCatalog.activeSources(
            adBlockerEnabled = s.adBlockerEnabled,
            adBlockerMode = s.adBlockerMode,
            trackerEnabled = s.trackerBlockerEnabled,
            malwareEnabled = s.malwareBlockerEnabled,
            popupEnabled = s.popupBlockerEnabled,
            useAllFilterLists = s.useAllFilterLists
        )
        return active.any { !cacheFileForUrl(dir, it.url).exists() }
    }

    private fun applyBaselineSnapshotSync() {
        synchronized(reloadLock) {
            val effectiveMode = _state.value.adBlockerMode
            snapshot = ActiveBucketsSnapshot(
                adsBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, effectiveMode),
                trackerBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, effectiveMode),
                malwareBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, effectiveMode),
                popupBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, effectiveMode)
            )
        }
    }

    private fun scheduleReload(preferSync: Boolean = filtersDir == null) {
        if (preferSync) {
            reloadFromCache()
            return
        }
        applyBaselineSnapshotSync()
        synchronized(reloadTriggerLock) {
            reloadPending.set(true)
            val currentJob = activeReloadJob
            if (currentJob == null || !currentJob.isActive) {
                activeReloadJob = scope.launch {
                    while (true) {
                        if (!reloadPending.getAndSet(false)) {
                            synchronized(reloadTriggerLock) {
                                if (!reloadPending.get()) {
                                    activeReloadJob = null
                                    return@launch
                                }
                            }
                        } else {
                            reloadFromCache()
                        }
                    }
                }
            }
        }
    }

    private fun parseDiskFileCached(file: File): ParsedFilterBucket? {
        if (!file.exists()) return null
        val len = file.length()
        if (len <= 0L) return null
        val mtime = file.lastModified()
        val key = file.absolutePath
        parsedFileCache[key]?.let { cached ->
            if (cached.length == len && cached.lastModified == mtime) {
                return cached.bucket
            }
        }
        val parsed = FileReader(file).use { FilterListParser.parse(it) }
        parsedFileCache[key] = CachedParsedFile(len, mtime, parsed)
        return parsed
    }

    private fun reloadFromCache() {
        synchronized(reloadLock) {
            var attempts = 0
            while (attempts < 4) {
                attempts++
                val builtMode = reloadFromCacheLocked()
                if (builtMode == _state.value.adBlockerMode) break
            }
        }
    }

    private fun reloadFromCacheLocked(): AdBlockerMode {
        val s = _state.value
        val dir = filtersDir
        val p = prefs

        val effectiveMode = s.adBlockerMode
        val adsBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, effectiveMode)
        val trackerBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, effectiveMode)
        val malwareBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, effectiveMode)
        val popupBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, effectiveMode)

        val parsedCountsByUrl = mutableMapOf<String, Int>()

        if (dir != null) {
            val activeSources = BlockerFilterCatalog.activeSources(
                adBlockerEnabled = s.adBlockerEnabled,
                adBlockerMode = s.adBlockerMode,
                trackerEnabled = s.trackerBlockerEnabled,
                malwareEnabled = s.malwareBlockerEnabled,
                popupEnabled = s.popupBlockerEnabled,
                useAllFilterLists = s.useAllFilterLists
            )
            // Parse unique cached files for active sources (reusing in-memory parsed bucket cache)
            activeSources.distinctBy { it.url to it.category }.forEach { source ->
                val file = cacheFileForUrl(dir, source.url)
                if (file.exists() && file.length() > 0L) {
                    try {
                        val parsed = parseDiskFileCached(file) ?: return@forEach
                        parsedCountsByUrl[source.url] = parsed.totalRuleCount
                        when (source.category) {
                            BlockerCategory.ADS -> adsBucket.mergeFrom(parsed)
                            BlockerCategory.TRACKERS -> trackerBucket.mergeFrom(parsed)
                            BlockerCategory.MALWARE -> malwareBucket.mergeFrom(parsed)
                            BlockerCategory.POPUPS -> popupBucket.mergeFrom(parsed)
                        }
                    } catch (_: Exception) {
                        // Fall back to baseline if file is unreadable
                    }
                }
            }
        }

        // Load and merge all enabled uploaded / custom filter lists
        val customDir = customFiltersDir
        s.customFilterLists.filter { it.enabled }.forEach { custom ->
            val categoryEnabled = when (custom.category) {
                BlockerCategory.ADS -> s.adBlockerEnabled
                BlockerCategory.TRACKERS -> s.trackerBlockerEnabled
                BlockerCategory.MALWARE -> s.malwareBlockerEnabled
                BlockerCategory.POPUPS -> s.popupBlockerEnabled
            }
            if (!categoryEnabled) return@forEach

            val parsed = try {
                val diskFile = customDir?.let { File(it, "${custom.id}.txt") }
                when {
                    diskFile != null && diskFile.exists() && diskFile.length() > 0L ->
                        parseDiskFileCached(diskFile)
                    inMemoryCustomContents.containsKey(custom.id) ->
                        FilterListParser.parseText(inMemoryCustomContents[custom.id].orEmpty())
                    else -> null
                }
            } catch (_: Exception) {
                null
            }

            if (parsed != null) {
                when (custom.category) {
                    BlockerCategory.ADS -> adsBucket.mergeFrom(parsed)
                    BlockerCategory.TRACKERS -> trackerBucket.mergeFrom(parsed)
                    BlockerCategory.MALWARE -> malwareBucket.mergeFrom(parsed)
                    BlockerCategory.POPUPS -> popupBucket.mergeFrom(parsed)
                }
            }
        }

        val currentState = _state.value
        if (currentState.adBlockerMode != effectiveMode) {
            return effectiveMode
        }

        snapshot = ActiveBucketsSnapshot(
            adsBucket = adsBucket,
            trackerBucket = trackerBucket,
            malwareBucket = malwareBucket,
            popupBucket = popupBucket
        )

        val adsCount = if (s.adBlockerEnabled) adsBucket.totalRuleCount else 0
        val trackerCount = if (s.trackerBlockerEnabled) trackerBucket.totalRuleCount else 0
        val malwareCount = if (s.malwareBlockerEnabled) malwareBucket.totalRuleCount else 0
        val popupCount = if (s.popupBlockerEnabled) popupBucket.totalRuleCount else 0
        val total = adsCount + trackerCount + malwareCount + popupCount

        val updatedStatuses = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map { src ->
            val key = urlKey(src.url)
            val file = dir?.let { cacheFileForUrl(it, src.url) }
            val isCached = file?.exists() == true && file.length() > 0L
            val storedCount = parsedCountsByUrl[src.url]
                ?: p?.getInt("rule_count_$key", 0)
                ?: 0
            val updatedAt = p?.getLong("updated_at_$key", 0L) ?: 0L
            FilterSourceStatus(
                source = src,
                ruleCount = storedCount,
                isCached = isCached,
                lastUpdatedMillis = updatedAt,
                isUpdating = false,
                errorMessage = null
            )
        }

        val cachedCount = updatedStatuses.count { it.isCached }
        val customEnabledCount = s.customFilterLists.count { it.enabled }
        val statusMsg = when {
            cachedCount > 0 || customEnabledCount > 0 -> "Shield active"
            else -> "Protection active"
        }

        _state.update {
            it.copy(
                totalRulesLoaded = total,
                adsRulesCount = adsCount,
                trackerRulesCount = trackerCount,
                malwareRulesCount = malwareCount,
                popupRulesCount = popupCount,
                sourceStatuses = updatedStatuses,
                syncStatusMessage = statusMsg
            )
        }
        return effectiveMode
    }

    private suspend fun performSync(forceRefresh: Boolean) {
        val dir = filtersDir ?: return
        syncMutex.withLock {
            val s = _state.value
            val activeSources = BlockerFilterCatalog.activeSources(
                adBlockerEnabled = s.adBlockerEnabled,
                adBlockerMode = s.adBlockerMode,
                trackerEnabled = s.trackerBlockerEnabled,
                malwareEnabled = s.malwareBlockerEnabled,
                popupEnabled = s.popupBlockerEnabled,
                useAllFilterLists = s.useAllFilterLists
            ).distinctBy { it.url }

            if (activeSources.isEmpty()) {
                _state.update {
                    it.copy(
                        isSyncing = false,
                        syncStatusMessage = "Enable at least one blocker to sync lists"
                    )
                }
                return
            }

            _state.update { state ->
                state.copy(
                    isSyncing = true,
                    syncStatusMessage = "Syncing protection lists...",
                    sourceStatuses = state.sourceStatuses.map { item ->
                        if (activeSources.any { it.url == item.source.url }) {
                            item.copy(isUpdating = true, errorMessage = null)
                        } else {
                            item
                        }
                    }
                )
            }

            var successCount = 0
            var failCount = 0

            for (source in activeSources) {
                val targetFile = cacheFileForUrl(dir, source.url)
                if (!forceRefresh && targetFile.exists() && targetFile.length() > 0L) {
                    successCount++
                    continue
                }

                val result = downloadFilterToFile(source.url, targetFile)
                val key = urlKey(source.url)
                if (result.isSuccess) {
                    successCount++
                    parsedFileCache.remove(targetFile.absolutePath)
                    val count = try {
                        parseDiskFileCached(targetFile)?.totalRuleCount ?: 0
                    } catch (_: Exception) {
                        0
                    }
                    val now = System.currentTimeMillis()
                    prefs?.edit()
                        ?.putInt("rule_count_$key", count)
                        ?.putLong("updated_at_$key", now)
                        ?.apply()
                } else {
                    failCount++
                    val err = result.exceptionOrNull()?.message ?: "Download failed"
                    _state.update { state ->
                        state.copy(
                            sourceStatuses = state.sourceStatuses.map { item ->
                                if (item.source.url == source.url) {
                                    item.copy(isUpdating = false, errorMessage = err)
                                } else {
                                    item
                                }
                            }
                        )
                    }
                }
            }

            val syncTime = System.currentTimeMillis()
            if (successCount > 0) {
                prefs?.edit()?.putLong(KEY_LAST_SYNC, syncTime)?.apply()
            }

            reloadFromCache()

            _state.update { state ->
                val finalMessage = when {
                    failCount == 0 -> "Filter lists synced"
                    successCount > 0 -> "Filter lists partially synced"
                    else -> "Offline — using local protection"
                }
                state.copy(
                    isSyncing = false,
                    lastSyncMillis = if (successCount > 0) syncTime else state.lastSyncMillis,
                    syncStatusMessage = finalMessage
                )
            }
        }
    }

    private fun downloadFilterToFile(url: String, targetFile: File): Result<Unit> {
        return try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Browson-Android/1.0")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val body = response.body ?: return Result.failure(IllegalStateException("Empty response"))
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp")
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output, bufferSize = 16 * 1024)
                    }
                }
                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun loadCustomListsMetadata(p: SharedPreferences): List<CustomFilterList> {
        val raw = p.getString(KEY_CUSTOM_LISTS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    val cat = try {
                        BlockerCategory.valueOf(obj.optString("category", BlockerCategory.ADS.name))
                    } catch (_: Exception) {
                        BlockerCategory.ADS
                    }
                    add(
                        CustomFilterList(
                            id = id,
                            name = name,
                            category = cat,
                            ruleCount = obj.optInt("ruleCount", 0),
                            enabled = obj.optBoolean("enabled", true),
                            addedAtMillis = obj.optLong("addedAtMillis", 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveCustomListsMetadata(p: SharedPreferences, lists: List<CustomFilterList>) {
        val arr = JSONArray()
        lists.forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("name", item.name)
                .put("category", item.category.name)
                .put("ruleCount", item.ruleCount)
                .put("enabled", item.enabled)
                .put("addedAtMillis", item.addedAtMillis)
            arr.put(obj)
        }
        p.edit().putString(KEY_CUSTOM_LISTS_JSON, arr.toString()).apply()
    }

    private fun cacheFileForUrl(dir: File, url: String): File {
        return File(dir, "filter_${urlKey(url)}.txt")
    }

    private fun urlKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
