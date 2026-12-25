package com.example.downloads

import android.app.DownloadManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import java.io.File
import java.net.URLDecoder
import java.util.Locale

internal object DownloadMetadataUtils {

    val EXTRA_EXT_TO_MIME: Map<String, String> = mapOf(
        // Images
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "gif" to "image/gif",
        "webp" to "image/webp",
        "svg" to "image/svg+xml",
        "bmp" to "image/bmp",
        "ico" to "image/x-icon",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "avif" to "image/avif",
        "tiff" to "image/tiff",
        "tif" to "image/tiff",
        "psd" to "image/vnd.adobe.photoshop",
        // Video
        "mp4" to "video/mp4",
        "m4v" to "video/x-m4v",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "avi" to "video/x-msvideo",
        "mov" to "video/quicktime",
        "flv" to "video/x-flv",
        "wmv" to "video/x-ms-wmv",
        "3gp" to "video/3gpp",
        "ts" to "video/mp2t",
        "mts" to "video/mp2t",
        "m2ts" to "video/mp2t",
        "m3u8" to "application/vnd.apple.mpegurl",
        "m3u" to "application/vnd.apple.mpegurl",
        "mpd" to "application/dash+xml",
        "mpg" to "video/mpeg",
        "mpeg" to "video/mpeg",
        "ogv" to "video/ogg",
        // Audio
        "mp3" to "audio/mpeg",
        "wav" to "audio/wav",
        "aac" to "audio/aac",
        "ogg" to "audio/ogg",
        "oga" to "audio/ogg",
        "opus" to "audio/opus",
        "flac" to "audio/flac",
        "m4a" to "audio/mp4",
        "wma" to "audio/x-ms-wma",
        "mid" to "audio/midi",
        "midi" to "audio/midi",
        "amr" to "audio/amr",
        // Documents & eBooks
        "pdf" to "application/pdf",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "odt" to "application/vnd.oasis.opendocument.text",
        "ods" to "application/vnd.oasis.opendocument.spreadsheet",
        "odp" to "application/vnd.oasis.opendocument.presentation",
        "rtf" to "application/rtf",
        "csv" to "text/csv",
        "tsv" to "text/tab-separated-values",
        "epub" to "application/epub+zip",
        "mobi" to "application/x-mobipocket-ebook",
        "azw3" to "application/vnd.amazon.ebook",
        "djvu" to "image/vnd.djvu",
        // Text, Subtitles & Code
        "txt" to "text/plain",
        "log" to "text/plain",
        "md" to "text/markdown",
        "markdown" to "text/markdown",
        "srt" to "application/x-subrip",
        "vtt" to "text/vtt",
        "yaml" to "application/yaml",
        "yml" to "application/yaml",
        "toml" to "application/toml",
        "ini" to "text/plain",
        "cfg" to "text/plain",
        "conf" to "text/plain",
        "py" to "text/x-python",
        "js" to "application/javascript",
        "kt" to "text/x-kotlin",
        "java" to "text/x-java-source",
        "css" to "text/css",
        "sql" to "application/sql",
        "sh" to "application/x-sh",
        // Structured Web & Data
        "xml" to "application/xml",
        "json" to "application/json",
        "html" to "text/html",
        "htm" to "text/html",
        "xhtml" to "application/xhtml+xml",
        "mht" to "multipart/related",
        "mhtml" to "multipart/related",
        "rss" to "application/rss+xml",
        "atom" to "application/atom+xml",
        // Android Packages
        "apk" to "application/vnd.android.package-archive",
        "xapk" to "application/vnd.android.package-archive",
        "apks" to "application/vnd.android.package-archive",
        "apkm" to "application/vnd.android.package-archive",
        "aab" to "application/x-authorware-bin",
        // Archives & Disk Images
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "tgz" to "application/gzip",
        "tar.gz" to "application/gzip",
        "bz2" to "application/x-bzip2",
        "tar.bz2" to "application/x-bzip2",
        "xz" to "application/x-xz",
        "tar.xz" to "application/x-xz",
        "zst" to "application/zstd",
        "tar.zst" to "application/zstd",
        "jar" to "application/java-archive",
        "iso" to "application/x-iso9660-image",
        "img" to "application/octet-stream",
        // Executables & Programs
        "exe" to "application/vnd.microsoft.portable-executable",
        "msi" to "application/x-msdownload",
        "dmg" to "application/x-apple-diskimage",
        "deb" to "application/vnd.debian.binary-package",
        "rpm" to "application/x-rpm",
        "appimage" to "application/x-executable",
        "wasm" to "application/wasm",
        // Fonts
        "ttf" to "font/ttf",
        "otf" to "font/otf",
        "woff" to "font/woff",
        "woff2" to "font/woff2",
        "eot" to "application/vnd.ms-fontobject",
        // Misc
        "torrent" to "application/x-bittorrent",
        "ics" to "text/calendar",
        "vcf" to "text/vcard",
        "bin" to "application/octet-stream"
    )

    val EXTRA_MIME_TO_EXT: Map<String, String> = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/gif" to "gif",
        "image/webp" to "webp",
        "image/svg+xml" to "svg",
        "image/bmp" to "bmp",
        "image/x-icon" to "ico",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "image/avif" to "avif",
        "image/tiff" to "tiff",
        "video/mp4" to "mp4",
        "video/x-m4v" to "m4v",
        "video/x-matroska" to "mkv",
        "video/webm" to "webm",
        "video/x-msvideo" to "avi",
        "video/quicktime" to "mov",
        "video/3gpp" to "3gp",
        "video/mp2t" to "ts",
        "application/vnd.apple.mpegurl" to "m3u8",
        "application/dash+xml" to "mpd",
        "audio/mpeg" to "mp3",
        "audio/wav" to "wav",
        "audio/aac" to "aac",
        "audio/ogg" to "ogg",
        "audio/opus" to "opus",
        "audio/flac" to "flac",
        "audio/mp4" to "m4a",
        "application/pdf" to "pdf",
        "application/msword" to "doc",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
        "application/vnd.ms-excel" to "xls",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
        "application/vnd.ms-powerpoint" to "ppt",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx",
        "application/epub+zip" to "epub",
        "application/rtf" to "rtf",
        "text/csv" to "csv",
        "text/plain" to "txt",
        "text/markdown" to "md",
        "text/vtt" to "vtt",
        "application/x-subrip" to "srt",
        "application/xml" to "xml",
        "text/xml" to "xml",
        "application/json" to "json",
        "text/html" to "html",
        "multipart/related" to "mht",
        "application/vnd.android.package-archive" to "apk",
        "application/zip" to "zip",
        "application/x-zip-compressed" to "zip",
        "application/vnd.rar" to "rar",
        "application/x-rar-compressed" to "rar",
        "application/x-7z-compressed" to "7z",
        "application/x-tar" to "tar",
        "application/gzip" to "gz",
        "application/x-bzip2" to "bz2",
        "application/x-xz" to "xz",
        "application/zstd" to "zst",
        "application/x-iso9660-image" to "iso",
        "application/vnd.microsoft.portable-executable" to "exe",
        "application/x-apple-diskimage" to "dmg",
        "application/vnd.debian.binary-package" to "deb",
        "application/x-rpm" to "rpm",
        "font/ttf" to "ttf",
        "font/otf" to "otf",
        "font/woff" to "woff",
        "font/woff2" to "woff2",
        "application/x-bittorrent" to "torrent",
        "text/calendar" to "ics",
        "text/vcard" to "vcf"
    )

    fun extractDownloadExtension(fileName: String): String {
        val lower = fileName.trim().lowercase(Locale.US)
        return when {
            lower.endsWith(".tar.gz") -> "tar.gz"
            lower.endsWith(".tar.bz2") -> "tar.bz2"
            lower.endsWith(".tar.xz") -> "tar.xz"
            lower.endsWith(".tar.zst") -> "tar.zst"
            else -> lower.substringAfterLast('.', "")
        }
    }

    fun sanitizeDownloadFileName(raw: String): String {
        return raw.substringAfterLast('/').substringAfterLast('\\')
            .trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .trim('.')
    }

    fun parseContentDispositionFileName(contentDisposition: String?): String? {
        if (contentDisposition.isNullOrBlank()) return null
        val rfc5987 = Regex("""filename\*\s*=\s*(?:[A-Za-z0-9_-]+''|"?)([^";\r\n]+)""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
            ?.trim('"', '\'')
        if (!rfc5987.isNullOrBlank()) {
            val decoded = runCatching { URLDecoder.decode(rfc5987, "UTF-8") }.getOrDefault(rfc5987)
            val sanitized = sanitizeDownloadFileName(decoded)
            if (sanitized.isNotBlank()) return sanitized
        }
        val plain = Regex("""filename\s*=\s*(?:"([^"\r\n]+)"|([^;\r\n]+))""", RegexOption.IGNORE_CASE)
            .find(contentDisposition)
            ?.let { match -> match.groupValues[1].ifBlank { match.groupValues[2] } }
            ?.trim()
            ?.trim('"', '\'')
        if (!plain.isNullOrBlank()) {
            val decoded = runCatching { URLDecoder.decode(plain, "UTF-8") }.getOrDefault(plain)
            val sanitized = sanitizeDownloadFileName(decoded)
            if (sanitized.isNotBlank()) return sanitized
        }
        return null
    }

    fun parseMimeFromDataUri(url: String): String? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("data:", ignoreCase = true)) return null
        val commaIdx = trimmed.indexOf(',')
        val header = (if (commaIdx > 5) trimmed.substring(5, commaIdx) else trimmed.substring(5))
            .substringBefore(';')
            .trim()
            .lowercase(Locale.US)
        return header.takeIf { it.contains('/') }
    }

    fun extensionForMimeType(mimeType: String?): String? {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US)?.takeIf { it.isNotBlank() }
            ?: return null
        return EXTRA_MIME_TO_EXT[normalized]
            ?: runCatching { MimeTypeMap.getSingleton().getExtensionFromMimeType(normalized) }.getOrNull()
                ?.takeIf { it.isNotBlank() }
    }

    val HLS_MIME_TYPES: Set<String> = setOf(
        "application/vnd.apple.mpegurl",
        "application/x-mpegurl",
        "audio/mpegurl",
        "audio/x-mpegurl"
    )

    val DASH_MIME_TYPES: Set<String> = setOf(
        "application/dash+xml"
    )

    val MPEG_TS_MIME_TYPES: Set<String> = setOf(
        "video/mp2t",
        "video/vnd.dlna.mpeg-tts",
        "video/m2ts"
    )

    private val HLS_PATH_REGEX = Regex("""(?i)\.m3u8?(?:$|[?&#/])""")
    private val HLS_QUERY_REGEX = Regex("""(?i)[?&](?:type=m3u8|format=hls|mime=application%2Fvnd\.apple\.mpegurl|mime=application/vnd\.apple\.mpegurl)""")
    private val DASH_PATH_REGEX = Regex("""(?i)\.mpd(?:$|[?&#/])""")
    private val DASH_QUERY_REGEX = Regex("""(?i)[?&](?:type=mpd|format=dash|mime=application%2Fdash%2Bxml|mime=application/dash\+xml)""")
    private val MPEG_TS_PATH_REGEX = Regex("""(?i)\.(?:ts|mts|m2ts)(?:$|[?&#])""")
    private val GENERIC_MEDIA_TITLES = setOf(
        "video", "audio", "stream", "media", "hls stream", "dash stream", "playlist", "master"
    )

    fun isHlsUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        return HLS_PATH_REGEX.containsMatchIn(clean) || HLS_QUERY_REGEX.containsMatchIn(clean)
    }

    fun isHlsMimeType(mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.isEmpty()) return false
        return normalized in HLS_MIME_TYPES || normalized.contains("mpegurl")
    }

    fun isHlsStream(url: String?, mimeType: String?): Boolean =
        isHlsUrl(url) || isHlsMimeType(mimeType)

    fun isDashUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        return DASH_PATH_REGEX.containsMatchIn(clean) || DASH_QUERY_REGEX.containsMatchIn(clean)
    }

    fun isDashMimeType(mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.isEmpty()) return false
        return normalized in DASH_MIME_TYPES || normalized.contains("dash+xml")
    }

    fun isDashStream(url: String?, mimeType: String?): Boolean =
        isDashUrl(url) || isDashMimeType(mimeType)

    fun isMpegTsUrl(url: String?): Boolean {
        val clean = url?.trim().orEmpty()
        if (clean.isEmpty()) return false
        return MPEG_TS_PATH_REGEX.containsMatchIn(clean)
    }

    fun isMpegTsMimeType(mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.isEmpty()) return false
        return normalized in MPEG_TS_MIME_TYPES || normalized == "application/mp2t"
    }

    private val NON_STREAM_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "svg", "avif", "heic", "heif", "tif", "tiff",
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "epub", "rtf",
        "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "apk", "apks", "xapk", "aab", "exe", "msi", "dmg", "iso", "deb", "rpm",
        "mp3", "m4a", "aac", "ogg", "oga", "opus", "flac", "wav", "wma",
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "wmv", "3gp",
        "woff", "woff2", "ttf", "otf", "eot",
        "json", "js", "mjs", "cjs", "jsx", "tsx", "css", "html", "htm", "csv", "txt", "md", "srt", "vtt", "ass", "ssa"
    )

    private val NON_STREAM_BINARY_EXACT_MIMES = setOf(
        "application/pdf",
        "application/zip",
        "application/x-zip-compressed",
        "application/x-rar-compressed",
        "application/vnd.rar",
        "application/x-7z-compressed",
        "application/gzip",
        "application/x-gzip",
        "application/x-tar",
        "application/x-bzip2",
        "application/x-xz",
        "application/vnd.android.package-archive",
        "application/msword",
        "application/epub+zip",
        "application/rtf",
        "application/json",
        "application/javascript",
        "application/x-javascript",
        "application/ecmascript",
        "application/x-msdownload",
        "application/x-iso9660-image"
    )

    private val NON_MANIFEST_VIDEO_EXACT_MIMES = setOf(
        "video/mp4",
        "video/webm",
        "video/x-matroska",
        "video/quicktime",
        "video/x-msvideo",
        "video/x-flv",
        "video/3gpp",
        "video/3gpp2",
        "video/x-ms-wmv"
    )

    fun isDefiniteNonStreamMime(mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.isEmpty()) return false
        if (normalized in NON_STREAM_BINARY_EXACT_MIMES || normalized in NON_MANIFEST_VIDEO_EXACT_MIMES) {
            return true
        }
        return normalized.startsWith("image/") ||
            normalized.startsWith("audio/") ||
            normalized.startsWith("font/") ||
            normalized.startsWith("application/vnd.openxmlformats-") ||
            normalized.startsWith("application/vnd.ms-") ||
            normalized == "text/html" ||
            normalized == "text/css" ||
            normalized == "text/javascript" ||
            normalized == "text/csv"
    }

    private fun hasNonStreamExtension(fileName: String?, contentDisposition: String?): Boolean {
        val cdName = parseContentDispositionFileName(contentDisposition)
        val candidates = listOfNotNull(cdName, fileName)
        for (candidate in candidates) {
            val clean = candidate.substringBefore('?').substringBefore('#').trim()
            val ext = clean.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext.isNotEmpty() && ext in NON_STREAM_EXTENSIONS) {
                return true
            }
        }
        return false
    }

    /**
     * Returns true when headers/filename clearly identify a normal non-stream file (image, PDF,
     * archive, APK, document, audio, or standard MP4/MKV/WebM video) so HLS/DASH manifest
     * sniffing and URL-pattern interception do not misfire on it.
     */
    fun isDefiniteNonStreamFile(
        mimeType: String?,
        fileName: String?,
        contentDisposition: String? = null
    ): Boolean {
        if (isHlsMimeType(mimeType) || isDashMimeType(mimeType) || isMpegTsMimeType(mimeType)) {
            return false
        }
        return isDefiniteNonStreamMime(mimeType) || hasNonStreamExtension(fileName, contentDisposition)
    }

    private val DISGUISED_STREAM_IMAGE_EXTENSIONS = setOf(
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "ico", "avif", "heic", "heif", "tif", "tiff"
    )

    /**
     * Returns true when a response may be a disguised HLS/DASH manifest served under an image
     * MIME type or extension. Real binary images can never start with `#EXTM3U` or `<MPD`.
     */
    fun canSniffDisguisedManifest(
        mimeType: String?,
        fileName: String?,
        contentDisposition: String? = null
    ): Boolean {
        if (!isDefiniteNonStreamFile(mimeType, fileName, contentDisposition)) return true
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val isImageMime = normalized.isEmpty() || normalized.startsWith("image/")
        if (!isImageMime) return false
        val cdName = parseContentDispositionFileName(contentDisposition)
        val candidates = listOfNotNull(cdName, fileName)
        return candidates.all { candidate ->
            val clean = candidate.substringBefore('?').substringBefore('#').trim()
            val ext = clean.substringAfterLast('.', "").lowercase(Locale.US)
            ext.isEmpty() || ext in DISGUISED_STREAM_IMAGE_EXTENSIONS
        }
    }

    /**
     * Returns true when a response should not be byte-sniffed as raw MPEG-TS.
     * Excludes definite non-stream binaries as well as text/plain, XML, and scripts.
     */
    fun isNonMpegTsFile(
        mimeType: String?,
        fileName: String?,
        contentDisposition: String? = null
    ): Boolean {
        if (isMpegTsMimeType(mimeType)) return false
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (normalized.startsWith("text/") ||
            normalized.contains("typescript") ||
            normalized.contains("javascript") ||
            normalized.contains("json") ||
            normalized.contains("xml")
        ) {
            return true
        }
        return isDefiniteNonStreamMime(normalized) || hasNonStreamExtension(fileName, contentDisposition)
    }

    fun isMpegTsStream(url: String?, mimeType: String?): Boolean {
        val normalized = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (isMpegTsMimeType(normalized)) return true
        if (normalized.startsWith("text/") ||
            normalized.contains("typescript") ||
            normalized.contains("javascript") ||
            normalized.contains("json") ||
            normalized.contains("xml") ||
            isDefiniteNonStreamMime(normalized)
        ) {
            return false
        }
        return isMpegTsUrl(url)
    }

    fun isConvertibleStream(url: String?, mimeType: String?): Boolean =
        isHlsStream(url, mimeType) || isDashStream(url, mimeType) || isMpegTsStream(url, mimeType)

    fun ensureMp4FileName(rawFileName: String): String {
        val cleaned = sanitizeDownloadFileName(rawFileName).ifBlank { "video_${System.currentTimeMillis()}" }
        if (cleaned.endsWith(".mp4", ignoreCase = true)) return cleaned
        val dotIdx = cleaned.lastIndexOf('.')
        val stem = if (dotIdx > 0) cleaned.substring(0, dotIdx).trimEnd('.') else cleaned
        val finalStem = stem.ifBlank { "video_${System.currentTimeMillis()}" }
        return "$finalStem.mp4"
    }

    fun ensureM4aFileName(rawFileName: String): String {
        val cleaned = sanitizeDownloadFileName(rawFileName).ifBlank { "audio_${System.currentTimeMillis()}" }
        if (cleaned.endsWith(".m4a", ignoreCase = true)) return cleaned
        val dotIdx = cleaned.lastIndexOf('.')
        val stem = if (dotIdx > 0) cleaned.substring(0, dotIdx).trimEnd('.') else cleaned
        val finalStem = stem.ifBlank { "audio_${System.currentTimeMillis()}" }
        return "$finalStem.m4a"
    }

    fun guessSafeFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val effectiveMime = mimeType?.substringBefore(';')?.trim()
            ?: parseMimeFromDataUri(url)

        parseContentDispositionFileName(contentDisposition)?.let { dispName ->
            if (dispName.contains('.')) return dispName
            val ext = extensionForMimeType(effectiveMime)
            return if (!ext.isNullOrBlank()) "$dispName.$ext" else dispName
        }

        val lowerMime = effectiveMime?.lowercase(Locale.US).orEmpty()
        if (contentDisposition.isNullOrBlank() &&
            !url.startsWith("data:", ignoreCase = true) &&
            !url.startsWith("blob:", ignoreCase = true) &&
            (lowerMime.startsWith("text/") ||
                lowerMime.contains("typescript") ||
                lowerMime.contains("javascript") ||
                lowerMime.contains("json"))
        ) {
            val pathSegment = url.substringBefore('?').substringBefore('#')
                .substringAfterLast('/')
                .let { raw -> runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
                .let(::sanitizeDownloadFileName)
            if (pathSegment.endsWith(".ts", ignoreCase = true) ||
                pathSegment.endsWith(".mts", ignoreCase = true)
            ) {
                return pathSegment
            }
        }

        val guessed = runCatching {
            URLUtil.guessFileName(url, contentDisposition, effectiveMime)
        }.getOrNull().orEmpty()
        val cleaned = guessed.trim().replace(Regex("[\\\\/:*?\"<>|]"), "_")
        if (cleaned.isNotBlank() && cleaned != ".bin" && !cleaned.endsWith(".bin", ignoreCase = true)) {
            return cleaned
        }

        if (!url.startsWith("data:", ignoreCase = true) && !url.startsWith("blob:", ignoreCase = true)) {
            val pathSegment = url.substringBefore('?').substringBefore('#')
                .substringAfterLast('/')
                .let { raw -> runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
                .let(::sanitizeDownloadFileName)
            if (pathSegment.isNotBlank()) {
                if (pathSegment.contains('.')) return pathSegment
                val ext = extensionForMimeType(effectiveMime)
                return if (!ext.isNullOrBlank()) "$pathSegment.$ext" else "$pathSegment.bin"
            }
        }

        val ext = extensionForMimeType(effectiveMime)?.let { ".$it" } ?: ".bin"
        return "download_${System.currentTimeMillis()}$ext"
    }

    fun guessStreamSafeFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?,
        preferredTitle: String? = null
    ): String {
        val cleanPreferred = preferredTitle?.trim()
            ?.takeIf { candidate ->
                val lower = candidate.lowercase(Locale.US)
                candidate.isNotBlank() &&
                    lower !in GENERIC_MEDIA_TITLES &&
                    !lower.startsWith("http://") &&
                    !lower.startsWith("https://") &&
                    !lower.startsWith("stream from ") &&
                    !lower.startsWith("video from ") &&
                    !lower.startsWith("audio from ")
            }
            ?.let(::sanitizeDownloadFileName)
            ?.takeIf { it.isNotBlank() }

        if (isConvertibleStream(url, mimeType)) {
            val streamPathBase = url.substringBefore('?').substringBefore('#')
                .substringAfterLast('/')
                .let { raw -> runCatching { URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw) }
                .trim()
                .substringBeforeLast('.')
                .let(::sanitizeDownloadFileName)
                .takeIf { it.isNotBlank() && it != "/" }
            val safeFallback = guessSafeFileName(url, contentDisposition, mimeType)
            val useStreamPath = streamPathBase != null &&
                (safeFallback.startsWith("download_") || safeFallback.endsWith(".bin", ignoreCase = true))
            val base = cleanPreferred ?: if (useStreamPath) streamPathBase!! else safeFallback
            return ensureMp4FileName(base)
        }
        return if (cleanPreferred != null && !cleanPreferred.contains('.')) {
            val ext = extensionForMimeType(mimeType) ?: extractDownloadExtension(
                url.substringBefore('?').substringBefore('#')
            ).takeIf { it.isNotBlank() }
            if (!ext.isNullOrBlank()) "$cleanPreferred.$ext" else guessSafeFileName(url, contentDisposition, mimeType)
        } else {
            guessSafeFileName(url, contentDisposition, mimeType)
        }
    }

    fun resolveMimeType(urlOrName: String, rawMime: String?): String {
        val trimmed = rawMime?.substringBefore(';')?.trim()?.takeIf { it.isNotBlank() }
        if (trimmed != null && trimmed != "application/octet-stream" && trimmed != "*/*") {
            return trimmed
        }
        parseMimeFromDataUri(urlOrName)?.let { return it }
        val ext = extractDownloadExtension(urlOrName.substringBefore('?').substringBefore('#'))
        val fromExtra = if (ext.isNotBlank()) EXTRA_EXT_TO_MIME[ext] else null
        if (fromExtra != null) return fromExtra
        val singleExt = urlOrName.substringBefore('?').substringBefore('#')
            .substringAfterLast('.', "")
            .lowercase(Locale.US)
        val fromMap = if (singleExt.isNotBlank()) {
            runCatching { MimeTypeMap.getSingleton().getMimeTypeFromExtension(singleExt) }.getOrNull()
        } else {
            null
        }
        return fromMap ?: trimmed ?: "*/*"
    }

    fun deduplicateFileName(
        baseName: String,
        dir: File,
        partFileProvider: (File, String) -> File,
        reservedFileNames: Set<String> = emptySet()
    ): String {
        var candidate = baseName
        fun isTaken(name: String): Boolean =
            File(dir, name).exists() || partFileProvider(dir, name).exists() || name in reservedFileNames
        if (!isTaken(candidate)) return candidate
        val dotIdx = baseName.lastIndexOf('.')
        val stem = if (dotIdx > 0) baseName.substring(0, dotIdx) else baseName
        val suffix = if (dotIdx > 0) baseName.substring(dotIdx) else ""
        var index = 1
        while (isTaken(candidate) && index < 1000) {
            candidate = "$stem ($index)$suffix"
            index++
        }
        return candidate
    }

    fun mapDownloadErrorReason(reason: Int): String = when (reason) {
        DownloadManager.ERROR_CANNOT_RESUME -> "Cannot resume download"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "Storage unavailable"
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "File already exists"
        DownloadManager.ERROR_FILE_ERROR -> "File write error"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "Network data error"
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "Insufficient storage"
        DownloadManager.ERROR_TOO_MANY_REDIRECTS -> "Too many redirects"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "Server rejected download"
        else -> if (reason in 400..599) "HTTP $reason" else "Download interrupted"
    }

    fun mapPausedReason(reason: Int): String = when (reason) {
        DownloadManager.PAUSED_QUEUED_FOR_WIFI -> "Waiting for Wi-Fi"
        DownloadManager.PAUSED_WAITING_FOR_NETWORK -> "Waiting for network"
        DownloadManager.PAUSED_WAITING_TO_RETRY -> "Retrying..."
        else -> "Paused"
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.1f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
            else -> "$bytes B"
        }
    }

    const val TEN_GB_BYTES = 10L * 1024L * 1024L * 1024L

    fun formatSummaryBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        val gb = mb / 1024.0
        return if (bytes < TEN_GB_BYTES) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.1f GB", gb)
        }
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB/s", mb)
        } else {
            String.format(Locale.US, "%.0f KB/s", kb)
        }
    }
}
