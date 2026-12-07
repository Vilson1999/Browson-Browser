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
    VIDEO("video", listOf("mp4", "mkv", "webm", "avi", "mov")),
    AUDIO("audio", listOf("mp3", "wav", "aac", "ogg", "flac", "m4a")),
    TXT("txt", listOf("txt", "log", "md")),
    PDF("pdf", listOf("pdf")),
    XML("xml", listOf("xml", "json", "html")),
    APK("apk", listOf("apk", "xapk")),
    ZIP("zip", listOf("zip")),
    RAR("rar", listOf("rar")),
    TAR("tar", listOf("tar", "gz", "tar.gz", "7z")),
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

