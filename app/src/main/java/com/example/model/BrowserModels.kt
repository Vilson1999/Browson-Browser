package com.example.model

data class SpeedDialItem(
    val id: String,
    val title: String,
    val url: String,
    val initial: String = "",
    val colorHex: Long = 0xFF4285F4,
    val customIconUrl: String? = null
) {
    val faviconUrl: String
        get() = customIconUrl ?: "https://www.google.com/s2/favicons?sz=128&domain_url=${url.trim()}"
}

data class BookmarkFolder(
    val id: String,
    val name: String,
    val colorHex: Long = 0xFF10B981,
    val isDefault: Boolean = false,
    val parentFolderId: String? = null
)

data class BookmarkItem(
    val id: String,
    val title: String,
    val url: String,
    val initial: String = "",
    val colorHex: Long = 0xFF10B981,
    val customIconUrl: String? = null,
    val posterUrl: String? = null,
    val showOnHomeScreen: Boolean = true,
    val folderId: String = "folder-mobile",
    val folderName: String = "Mobile Bookmarks",
    val timestamp: Long = System.currentTimeMillis()
) {
    val faviconUrl: String
        get() = customIconUrl ?: "https://www.google.com/s2/favicons?sz=128&domain_url=${url.trim()}"

    val displayPosterUrl: String
        get() = posterUrl ?: "https://image.thum.io/get/width/400/crop/600/noanimate/${url.trim()}"
}

enum class HomeFolderSection {
    SPEED_DIAL,
    BOOKMARK,
    RECENT
}

const val MIRRORED_BOOKMARK_FOLDER_PREFIX = "bm-sync-"
const val COPIED_SPEED_DIAL_FOLDER_PREFIX = "sd-sync-"

fun isSyncedHomeFolderId(id: String): Boolean =
    id.startsWith(MIRRORED_BOOKMARK_FOLDER_PREFIX) || id.startsWith(COPIED_SPEED_DIAL_FOLDER_PREFIX)

fun shouldMirrorBookmarkFolderOnHome(folderId: String): Boolean =
    folderId.isNotBlank() && folderId != "folder-all" && folderId != "folder-mobile"

data class HomeIconFolder(
    val id: String,
    val name: String,
    val itemIds: List<String>,
    val section: HomeFolderSection
) {
    fun allowsSingleItem(): Boolean = isSyncedHomeFolderId(id)
    fun minDisplayItemCount(): Int = if (allowsSingleItem()) 1 else 2
}

sealed class HomeGridEntry<out T> {
    data class Single<T>(val item: T, val id: String) : HomeGridEntry<T>()
    data class Folder<T>(val folder: HomeIconFolder, val items: List<T>) : HomeGridEntry<T>()
}

fun <T> applyCustomItemOrder(
    items: List<T>,
    customOrderKeys: List<String>,
    keySelector: (T) -> String,
    prependNewItems: Boolean = true
): List<T> {
    if (items.isEmpty() || customOrderKeys.isEmpty()) return items
    val orderIndex = HashMap<String, Int>(customOrderKeys.size)
    customOrderKeys.forEachIndexed { idx, key ->
        if (key.isNotBlank() && key !in orderIndex) {
            orderIndex[key] = idx
        }
    }
    if (orderIndex.isEmpty()) return items
    val orderedExisting = mutableListOf<Pair<Int, T>>()
    val newItems = mutableListOf<T>()
    items.forEach { item ->
        val idx = orderIndex[keySelector(item)]
        if (idx != null) {
            orderedExisting.add(idx to item)
        } else {
            newItems.add(item)
        }
    }
    orderedExisting.sortBy { it.first }
    val sortedExisting = orderedExisting.map { it.second }
    return if (prependNewItems) newItems + sortedExisting else sortedExisting + newItems
}

fun <T> reorderHomeGridItems(
    items: List<T>,
    folders: List<HomeIconFolder>,
    sourceKey: String,
    targetKey: String,
    placeAfter: Boolean,
    keySelector: (T) -> String
): List<T> {
    if (items.isEmpty() || sourceKey.isBlank() || targetKey.isBlank() || sourceKey == targetKey) return items
    val folderById = folders.associateBy { it.id }
    val folderByItemKey = buildMap<String, HomeIconFolder> {
        folders.forEach { folder ->
            folder.itemIds.forEach { itemId ->
                putIfAbsent(itemId, folder)
            }
        }
    }

    val sourceKeysSet = folderById[sourceKey]?.itemIds?.toSet() ?: setOf(sourceKey)
    val sourceBlock = items.filter { keySelector(it) in sourceKeysSet }
    if (sourceBlock.isEmpty()) return items

    val targetKeysSet = (folderById[targetKey] ?: folderByItemKey[targetKey])?.itemIds?.toSet() ?: setOf(targetKey)
    if (targetKeysSet.any { it in sourceKeysSet }) return items

    val remaining = items.filterNot { keySelector(it) in sourceKeysSet }.toMutableList()
    val anchorIdx = remaining.indexOfFirst { keySelector(it) in targetKeysSet }
    if (anchorIdx < 0) return items

    val insertIdx = if (placeAfter) anchorIdx + 1 else anchorIdx
    remaining.addAll(insertIdx.coerceIn(0, remaining.size), sourceBlock)
    return remaining
}

fun <T> buildHomeGridEntries(
    items: List<T>,
    folders: List<HomeIconFolder>,
    idSelector: (T) -> String
): List<HomeGridEntry<T>> {
    if (items.isEmpty()) return emptyList()
    val itemMap = items.associateBy(idSelector)
    val itemToFolder = mutableMapOf<String, HomeIconFolder>()
    val resolvedFolders = mutableMapOf<String, Pair<HomeIconFolder, List<T>>>()

    folders.forEach { folder ->
        val resolved = folder.itemIds.distinct().mapNotNull { id ->
            if (id !in itemToFolder) itemMap[id]?.let { id to it } else null
        }
        if (resolved.size >= folder.minDisplayItemCount()) {
            val validIds = resolved.map { it.first }
            val cleanedFolder = folder.copy(itemIds = validIds)
            resolvedFolders[folder.id] = cleanedFolder to resolved.map { it.second }
            validIds.forEach { itemToFolder[it] = cleanedFolder }
        }
    }

    val emittedFolders = mutableSetOf<String>()
    return buildList {
        items.forEach { item ->
            val id = idSelector(item)
            val folder = itemToFolder[id]
            if (folder == null) {
                add(HomeGridEntry.Single(item, id))
            } else if (emittedFolders.add(folder.id)) {
                resolvedFolders[folder.id]?.let { (cleanedFolder, folderItems) ->
                    add(HomeGridEntry.Folder(cleanedFolder, folderItems))
                }
            }
        }
    }
}

data class BrowserTab(
    val id: String,
    val title: String,
    val url: String,
    val isHome: Boolean = true,
    val isIncognito: Boolean = false,
    val navId: Long = 0L,
    val groupName: String? = null,
    val groupColorHex: Long? = null,
    val isPinned: Boolean = false,
    val scrollY: Int = 0,
    val youtubeBackgroundPlayEnabled: Boolean = true
)

const val MAX_TABS_PER_GROUP = 4

sealed class TabMenuEntry {
    abstract val key: String

    data class SingleTab(val tab: BrowserTab) : TabMenuEntry() {
        override val key: String = "tab:${tab.id}"
    }

    data class GroupFolder(
        val groupName: String,
        val colorHex: Long,
        val tabs: List<BrowserTab>
    ) : TabMenuEntry() {
        override val key: String = "group:$groupName"
    }
}

fun buildTabMenuEntries(tabs: List<BrowserTab>): List<TabMenuEntry> {
    if (tabs.isEmpty()) return emptyList()
    val groupedByName = linkedMapOf<String, MutableList<BrowserTab>>()
    tabs.forEach { tab ->
        val normalizedName = tab.groupName?.trim()?.takeIf { it.isNotBlank() }
        if (normalizedName != null) {
            val bucket = groupedByName.getOrPut(normalizedName) { mutableListOf() }
            if (bucket.size < MAX_TABS_PER_GROUP) {
                bucket.add(tab)
            }
        }
    }
    val validGroups = groupedByName.filterValues { it.size >= 2 }
    val assignedTabIds = validGroups.values.flatten().map { it.id }.toSet()
    val emittedGroups = mutableSetOf<String>()

    return buildList {
        tabs.forEach { tab ->
            val normalizedName = tab.groupName?.trim()?.takeIf { it.isNotBlank() }
            if (normalizedName != null && normalizedName in validGroups && tab.id in assignedTabIds) {
                if (emittedGroups.add(normalizedName)) {
                    val folderTabs = validGroups.getValue(normalizedName)
                    val colorHex = folderTabs.firstNotNullOfOrNull { it.groupColorHex } ?: 0xFF6366F1L
                    add(TabMenuEntry.GroupFolder(groupName = normalizedName, colorHex = colorHex, tabs = folderTabs))
                }
            } else {
                add(TabMenuEntry.SingleTab(tab))
            }
        }
    }
}

enum class ExternalAppLinkMode(val label: String, val summary: String) {
    ASK("Ask before opening", "Prompt before launching external apps from links"),
    BROWSER_ONLY("Keep in browser", "Stay in Browson and block external app intents"),
    OPEN_APP("Open in app", "Allow supported links to open external apps directly")
}

enum class BrowserViewMode(val label: String) {
    MOBILE("Mobile"),
    TABLET("Tablet"),
    DESKTOP("Desktop");

    companion object {
        fun fromStorageName(raw: String?, fallbackDesktop: Boolean = false): BrowserViewMode {
            val normalized = raw?.trim()?.uppercase()
            return entries.firstOrNull { it.name == normalized }
                ?: if (fallbackDesktop) DESKTOP else MOBILE
        }
    }
}

enum class AddressBarPosition(val label: String) {
    TOP("Top"),
    BOTTOM("Bottom");

    companion object {
        fun fromStorageName(raw: String?): AddressBarPosition {
            val normalized = raw?.trim()?.uppercase()
            return entries.firstOrNull { it.name == normalized } ?: TOP
        }
    }
}

enum class AnimationType(val label: String, val summary: String) {
    LITE("Lite Mode", "Simple and lite animation for low-end devices"),
    NORMAL("Normal Mode", "Smooth and bouncy animation for high-end devices")
}

enum class UiDesignTier(
    val label: String,
    val summary: String,
    val testTagSuffix: String
) {
    LITE(
        label = "Smooth",
        summary = "Lowest motion, default theme, no blur",
        testTagSuffix = "lite"
    ),
    LITE_BALANCE(
        label = "Lite",
        summary = "Lite motion, default color & theme",
        testTagSuffix = "lite_balance"
    ),
    NORMAL(
        label = "Normal",
        summary = "Modern balanced look",
        testTagSuffix = "normal"
    ),
    HIGH_BALANCE(
        label = "Balance",
        summary = "Middle of Normal & High",
        testTagSuffix = "high_balance"
    ),
    HIGH(
        label = "High",
        summary = "New flagship look",
        testTagSuffix = "high"
    )
}

data class UiDesignTierPreset(
    val animationScale: Float,
    val animationType: AnimationType,
    val reduceAnimations: Boolean,
    val resetToDefaultThemeAndColor: Boolean,
    val disableFloatingBars: Boolean,
    val allowBlur: Boolean,
    val allowTransparency: Boolean
)

fun presetForUiDesignTier(tier: UiDesignTier): UiDesignTierPreset = when (tier) {
    UiDesignTier.LITE -> UiDesignTierPreset(
        animationScale = 0.25f,
        animationType = AnimationType.LITE,
        reduceAnimations = true,
        resetToDefaultThemeAndColor = true,
        disableFloatingBars = true,
        allowBlur = false,
        allowTransparency = false
    )
    UiDesignTier.LITE_BALANCE -> UiDesignTierPreset(
        animationScale = 0.50f,
        animationType = AnimationType.LITE,
        reduceAnimations = true,
        resetToDefaultThemeAndColor = true,
        disableFloatingBars = true,
        allowBlur = false,
        allowTransparency = false
    )
    UiDesignTier.NORMAL -> UiDesignTierPreset(
        animationScale = 0.75f,
        animationType = AnimationType.NORMAL,
        reduceAnimations = false,
        resetToDefaultThemeAndColor = false,
        disableFloatingBars = false,
        allowBlur = false,
        allowTransparency = true
    )
    UiDesignTier.HIGH_BALANCE -> UiDesignTierPreset(
        animationScale = 0.75f,
        animationType = AnimationType.NORMAL,
        reduceAnimations = false,
        resetToDefaultThemeAndColor = false,
        disableFloatingBars = false,
        allowBlur = true,
        allowTransparency = true
    )
    UiDesignTier.HIGH -> UiDesignTierPreset(
        animationScale = 1.0f,
        animationType = AnimationType.NORMAL,
        reduceAnimations = false,
        resetToDefaultThemeAndColor = false,
        disableFloatingBars = false,
        allowBlur = true,
        allowTransparency = true
    )
}

enum class WebpageThemeOverride {
    AUTO,
    FORCE_DARK,
    FORCE_LIGHT
}

data class ClosedTabEntry(
    val tab: BrowserTab,
    val closedAtMillis: Long = System.currentTimeMillis()
)

data class HistoryItem(
    val id: String,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

private fun normalizeRecentHost(rawHost: String): String {
    var host = rawHost.trim().lowercase()
    for (prefix in listOf("www.", "mobile.", "m.")) {
        if (host.startsWith(prefix)) {
            val candidate = host.removePrefix(prefix)
            if (candidate.contains('.')) {
                host = candidate
                break
            }
        }
    }
    return host
}

/**
 * Returns the canonical host (plus non-default port) used to group all pages/searches/videos
 * of a website into a single Recent entry (e.g., m.youtube.com/watch?v=x -> youtube.com).
 */
fun extractRecentSiteHostKey(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank() || trimmed.equals("about:blank", ignoreCase = true)) return ""
    val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
    val scheme = parsed?.scheme?.lowercase().orEmpty()
    val rawHost = parsed?.host
        ?: trimmed.substringAfter("://", missingDelimiterValue = trimmed)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
    val host = normalizeRecentHost(rawHost)
    if (host.isBlank()) return ""
    val port = parsed?.port ?: -1
    val portPart = when {
        port <= 0 -> ""
        scheme == "http" && port == 80 -> ""
        scheme == "https" && port == 443 -> ""
        else -> ":$port"
    }
    return "$host$portPart"
}

/**
 * Converts any page URL on a website to its single home URL for Recent
 * (e.g., https://m.youtube.com/watch?v=123 -> https://youtube.com).
 */
fun extractRecentSiteHomeUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank() || trimmed.equals("about:blank", ignoreCase = true)) return ""
    val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
    val scheme = when (parsed?.scheme?.lowercase()) {
        "http" -> "http"
        "https" -> "https"
        else -> if (trimmed.startsWith("http://", ignoreCase = true)) "http" else "https"
    }
    val hostKey = extractRecentSiteHostKey(trimmed)
    if (hostKey.isBlank()) return ""
    return "$scheme://$hostKey"
}

/**
 * Deduplicates browsing history into at most one Recent item per website, storing only
 * the website's home URL (e.g. https://youtube.com) and clean domain label (e.g. youtube.com).
 */
fun buildUniqueRecentSiteItems(historyItems: List<HistoryItem>): List<HistoryItem> {
    val byHostKey = LinkedHashMap<String, HistoryItem>()
    for (item in historyItems) {
        val hostKey = extractRecentSiteHostKey(item.url)
        if (hostKey.isBlank()) continue
        val homeUrl = extractRecentSiteHomeUrl(item.url)
        if (homeUrl.isBlank()) continue
        val existing = byHostKey[hostKey]
        if (existing == null) {
            byHostKey[hostKey] = item.copy(url = homeUrl, title = hostKey)
        } else {
            val preferredUrl = if (
                homeUrl.startsWith("https://") || !existing.url.startsWith("https://")
            ) {
                homeUrl
            } else {
                existing.url
            }
            val latestTimestamp = maxOf(existing.timestamp, item.timestamp)
            val preferredId = if (item.timestamp >= existing.timestamp) item.id else existing.id
            byHostKey[hostKey] = existing.copy(
                id = preferredId,
                url = preferredUrl,
                title = hostKey,
                timestamp = latestTimestamp
            )
        }
    }
    return byHostKey.values.sortedByDescending { it.timestamp }
}

enum class DownloadCategory(val label: String, val extensions: List<String>) {
    ALL("all", emptyList()),
    IMAGES("images", listOf("jpg", "jpeg", "png", "gif", "webp", "svg", "bmp", "ico", "heic", "heif", "avif", "tiff", "tif", "raw", "dng", "psd")),
    VIDEO("video", listOf("mp4", "mkv", "webm", "avi", "mov", "flv", "wmv", "m4v", "3gp", "3g2", "ts", "mts", "m3u8", "mpg", "mpeg", "vob", "ogv")),
    AUDIO("audio", listOf("mp3", "wav", "aac", "ogg", "oga", "opus", "flac", "m4a", "wma", "aiff", "mid", "midi", "amr", "alac")),
    DOCS("docs", listOf("doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "rtf", "csv", "tsv", "epub", "mobi", "azw3", "djvu", "pages", "numbers", "key")),
    TXT("txt", listOf("txt", "log", "md", "markdown", "srt", "vtt", "sub", "ass", "ini", "cfg", "conf", "env", "yaml", "yml", "toml", "properties", "sh", "bat", "py", "js", "kt", "java", "c", "cpp", "h", "cs", "go", "rs", "rb", "php", "sql", "css", "scss")),
    PDF("pdf", listOf("pdf")),
    XML("xml", listOf("xml", "json", "html", "htm", "xhtml", "mht", "mhtml", "rss", "atom", "kml", "gpx")),
    APK("apk", listOf("apk", "xapk", "apks", "apkm", "aab")),
    ZIP("zip", listOf("zip", "jar", "war", "cbz")),
    RAR("rar", listOf("rar", "cbr")),
    TAR("tar", listOf("tar", "gz", "tgz", "tar.gz", "bz2", "tbz2", "tar.bz2", "xz", "txz", "tar.xz", "7z", "zst", "tar.zst", "lz4", "iso", "img")),
    PROGRAMS("programs", listOf("exe", "msi", "dmg", "pkg", "deb", "rpm", "appimage", "bin", "run", "wasm")),
    FONTS("fonts", listOf("ttf", "otf", "woff", "woff2", "eot")),
    OTHER("other", emptyList())
}

enum class DownloadKind {
    STREAM,
    NORMAL
}

enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED
}

data class DownloadItem(
    val id: String,
    val fileName: String,
    val url: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long = 0L,
    val isDownloading: Boolean = false,
    val extension: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val systemDownloadId: Long = -1L,
    val localUri: String? = null,
    val mimeType: String = "application/octet-stream",
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorReason: String? = null,
    val userAgent: String = "",
    val referer: String? = null,
    val directoryType: String? = null,
    val treeUri: String? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val kind: DownloadKind = if (
        url.contains(".m3u8", ignoreCase = true) ||
        url.contains(".mpd", ignoreCase = true) ||
        mimeType.contains("mpegurl", ignoreCase = true) ||
        mimeType.contains("dash+xml", ignoreCase = true)
    ) DownloadKind.STREAM else DownloadKind.NORMAL,
    val qualityLabel: String = "",
    val estimatedBytes: Long = -1L,
    val lastPhase: String? = null,
    val failureCategory: String? = null,
    val recoveryHint: String? = null
) {
    val isCompleted: Boolean
        get() = status == DownloadStatus.COMPLETED

    /** Percentage progress 0..100 when totalBytes is known, or -1f when indeterminate. */
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes * 100f / totalBytes).coerceIn(0f, 100f) else -1f

    /** Exact size when completed or known, "~128 MB" while streaming an estimated size, else "Unknown size". */
    val displaySize: String
        get() = when {
            status == DownloadStatus.COMPLETED && maxOf(totalBytes, downloadedBytes) > 0L ->
                formatDownloadDisplaySize(maxOf(totalBytes, downloadedBytes))
            totalBytes > 0L -> formatDownloadDisplaySize(totalBytes)
            estimatedBytes > 0L -> "~" + formatDownloadDisplaySize(estimatedBytes)
            else -> "Unknown size"
        }

    companion object {
        private fun formatDownloadDisplaySize(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            val units = arrayOf("B", "KB", "MB", "GB", "TB")
            var value = bytes.toDouble()
            var unitIdx = 0
            while (value >= 1024.0 && unitIdx < units.lastIndex) {
                value /= 1024.0
                unitIdx++
            }
            return if (unitIdx == 0) {
                "$bytes B"
            } else {
                String.format(java.util.Locale.US, "%.1f %s", value, units[unitIdx])
            }
        }
    }
}

enum class DownloadFolderPreset(val label: String, val directoryType: String) {
    DOWNLOADS("Downloads/Browson", android.os.Environment.DIRECTORY_DOWNLOADS),
    DOCUMENTS("Documents", android.os.Environment.DIRECTORY_DOCUMENTS),
    PICTURES("Pictures", android.os.Environment.DIRECTORY_PICTURES),
    MUSIC("Music", android.os.Environment.DIRECTORY_MUSIC),
    MOVIES("Movies", android.os.Environment.DIRECTORY_MOVIES)
}

enum class DuplicateResolutionMode {
    KEEP_BOTH,
    OVERWRITE
}

data class StreamAudioOption(
    val id: String,
    val label: String,
    val languageCode: String = "",
    val renditionUrl: String? = null,
    val trackId: String? = null,
    val isDefault: Boolean = false,
    val codecLabel: String = "",
    val channelsLabel: String = "",
    val bitrateBps: Long = 0L,
    val roleLabel: String = ""
)

data class StreamQualityOption(
    val id: String,
    val label: String,
    val subtitle: String = "",
    val height: Int = 0,
    val bandwidth: Long = 0L,
    val isAudioOnly: Boolean = false,
    val variantUrl: String? = null,
    val trackId: String? = null,
    val audioLabel: String = "",
    val estimatedBytes: Long = -1L,
    val audioOptions: List<StreamAudioOption> = emptyList(),
    val selectedAudioOption: StreamAudioOption? = null,
    val codecLabel: String = "",
    val channelsLabel: String = "",
    val frameRate: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val isLive: Boolean = false,
    val isEstimatedSize: Boolean = true
)

data class ExistingDownloadMatch(
    val existingItem: DownloadItem?,
    val fileExistsOnDisk: Boolean,
    val existingUriString: String?,
    val existingBytes: Long = 0L
)

enum class DownloadStreamHint(val wireValue: String) {
    NORMAL("normal"),
    MEDIA_GRABBER_DIRECT("mg_direct"),
    MEDIA_GRABBER_HLS("mg_hls"),
    MEDIA_GRABBER_DASH("mg_dash"),
    MEDIA_GRABBER_MPEG_TS("mg_mpegts");

    val isFromMediaGrabber: Boolean
        get() = this != NORMAL

    val isAdaptiveStream: Boolean
        get() = this == MEDIA_GRABBER_HLS || this == MEDIA_GRABBER_DASH || this == MEDIA_GRABBER_MPEG_TS

    companion object {
        fun fromWireValue(raw: String?): DownloadStreamHint =
            entries.firstOrNull { it.wireValue.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

data class PendingDownloadRequest(
    val id: String,
    val url: String,
    val fileName: String,
    val userAgent: String = "",
    val contentDisposition: String? = null,
    val mimeType: String = "*/*",
    val contentLength: Long = -1L,
    val referer: String? = null,
    val isStreamConversion: Boolean = false,
    val streamQualityOptions: List<StreamQualityOption> = emptyList(),
    val selectedStreamOptionId: String? = null,
    val selectedAudioOptionId: String? = null,
    val isProbingStreamQualities: Boolean = false,
    val thumbnailUrl: String? = null,
    val streamDurationSeconds: Double = 0.0,
    val localTempFilePath: String? = null,
    val streamHint: DownloadStreamHint = DownloadStreamHint.NORMAL
)

data class PendingDuplicateDownloadPrompt(
    val request: PendingDownloadRequest,
    val finalFileName: String,
    val match: ExistingDownloadMatch,
    val resolvedLocationLabel: String = ""
)

data class SavedLoginEntry(
    val id: String,
    val domain: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class PendingSaveLoginPrompt(
    val id: String,
    val domain: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val isUpdate: Boolean = false
)
