package com.example.webview

import android.content.Context
import android.net.Uri
import android.webkit.WebBackForwardList
import android.webkit.WebResourceResponse
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

enum class SmartCacheSlot(val label: String) {
    CURRENT("Current"),
    PREVIOUS_1("Previous 1"),
    PREVIOUS_2("Previous 2"),
    FORWARD_1("Forward 1")
}

data class SmartNavWindow(
    val currentUrl: String?,
    val previousUrls: List<String>,
    val forwardUrl: String?
) {
    val allowedKeys: Set<String> = linkedSetOf<String>().apply {
        currentUrl?.let { add(it) }
        previousUrls.forEach { add(it) }
        forwardUrl?.let { add(it) }
    }

    fun slotFor(urlKey: String): SmartCacheSlot? = when (urlKey) {
        currentUrl -> SmartCacheSlot.CURRENT
        previousUrls.getOrNull(0) -> SmartCacheSlot.PREVIOUS_1
        previousUrls.getOrNull(1) -> SmartCacheSlot.PREVIOUS_2
        forwardUrl -> SmartCacheSlot.FORWARD_1
        else -> null
    }
}

data class SmartCacheEntry(
    val urlKey: String,
    val title: String,
    val fileName: String,
    val scrollY: Int = 0,
    val noStoreHint: Boolean = false,
    val cachedAtMs: Long = System.currentTimeMillis(),
    val sizeBytes: Long = 0L,
    val slot: SmartCacheSlot = SmartCacheSlot.CURRENT
)

data class SmartCleanCategoryItem(
    val id: String,
    val title: String,
    val detail: String,
    val sizeBytes: Long = 0L,
    val isDeepCleanOnly: Boolean = false
)

data class SmartCacheStats(
    val cachedTabsCount: Int = 0,
    val cachedPagesCount: Int = 0,
    val smartCacheBytes: Long = 0L,
    val unnecessaryCacheBytes: Long = 0L,
    val deepCleanableBytes: Long = 0L,
    val cleanList: List<SmartCleanCategoryItem> = emptyList()
)

data class CacheCleanupReport(
    val deletedFiles: Int = 0,
    val freedBytes: Long = 0L,
    val retainedPages: Int = 0,
    val isDeepClean: Boolean = false
)

/**
 * Builds and cleans a per-tab rolling webpage cache window of:
 * - Current webpage (index i)
 * - Up to 2 previous webpages (i - 1, i - 2)
 * - Up to 1 forward webpage (i + 1, only when the user navigated back from it)
 *
 * Also cleans orphaned tab caches and unnecessary browser/WebView cache bloat safely:
 * - Smart Clean (default / exit): skips Service Worker CacheStorage & Shared Dictionary,
 *   cleans shader/GPU/code caches only when oversized (> 24 MB), skips fresh temp files (< 24h),
 *   and enforces a 7-day TTL + 40 MB global LRU cap across smart_cache.
 * - Deep Clean (manual): additionally clears shader/GPU/code caches unconditionally plus
 *   Service Worker CacheStorage and Shared Dictionary.
 *
 * Never touches cookies, Local Storage, IndexedDB, saved logins, bookmarks, history,
 * offline pages, or active/paused downloads.
 */
object SmartCacheManager {
    private const val SMART_CACHE_DIR = "smart_cache"
    private const val TAB_PREVIEWS_DIR = "tab_previews"
    private const val META_FILE_NAME = "meta.json"
    private const val MAX_PREVIOUS_PAGES = 2
    private const val MAX_FORWARD_PAGES = 1
    const val MAX_WINDOW_PAGES = 1 + MAX_PREVIOUS_PAGES + MAX_FORWARD_PAGES // 4
    private const val MINIMAL_PREVIOUS_PAGES = 1
    private const val MINIMAL_FORWARD_PAGES = 0
    const val MINIMAL_WINDOW_PAGES = 1 + MINIMAL_PREVIOUS_PAGES + MINIMAL_FORWARD_PAGES // 2
    private const val MAX_UNCOMPRESSED_HTML_BYTES = 2 * 1024 * 1024 // 2 MB per page safety cap
    const val MAX_TOTAL_SMART_CACHE_BYTES = 40L * 1024L * 1024L // 40 MB global LRU cap
    const val MAX_SNAPSHOT_AGE_MS = 7L * 24L * 60L * 60L * 1000L // 7-day expiry TTL
    const val SHADER_CACHE_SIZE_THRESHOLD_BYTES = 24L * 1024L * 1024L // 24 MB threshold
    const val TEMP_FILE_MIN_AGE_MS = 24L * 60L * 60L * 1000L // 24h age threshold for temp files
    const val DAILY_CLEAN_INTERVAL_MS = 24L * 60L * 60L * 1000L // Run light cleanup every 24 hours
    const val WEEKLY_CLEAN_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L // Run stale cleanup every 7 days
    const val FORTNIGHTLY_CLEAN_INTERVAL_MS = 14L * 24L * 60L * 60L * 1000L // Run deep cache cleanup every 14 days
    const val WEEKLY_STALE_CACHE_AGE_MS = 3L * 24L * 60L * 60L * 1000L // Delete cache older than 3 days only
    private const val SCHEDULE_PREFS_NAME = "browson_cache_schedule"
    private const val KEY_LAST_DAILY_CLEAN_MS = "last_daily_clean_ms"
    private const val KEY_LAST_WEEKLY_CLEAN_MS = "last_weekly_clean_ms"
    private const val KEY_LAST_14D_CLEAN_MS = "last_14d_clean_ms"
    private val IMAGE_CACHE_INDEX_FILES = setOf("journal", "journal.tmp", "journal.bkp")

    private val lock = Any()

    fun smartCacheRoot(context: Context): File =
        File(context.cacheDir, SMART_CACHE_DIR)

    private fun sanitizeTabDirName(tabId: String): String {
        val cleaned = tabId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return if (cleaned.isNotBlank()) cleaned.take(64) else "default_tab"
    }

    private fun tabCacheDir(context: Context, tabId: String): File =
        File(smartCacheRoot(context), sanitizeTabDirName(tabId))

    fun normalizeCacheUrlKey(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.substringBefore('#').orEmpty()
        if (trimmed.isBlank()) return null
        val lower = trimmed.lowercase(Locale.US)
        if (lower.startsWith("chrome-error://") ||
            lower.contains("chromewebdata") ||
            lower.startsWith("about:") ||
            lower.startsWith("file:") ||
            lower.startsWith("data:") ||
            lower.startsWith("blob:") ||
            lower.startsWith("view-source:") ||
            lower.startsWith("javascript:")
        ) {
            return null
        }
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port
        val portPart = when {
            port == -1 -> ""
            scheme == "http" && port == 80 -> ""
            scheme == "https" && port == 443 -> ""
            else -> ":$port"
        }
        val path = uri.encodedPath?.takeIf { it.isNotEmpty() } ?: "/"
        val query = uri.encodedQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
        return "$scheme://$host$portPart$path$query"
    }

    fun computeSmartWindow(
        historyUrls: List<String>,
        currentIndex: Int,
        smartCacheEnabled: Boolean = true
    ): SmartNavWindow {
        if (historyUrls.isEmpty() || currentIndex !in historyUrls.indices) {
            return SmartNavWindow(currentUrl = null, previousUrls = emptyList(), forwardUrl = null)
        }
        val maxPrev = if (smartCacheEnabled) MAX_PREVIOUS_PAGES else MINIMAL_PREVIOUS_PAGES
        val maxForward = if (smartCacheEnabled) MAX_FORWARD_PAGES else MINIMAL_FORWARD_PAGES
        val currentKey = normalizeCacheUrlKey(historyUrls[currentIndex])

        val previousList = mutableListOf<String>()
        var idx = currentIndex - 1
        while (idx >= 0 && previousList.size < maxPrev) {
            val prevKey = normalizeCacheUrlKey(historyUrls[idx])
            if (prevKey != null && prevKey != currentKey && prevKey !in previousList) {
                previousList.add(prevKey)
            }
            idx--
        }

        var forwardKey: String? = null
        if (maxForward > 0) {
            var fIdx = currentIndex + 1
            while (fIdx < historyUrls.size && forwardKey == null && fIdx <= currentIndex + maxForward + 1) {
                val cand = normalizeCacheUrlKey(historyUrls[fIdx])
                if (cand != null && cand != currentKey && cand !in previousList) {
                    forwardKey = cand
                }
                fIdx++
            }
        }

        return SmartNavWindow(
            currentUrl = currentKey,
            previousUrls = previousList,
            forwardUrl = forwardKey
        )
    }

    fun extractHistoryUrlsAndIndex(webView: WebView): Pair<List<String>, Int> {
        val list: WebBackForwardList = runCatching { webView.copyBackForwardList() }.getOrNull()
            ?: return emptyList<String>() to -1
        val urls = buildList(list.size) {
            for (i in 0 until list.size) {
                add(list.getItemAtIndex(i)?.url.orEmpty())
            }
        }
        return urls to list.currentIndex
    }

    fun peekBackForwardTargetUrlKey(webView: WebView, delta: Int): String? {
        if (delta == 0) return null
        val list = runCatching { webView.copyBackForwardList() }.getOrNull() ?: return null
        val targetIndex = list.currentIndex + delta
        if (targetIndex !in 0 until list.size) return null
        return normalizeCacheUrlKey(list.getItemAtIndex(targetIndex)?.url)
    }

    fun buildCaptureSnapshotJs(): String = """
        (function() {
            try {
                if (!document || !document.documentElement) return '';
                var href = (window.location && window.location.href) ? window.location.href : '';
                if (!/^https?:/i.test(href)) return '';
                var html = document.documentElement.outerHTML || '';
                if (!html || html.length < 32 || html.length > 2000000) return '';
                var cc = document.querySelector('meta[http-equiv="Cache-Control" i]');
                var ccVal = cc ? (cc.getAttribute('content') || '').toLowerCase() : '';
                var pragma = document.querySelector('meta[http-equiv="Pragma" i]');
                var pragmaVal = pragma ? (pragma.getAttribute('content') || '').toLowerCase() : '';
                var noStoreHint = ccVal.indexOf('no-store') !== -1 || pragmaVal.indexOf('no-cache') !== -1;
                var scrollY = Math.max(0, Math.round(window.scrollY || window.pageYOffset || document.documentElement.scrollTop || 0));
                return JSON.stringify({
                    url: href,
                    title: document.title || '',
                    scrollY: scrollY,
                    noStoreHint: noStoreHint,
                    html: html
                });
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    fun buildRestoreScrollJs(scrollY: Int): String {
        val clamped = scrollY.coerceAtLeast(0)
        return """
            (function() {
                try {
                    if ($clamped > 0 && (window.scrollY || 0) < 4) {
                        try {
                            window.scrollTo({ top: $clamped, left: 0, behavior: 'instant' });
                        } catch (err) {
                            window.scrollTo(0, $clamped);
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    fun saveSnapshotFromJsResult(
        context: Context,
        tabId: String,
        jsResult: String?,
        historyUrls: List<String>,
        currentIndex: Int,
        isIncognito: Boolean,
        smartCacheEnabled: Boolean
    ): SmartCacheEntry? {
        if (isIncognito || tabId.isBlank()) return null
        val decoded = SystemWebViewEngine.decodeJsStringResult(jsResult)
        if (decoded.isBlank() || !decoded.startsWith("{")) return null
        val parsed = runCatching { JSONObject(decoded) }.getOrNull() ?: return null
        val rawUrl = parsed.optString("url")
        val title = parsed.optString("title")
        val scrollY = parsed.optInt("scrollY", 0).coerceAtLeast(0)
        val noStoreHint = parsed.optBoolean("noStoreHint", false)
        val html = parsed.optString("html")
        if (rawUrl.isBlank() || html.isBlank()) return null

        val window = if (historyUrls.isNotEmpty() && currentIndex in historyUrls.indices) {
            computeSmartWindow(historyUrls, currentIndex, smartCacheEnabled = smartCacheEnabled)
        } else {
            val key = normalizeCacheUrlKey(rawUrl) ?: return null
            SmartNavWindow(currentUrl = key, previousUrls = emptyList(), forwardUrl = null)
        }

        val saved = savePageSnapshot(
            context = context,
            tabId = tabId,
            rawUrl = rawUrl,
            title = title,
            html = html,
            scrollY = scrollY,
            noStoreHint = noStoreHint,
            window = window
        )
        pruneTabWindow(context, tabId, window)
        return saved
    }

    fun savePageSnapshot(
        context: Context,
        tabId: String,
        rawUrl: String,
        title: String,
        html: String,
        scrollY: Int = 0,
        noStoreHint: Boolean = false,
        window: SmartNavWindow? = null
    ): SmartCacheEntry? {
        if (tabId.isBlank()) return null
        val urlKey = normalizeCacheUrlKey(rawUrl) ?: return null
        if (window != null && urlKey !in window.allowedKeys) {
            return null
        }
        if (noStoreHint) {
            // Do not cache sensitive no-store / no-cache pages on disk; remove any stale copy for this URL.
            removeSnapshotForUrl(context, tabId, urlKey)
            return null
        }
        val htmlBytes = html.toByteArray(Charsets.UTF_8)
        if (htmlBytes.isEmpty() || htmlBytes.size > MAX_UNCOMPRESSED_HTML_BYTES) {
            return null
        }

        val hash = sha256Hex(urlKey)
        val fileName = "$hash.html.gz"
        val docWithDoctype = if (html.trimStart().startsWith("<!DOCTYPE", ignoreCase = true)) {
            htmlBytes
        } else {
            ("<!DOCTYPE html>\n$html").toByteArray(Charsets.UTF_8)
        }

        val compressedBytes = runCatching {
            val baos = ByteArrayOutputStream()
            GZIPOutputStream(baos).use { gz -> gz.write(docWithDoctype) }
            baos.toByteArray()
        }.getOrNull() ?: return null

        synchronized(lock) {
            val dir = tabCacheDir(context, tabId).apply { mkdirs() }
            val outFile = File(dir, fileName)
            runCatching {
                FileOutputStream(outFile).use { fos ->
                    fos.write(compressedBytes)
                }
            }.onFailure {
                return null
            }

            val entries = readMetaLocked(dir).toMutableList()
            val slot = window?.slotFor(urlKey) ?: SmartCacheSlot.CURRENT
            val entry = SmartCacheEntry(
                urlKey = urlKey,
                title = title.ifBlank { urlKey }.take(160),
                fileName = fileName,
                scrollY = scrollY.coerceAtLeast(0),
                noStoreHint = noStoreHint,
                cachedAtMs = System.currentTimeMillis(),
                sizeBytes = outFile.length(),
                slot = slot
            )
            entries.removeAll { it.urlKey == urlKey }
            entries.add(0, entry)
            writeMetaLocked(dir, entries)
            return entry
        }
    }

    private fun removeSnapshotForUrl(context: Context, tabId: String, urlKey: String) {
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return
            val existing = readMetaLocked(dir)
            val removed = existing.filter { it.urlKey == urlKey }
            val remaining = existing.filterNot { it.urlKey == urlKey }
            removed.forEach { entry ->
                deleteRecursively(File(dir, entry.fileName))
            }
            val hashFile = File(dir, "${sha256Hex(urlKey)}.html.gz")
            if (hashFile.exists()) {
                deleteRecursively(hashFile)
            }
            if (remaining.isEmpty()) {
                deleteRecursively(dir)
            } else if (removed.size != 0) {
                writeMetaLocked(dir, remaining)
            }
        }
    }

    fun pruneTabWindow(context: Context, tabId: String, window: SmartNavWindow): Int {
        if (tabId.isBlank()) return 0
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return 0
            val existing = readMetaLocked(dir)
            val kept = mutableListOf<SmartCacheEntry>()
            val keptFileNames = hashSetOf<String>()

            window.allowedKeys.forEach { allowedKey ->
                val match = existing.firstOrNull { it.urlKey == allowedKey }
                if (match != null) {
                    val file = File(dir, match.fileName)
                    if (file.isFile && file.length() > 0L) {
                        val updatedSlot = window.slotFor(allowedKey) ?: match.slot
                        kept.add(match.copy(slot = updatedSlot, sizeBytes = file.length()))
                        keptFileNames.add(match.fileName)
                    }
                }
            }

            var deleted = 0
            dir.listFiles()?.forEach { f ->
                if (f.name == META_FILE_NAME) return@forEach
                if (f.name !in keptFileNames) {
                    val bytes = if (f.isFile) f.length() else 0L
                    if (deleteRecursively(f) && bytes >= 0L) {
                        deleted++
                    }
                }
            }

            if (kept.isEmpty()) {
                deleteRecursively(dir)
            } else {
                writeMetaLocked(dir, kept.take(MAX_WINDOW_PAGES))
            }
            return deleted
        }
    }

    fun getTabEntries(context: Context, tabId: String): List<SmartCacheEntry> {
        if (tabId.isBlank()) return emptyList()
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return emptyList()
            return readMetaLocked(dir).filter { File(dir, it.fileName).isFile }
        }
    }

    fun getEntryForUrl(context: Context, tabId: String, rawUrl: String?): SmartCacheEntry? {
        if (tabId.isBlank()) return null
        val urlKey = normalizeCacheUrlKey(rawUrl) ?: return null
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return null
            val entry = readMetaLocked(dir).firstOrNull { it.urlKey == urlKey } ?: return null
            val file = File(dir, entry.fileName)
            return if (file.isFile && file.length() > 0L) entry else null
        }
    }

    fun readSnapshotHtml(context: Context, tabId: String, rawUrl: String?): String? {
        if (tabId.isBlank()) return null
        val urlKey = normalizeCacheUrlKey(rawUrl) ?: return null
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return null
            val entry = readMetaLocked(dir).firstOrNull { it.urlKey == urlKey } ?: return null
            val file = File(dir, entry.fileName)
            if (!file.isFile) return null
            return runCatching {
                GZIPInputStream(FileInputStream(file)).use { gz ->
                    gz.readBytes().toString(Charsets.UTF_8)
                }
            }.getOrNull()
        }
    }

    fun updateScrollPosition(context: Context, tabId: String, rawUrl: String?, scrollY: Int) {
        if (tabId.isBlank()) return
        val urlKey = normalizeCacheUrlKey(rawUrl) ?: return
        val cleanScroll = scrollY.coerceAtLeast(0)
        synchronized(lock) {
            val dir = tabCacheDir(context, tabId)
            if (!dir.isDirectory) return
            val existing = readMetaLocked(dir)
            var changed = false
            val updated = existing.map { entry ->
                if (entry.urlKey == urlKey && entry.scrollY != cleanScroll) {
                    changed = true
                    entry.copy(scrollY = cleanScroll)
                } else {
                    entry
                }
            }
            if (changed) {
                writeMetaLocked(dir, updated)
            }
        }
    }

    fun openCachedWebResourceResponse(
        context: Context,
        tabId: String,
        rawUrl: String?
    ): WebResourceResponse? {
        val html = readSnapshotHtml(context, tabId, rawUrl) ?: return null
        val bytes = html.toByteArray(Charsets.UTF_8)
        val headers = mapOf(
            "Cache-Control" to "private, max-age=300",
            "X-Browson-Smart-Cache" to "HIT"
        )
        return WebResourceResponse(
            "text/html",
            "UTF-8",
            200,
            "OK",
            headers,
            ByteArrayInputStream(bytes)
        )
    }

    fun removeTabCache(context: Context, tabId: String) {
        if (tabId.isBlank()) return
        synchronized(lock) {
            deleteRecursively(tabCacheDir(context, tabId))
        }
    }

    fun clearAllSmartCache(context: Context) {
        synchronized(lock) {
            deleteRecursively(smartCacheRoot(context))
        }
    }

    /**
     * When Smart Page Cache is turned off, keep only Current + 1 Previous page per tab
     * and remove any Previous 2 / Forward 1 / orphaned entries.
     */
    fun trimAllTabsToMinimalPreviousCache(context: Context): Int {
        synchronized(lock) {
            val root = smartCacheRoot(context)
            if (!root.isDirectory) return 0
            var deleted = 0
            root.listFiles()?.forEach { tabDir ->
                if (!tabDir.isDirectory) {
                    if (tabDir.delete()) deleted++
                    return@forEach
                }
                val entries = readMetaLocked(tabDir)
                val kept = entries
                    .filter { it.slot == SmartCacheSlot.CURRENT || it.slot == SmartCacheSlot.PREVIOUS_1 }
                    .filter { File(tabDir, it.fileName).let { f -> f.isFile && f.length() > 0L } }
                    .sortedBy { if (it.slot == SmartCacheSlot.CURRENT) 0 else 1 }
                    .take(MINIMAL_WINDOW_PAGES)
                val keptFileNames = kept.map { it.fileName }.toSet()
                tabDir.listFiles()?.forEach { f ->
                    if (f.name == META_FILE_NAME) return@forEach
                    if (f.name !in keptFileNames) {
                        if (deleteRecursively(f)) deleted++
                    }
                }
                if (kept.isEmpty()) {
                    deleteRecursively(tabDir)
                } else {
                    writeMetaLocked(tabDir, kept)
                }
            }
            return deleted
        }
    }

    fun inspectStats(
        context: Context,
        activeNormalTabIds: Set<String>,
        nowMs: Long = System.currentTimeMillis(),
        maxSnapshotAgeMs: Long = MAX_SNAPSHOT_AGE_MS,
        shaderThresholdBytes: Long = SHADER_CACHE_SIZE_THRESHOLD_BYTES
    ): SmartCacheStats {
        synchronized(lock) {
            val root = smartCacheRoot(context)
            val allowedDirNames = activeNormalTabIds.map(::sanitizeTabDirName).toSet()
            var tabsCount = 0
            var pagesCount = 0
            var smartBytes = 0L
            var unnecessaryBytes = 0L

            if (root.isDirectory) {
                root.listFiles()?.forEach { tabDir ->
                    if (!tabDir.isDirectory) {
                        unnecessaryBytes += tabDir.length()
                        return@forEach
                    }
                    if (tabDir.name !in allowedDirNames) {
                        unnecessaryBytes += directorySizeBytes(tabDir)
                    } else {
                        val entries = readMetaLocked(tabDir)
                        val validEntries = entries.filter { entry ->
                            val f = File(tabDir, entry.fileName)
                            f.isFile && f.length() > 0L && !isExpired(entry, nowMs, maxSnapshotAgeMs)
                        }
                        if (validEntries.isNotEmpty()) {
                            tabsCount++
                            pagesCount += validEntries.size.coerceAtMost(MAX_WINDOW_PAGES)
                        }
                        val validNames = validEntries.map { it.fileName }.toSet() + META_FILE_NAME
                        tabDir.listFiles()?.forEach { f ->
                            val size = directorySizeBytes(f)
                            if (f.name in validNames && validEntries.isNotEmpty()) {
                                smartBytes += size
                            } else {
                                unnecessaryBytes += size
                            }
                        }
                    }
                }
            }

            val buckets = collectCacheTargetBuckets(context, activeNormalTabIds, nowMs)
            val gentleBytes = measureTargetBytes(buckets.gentleTargets)
            val shaderBytes = measureTargetBytes(buckets.shaderAndCodeTargets)
            val deepOnlyBytes = measureTargetBytes(buckets.deepOnlyTargets)
            val shaderIsOversized = shaderBytes > shaderThresholdBytes

            val smartCacheOrphanBytes = unnecessaryBytes
            unnecessaryBytes += gentleBytes + if (shaderIsOversized) shaderBytes else 0L
            val deepExtraBytes = deepOnlyBytes + if (shaderIsOversized) 0L else shaderBytes

            val cleanList = listOf(
                SmartCleanCategoryItem(
                    id = "orphan_smart_cache",
                    title = "Closed-tab & expired page snapshots",
                    detail = "Smart cache for closed tabs, >7-day old or over-cap pages",
                    sizeBytes = smartCacheOrphanBytes
                ),
                SmartCleanCategoryItem(
                    id = "orphan_previews",
                    title = "Closed-tab preview thumbnails",
                    detail = "Saved tab images for tabs that are no longer open",
                    sizeBytes = measureTargetBytes(buckets.orphanPreviewTargets)
                ),
                SmartCleanCategoryItem(
                    id = "share_screenshots",
                    title = "Temp share screenshots",
                    detail = "One-time PNG files created for sharing (keeps gallery saves)",
                    sizeBytes = measureTargetBytes(buckets.screenshotTargets)
                ),
                SmartCleanCategoryItem(
                    id = "blob_temp",
                    title = "Temp blob data & old blob files",
                    detail = "Session-only WebView blob storage and blob downloads older than 24h",
                    sizeBytes = measureTargetBytes(buckets.blobTempTargets)
                ),
                SmartCleanCategoryItem(
                    id = "crash_metrics",
                    title = "Crash logs, metrics & Chromium temp",
                    detail = "Crashpad dumps, BrowserMetrics files, and empty variations seeds",
                    sizeBytes = measureTargetBytes(buckets.crashAndMetricsTargets)
                ),
                SmartCleanCategoryItem(
                    id = "http_temp",
                    title = "WebView HTTP temp cache",
                    detail = "Incomplete or temporary HTTP cache staging files",
                    sizeBytes = measureTargetBytes(buckets.httpTempTargets)
                ),
                SmartCleanCategoryItem(
                    id = "old_root_temp",
                    title = "Old temp cache files (24h+)",
                    detail = "Loose temporary files older than 24 hours (keeps fresh files)",
                    sizeBytes = measureTargetBytes(buckets.oldRootTempTargets)
                ),
                SmartCleanCategoryItem(
                    id = "shader_code_cache",
                    title = "GPU, Shader & Code cache",
                    detail = if (shaderIsOversized) {
                        "Exceeds 24 MB — included in Smart Clean & exit cleanup"
                    } else {
                        "Auto-cleaned on exit when over 24 MB (always in Deep Clean)"
                    },
                    sizeBytes = shaderBytes,
                    isDeepCleanOnly = !shaderIsOversized
                ),
                SmartCleanCategoryItem(
                    id = "sw_shared_dict",
                    title = "Service Worker cache & Shared Dictionary",
                    detail = "Manual Deep Clean only to keep offline web apps fast",
                    sizeBytes = deepOnlyBytes,
                    isDeepCleanOnly = true
                )
            )

            return SmartCacheStats(
                cachedTabsCount = tabsCount,
                cachedPagesCount = pagesCount,
                smartCacheBytes = smartBytes,
                unnecessaryCacheBytes = unnecessaryBytes,
                deepCleanableBytes = deepExtraBytes,
                cleanList = cleanList
            )
        }
    }

    fun cleanUnnecessaryCacheOnExit(
        context: Context,
        activeNormalTabIds: Set<String>,
        retainActiveSmartCache: Boolean,
        clearUnnecessarySystemCache: Boolean = true,
        maxPagesPerTab: Int = MAX_WINDOW_PAGES,
        deepClean: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
        maxTotalSmartCacheBytes: Long = MAX_TOTAL_SMART_CACHE_BYTES,
        maxSnapshotAgeMs: Long = MAX_SNAPSHOT_AGE_MS,
        shaderThresholdBytes: Long = SHADER_CACHE_SIZE_THRESHOLD_BYTES
    ): CacheCleanupReport {
        val effectivePageCap = maxPagesPerTab.coerceIn(1, MAX_WINDOW_PAGES)
        synchronized(lock) {
            var deletedFiles = 0
            var freedBytes = 0L
            var retainedPages = 0

            val root = smartCacheRoot(context)
            if (root.isDirectory) {
                if (!retainActiveSmartCache) {
                    val (files, bytes) = countFilesAndBytes(root)
                    if (deleteRecursively(root)) {
                        deletedFiles += files
                        freedBytes += bytes
                    }
                } else {
                    val allowedDirNames = activeNormalTabIds.map(::sanitizeTabDirName).toSet()
                    val retainedByTab = linkedMapOf<File, MutableList<SmartCacheEntry>>()

                    root.listFiles()?.forEach { child ->
                        if (!child.isDirectory) {
                            val bytes = child.length()
                            if (child.delete()) {
                                deletedFiles++
                                freedBytes += bytes
                            }
                            return@forEach
                        }
                        if (child.name !in allowedDirNames) {
                            val (files, bytes) = countFilesAndBytes(child)
                            if (deleteRecursively(child)) {
                                deletedFiles += files
                                freedBytes += bytes
                            }
                        } else {
                            // Drop expired (> 7d) and invalid entries, then cap per tab
                            val entries = readMetaLocked(child)
                                .filter { entry ->
                                    val f = File(child, entry.fileName)
                                    f.isFile && f.length() > 0L && !isExpired(entry, nowMs, maxSnapshotAgeMs)
                                }
                                .sortedBy { slotPriority(it.slot) }
                                .take(effectivePageCap)
                                .toMutableList()
                            val validNames = entries.map { it.fileName }.toSet() + META_FILE_NAME
                            child.listFiles()?.forEach { f ->
                                if (f.name !in validNames) {
                                    val (files, bytes) = countFilesAndBytes(f)
                                    if (deleteRecursively(f)) {
                                        deletedFiles += files
                                        freedBytes += bytes
                                    }
                                }
                            }
                            if (entries.isEmpty()) {
                                val (files, bytes) = countFilesAndBytes(child)
                                if (deleteRecursively(child)) {
                                    deletedFiles += files
                                    freedBytes += bytes
                                }
                            } else {
                                retainedByTab[child] = entries
                            }
                        }
                    }

                    // Enforce global smart_cache size cap (40 MB LRU): evict non-CURRENT oldest first, then CURRENT oldest
                    var totalSmartBytes = retainedByTab.entries.sumOf { (dir, list) ->
                        list.sumOf { File(dir, it.fileName).length() }
                    }
                    if (totalSmartBytes > maxTotalSmartCacheBytes) {
                        val candidates = mutableListOf<Pair<File, SmartCacheEntry>>()
                        retainedByTab.forEach { (dir, list) ->
                            list.forEach { entry -> candidates.add(dir to entry) }
                        }
                        val evictionOrder = candidates.sortedWith(
                            compareBy<Pair<File, SmartCacheEntry>>(
                                { if (it.second.slot == SmartCacheSlot.CURRENT) 1 else 0 },
                                { it.second.cachedAtMs }
                            )
                        )
                        for ((dir, entry) in evictionOrder) {
                            if (totalSmartBytes <= maxTotalSmartCacheBytes) break
                            val file = File(dir, entry.fileName)
                            val size = if (file.isFile) file.length() else 0L
                            if (deleteRecursively(file)) {
                                deletedFiles++
                                freedBytes += size
                                totalSmartBytes = (totalSmartBytes - size).coerceAtLeast(0L)
                            }
                            retainedByTab[dir]?.removeAll { it.fileName == entry.fileName }
                        }
                    }

                    retainedByTab.forEach { (dir, entries) ->
                        if (entries.isEmpty()) {
                            val (files, bytes) = countFilesAndBytes(dir)
                            if (deleteRecursively(dir)) {
                                deletedFiles += files
                                freedBytes += bytes
                            }
                        } else {
                            retainedPages += entries.size
                            writeMetaLocked(dir, entries)
                        }
                    }
                }
            }

            if (clearUnnecessarySystemCache || deepClean) {
                val buckets = collectCacheTargetBuckets(context, activeNormalTabIds, nowMs)
                val shaderBytes = measureTargetBytes(buckets.shaderAndCodeTargets)
                val shouldCleanShaders = deepClean || shaderBytes > shaderThresholdBytes
                val targetsToClean = buildList {
                    addAll(buckets.gentleTargets)
                    if (shouldCleanShaders) addAll(buckets.shaderAndCodeTargets)
                    if (deepClean) addAll(buckets.deepOnlyTargets)
                }.distinctBy { it.absolutePath }

                targetsToClean.forEach { target ->
                    if (target.exists()) {
                        val (files, bytes) = countFilesAndBytes(target)
                        if (deleteRecursively(target)) {
                            deletedFiles += files
                            freedBytes += bytes
                        }
                    }
                }
            }

            return CacheCleanupReport(
                deletedFiles = deletedFiles,
                freedBytes = freedBytes,
                retainedPages = retainedPages,
                isDeepClean = deepClean
            )
        }
    }

    data class ScheduledCleanupDecision(
        val dailyDue: Boolean,
        val weeklyDue: Boolean,
        val initializeWeeklyTimestamp: Boolean
    )

    fun evaluateScheduledCleanup(
        lastDailyMs: Long,
        lastWeeklyMs: Long,
        nowMs: Long
    ): ScheduledCleanupDecision {
        val dailyDue = lastDailyMs <= 0L || (nowMs - lastDailyMs) >= DAILY_CLEAN_INTERVAL_MS
        val initializeWeekly = lastWeeklyMs <= 0L
        val weeklyDue = !initializeWeekly && (nowMs - lastWeeklyMs) >= WEEKLY_CLEAN_INTERVAL_MS
        return ScheduledCleanupDecision(
            dailyDue = dailyDue,
            weeklyDue = weeklyDue,
            initializeWeeklyTimestamp = initializeWeekly
        )
    }

    fun cleanStaleCacheFilesOlderThan(
        context: Context,
        maxAgeMs: Long = WEEKLY_STALE_CACHE_AGE_MS,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<Int, Long> {
        var deletedFiles = 0
        var freedBytes = 0L
        val cacheDir = context.cacheDir ?: return 0 to 0L
        val targetDirs = listOf(
            // Browser UI icon cache lives in filesDir/ui_icon_cache and is managed only by the browser itself.
            File(cacheDir, "blob_downloads") to emptySet<String>()
        )
        synchronized(lock) {
            targetDirs.forEach { (dir, protectedNames) ->
                if (!dir.isDirectory) return@forEach
                dir.listFiles()?.forEach { child ->
                    if (child.name in protectedNames) return@forEach
                    if (!child.isFile) return@forEach
                    val ageMs = (nowMs - child.lastModified()).coerceAtLeast(0L)
                    if (ageMs > maxAgeMs) {
                        val size = child.length()
                        if (child.delete()) {
                            deletedFiles++
                            freedBytes += size
                        }
                    }
                }
            }
            if (cacheDir.isDirectory) {
                cacheDir.listFiles()?.forEach { child ->
                    if (!child.isFile) return@forEach
                    val ageMs = (nowMs - child.lastModified()).coerceAtLeast(0L)
                    if (ageMs > maxAgeMs) {
                        val size = child.length()
                        if (child.delete()) {
                            deletedFiles++
                            freedBytes += size
                        }
                    }
                }
            }
        }
        return deletedFiles to freedBytes
    }

    fun runScheduledCleanupIfDue(
        context: Context,
        activeNormalTabIds: Set<String>,
        retainActiveSmartCache: Boolean,
        smartCacheEnabled: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): CacheCleanupReport? {
        val prefs = context.getSharedPreferences(SCHEDULE_PREFS_NAME, Context.MODE_PRIVATE)
        val lastDailyMs = prefs.getLong(KEY_LAST_DAILY_CLEAN_MS, 0L)
        val lastWeeklyMs = prefs.getLong(KEY_LAST_WEEKLY_CLEAN_MS, 0L)
        val decision = evaluateScheduledCleanup(lastDailyMs, lastWeeklyMs, nowMs)
        if (!decision.dailyDue && !decision.weeklyDue && !decision.initializeWeeklyTimestamp) {
            return null
        }

        val maxPagesPerTab = if (smartCacheEnabled) MAX_WINDOW_PAGES else MINIMAL_WINDOW_PAGES
        val report = when {
            decision.weeklyDue -> {
                val baseReport = cleanUnnecessaryCacheOnExit(
                    context = context,
                    activeNormalTabIds = activeNormalTabIds,
                    retainActiveSmartCache = retainActiveSmartCache,
                    clearUnnecessarySystemCache = true,
                    maxPagesPerTab = maxPagesPerTab,
                    deepClean = false,
                    nowMs = nowMs,
                    maxSnapshotAgeMs = WEEKLY_STALE_CACHE_AGE_MS
                )
                val (staleFiles, staleBytes) = cleanStaleCacheFilesOlderThan(
                    context = context,
                    maxAgeMs = WEEKLY_STALE_CACHE_AGE_MS,
                    nowMs = nowMs
                )
                prefs.edit()
                    .putLong(KEY_LAST_DAILY_CLEAN_MS, nowMs)
                    .putLong(KEY_LAST_WEEKLY_CLEAN_MS, nowMs)
                    .apply()
                baseReport.copy(
                    deletedFiles = baseReport.deletedFiles + staleFiles,
                    freedBytes = baseReport.freedBytes + staleBytes
                )
            }
            decision.dailyDue -> {
                val dailyReport = cleanUnnecessaryCacheOnExit(
                    context = context,
                    activeNormalTabIds = activeNormalTabIds,
                    retainActiveSmartCache = retainActiveSmartCache,
                    clearUnnecessarySystemCache = true,
                    maxPagesPerTab = maxPagesPerTab,
                    deepClean = false,
                    nowMs = nowMs,
                    maxSnapshotAgeMs = MAX_SNAPSHOT_AGE_MS
                )
                prefs.edit()
                    .putLong(KEY_LAST_DAILY_CLEAN_MS, nowMs)
                    .apply {
                        if (decision.initializeWeeklyTimestamp) {
                            putLong(KEY_LAST_WEEKLY_CLEAN_MS, nowMs)
                        }
                    }
                    .apply()
                dailyReport
            }
            else -> {
                prefs.edit().putLong(KEY_LAST_WEEKLY_CLEAN_MS, nowMs).apply()
                null
            }
        }
        return report
    }

    data class TieredCleanupDecision(
        val clean24hDue: Boolean,
        val clean7dDue: Boolean,
        val clean14dDue: Boolean,
        val init24h: Boolean,
        val init7d: Boolean,
        val init14d: Boolean
    )

    fun evaluateTieredScheduledCleanup(
        enable24h: Boolean,
        enable7d: Boolean,
        enable14d: Boolean,
        last24hMs: Long,
        last7dMs: Long,
        last14dMs: Long,
        nowMs: Long
    ): TieredCleanupDecision {
        val init24h = enable24h && (last24hMs <= 0L || nowMs < last24hMs)
        val init7d = enable7d && (last7dMs <= 0L || nowMs < last7dMs)
        val init14d = enable14d && (last14dMs <= 0L || nowMs < last14dMs)
        return TieredCleanupDecision(
            clean24hDue = enable24h && !init24h && (nowMs - last24hMs) >= DAILY_CLEAN_INTERVAL_MS,
            clean7dDue = enable7d && !init7d && (nowMs - last7dMs) >= WEEKLY_CLEAN_INTERVAL_MS,
            clean14dDue = enable14d && !init14d && (nowMs - last14dMs) >= FORTNIGHTLY_CLEAN_INTERVAL_MS,
            init24h = init24h,
            init7d = init7d,
            init14d = init14d
        )
    }

    fun runForegroundTieredCleanupIfDue(
        context: Context,
        activeNormalTabIds: Set<String>,
        retainActiveSmartCache: Boolean,
        smartCacheEnabled: Boolean,
        enable24h: Boolean,
        enable7d: Boolean,
        enable14d: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        onPruneUnsavedSites: (() -> Int)? = null
    ): CacheCleanupReport? {
        if (!enable24h && !enable7d && !enable14d) return null
        val prefs = context.getSharedPreferences(SCHEDULE_PREFS_NAME, Context.MODE_PRIVATE)
        val decision = evaluateTieredScheduledCleanup(
            enable24h = enable24h,
            enable7d = enable7d,
            enable14d = enable14d,
            last24hMs = prefs.getLong(KEY_LAST_DAILY_CLEAN_MS, 0L),
            last7dMs = prefs.getLong(KEY_LAST_WEEKLY_CLEAN_MS, 0L),
            last14dMs = prefs.getLong(KEY_LAST_14D_CLEAN_MS, 0L),
            nowMs = nowMs
        )

        val anyInit = decision.init24h || decision.init7d || decision.init14d
        val anyDue = decision.clean24hDue || decision.clean7dDue || decision.clean14dDue
        if (!anyInit && !anyDue) return null

        var deletedFiles = 0
        var freedBytes = 0L
        var retainedPages = 0

        if (anyDue) {
            val buckets = collectCacheTargetBuckets(context, activeNormalTabIds, nowMs)
            val targets = mutableListOf<File>()

            if (decision.clean24hDue) {
                targets.addAll(buckets.screenshotTargets)
                targets.addAll(buckets.blobTempTargets)
                targets.addAll(buckets.crashAndMetricsTargets)
                targets.addAll(buckets.oldRootTempTargets)
                targets.addAll(buckets.orphanPreviewTargets)
            }

            if (decision.clean7dDue) {
                val maxPagesPerTab = if (smartCacheEnabled) MAX_WINDOW_PAGES else MINIMAL_WINDOW_PAGES
                val smartReport = cleanUnnecessaryCacheOnExit(
                    context = context,
                    activeNormalTabIds = activeNormalTabIds,
                    retainActiveSmartCache = retainActiveSmartCache,
                    clearUnnecessarySystemCache = false,
                    maxPagesPerTab = maxPagesPerTab,
                    deepClean = false,
                    nowMs = nowMs,
                    maxSnapshotAgeMs = WEEKLY_CLEAN_INTERVAL_MS
                )
                deletedFiles += smartReport.deletedFiles
                freedBytes += smartReport.freedBytes
                retainedPages = smartReport.retainedPages
                targets.addAll(buckets.httpTempTargets)
                val (staleFiles, staleBytes) = cleanStaleCacheFilesOlderThan(
                    context = context,
                    maxAgeMs = WEEKLY_CLEAN_INTERVAL_MS,
                    nowMs = nowMs
                )
                deletedFiles += staleFiles
                freedBytes += staleBytes
            }

            if (decision.clean14dDue) {
                targets.addAll(buckets.shaderAndCodeTargets)
                targets.addAll(buckets.deepOnlyTargets)
            }

            synchronized(lock) {
                targets.distinctBy { it.absolutePath }.forEach { target ->
                    if (target.exists()) {
                        val (files, bytes) = countFilesAndBytes(target)
                        if (deleteRecursively(target)) {
                            deletedFiles += files
                            freedBytes += bytes
                        }
                    }
                }
            }

            if (decision.clean7dDue) {
                onPruneUnsavedSites?.invoke()
            }
        }

        prefs.edit().apply {
            if (decision.init24h || decision.clean24hDue) putLong(KEY_LAST_DAILY_CLEAN_MS, nowMs)
            if (decision.init7d || decision.clean7dDue) putLong(KEY_LAST_WEEKLY_CLEAN_MS, nowMs)
            if (decision.init14d || decision.clean14dDue) putLong(KEY_LAST_14D_CLEAN_MS, nowMs)
        }.apply()

        return if (anyDue) {
            CacheCleanupReport(
                deletedFiles = deletedFiles,
                freedBytes = freedBytes,
                retainedPages = retainedPages,
                isDeepClean = decision.clean14dDue
            )
        } else {
            null
        }
    }

    private fun slotPriority(slot: SmartCacheSlot): Int = when (slot) {
        SmartCacheSlot.CURRENT -> 0
        SmartCacheSlot.PREVIOUS_1 -> 1
        SmartCacheSlot.PREVIOUS_2 -> 2
        SmartCacheSlot.FORWARD_1 -> 3
    }

    private fun isExpired(entry: SmartCacheEntry, nowMs: Long, maxSnapshotAgeMs: Long): Boolean {
        if (entry.cachedAtMs <= 0L || maxSnapshotAgeMs <= 0L) return false
        return (nowMs - entry.cachedAtMs) > maxSnapshotAgeMs
    }

    private data class CacheTargetBuckets(
        val gentleTargets: List<File>,
        val shaderAndCodeTargets: List<File>,
        val deepOnlyTargets: List<File>,
        val orphanPreviewTargets: List<File>,
        val screenshotTargets: List<File>,
        val blobTempTargets: List<File>,
        val crashAndMetricsTargets: List<File>,
        val httpTempTargets: List<File>,
        val oldRootTempTargets: List<File>
    )

    private fun measureTargetBytes(targets: List<File>): Long {
        var total = 0L
        targets.forEach { target ->
            if (target.exists()) {
                total += directorySizeBytes(target)
            }
        }
        return total
    }

    private fun collectCacheTargetBuckets(
        context: Context,
        activeNormalTabIds: Set<String>,
        nowMs: Long
    ): CacheTargetBuckets {
        val gentleTargets = mutableListOf<File>()
        val shaderAndCodeTargets = mutableListOf<File>()
        val deepOnlyTargets = mutableListOf<File>()
        val orphanPreviewTargets = mutableListOf<File>()
        val screenshotTargets = mutableListOf<File>()
        val blobTempTargets = mutableListOf<File>()
        val crashAndMetricsTargets = mutableListOf<File>()
        val httpTempTargets = mutableListOf<File>()
        val oldRootTempTargets = mutableListOf<File>()
        val allowedTabPreviewNames = activeNormalTabIds.map(::sanitizeTabDirName).toSet()

        val cacheDir = context.cacheDir
        if (cacheDir != null && cacheDir.isDirectory) {
            cacheDir.listFiles()?.forEach { child ->
                when (child.name) {
                    SMART_CACHE_DIR -> Unit // managed strictly by smart cache window logic
                    "screenshots" -> {
                        screenshotTargets.add(child) // share temp PNGs; saved gallery screenshots live in Pictures/Browson
                        gentleTargets.add(child)
                    }
                    "blob_downloads" -> {
                        if (child.isDirectory) {
                            child.listFiles()?.forEach { blobFile ->
                                if (blobFile.isFile) {
                                    val ageMs = (nowMs - blobFile.lastModified()).coerceAtLeast(0L)
                                    if (ageMs >= TEMP_FILE_MIN_AGE_MS) {
                                        blobTempTargets.add(blobFile)
                                        gentleTargets.add(blobFile)
                                    }
                                }
                            }
                        }
                    }
                    TAB_PREVIEWS_DIR -> {
                        if (child.isDirectory) {
                            child.listFiles()?.forEach { preview ->
                                val baseName = preview.nameWithoutExtension
                                val sanitized = sanitizeTabDirName(baseName)
                                if (sanitized !in allowedTabPreviewNames && baseName !in activeNormalTabIds) {
                                    orphanPreviewTargets.add(preview)
                                    gentleTargets.add(preview)
                                }
                            }
                        }
                    }
                    else -> {
                        when {
                            child.name.contains("GPUCache", ignoreCase = true) ||
                                child.name.contains("ShaderCache", ignoreCase = true) ||
                                child.name.contains("Code Cache", ignoreCase = true) -> {
                                shaderAndCodeTargets.add(child)
                            }
                            child.name.contains("Crash", ignoreCase = true) ||
                                child.name.startsWith("BrowserMetrics", ignoreCase = true) ||
                                child.name.startsWith("org.chromium.", ignoreCase = true) -> {
                                crashAndMetricsTargets.add(child)
                                gentleTargets.add(child)
                            }
                            child.isFile -> {
                                val ageMs = (nowMs - child.lastModified()).coerceAtLeast(0L)
                                if (ageMs >= TEMP_FILE_MIN_AGE_MS) {
                                    oldRootTempTargets.add(child)
                                    gentleTargets.add(child)
                                }
                            }
                        }
                    }
                }
            }
            val webViewSub = File(cacheDir, "WebView")
            if (webViewSub.isDirectory) {
                listOf("Default/GPUCache", "Default/Code Cache", "Default/DawnGraphiteCache", "Default/DawnWebGPUCache")
                    .forEach { rel ->
                        val f = File(webViewSub, rel)
                        if (f.exists()) shaderAndCodeTargets.add(f)
                    }
                val httpTemp = File(webViewSub, "Default/Cache/Cache_Data/temp")
                if (httpTemp.exists()) {
                    httpTempTargets.add(httpTemp)
                    gentleTargets.add(httpTemp)
                }
            }
        }

        runCatching { context.codeCacheDir }.getOrNull()?.let { codeCache ->
            if (codeCache.isDirectory) {
                codeCache.listFiles()?.forEach { child ->
                    if (child.name.contains("shader", ignoreCase = true) ||
                        child.name.contains("cache", ignoreCase = true) ||
                        child.isFile
                    ) {
                        shaderAndCodeTargets.add(child)
                    }
                }
            }
        }

        val appWebViewDir = runCatching { File(context.dataDir, "app_webview") }.getOrNull()
        if (appWebViewDir != null && appWebViewDir.isDirectory) {
            // NEVER touch Cookies, Local Storage, IndexedDB, or databases in any mode.
            listOf(
                "Default/GPUCache",
                "Default/Code Cache",
                "Default/DawnGraphiteCache",
                "Default/DawnWebGPUCache",
                "Default/GrShaderCache",
                "Default/ShaderCache",
                "ShaderCache",
                "GrShaderCache"
            ).forEach { rel ->
                val f = File(appWebViewDir, rel)
                if (f.exists()) shaderAndCodeTargets.add(f)
            }
            listOf(
                "Default/Shared Dictionary",
                "Default/Service Worker/CacheStorage"
            ).forEach { rel ->
                val f = File(appWebViewDir, rel)
                if (f.exists()) deepOnlyTargets.add(f)
            }
            listOf("Default/blob_storage", "Default/blob_temp").forEach { rel ->
                val f = File(appWebViewDir, rel)
                if (f.exists()) {
                    blobTempTargets.add(f)
                    gentleTargets.add(f)
                }
            }
            val appHttpTemp = File(appWebViewDir, "Default/Cache/Cache_Data/temp")
            if (appHttpTemp.exists()) {
                httpTempTargets.add(appHttpTemp)
                gentleTargets.add(appHttpTemp)
            }
            val crashpad = File(appWebViewDir, "Crashpad")
            if (crashpad.exists()) {
                crashAndMetricsTargets.add(crashpad)
                gentleTargets.add(crashpad)
            }
            appWebViewDir.listFiles()?.forEach { child ->
                if (child.name.startsWith("BrowserMetrics", ignoreCase = true)) {
                    crashAndMetricsTargets.add(child)
                    gentleTargets.add(child)
                }
            }
            listOf("variations_seed", "variations_seed_new").forEach { seedName ->
                val seedFile = File(appWebViewDir, seedName)
                if (seedFile.isFile && seedFile.length() == 0L) {
                    crashAndMetricsTargets.add(seedFile)
                    gentleTargets.add(seedFile)
                }
            }
        }

        return CacheTargetBuckets(
            gentleTargets = gentleTargets.distinctBy { it.absolutePath },
            shaderAndCodeTargets = shaderAndCodeTargets.distinctBy { it.absolutePath },
            deepOnlyTargets = deepOnlyTargets.distinctBy { it.absolutePath },
            orphanPreviewTargets = orphanPreviewTargets.distinctBy { it.absolutePath },
            screenshotTargets = screenshotTargets.distinctBy { it.absolutePath },
            blobTempTargets = blobTempTargets.distinctBy { it.absolutePath },
            crashAndMetricsTargets = crashAndMetricsTargets.distinctBy { it.absolutePath },
            httpTempTargets = httpTempTargets.distinctBy { it.absolutePath },
            oldRootTempTargets = oldRootTempTargets.distinctBy { it.absolutePath }
        )
    }

    private fun readMetaLocked(tabDir: File): List<SmartCacheEntry> {
        val metaFile = File(tabDir, META_FILE_NAME)
        if (!metaFile.isFile) return emptyList()
        return runCatching {
            val arr = JSONArray(metaFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val urlKey = obj.optString("urlKey").trim()
                    val fileName = obj.optString("fileName").trim()
                    if (urlKey.isBlank() || fileName.isBlank()) continue
                    val slot = runCatching {
                        SmartCacheSlot.valueOf(obj.optString("slot", SmartCacheSlot.CURRENT.name))
                    }.getOrDefault(SmartCacheSlot.CURRENT)
                    add(
                        SmartCacheEntry(
                            urlKey = urlKey,
                            title = obj.optString("title", urlKey),
                            fileName = fileName,
                            scrollY = obj.optInt("scrollY", 0).coerceAtLeast(0),
                            noStoreHint = obj.optBoolean("noStoreHint", false),
                            cachedAtMs = obj.optLong("cachedAtMs", 0L),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            slot = slot
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeMetaLocked(tabDir: File, entries: List<SmartCacheEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject()
                    .put("urlKey", entry.urlKey)
                    .put("title", entry.title)
                    .put("fileName", entry.fileName)
                    .put("scrollY", entry.scrollY)
                    .put("noStoreHint", entry.noStoreHint)
                    .put("cachedAtMs", entry.cachedAtMs)
                    .put("sizeBytes", entry.sizeBytes)
                    .put("slot", entry.slot.name)
            )
        }
        runCatching { File(tabDir, META_FILE_NAME).writeText(arr.toString()) }
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun directorySizeBytes(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        var sum = 0L
        file.listFiles()?.forEach { sum += directorySizeBytes(it) }
        return sum
    }

    private fun countFilesAndBytes(file: File): Pair<Int, Long> {
        if (!file.exists()) return 0 to 0L
        if (file.isFile) return 1 to file.length()
        var files = 0
        var bytes = 0L
        file.listFiles()?.forEach { child ->
            val (cFiles, cBytes) = countFilesAndBytes(child)
            files += cFiles
            bytes += cBytes
        }
        return files to bytes
    }

    private fun deleteRecursively(file: File): Boolean {
        if (!file.exists()) return false
        var deletedAny = false
        if (file.isDirectory) {
            file.listFiles()?.forEach { child ->
                if (deleteRecursively(child)) deletedAny = true
            }
        }
        if (file.delete()) deletedAny = true
        return deletedAny
    }
}
