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
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileReader
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

private data class CachedParsedFile(
    val length: Long,
    val lastModified: Long,
    val bucket: ParsedFilterBucket
)

private data class ActiveBucketsSnapshot(
    val adsBucket: ParsedFilterBucket,
    val trackerBucket: ParsedFilterBucket,
    val malwareBucket: ParsedFilterBucket,
    val popupBucket: ParsedFilterBucket
)

object ContentBlockerEngine {
    private const val PREFS_NAME = "browson_blocker_prefs"
    private const val KEY_AD_ENABLED = "ad_blocker_enabled"
    private const val KEY_AD_MODE = "ad_blocker_mode"
    private const val KEY_TRACKER_ENABLED = "tracker_blocker_enabled"
    private const val KEY_MALWARE_ENABLED = "malware_blocker_enabled"
    private const val KEY_POPUP_ENABLED = "popup_blocker_enabled"
    private const val KEY_ADULT_ENABLED = "adult_blocker_enabled"
    private const val KEY_AUTO_UPDATE = "auto_update_filters"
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
    private val BLOCKED_NO_CACHE_HEADERS = mapOf(
        "Cache-Control" to "no-store"
    )

    /**
     * In Chromium Android WebView, returning HTTP 200 (or even 403 with a readable body)
     * allows `fetch(url, { mode: 'no-cors' })` and `<script>`/`<img>` onload checks to
     * treat the blocked domain as reachable. Throwing IOException on read causes
     * Chromium's AndroidStreamReaderURLLoader to fail the request with a real network
     * error (matching uBlock Origin / AdGuard / Brave Shields ERR_BLOCKED_BY_CLIENT).
     */
    private class BlockedInputStream : InputStream() {
        override fun read(): Int {
            throw IOException("Blocked by Browson Shield")
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            throw IOException("Blocked by Browson Shield")
        }

        override fun available(): Int = 0
    }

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
    private val parsedAssetBucketCache = ConcurrentHashMap<String, ParsedFilterBucket>()
    private val parsedAssetRuleCounts = ConcurrentHashMap<String, Int>()
    private val sessionAllowedUnsafeHosts = ConcurrentHashMap.newKeySet<String>()
    private const val SSL_HOST_ALLOW_TTL_MS = 15L * 60_000L
    private val sessionAllowedSslHosts = ConcurrentHashMap<String, Long>()
    private val sessionAllowedTabSslEntries = ConcurrentHashMap<String, Long>()
    private const val POPUP_ALLOW_ONCE_TTL_MS = 25_000L
    private const val POPUP_HOST_TEMP_ALLOW_TTL_MS = 8_000L
    private val allowedPopupUrlsOnce = ConcurrentHashMap<String, Long>()
    private val allowedPopupHostsTemporarily = ConcurrentHashMap<String, Long>()
    private val eventSequence = java.util.concurrent.atomic.AtomicLong(0L)
    @Volatile
    private var lastExtractedPageHostPair: Pair<String, String>? = null

    @Volatile
    private var snapshot = buildSealedBaselineSnapshot(AdBlockerMode.NORMAL)

    private val _state = MutableStateFlow(buildInitialBaselineState(snapshot))
    val state: StateFlow<BlockerSettingsState> = _state.asStateFlow()

    private fun buildSealedBaselineSnapshot(mode: AdBlockerMode): ActiveBucketsSnapshot {
        return ActiveBucketsSnapshot(
            adsBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, mode).sealForRead(),
            trackerBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, mode).sealForRead(),
            malwareBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, mode).sealForRead(),
            popupBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, mode).sealForRead()
        )
    }

    private fun buildInitialBaselineState(initial: ActiveBucketsSnapshot): BlockerSettingsState {
        val adultRules = AdultContentBlocker.loadedRuleCount()
        val total = initial.adsBucket.totalRuleCount +
            initial.trackerBucket.totalRuleCount +
            initial.malwareBucket.totalRuleCount +
            initial.popupBucket.totalRuleCount +
            adultRules
        return BlockerSettingsState(
            totalRulesLoaded = total,
            adsRulesCount = initial.adsBucket.totalRuleCount,
            trackerRulesCount = initial.trackerBucket.totalRuleCount,
            malwareRulesCount = initial.malwareBucket.totalRuleCount,
            popupRulesCount = initial.popupBucket.totalRuleCount,
            adultRulesCount = adultRules,
            syncStatusMessage = "Diamond Shield active"
        )
    }

    internal fun isHighTierAssetCached(): Boolean =
        parsedAssetBucketCache.containsKey(BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH)

    fun trimMemory(aggressive: Boolean = false) {
        if (aggressive) {
            parsedFileCache.clear()
            parsedAssetBucketCache.clear()
            lastExtractedPageHostPair = null
        } else if (_state.value.adBlockerMode != AdBlockerMode.HIGH) {
            parsedAssetBucketCache.remove(BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH)
        }
        val now = System.currentTimeMillis()
        allowedPopupUrlsOnce.entries.removeIf { it.value < now }
        allowedPopupHostsTemporarily.entries.removeIf { it.value < now }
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
            "EXTREME" -> {
                p.edit().putString(KEY_AD_MODE, AdBlockerMode.HIGH.name).apply()
                AdBlockerMode.HIGH
            }
            "BALANCED" -> {
                p.edit().putString(KEY_AD_MODE, AdBlockerMode.NORMAL.name).apply()
                AdBlockerMode.NORMAL
            }
            "LITE" -> AdBlockerMode.LITE
            "HIGH" -> AdBlockerMode.HIGH
            "NORMAL", null -> AdBlockerMode.NORMAL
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
                adultBlockerEnabled = p.getBoolean(KEY_ADULT_ENABLED, true),
                autoUpdateFilters = p.getBoolean(KEY_AUTO_UPDATE, true),
                lastSyncMillis = p.getLong(KEY_LAST_SYNC, 0L),
                customFilterLists = savedCustomLists
            )
        }

        scope.launch {
            purgeLegacyFilterFilesLocked()
            reloadFromCacheAndMaybeSync()
        }
    }

    fun hasPersistedAdBlockerEnabled(): Boolean = prefs?.contains(KEY_AD_ENABLED) == true

    @JvmOverloads
    fun setAdBlockerEnabled(enabled: Boolean, sync: Boolean = false) {
        val wasEnabled = _state.value.adBlockerEnabled
        val editor = prefs?.edit()?.putBoolean(KEY_AD_ENABLED, enabled)
        if (editor != null) {
            if (sync) editor.commit() else editor.apply()
        }
        if (wasEnabled == enabled) return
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

    fun setAdultBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_ADULT_ENABLED, enabled)?.apply()
        _state.update { it.copy(adultBlockerEnabled = enabled) }
        scheduleReload()
    }

    fun setAutoUpdateFilters(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_AUTO_UPDATE, enabled)?.apply()
        _state.update { it.copy(autoUpdateFilters = enabled) }
        if (enabled) {
            scope.launch { syncMissingActiveSources() }
        }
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
        scheduleReload(preferSync = true)
        return item
    }

    fun setCustomFilterListEnabled(id: String, enabled: Boolean) {
        val updatedList = _state.value.customFilterLists.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        prefs?.let { saveCustomListsMetadata(it, updatedList) }
        _state.update { it.copy(customFilterLists = updatedList) }
        scheduleReload(preferSync = true)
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
        scheduleReload(preferSync = true)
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
                blockedTrackersCount = 0,
                blockedMalwareCount = 0,
                blockedPopupsCount = 0,
                blockedAdultCount = 0,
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
                recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
                recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
                recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
            )
        }
    }

    private fun prependRecentEvent(
        existing: List<PrivacyBlockEvent>,
        event: PrivacyBlockEvent
    ): List<PrivacyBlockEvent> {
        val copyCount = minOf(existing.size, MAX_RECENT_EVENTS - 1)
        val out = ArrayList<PrivacyBlockEvent>(copyCount + 1)
        out.add(event)
        for (i in 0 until copyCount) {
            out.add(existing[i])
        }
        return out
    }

    private fun buildEvent(
        host: String,
        pageHost: String,
        categoryLabel: String,
        category: BlockerCategory?,
        matchedRule: String
    ): PrivacyBlockEvent {
        return PrivacyBlockEvent(
            id = "blk-${eventSequence.incrementAndGet()}",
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

    fun allowSslHostForSession(hostOrUrl: String, ttlMs: Long = SSL_HOST_ALLOW_TTL_MS) {
        val host = if (hostOrUrl.contains("://")) FilterListParser.extractHost(hostOrUrl) else hostOrUrl.lowercase(Locale.US).removePrefix("www.")
        if (host.isNotBlank()) {
            val now = System.currentTimeMillis()
            sessionAllowedSslHosts.entries.removeIf { it.value <= now }
            sessionAllowedSslHosts[host] = now + ttlMs.coerceAtLeast(1_000L)
        }
    }

    fun isSslHostAllowedForSession(host: String): Boolean {
        val normalized = host.lowercase(Locale.US).removePrefix("www.")
        val expiresAt = sessionAllowedSslHosts[normalized] ?: return false
        if (expiresAt <= System.currentTimeMillis()) {
            sessionAllowedSslHosts.remove(normalized, expiresAt)
            return false
        }
        return true
    }

    fun computeSslCertificateFingerprint(certificate: android.net.http.SslCertificate?): String {
        if (certificate == null) return "none"
        val rawBytes = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                certificate.x509Certificate?.encoded
            } else {
                null
            }
        }.getOrNull() ?: runCatching {
            val bundle = android.net.http.SslCertificate.saveState(certificate)
            bundle.getByteArray("x509-certificate")
        }.getOrNull()
        val digestInput = rawBytes ?: buildString {
            append(certificate.issuedTo?.dName.orEmpty())
            append('|')
            append(certificate.issuedBy?.dName.orEmpty())
            append('|')
            append(certificate.validNotBeforeDate?.time ?: 0L)
            append('|')
            append(certificate.validNotAfterDate?.time ?: 0L)
        }.toByteArray(Charsets.UTF_8)
        return runCatching {
            val md = java.security.MessageDigest.getInstance("SHA-256")
            md.digest(digestInput).joinToString("") { "%02x".format(it) }
        }.getOrElse {
            digestInput.contentHashCode().toUInt().toString(16)
        }
    }

    private fun tabSslKey(tabId: String, normalizedHost: String, certFingerprint: String): String {
        return "$tabId|$normalizedHost|$certFingerprint"
    }

    fun allowSslForTab(
        tabId: String,
        hostOrUrl: String,
        certFingerprint: String,
        ttlMs: Long = SSL_HOST_ALLOW_TTL_MS
    ) {
        val cleanTabId = tabId.trim()
        val host = if (hostOrUrl.contains("://")) {
            FilterListParser.extractHost(hostOrUrl)
        } else {
            hostOrUrl.lowercase(Locale.US).removePrefix("www.")
        }
        val cleanFp = certFingerprint.trim().ifBlank { "none" }
        if (cleanTabId.isNotBlank() && host.isNotBlank()) {
            val now = System.currentTimeMillis()
            sessionAllowedTabSslEntries.entries.removeIf { it.value <= now }
            sessionAllowedTabSslEntries[tabSslKey(cleanTabId, host, cleanFp)] = now + ttlMs.coerceAtLeast(1_000L)
        }
    }

    fun isSslAllowedForTab(
        tabId: String,
        host: String,
        certFingerprint: String
    ): Boolean {
        val cleanTabId = tabId.trim()
        val normalized = host.lowercase(Locale.US).removePrefix("www.")
        val cleanFp = certFingerprint.trim().ifBlank { "none" }
        if (cleanTabId.isBlank() || normalized.isBlank()) return false
        val key = tabSslKey(cleanTabId, normalized, cleanFp)
        val expiresAt = sessionAllowedTabSslEntries[key] ?: return false
        if (expiresAt <= System.currentTimeMillis()) {
            sessionAllowedTabSslEntries.remove(key, expiresAt)
            return false
        }
        return true
    }

    fun clearSslForTab(tabId: String) {
        val prefix = "${tabId.trim()}|"
        if (prefix == "|") return
        sessionAllowedTabSslEntries.keys.removeIf { it.startsWith(prefix) }
    }

    fun clearSessionSslHosts() {
        sessionAllowedSslHosts.clear()
        sessionAllowedTabSslEntries.clear()
    }

    fun allowPopupNavigationOnce(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) return
        pruneExpiredPopupAllows()
        val expiresAt = System.currentTimeMillis() + POPUP_ALLOW_ONCE_TTL_MS
        allowedPopupUrlsOnce[clean] = expiresAt
        if (clean.startsWith("http://", ignoreCase = true)) {
            allowedPopupUrlsOnce["https://" + clean.substring(7)] = expiresAt
        }
    }

    fun consumeAllowedPopupNavigation(url: String): Boolean {
        val clean = url.trim()
        if (clean.isBlank()) return false
        val now = System.currentTimeMillis()
        val expiry = allowedPopupUrlsOnce.remove(clean)
        if (expiry != null && expiry >= now) {
            if (clean.startsWith("https://", ignoreCase = true)) {
                allowedPopupUrlsOnce.remove("http://" + clean.substring(8))
            } else if (clean.startsWith("http://", ignoreCase = true)) {
                allowedPopupUrlsOnce.remove("https://" + clean.substring(7))
            }
            return true
        }
        return false
    }

    fun allowPopupHostTemporarily(hostOrUrl: String) {
        val host = if (hostOrUrl.contains("://")) {
            FilterListParser.extractHost(hostOrUrl)
        } else {
            hostOrUrl.trim().lowercase(Locale.US).removePrefix("www.")
        }
        if (host.isBlank()) return
        pruneExpiredPopupAllows()
        allowedPopupHostsTemporarily[host] = System.currentTimeMillis() + POPUP_HOST_TEMP_ALLOW_TTL_MS
    }

    fun isPopupHostTemporarilyAllowed(hostOrUrl: String): Boolean {
        val host = if (hostOrUrl.contains("://")) {
            FilterListParser.extractHost(hostOrUrl)
        } else {
            hostOrUrl.trim().lowercase(Locale.US).removePrefix("www.")
        }
        if (host.isBlank()) return false
        val expiry = allowedPopupHostsTemporarily[host] ?: return false
        if (expiry < System.currentTimeMillis()) {
            allowedPopupHostsTemporarily.remove(host, expiry)
            return false
        }
        return true
    }

    private fun pruneExpiredPopupAllows() {
        val now = System.currentTimeMillis()
        allowedPopupUrlsOnce.entries.removeIf { it.value < now }
        allowedPopupHostsTemporarily.entries.removeIf { it.value < now }
    }

    fun resetToDefaults() {
        sessionAllowedUnsafeHosts.clear()
        allowedPopupUrlsOnce.clear()
        allowedPopupHostsTemporarily.clear()
        prefs?.edit()
            ?.putBoolean(KEY_AD_ENABLED, true)
            ?.putString(KEY_AD_MODE, AdBlockerMode.NORMAL.name)
            ?.putBoolean(KEY_TRACKER_ENABLED, true)
            ?.putBoolean(KEY_MALWARE_ENABLED, true)
            ?.putBoolean(KEY_POPUP_ENABLED, true)
            ?.putBoolean(KEY_ADULT_ENABLED, true)
            ?.putBoolean(KEY_AUTO_UPDATE, true)
            ?.apply()
        _state.update {
            it.copy(
                adBlockerEnabled = true,
                adBlockerMode = AdBlockerMode.NORMAL,
                trackerBlockerEnabled = true,
                malwareBlockerEnabled = true,
                popupBlockerEnabled = true,
                adultBlockerEnabled = true,
                autoUpdateFilters = true
            )
        }
        scheduleReload(preferSync = true)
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
        precomputedResourceType: BlockerResourceType? = null,
        skipYouTubeCheck: Boolean = false
    ): WebResourceResponse? {
        if (request.isForMainFrame) return null
        val reqUrl = request.url?.toString() ?: return null
        val headers = request.requestHeaders
        val effectivePageUrl = resolveEffectivePageUrl(pageUrl, headers)
        if (!skipYouTubeCheck && YouTubeAdBlocker.isYouTubeContext(effectivePageUrl, reqUrl, isMainFrame = request.isForMainFrame)) {
            return null
        }
        val resourceType = precomputedResourceType ?: inferResourceType(reqUrl, headers)
        val decision = shouldBlockResource(
            requestUrl = reqUrl,
            pageUrl = effectivePageUrl,
            resourceType = resourceType,
            skipYouTubeCheck = true
        ) ?: return null
        return buildBlockedResponse(decision.resourceType)
    }

    internal fun resolveEffectivePageUrl(pageUrl: String, headers: Map<String, String>?): String {
        val cleanPageUrl = pageUrl.trim()
        if (cleanPageUrl.isBlank() || cleanPageUrl.equals("about:blank", ignoreCase = true)) {
            if (!headers.isNullOrEmpty()) {
                for ((key, value) in headers) {
                    if ((key.equals("Referer", ignoreCase = true) || key.equals("Origin", ignoreCase = true)) &&
                        value.isNotBlank()
                    ) {
                        return value
                    }
                }
            }
            return pageUrl
        }
        if (!headers.isNullOrEmpty()) {
            for ((key, value) in headers) {
                if ((key.equals("Referer", ignoreCase = true) || key.equals("Origin", ignoreCase = true)) &&
                    value.isNotBlank() &&
                    YouTubeAdBlocker.isYouTubePage(value)
                ) {
                    return value
                }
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
                    k.equals("Sec-Fetch-Dest", ignoreCase = true) -> fetchDest = v
                    k.equals("Accept", ignoreCase = true) -> accept = v
                    k.equals("X-Requested-With", ignoreCase = true) -> xRequestedWith = v
                }
            }
            if (fetchDest != null) {
                when {
                    fetchDest.equals("script", ignoreCase = true) -> return BlockerResourceType.SCRIPT
                    fetchDest.equals("style", ignoreCase = true) -> return BlockerResourceType.STYLESHEET
                    fetchDest.equals("image", ignoreCase = true) -> return BlockerResourceType.IMAGE
                    fetchDest.equals("iframe", ignoreCase = true) || fetchDest.equals("frame", ignoreCase = true) ->
                        return BlockerResourceType.SUBDOCUMENT
                    fetchDest.equals("empty", ignoreCase = true) -> return BlockerResourceType.XHR
                }
            }
            if (!xRequestedWith.isNullOrBlank()) return BlockerResourceType.XHR
            if (accept != null) {
                when {
                    accept.contains("text/css", ignoreCase = true) -> return BlockerResourceType.STYLESHEET
                    accept.contains("image/", ignoreCase = true) -> return BlockerResourceType.IMAGE
                    accept.contains("application/json", ignoreCase = true) -> return BlockerResourceType.XHR
                    accept.contains("javascript", ignoreCase = true) -> return BlockerResourceType.SCRIPT
                }
            }
        }

        val qIdx = requestUrl.indexOf('?')
        val hIdx = requestUrl.indexOf('#')
        val pathEnd = when {
            qIdx >= 0 && hIdx >= 0 -> minOf(qIdx, hIdx)
            qIdx >= 0 -> qIdx
            hIdx >= 0 -> hIdx
            else -> requestUrl.length
        }
        val path = requestUrl.substring(0, pathEnd)
        return when {
            path.endsWith(".js", ignoreCase = true) || path.endsWith(".mjs", ignoreCase = true) ->
                BlockerResourceType.SCRIPT
            path.endsWith(".css", ignoreCase = true) -> BlockerResourceType.STYLESHEET
            path.endsWith(".png", ignoreCase = true) || path.endsWith(".jpg", ignoreCase = true) ||
                path.endsWith(".jpeg", ignoreCase = true) || path.endsWith(".gif", ignoreCase = true) ||
                path.endsWith(".webp", ignoreCase = true) || path.endsWith(".svg", ignoreCase = true) ||
                path.endsWith(".ico", ignoreCase = true) -> BlockerResourceType.IMAGE
            path.contains("/collect", ignoreCase = true) ||
                path.contains("/beacon", ignoreCase = true) ||
                path.contains("/telemetry", ignoreCase = true) -> BlockerResourceType.XHR
            else -> BlockerResourceType.OTHER
        }
    }

    internal fun buildBlockedResponse(resourceType: BlockerResourceType): WebResourceResponse {
        return when (resourceType) {
            BlockerResourceType.SCRIPT -> WebResourceResponse(
                "application/javascript",
                "UTF-8",
                403,
                "Blocked",
                BLOCKED_NO_CACHE_HEADERS,
                BlockedInputStream()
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
                403,
                "Blocked",
                BLOCKED_NO_CACHE_HEADERS,
                BlockedInputStream()
            )
            BlockerResourceType.XHR -> WebResourceResponse(
                "application/json",
                "UTF-8",
                403,
                "Blocked",
                BLOCKED_NO_CACHE_HEADERS,
                BlockedInputStream()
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
                403,
                "Blocked",
                BLOCKED_NO_CACHE_HEADERS,
                BlockedInputStream()
            )
        }
    }

    private fun extractPageHostCached(pageUrl: String): String {
        if (pageUrl.isBlank()) return ""
        val cached = lastExtractedPageHostPair
        if (cached != null && cached.first == pageUrl) return cached.second
        val extracted = FilterListParser.extractHost(pageUrl)
        lastExtractedPageHostPair = pageUrl to extracted
        return extracted
    }

    /**
     * Checks sub-resource requests (scripts, images, XHR, frames) from WebView.shouldInterceptRequest.
     */
    @JvmOverloads
    fun shouldBlockResource(
        requestUrl: String,
        pageUrl: String,
        resourceType: BlockerResourceType = BlockerResourceType.OTHER,
        skipYouTubeCheck: Boolean = false
    ): BlockDecision? {
        if (requestUrl.isBlank()) return null
        val isHttp = requestUrl.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            requestUrl.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        if (!isHttp) return null

        if (!skipYouTubeCheck && YouTubeAdBlocker.isYouTubeContext(pageUrl, requestUrl)) return null

        val current = _state.value
        if (!current.anyBlockerEnabled) return null

        val reqHost = FilterListParser.extractHost(requestUrl)
        if (reqHost.isBlank()) return null
        val pageHost = extractPageHostCached(pageUrl)

        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        // Fast-path first-party benchmark & compute assets (WebGL/WebGPU shaders, WASM, Speedometer/MotionMark suites)
        if (!isThirdParty && (
                pageHost == "browserbench.org" || pageHost.endsWith(".browserbench.org") ||
                    pageHost == "gpuscore.com" || pageHost.endsWith(".gpuscore.com")
                )
        ) {
            return null
        }

        val lowerUrl = requestUrl.lowercase(Locale.US)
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
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, rule, reqHost, resourceType)
            }
        }

        // 4. Adult Content Blocker (subresources, scripts, frames, images)
        if (current.adultBlockerEnabled &&
            !isUnsafeHostAllowedForSession(reqHost) &&
            !isUnsafeHostAllowedForSession(pageHost)
        ) {
            AdultContentBlocker.matchUrl(requestUrl, reqHost, isMainFrame = false)?.let { adultRule ->
                val fullRule = "adult:$adultRule"
                val event = buildEvent(reqHost, pageHost, "Adult", BlockerCategory.MALWARE, fullRule)
                _state.update {
                    it.copy(
                        blockedAdultCount = it.blockedAdultCount + 1,
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, fullRule, reqHost, resourceType)
            }
        }

        // 5. Pop-ups Blocker (domain-level ad/popup scripts)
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
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
        if (YouTubeAdBlocker.isYouTubePage(targetUrl)) return null
        val lowerUrl = targetUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank() || isUnsafeHostAllowedForSession(reqHost)) return null

        com.example.security.AppSecurityGuard.inspectWebsite(targetUrl)?.let { threat ->
            val event = buildEvent(threat.host, threat.host, "Security", BlockerCategory.MALWARE, threat.ruleId)
            _state.update {
                it.copy(
                    blockedMalwareCount = it.blockedMalwareCount + 1,
                    recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                )
            }
            return BlockDecision(BlockerCategory.MALWARE, threat.ruleId, threat.host)
        }

        val current = _state.value
        if (current.adultBlockerEnabled) {
            AdultContentBlocker.matchUrl(targetUrl, reqHost, isMainFrame = true)?.let { adultRule ->
                val fullRule = "adult:$adultRule"
                val event = buildEvent(reqHost, reqHost, "Adult", BlockerCategory.MALWARE, fullRule)
                _state.update {
                    it.copy(
                        blockedAdultCount = it.blockedAdultCount + 1,
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, fullRule, reqHost)
            }
        }
        if (!current.malwareBlockerEnabled) return null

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
                    recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                )
            }
            return BlockDecision(BlockerCategory.MALWARE, rule, reqHost)
        }
        return null
    }

    /**
     * Checks loaded page DOM metadata (rating=adult, RTA, title/description cues) for disguised adult sites.
     */
    fun inspectPageMetadataAndBlockIfAdult(targetUrl: String, rawJsResult: String?): BlockDecision? {
        if (targetUrl.isBlank() || rawJsResult.isNullOrBlank()) return null
        val current = _state.value
        if (!current.adultBlockerEnabled) return null
        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank() || isUnsafeHostAllowedForSession(reqHost)) return null

        val payload = AdultContentBlocker.parseMetadataProbeResult(rawJsResult) ?: return null
        val matched = AdultContentBlocker.inspectPageContent(
            url = targetUrl,
            payload = payload
        ) ?: return null

        val fullRule = "adult:$matched"
        val event = buildEvent(reqHost, reqHost, "Adult", BlockerCategory.MALWARE, fullRule)
        _state.update {
            it.copy(
                blockedAdultCount = it.blockedAdultCount + 1,
                recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
            )
        }
        return BlockDecision(BlockerCategory.MALWARE, fullRule, reqHost)
    }

    fun buildSecurityBlockedHtmlResponse(decision: BlockDecision): WebResourceResponse {
        val safeHost = decision.matchedHost.replace("<", "").replace(">", "")
        val safeRule = decision.matchedRule.replace("<", "").replace(">", "")
        val isAdult = safeRule.startsWith("adult:")
        val title = if (isAdult) "Adult Content Warning" else "Privacy &amp; Security Warning"
        val adultDetail = safeRule.removePrefix("adult:")
        val bodyText = when {
            isAdult && adultDetail.startsWith("page-text:") -> {
                val term = adultDetail.removePrefix("page-text:")
                "Browson detected explicit text or content (<strong>$term</strong>) on <strong>$safeHost</strong>."
            }
            isAdult && adultDetail.startsWith("age-gate:") -> {
                val term = adultDetail.removePrefix("age-gate:")
                "Browson detected an adult age warning and explicit content (<strong>$term</strong>) on <strong>$safeHost</strong>."
            }
            isAdult -> {
                "Browson blocked <strong>$safeHost</strong> because it contains adult or explicit content ($safeRule)."
            }
            else -> {
                "Browson blocked <strong>$safeHost</strong> because of a privacy or security issue ($safeRule)."
            }
        }
        val html = """
            <!doctype html>
            <html><head><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{font-family:sans-serif;background:#1a1114;color:#f8e8ea;display:flex;align-items:center;justify-content:center;min-height:90vh;margin:0;padding:24px;}
            .card{max-width:420px;background:#2a171c;border:1px solid #dc2626;border-radius:16px;padding:24px;text-align:center;}
            h2{color:#f87171;margin:0 0 8px;}p{font-size:14px;line-height:1.5;color:#e5d0d4;}</style></head>
            <body><div class="card"><h2>$title</h2>
            <p>$bodyText</p>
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
     * Strips tracking query parameters (Diamond Tracker & Diamond Privacy Filter Lists)
     * on HTTP/HTTPS navigations when Privacy Protection or Tracker Blocker is active,
     * preserving playback & auth flows.
     */
    fun stripTrackingQueryParams(url: String): String {
        val current = _state.value
        if (url.isBlank() || (!current.malwareBlockerEnabled && !current.trackerBlockerEnabled)) return url
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return url

        val snap = snapshot
        val privacyParams = if (current.malwareBlockerEnabled) snap.malwareBucket.trackingQueryParams else emptySet()
        val trackerParams = if (current.trackerBlockerEnabled) snap.trackerBucket.trackingQueryParams else emptySet()
        if (privacyParams.isEmpty() && trackerParams.isEmpty()) return url

        val host = FilterListParser.extractHost(url)
        if (com.example.webview.WebLoginScripts.isAuthFlowUrl(url) ||
            com.example.webview.WebViewScriptBuilders.isSignedOrDownloadUrl(url) ||
            host == "accounts.google.com" ||
            host.startsWith("auth.") ||
            host.startsWith("login.") ||
            host.contains("oauth")
        ) {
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
            if (key in privacyParams || keyLower in privacyParams ||
                key in trackerParams || keyLower in trackerParams
            ) {
                strippedNames.add(keyLower)
            } else {
                kept.add(part)
            }
        }
        if (strippedNames.isEmpty()) return url

        val usePrivacyCategory = current.malwareBlockerEnabled
        val event = buildEvent(
            host = host.ifBlank { "url-tracking" },
            pageHost = host,
            categoryLabel = if (usePrivacyCategory) "Privacy" else "Tracker",
            category = if (usePrivacyCategory) BlockerCategory.MALWARE else BlockerCategory.TRACKERS,
            matchedRule = "removeparam=${strippedNames.first()}"
        )
        _state.update {
            it.copy(
                blockedMalwareCount = if (usePrivacyCategory) it.blockedMalwareCount + 1 else it.blockedMalwareCount,
                blockedTrackersCount = if (!usePrivacyCategory) it.blockedTrackersCount + 1 else it.blockedTrackersCount,
                recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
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
     * from the active Diamond Ads (Lite / Normal / High) and Diamond Pop-up Filter lists.
     */
    fun buildCosmeticFilterJs(pageUrl: String): String? {
        if (YouTubeAdBlocker.isYouTubePage(pageUrl)) return null
        val current = _state.value
        if (!current.popupBlockerEnabled && !current.adBlockerEnabled) return null
        val pageHost = FilterListParser.extractHost(pageUrl)
        if (pageHost == "browserbench.org" || pageHost.endsWith(".browserbench.org") ||
            pageHost == "gpuscore.com" || pageHost.endsWith(".gpuscore.com")
        ) {
            return null
        }
        val snap = snapshot

        val maxTotal = when (current.adBlockerMode) {
            AdBlockerMode.LITE -> 260
            AdBlockerMode.NORMAL -> 460
            AdBlockerMode.HIGH -> 680
        }
        val selectors = ArrayList<String>(maxTotal)
        val seen = HashSet<String>()

        if (current.popupBlockerEnabled) {
            val popupLimit = when (current.adBlockerMode) {
                AdBlockerMode.LITE -> 100
                AdBlockerMode.NORMAL -> 180
                AdBlockerMode.HIGH -> 240
            }
            snap.popupBucket.cosmeticSelectorsForHost(pageHost, limit = popupLimit).forEach { sel ->
                if (selectors.size < maxTotal && seen.add(sel)) {
                    selectors.add(sel)
                }
            }
        }
        if (current.adBlockerEnabled) {
            val adsLimit = when (current.adBlockerMode) {
                AdBlockerMode.LITE -> 160
                AdBlockerMode.NORMAL -> 280
                AdBlockerMode.HIGH -> 440
            }
            snap.adsBucket.cosmeticSelectorsForHost(pageHost, limit = adsLimit).forEach { sel ->
                if (selectors.size < maxTotal && seen.add(sel)) {
                    selectors.add(sel)
                }
            }
        }
        val hostLabels = pageHost.lowercase(Locale.US).split('.')
        val isPinterestHost = (hostLabels.size >= 2 && hostLabels[hostLabels.size - 2] == "pinterest") ||
            (hostLabels.size >= 3 && hostLabels[hostLabels.size - 3] == "pinterest" && hostLabels[hostLabels.size - 2].length <= 3)
        if (isPinterestHost) {
            selectors.removeAll { sel ->
                val lower = sel.lowercase(Locale.US)
                lower.contains("giftwrap") || lower.contains("interstitial") || lower.contains("growthunauthpinimage")
            }
        }
        if (selectors.isEmpty()) return null

        val cssText = selectors.joinToString(",") + "{display:none!important;height:0!important;min-height:0!important;margin:0!important;padding:0!important;}"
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
        if (YouTubeAdBlocker.isYouTubeContext(currentPageUrl, targetUrl, isMainFrame = true)) return null
        val lowerUrl = targetUrl.lowercase(Locale.US)
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val current = _state.value
        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank()) return null
        val pageHost = FilterListParser.extractHost(currentPageUrl)

        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        val snap = snapshot

        // 0. App Security main-frame check
        if (!isUnsafeHostAllowedForSession(reqHost)) {
            com.example.security.AppSecurityGuard.inspectWebsite(targetUrl)?.let { threat ->
                val event = buildEvent(threat.host, pageHost, "Security", BlockerCategory.MALWARE, threat.ruleId)
                _state.update {
                    it.copy(
                        blockedMalwareCount = it.blockedMalwareCount + 1,
                        recentBlockedEvents = (listOf(event) + it.recentBlockedEvents).take(MAX_RECENT_EVENTS)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, threat.ruleId, threat.host)
            }
        }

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
        if (current.popupBlockerEnabled && isThirdParty && !isUnsafeHostAllowedForSession(reqHost)) {
            val matchedPopupRule = snap.popupBucket.matches(
                requestHost = reqHost,
                requestUrlLower = lowerUrl,
                pageHost = pageHost,
                isThirdParty = true,
                resourceType = BlockerResourceType.OTHER,
                isPopupContext = true
            ) ?: matchSuspiciousPopupPattern(reqHost, lowerUrl)
            matchedPopupRule?.let { rule ->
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

        // 3. Adult Content Blocker main-frame / redirect protection
        if (current.adultBlockerEnabled && !isUnsafeHostAllowedForSession(reqHost)) {
            AdultContentBlocker.matchUrl(targetUrl, reqHost, isMainFrame = true)?.let { adultRule ->
                val fullRule = "adult:$adultRule"
                val event = buildEvent(reqHost, pageHost, "Adult", BlockerCategory.MALWARE, fullRule)
                _state.update {
                    it.copy(
                        blockedAdultCount = it.blockedAdultCount + 1,
                        recentBlockedEvents = prependRecentEvent(it.recentBlockedEvents, event)
                    )
                }
                return BlockDecision(BlockerCategory.MALWARE, fullRule, reqHost)
            }
        }

        // 3. Ad-click & tracker redirect main-frame protection (3rd-party click redirects only)
        if (current.adBlockerEnabled && isThirdParty && !isUnsafeHostAllowedForSession(reqHost)) {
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

    private val SUSPICIOUS_POPUP_PATH_REGEX = Regex(
        """(?i)/(?:pop[-_]?under|click[-_]?under|afu\.php|jump/next\.php|in[-_]?page[-_]?push|smartlink|directlink|sw-check-permissions)(?:$|[/?#])"""
    )
    private val SUSPICIOUS_POPUP_QUERY_REGEX = Regex(
        """(?i)[?&](?:zoneid|popunder|clickunder)=[^&\s]+|[?&]zone=\d{4,}"""
    )
    private val SUSPICIOUS_POPUP_HOST_REGEX = Regex(
        """(?i)(?:^|\.)(?:popunder|clickunder|popads|popcash|onclick(?:algo|mega|rev|super|max|top|predictiv|performance)|inpagepush|pushsdk)\."""
    )

    internal fun matchSuspiciousPopupPattern(requestHost: String, requestUrlLower: String): String? {
        if (SUSPICIOUS_POPUP_HOST_REGEX.containsMatchIn(requestHost)) return "popup-heuristic:host"
        if (SUSPICIOUS_POPUP_PATH_REGEX.containsMatchIn(requestUrlLower)) return "popup-heuristic:path"
        if (SUSPICIOUS_POPUP_QUERY_REGEX.containsMatchIn(requestUrlLower)) return "popup-heuristic:query"
        return null
    }

    private fun purgeLegacyFilterFilesLocked() {
        val dir = filtersDir ?: return
        runCatching {
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("filter_") && file.name.endsWith(".txt")) {
                    parsedFileCache.remove(file.absolutePath)
                    file.delete()
                }
            }
        }
    }

    private suspend fun reloadFromCacheAndMaybeSync() {
        reloadFromCache()
    }

    private suspend fun syncMissingActiveSources() {
        reloadFromCache()
    }

    private fun applyBaselineSnapshotSync() {
        synchronized(reloadLock) {
            val effectiveMode = _state.value.adBlockerMode
            snapshot = buildSealedBaselineSnapshot(effectiveMode)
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

    private fun parseAssetDirect(ctx: Context, assetPath: String): ParsedFilterBucket? {
        parsedAssetBucketCache[assetPath]?.let { return it }
        val parsed = runCatching {
            val merged = ParsedFilterBucket()
            BlockerFilterCatalog.openAssetChunks(ctx, assetPath).forEach { reader ->
                reader.use { r ->
                    merged.mergeFrom(FilterListParser.parse(r))
                }
            }
            merged
        }.getOrNull() ?: return null
        // Cache lightweight & active assets so toggling trackers/popups doesn't re-parse,
        // and lazily keep HIGH-tier rules only while HIGH mode is selected.
        if (assetPath != BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH ||
            _state.value.adBlockerMode == AdBlockerMode.HIGH
        ) {
            parsedAssetBucketCache[assetPath] = parsed
        }
        return parsed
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
        val ctx = appContext

        val effectiveMode = s.adBlockerMode
        val adsBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, effectiveMode)
        val trackerBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, effectiveMode)
        val malwareBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, effectiveMode)
        val popupBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, effectiveMode)

        val parsedCountsByAsset = mutableMapOf<String, Int>()

        if (effectiveMode != AdBlockerMode.HIGH || !s.adBlockerEnabled) {
            // Lazy memory release: do not hold 1.9 MB HIGH-tier rules in memory on LITE/NORMAL startup
            parsedAssetBucketCache.remove(BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH)
        }

        if (ctx != null) {
            val activeSources = BlockerFilterCatalog.activeSources(
                adBlockerEnabled = s.adBlockerEnabled,
                adBlockerMode = s.adBlockerMode,
                trackerEnabled = s.trackerBlockerEnabled,
                malwareEnabled = s.malwareBlockerEnabled,
                popupEnabled = s.popupBlockerEnabled
            )
            activeSources.distinctBy { it.assetPath to it.category }.forEach { source ->
                if (_state.value.adBlockerMode != effectiveMode) return effectiveMode
                if (source.assetPath == BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH &&
                    effectiveMode != AdBlockerMode.HIGH
                ) {
                    return@forEach
                }
                val parsed = parseAssetDirect(ctx, source.assetPath) ?: return@forEach
                parsedCountsByAsset[source.assetPath] = parsed.totalRuleCount
                when (source.category) {
                    BlockerCategory.ADS -> adsBucket.mergeFrom(parsed)
                    BlockerCategory.TRACKERS -> trackerBucket.mergeFrom(parsed)
                    BlockerCategory.MALWARE -> malwareBucket.mergeFrom(parsed)
                    BlockerCategory.POPUPS -> popupBucket.mergeFrom(parsed)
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

        adsBucket.sealForRead()
        trackerBucket.sealForRead()
        malwareBucket.sealForRead()
        popupBucket.sealForRead()

        snapshot = ActiveBucketsSnapshot(
            adsBucket = adsBucket,
            trackerBucket = trackerBucket,
            malwareBucket = malwareBucket,
            popupBucket = popupBucket
        )

        parsedCountsByAsset.forEach { (path, count) ->
            parsedAssetRuleCounts[path] = count
        }

        if (ctx != null && s.adultBlockerEnabled) {
            AdultContentBlocker.loadBundledAsset(ctx)
        }
        val adsCount = if (s.adBlockerEnabled) adsBucket.totalRuleCount else 0
        val trackerCount = if (s.trackerBlockerEnabled) trackerBucket.totalRuleCount else 0
        val malwareCount = if (s.malwareBlockerEnabled) malwareBucket.totalRuleCount else 0
        val popupCount = if (s.popupBlockerEnabled) popupBucket.totalRuleCount else 0
        val adultCount = if (s.adultBlockerEnabled) AdultContentBlocker.loadedRuleCount() else 0
        val total = adsCount + trackerCount + malwareCount + popupCount + adultCount

        val updatedStatuses = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map { src ->
            val loadedCount = parsedCountsByAsset[src.assetPath]
                ?: parsedAssetRuleCounts[src.assetPath]
                ?: 0
            FilterSourceStatus(
                source = src,
                ruleCount = loadedCount,
                isCached = true,
                lastUpdatedMillis = s.lastSyncMillis,
                isUpdating = false,
                errorMessage = null
            )
        }

        _state.update {
            it.copy(
                totalRulesLoaded = total,
                adsRulesCount = adsCount,
                trackerRulesCount = trackerCount,
                malwareRulesCount = malwareCount,
                popupRulesCount = popupCount,
                adultRulesCount = adultCount,
                sourceStatuses = updatedStatuses,
                syncStatusMessage = "Diamond Shield active"
            )
        }
        return effectiveMode
    }

    private suspend fun performSync(@Suppress("UNUSED_PARAMETER") forceRefresh: Boolean) {
        syncMutex.withLock {
            _state.update {
                it.copy(
                    isSyncing = false,
                    syncStatusMessage = "Diamond Shield active"
                )
            }
            reloadFromCache()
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
}
