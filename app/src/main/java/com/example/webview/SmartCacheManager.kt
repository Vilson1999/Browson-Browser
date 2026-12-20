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

data class SmartCacheStats(
    val cachedTabsCount: Int = 0,
    val cachedPagesCount: Int = 0,
    val smartCacheBytes: Long = 0L,
    val unnecessaryCacheBytes: Long = 0L
)

data class CacheCleanupReport(
    val deletedFiles: Int = 0,
    val freedBytes: Long = 0L,
    val retainedPages: Int = 0
)

/**
 * Builds and cleans a per-tab rolling webpage cache window of:
 * - Current webpage (index i)
 * - Up to 2 previous webpages (i - 1, i - 2)
 * - Up to 1 forward webpage (i + 1, only when the user navigated back from it)
 *
 * Also cleans orphaned tab caches and unnecessary browser/WebView cache bloat on exit
 * without touching persistent user data (cookies, saved logins, offline pages, bookmarks, history).
 */
object SmartCacheManager {
    private const val SMART_CACHE_DIR = "smart_cache"
    private const val META_FILE_NAME = "meta.json"
    private const val MAX_PREVIOUS_PAGES = 2
    private const val MAX_FORWARD_PAGES = 1
    const val MAX_WINDOW_PAGES = 1 + MAX_PREVIOUS_PAGES + MAX_FORWARD_PAGES // 4
    private const val MINIMAL_PREVIOUS_PAGES = 1
    private const val MINIMAL_FORWARD_PAGES = 0
    const val MINIMAL_WINDOW_PAGES = 1 + MINIMAL_PREVIOUS_PAGES + MINIMAL_FORWARD_PAGES // 2
    private const val MAX_UNCOMPRESSED_HTML_BYTES = 2 * 1024 * 1024 // 2 MB per page safety cap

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
                        window.scrollTo(0, $clamped);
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

    fun inspectStats(context: Context, activeNormalTabIds: Set<String>): SmartCacheStats {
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
                        val validFiles = entries.mapNotNull { entry ->
                            File(tabDir, entry.fileName).takeIf { it.isFile && it.length() > 0L }
                        }
                        if (validFiles.isNotEmpty()) {
                            tabsCount++
                            pagesCount += validFiles.size.coerceAtMost(MAX_WINDOW_PAGES)
                        }
                        val validNames = validFiles.map { it.name }.toSet() + META_FILE_NAME
                        tabDir.listFiles()?.forEach { f ->
                            val size = directorySizeBytes(f)
                            if (f.name in validNames) {
                                smartBytes += size
                            } else {
                                unnecessaryBytes += size
                            }
                        }
                    }
                }
            }

            unnecessaryBytes += measureUnnecessarySystemCacheBytes(context)

            return SmartCacheStats(
                cachedTabsCount = tabsCount,
                cachedPagesCount = pagesCount,
                smartCacheBytes = smartBytes,
                unnecessaryCacheBytes = unnecessaryBytes
            )
        }
    }

    fun cleanUnnecessaryCacheOnExit(
        context: Context,
        activeNormalTabIds: Set<String>,
        retainActiveSmartCache: Boolean,
        clearUnnecessarySystemCache: Boolean = true,
        maxPagesPerTab: Int = MAX_WINDOW_PAGES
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
                            // Keep only valid entries up to effectivePageCap
                            val entries = readMetaLocked(child)
                                .filter { File(child, it.fileName).let { f -> f.isFile && f.length() > 0L } }
                                .sortedBy {
                                    when (it.slot) {
                                        SmartCacheSlot.CURRENT -> 0
                                        SmartCacheSlot.PREVIOUS_1 -> 1
                                        SmartCacheSlot.PREVIOUS_2 -> 2
                                        SmartCacheSlot.FORWARD_1 -> 3
                                    }
                                }
                                .take(effectivePageCap)
                            retainedPages += entries.size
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
                                writeMetaLocked(child, entries)
                            }
                        }
                    }
                }
            }

            if (clearUnnecessarySystemCache) {
                val extraTargets = collectUnnecessaryCacheTargets(context)
                extraTargets.forEach { target ->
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
                retainedPages = retainedPages
            )
        }
    }

    private fun measureUnnecessarySystemCacheBytes(context: Context): Long {
        var total = 0L
        collectUnnecessaryCacheTargets(context).forEach { target ->
            if (target.exists()) {
                total += directorySizeBytes(target)
            }
        }
        return total
    }

    private fun collectUnnecessaryCacheTargets(context: Context): List<File> {
        val targets = mutableListOf<File>()
        val cacheDir = context.cacheDir
        if (cacheDir != null && cacheDir.isDirectory) {
            cacheDir.listFiles()?.forEach { child ->
                when (child.name) {
                    SMART_CACHE_DIR -> Unit // managed strictly by smart cache window logic
                    "screenshots" -> targets.add(child) // share temp PNGs; saved gallery screenshots live in Pictures/Browson
                    else -> {
                        // Clean temporary cache files and WebView shader/code/crash/temp directories
                        if (child.isFile ||
                            child.name.contains("GPUCache", ignoreCase = true) ||
                            child.name.contains("ShaderCache", ignoreCase = true) ||
                            child.name.contains("Code Cache", ignoreCase = true) ||
                            child.name.contains("Crash", ignoreCase = true) ||
                            child.name.startsWith("org.chromium.", ignoreCase = true) ||
                            child.name.endsWith(".tmp", ignoreCase = true)
                        ) {
                            targets.add(child)
                        }
                    }
                }
            }
            val webViewSub = File(cacheDir, "WebView")
            if (webViewSub.isDirectory) {
                listOf("Default/GPUCache", "Default/Code Cache", "Default/DawnGraphiteCache", "Default/DawnWebGPUCache", "Default/Cache/Cache_Data/temp")
                    .forEach { rel ->
                        val f = File(webViewSub, rel)
                        if (f.exists()) targets.add(f)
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
                        targets.add(child)
                    }
                }
            }
        }

        val appWebViewDir = runCatching { File(context.dataDir, "app_webview") }.getOrNull()
        if (appWebViewDir != null && appWebViewDir.isDirectory) {
            // Only remove unnecessary shader/GPU/empty variation bloat; NEVER touch Cookies, Local Storage, IndexedDB, or databases.
            listOf(
                "Default/GPUCache",
                "Default/Code Cache",
                "Default/DawnGraphiteCache",
                "Default/DawnWebGPUCache",
                "Default/GrShaderCache",
                "Default/ShaderCache",
                "Default/Shared Dictionary",
                "Default/Service Worker/CacheStorage",
                "ShaderCache",
                "GrShaderCache",
                "Crashpad"
            ).forEach { rel ->
                val f = File(appWebViewDir, rel)
                if (f.exists()) targets.add(f)
            }
            listOf("variations_seed", "variations_seed_new").forEach { seedName ->
                val seedFile = File(appWebViewDir, seedName)
                if (seedFile.isFile && seedFile.length() == 0L) {
                    targets.add(seedFile)
                }
            }
        }

        return targets.distinctBy { it.absolutePath }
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
