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
    val isDefault: Boolean = false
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

data class BrowserTab(
    val id: String,
    val title: String,
    val url: String,
    val isHome: Boolean = true,
    val isIncognito: Boolean = false,
    val navId: Long = 0L
)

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
    val errorReason: String? = null
) {
    val isCompleted: Boolean
        get() = status == DownloadStatus.COMPLETED
}

