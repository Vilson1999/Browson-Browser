package com.example.blocker

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import java.io.File
import java.io.FileReader
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private data class ActiveBucketsSnapshot(
    val adsBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL),
    val trackerBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS),
    val malwareBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE),
    val popupBucket: ParsedFilterBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS)
)

object ContentBlockerEngine {
    private const val PREFS_NAME = "browson_blocker_prefs"
    private const val KEY_AD_ENABLED = "ad_blocker_enabled"
    private const val KEY_AD_MODE = "ad_blocker_mode"
    private const val KEY_TRACKER_ENABLED = "tracker_blocker_enabled"
    private const val KEY_MALWARE_ENABLED = "malware_blocker_enabled"
    private const val KEY_POPUP_ENABLED = "popup_blocker_enabled"
    private const val KEY_AUTO_UPDATE = "auto_update_filters"
    private const val KEY_LAST_SYNC = "last_sync_millis"
    private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60L * 60L * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncMutex = Mutex()

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var filtersDir: File? = null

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

        val p = prefs!!
        val savedMode = try {
            AdBlockerMode.valueOf(p.getString(KEY_AD_MODE, AdBlockerMode.NORMAL.name) ?: AdBlockerMode.NORMAL.name)
        } catch (_: Exception) {
            AdBlockerMode.NORMAL
        }

        _state.update {
            it.copy(
                adBlockerEnabled = p.getBoolean(KEY_AD_ENABLED, true),
                adBlockerMode = savedMode,
                trackerBlockerEnabled = p.getBoolean(KEY_TRACKER_ENABLED, true),
                malwareBlockerEnabled = p.getBoolean(KEY_MALWARE_ENABLED, true),
                popupBlockerEnabled = p.getBoolean(KEY_POPUP_ENABLED, true),
                autoUpdateFilters = p.getBoolean(KEY_AUTO_UPDATE, true),
                lastSyncMillis = p.getLong(KEY_LAST_SYNC, 0L)
            )
        }

        scope.launch {
            reloadFromCacheAndMaybeSync()
        }
    }

    fun setAdBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_AD_ENABLED, enabled)?.apply()
        _state.update { it.copy(adBlockerEnabled = enabled) }
        if (filtersDir == null) {
            reloadFromCache()
        } else {
            scope.launch {
                reloadFromCache()
                if (enabled && _state.value.autoUpdateFilters) {
                    syncMissingActiveSources()
                }
            }
        }
    }

    fun setAdBlockerMode(mode: AdBlockerMode) {
        if (_state.value.adBlockerMode == mode) return
        prefs?.edit()?.putString(KEY_AD_MODE, mode.name)?.apply()
        _state.update { it.copy(adBlockerMode = mode) }
        if (filtersDir == null) {
            reloadFromCache()
        } else {
            scope.launch {
                reloadFromCache()
                if (_state.value.adBlockerEnabled && _state.value.autoUpdateFilters) {
                    syncMissingActiveSources()
                }
            }
        }
    }

    fun setTrackerBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_TRACKER_ENABLED, enabled)?.apply()
        _state.update { it.copy(trackerBlockerEnabled = enabled) }
        if (filtersDir == null) {
            reloadFromCache()
        } else {
            scope.launch {
                reloadFromCache()
                if (enabled && _state.value.autoUpdateFilters) {
                    syncMissingActiveSources()
                }
            }
        }
    }

    fun setMalwareBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_MALWARE_ENABLED, enabled)?.apply()
        _state.update { it.copy(malwareBlockerEnabled = enabled) }
        if (filtersDir == null) {
            reloadFromCache()
        } else {
            scope.launch {
                reloadFromCache()
                if (enabled && _state.value.autoUpdateFilters) {
                    syncMissingActiveSources()
                }
            }
        }
    }

    fun setPopupBlockerEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_POPUP_ENABLED, enabled)?.apply()
        _state.update { it.copy(popupBlockerEnabled = enabled) }
        if (filtersDir == null) {
            reloadFromCache()
        } else {
            scope.launch {
                reloadFromCache()
                if (enabled && _state.value.autoUpdateFilters) {
                    syncMissingActiveSources()
                }
            }
        }
    }

    fun setAutoUpdateFilters(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_AUTO_UPDATE, enabled)?.apply()
        _state.update { it.copy(autoUpdateFilters = enabled) }
        if (enabled) {
            scope.launch { syncMissingActiveSources() }
        }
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
                blockedPopupsCount = 0
            )
        }
    }

    fun recordPopupBlocked() {
        _state.update { it.copy(blockedPopupsCount = it.blockedPopupsCount + 1) }
    }

    /**
     * Checks sub-resource requests (scripts, images, XHR, frames) from WebView.shouldInterceptRequest.
     */
    fun shouldBlockResource(requestUrl: String, pageUrl: String): BlockDecision? {
        if (requestUrl.isBlank()) return null
        val lowerUrl = requestUrl.lowercase()
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val current = _state.value
        if (!current.anyBlockerEnabled) return null

        val reqHost = FilterListParser.extractHost(requestUrl)
        if (reqHost.isBlank()) return null
        val pageHost = FilterListParser.extractHost(pageUrl)
        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        val snap = snapshot

        // 1. Malware & Security (highest priority, applies to 1st & 3rd party)
        if (current.malwareBlockerEnabled) {
            snap.malwareBucket.matches(reqHost, lowerUrl, isThirdParty, isPopupContext = false)?.let { rule ->
                _state.update { it.copy(blockedMalwareCount = it.blockedMalwareCount + 1) }
                return BlockDecision(BlockerCategory.MALWARE, rule, reqHost)
            }
        }

        // 2. Ad Blocker
        if (current.adBlockerEnabled) {
            snap.adsBucket.matches(reqHost, lowerUrl, isThirdParty, isPopupContext = false)?.let { rule ->
                _state.update { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
                return BlockDecision(BlockerCategory.ADS, rule, reqHost)
            }
        }

        // 3. Tracker Blocker
        if (current.trackerBlockerEnabled) {
            snap.trackerBucket.matches(reqHost, lowerUrl, isThirdParty, isPopupContext = false)?.let { rule ->
                _state.update { it.copy(blockedTrackersCount = it.blockedTrackersCount + 1) }
                return BlockDecision(BlockerCategory.TRACKERS, rule, reqHost)
            }
        }

        // 4. Pop-ups Blocker (domain-level ad/popup scripts)
        if (current.popupBlockerEnabled) {
            snap.popupBucket.matches(reqHost, lowerUrl, isThirdParty, isPopupContext = false)?.let { rule ->
                _state.update { it.copy(blockedPopupsCount = it.blockedPopupsCount + 1) }
                return BlockDecision(BlockerCategory.POPUPS, rule, reqHost)
            }
        }

        return null
    }

    /**
     * Checks main-frame navigations / redirects in WebView.shouldOverrideUrlLoading.
     */
    fun shouldBlockNavigation(targetUrl: String, currentPageUrl: String): BlockDecision? {
        if (targetUrl.isBlank()) return null
        val lowerUrl = targetUrl.lowercase()
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) return null

        val current = _state.value
        val reqHost = FilterListParser.extractHost(targetUrl)
        if (reqHost.isBlank()) return null
        val pageHost = FilterListParser.extractHost(currentPageUrl)
        val isThirdParty = FilterListParser.isThirdPartyRequest(reqHost, pageHost)
        val snap = snapshot

        // 1. Malware & Security main-frame protection
        if (current.malwareBlockerEnabled) {
            snap.malwareBucket.matches(reqHost, lowerUrl, isThirdParty, isPopupContext = false)?.let { rule ->
                _state.update { it.copy(blockedMalwareCount = it.blockedMalwareCount + 1) }
                return BlockDecision(BlockerCategory.MALWARE, rule, reqHost)
            }
        }

        // 2. Pop-ups filter main-frame / redirect protection
        if (current.popupBlockerEnabled && isThirdParty) {
            snap.popupBucket.matches(reqHost, lowerUrl, isThirdParty = true, isPopupContext = true)?.let { rule ->
                _state.update { it.copy(blockedPopupsCount = it.blockedPopupsCount + 1) }
                return BlockDecision(BlockerCategory.POPUPS, rule, reqHost)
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
            popupEnabled = s.popupBlockerEnabled
        )
        return active.any { !cacheFileForUrl(dir, it.url).exists() }
    }

    private fun reloadFromCache() {
        val s = _state.value
        val dir = filtersDir
        val p = prefs

        val adsBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, s.adBlockerMode)
        val trackerBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS)
        val malwareBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE)
        val popupBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS)

        val parsedCountsByUrl = mutableMapOf<String, Int>()

        if (dir != null) {
            val activeSources = BlockerFilterCatalog.activeSources(
                adBlockerEnabled = s.adBlockerEnabled,
                adBlockerMode = s.adBlockerMode,
                trackerEnabled = s.trackerBlockerEnabled,
                malwareEnabled = s.malwareBlockerEnabled,
                popupEnabled = s.popupBlockerEnabled
            )
            // Parse unique cached files for active sources
            activeSources.distinctBy { it.url to it.category }.forEach { source ->
                val file = cacheFileForUrl(dir, source.url)
                if (file.exists() && file.length() > 0L) {
                    try {
                        val parsed = FileReader(file).use { FilterListParser.parse(it) }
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
        val statusMsg = if (cachedCount > 0) {
            "Shield active • $total rules loaded"
        } else {
            "Baseline rules active ($total rules)"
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
                popupEnabled = s.popupBlockerEnabled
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
                    syncStatusMessage = "Updating ${activeSources.size} filter lists...",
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
                    val count = try {
                        FileReader(targetFile).use { FilterListParser.parse(it).totalRuleCount }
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
                    failCount == 0 -> "All $successCount filter lists synced (${state.totalRulesLoaded} rules)"
                    successCount > 0 -> "Synced $successCount lists ($failCount offline/failed)"
                    else -> "Offline — using ${state.totalRulesLoaded} cached/baseline rules"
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

    private fun cacheFileForUrl(dir: File, url: String): File {
        return File(dir, "filter_${urlKey(url)}.txt")
    }

    private fun urlKey(url: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }
}
