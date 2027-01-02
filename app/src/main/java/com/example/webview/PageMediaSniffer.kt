package com.example.webview

import android.net.Uri
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.downloads.BrowserDownloadManager
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.InetAddress
import java.util.Collections
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class SniffedMediaKind(val label: String) {
    VIDEO("Video"),
    AUDIO("Audio"),
    STREAM("Stream")
}

data class SniffedMediaItem(
    val url: String,
    val title: String,
    val kind: SniffedMediaKind,
    val mimeHint: String? = null,
    val isLiveStream: Boolean = false,
    val sizeBytes: Long? = null,
    val qualityLabel: String? = null,
    val audioLanguage: String? = null,
    val isMetadataLoading: Boolean = false,
    val refererUrl: String? = null,
    val isMseBlob: Boolean = false,
    val isVariantPlaylist: Boolean = false,
    val thumbnailUrl: String? = null,
    val isDrmProtected: Boolean = false,
    val estimatedSizeBytes: Long? = null,
    val durationSeconds: Double = 0.0,
    val availableQualities: List<String> = emptyList(),
    val detectedAtMs: Long = 0L,
    val isPlaying: Boolean = false,
    val hasManifestMetadata: Boolean = false,
    val codecHint: String? = null,
    val bitrateBps: Long? = null,
    val audioDetails: String? = null,
    val frameRate: Double = 0.0,
    val formatLabel: String? = null
)

data class ParsedStreamManifestMetadata(
    val qualityLabel: String? = null,
    val audioLanguage: String? = null,
    val sizeBytes: Long? = null,
    val isDrmProtected: Boolean = false,
    val isLive: Boolean = false,
    val durationSeconds: Double = 0.0,
    val availableQualities: List<String> = emptyList(),
    val isMediaPlaylistOnly: Boolean = false,
    val bestBandwidthBps: Long = 0L,
    val audioBandwidthBps: Long = 0L,
    val codecHint: String? = null,
    val audioDetails: String? = null,
    val frameRate: Double = 0.0,
    val formatLabel: String? = null,
    val audioTrackCount: Int = 0,
    val firstVariantUrl: String? = null
)

data class MediaFilterConfig(
    val enabled: Boolean = false,
    val minDurationSeconds: Int = PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC,
    val minSizeBytes: Long = PageMediaSniffer.DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES,
    val maxQualityHeight: Int = PageMediaSniffer.DEFAULT_MEDIA_FILTER_MAX_QUALITY_P
)

object PageMediaSniffer {
    const val MIN_VISIBLE_MEDIA_SIZE_BYTES = 1024L * 1024L

    val TIME_FILTER_OPTIONS_SECONDS: List<Int> = listOf(
        15, 30, 45, 60, 120, 180, 300, 600, 900, 1200
    )
    val SIZE_FILTER_OPTIONS_BYTES: List<Long> = listOf(
        500L * 1024L,
        1L * 1024L * 1024L,
        2L * 1024L * 1024L,
        3L * 1024L * 1024L,
        5L * 1024L * 1024L,
        10L * 1024L * 1024L,
        15L * 1024L * 1024L,
        20L * 1024L * 1024L,
        30L * 1024L * 1024L,
        40L * 1024L * 1024L
    )
    val QUALITY_LIMIT_OPTIONS: List<Int> = listOf(240, 360, 480, 560, 720, 1080)

    const val DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC = 60
    const val DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES = 1L * 1024L * 1024L
    const val DEFAULT_MEDIA_FILTER_MAX_QUALITY_P = 1080

    private val FILTER_P_RES_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(\d{3,4})p(?:[^a-z0-9]|$)""")

    fun sanitizeMediaFilterMinDurationSec(value: Int): Int =
        if (value in TIME_FILTER_OPTIONS_SECONDS) value else DEFAULT_MEDIA_FILTER_MIN_DURATION_SEC

    fun sanitizeMediaFilterMinSizeBytes(value: Long): Long =
        if (value in SIZE_FILTER_OPTIONS_BYTES) value else DEFAULT_MEDIA_FILTER_MIN_SIZE_BYTES

    fun sanitizeMediaFilterMaxQualityP(value: Int): Int =
        if (value in QUALITY_LIMIT_OPTIONS) value else DEFAULT_MEDIA_FILTER_MAX_QUALITY_P

    fun formatTimeFilterLabel(seconds: Int): String = when {
        seconds < 60 -> "$seconds sec"
        seconds % 60 == 0 -> "${seconds / 60} min"
        else -> "${seconds}s"
    }

    fun formatSizeFilterLabel(bytes: Long): String = when {
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> "${bytes / (1024L * 1024L)} MB"
    }

    fun formatQualityLimitLabel(heightP: Int): String = "${heightP}p"

    fun formatMediaFilterSummary(filter: MediaFilterConfig): String =
        "Filter: ≥${formatTimeFilterLabel(filter.minDurationSeconds)} • ≥${formatSizeFilterLabel(filter.minSizeBytes)} • ≤${formatQualityLimitLabel(filter.maxQualityHeight)}"

    fun minVisibleBytesForFilter(filter: MediaFilterConfig): Long =
        if (filter.enabled) minOf(MIN_VISIBLE_MEDIA_SIZE_BYTES, filter.minSizeBytes) else MIN_VISIBLE_MEDIA_SIZE_BYTES

    fun isBelowMinVisibleSize(
        item: SniffedMediaItem,
        minBytes: Long = MIN_VISIBLE_MEDIA_SIZE_BYTES
    ): Boolean {
        val knownSize = item.sizeBytes?.takeIf { it > 0L }
            ?: item.estimatedSizeBytes?.takeIf { it > 0L }
            ?: return false
        return knownSize < minBytes
    }

    fun parseQualityHeight(label: String?): Int {
        val text = label?.trim().orEmpty()
        if (text.isEmpty()) return 0
        DIMENSIONS_REGEX.find(text)?.let { match ->
            val w = match.groupValues[1].toIntOrNull() ?: 0
            val h = match.groupValues[2].toIntOrNull() ?: 0
            if (w >= 100 && h >= 100) return minOf(w, h)
        }
        FILTER_P_RES_REGEX.find(text)?.let { match ->
            val p = match.groupValues[1].toIntOrNull() ?: 0
            if (p in 100..4320) return p
        }
        KEYWORD_RES_REGEX.find(text)?.let { match ->
            return when (match.groupValues[1].lowercase(Locale.US).replace(" ", "")) {
                "8k" -> 4320
                "4k", "uhd" -> 2160
                "qhd", "2k" -> 1440
                "fullhd", "fhd" -> 1080
                "hd" -> 720
                "sd" -> 480
                else -> 0
            }
        }
        return 0
    }

    fun matchesMediaFilter(item: SniffedMediaItem, filter: MediaFilterConfig): Boolean {
        if (!filter.enabled) return !isBelowMinVisibleSize(item)

        val isLive = item.hasManifestMetadata && item.isLiveStream
        if (!isLive && item.durationSeconds > 0.0 && item.durationSeconds < filter.minDurationSeconds.toDouble()) {
            return false
        }

        if (isBelowMinVisibleSize(item, filter.minSizeBytes)) {
            return false
        }

        if (item.kind != SniffedMediaKind.AUDIO) {
            if (item.availableQualities.isNotEmpty()) {
                val knownHeights = item.availableQualities.map { parseQualityHeight(it) }.filter { it > 0 }
                if (knownHeights.isNotEmpty() && knownHeights.none { it <= filter.maxQualityHeight }) {
                    return false
                }
            } else {
                val h = parseQualityHeight(item.qualityLabel)
                if (h > 0 && h > filter.maxQualityHeight) {
                    return false
                }
            }
        }
        return true
    }

    fun applyQualityLimitToItem(item: SniffedMediaItem, filter: MediaFilterConfig): SniffedMediaItem {
        if (!filter.enabled || item.kind == SniffedMediaKind.AUDIO || item.availableQualities.isEmpty()) {
            return item
        }
        val filteredQuals = item.availableQualities.filter { q ->
            val h = parseQualityHeight(q)
            h <= 0 || h <= filter.maxQualityHeight
        }
        if (filteredQuals.isEmpty() || filteredQuals.size == item.availableQualities.size) {
            return item
        }
        val currentH = parseQualityHeight(item.qualityLabel)
        val nextQualityLabel = if (currentH > filter.maxQualityHeight) {
            filteredQuals.firstOrNull()
        } else {
            item.qualityLabel
        }
        return item.copy(
            availableQualities = filteredQuals,
            qualityLabel = nextQualityLabel
        )
    }

    fun filterStreamQualityOptions(
        options: List<com.example.model.StreamQualityOption>,
        filter: MediaFilterConfig
    ): List<com.example.model.StreamQualityOption> {
        if (!filter.enabled) return options
        return options.filter { opt ->
            if (opt.isAudioOnly) {
                true
            } else {
                val h = if (opt.height > 0) opt.height else parseQualityHeight(opt.label)
                h <= 0 || h <= filter.maxQualityHeight
            }
        }
    }

    private val GENERIC_MEDIA_TITLES = setOf(
        "video", "audio", "stream", "media", "hls stream", "dash stream",
        "hls", "dash", "playlist", "master", "index", "manifest", "chunklist",
        "videoplayback", "player", "video player", "html5 video", "media player",
        "embed", "embedded", "embedded video", "iframe", "play", "play video",
        "pause", "watch", "watch video", "loading", "untitled", "no title",
        "unknown", "default", "error", "404", "not found", "just a moment",
        "cloudflare", "download", "click to play", "fullscreen", "mute",
        "unmute", "live", "source", "file", "prog_index", "mono", "muxed",
        "blob", "seg", "segment", "chunk", "init", "hd", "sd", "fhd", "uhd",
        "auto", "1080p", "720p", "560p", "540p", "480p", "360p", "240p",
        "144p", "4k", "2k", "youtube", "vimeo", "dailymotion", "twitch",
        "embed player", "embedded player", "video embed", "audio player",
        "online player", "web player", "jw player", "stream player",
        "live stream", "iframe player", "please wait", "buffering",
        "no video", "media not found", "watch online"
    )
    private val GENERIC_CHROME_WORDS = setOf(
        "video", "audio", "media", "stream", "player", "embed", "embedded",
        "html5", "iframe", "hls", "dash", "playlist", "master", "index",
        "manifest", "live", "play", "loading", "untitled", "unknown", "default"
    )
    private val HEX_OR_UUID_ONLY_REGEX = Regex(
        """^(?:[0-9a-f]{16,}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9_\-.]{5,})$""",
        RegexOption.IGNORE_CASE
    )
    private val NOTIFICATION_PREFIX_REGEX = Regex("""^(?:\(\d+\)|\[\d+\])\s+""")
    private val PLATFORM_SUFFIX_REGEX = Regex(
        """\s*(?:[-–—|•·])\s*(?:YouTube(?:\s+Music)?|Vimeo|Dailymotion|Twitch|TikTok|SoundCloud|Streamable|Facebook|Instagram|Reddit|Twitter|X|Bilibili)\s*$""",
        RegexOption.IGNORE_CASE
    )
    private val HTML_ENTITY_NUM_REGEX = Regex("""&#(x?[0-9a-fA-F]+);""")
    private val INVISIBLE_CHARS_REGEX = Regex("""[\u200B-\u200F\u202A-\u202E\uFEFF]""")
    private val MEDIA_EXT_SUFFIX_REGEX = Regex(
        """\.(?:m3u8?|mpd|mp4|webm|mkv|m4v|mov|avi|flv|3gp|mp3|m4a|aac|opus|flac|ogg|wav|weba)$""",
        RegexOption.IGNORE_CASE
    )
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun decodeHtmlEntities(raw: String): String {
        if (!raw.contains('&')) return raw
        var out = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&hellip;", "...")
            .replace("&rsquo;", "'")
            .replace("&lsquo;", "'")
            .replace("&rdquo;", "\"")
            .replace("&ldquo;", "\"")
        out = HTML_ENTITY_NUM_REGEX.replace(out) { m ->
            val token = m.groupValues[1]
            val code = if (token.startsWith("x", ignoreCase = true)) {
                token.substring(1).toIntOrNull(16)
            } else {
                token.toIntOrNull(10)
            }
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
        return out
    }

    fun cleanMediaTitle(raw: String?, pageUrl: String? = null): String? {
        if (raw.isNullOrBlank()) return null
        var text = INVISIBLE_CHARS_REGEX.replace(raw, "")
        text = decodeHtmlEntities(text)
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        if (text.isEmpty()) return null
        val rawLower = text.lowercase(Locale.ROOT)
        if (rawLower.startsWith("http://") ||
            rawLower.startsWith("https://") ||
            rawLower.startsWith("blob:") ||
            rawLower.startsWith("about:") ||
            rawLower.startsWith("stream from ") ||
            rawLower.startsWith("video from ") ||
            rawLower.startsWith("audio from ")
        ) {
            return null
        }

        text = NOTIFICATION_PREFIX_REGEX.replaceFirst(text, "").trim()
        // Strip known platform suffix at the end only (never removes episode titles like "Show - Ep 1").
        val withoutPlatform = PLATFORM_SUFFIX_REGEX.replaceFirst(text, "").trim()
        if (withoutPlatform.length >= 3) text = withoutPlatform

        // Strip trailing hostname suffix if it matches the page host (e.g. "My Video - example.com").
        val pageHost = runCatching { pageUrl?.let { Uri.parse(it).host } }.getOrNull()
            ?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")
            ?.removePrefix("m.")
        if (!pageHost.isNullOrBlank()) {
            val hostStem = pageHost.substringBefore('.').takeIf { it.length >= 3 }
            val sepIdx = maxOf(
                text.lastIndexOf(" - "),
                text.lastIndexOf(" – "),
                text.lastIndexOf(" — "),
                text.lastIndexOf(" | ")
            )
            if (sepIdx >= 3) {
                val tail = text.substring(sepIdx + 3).trim().lowercase(Locale.ROOT)
                    .removePrefix("www.")
                if (tail == pageHost || (hostStem != null && tail == hostStem)) {
                    text = text.substring(0, sepIdx).trim()
                }
            }
        }

        text = text.trim(' ', '-', '–', '—', '|', '•', '·', ':', '_')
        // Strip trailing media file extension if the entire title looks like a filename.
        if (!text.contains(' ') && MEDIA_EXT_SUFFIX_REGEX.containsMatchIn(text)) {
            text = MEDIA_EXT_SUFFIX_REGEX.replace(text, "").trim()
        }
        val normalizedCheck = text.trimEnd('.', '…').trim().lowercase(Locale.ROOT)
        if (normalizedCheck.isEmpty() ||
            normalizedCheck in GENERIC_MEDIA_TITLES ||
            HEX_OR_UUID_ONLY_REGEX.matches(normalizedCheck)
        ) {
            return null
        }
        val words = normalizedCheck.split(' ').filter { it.isNotBlank() }
        if (words.size in 1..3 && words.all { it in GENERIC_CHROME_WORDS }) {
            return null
        }
        if (!pageHost.isNullOrBlank() && normalizedCheck == pageHost) {
            return null
        }
        if (text.length > 180) {
            val cut = text.substring(0, 180)
            val spaceIdx = cut.lastIndexOf(' ')
            text = (if (spaceIdx >= 100) cut.substring(0, spaceIdx) else cut).trim()
        }
        return text.takeIf { it.isNotBlank() }
    }

    private fun extractReadableFileNameTitle(uri: Uri?): String? {
        val rawSeg = uri?.lastPathSegment?.trim().orEmpty()
        if (rawSeg.isEmpty() || rawSeg == "/") return null
        val decoded = runCatching { Uri.decode(rawSeg) }.getOrDefault(rawSeg).trim()
        val stem = decoded.substringBeforeLast('.').trim()
            .takeIf { it.isNotBlank() }
            ?: decoded
        val humanized = stem
            .replace('_', ' ')
            .replace('+', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '-', '.', '_')
        return cleanMediaTitle(humanized)
    }

    fun mediaTitleQualityScore(raw: String?, mediaUrl: String? = null, pageUrl: String? = null): Int {
        val cleaned = cleanMediaTitle(raw, pageUrl) ?: return 0
        val urlStem = runCatching {
            mediaUrl?.let { Uri.parse(it).lastPathSegment }
                ?.let { runCatching { Uri.decode(it) }.getOrDefault(it) }
                ?.substringBeforeLast('.')
                ?.replace('_', ' ')
                ?.replace('+', ' ')
                ?.trim()
                ?.lowercase(Locale.ROOT)
        }.getOrNull()
        val cleanedLower = cleaned.lowercase(Locale.ROOT)
        if (!urlStem.isNullOrBlank() && cleanedLower == urlStem) {
            return if (cleaned.length <= 3) 10 else 25
        }
        val hasSpaces = cleaned.contains(' ')
        if (cleaned.length <= 2) return 15
        if (cleaned.length <= 5 && !hasSpaces) return 30
        return 50 + minOf(cleaned.length, 60) + (if (hasSpaces) 20 else 0)
    }

    fun pickBestMediaTitle(
        existing: String?,
        candidate: String?,
        mediaUrl: String? = null,
        pageUrl: String? = null
    ): String {
        val existingClean = cleanMediaTitle(existing, pageUrl)
        val candidateClean = cleanMediaTitle(candidate, pageUrl)
        if (existingClean == null && candidateClean == null) {
            return existing?.trim()?.takeIf { it.isNotBlank() && it != mediaUrl }
                ?: candidate?.trim()?.takeIf { it.isNotBlank() && it != mediaUrl }
                ?: ""
        }
        if (existingClean == null) return candidateClean.orEmpty()
        if (candidateClean == null) return existingClean
        val existingScore = mediaTitleQualityScore(existingClean, mediaUrl, pageUrl)
        val candidateScore = mediaTitleQualityScore(candidateClean, mediaUrl, pageUrl)
        return if (candidateScore > existingScore) candidateClean else existingClean
    }

    fun resolveBestMediaTitle(
        item: SniffedMediaItem,
        pageTitle: String?,
        pageUrl: String? = null
    ): String {
        val best = pickBestMediaTitle(
            existing = item.title,
            candidate = pageTitle,
            mediaUrl = item.url,
            pageUrl = pageUrl ?: item.refererUrl
        )
        if (best.isNotBlank()) return best
        return item.title.takeIf { it.isNotBlank() }
            ?: cleanMediaTitle(pageTitle, pageUrl)
            ?: "${item.kind.label} file"
    }

    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "3gp", "avi", "flv")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "weba")
    private val STREAM_EXTENSIONS = setOf("m3u8", "mpd", "m3u")
    private val STATIC_NON_MEDIA_EXTENSIONS = setOf(
        "js", "mjs", "css", "html", "htm", "png", "jpg", "jpeg", "gif", "webp",
        "svg", "ico", "woff", "woff2", "ttf", "eot", "map", "xml", "pdf",
        "vtt", "srt", "ass", "ssa", "ttml", "key"
    )
    private val SUBTITLE_OR_KEY_EXTENSIONS = setOf("vtt", "srt", "ass", "ssa", "ttml", "key")

    private val IGNORED_SEGMENT_PREFIXES = listOf("seg-", "seg_", "chunk-", "chunk_", "frag-", "frag_", "init-", "init_")
    private val AD_OR_BEACON_TOKENS = listOf(
        "doubleclick",
        "googlesyndication",
        "pagead",
        "/ads/",
        "adservice",
        "analytics",
        "pixel.",
        "popads",
        "popcash",
        "exoclick",
        "adsterra",
        "acscdn",
        "cloudflareinsights",
        "/beacon"
    )

    private val ALL_MEDIA_EXTENSIONS = VIDEO_EXTENSIONS + AUDIO_EXTENSIONS + STREAM_EXTENSIONS

    private val DIMENSIONS_REGEX = Regex("""(?i)\b(\d{3,4})\s*[x×]\s*(\d{3,4})\b""")
    private val P_RES_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(4320|2160|1440|1080|720|540|480|360|240|144)p(?:[^a-z0-9]|$)""")
    private val KEYWORD_RES_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(8k|4k|uhd|qhd|2k|full\s*hd|fhd|hd|sd)(?:[^a-z0-9]|$)""")
    private val AUDIO_KBPS_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(\d{2,4})\s*k(?:bps)?(?:[^a-z0-9]|$)""")
    private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)
    private val HLS_BANDWIDTH_REGEX = Regex("""(?:AVERAGE-)?BANDWIDTH=(\d+)""")
    private val HLS_RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""")
    private val HLS_EXTINF_REGEX = Regex("""#EXTINF:([0-9]+(?:\.[0-9]+)?)""")
    private val HLS_ATTR_REGEX = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|([^,\r\n]*))""")
    private val MPD_ATTR_REGEX = Regex("""(\w+)\s*=\s*"([^"]*)"""")
    private val MPD_PATH_HINT_REGEX = Regex("""(?i)\.mpd(?:$|[?&#/])""")
    private val M3U8_PATH_HINT_REGEX = Regex("""(?i)\.m3u8?(?:$|[?&#/])""")
    private val ISO_DURATION_REGEX = Regex("""PT(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?""", RegexOption.IGNORE_CASE)
    private val MPD_DURATION_ATTR_REGEX = Regex("""mediaPresentationDuration\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
    private val MPD_TYPE_DYNAMIC_REGEX = Regex("""\btype\s*=\s*"dynamic"""", RegexOption.IGNORE_CASE)
    private val DRM_KEYFORMAT_REGEX = Regex("""(?i)(?:widevine|playready|fairplay|edef8ba9-79d6-4ace-a3c8-27dcd51d21ed|9a04f079-9840-4286-ab92-e65be0885f95|skd://)""")
    private const val FAILED_PROBE_TTL_MS = 60_000L

    private val LANGUAGE_CODE_MAP = mapOf(
        "en" to "English",
        "eng" to "English",
        "english" to "English",
        "hi" to "Hindi",
        "hin" to "Hindi",
        "hindi" to "Hindi",
        "ja" to "Japanese",
        "jp" to "Japanese",
        "jpn" to "Japanese",
        "japanese" to "Japanese",
        "ko" to "Korean",
        "kor" to "Korean",
        "korean" to "Korean",
        "es" to "Spanish",
        "spa" to "Spanish",
        "spanish" to "Spanish",
        "fr" to "French",
        "fra" to "French",
        "fre" to "French",
        "french" to "French",
        "de" to "German",
        "deu" to "German",
        "ger" to "German",
        "german" to "German",
        "ta" to "Tamil",
        "tam" to "Tamil",
        "tamil" to "Tamil",
        "te" to "Telugu",
        "tel" to "Telugu",
        "telugu" to "Telugu",
        "ml" to "Malayalam",
        "mal" to "Malayalam",
        "malayalam" to "Malayalam",
        "kn" to "Kannada",
        "kan" to "Kannada",
        "kannada" to "Kannada",
        "bn" to "Bengali",
        "ben" to "Bengali",
        "bengali" to "Bengali",
        "bangla" to "Bengali",
        "pa" to "Punjabi",
        "pan" to "Punjabi",
        "punjabi" to "Punjabi",
        "mr" to "Marathi",
        "mar" to "Marathi",
        "marathi" to "Marathi",
        "gu" to "Gujarati",
        "guj" to "Gujarati",
        "gujarati" to "Gujarati",
        "ur" to "Urdu",
        "urd" to "Urdu",
        "urdu" to "Urdu",
        "bho" to "Bhojpuri",
        "bhojpuri" to "Bhojpuri",
        "or" to "Odia",
        "ori" to "Odia",
        "odia" to "Odia",
        "oriya" to "Odia",
        "as" to "Assamese",
        "asm" to "Assamese",
        "assamese" to "Assamese",
        "ar" to "Arabic",
        "ara" to "Arabic",
        "arabic" to "Arabic",
        "ru" to "Russian",
        "rus" to "Russian",
        "russian" to "Russian",
        "pt" to "Portuguese",
        "por" to "Portuguese",
        "portuguese" to "Portuguese",
        "it" to "Italian",
        "ita" to "Italian",
        "italian" to "Italian",
        "tr" to "Turkish",
        "tur" to "Turkish",
        "turkish" to "Turkish",
        "id" to "Indonesian",
        "ind" to "Indonesian",
        "indonesian" to "Indonesian",
        "th" to "Thai",
        "tha" to "Thai",
        "thai" to "Thai",
        "vi" to "Vietnamese",
        "vie" to "Vietnamese",
        "vietnamese" to "Vietnamese",
        "pl" to "Polish",
        "pol" to "Polish",
        "polish" to "Polish",
        "nl" to "Dutch",
        "nld" to "Dutch",
        "dut" to "Dutch",
        "dutch" to "Dutch",
        "sv" to "Swedish",
        "swe" to "Swedish",
        "swedish" to "Swedish",
        "zh" to "Chinese",
        "zho" to "Chinese",
        "chi" to "Chinese",
        "chinese" to "Chinese",
        "zh-hans" to "Chinese (Simplified)",
        "zh-cn" to "Chinese (Simplified)",
        "zh-sg" to "Chinese (Simplified)",
        "zh-hant" to "Chinese (Traditional)",
        "zh-tw" to "Chinese (Traditional)",
        "zh-hk" to "Chinese (Traditional)",
        "pt-br" to "Portuguese (BR)",
        "pt-pt" to "Portuguese (PT)",
        "es-419" to "Spanish (Latin America)",
        "es-mx" to "Spanish (MX)",
        "es-es" to "Spanish (ES)",
        "fr-ca" to "French (CA)",
        "en-gb" to "English (UK)",
        "en-us" to "English (US)",
        "en-in" to "English (IN)",
        "fa" to "Persian",
        "fas" to "Persian",
        "per" to "Persian",
        "persian" to "Persian",
        "farsi" to "Persian",
        "uk" to "Ukrainian",
        "ukr" to "Ukrainian",
        "ukrainian" to "Ukrainian",
        "he" to "Hebrew",
        "heb" to "Hebrew",
        "iw" to "Hebrew",
        "hebrew" to "Hebrew",
        "el" to "Greek",
        "ell" to "Greek",
        "gre" to "Greek",
        "greek" to "Greek",
        "ro" to "Romanian",
        "ron" to "Romanian",
        "rum" to "Romanian",
        "romanian" to "Romanian",
        "hu" to "Hungarian",
        "hun" to "Hungarian",
        "hungarian" to "Hungarian",
        "cs" to "Czech",
        "ces" to "Czech",
        "cze" to "Czech",
        "czech" to "Czech",
        "da" to "Danish",
        "dan" to "Danish",
        "danish" to "Danish",
        "fi" to "Finnish",
        "fin" to "Finnish",
        "finnish" to "Finnish",
        "no" to "Norwegian",
        "nb" to "Norwegian",
        "nn" to "Norwegian",
        "nor" to "Norwegian",
        "norwegian" to "Norwegian",
        "ms" to "Malay",
        "msa" to "Malay",
        "may" to "Malay",
        "malay" to "Malay",
        "tl" to "Tagalog",
        "fil" to "Filipino",
        "filipino" to "Filipino",
        "tagalog" to "Tagalog",
        "sw" to "Swahili",
        "swa" to "Swahili",
        "swahili" to "Swahili",
        "ne" to "Nepali",
        "nep" to "Nepali",
        "nepali" to "Nepali",
        "si" to "Sinhala",
        "sin" to "Sinhala",
        "sinhala" to "Sinhala",
        "my" to "Burmese",
        "mya" to "Burmese",
        "bur" to "Burmese",
        "burmese" to "Burmese",
        "km" to "Khmer",
        "khm" to "Khmer",
        "khmer" to "Khmer",
        "lo" to "Lao",
        "lao" to "Lao",
        "mandarin" to "Mandarin",
        "cantonese" to "Cantonese",
        "dual" to "Dual Audio",
        "dual-audio" to "Dual Audio",
        "dualaudio" to "Dual Audio",
        "multi" to "Multi Audio",
        "multi-audio" to "Multi Audio",
        "multiaudio" to "Multi Audio"
    )

    private val LONG_LANGUAGE_WORDS = listOf(
        "dual audio", "dual-audio", "multi audio", "multi-audio",
        "english", "hindi", "japanese", "korean", "spanish", "french",
        "german", "tamil", "telugu", "malayalam", "kannada", "bengali",
        "bangla", "punjabi", "marathi", "gujarati", "urdu", "bhojpuri",
        "odia", "oriya", "assamese", "arabic", "russian", "portuguese",
        "italian", "turkish", "indonesian", "thai", "vietnamese", "polish",
        "dutch", "swedish", "chinese", "mandarin", "cantonese", "persian",
        "farsi", "ukrainian", "hebrew", "greek", "romanian", "hungarian",
        "czech", "danish", "finnish", "norwegian", "malay", "filipino",
        "tagalog", "swahili", "nepali", "sinhala", "burmese", "khmer"
    )

    private val LANGUAGE_WORD_REGEXES = LONG_LANGUAGE_WORDS.map { word ->
        word to Regex("""(?:^|[^a-z])${Regex.escape(word)}(?:[^a-z]|$)""")
    }

    private val GENERIC_AUDIO_LABELS = setOf("Dual Audio", "Multi Audio")

    private val metadataCache: MutableMap<String, SniffedMediaItem> = Collections.synchronizedMap(
        object : LinkedHashMap<String, SniffedMediaItem>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SniffedMediaItem>?): Boolean {
                return size > 120
            }
        }
    )

    private val failedProbeTimestamps = ConcurrentHashMap<String, Long>()
    private val completedProbeUrls = ConcurrentHashMap.newKeySet<String>()

    private data class CookieOriginTag(val domain: String)

    private val probeClient: OkHttpClient by lazy {
        BrowserDownloadManager.defaultHttpClient().newBuilder()
            .connectTimeout(5000L, TimeUnit.MILLISECONDS)
            .readTimeout(5000L, TimeUnit.MILLISECONDS)
            .writeTimeout(5000L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .dns(WebViewDnsResolver.okHttpDns)
            .addNetworkInterceptor { chain ->
                val request = chain.request()
                val cookieTag = request.tag(CookieOriginTag::class.java)
                val sanitized = if (cookieTag != null && request.header("Cookie") != null) {
                    val reqDomain = normalizeSiteDomain(request.url.host)
                    if (reqDomain != cookieTag.domain && !reqDomain.endsWith(".${cookieTag.domain}")) {
                        request.newBuilder().removeHeader("Cookie").build()
                    } else {
                        request
                    }
                } else {
                    request
                }
                chain.proceed(sanitized)
            }
            .build()
    }

    fun isProbeRecentlyFailed(url: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val clean = url.trim()
        val failedAt = failedProbeTimestamps[clean] ?: return false
        return if (nowMs - failedAt < FAILED_PROBE_TTL_MS) {
            true
        } else {
            failedProbeTimestamps.remove(clean)
            false
        }
    }

    fun recordProbeFailure(url: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = url.trim()
        if (clean.isBlank()) return
        if (failedProbeTimestamps.size > 200) {
            val cutoff = nowMs - FAILED_PROBE_TTL_MS
            failedProbeTimestamps.entries.removeIf { it.value < cutoff }
        }
        failedProbeTimestamps[clean] = nowMs
    }

    fun clearFailedProbeCache() {
        failedProbeTimestamps.clear()
        completedProbeUrls.clear()
    }

    fun isBlockedByContentBlocker(url: String, pageUrl: String?): Boolean {
        val lowerUrl = url.lowercase(Locale.ROOT)
        if (AD_OR_BEACON_TOKENS.any { lowerUrl.contains(it) }) return true
        val effectivePage = pageUrl?.takeIf { it.isNotBlank() } ?: return false
        return runCatching {
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = url,
                pageUrl = effectivePage,
                resourceType = BlockerResourceType.OTHER
            ) != null
        }.getOrDefault(false)
    }

    fun sameSiteCookieAllowed(targetUrl: String, sourceUrl: String?): Boolean {
        val targetDomain = normalizeSiteDomain(targetUrl)
        val sourceDomain = normalizeSiteDomain(sourceUrl)
        if (targetDomain.isBlank() || sourceDomain.isBlank()) return false
        return targetDomain == sourceDomain ||
            targetDomain.endsWith(".$sourceDomain") ||
            sourceDomain.endsWith(".$targetDomain")
    }

    private fun extractParentPathKey(rawUrl: String): String? {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val path = uri.path.orEmpty()
        val lastSlash = path.lastIndexOf('/')
        val parentDir = if (lastSlash > 0) path.substring(0, lastSlash) else ""
        return "$host|$parentDir"
    }

    private fun isSameOrChildParentKey(candidateKey: String?, masterKey: String): Boolean {
        if (candidateKey == null) return false
        if (candidateKey == masterKey) return true
        val candHost = candidateKey.substringBefore('|')
        val masterHost = masterKey.substringBefore('|')
        if (candHost != masterHost) return false
        val candDir = candidateKey.substringAfter('|', "")
        val masterDir = masterKey.substringAfter('|', "")
        // Only treat subdirectories as variants when master is inside a non-root directory
        return masterDir.length > 1 && candDir.startsWith("$masterDir/")
    }

    private val MASTER_PLAYLIST_URL_REGEX = Regex(
        """(?i)(?:^|[/_-])(?:master|playlist|manifest)\.(?:m3u8?|txt|ico)(?:$|[?#])"""
    )

    private val VARIANT_PLAYLIST_URL_REGEX = Regex(
        """(?i)(?:(?:^|[/_-])(?:index[-_]?[vf]\d+|chunklist|prog_index|media[-_]?\d+|audio[-_a-z0-9]*|video[-_a-z0-9]*|(?:4320|2160|1440|1080|720|540|480|360|240|144)p)(?:[-_][a-z0-9]+)*\.(?:m3u8?|txt|ico|bin|png|jpg)(?:$|[?#])|/(?:4320|2160|1440|1080|720|540|480|360|240|144)p/[^?#]+\.(?:m3u8?|txt|ico)(?:$|[?#]))"""
    )

    private fun isLikelyMasterPlaylistUrl(rawUrl: String): Boolean =
        MASTER_PLAYLIST_URL_REGEX.containsMatchIn(rawUrl)

    private fun isLikelyVariantPlaylistUrl(rawUrl: String): Boolean =
        !isLikelyMasterPlaylistUrl(rawUrl) && VARIANT_PLAYLIST_URL_REGEX.containsMatchIn(rawUrl)

    private val EPHEMERAL_QUERY_PARAMS = setOf(
        "range", "bytestart", "byteend", "rn", "rbuf", "sq", "segment", "seg",
        "cver", "cb", "ts", "timestamp", "nonce", "_", "utm_source", "utm_medium",
        "utm_campaign", "utm_term", "utm_content", "ref", "cachebust", "nocache"
    )

    private val PARTIAL_CHUNK_PARAM_REGEX = Regex(
        """(?i)(?:^|[?&])(?:range|bytestart|byteend|sq|segment|seg)=\d"""
    )

    private val PARTIAL_CHUNK_PATH_REGEX = Regex(
        """(?i)(?:/(?:seg|segment|chunk|frag|part)[-_]?\d+\.(?:mp4|m4s|ts|webm|aac|m4a)(?:$|[?#]))"""
    )

    fun isPartialSegmentUrl(rawUrl: String): Boolean {
        if (rawUrl.isBlank()) return false
        return PARTIAL_CHUNK_PARAM_REGEX.containsMatchIn(rawUrl) ||
            PARTIAL_CHUNK_PATH_REGEX.containsMatchIn(rawUrl)
    }

    fun canonicalMediaDedupKey(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("blob:", ignoreCase = true)) return trimmed
        return runCatching {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return@runCatching trimmed
            val host = uri.host?.lowercase(Locale.ROOT) ?: return@runCatching trimmed
            val portPart = when {
                uri.port == -1 -> ""
                scheme == "http" && uri.port == 80 -> ""
                scheme == "https" && uri.port == 443 -> ""
                else -> ":${uri.port}"
            }
            val path = uri.encodedPath.orEmpty()
            val queryNames = uri.queryParameterNames
            val keptQuery = if (queryNames.isEmpty()) {
                ""
            } else {
                queryNames
                    .filter { it.lowercase(Locale.ROOT) !in EPHEMERAL_QUERY_PARAMS }
                    .sorted()
                    .joinToString("&") { name ->
                        val values = uri.getQueryParameters(name).sorted().joinToString(",")
                        "$name=$values"
                    }
            }
            if (keptQuery.isEmpty()) "$scheme://$host$portPart$path"
            else "$scheme://$host$portPart$path?$keptQuery"
        }.getOrDefault(trimmed)
    }

    private fun isValidNonChunkSize(url: String, sizeBytes: Long?): Boolean {
        if (sizeBytes == null || sizeBytes <= 0L) return false
        if (isPartialSegmentUrl(url)) return false
        return true
    }

    private fun parseIsoDurationSeconds(raw: String?): Double {
        if (raw.isNullOrBlank()) return 0.0
        val match = ISO_DURATION_REGEX.find(raw.trim()) ?: return 0.0
        val hours = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: 0.0
        val mins = match.groupValues.getOrNull(2)?.toDoubleOrNull() ?: 0.0
        val secs = match.groupValues.getOrNull(3)?.toDoubleOrNull() ?: 0.0
        return hours * 3600.0 + mins * 60.0 + secs
    }

    private fun Map<String, String>.headerIgnoreCase(name: String): String? {
        for ((k, v) in this) {
            if (k.equals(name, ignoreCase = true) && v.isNotBlank()) {
                return v.trim()
            }
        }
        return null
    }

    private fun deriveOriginHeader(url: String?): String? {
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("http://", ignoreCase = true) &&
            !clean.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val uri = runCatching { Uri.parse(clean) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        val port = uri.port
        return if (port > 0 && port != 80 && port != 443) {
            "$scheme://$host:$port"
        } else {
            "$scheme://$host"
        }
    }

    fun normalizeSiteDomain(rawSite: String?): String {
        val raw = rawSite?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val candidate = if (raw.contains("://")) {
            raw.substringAfter("://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringAfter('@')
                .substringBefore(':')
        } else {
            raw.substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringAfter('@')
                .substringBefore(':')
        }
        val clean = candidate.trim().lowercase(Locale.ROOT).trimEnd('.')
        return if (clean.startsWith("www.")) clean.substring(4) else clean
    }

    fun matchesSiteDomain(urlOrHost: String?, domains: List<String>): Boolean {
        if (domains.isEmpty()) return false
        val host = normalizeSiteDomain(urlOrHost)
        if (host.isEmpty()) return false
        return domains.any { entry ->
            val target = normalizeSiteDomain(entry)
            target.isNotEmpty() && (host == target || host.endsWith(".$target"))
        }
    }

    fun formatMediaSize(bytes: Long?): String? {
        if (bytes == null || bytes <= 0L) return null
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun formatDurationLabel(totalSeconds: Double): String? {
        val secs = totalSeconds.toLong()
        if (secs <= 0L) return null
        val h = secs / 3600L
        val m = (secs % 3600L) / 60L
        val s = secs % 60L
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm", h, m)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, s)
            else -> "${s}s"
        }
    }

    fun formatQualityFromDimensions(width: Int, height: Int, bandwidthBps: Long? = null): String? {
        val effectiveHeight = when {
            height > 0 && width > 0 -> minOf(width, height).takeIf { width < height } ?: height
            height > 0 -> height
            width >= 3840 -> 2160
            width >= 2560 -> 1440
            width >= 1920 -> 1080
            width >= 1280 -> 720
            width >= 854 -> 480
            width >= 640 -> 360
            else -> 0
        }
        val baseLabel = when {
            effectiveHeight >= 4320 -> "4320p (8K)"
            effectiveHeight >= 2160 -> "2160p (4K)"
            effectiveHeight >= 1440 -> "1440p (2K)"
            effectiveHeight >= 1000 -> "1080p"
            effectiveHeight >= 680 -> "720p"
            effectiveHeight >= 520 -> "540p"
            effectiveHeight >= 440 -> "480p"
            effectiveHeight >= 320 -> "360p"
            effectiveHeight >= 210 -> "240p"
            effectiveHeight >= 120 -> "144p"
            else -> null
        }
        val bitrateLabel = formatBitrateLabel(bandwidthBps)
        return when {
            baseLabel != null && bitrateLabel != null -> "$baseLabel • $bitrateLabel"
            baseLabel != null -> baseLabel
            else -> bitrateLabel
        }
    }

    private fun formatBitrateLabel(bandwidthBps: Long?): String? {
        if (bandwidthBps == null || bandwidthBps <= 0L) return null
        return if (bandwidthBps >= 1_000_000L) {
            String.format(Locale.US, "%.1f Mbps", bandwidthBps / 1_000_000.0)
        } else {
            "${(bandwidthBps / 1000L).coerceAtLeast(1L)} kbps"
        }
    }

    fun formatBitrateDisplay(bandwidthBps: Long?): String? = formatBitrateLabel(bandwidthBps)

    fun formatStreamDurationDisplay(totalSeconds: Double): String? = formatDurationLabel(totalSeconds)

    fun formatCodecDisplay(rawCodecs: String?): String? {
        val raw = rawCodecs?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val labels = linkedSetOf<String>()
        raw.split(',', ';', ' ').forEach { part ->
            val token = part.trim().lowercase(Locale.ROOT)
            if (token.isEmpty()) return@forEach
            val label = when {
                token.startsWith("avc1") || token.startsWith("avc3") || token == "h264" || token == "h.264" -> "H.264"
                token.startsWith("hvc1") || token.startsWith("hev1") || token == "hevc" || token == "h265" || token == "h.265" -> "HEVC"
                token.startsWith("av01") || token == "av1" -> "AV1"
                token.startsWith("vp09") || token.startsWith("vp9") -> "VP9"
                token.startsWith("vp08") || token.startsWith("vp8") -> "VP8"
                token.startsWith("dvh1") || token.startsWith("dvhe") -> "Dolby Vision"
                token.startsWith("mp4a.40.5") || token.startsWith("mp4a.40.29") -> "HE-AAC"
                token.startsWith("mp4a.40.2") || token.startsWith("mp4a") || token == "aac" -> "AAC"
                token.startsWith("ec-3") || token == "eac3" || token == "ec3" -> "E-AC-3"
                token.startsWith("ac-3") || token == "ac3" -> "AC-3"
                token.startsWith("ac-4") -> "AC-4"
                token.startsWith("opus") -> "Opus"
                token.startsWith("vorbis") -> "Vorbis"
                token.startsWith("flac") -> "FLAC"
                token.startsWith("mp3") || token.startsWith("mp4a.40.34") -> "MP3"
                else -> null
            }
            if (label != null) labels.add(label)
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(" + ")
    }

    fun formatPrimaryVideoCodecDisplay(rawCodecs: String?): String? {
        val raw = rawCodecs?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return raw.split(',', ';', ' ').firstNotNullOfOrNull { part ->
            val token = part.trim().lowercase(Locale.ROOT)
            when {
                token.startsWith("avc1") || token.startsWith("avc3") || token == "h264" || token == "h.264" -> "H.264"
                token.startsWith("hvc1") || token.startsWith("hev1") || token == "hevc" || token == "h265" || token == "h.265" -> "HEVC"
                token.startsWith("av01") || token == "av1" -> "AV1"
                token.startsWith("vp09") || token.startsWith("vp9") -> "VP9"
                token.startsWith("vp08") || token.startsWith("vp8") -> "VP8"
                token.startsWith("dvh1") || token.startsWith("dvhe") -> "Dolby Vision"
                else -> null
            }
        }
    }

    fun formatPrimaryAudioCodecDisplay(rawCodecs: String?): String? {
        val raw = rawCodecs?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return raw.split(',', ';', ' ').firstNotNullOfOrNull { part ->
            val token = part.trim().lowercase(Locale.ROOT)
            when {
                token.startsWith("mp4a.40.5") || token.startsWith("mp4a.40.29") -> "HE-AAC"
                token.startsWith("mp4a.40.2") || token.startsWith("mp4a") || token == "aac" -> "AAC"
                token.startsWith("ec-3") || token == "eac3" || token == "ec3" -> "E-AC-3"
                token.startsWith("ac-3") || token == "ac3" -> "AC-3"
                token.startsWith("ac-4") -> "AC-4"
                token.startsWith("opus") -> "Opus"
                token.startsWith("vorbis") -> "Vorbis"
                token.startsWith("flac") -> "FLAC"
                token.startsWith("mp3") || token.startsWith("mp4a.40.34") -> "MP3"
                else -> null
            }
        }
    }

    fun formatAudioChannels(rawChannels: String?): String? {
        val raw = rawChannels?.trim().orEmpty()
        if (raw.isEmpty()) return null
        val upper = raw.uppercase(Locale.ROOT)
        if (upper.contains("JOC") || upper.contains("ATMOS")) return "Atmos"
        val leading = raw.substringBefore('/').trim()
        return when (leading) {
            "1" -> "Mono"
            "2" -> "Stereo"
            "6", "5.1" -> "5.1"
            "8", "7.1" -> "7.1"
            "4" -> "Quad"
            "3" -> "2.1"
            else -> leading.toIntOrNull()?.takeIf { it in 1..16 }?.let { "${it}ch" }
        }
    }

    fun estimateAudioBitrateFromHints(codecs: String?, channels: String?): Long {
        val c = codecs.orEmpty().lowercase(Locale.ROOT)
        val ch = formatAudioChannels(channels)
        return when {
            ch == "Atmos" -> 448_000L
            ch == "7.1" -> 512_000L
            ch == "5.1" -> if (c.contains("ec-3") || c.contains("ac-3")) 384_000L else 256_000L
            c.contains("mp4a.40.5") || c.contains("mp4a.40.29") -> 64_000L
            c.contains("opus") -> 96_000L
            c.contains("ec-3") || c.contains("ac-3") -> 192_000L
            c.contains("flac") -> 768_000L
            ch == "Mono" -> 64_000L
            else -> 128_000L
        }
    }

    fun parseFrameRate(raw: String?): Double {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return 0.0
        val value = if (clean.contains('/')) {
            val num = clean.substringBefore('/').trim().toDoubleOrNull() ?: return 0.0
            val den = clean.substringAfter('/').trim().toDoubleOrNull() ?: return 0.0
            if (den <= 0.0) return 0.0
            num / den
        } else {
            clean.toDoubleOrNull() ?: return 0.0
        }
        return if (value.isFinite() && value in 1.0..240.0) value else 0.0
    }

    fun formatFrameRateLabel(fps: Double): String? {
        if (!fps.isFinite() || fps <= 0.0) return null
        val rounded = kotlin.math.round(fps)
        return if (kotlin.math.abs(fps - rounded) < 0.05) {
            "${rounded.toInt()}fps"
        } else {
            String.format(Locale.US, "%.1ffps", fps)
        }
    }

    fun formatQualityBucketLabel(width: Int, height: Int): String? {
        val eff = when {
            width > 0 && height > 0 -> if (widthIsPortrait(width, height)) minOf(width, height) else height
            height > 0 -> height
            width >= 7680 -> 4320
            width >= 3840 -> 2160
            width >= 2560 -> 1440
            width >= 1920 -> 1080
            width >= 1280 -> 720
            width >= 854 -> 480
            width >= 640 -> 360
            else -> 0
        }
        return when {
            eff >= 4320 -> "8K"
            eff >= 2160 -> "4K"
            eff >= 1440 -> "1440p"
            eff >= 120 -> "${eff}p"
            else -> null
        }
    }

    fun effectiveVideoHeight(width: Int, height: Int): Int = when {
        width > 0 && height > 0 -> if (widthIsPortrait(width, height)) minOf(width, height) else height
        height > 0 -> height
        width >= 7680 -> 4320
        width >= 3840 -> 2160
        width >= 2560 -> 1440
        width >= 1920 -> 1080
        width >= 1280 -> 720
        width >= 854 -> 480
        width >= 640 -> 360
        else -> 0
    }

    fun extractQualityFromText(vararg hints: String?): String? {
        for (raw in hints) {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) continue

            P_RES_REGEX.find(text)?.groupValues?.getOrNull(1)?.let { res ->
                return when (res) {
                    "4320" -> "4320p (8K)"
                    "2160" -> "2160p (4K)"
                    "1440" -> "1440p (2K)"
                    else -> "${res}p"
                }
            }

            DIMENSIONS_REGEX.find(text)?.let { match ->
                val w = match.groupValues[1].toIntOrNull() ?: 0
                val h = match.groupValues[2].toIntOrNull() ?: 0
                if (w >= 120 && h >= 120) {
                    formatQualityFromDimensions(w, h)?.let { return it }
                }
            }

            KEYWORD_RES_REGEX.find(text)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)?.let { kw ->
                return when (kw.replace(" ", "")) {
                    "8k" -> "4320p (8K)"
                    "4k", "uhd" -> "2160p (4K)"
                    "2k", "qhd" -> "1440p (2K)"
                    "fullhd", "fhd" -> "1080p"
                    "hd" -> "720p (HD)"
                    "sd" -> "480p (SD)"
                    else -> kw.uppercase(Locale.ROOT)
                }
            }

            AUDIO_KBPS_REGEX.find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { kbps ->
                if (kbps in 32..3200) {
                    return "$kbps kbps"
                }
            }
        }
        return null
    }

    private fun qualitySortHeight(label: String): Int {
        val clean = label.trim().lowercase(Locale.ROOT)
        P_RES_REGEX.find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return when {
            clean.contains("8k") || clean.contains("4320") -> 4320
            clean.contains("4k") || clean.contains("uhd") || clean.contains("2160") -> 2160
            clean.contains("2k") || clean.contains("qhd") || clean.contains("1440") -> 1440
            clean.contains("fhd") || clean.contains("full hd") || clean.contains("1080") -> 1080
            clean.contains("720") || clean == "hd" -> 720
            clean.contains("540") -> 540
            clean.contains("480") || clean == "sd" -> 480
            clean.contains("360") -> 360
            clean.contains("240") -> 240
            clean.contains("144") -> 144
            else -> 0
        }
    }

    private fun normalizeCompactQualityToken(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        P_RES_REGEX.find(text)?.groupValues?.getOrNull(1)?.let { res ->
            return when (res) {
                "4320" -> "4320p (8K)"
                "2160" -> "4K"
                "1440" -> "1440p"
                else -> "${res}p"
            }
        }
        DIMENSIONS_REGEX.find(text)?.let { match ->
            val w = match.groupValues[1].toIntOrNull() ?: 0
            val h = match.groupValues[2].toIntOrNull() ?: 0
            if (w >= 120 && h >= 120) {
                val eff = if (widthIsPortrait(w, h)) minOf(w, h) else h
                return when {
                    eff >= 4320 -> "4320p (8K)"
                    eff >= 2160 -> "4K"
                    eff >= 1440 -> "1440p"
                    eff >= 1000 -> "1080p"
                    eff >= 680 -> "720p"
                    eff >= 520 -> "540p"
                    eff >= 440 -> "480p"
                    eff >= 320 -> "360p"
                    eff >= 210 -> "240p"
                    eff >= 120 -> "144p"
                    else -> null
                }
            }
        }
        KEYWORD_RES_REGEX.find(text)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT)?.let { kw ->
            return when (kw.replace(" ", "")) {
                "8k" -> "4320p (8K)"
                "4k", "uhd" -> "4K"
                "2k", "qhd" -> "1440p"
                "fullhd", "fhd" -> "1080p"
                "hd" -> "720p"
                "sd" -> "480p"
                else -> kw.uppercase(Locale.ROOT)
            }
        }
        return null
    }

    private fun widthIsPortrait(width: Int, height: Int): Boolean = width in 1 until height

    fun extractAllQualitiesFromText(vararg hints: String?): List<String> {
        val foundHeights = linkedMapOf<Int, String>()
        for (raw in hints) {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) continue

            for (match in P_RES_REGEX.findAll(text)) {
                val res = match.groupValues.getOrNull(1) ?: continue
                val h = res.toIntOrNull() ?: continue
                val label = when (h) {
                    4320 -> "4320p (8K)"
                    2160 -> "4K"
                    else -> "${h}p"
                }
                foundHeights.putIfAbsent(h, label)
            }

            for (match in DIMENSIONS_REGEX.findAll(text)) {
                val w = match.groupValues[1].toIntOrNull() ?: 0
                val h = match.groupValues[2].toIntOrNull() ?: 0
                if (w >= 120 && h >= 120) {
                    val eff = if (widthIsPortrait(w, h)) minOf(w, h) else h
                    val bucket = when {
                        eff >= 4320 -> 4320 to "4320p (8K)"
                        eff >= 2160 -> 2160 to "4K"
                        eff >= 1440 -> 1440 to "1440p"
                        eff >= 1000 -> 1080 to "1080p"
                        eff >= 680 -> 720 to "720p"
                        eff >= 520 -> 540 to "540p"
                        eff >= 440 -> 480 to "480p"
                        eff >= 320 -> 360 to "360p"
                        eff >= 210 -> 240 to "240p"
                        eff >= 120 -> 144 to "144p"
                        else -> null
                    }
                    if (bucket != null) {
                        foundHeights.putIfAbsent(bucket.first, bucket.second)
                    }
                }
            }

            if (foundHeights.isEmpty()) {
                for (match in KEYWORD_RES_REGEX.findAll(text)) {
                    val kw = match.groupValues.getOrNull(1)?.lowercase(Locale.ROOT)?.replace(" ", "") ?: continue
                    val bucket = when (kw) {
                        "8k" -> 4320 to "4320p (8K)"
                        "4k", "uhd" -> 2160 to "4K"
                        "2k", "qhd" -> 1440 to "1440p"
                        "fullhd", "fhd" -> 1080 to "1080p"
                        "hd" -> 720 to "720p"
                        "sd" -> 480 to "480p"
                        else -> null
                    }
                    if (bucket != null) {
                        foundHeights.putIfAbsent(bucket.first, bucket.second)
                    }
                }
            }
        }
        return foundHeights.entries
            .sortedByDescending { it.key }
            .map { it.value }
            .distinct()
    }

    private fun mergeSortedQualities(vararg lists: List<String>): List<String> {
        val byKey = linkedMapOf<String, String>()
        for (list in lists) {
            for (raw in list) {
                val clean = raw.trim()
                if (clean.isEmpty()) continue
                val norm = normalizeCompactQualityToken(clean) ?: clean
                val dedupKey = norm.lowercase(Locale.ROOT)
                byKey.putIfAbsent(dedupKey, norm)
            }
        }
        return byKey.values.sortedByDescending { qualitySortHeight(it) }
    }

    private fun extractQualityFromUri(uri: Uri?): String? {
        if (uri == null) return null
        val paramNames = listOf("quality", "res", "resolution", "height", "q")
        for (name in paramNames) {
            val value = runCatching { uri.getQueryParameter(name) }.getOrNull()?.trim().orEmpty()
            if (value.isNotEmpty()) {
                val numeric = value.toIntOrNull()
                if (numeric != null && numeric >= 120) {
                    formatQualityFromDimensions(0, numeric)?.let { return it }
                }
                extractQualityFromText(value)?.let { return it }
            }
        }
        return null
    }

    private fun extractSizeFromUri(uri: Uri?): Long? {
        if (uri == null) return null
        val paramNames = listOf("clen", "size", "filesize", "bytes", "len")
        for (name in paramNames) {
            val value = runCatching { uri.getQueryParameter(name) }.getOrNull()?.trim()?.toLongOrNull()
            if (value != null && value > 0L) return value
        }
        return null
    }

    fun normalizeAudioLanguage(raw: String?): String? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(',', ';', '/', '|')
            .mapNotNull { token -> normalizeSingleLanguageToken(token) }
            .distinct()
        val specific = parts.filterNot { it in GENERIC_AUDIO_LABELS }
        val finalParts = specific.ifEmpty { parts }
        return finalParts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun normalizeSingleLanguageToken(rawToken: String?): String? {
        val token = rawToken?.trim()
            ?.trim('"', '\'', '[', ']', '(', ')')
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        if (token.isEmpty() || token == "und" || token == "unknown" || token == "none" || token == "null" || token == "default") {
            return null
        }
        LANGUAGE_CODE_MAP[token]?.let { return it }
        val baseCode = token.substringBefore('-').substringBefore('_')
        LANGUAGE_CODE_MAP[baseCode]?.let { return it }
        if (baseCode.length in 2..3 && baseCode.all { it in 'a'..'z' }) {
            val locale = Locale.forLanguageTag(token)
            val display = locale.getDisplayLanguage(Locale.ENGLISH).trim()
            if (display.isNotEmpty() && !display.equals(baseCode, ignoreCase = true) && !display.equals("und", ignoreCase = true)) {
                return display.replaceFirstChar { it.titlecase(Locale.ENGLISH) }
            }
        }
        // Handle composite names like "Hindi Audio", "Tamil (Dub)", "English Track"
        val extracted = extractAudioLanguageFromHints(token)
        if (!extracted.isNullOrBlank()) return extracted
        return null
    }

    private fun dedupeLanguages(vararg rawValues: String?): String? {
        val ordered = linkedSetOf<String>()
        for (raw in rawValues) {
            val cleaned = raw?.trim().orEmpty()
            if (cleaned.isEmpty()) continue
            for (token in cleaned.split(',', ';', '/', '|')) {
                val trimmed = token.trim()
                if (trimmed.isEmpty()) continue
                val norm = normalizeSingleLanguageToken(trimmed)
                    ?: trimmed.takeIf {
                        it.lowercase(Locale.ROOT) !in setOf("und", "unknown", "none", "null") &&
                            !it.equals("Audio", ignoreCase = true)
                    }
                if (!norm.isNullOrBlank()) {
                    val alreadyPresent = ordered.any { it.equals(norm, ignoreCase = true) }
                    if (!alreadyPresent) ordered.add(norm)
                }
            }
        }
        val specific = ordered.filterNot { it in GENERIC_AUDIO_LABELS }
        val finalList = specific.ifEmpty { ordered.toList() }
        return finalList.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    fun extractAudioLanguageFromHints(vararg hints: String?): String? {
        val collected = linkedSetOf<String>()
        for (raw in hints) {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) continue
            val lower = text.lowercase(Locale.ROOT)
            val hits = mutableListOf<Pair<Int, String>>()
            for ((word, regex) in LANGUAGE_WORD_REGEXES) {
                for (match in regex.findAll(lower)) {
                    val lang = LANGUAGE_CODE_MAP[word] ?: continue
                    hits.add(match.range.first to lang)
                }
            }
            hits.sortedBy { it.first }.forEach { (_, lang) ->
                collected.add(lang)
            }
        }
        if (collected.isEmpty()) return null
        val specific = collected.filterNot { it in GENERIC_AUDIO_LABELS }
        return specific.ifEmpty { collected.toList() }.joinToString(", ")
    }

    private fun extractAudioLanguageFromUri(uri: Uri?): String? {
        if (uri == null) return null
        val paramNames = listOf("lang", "language", "audio", "alang", "audiolang", "dub", "locale")
        for (name in paramNames) {
            val value = runCatching { uri.getQueryParameter(name) }.getOrNull()
            normalizeAudioLanguage(value)?.let { return it }
        }
        return extractAudioLanguageFromHints(uri.lastPathSegment, uri.path)
    }

    private fun hasPotentialMediaExtension(url: String): Boolean {
        val schemeIdx = url.indexOf("://")
        val pathStart = if (schemeIdx >= 0) url.indexOf('/', schemeIdx + 3) else 0
        if (pathStart < 0) return false
        var pathEnd = url.length
        for (i in pathStart until url.length) {
            val c = url[i]
            if (c == '?' || c == '#') {
                pathEnd = i
                break
            }
        }
        if (M3U8_PATH_HINT_REGEX.containsMatchIn(url) || MPD_PATH_HINT_REGEX.containsMatchIn(url)) return true
        val lastSlash = url.lastIndexOf('/', pathEnd - 1).coerceAtLeast(pathStart - 1)
        val dotIdx = url.lastIndexOf('.', pathEnd - 1)
        if (dotIdx <= lastSlash || dotIdx >= pathEnd - 1) return false
        val ext = url.substring(dotIdx + 1, pathEnd).lowercase(Locale.ROOT)
        return ext in ALL_MEDIA_EXTENSIONS
    }

    private fun inferKindFromQueryOrProxy(uri: Uri?): SniffedMediaKind? {
        if (uri == null) return null
        val mimeParam = runCatching { uri.getQueryParameter("mime") ?: uri.getQueryParameter("mimetype") }
            .getOrNull()?.lowercase(Locale.ROOT).orEmpty()
        if (mimeParam.isNotEmpty()) {
            when {
                mimeParam.contains("mpegurl") || mimeParam.contains("dash+xml") -> return SniffedMediaKind.STREAM
                mimeParam.startsWith("video/") -> return SniffedMediaKind.VIDEO
                mimeParam.startsWith("audio/") -> return SniffedMediaKind.AUDIO
            }
        }
        val typeOrFormat = runCatching {
            uri.getQueryParameter("format") ?: uri.getQueryParameter("type")
        }.getOrNull()?.lowercase(Locale.ROOT).orEmpty()
        if (typeOrFormat in setOf("hls", "m3u8", "dash", "mpd")) return SniffedMediaKind.STREAM
        if (typeOrFormat in VIDEO_EXTENSIONS) return SniffedMediaKind.VIDEO
        if (typeOrFormat in AUDIO_EXTENSIONS) return SniffedMediaKind.AUDIO

        val wrappedParams = listOf("url", "src", "file", "stream", "link", "u", "path", "target")
        for (name in wrappedParams) {
            val raw = runCatching { uri.getQueryParameter(name) }.getOrNull()?.trim().orEmpty()
            if (raw.isEmpty()) continue
            val lower = raw.lowercase(Locale.ROOT)
            if (M3U8_PATH_HINT_REGEX.containsMatchIn(lower) || MPD_PATH_HINT_REGEX.containsMatchIn(lower)) {
                return SniffedMediaKind.STREAM
            }
            val cleanExt = lower.substringBefore('?').substringBefore('#').substringAfterLast('.', "")
            if (cleanExt in VIDEO_EXTENSIONS) return SniffedMediaKind.VIDEO
            if (cleanExt in AUDIO_EXTENSIONS) return SniffedMediaKind.AUDIO
        }
        return null
    }

    fun classifyMediaResource(
        url: String,
        mimeType: String? = null,
        titleHint: String? = null,
        allowBlob: Boolean = false,
        sizeBytes: Long? = null,
        qualityLabel: String? = null,
        audioLanguage: String? = null,
        refererUrl: String? = null,
        requestHeaders: Map<String, String>? = null,
        isMseBlob: Boolean = false,
        isVariantPlaylist: Boolean = false,
        thumbnailUrl: String? = null,
        availableQualities: List<String> = emptyList(),
        isPlaying: Boolean = false,
        hasManifestMetadata: Boolean = false,
        durationSeconds: Double = 0.0,
        isDrmProtected: Boolean = false,
        isLiveOverride: Boolean? = null,
        codecHint: String? = null,
        bitrateBps: Long? = null,
        audioDetails: String? = null,
        frameRate: Double = 0.0,
        formatLabel: String? = null
    ): SniffedMediaItem? {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return null
        val isHttp = cleanUrl.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            cleanUrl.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        val isBlob = allowBlob && cleanUrl.regionMatches(0, "blob:", 0, 5, ignoreCase = true)
        if (!isHttp && !isBlob) return null

        val lowerUrl = cleanUrl.lowercase(Locale.ROOT)
        if (AD_OR_BEACON_TOKENS.any { lowerUrl.contains(it) }) return null

        val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        val path = uri?.path?.lowercase(Locale.ROOT).orEmpty()
        val lastSegment = uri?.lastPathSegment?.lowercase(Locale.ROOT).orEmpty()
        val ext = lastSegment.substringAfterLast('.', "").takeIf { lastSegment.contains('.') }.orEmpty()

        // Skip individual HLS/DASH media chunks (.ts / .m4s / init fragments) and subtitles/DRM keys
        if (ext == "ts" || ext == "m4s" || ext in SUBTITLE_OR_KEY_EXTENSIONS) return null
        if (IGNORED_SEGMENT_PREFIXES.any { lastSegment.startsWith(it) } && ext !in STREAM_EXTENSIONS) return null

        val secFetchDest = requestHeaders?.headerIgnoreCase("Sec-Fetch-Dest")?.lowercase(Locale.ROOT)
        val acceptHeader = requestHeaders?.headerIgnoreCase("Accept")?.lowercase(Locale.ROOT)
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
            ?.takeIf { it.isNotBlank() && it != "*/*" && it != "application/octet-stream" }

        if (cleanMime == null && ext in STATIC_NON_MEDIA_EXTENSIONS &&
            secFetchDest != "video" && secFetchDest != "audio"
        ) {
            return null
        }

        val queryKind = if (isHttp) inferKindFromQueryOrProxy(uri) else null
        val pathIsVideoPlayback = path.endsWith("/videoplayback") || path.endsWith("/master.txt") || path.endsWith("/playlist.txt")
        val hasAnyHint = cleanMime != null ||
            isBlob ||
            hasPotentialMediaExtension(cleanUrl) ||
            queryKind != null ||
            secFetchDest == "video" ||
            secFetchDest == "audio" ||
            pathIsVideoPlayback ||
            (acceptHeader != null && (
                acceptHeader.contains("mpegurl") ||
                    acceptHeader.contains("dash+xml") ||
                    acceptHeader.startsWith("video/") ||
                    acceptHeader.startsWith("audio/")
                ))
        if (!hasAnyHint) return null

        val detectedKind: SniffedMediaKind? = when {
            ext in STREAM_EXTENSIONS ||
                M3U8_PATH_HINT_REGEX.containsMatchIn(path) ||
                MPD_PATH_HINT_REGEX.containsMatchIn(path) ||
                cleanMime == "application/vnd.apple.mpegurl" ||
                cleanMime == "application/x-mpegurl" ||
                cleanMime == "audio/mpegurl" ||
                cleanMime == "audio/x-mpegurl" ||
                cleanMime == "application/dash+xml" ||
                acceptHeader?.contains("mpegurl") == true ||
                acceptHeader?.contains("dash+xml") == true ||
                queryKind == SniffedMediaKind.STREAM -> SniffedMediaKind.STREAM

            ext in VIDEO_EXTENSIONS ||
                (cleanMime?.startsWith("video/") == true && !cleanMime.contains("mp2t")) ||
                secFetchDest == "video" ||
                queryKind == SniffedMediaKind.VIDEO ||
                pathIsVideoPlayback -> SniffedMediaKind.VIDEO

            ext in AUDIO_EXTENSIONS ||
                cleanMime?.startsWith("audio/") == true ||
                secFetchDest == "audio" ||
                queryKind == SniffedMediaKind.AUDIO ||
                (acceptHeader?.startsWith("audio/") == true && !acceptHeader.contains("text/html")) -> SniffedMediaKind.AUDIO

            isBlob && cleanMime != null && cleanMime.startsWith("audio/") -> SniffedMediaKind.AUDIO
            isBlob -> SniffedMediaKind.VIDEO
            acceptHeader?.startsWith("video/") == true && !acceptHeader.contains("text/html") -> SniffedMediaKind.VIDEO
            else -> null
        }

        val kind = detectedKind ?: return null
        val resolvedReferer = refererUrl?.trim()?.takeIf { it.isNotBlank() }
            ?: requestHeaders?.headerIgnoreCase("Referer")
            ?: requestHeaders?.headerIgnoreCase("Origin")

        val streamFileNameFallback = extractReadableFileNameTitle(uri)
        val cleanTitleHint = cleanMediaTitle(titleHint, resolvedReferer)
        val derivedTitle = when {
            cleanTitleHint != null && streamFileNameFallback != null ->
                pickBestMediaTitle(cleanTitleHint, streamFileNameFallback, cleanUrl, resolvedReferer)
            cleanTitleHint != null -> cleanTitleHint
            streamFileNameFallback != null -> streamFileNameFallback
            uri?.host?.isNotBlank() == true -> "${kind.label} from ${uri.host}"
            else -> "${kind.label} file"
        }
        val resolvedThumbnail = thumbnailUrl?.trim()?.takeIf {
            it.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
                it.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        }

        val resolvedSize = sizeBytes?.takeIf { it > 0L } ?: extractSizeFromUri(uri)
        val urlQualities = extractAllQualitiesFromText(lastSegment, cleanUrl)
        val titleQualities = extractAllQualitiesFromText(titleHint)
        val explicitQualities = mergeSortedQualities(availableQualities)
        val resolvedAvailableQualities = when {
            explicitQualities.isNotEmpty() -> explicitQualities
            urlQualities.isNotEmpty() -> urlQualities
            else -> titleQualities
        }
        val explicitQuality = qualityLabel?.trim()?.takeIf { it.isNotBlank() }
        val resolvedQuality = when {
            explicitQuality != null && resolvedAvailableQualities.size > 1 &&
                !explicitQuality.contains('/') -> resolvedAvailableQualities.take(6).joinToString(" / ")
            explicitQuality != null -> explicitQuality
            extractQualityFromUri(uri) != null -> extractQualityFromUri(uri)
            urlQualities.size > 1 -> urlQualities.take(6).joinToString(" / ")
            urlQualities.size == 1 -> urlQualities.first()
            titleQualities.size > 1 -> titleQualities.take(6).joinToString(" / ")
            titleQualities.size == 1 -> titleQualities.first()
            else -> extractQualityFromText(lastSegment, cleanUrl, titleHint)
        }
        // Prefer URL/source-specific audio languages over the shared page title so individual
        // language variants do not all get stamped with the same title text.
        val resolvedLanguage = dedupeLanguages(audioLanguage)
            ?: extractAudioLanguageFromUri(uri)
            ?: extractAudioLanguageFromHints(lastSegment, cleanUrl)
            ?: extractAudioLanguageFromHints(titleHint)

        val inferredFormat = formatLabel?.takeIf { it.isNotBlank() } ?: when {
            ext == "m3u8" || ext == "m3u" || cleanMime?.contains("mpegurl") == true ||
                M3U8_PATH_HINT_REGEX.containsMatchIn(cleanUrl) -> "HLS"
            ext == "mpd" || cleanMime?.contains("dash+xml") == true ||
                MPD_PATH_HINT_REGEX.containsMatchIn(cleanUrl) -> "DASH"
            ext.isNotEmpty() && ext in ALL_MEDIA_EXTENSIONS -> ext.uppercase(Locale.ROOT)
            cleanMime?.startsWith("video/") == true -> cleanMime.substringAfter('/').substringBefore('+').uppercase(Locale.ROOT)
            cleanMime?.startsWith("audio/") == true -> cleanMime.substringAfter('/').substringBefore('+').uppercase(Locale.ROOT)
            else -> null
        }

        return SniffedMediaItem(
            url = cleanUrl,
            title = derivedTitle,
            kind = kind,
            mimeHint = cleanMime,
            isLiveStream = isLiveOverride ?: (kind == SniffedMediaKind.STREAM),
            sizeBytes = resolvedSize,
            qualityLabel = resolvedQuality,
            audioLanguage = resolvedLanguage,
            refererUrl = resolvedReferer,
            isMseBlob = isMseBlob,
            isVariantPlaylist = isVariantPlaylist,
            thumbnailUrl = resolvedThumbnail,
            isDrmProtected = isDrmProtected,
            availableQualities = resolvedAvailableQualities,
            durationSeconds = durationSeconds.coerceAtLeast(0.0),
            detectedAtMs = System.currentTimeMillis(),
            isPlaying = isPlaying,
            hasManifestMetadata = hasManifestMetadata,
            codecHint = codecHint?.takeIf { it.isNotBlank() },
            bitrateBps = bitrateBps?.takeIf { it > 0L },
            audioDetails = audioDetails?.takeIf { it.isNotBlank() },
            frameRate = if (frameRate.isFinite() && frameRate > 0.0) frameRate else 0.0,
            formatLabel = inferredFormat
        )
    }

    private val SPA_HASH_TOKEN_REGEX = Regex(
        """(?i)(?:^[/!]|(?:^|[&?#])(?:ep|episode|e|s|season|watch|video|v|id|play|chapter|part|server|src|stream)=|\b(?:ep|episode|season|watch|chapter)[-_/]?\d+)"""
    )

    fun isMeaningfulSpaHash(fragment: String?): Boolean {
        val raw = fragment?.trim()?.removePrefix("#").orEmpty()
        if (raw.isEmpty()) return false
        return SPA_HASH_TOKEN_REGEX.containsMatchIn(raw)
    }

    fun normalizeMediaPageKey(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return ""
        val hashIdx = trimmed.indexOf('#')
        if (hashIdx < 0) return trimmed
        val base = trimmed.substring(0, hashIdx)
        val fragment = trimmed.substring(hashIdx + 1)
        return if (isMeaningfulSpaHash(fragment)) "$base#$fragment" else base
    }

    fun hasRouteOrEpisodeChanged(previousUrl: String?, currentUrl: String?): Boolean {
        val prev = normalizeMediaPageKey(previousUrl)
        val curr = normalizeMediaPageKey(currentUrl)
        if (prev.isEmpty() || curr.isEmpty() || prev == curr) return false
        val prevBase = prev.substringBefore('#')
        val currBase = curr.substringBefore('#')
        val prevHash = prev.substringAfter('#', "")
        val currHash = curr.substringAfter('#', "")
        val prevUri = runCatching { Uri.parse(prevBase) }.getOrNull() ?: return true
        val currUri = runCatching { Uri.parse(currBase) }.getOrNull() ?: return true
        if (!prevUri.host.equals(currUri.host, ignoreCase = true)) return true
        if (prevUri.encodedPath != currUri.encodedPath) return true
        if (prevUri.encodedQuery != currUri.encodedQuery) return true
        return prevHash != currHash && (isMeaningfulSpaHash(prevHash) || isMeaningfulSpaHash(currHash))
    }

    fun mergeMediaLists(
        existing: List<SniffedMediaItem>,
        incoming: List<SniffedMediaItem>,
        maxItems: Int = 40,
        minVisibleSizeBytes: Long = MIN_VISIBLE_MEDIA_SIZE_BYTES
    ): List<SniffedMediaItem> {
        if (incoming.isEmpty()) return existing.filterNot { isBelowMinVisibleSize(it, minVisibleSizeBytes) }
        val byKey = LinkedHashMap<String, SniffedMediaItem>()

        fun mergePair(prev: SniffedMediaItem, item: SniffedMediaItem): SniffedMediaItem {
            val prevValidSize = prev.sizeBytes?.takeIf { isValidNonChunkSize(prev.url, it) }
            val itemValidSize = item.sizeBytes?.takeIf { isValidNonChunkSize(item.url, it) }
            val mergedSize = when {
                prevValidSize != null && itemValidSize != null -> maxOf(prevValidSize, itemValidSize)
                else -> itemValidSize ?: prevValidSize
            }
            val mergedEstimated = when {
                prev.estimatedSizeBytes != null && item.estimatedSizeBytes != null ->
                    maxOf(prev.estimatedSizeBytes, item.estimatedSizeBytes)
                else -> item.estimatedSizeBytes ?: prev.estimatedSizeBytes
            }
            val mergedUrl = when {
                isPartialSegmentUrl(prev.url) && !isPartialSegmentUrl(item.url) -> item.url
                else -> prev.url
            }
            val mergedLangs = when {
                item.hasManifestMetadata && !prev.hasManifestMetadata && !item.audioLanguage.isNullOrBlank() ->
                    dedupeLanguages(item.audioLanguage)
                prev.hasManifestMetadata && !item.hasManifestMetadata && !prev.audioLanguage.isNullOrBlank() ->
                    dedupeLanguages(prev.audioLanguage)
                else -> dedupeLanguages(prev.audioLanguage, item.audioLanguage)
            }
            val mergedAvailableQualities = when {
                item.hasManifestMetadata && !prev.hasManifestMetadata && item.availableQualities.isNotEmpty() ->
                    mergeSortedQualities(item.availableQualities)
                prev.hasManifestMetadata && !item.hasManifestMetadata && prev.availableQualities.isNotEmpty() ->
                    mergeSortedQualities(prev.availableQualities)
                else -> mergeSortedQualities(prev.availableQualities, item.availableQualities)
            }
            val prevIsVagueKw = prev.qualityLabel?.let { it.endsWith("(HD)") || it.endsWith("(SD)") } == true
            val itemIsVagueKw = item.qualityLabel?.let { it.endsWith("(HD)") || it.endsWith("(SD)") } == true
            val mergedQuality = when {
                item.hasManifestMetadata && !prev.hasManifestMetadata && !item.qualityLabel.isNullOrBlank() ->
                    item.qualityLabel
                prev.hasManifestMetadata && !item.hasManifestMetadata && !prev.qualityLabel.isNullOrBlank() ->
                    prev.qualityLabel
                !prev.qualityLabel.isNullOrBlank() && item.qualityLabel.isNullOrBlank() -> prev.qualityLabel
                prev.qualityLabel.isNullOrBlank() && !item.qualityLabel.isNullOrBlank() -> item.qualityLabel
                item.availableQualities.size > prev.availableQualities.size && !item.qualityLabel.isNullOrBlank() ->
                    item.qualityLabel
                prev.availableQualities.size > item.availableQualities.size && !prev.qualityLabel.isNullOrBlank() ->
                    prev.qualityLabel
                prevIsVagueKw && !itemIsVagueKw && !item.qualityLabel.isNullOrBlank() -> item.qualityLabel
                itemIsVagueKw && !prevIsVagueKw && !prev.qualityLabel.isNullOrBlank() -> prev.qualityLabel
                (item.qualityLabel?.length ?: 0) > (prev.qualityLabel?.length ?: 0) -> item.qualityLabel
                else -> prev.qualityLabel
            }
            val mergedHasManifest = prev.hasManifestMetadata || item.hasManifestMetadata
            val mergedIsVariant = when {
                item.hasManifestMetadata && !prev.hasManifestMetadata -> item.isVariantPlaylist
                prev.hasManifestMetadata && !item.hasManifestMetadata -> prev.isVariantPlaylist
                else -> prev.isVariantPlaylist && item.isVariantPlaylist
            }
            return prev.copy(
                url = mergedUrl,
                title = pickBestMediaTitle(
                    existing = prev.title,
                    candidate = item.title,
                    mediaUrl = mergedUrl,
                    pageUrl = item.refererUrl ?: prev.refererUrl
                ).ifBlank { prev.title },
                kind = if (prev.kind == SniffedMediaKind.VIDEO && item.kind == SniffedMediaKind.STREAM) {
                    SniffedMediaKind.STREAM
                } else {
                    prev.kind
                },
                isLiveStream = when {
                    item.hasManifestMetadata && !prev.hasManifestMetadata -> item.isLiveStream
                    prev.hasManifestMetadata && !item.hasManifestMetadata -> prev.isLiveStream
                    else -> prev.isLiveStream || item.isLiveStream
                },
                mimeHint = item.mimeHint ?: prev.mimeHint,
                sizeBytes = mergedSize,
                qualityLabel = mergedQuality,
                audioLanguage = mergedLangs,
                refererUrl = item.refererUrl ?: prev.refererUrl,
                isMseBlob = prev.isMseBlob || item.isMseBlob,
                isVariantPlaylist = mergedIsVariant,
                thumbnailUrl = item.thumbnailUrl ?: prev.thumbnailUrl,
                isDrmProtected = prev.isDrmProtected || item.isDrmProtected,
                estimatedSizeBytes = mergedEstimated,
                durationSeconds = if (item.durationSeconds > 0.0) item.durationSeconds else prev.durationSeconds,
                availableQualities = mergedAvailableQualities,
                isMetadataLoading = item.isMetadataLoading &&
                    (mergedSize == null || mergedQuality == null || mergedLangs == null ||
                        (item.kind == SniffedMediaKind.STREAM && !mergedHasManifest)),
                detectedAtMs = maxOf(prev.detectedAtMs, item.detectedAtMs),
                isPlaying = prev.isPlaying || item.isPlaying,
                hasManifestMetadata = mergedHasManifest,
                codecHint = when {
                    item.hasManifestMetadata && !item.codecHint.isNullOrBlank() -> item.codecHint
                    else -> item.codecHint ?: prev.codecHint
                },
                bitrateBps = when {
                    item.hasManifestMetadata && (item.bitrateBps ?: 0L) > 0L -> item.bitrateBps
                    else -> maxOf(prev.bitrateBps ?: 0L, item.bitrateBps ?: 0L).takeIf { it > 0L }
                },
                audioDetails = when {
                    item.hasManifestMetadata && !item.audioDetails.isNullOrBlank() -> item.audioDetails
                    else -> item.audioDetails ?: prev.audioDetails
                },
                frameRate = when {
                    item.hasManifestMetadata && item.frameRate > 0.0 -> item.frameRate
                    item.frameRate > 0.0 -> item.frameRate
                    else -> prev.frameRate
                },
                formatLabel = when {
                    item.hasManifestMetadata && !item.formatLabel.isNullOrBlank() -> item.formatLabel
                    else -> item.formatLabel ?: prev.formatLabel
                }
            )
        }

        fun upsert(raw: SniffedMediaItem) {
            val cleaned = if (!isValidNonChunkSize(raw.url, raw.sizeBytes)) {
                raw.copy(sizeBytes = null)
            } else {
                raw
            }
            val key = canonicalMediaDedupKey(cleaned.url)
            val prev = byKey[key]
            byKey[key] = if (prev == null) cleaned else mergePair(prev, cleaned)
        }

        existing.forEach { upsert(it) }
        incoming.forEach { upsert(it) }

        val mergedValues = byKey.values.toList()
        val hasHttpVideoOrStream = mergedValues.any {
            !it.url.startsWith("blob:", ignoreCase = true) &&
                (it.kind == SniffedMediaKind.VIDEO || it.kind == SniffedMediaKind.STREAM)
        }
        val masterStreams = mergedValues.filter {
            it.kind == SniffedMediaKind.STREAM &&
                !it.isVariantPlaylist &&
                (it.hasManifestMetadata || it.availableQualities.size >= 2 ||
                    isLikelyMasterPlaylistUrl(it.url) || !isLikelyVariantPlaylistUrl(it.url))
        }
        val strongMasterStreams = masterStreams.filter {
            it.hasManifestMetadata || it.availableQualities.size >= 2 || isLikelyMasterPlaylistUrl(it.url)
        }
        val masterParentKeys = masterStreams
            .mapNotNull { extractParentPathKey(it.url) }
            .toSet()

        val filtered = mergedValues.filter { item ->
            if (isBelowMinVisibleSize(item, minVisibleSizeBytes)) return@filter false
            val isVideoOrStreamBlob = item.isMseBlob ||
                (item.url.startsWith("blob:", ignoreCase = true) &&
                    (item.kind == SniffedMediaKind.VIDEO || item.kind == SniffedMediaKind.STREAM))
            if (isVideoOrStreamBlob && hasHttpVideoOrStream) return@filter false
            if (item.kind == SniffedMediaKind.STREAM) {
                val itemParentKey = extractParentPathKey(item.url)
                val looksLikeVariant = item.isVariantPlaylist ||
                    (!item.hasManifestMetadata && isLikelyVariantPlaylistUrl(item.url))
                if (looksLikeVariant) {
                    if (masterParentKeys.any { masterKey ->
                            isSameOrChildParentKey(itemParentKey, masterKey) &&
                                masterStreams.any { m -> m.url != item.url && extractParentPathKey(m.url) == masterKey }
                        }
                    ) {
                        return@filter false
                    }
                    val ref = item.refererUrl?.trim().orEmpty()
                    val title = item.title.trim()
                    val normalizedItemTitle = cleanMediaTitle(title, ref) ?: title
                    if (ref.isNotEmpty() && normalizedItemTitle.length >= 6 &&
                        strongMasterStreams.any { master ->
                            val normalizedMasterTitle = cleanMediaTitle(master.title, master.refererUrl ?: ref) ?: master.title.trim()
                            master.url != item.url &&
                                master.refererUrl?.trim().equals(ref, ignoreCase = true) &&
                                normalizedMasterTitle.equals(normalizedItemTitle, ignoreCase = true)
                        }
                    ) {
                        return@filter false
                    }
                }
            }
            true
        }
        return collapseDuplicateStreamCards(filtered).take(maxItems)
    }

    /**
     * Collapses duplicate stream cards representing the same logical stream (e.g. mirror CDNs,
     * rotating query tokens, or multiple player embeds of the same movie/episode) into a single
     * card containing the union of all discovered qualities, audio languages, and best size.
     */
    fun collapseDuplicateStreamCards(items: List<SniffedMediaItem>): List<SniffedMediaItem> {
        if (items.size <= 1) return items

        fun mergeStreamMetadata(winner: SniffedMediaItem, dup: SniffedMediaItem): SniffedMediaItem {
            val winnerValidSize = winner.sizeBytes?.takeIf { isValidNonChunkSize(winner.url, it) }
            val dupValidSize = dup.sizeBytes?.takeIf { isValidNonChunkSize(dup.url, it) }
            val mergedSize = when {
                winnerValidSize != null && dupValidSize != null -> maxOf(winnerValidSize, dupValidSize)
                else -> winnerValidSize ?: dupValidSize
            }
            val mergedEst = when {
                winner.estimatedSizeBytes != null && dup.estimatedSizeBytes != null ->
                    maxOf(winner.estimatedSizeBytes, dup.estimatedSizeBytes)
                else -> winner.estimatedSizeBytes ?: dup.estimatedSizeBytes
            }
            val mergedQualities = mergeSortedQualities(winner.availableQualities, dup.availableQualities)
            val mergedLangs = dedupeLanguages(winner.audioLanguage, dup.audioLanguage)
            val mergedQualityLabel = when {
                winner.qualityLabel.isNullOrBlank() -> dup.qualityLabel
                dup.qualityLabel.isNullOrBlank() -> winner.qualityLabel
                dup.availableQualities.size > winner.availableQualities.size -> dup.qualityLabel
                winner.availableQualities.size > dup.availableQualities.size -> winner.qualityLabel
                (dup.qualityLabel?.length ?: 0) > (winner.qualityLabel?.length ?: 0) -> dup.qualityLabel
                else -> winner.qualityLabel
            }
            return winner.copy(
                title = pickBestMediaTitle(
                    existing = winner.title,
                    candidate = dup.title,
                    mediaUrl = winner.url,
                    pageUrl = winner.refererUrl ?: dup.refererUrl
                ).ifBlank { winner.title },
                sizeBytes = mergedSize,
                estimatedSizeBytes = mergedEst,
                qualityLabel = mergedQualityLabel,
                availableQualities = mergedQualities,
                audioLanguage = mergedLangs,
                durationSeconds = maxOf(winner.durationSeconds, dup.durationSeconds),
                thumbnailUrl = winner.thumbnailUrl ?: dup.thumbnailUrl,
                codecHint = winner.codecHint?.takeIf { it.isNotBlank() } ?: dup.codecHint,
                audioDetails = winner.audioDetails?.takeIf { it.isNotBlank() } ?: dup.audioDetails,
                bitrateBps = maxOf(winner.bitrateBps ?: 0L, dup.bitrateBps ?: 0L).takeIf { it > 0L },
                frameRate = maxOf(winner.frameRate, dup.frameRate),
                formatLabel = winner.formatLabel?.takeIf { it.isNotBlank() } ?: dup.formatLabel,
                hasManifestMetadata = winner.hasManifestMetadata || dup.hasManifestMetadata,
                isPlaying = winner.isPlaying || dup.isPlaying,
                isDrmProtected = winner.isDrmProtected || dup.isDrmProtected,
                isMetadataLoading = winner.isMetadataLoading && dup.isMetadataLoading,
                detectedAtMs = maxOf(winner.detectedAtMs, dup.detectedAtMs)
            )
        }

        fun normalizeRef(raw: String?): String =
            raw.orEmpty().trim().substringBefore('#').lowercase(Locale.ROOT)

        fun normalizeTitleForGroup(item: SniffedMediaItem): String {
            val raw = item.title.trim()
            return (cleanMediaTitle(raw, item.refererUrl) ?: raw)
                .replace(Regex("""\s+"""), " ")
                .trim()
                .lowercase(Locale.ROOT)
        }

        fun durationBucket(seconds: Double): Long =
            if (seconds > 0.0) kotlin.math.round(seconds / 5.0).toLong() else 0L

        val sorted = items.sortedWith(
            compareBy<SniffedMediaItem> { mediaPriorityRank(it) }
                .thenByDescending { it.hasManifestMetadata }
                .thenByDescending { !it.isVariantPlaylist && isLikelyMasterPlaylistUrl(it.url) }
                .thenByDescending { it.availableQualities.size }
                .thenByDescending { (it.audioLanguage?.split(',')?.size ?: 0) }
                .thenByDescending { it.codecHint?.contains("H.264", ignoreCase = true) == true || it.codecHint?.contains("AVC", ignoreCase = true) == true }
                .thenByDescending { it.detectedAtMs }
        )

        val result = mutableListOf<SniffedMediaItem>()
        for (item in sorted) {
            if (item.kind != SniffedMediaKind.STREAM || item.isMseBlob) {
                result += item
                continue
            }
            val itemRef = normalizeRef(item.refererUrl)
            val itemTitle = normalizeTitleForGroup(item)
            val itemParent = extractParentPathKey(item.url)
            val itemDur = item.durationSeconds
            val itemDurBucket = durationBucket(itemDur)
            val itemFormat = item.formatLabel.orEmpty().trim().uppercase(Locale.ROOT)
            val itemQualSig = if (item.availableQualities.isNotEmpty()) {
                item.availableQualities.joinToString(",")
            } else {
                item.qualityLabel.orEmpty()
            }.trim().lowercase(Locale.ROOT)
            val itemAudioSig = item.audioLanguage.orEmpty().trim().lowercase(Locale.ROOT)

            val matchIdx = result.indexOfFirst { existing ->
                if (existing.kind != SniffedMediaKind.STREAM || existing.isMseBlob) return@indexOfFirst false
                val exRef = normalizeRef(existing.refererUrl)
                val exTitle = normalizeTitleForGroup(existing)
                val exParent = extractParentPathKey(existing.url)
                val exDur = existing.durationSeconds
                val exDurBucket = durationBucket(exDur)
                val exFormat = existing.formatLabel.orEmpty().trim().uppercase(Locale.ROOT)
                val exQualSig = if (existing.availableQualities.isNotEmpty()) {
                    existing.availableQualities.joinToString(",")
                } else {
                    existing.qualityLabel.orEmpty()
                }.trim().lowercase(Locale.ROOT)
                val exAudioSig = existing.audioLanguage.orEmpty().trim().lowercase(Locale.ROOT)

                // Never merge clearly different durations (>10s apart).
                if (exDur > 0.0 && itemDur > 0.0 && kotlin.math.abs(exDur - itemDur) > 10.0) {
                    return@indexOfFirst false
                }
                // Never merge different explicit formats (e.g. HLS vs DASH).
                if (exFormat.isNotEmpty() && itemFormat.isNotEmpty() && exFormat != itemFormat) {
                    return@indexOfFirst false
                }
                val samePage = itemRef.isNotEmpty() && itemRef == exRef
                val sameParent = itemParent != null && itemParent == exParent
                val sameTitle = itemTitle.length >= 6 && itemTitle == exTitle

                // 1. Same page + same stream title + matching duration or identical quality/audio signature (handles CDN mirrors & tokens).
                val isMirrorDuplicate = samePage && sameTitle && (
                    (itemDurBucket > 0L && itemDurBucket == exDurBucket) ||
                        (itemQualSig.isNotEmpty() && itemQualSig == exQualSig) ||
                        (itemAudioSig.isNotEmpty() && itemAudioSig == exAudioSig && itemDurBucket == exDurBucket)
                    )
                // 2. Same embed referer + same title + same parent directory (unverified/Auto duplicates).
                val isSameFolderDuplicate = samePage && sameTitle && sameParent
                isMirrorDuplicate || isSameFolderDuplicate
            }

            if (matchIdx >= 0) {
                result[matchIdx] = mergeStreamMetadata(result[matchIdx], item)
            } else {
                result += item
            }
        }
        return result
    }

    fun isMainVideoItem(item: SniffedMediaItem): Boolean = mediaPriorityRank(item) <= 2

    fun mediaPriorityRank(item: SniffedMediaItem): Int {
        val isBlob = item.url.startsWith("blob:", ignoreCase = true)
        val isVideoOrStream = item.kind == SniffedMediaKind.VIDEO || item.kind == SniffedMediaKind.STREAM
        val hasQuality = !item.qualityLabel.isNullOrBlank() || item.availableQualities.isNotEmpty()
        val hasAudio = !item.audioLanguage.isNullOrBlank()
        val hasSize = (item.sizeBytes != null && item.sizeBytes > 0L) ||
            (item.estimatedSizeBytes != null && item.estimatedSizeBytes > 0L)
        return when {
            isBlob -> 6
            isVideoOrStream && item.isPlaying && hasQuality && hasAudio && hasSize -> 0
            item.isPlaying && hasQuality && hasAudio -> 1
            item.isPlaying && hasQuality && hasSize -> 2
            item.isVariantPlaylist -> 5
            item.kind == SniffedMediaKind.AUDIO -> 4
            else -> 3
        }
    }

    fun buildMediaRescanTriggerJs(): String = """
        (function() {
            try {
                if (typeof window.__browsonResetMediaState === 'function') {
                    window.__browsonResetMediaState(false);
                }
                var frames = document.querySelectorAll('iframe');
                for (var i = 0; i < frames.length; i++) {
                    var fr = frames[i];
                    try {
                        if (fr.contentWindow) {
                            var origin = '';
                            try { if (fr.src) origin = new URL(fr.src, location.href).origin; } catch (_) {}
                            if (origin && origin !== 'null') {
                                fr.contentWindow.postMessage({ type: '__browson_rescan_media', reset: true }, origin);
                            }
                        }
                    } catch (_) {}
                }
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildDocumentStartMediaHookJs(): String = """
        (function() {
            if (window.__browsonMediaHookInstalled) return;
            window.__browsonMediaHookInstalled = true;
            var mseBlobMap = Object.create(null);
            window.__browsonMseBlobs = mseBlobMap;
            var reportedUrls = Object.create(null);
            var reportedCount = 0;
            function isSniffingEnabled() {
                return window.__browsonMediaSniffingEnabled === true;
            }

            function sendToBridge(items) {
                try {
                    if (!items || !items.length) return;
                    var bridge = window.BrowsonMediaBridge;
                    if (bridge && typeof bridge.postMessage === 'function') {
                        bridge.postMessage(JSON.stringify({ items: items }));
                    }
                } catch (_) {}
            }

            function normalizeFoundUrl(raw) {
                if (!raw || typeof raw !== 'string') return '';
                var u = raw.trim()
                    .replace(/\\u0026/gi, '&')
                    .replace(/\\u002f/gi, '/')
                    .replace(/\\u003f/gi, '?')
                    .replace(/\\u003d/gi, '=')
                    .replace(/\\\//g, '/')
                    .replace(/&amp;/gi, '&');
                if (u.indexOf('//') === 0) {
                    u = (location.protocol || 'https:') + u;
                } else if (u.charAt(0) === '/' && location && location.origin) {
                    u = location.origin + u;
                }
                return u;
            }

            function looksLikeMediaUrl(u) {
                if (!u) return false;
                var lower = u.toLowerCase();
                if (lower.indexOf('http://') !== 0 && lower.indexOf('https://') !== 0) return false;
                if (/\.(?:ts|m4s|vtt|srt|ass|ttml|key|js|css|png|jpg|jpeg|webp|gif|svg|woff2?)(?:$|[?#])/i.test(lower)) return false;
                if (/(?:doubleclick|googlesyndication|pagead|popads|exoclick|acscdn|cloudflareinsights)/i.test(lower)) return false;
                if (/\.(?:m3u8?|mpd|mp4|webm|m4v|mov|mkv|avi|flv|3gp|mp3|m4a|aac|opus|flac|ogg|wav|weba)(?:$|[?#])/i.test(lower)) return true;
                if (lower.indexOf('.m3u8') !== -1 || lower.indexOf('.mpd') !== -1) return true;
                if (/\/(?:master|playlist|manifest|index|chunklist)\.(?:txt|m3u8?|mpd)(?:$|[?#])/i.test(lower)) return true;
                if (/[?&](?:mime=(?:video|audio|application(?:%2f|\/)(?:vnd\.apple\.mpegurl|dash(?:\+|%2b)xml))|type=(?:m3u8|mpd|hls|dash)|format=(?:hls|dash|m3u8|mpd))/i.test(lower)) return true;
                return false;
            }

            function parseContentRangeTotal(headerVal) {
                if (!headerVal) return 0;
                var m = String(headerVal).match(/bytes\s+\d+-\d+\/(\d+)/i);
                return m ? (parseInt(m[1], 10) || 0) : 0;
            }

            function parseIsoDurationInJs(raw) {
                if (!raw) return 0;
                var m = String(raw).trim().match(/P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?/i);
                if (!m) return 0;
                return (parseFloat(m[1]) || 0) * 86400 + (parseFloat(m[2]) || 0) * 3600 + (parseFloat(m[3]) || 0) * 60 + (parseFloat(m[4]) || 0);
            }

            function normalizeBucketHeight(w, h) {
                var eff = (w > 0 && h > 0 && w < h) ? Math.min(w, h) : h;
                if (eff >= 4320) return '8K';
                if (eff >= 2160) return '4K';
                if (eff >= 1440) return '1440p';
                if (eff >= 120) return eff + 'p';
                return '';
            }

            var reportedTitles = Object.create(null);

            function isJunkMediaTitle(raw) {
                var t = String(raw || '').replace(/[\u200B-\u200F\u202A-\u202E\uFEFF]/g, '').replace(/\s+/g, ' ').trim();
                if (!t) return true;
                var l = t.replace(/[.…]+$/, '').trim().toLowerCase();
                if (!l || l.indexOf('http://') === 0 || l.indexOf('https://') === 0 || l.indexOf('blob:') === 0) return true;
                if (/^(?:video|audio|stream|media|hls|dash|hls stream|dash stream|playlist|master|index|manifest|chunklist|videoplayback|player|video player|audio player|online player|web player|jw player|stream player|html5 video|media player|embed|embedded|embed player|embedded player|embedded video|iframe|iframe player|play|play video|pause|watch|watch video|watch online|loading|please wait|buffering|untitled|no title|no video|unknown|default|error|404|not found|media not found|just a moment|cloudflare|download|click to play|fullscreen|mute|unmute|live|live stream|source|file|prog_index|mono|muxed|blob|seg|segment|chunk|init|hd|sd|fhd|uhd|auto|\d{3,4}p|4k|2k)$/.test(l)) return true;
                var w = l.split(' ').filter(Boolean);
                if (w.length >= 1 && w.length <= 3 && w.every(function(tok) { return /^(?:video|audio|media|stream|player|embed|embedded|html5|iframe|hls|dash|playlist|master|index|manifest|live|play|loading|untitled|unknown|default)$/.test(tok); })) return true;
                if (/^(?:[0-9a-f]{16,}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9_\-.]{5,})$/i.test(l)) return true;
                return false;
            }

            function decodeJsTitleEntities(raw) {
                return String(raw || '')
                    .replace(/\\u0026/gi, '&')
                    .replace(/&amp;/gi, '&')
                    .replace(/&quot;/gi, '"')
                    .replace(/&#0?39;/g, "'")
                    .replace(/&apos;/gi, "'")
                    .replace(/&lt;/gi, '<')
                    .replace(/&gt;/gi, '>')
                    .replace(/&nbsp;/gi, ' ')
                    .replace(/&ndash;/gi, '-')
                    .replace(/&mdash;/gi, '-')
                    .replace(/&rsquo;|&lsquo;/gi, "'")
                    .replace(/&rdquo;|&ldquo;/gi, '"')
                    .replace(/\s+/g, ' ')
                    .trim();
            }

            function extractBestPageTitle(root, fallbackTitle) {
                try {
                    if (root && root.querySelectorAll) {
                        var ldScripts = root.querySelectorAll('script[type="application/ld+json"]');
                        for (var s = 0; s < ldScripts.length; s++) {
                            var txt = ldScripts[s].textContent || '';
                            if (!txt) continue;
                            var mLd = txt.match(/"@type"\s*:\s*"(?:VideoObject|Movie|TVEpisode|AudioObject|MediaObject)"[\s\S]{0,600}?"name"\s*:\s*"((?:\\.|[^"\\]){3,180})"/i) ||
                                txt.match(/"name"\s*:\s*"((?:\\.|[^"\\]){3,180})"[\s\S]{0,400}?"@type"\s*:\s*"(?:VideoObject|Movie|TVEpisode|AudioObject|MediaObject)"/i);
                            if (mLd && mLd[1]) {
                                var ldName = decodeJsTitleEntities(mLd[1].replace(/\\"/g, '"').replace(/\\\//g, '/'));
                                if (!isJunkMediaTitle(ldName)) return ldName;
                            }
                        }
                        var metas = root.querySelectorAll('meta[property="og:title"], meta[name="twitter:title"], meta[itemprop="name"], meta[name="title"]');
                        for (var m = 0; m < metas.length; m++) {
                            var mv = decodeJsTitleEntities(metas[m].getAttribute('content') || '');
                            if (!isJunkMediaTitle(mv)) return mv;
                        }
                        var headings = root.querySelectorAll('.jw-title-primary, .ytp-title-link, .plyr__title, .art-info-title, .video-title, .media-title, [itemprop="name"], h1');
                        for (var h = 0; h < headings.length && h < 8; h++) {
                            var hv = decodeJsTitleEntities(headings[h].textContent || '');
                            if (hv.length >= 3 && hv.length <= 180 && !isJunkMediaTitle(hv)) return hv;
                        }
                    }
                } catch (_) {}
                var dt = decodeJsTitleEntities(fallbackTitle || '');
                return isJunkMediaTitle(dt) ? '' : dt;
            }

            function pickElementTitle(el, docTitle) {
                if (el && el.getAttribute) {
                    var attrs = ['data-title', 'data-video-title', 'data-media-title', 'data-name', 'data-filename', 'title', 'aria-label'];
                    for (var ai = 0; ai < attrs.length; ai++) {
                        var av = decodeJsTitleEntities(el.getAttribute(attrs[ai]) || '');
                        if (av.length >= 2 && av.length <= 180 && !isJunkMediaTitle(av)) return av;
                    }
                }
                return docTitle || '';
            }

            function reportItem(url, kind, mime, quality, sizeBytes, audioLang, isMseBlob, isVariantPlaylist, isPlaying, availableQualities, hasManifestMetadata, durationSec, extra, titleHint) {
                var u = (url || '').trim();
                if (!u || u.indexOf('data:') === 0) return;
                if (u.indexOf('blob:') === 0 && mseBlobMap[u]) {
                    isMseBlob = true;
                }
                var ex = extra || {};
                var playingFlag = !!isPlaying;
                var quals = Array.isArray(availableQualities) ? availableQualities.filter(Boolean) : [];
                var manifestFlag = !!hasManifestMetadata;
                var drmFlag = !!ex.isDrmProtected;
                var bestDocTitle = '';
                try { bestDocTitle = extractBestPageTitle(document, document.title || ''); } catch (_) {}
                var cleanHint = decodeJsTitleEntities(titleHint || '');
                var title = (!isJunkMediaTitle(cleanHint) ? cleanHint : bestDocTitle) || '';
                var hasBetterTitle = !!title && reportedTitles[u] !== title;
                var key = u + '|' + (mime || '') + '|' + (quality || '') + '|' + (audioLang || '') + '|' + quals.join(',') + '|' + (playingFlag ? '1' : '0') + '|' + (manifestFlag ? '1' : '0') + '|' + (isVariantPlaylist ? 'v' : 'm') + '|' + (drmFlag ? 'd' : 'c');
                if (reportedUrls[key] && !hasBetterTitle) return;
                if (reportedCount >= 500) {
                    reportedUrls = Object.create(null);
                    reportedTitles = Object.create(null);
                    reportedCount = 0;
                }
                reportedUrls[key] = true;
                if (title) reportedTitles[u] = title;
                reportedCount++;
                var ref = '';
                try { ref = location.href || ''; } catch (_) {}
                sendToBridge([{
                    url: u,
                    kind: kind || '',
                    title: title,
                    mime: (mime || '').trim(),
                    quality: (quality || '').trim(),
                    sizeBytes: sizeBytes > 0 ? sizeBytes : 0,
                    audioLanguage: (audioLang || '').trim(),
                    refererUrl: ref,
                    isMseBlob: !!isMseBlob,
                    isVariantPlaylist: !!isVariantPlaylist,
                    isPlaying: playingFlag,
                    availableQualities: quals,
                    hasManifestMetadata: manifestFlag,
                    durationSeconds: durationSec > 0 ? durationSec : 0,
                    isDrmProtected: drmFlag,
                    isLive: (typeof ex.isLive === 'boolean') ? ex.isLive : null,
                    codecHint: (ex.codecHint || '').trim(),
                    bitrateBps: ex.bitrateBps > 0 ? ex.bitrateBps : 0,
                    audioDetails: (ex.audioDetails || '').trim(),
                    frameRate: ex.frameRate > 0 ? ex.frameRate : 0,
                    formatLabel: (ex.formatLabel || '').trim()
                }]);
            }

            function parseHlsManifestInJs(bodyText) {
                var lines = String(bodyText || '').split(/\r?\n/);
                var heights = [];
                var seenH = {};
                var bestH = 0;
                var bestBw = 0;
                var bestAvgBw = 0;
                var bestCodecs = '';
                var bestFps = 0;
                var langs = [];
                var seenL = {};
                var channels = [];
                var seenCh = {};
                var hasStreamInf = false;
                var hasMedia = false;
                var hasExtInf = false;
                var hasEndList = false;
                var isVod = false;
                var isDrm = false;
                var dur = 0;
                var pendingInf = false;
                for (var i = 0; i < lines.length; i++) {
                    var ln = lines[i].trim();
                    if (!ln) continue;
                    if (pendingInf && ln.charAt(0) !== '#') {
                        var hm = ln.match(/(?:^|[/_-])(4320|2160|1440|1080|720|540|480|360|240|144)p(?:[^a-z0-9]|$)/i);
                        if (hm) {
                            var ih = parseInt(hm[1], 10) || 0;
                            if (ih >= 120 && !seenH[ih]) { seenH[ih] = true; heights.push(ih); }
                            if (ih > bestH) bestH = ih;
                        }
                        pendingInf = false;
                        continue;
                    }
                    if (/^#EXT-X-ENDLIST/i.test(ln)) {
                        hasEndList = true;
                    } else if (/^#EXT-X-PLAYLIST-TYPE:\s*VOD/i.test(ln)) {
                        isVod = true;
                    } else if (/^#EXT-X-(?:SESSION-)?KEY:/i.test(ln)) {
                        var mm = ln.match(/METHOD=([^,\s]+)/i);
                        var meth = mm ? mm[1].toUpperCase() : '';
                        if (meth && meth !== 'NONE' && meth !== 'AES-128') isDrm = true;
                        if (/(?:widevine|playready|fairplay|edef8ba9|9a04f079|skd:\/\/)/i.test(ln)) isDrm = true;
                    } else if (/^#EXT-X-STREAM-INF:/i.test(ln)) {
                        hasStreamInf = true;
                        var h = 0;
                        var mr = ln.match(/RESOLUTION=(\d+)x(\d+)/i);
                        if (mr) {
                            var rw = parseInt(mr[1], 10) || 0;
                            var rh = parseInt(mr[2], 10) || 0;
                            h = (rw > 0 && rh > 0 && rw < rh) ? Math.min(rw, rh) : rh;
                            if (h >= 120 && !seenH[h]) { seenH[h] = true; heights.push(h); }
                        } else {
                            pendingInf = true;
                        }
                        var mPeak = ln.match(/(?:^|,)\s*BANDWIDTH=(\d+)/i);
                        var mAvg = ln.match(/AVERAGE-BANDWIDTH=(\d+)/i);
                        var peak = mPeak ? (parseInt(mPeak[1], 10) || 0) : 0;
                        var avg = mAvg ? (parseInt(mAvg[1], 10) || 0) : 0;
                        var bw = peak > 0 ? peak : avg;
                        var mCod = ln.match(/CODECS="([^"]+)"/i);
                        var mFps = ln.match(/FRAME-RATE=([0-9]+(?:\.[0-9]+)?)/i);
                        if (h > bestH || (h === bestH && bw > bestBw)) {
                            bestH = h;
                            bestBw = bw;
                            bestAvgBw = avg > 0 ? avg : bw;
                            if (mCod && mCod[1]) bestCodecs = mCod[1];
                            if (mFps && mFps[1]) bestFps = parseFloat(mFps[1]) || 0;
                        }
                    } else if (/^#EXT-X-MEDIA:/i.test(ln) && /TYPE=AUDIO/i.test(ln)) {
                        hasMedia = true;
                        var ml = ln.match(/LANGUAGE="([^"]+)"/i) || ln.match(/ASSOC-LANGUAGE="([^"]+)"/i) || ln.match(/NAME="([^"]+)"/i);
                        if (ml && ml[1]) {
                            var lv = ml[1].trim();
                            var lk = lv.toLowerCase();
                            if (lv && !seenL[lk]) { seenL[lk] = true; langs.push(lv); }
                        }
                        var mCh = ln.match(/CHANNELS="([^"]+)"/i);
                        if (mCh && mCh[1]) {
                            var chv = mCh[1].trim();
                            if (!seenCh[chv]) { seenCh[chv] = true; channels.push(chv); }
                        }
                    } else if (/^#EXTINF:/i.test(ln)) {
                        hasExtInf = true;
                        var md = ln.match(/^#EXTINF:([0-9]+(?:\.[0-9]+)?)/i);
                        if (md) dur += parseFloat(md[1]) || 0;
                    }
                }
                heights.sort(function(a, b) { return b - a; });
                var quals = heights.map(function(hv) { return normalizeBucketHeight(0, hv); }).filter(Boolean);
                var qLabel = '';
                if (quals.length > 1) {
                    qLabel = quals.slice(0, 6).join(' / ');
                    if (bestBw >= 1000000) qLabel += ' (' + (bestBw / 1000000).toFixed(1) + ' Mbps)';
                    else if (bestBw > 0) qLabel += ' (' + Math.max(1, Math.round(bestBw / 1000)) + ' kbps)';
                } else if (quals.length === 1) {
                    qLabel = quals[0];
                    if (bestBw >= 1000000) qLabel += ' • ' + (bestBw / 1000000).toFixed(1) + ' Mbps';
                    else if (bestBw > 0) qLabel += ' • ' + Math.max(1, Math.round(bestBw / 1000)) + ' kbps';
                }
                var isMaster = hasStreamInf || hasMedia;
                var isVariantOnly = hasExtInf && !isMaster;
                var isLive = hasExtInf && !hasEndList && !isVod;
                return {
                    isMaster: isMaster,
                    isVariantOnly: isVariantOnly,
                    quality: qLabel,
                    quals: quals,
                    audioLang: langs.join(', '),
                    durationSec: dur,
                    hasMetadata: isMaster || hasExtInf,
                    isDrmProtected: isDrm,
                    isLive: isLive,
                    codecHint: bestCodecs,
                    bitrateBps: bestAvgBw > 0 ? bestAvgBw : bestBw,
                    audioDetails: channels.join(', '),
                    frameRate: bestFps,
                    formatLabel: 'HLS'
                };
            }

            function parseDashManifestInJs(bodyText) {
                var txt = String(bodyText || '');
                var isLive = /\btype\s*=\s*"dynamic"/i.test(txt);
                var isDrm = /(?:edef8ba9|9a04f079|e2719d58|94ce86fb|mp4protection|cenc|cbcs)/i.test(txt) && /<ContentProtection\b/i.test(txt);
                var dur = 0;
                var mDur = txt.match(/mediaPresentationDuration\s*=\s*"([^"]+)"/i);
                if (mDur && mDur[1]) dur = parseIsoDurationInJs(mDur[1]);
                if (dur <= 0) {
                    var pRe = /<Period\b[^>]*\bduration\s*=\s*"([^"]+)"/gi;
                    var pm;
                    while ((pm = pRe.exec(txt)) !== null) dur += parseIsoDurationInJs(pm[1]);
                }
                var heights = [];
                var seenH = {};
                var bestH = 0;
                var bestVideoBw = 0;
                var bestAudioBw = 0;
                var bestCodecs = '';
                var bestFps = 0;
                var langs = [];
                var seenL = {};
                var channels = [];
                var seenCh = {};
                var adaptRe = /<AdaptationSet\b([^>]*)(?:>([\s\S]*?)<\/AdaptationSet>|\/>)/gi;
                var am;
                while ((am = adaptRe.exec(txt)) !== null) {
                    var aAttrs = am[1] || '';
                    var aBody = am[2] || '';
                    var isAudio = /contentType\s*=\s*"audio"/i.test(aAttrs) || /mimeType\s*=\s*"audio\//i.test(aAttrs) || /mimeType\s*=\s*"audio\//i.test(aBody);
                    var aLangM = aAttrs.match(/\blang\s*=\s*"([^"]+)"/i);
                    var aLabelM = aBody.match(/<Label[^>]*>([^<]+)<\/Label>/i);
                    if (isAudio) {
                        var lv = (aLangM && aLangM[1]) || (aLabelM && aLabelM[1]) || '';
                        lv = lv.trim();
                        if (lv && lv.toLowerCase() !== 'und' && !seenL[lv.toLowerCase()]) { seenL[lv.toLowerCase()] = true; langs.push(lv); }
                        var chRe = /<AudioChannelConfiguration\b[^>]*\bvalue\s*=\s*"([^"]+)"/gi;
                        var chm;
                        while ((chm = chRe.exec(aBody)) !== null) {
                            var cv = chm[1].trim();
                            if (cv && !seenCh[cv]) { seenCh[cv] = true; channels.push(cv); }
                        }
                    }
                    if (dur <= 0) {
                        var stM = aBody.match(/<SegmentTemplate\b[^>]*\btimescale\s*=\s*"(\d+)"/i);
                        var ts = stM ? (parseInt(stM[1], 10) || 1) : 1;
                        var sRe = /<S\b([^>]*)\/?>/gi;
                        var sm;
                        var totalTicks = 0;
                        while ((sm = sRe.exec(aBody)) !== null) {
                            var dm = sm[1].match(/\bd\s*=\s*"(\d+)"/i);
                            var rm = sm[1].match(/\br\s*=\s*"(\d+)"/i);
                            if (dm) totalTicks += (parseInt(dm[1], 10) || 0) * ((rm ? parseInt(rm[1], 10) : 0) + 1);
                        }
                        if (totalTicks > 0 && ts > 0) dur = totalTicks / ts;
                    }
                    var repRe = /<Representation\b([^>]+)>/gi;
                    var rm2;
                    while ((rm2 = repRe.exec(aBody)) !== null) {
                        var ra = rm2[1] || '';
                        var bwM = ra.match(/\bbandwidth\s*=\s*"(\d+)"/i);
                        var bw = bwM ? (parseInt(bwM[1], 10) || 0) : 0;
                        if (isAudio) {
                            if (bw > bestAudioBw) bestAudioBw = bw;
                            var rlM = ra.match(/\blang\s*=\s*"([^"]+)"/i);
                            if (rlM && rlM[1]) {
                                var rlv = rlM[1].trim();
                                if (rlv && rlv.toLowerCase() !== 'und' && !seenL[rlv.toLowerCase()]) { seenL[rlv.toLowerCase()] = true; langs.push(rlv); }
                            }
                        } else {
                            var wM = ra.match(/\bwidth\s*=\s*"(\d+)"/i);
                            var hM = ra.match(/\bheight\s*=\s*"(\d+)"/i);
                            var rw = wM ? (parseInt(wM[1], 10) || 0) : 0;
                            var rh = hM ? (parseInt(hM[1], 10) || 0) : 0;
                            var h = (rw > 0 && rh > 0 && rw < rh) ? Math.min(rw, rh) : rh;
                            if (h >= 120 && !seenH[h]) { seenH[h] = true; heights.push(h); }
                            if (h > bestH || (h === bestH && bw > bestVideoBw)) {
                                bestH = h;
                                bestVideoBw = bw;
                                var cM = ra.match(/\bcodecs\s*=\s*"([^"]+)"/i) || aAttrs.match(/\bcodecs\s*=\s*"([^"]+)"/i);
                                if (cM && cM[1]) bestCodecs = cM[1];
                                var fM = ra.match(/\bframeRate\s*=\s*"([^"]+)"/i) || aAttrs.match(/\bframeRate\s*=\s*"([^"]+)"/i);
                                if (fM && fM[1]) {
                                    var fv = fM[1].indexOf('/') !== -1
                                        ? ((parseFloat(fM[1].split('/')[0]) || 0) / (parseFloat(fM[1].split('/')[1]) || 1))
                                        : (parseFloat(fM[1]) || 0);
                                    if (fv > 0 && fv <= 240) bestFps = fv;
                                }
                            }
                        }
                    }
                }
                heights.sort(function(a, b) { return b - a; });
                var quals = heights.map(function(hv) { return normalizeBucketHeight(0, hv); }).filter(Boolean);
                var totalBw = bestVideoBw + bestAudioBw;
                var qLabel = '';
                if (quals.length > 1) {
                    qLabel = quals.slice(0, 6).join(' / ');
                    if (bestVideoBw >= 1000000) qLabel += ' (' + (bestVideoBw / 1000000).toFixed(1) + ' Mbps)';
                    else if (bestVideoBw > 0) qLabel += ' (' + Math.max(1, Math.round(bestVideoBw / 1000)) + ' kbps)';
                } else if (quals.length === 1) {
                    qLabel = quals[0];
                    if (bestVideoBw >= 1000000) qLabel += ' • ' + (bestVideoBw / 1000000).toFixed(1) + ' Mbps';
                    else if (bestVideoBw > 0) qLabel += ' • ' + Math.max(1, Math.round(bestVideoBw / 1000)) + ' kbps';
                }
                return {
                    quality: qLabel,
                    quals: quals,
                    audioLang: langs.join(', '),
                    durationSec: dur,
                    hasMetadata: quals.length > 0 || langs.length > 0 || dur > 0 || bestVideoBw > 0,
                    isDrmProtected: isDrm,
                    isLive: isLive,
                    codecHint: bestCodecs,
                    bitrateBps: totalBw > 0 ? totalBw : bestVideoBw,
                    audioDetails: channels.join(', '),
                    frameRate: bestFps,
                    formatLabel: 'DASH'
                };
            }

            function extractNearbyObjectHints(text, startIdx, endIdx) {
                var q = '';
                var lang = '';
                var size = 0;
                var dur = 0;
                var bw = 0;
                var codecs = '';
                try {
                    var lo = Math.max(0, startIdx - 140);
                    var hi = Math.min(text.length, endIdx + 220);
                    var ctx = text.slice(lo, hi);
                    var mq = ctx.match(/(?:"|'|)(?:label|quality|res|resolution|height)(?:"|'|)\s*[:=]\s*(?:"([^"]{1,24})"|'([^']{1,24})'|(\d{3,4}))/i);
                    if (mq) q = (mq[1] || mq[2] || mq[3] || '').trim();
                    var ml = ctx.match(/(?:"|'|)(?:lang|language|audio|audiolang|audio_lang|language_code|alang|srclang|dub)(?:"|'|)\s*[:=]\s*(?:"([^"]{2,32})"|'([^']{2,32})')/i);
                    if (ml) lang = (ml[1] || ml[2] || '').trim();
                    var ms = ctx.match(/(?:"|'|)(?:filesize|file_size|size|bytes|contentLength)(?:"|'|)\s*[:=]\s*(?:"(\d{5,12})"|(\d{5,12}))/i);
                    if (ms) size = parseInt(ms[1] || ms[2] || '0', 10) || 0;
                    var md = ctx.match(/(?:"|'|)(?:duration|lengthSeconds|dur)(?:"|'|)\s*[:=]\s*(?:"(\d+(?:\.\d+)?)"|(\d+(?:\.\d+)?))/i);
                    if (md) dur = parseFloat(md[1] || md[2] || '0') || 0;
                    var mb = ctx.match(/(?:"|'|)(?:bitrate|bandwidth|bps)(?:"|'|)\s*[:=]\s*(?:"(\d{4,10})"|(\d{4,10}))/i);
                    if (mb) bw = parseInt(mb[1] || mb[2] || '0', 10) || 0;
                    var mc = ctx.match(/(?:"|'|)(?:codecs|codec)(?:"|'|)\s*[:=]\s*(?:"([^"]{2,40})"|'([^']{2,40})')/i);
                    if (mc) codecs = (mc[1] || mc[2] || '').trim();
                } catch (_) {}
                return { quality: q, audioLang: lang, sizeBytes: size, durationSec: dur, bitrateBps: bw, codecHint: codecs };
            }

            function scanTextForMediaUrls(text) {
                if (!text || typeof text !== 'string') return;
                var slice = text.length > 350000 ? text.slice(0, 350000) : text;
                var re = /https?:(?:\\\/|\\u002f|\/){2}(?:\\\/|\\u002f|[^\s"'<>\\`\)\]])+?(?:\.m3u8?|\.mpd|\.mp4|\.webm|\.mkv|\.m4v|\.avi|\.flv|\.3gp|\.mp3|\.m4a|\.ogg|\.wav|\.weba)(?:(?:\\\/|\\u002f|\\u0026|\\u003f|\\u003d|[^\s"'<>\\`\)\]])*)?/gi;
                var m;
                var count = 0;
                while ((m = re.exec(slice)) !== null && count < 30) {
                    var candidate = normalizeFoundUrl(m[0]);
                    if (looksLikeMediaUrl(candidate)) {
                        count++;
                        var isStream = /\.m3u8?|\.mpd/i.test(candidate);
                        var hints = extractNearbyObjectHints(slice, m.index, m.index + m[0].length);
                        reportItem(
                            candidate,
                            isStream ? 'stream' : '',
                            '',
                            hints.quality,
                            hints.sizeBytes,
                            hints.audioLang,
                            false,
                            false,
                            false,
                            [],
                            false,
                            hints.durationSec,
                            { codecHint: hints.codecHint, bitrateBps: hints.bitrateBps }
                        );
                    }
                }
            }

            function inspectTextPayload(reqUrl, contentType, bodyText) {
                if (!bodyText || typeof bodyText !== 'string') return;
                var trimmed = bodyText.replace(/^\uFEFF/, '').trimStart();
                if (trimmed.indexOf('#EXTM3U') === 0) {
                    var hls = parseHlsManifestInJs(trimmed);
                    reportItem(
                        reqUrl,
                        'stream',
                        'application/vnd.apple.mpegurl',
                        hls.quality,
                        0,
                        hls.audioLang,
                        false,
                        hls.isVariantOnly,
                        false,
                        hls.quals,
                        hls.hasMetadata,
                        hls.durationSec,
                        {
                            isDrmProtected: hls.isDrmProtected,
                            isLive: hls.isLive,
                            codecHint: hls.codecHint,
                            bitrateBps: hls.bitrateBps,
                            audioDetails: hls.audioDetails,
                            frameRate: hls.frameRate,
                            formatLabel: hls.formatLabel
                        }
                    );
                    return;
                }
                var head = trimmed.length > 4096 ? trimmed.slice(0, 4096) : trimmed;
                if (/<mpd(?:\s|>|\/)/i.test(head) && (head.indexOf('<') === 0)) {
                    var dash = parseDashManifestInJs(trimmed);
                    reportItem(
                        reqUrl,
                        'stream',
                        'application/dash+xml',
                        dash.quality,
                        0,
                        dash.audioLang,
                        false,
                        false,
                        false,
                        dash.quals,
                        dash.hasMetadata,
                        dash.durationSec,
                        {
                            isDrmProtected: dash.isDrmProtected,
                            isLive: dash.isLive,
                            codecHint: dash.codecHint,
                            bitrateBps: dash.bitrateBps,
                            audioDetails: dash.audioDetails,
                            frameRate: dash.frameRate,
                            formatLabel: dash.formatLabel
                        }
                    );
                    return;
                }
                if (contentType && (contentType.indexOf('json') !== -1 ||
                    /(?:\/api\/|\/ajax\/|source|server|stream|embed|episode|watch|play)/i.test(reqUrl))) {
                    scanTextForMediaUrls(bodyText);
                }
            }

            try {
                if (window.URL && typeof window.URL.createObjectURL === 'function') {
                    var origCreateObjectUrl = window.URL.createObjectURL;
                    window.URL.createObjectURL = function(obj) {
                        var blobUrl = origCreateObjectUrl.apply(this, arguments);
                        if (!isSniffingEnabled()) return blobUrl;
                        try {
                            if (typeof MediaSource !== 'undefined' && obj instanceof MediaSource && typeof blobUrl === 'string') {
                                mseBlobMap[blobUrl] = true;
                            }
                        } catch (_) {}
                        return blobUrl;
                    };
                }
            } catch (_) {}

            function shouldSkipTextPayloadScan(url, contentType) {
                var ct = String(contentType || '').toLowerCase();
                if (ct.indexOf('event-stream') !== -1) return true;
                var u = String(url || '').toLowerCase();
                if (!u) return false;
                if (u.indexOf('streamgenerate') !== -1 ||
                    u.indexOf('batchexecute') !== -1 ||
                    u.indexOf('/_/bardchatui/') !== -1 ||
                    u.indexOf('generatecontent') !== -1) {
                    return true;
                }
                if (/^https?:\/\/(?:gemini|bard|accounts|aistudio)\.google\.com(?:[/:?#]|$)/i.test(u) ||
                    /^https?:\/\/[^/]*\.clients6\.google\.com(?:[/:?#]|$)/i.test(u)) {
                    return true;
                }
                return false;
            }

            try {
                if (typeof window.fetch === 'function') {
                    var origFetch = window.fetch;
                    window.fetch = function(input, init) {
                        if (!isSniffingEnabled()) {
                            return origFetch.apply(this, arguments);
                        }
                        var reqUrl = '';
                        try {
                            reqUrl = typeof input === 'string' ? input : (input && input.url ? input.url : '');
                            reqUrl = normalizeFoundUrl(reqUrl);
                            if (looksLikeMediaUrl(reqUrl)) {
                                reportItem(reqUrl, '', '', '', 0, '', false, false);
                            }
                        } catch (_) {}
                        return origFetch.apply(this, arguments).then(function(resp) {
                            try {
                                var finalUrl = normalizeFoundUrl((resp && resp.url) || reqUrl);
                                var ct = (resp && resp.headers && resp.headers.get('content-type') || '').toLowerCase();
                                var clRaw = parseInt((resp && resp.headers && resp.headers.get('content-length')) || '0', 10) || 0;
                                var crTotal = parseContentRangeTotal(resp && resp.headers && resp.headers.get('content-range'));
                                var cl = crTotal > 0 ? crTotal : clRaw;
                                var clang = (resp && resp.headers && resp.headers.get('content-language') || '').trim();
                                if (ct.indexOf('mpegurl') !== -1 || ct.indexOf('dash+xml') !== -1 ||
                                    ((ct.indexOf('video/') === 0 || ct.indexOf('audio/') === 0) && ct.indexOf('mp2t') === -1)) {
                                    reportItem(finalUrl, '', ct.split(';')[0].trim(), '', cl, clang, false, false);
                                } else if (finalUrl && looksLikeMediaUrl(finalUrl)) {
                                    reportItem(finalUrl, '', ct.split(';')[0].trim(), '', cl, clang, false, false);
                                } else if (resp && resp.clone &&
                                    !shouldSkipTextPayloadScan(finalUrl, ct) &&
                                    (ct === '' || ct.indexOf('text/') === 0 || ct.indexOf('json') !== -1 ||
                                        ct.indexOf('xml') !== -1 || ct.indexOf('octet-stream') !== -1)) {
                                    var isManifestHint = /(?:m3u|mpd|playlist|master|manifest|chunklist|dash|hls|\.txt(?:$|\?))/i.test(finalUrl);
                                    var withinScanLimit = clRaw === 0 || clRaw <= 1048576;
                                    var isStructuredText = ct.indexOf('json') !== -1 ||
                                        ct.indexOf('xml') !== -1 ||
                                        ct.indexOf('text/plain') === 0;
                                    var shouldRead = withinScanLimit && (
                                        isManifestHint ||
                                        isStructuredText ||
                                        /(?:index[-_]|\/api\/|\/ajax\/|source|server|embed|episode|watch|player|video|media|play|stream|load|get)/i.test(finalUrl)
                                    );
                                    if (shouldRead) {
                                        resp.clone().text().then(function(txt) {
                                            if (txt && txt.length <= 1048576) {
                                                inspectTextPayload(finalUrl, ct, txt);
                                            }
                                        }).catch(function() {});
                                    }
                                }
                            } catch (_) {}
                            return resp;
                        });
                    };
                }
            } catch (_) {}

            try {
                if (typeof XMLHttpRequest !== 'undefined' && XMLHttpRequest.prototype) {
                    var origOpen = XMLHttpRequest.prototype.open;
                    var origSend = XMLHttpRequest.prototype.send;
                    XMLHttpRequest.prototype.open = function(method, url) {
                        if (isSniffingEnabled()) {
                            try {
                                this.__browsonReqUrl = normalizeFoundUrl(typeof url === 'string' ? url : String(url || ''));
                            } catch (_) {}
                        }
                        return origOpen.apply(this, arguments);
                    };
                    XMLHttpRequest.prototype.send = function() {
                        if (!isSniffingEnabled()) {
                            return origSend.apply(this, arguments);
                        }
                        try {
                            var xhr = this;
                            if (!xhr.__browsonListenerBound) {
                                xhr.__browsonListenerBound = true;
                                xhr.addEventListener('loadend', function() {
                                    if (!isSniffingEnabled()) return;
                                    try {
                                        var finalUrl = normalizeFoundUrl(xhr.responseURL || xhr.__browsonReqUrl || '');
                                        if (!finalUrl) return;
                                        var ct = (xhr.getResponseHeader('content-type') || '').toLowerCase();
                                        var clRaw = parseInt(xhr.getResponseHeader('content-length') || '0', 10) || 0;
                                        var crTotal = parseContentRangeTotal(xhr.getResponseHeader('content-range'));
                                        var cl = crTotal > 0 ? crTotal : clRaw;
                                        var clang = (xhr.getResponseHeader('content-language') || '').trim();
                                        if (ct.indexOf('mpegurl') !== -1 || ct.indexOf('dash+xml') !== -1 ||
                                            ((ct.indexOf('video/') === 0 || ct.indexOf('audio/') === 0) && ct.indexOf('mp2t') === -1)) {
                                            reportItem(finalUrl, '', ct.split(';')[0].trim(), '', cl, clang, false, false);
                                        } else if (looksLikeMediaUrl(finalUrl)) {
                                            reportItem(finalUrl, '', ct.split(';')[0].trim(), '', cl, clang, false, false);
                                        } else if (!shouldSkipTextPayloadScan(finalUrl, ct) &&
                                            (xhr.responseType === '' || xhr.responseType === 'text') &&
                                            typeof xhr.responseText === 'string' && xhr.responseText.length <= 1048576) {
                                            var isManifestHintXhr = /(?:m3u|mpd|playlist|master|manifest|chunklist|dash|hls|\.txt(?:$|\?))/i.test(finalUrl);
                                            var withinScanLimitXhr = clRaw === 0 || clRaw <= 1048576;
                                            var isStructuredTextXhr = ct.indexOf('json') !== -1 ||
                                                ct.indexOf('xml') !== -1 ||
                                                ct.indexOf('text/plain') === 0;
                                            var shouldReadXhr = withinScanLimitXhr && (
                                                isManifestHintXhr ||
                                                isStructuredTextXhr ||
                                                /(?:index[-_]|\/api\/|\/ajax\/|source|server|embed|episode|watch|player|video|media|play|stream|load|get)/i.test(finalUrl)
                                            );
                                            if (shouldReadXhr) {
                                                inspectTextPayload(finalUrl, ct, xhr.responseText);
                                            }
                                        }
                                    } catch (_) {}
                                });
                            }
                        } catch (_) {}
                        return origSend.apply(this, arguments);
                    };
                }
            } catch (_) {}

            function scanLocalMediaElements(includeScripts) {
                try {
                    var els = document.querySelectorAll('video, audio');
                    var docTitle = extractBestPageTitle(document, document.title || '');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        var tagKind = el.tagName.toLowerCase();
                        var title = pickElementTitle(el, docTitle);
                        var vw = el.videoWidth || 0;
                        var vh = el.videoHeight || 0;
                        var q = (vw > 0 && vh > 0) ? (vw + 'x' + vh) : (el.getAttribute('data-quality') || el.getAttribute('data-res') || '');
                        var sz = parseInt(el.getAttribute('data-size') || el.getAttribute('data-bytes') || '0', 10) || 0;
                        var lang = el.getAttribute('data-audio-lang') || el.getAttribute('data-lang') || '';
                        var elPlaying = false;
                        try {
                            elPlaying = !!el.__browsonWasPlayed ||
                                (!el.paused && !el.ended && el.readyState >= 2) ||
                                (el.currentTime > 0 && !el.ended);
                        } catch (_) {}
                        if (el.currentSrc) reportItem(el.currentSrc, tagKind, '', q, sz, lang, !!mseBlobMap[el.currentSrc], false, elPlaying, null, false, 0, null, title);
                        if (el.src) reportItem(el.src, tagKind, '', q, sz, lang, !!mseBlobMap[el.src], false, elPlaying, null, false, 0, null, title);
                        var srcs = el.querySelectorAll('source');
                        for (var j = 0; j < srcs.length; j++) {
                            var s = srcs[j];
                            if (s.src) {
                                reportItem(
                                    s.src,
                                    tagKind,
                                    s.type || '',
                                    s.getAttribute('data-quality') || s.getAttribute('res') || s.getAttribute('label') || q,
                                    parseInt(s.getAttribute('data-size') || s.getAttribute('size') || '0', 10) || sz,
                                    s.getAttribute('srclang') || s.getAttribute('lang') || lang,
                                    !!mseBlobMap[s.src],
                                    false,
                                    elPlaying,
                                    null,
                                    false,
                                    0,
                                    null,
                                    pickElementTitle(s, title)
                                );
                            }
                        }
                    }
                    if (includeScripts) {
                        var scripts = document.querySelectorAll('script');
                        for (var k = 0; k < scripts.length; k++) {
                            var txt = scripts[k].textContent || '';
                            if (txt.indexOf('.m3u8') !== -1 || txt.indexOf('.mp4') !== -1 || txt.indexOf('.mpd') !== -1) {
                                scanTextForMediaUrls(txt);
                            }
                        }
                    }
                    try {
                        if (window.performance && typeof window.performance.getEntriesByType === 'function') {
                            var sinceTs = Number(window.__browsonSpaRouteTime || 0);
                            var entries = window.performance.getEntriesByType('resource') || [];
                            var startIdx = Math.max(0, entries.length - 120);
                            for (var p = entries.length - 1; p >= startIdx; p--) {
                                var entry = entries[p];
                                if (!entry || !entry.name) continue;
                                if (sinceTs > 0 && entry.startTime < sinceTs) break;
                                var entryUrl = normalizeFoundUrl(entry.name);
                                if (looksLikeMediaUrl(entryUrl)) {
                                    var isStreamEntry = /\.m3u8?|\.mpd|format=hls|format=dash|type=m3u8|type=mpd|chunklist/i.test(entryUrl);
                                    reportItem(entryUrl, isStreamEntry ? 'stream' : '', '', '', 0, '', false, false);
                                }
                            }
                        }
                    } catch (_) {}
                } catch (_) {}
            }

            function resetMediaState(advancePerfWatermark) {
                reportedUrls = Object.create(null);
                reportedCount = 0;
                if (advancePerfWatermark) {
                    try {
                        if (window.performance && typeof window.performance.now === 'function') {
                            window.__browsonSpaRouteTime = Math.max(0, window.performance.now() - 100);
                        }
                    } catch (_) {}
                }
                scanLocalMediaElements(true);
            }
            window.__browsonResetMediaState = resetMediaState;

            var lastObservedPageUrl = '';
            try { lastObservedPageUrl = location.href || ''; } catch (_) {}
            var spaScanTimers = [];
            function clearSpaScanTimers() {
                for (var i = 0; i < spaScanTimers.length; i++) {
                    try { clearTimeout(spaScanTimers[i]); } catch (_) {}
                }
                spaScanTimers = [];
            }
            function isMeaningfulHashChange(prevU, nextU) {
                var pHash = prevU.indexOf('#') >= 0 ? prevU.slice(prevU.indexOf('#') + 1) : '';
                var nHash = nextU.indexOf('#') >= 0 ? nextU.slice(nextU.indexOf('#') + 1) : '';
                if (pHash === nHash) return false;
                var hashRe = /(?:^[/!]|(?:^|[&?#])(?:ep|episode|e|s|season|watch|video|v|id|play|chapter|part|server|src|stream)=|\b(?:ep|episode|season|watch|chapter)[-_/]?\d+)/i;
                return hashRe.test(pHash) || hashRe.test(nHash);
            }
            function onPossibleSpaRouteChange() {
                if (!isSniffingEnabled()) return;
                var nextUrl = '';
                try { nextUrl = location.href || ''; } catch (_) {}
                if (!nextUrl || nextUrl === lastObservedPageUrl) return;
                var prevUrl = lastObservedPageUrl;
                var prevBase = prevUrl.split('#')[0];
                var nextBase = nextUrl.split('#')[0];
                var changed = (prevBase !== nextBase) || isMeaningfulHashChange(prevUrl, nextUrl);
                lastObservedPageUrl = nextUrl;
                if (!changed) return;
                clearSpaScanTimers();
                reportedUrls = Object.create(null);
                reportedCount = 0;
                try {
                    if (window.performance && typeof window.performance.now === 'function') {
                        window.__browsonSpaRouteTime = Math.max(0, window.performance.now() - 80);
                    }
                } catch (_) {}
                try {
                    var isTop = false;
                    try { isTop = (window === window.top); } catch (_) {}
                    if (isTop) {
                        var bridge = window.BrowsonMediaBridge;
                        if (bridge && typeof bridge.postMessage === 'function') {
                            bridge.postMessage(JSON.stringify({
                                type: 'spa_route_changed',
                                previousUrl: prevUrl,
                                url: nextUrl
                            }));
                        }
                    }
                } catch (_) {}
                [400, 1200, 2500].forEach(function(delayMs) {
                    spaScanTimers.push(setTimeout(function() {
                        if (isSniffingEnabled()) {
                            scanLocalMediaElements(true);
                        }
                    }, delayMs));
                });
            }
            try {
                if (window.history && typeof window.history.pushState === 'function') {
                    var origPushState = window.history.pushState;
                    window.history.pushState = function() {
                        var ret = origPushState.apply(this, arguments);
                        onPossibleSpaRouteChange();
                        return ret;
                    };
                }
                if (window.history && typeof window.history.replaceState === 'function') {
                    var origReplaceState = window.history.replaceState;
                    window.history.replaceState = function() {
                        var ret = origReplaceState.apply(this, arguments);
                        onPossibleSpaRouteChange();
                        return ret;
                    };
                }
                window.addEventListener('popstate', onPossibleSpaRouteChange, true);
                window.addEventListener('hashchange', onPossibleSpaRouteChange, true);
            } catch (_) {}

            try {
                if (typeof MutationObserver !== 'undefined') {
                    var moTimer = null;
                    var moLastRun = 0;
                    var scheduleMoScan = function() {
                        if (!isSniffingEnabled() || moTimer) return;
                        var waitMs = Math.max(350, 900 - (Date.now() - moLastRun));
                        moTimer = setTimeout(function() {
                            moTimer = null;
                            moLastRun = Date.now();
                            if (isSniffingEnabled()) {
                                scanLocalMediaElements(false);
                            }
                        }, waitMs);
                    };
                    var mo = new MutationObserver(function(mutations) {
                        if (!isSniffingEnabled()) return;
                        for (var i = 0; i < mutations.length; i++) {
                            var m = mutations[i];
                            if (m.type === 'attributes') {
                                var at = m.target && m.target.tagName ? m.target.tagName.toUpperCase() : '';
                                if (at === 'VIDEO' || at === 'AUDIO' || at === 'SOURCE' || at === 'IFRAME') {
                                    scheduleMoScan();
                                    return;
                                }
                            } else if (m.addedNodes && m.addedNodes.length) {
                                for (var j = 0; j < m.addedNodes.length; j++) {
                                    var node = m.addedNodes[j];
                                    if (!node || node.nodeType !== 1) continue;
                                    var tn = node.tagName ? node.tagName.toUpperCase() : '';
                                    if (tn === 'VIDEO' || tn === 'AUDIO' || tn === 'SOURCE' || tn === 'IFRAME' ||
                                        (node.querySelector && node.querySelector('video, audio, source, iframe'))) {
                                        scheduleMoScan();
                                        return;
                                    }
                                }
                            }
                        }
                    });
                    var attachMo = function() {
                        try {
                            if (document.documentElement) {
                                mo.observe(document.documentElement, {
                                    childList: true,
                                    subtree: true,
                                    attributes: true,
                                    attributeFilter: ['src', 'data-src', 'data-hls', 'data-dash', 'data-m3u8', 'data-mpd']
                                });
                            }
                        } catch (_) {}
                    };
                    if (document.documentElement) attachMo();
                    else document.addEventListener('DOMContentLoaded', attachMo, { once: true });
                }
            } catch (_) {}

            try {
                var desc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'src');
                if (desc && desc.set) {
                    var origSet = desc.set;
                    Object.defineProperty(HTMLMediaElement.prototype, 'src', {
                        configurable: true,
                        enumerable: desc.enumerable,
                        get: desc.get,
                        set: function(val) {
                            if (isSniffingEnabled()) {
                                try {
                                    if (typeof val === 'string' && val.trim()) {
                                        var tag = (this.tagName || 'video').toLowerCase();
                                        var srcTitle = pickElementTitle(this, extractBestPageTitle(document, document.title || ''));
                                        reportItem(val.trim(), tag, '', '', 0, '', !!mseBlobMap[val.trim()], false, false, null, false, 0, null, srcTitle);
                                    }
                                } catch (_) {}
                            }
                            return origSet.apply(this, arguments);
                        }
                    });
                }
            } catch (_) {}

            try {
                var onMediaEvent = function(e) {
                    if (!isSniffingEnabled()) return;
                    var el = e && e.target;
                    if (!el || !el.tagName) return;
                    var tag = el.tagName.toLowerCase();
                    if (tag !== 'video' && tag !== 'audio') return;
                    var vw = el.videoWidth || 0;
                    var vh = el.videoHeight || 0;
                    var q = (vw > 0 && vh > 0) ? (vw + 'x' + vh) : '';
                    var isPlayEvt = (e.type === 'play' || e.type === 'playing');
                    if (isPlayEvt) {
                        try { el.__browsonWasPlayed = true; } catch (_) {}
                    }
                    var isPlayingNow = isPlayEvt;
                    try {
                        isPlayingNow = isPlayingNow || !!el.__browsonWasPlayed ||
                            (!el.paused && !el.ended && el.readyState >= 2) ||
                            (el.currentTime > 0 && !el.ended);
                    } catch (_) {}
                    var evtTitle = pickElementTitle(el, extractBestPageTitle(document, document.title || ''));
                    if (el.currentSrc) reportItem(el.currentSrc, tag, '', q, 0, '', !!mseBlobMap[el.currentSrc], false, isPlayingNow, null, false, 0, null, evtTitle);
                    if (el.src) reportItem(el.src, tag, '', q, 0, '', !!mseBlobMap[el.src], false, isPlayingNow, null, false, 0, null, evtTitle);
                };
                document.addEventListener('loadedmetadata', onMediaEvent, true);
                document.addEventListener('play', onMediaEvent, true);
                document.addEventListener('playing', onMediaEvent, true);
            } catch (_) {}

            try {
                var lastRescanAt = 0;
                window.addEventListener('message', function(ev) {
                    var isMatch = ev && (ev.data === '__browson_rescan_media' || (ev.data && ev.data.type === '__browson_rescan_media'));
                    if (!isMatch) return;
                    var sameOrigin = false;
                    try { sameOrigin = !!(ev.origin && location.origin && ev.origin === location.origin); } catch (_) {}
                    var fromAncestor = false;
                    try { fromAncestor = (ev.source === window.top || ev.source === window.parent); } catch (_) {}
                    if (!sameOrigin && !fromAncestor) return;
                    var shouldReset = !!(ev.data && ev.data.reset);
                    var now = Date.now();
                    if (!shouldReset && now - lastRescanAt < 1000) return;
                    lastRescanAt = now;
                    if (shouldReset) {
                        reportedUrls = Object.create(null);
                        reportedCount = 0;
                    }
                    scanLocalMediaElements(true);
                });
            } catch (_) {}
        })();
    """.trimIndent()

    fun buildDomMediaExtractJs(): String = """
        (function() {
            try {
                var results = [];
                var seen = {};
                var mseMap = window.__browsonMseBlobs || {};
                var pageRef = '';
                try { pageRef = location.href || ''; } catch (_) {}
                function extractAudioLangs(el, fallbackLang) {
                    var langs = [];
                    var seenLang = {};
                    function pushLang(val) {
                        if (!val || typeof val !== 'string') return;
                        var clean = val.trim();
                        if (!clean || clean.toLowerCase() === 'und') return;
                        var key = clean.toLowerCase();
                        if (!seenLang[key]) {
                            seenLang[key] = true;
                            langs.push(clean);
                        }
                    }
                    try {
                        if (el.audioTracks && el.audioTracks.length) {
                            for (var t = 0; t < el.audioTracks.length; t++) {
                                var tr = el.audioTracks[t];
                                pushLang(tr.language || tr.label || '');
                            }
                        }
                    } catch (_) {}
                    if (langs.length === 0 && fallbackLang) {
                        pushLang(fallbackLang);
                    }
                    return langs.join(',');
                }
                function resolveAbsUrl(raw, base) {
                    if (!raw || typeof raw !== 'string') return '';
                    var trimmed = raw.trim();
                    if (!trimmed || trimmed.indexOf('data:') === 0) return '';
                    try {
                        var abs = new URL(trimmed, base || pageRef).href;
                        return /^https?:\/\//i.test(abs) ? abs : '';
                    } catch (_) {
                        return /^https?:\/\//i.test(trimmed) ? trimmed : '';
                    }
                }
                function extractPagePoster(root, base) {
                    try {
                        var metas = root.querySelectorAll('meta[property="og:image"], meta[property="og:image:secure_url"], meta[name="twitter:image"], meta[name="twitter:image:src"], link[rel="image_src"]');
                        for (var m = 0; m < metas.length; m++) {
                            var val = metas[m].getAttribute('content') || metas[m].getAttribute('href') || '';
                            var absMeta = resolveAbsUrl(val, base);
                            if (absMeta) return absMeta;
                        }
                        var ldScripts = root.querySelectorAll('script[type="application/ld+json"]');
                        for (var s = 0; s < ldScripts.length; s++) {
                            var txt = ldScripts[s].textContent || '';
                            var mThumb = txt.match(/"thumbnailUrl"\s*:\s*"([^"]+)"/i) || txt.match(/"thumbnailUrl"\s*:\s*\[\s*"([^"]+)"/i);
                            if (mThumb && mThumb[1]) {
                                var absLd = resolveAbsUrl(mThumb[1].replace(/\\\//g, '/'), base);
                                if (absLd) return absLd;
                            }
                        }
                    } catch (_) {}
                    return '';
                }
                var topPoster = extractPagePoster(document, pageRef);
                function extractPlayerMenuHints(el, docRoot) {
                    var langs = [];
                    var seenL = {};
                    var quals = [];
                    var seenQ = {};
                    var langRe = /^(?:hindi|english|bengali|bangla|tamil|telugu|malayalam|kannada|punjabi|marathi|gujarati|urdu|bhojpuri|odia|oriya|assamese|japanese|korean|chinese|mandarin|cantonese|spanish|french|german|italian|portuguese|russian|arabic|turkish|indonesian|thai|vietnamese|polish|dutch|swedish)$/i;
                    var qualRe = /^(?:[•·✓✔*\-\s]*)(?:auto[\s•·\-]+)?((?:4320|2160|1440|1080|720|540|480|360|240|144)p|4k|2k|uhd|fhd)(?:[\s•·\-]*(?:full\s*hd|fhd|uhd|qhd|hd|sd|hq|ld))?$/i;
                    function pushLang(v) {
                        var t = String(v || '').trim().replace(/\s+/g, ' ');
                        if (!t || !langRe.test(t)) return;
                        var k = t.toLowerCase();
                        if (!seenL[k]) { seenL[k] = true; langs.push(t); }
                    }
                    function pushQual(v) {
                        var raw = String(v || '').trim().replace(/\s+/g, ' ');
                        var m = raw.match(qualRe);
                        if (!m || !m[1]) return;
                        var token = m[1].toLowerCase();
                        var norm = (token === '4k' || token === 'uhd') ? '4K'
                            : (token === '2k' || token === 'qhd') ? '1440p'
                            : (token === 'fhd') ? '1080p'
                            : token;
                        if (!seenQ[norm]) { seenQ[norm] = true; quals.push(norm); }
                    }
                    function scanContainer(container, selector) {
                        if (!container || !container.querySelectorAll) return;
                        var items = container.querySelectorAll(selector);
                        var maxItems = Math.min(items.length, 160);
                        for (var i = 0; i < maxItems; i++) {
                            var node = items[i];
                            pushQual(node.getAttribute && (node.getAttribute('data-quality') || node.getAttribute('data-res') || ''));
                            pushLang(node.getAttribute && (node.getAttribute('data-lang') || node.getAttribute('data-language') || ''));
                            var txt = (node.textContent || '').trim();
                            if (txt.length >= 2 && txt.length <= 36) {
                                pushQual(txt);
                                pushLang(txt);
                            }
                        }
                    }
                    try {
                        var itemSel = 'option, button, li, [role="option"], [role="menuitem"], [role="menuitemradio"], [data-quality], [data-res], [data-lang], [data-language]';
                        if (el) {
                            var container = el;
                            for (var step = 0; step < 6 && container && container.parentElement; step++) {
                                var p = container.parentElement;
                                var pTag = (p.tagName || '').toUpperCase();
                                if (pTag === 'BODY' || pTag === 'HTML' || pTag === 'MAIN' || pTag === 'ARTICLE') break;
                                container = p;
                            }
                            scanContainer(container, itemSel);
                        }
                        if (docRoot && docRoot.querySelectorAll) {
                            var panels = docRoot.querySelectorAll('.jw-settings-menu, .jw-settings-submenu-items, .art-setting-panel, .art-controls, .plyr__menu, .plyr__controls, .vjs-menu-content, [role="menu"], [role="listbox"], [class*="quality"], [class*="resolution"]');
                            for (var pi = 0; pi < panels.length && pi < 24; pi++) {
                                scanContainer(panels[pi], itemSel);
                            }
                        }
                    } catch (_) {}
                    return { langs: langs, quals: quals };
                }
                function isJunkDomTitle(raw) {
                    var t = String(raw || '').replace(/[\u200B-\u200F\u202A-\u202E\uFEFF]/g, '').replace(/\s+/g, ' ').trim();
                    if (!t) return true;
                    var l = t.replace(/[.…]+$/, '').trim().toLowerCase();
                    if (!l || l.indexOf('http://') === 0 || l.indexOf('https://') === 0 || l.indexOf('blob:') === 0) return true;
                    if (/^(?:video|audio|stream|media|hls|dash|hls stream|dash stream|playlist|master|index|manifest|chunklist|videoplayback|player|video player|audio player|online player|web player|jw player|stream player|html5 video|media player|embed|embedded|embed player|embedded player|embedded video|iframe|iframe player|play|play video|pause|watch|watch video|watch online|loading|please wait|buffering|untitled|no title|no video|unknown|default|error|404|not found|media not found|just a moment|cloudflare|download|click to play|fullscreen|mute|unmute|live|live stream|source|file|prog_index|mono|muxed|blob|seg|segment|chunk|init|hd|sd|fhd|uhd|auto|\d{3,4}p|4k|2k)$/.test(l)) return true;
                    var w = l.split(' ').filter(Boolean);
                    if (w.length >= 1 && w.length <= 3 && w.every(function(tok) { return /^(?:video|audio|media|stream|player|embed|embedded|html5|iframe|hls|dash|playlist|master|index|manifest|live|play|loading|untitled|unknown|default)$/.test(tok); })) return true;
                    if (/^(?:[0-9a-f]{16,}|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9_\-.]{5,})$/i.test(l)) return true;
                    return false;
                }
                function decodeDomTitle(raw) {
                    return String(raw || '')
                        .replace(/\\u0026/gi, '&')
                        .replace(/&amp;/gi, '&')
                        .replace(/&quot;/gi, '"')
                        .replace(/&#0?39;/g, "'")
                        .replace(/&apos;/gi, "'")
                        .replace(/&lt;/gi, '<')
                        .replace(/&gt;/gi, '>')
                        .replace(/&nbsp;/gi, ' ')
                        .replace(/&ndash;/gi, '-')
                        .replace(/&mdash;/gi, '-')
                        .replace(/&rsquo;|&lsquo;/gi, "'")
                        .replace(/&rdquo;|&ldquo;/gi, '"')
                        .replace(/\s+/g, ' ')
                        .trim();
                }
                function extractDomBestPageTitle(root, fallbackTitle) {
                    try {
                        if (root && root.querySelectorAll) {
                            var ldScripts = root.querySelectorAll('script[type="application/ld+json"]');
                            for (var s = 0; s < ldScripts.length; s++) {
                                var txt = ldScripts[s].textContent || '';
                                if (!txt) continue;
                                var mLd = txt.match(/"@type"\s*:\s*"(?:VideoObject|Movie|TVEpisode|AudioObject|MediaObject)"[\s\S]{0,600}?"name"\s*:\s*"((?:\\.|[^"\\]){3,180})"/i) ||
                                    txt.match(/"name"\s*:\s*"((?:\\.|[^"\\]){3,180})"[\s\S]{0,400}?"@type"\s*:\s*"(?:VideoObject|Movie|TVEpisode|AudioObject|MediaObject)"/i);
                                if (mLd && mLd[1]) {
                                    var ldName = decodeDomTitle(mLd[1].replace(/\\"/g, '"').replace(/\\\//g, '/'));
                                    if (!isJunkDomTitle(ldName)) return ldName;
                                }
                            }
                            var metas = root.querySelectorAll('meta[property="og:title"], meta[name="twitter:title"], meta[itemprop="name"], meta[name="title"]');
                            for (var m = 0; m < metas.length; m++) {
                                var mv = decodeDomTitle(metas[m].getAttribute('content') || '');
                                if (!isJunkDomTitle(mv)) return mv;
                            }
                            var headings = root.querySelectorAll('.jw-title-primary, .ytp-title-link, .plyr__title, .art-info-title, .video-title, .media-title, [itemprop="name"], h1');
                            for (var h = 0; h < headings.length && h < 8; h++) {
                                var hv = decodeDomTitle(headings[h].textContent || '');
                                if (hv.length >= 3 && hv.length <= 180 && !isJunkDomTitle(hv)) return hv;
                            }
                        }
                    } catch (_) {}
                    var dt = decodeDomTitle(fallbackTitle || '');
                    return isJunkDomTitle(dt) ? '' : dt;
                }
                function pickDomElTitle(el, docTitle) {
                    if (el && el.getAttribute) {
                        var attrs = ['data-title', 'data-video-title', 'data-media-title', 'data-name', 'data-filename', 'title', 'aria-label'];
                        for (var ai = 0; ai < attrs.length; ai++) {
                            var av = decodeDomTitle(el.getAttribute(attrs[ai]) || '');
                            if (av.length >= 2 && av.length <= 180 && !isJunkDomTitle(av)) return av;
                        }
                    }
                    return docTitle || '';
                }
                function pushItem(url, kind, title, mime, quality, sizeBytes, audioLang, referer, thumbnailUrl, isPlaying, availableQualities, durationSec) {
                    if (!url || typeof url !== 'string') return;
                    var u = url.trim()
                        .replace(/\\u0026/gi, '&')
                        .replace(/\\\//g, '/')
                        .replace(/&amp;/gi, '&');
                    if (!u || u.indexOf('data:') === 0) return;
                    var playingFlag = !!isPlaying;
                    var quals = Array.isArray(availableQualities) ? availableQualities.filter(Boolean) : [];
                    var durVal = (typeof durationSec === 'number' && isFinite(durationSec) && durationSec > 0) ? durationSec : 0;
                    var cleanT = decodeDomTitle(title || '');
                    if (isJunkDomTitle(cleanT)) cleanT = '';
                    if (seen[u]) {
                        if (playingFlag) seen[u].isPlaying = true;
                        if (cleanT && (!seen[u].title || isJunkDomTitle(seen[u].title) || (cleanT.indexOf(' ') !== -1 && seen[u].title.indexOf(' ') === -1))) {
                            seen[u].title = cleanT;
                        }
                        if (quality && !seen[u].quality) seen[u].quality = String(quality).trim();
                        if (durVal > 0 && !(seen[u].durationSeconds > 0)) seen[u].durationSeconds = durVal;
                        if (sizeBytes > 0 && !(seen[u].sizeBytes > 0)) seen[u].sizeBytes = sizeBytes;
                        if (audioLang) {
                            var existingL = seen[u].audioLanguage ? seen[u].audioLanguage.split(',') : [];
                            var incomingL = String(audioLang).split(',');
                            var mergedL = [];
                            var lMap = {};
                            existingL.concat(incomingL).forEach(function(tok) {
                                var ct = String(tok || '').trim();
                                var lk = ct.toLowerCase();
                                if (ct && !lMap[lk]) { lMap[lk] = true; mergedL.push(ct); }
                            });
                            seen[u].audioLanguage = mergedL.join(', ');
                        }
                        if (quals.length) {
                            var qMap = {};
                            var mergedQ = [];
                            (seen[u].availableQualities || []).concat(quals).forEach(function(qv) {
                                var cq = String(qv || '').trim();
                                var qk = cq.toLowerCase();
                                if (cq && !qMap[qk]) { qMap[qk] = true; mergedQ.push(cq); }
                            });
                            seen[u].availableQualities = mergedQ;
                        }
                        return;
                    }
                    var itemObj = {
                        url: u,
                        kind: kind || '',
                        title: cleanT,
                        mime: (mime || '').trim(),
                        quality: (quality || '').trim(),
                        sizeBytes: sizeBytes > 0 ? sizeBytes : 0,
                        audioLanguage: (audioLang || '').trim(),
                        refererUrl: (referer || pageRef || '').trim(),
                        thumbnailUrl: resolveAbsUrl(thumbnailUrl || '', referer || pageRef),
                        isMseBlob: !!(u.indexOf('blob:') === 0 && mseMap[u]),
                        isPlaying: playingFlag,
                        availableQualities: quals,
                        durationSeconds: durVal
                    };
                    seen[u] = itemObj;
                    results.push(itemObj);
                }
                function extractScriptNearbyHints(text, startIdx, endIdx) {
                    var q = '';
                    var lang = '';
                    var size = 0;
                    var dur = 0;
                    var sTitle = '';
                    try {
                        var lo = Math.max(0, startIdx - 220);
                        var hi = Math.min(text.length, endIdx + 240);
                        var ctx = text.slice(lo, hi);
                        var mq = ctx.match(/(?:"|'|)(?:label|quality|res|resolution|height)(?:"|'|)\s*[:=]\s*(?:"([^"]{1,24})"|'([^']{1,24})'|(\d{3,4}))/i);
                        if (mq) q = (mq[1] || mq[2] || mq[3] || '').trim();
                        var ml = ctx.match(/(?:"|'|)(?:lang|language|audio|audiolang|audio_lang|language_code|alang|srclang|dub)(?:"|'|)\s*[:=]\s*(?:"([^"]{2,32})"|'([^']{2,32})')/i);
                        if (ml) lang = (ml[1] || ml[2] || '').trim();
                        var ms = ctx.match(/(?:"|'|)(?:filesize|file_size|size|bytes|contentLength)(?:"|'|)\s*[:=]\s*(?:"(\d{5,12})"|(\d{5,12}))/i);
                        if (ms) size = parseInt(ms[1] || ms[2] || '0', 10) || 0;
                        var md = ctx.match(/(?:"|'|)(?:duration|lengthSeconds|dur)(?:"|'|)\s*[:=]\s*(?:"(\d+(?:\.\d+)?)"|(\d+(?:\.\d+)?))/i);
                        if (md) dur = parseFloat(md[1] || md[2] || '0') || 0;
                        var mt = ctx.match(/(?:"|'|)(?:video_title|videoTitle|mediaTitle|fileName|filename|title|headline)(?:"|'|)\s*[:=]\s*(?:"((?:\\.|[^"\\]){3,140})"|'((?:\\.|[^'\\]){3,140})')/i);
                        if (mt) {
                            var rawMt = decodeDomTitle((mt[1] || mt[2] || '').replace(/\\"/g, '"').replace(/\\'/g, "'").replace(/\\\//g, '/'));
                            if (!isJunkDomTitle(rawMt)) sTitle = rawMt;
                        }
                    } catch (_) {}
                    return { quality: q, audioLang: lang, sizeBytes: size, durationSec: dur, title: sTitle };
                }
                function scanRoot(root, docRef, docTitle, fallbackPoster) {
                    if (!root) return;
                    var bestDocTitle = extractDomBestPageTitle(root, docTitle);
                    var docPoster = extractPagePoster(root, docRef) || fallbackPoster || '';
                    var els = root.querySelectorAll('video, audio');
                    var docMenuHints = extractPlayerMenuHints(els.length > 0 ? els[0] : null, root);
                    var docQualLabel = docMenuHints.quals.length > 1 ? docMenuHints.quals.join(' / ') : '';
                    var docLangLabel = docMenuHints.langs.join(', ');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        var tagKind = el.tagName.toLowerCase();
                        var title = pickDomElTitle(el, bestDocTitle);
                        var elPoster = resolveAbsUrl(
                            el.getAttribute('poster') || el.poster || el.getAttribute('data-poster') ||
                                el.getAttribute('data-thumb') || el.getAttribute('data-thumbnail') || '',
                            docRef
                        ) || docPoster;
                        var menuHints = extractPlayerMenuHints(el, root);
                        var vw = el.videoWidth || 0;
                        var vh = el.videoHeight || 0;
                        var domQuality = (menuHints.quals.length > 1)
                            ? menuHints.quals.join(' / ')
                            : ((vw > 0 && vh > 0)
                                ? (vw + 'x' + vh)
                                : (el.getAttribute('data-quality') || el.getAttribute('data-res') || ''));
                        var elDuration = 0;
                        try {
                            if (typeof el.duration === 'number' && isFinite(el.duration) && el.duration > 0) {
                                elDuration = el.duration;
                            }
                        } catch (_) {}
                        var elLang = el.getAttribute('data-audio-lang') || el.getAttribute('data-lang') ||
                            (tagKind === 'audio' ? (el.getAttribute('lang') || '') : '');
                        var audioLang = extractAudioLangs(el, elLang);
                        if (menuHints.langs.length > 0) {
                            var combinedL = [];
                            var seenCL = {};
                            (audioLang ? audioLang.split(',') : []).concat(menuHints.langs).forEach(function(lv) {
                                var cl = String(lv || '').trim();
                                var ck = cl.toLowerCase();
                                if (cl && !seenCL[ck]) { seenCL[ck] = true; combinedL.push(cl); }
                            });
                            audioLang = combinedL.join(', ');
                        }
                        var elPlaying = false;
                        try {
                            elPlaying = !!el.__browsonWasPlayed ||
                                (!el.paused && !el.ended && el.readyState >= 2) ||
                                (el.currentTime > 0 && !el.ended);
                        } catch (_) {}
                        var currentSrcUrl = el.currentSrc || '';
                        var attrQuality = (menuHints.quals.length > 1)
                            ? menuHints.quals.join(' / ')
                            : (el.getAttribute('data-quality') || el.getAttribute('data-res') || '');
                        var attrSize = parseInt(el.getAttribute('data-size') || el.getAttribute('data-bytes') || '0', 10) || 0;
                        if (currentSrcUrl) pushItem(currentSrcUrl, tagKind, title, '', domQuality, attrSize, audioLang, docRef, elPoster, elPlaying, menuHints.quals, elDuration);
                        if (el.src && el.src !== currentSrcUrl) pushItem(el.src, tagKind, title, '', attrQuality, attrSize, audioLang, docRef, elPoster, elPlaying, menuHints.quals, elDuration);
                        var attrCandidates = ['data-src', 'data-video', 'data-stream', 'data-file', 'data-hls', 'data-dash', 'data-m3u8', 'data-mpd', 'data-source', 'data-playlist', 'data-url'];
                        for (var a = 0; a < attrCandidates.length; a++) {
                            var dv = el.getAttribute(attrCandidates[a]);
                            if (dv && dv !== currentSrcUrl) pushItem(dv, tagKind, title, '', attrQuality, 0, audioLang, docRef, elPoster, elPlaying, menuHints.quals, elDuration);
                        }
                        var sources = el.querySelectorAll('source');
                        for (var j = 0; j < sources.length; j++) {
                            var s = sources[j];
                            var matchesCurrent = currentSrcUrl && s.src === currentSrcUrl;
                            var srcQuality = s.getAttribute('data-quality') || s.getAttribute('data-res') ||
                                s.getAttribute('res') || s.getAttribute('label') || (matchesCurrent ? domQuality : '');
                            var srcSize = parseInt(s.getAttribute('data-size') || s.getAttribute('data-bytes') || s.getAttribute('size') || '0', 10) || 0;
                            var srcLang = s.getAttribute('data-audio-lang') || s.getAttribute('data-lang') ||
                                s.getAttribute('srclang') || s.getAttribute('lang') || audioLang;
                            pushItem(s.src, tagKind, title, s.type || '', srcQuality, srcSize, srcLang, docRef, elPoster, elPlaying && matchesCurrent, matchesCurrent ? menuHints.quals : [], elDuration);
                        }
                    }
                    var links = root.querySelectorAll('a[href*=".mp4"], a[href*=".m3u8"], a[href*=".mpd"], a[href*=".webm"], a[href*=".mkv"], a[href*=".mp3"], a[href*=".m4a"]');
                    for (var l = 0; l < links.length && l < 20; l++) {
                        var href = links[l].href || '';
                        var linkTitle = decodeDomTitle(
                            links[l].getAttribute('download') ||
                            links[l].getAttribute('data-title') ||
                            links[l].getAttribute('title') ||
                            links[l].getAttribute('aria-label') ||
                            links[l].textContent ||
                            ''
                        );
                        if (isJunkDomTitle(linkTitle)) linkTitle = bestDocTitle || '';
                        if (href) pushItem(href, '', linkTitle, '', '', 0, '', docRef, docPoster);
                    }
                    try {
                        var perfView = (root.defaultView && root.defaultView.performance) ? root.defaultView.performance : (root === document ? window.performance : null);
                        if (perfView && typeof perfView.getEntriesByType === 'function') {
                            var perfSince = Number((root.defaultView ? root.defaultView.__browsonSpaRouteTime : window.__browsonSpaRouteTime) || 0);
                            var resEntries = perfView.getEntriesByType('resource') || [];
                            var minIdx = Math.max(0, resEntries.length - 120);
                            for (var p = resEntries.length - 1; p >= minIdx; p--) {
                                var re = resEntries[p];
                                if (!re || !re.name) continue;
                                if (perfSince > 0 && re.startTime < perfSince) break;
                                var ru = String(re.name).trim();
                                var rl = ru.toLowerCase();
                                if (/\.(?:ts|m4s|vtt|srt|ass|ttml|key|js|css|png|jpg|jpeg|webp|gif|svg|woff2?)(?:$|[?#])/i.test(rl)) continue;
                                if (/(?:doubleclick|googlesyndication|pagead|popads|exoclick|acscdn|cloudflareinsights)/i.test(rl)) continue;
                                var isPerfStream = /\.(?:m3u8?|mpd)(?:$|[?#])/i.test(rl) || rl.indexOf('.m3u8') !== -1 || rl.indexOf('.mpd') !== -1 ||
                                    /\/(?:master|playlist|manifest|index|chunklist)\.(?:txt|m3u8?|mpd)(?:$|[?#])/i.test(rl) ||
                                    /[?&](?:type=(?:m3u8|mpd|hls|dash)|format=(?:hls|dash|m3u8|mpd)|mime=application(?:%2f|\/)(?:vnd\.apple\.mpegurl|dash(?:\+|%2b)xml))/i.test(rl);
                                var isPerfMedia = isPerfStream || /\.(?:mp4|webm|mkv|m4v|mov|avi|flv|3gp|mp3|m4a|aac|opus|flac|ogg|wav|weba)(?:$|[?#])/i.test(rl) ||
                                    /[?&]mime=(?:video|audio)/i.test(rl);
                                if (isPerfMedia) {
                                    var perfSize = (!isPerfStream && re.encodedBodySize >= 1048576) ? re.encodedBodySize : 0;
                                    pushItem(
                                        ru,
                                        isPerfStream ? 'stream' : '',
                                        bestDocTitle || '',
                                        '',
                                        isPerfStream ? docQualLabel : '',
                                        perfSize,
                                        isPerfStream ? docLangLabel : '',
                                        docRef,
                                        docPoster,
                                        false,
                                        isPerfStream ? docMenuHints.quals : []
                                    );
                                }
                            }
                        }
                    } catch (_) {}
                    var scripts = root.querySelectorAll('script');
                    var urlRegex = /https?:(?:\\\/|\\u002f|\/){2}(?:\\\/|\\u002f|[^\s"'<>\\`\)\]])+?(?:\.m3u8?|\.mpd|\.mp4|\.webm|\.mkv|\.m4v|\.avi|\.flv|\.mp3|\.m4a)(?:(?:\\\/|\\u002f|\\u0026|\\u003f|\\u003d|[^\s"'<>\\`\)\]])*)?/gi;
                    var scriptFound = 0;
                    for (var k = 0; k < scripts.length && scriptFound < 25; k++) {
                        var txt = scripts[k].textContent || '';
                        if (!txt || (txt.indexOf('.m3u8') === -1 && txt.indexOf('.mp4') === -1 && txt.indexOf('.mpd') === -1 && txt.indexOf('.webm') === -1 && txt.indexOf('.mkv') === -1)) continue;
                        var slice = txt.length > 350000 ? txt.slice(0, 350000) : txt;
                        var match;
                        urlRegex.lastIndex = 0;
                        while ((match = urlRegex.exec(slice)) !== null && scriptFound < 25) {
                            var cand = match[0]
                                .replace(/\\u0026/gi, '&')
                                .replace(/\\u002f/gi, '/')
                                .replace(/\\u003f/gi, '?')
                                .replace(/\\u003d/gi, '=')
                                .replace(/\\\//g, '/')
                                .replace(/&amp;/gi, '&');
                            if (!/\.(?:ts|m4s|vtt|srt)(?:$|[?#])/i.test(cand)) {
                                scriptFound++;
                                var kindHint = /\.m3u8?|\.mpd/i.test(cand) ? 'stream' : 'video';
                                var sHints = extractScriptNearbyHints(slice, match.index, match.index + match[0].length);
                                var scriptQual = sHints.quality || (kindHint === 'stream' ? docQualLabel : '');
                                var scriptLang = sHints.audioLang || (kindHint === 'stream' ? docLangLabel : '');
                                var scriptTitle = sHints.title || bestDocTitle || '';
                                pushItem(cand, kindHint, scriptTitle, '', scriptQual, sHints.sizeBytes, scriptLang, docRef, docPoster, false, kindHint === 'stream' ? docMenuHints.quals : [], sHints.durationSec);
                            }
                        }
                    }
                    var all = root.querySelectorAll('*');
                    var checkedCustom = 0;
                    for (var n = 0; n < all.length && checkedCustom < 400; n++) {
                        var node = all[n];
                        var tn = node.tagName;
                        if (tn && tn.indexOf('-') !== -1) {
                            checkedCustom++;
                            if (node.shadowRoot) {
                                scanRoot(node.shadowRoot, docRef, docTitle, docPoster);
                            }
                        }
                    }
                    var iframes = root.querySelectorAll('iframe');
                    for (var f = 0; f < iframes.length; f++) {
                        var fr = iframes[f];
                        try {
                            var subDoc = fr.contentDocument;
                            if (subDoc) {
                                var subRef = '';
                                try { subRef = subDoc.location.href || fr.src || docRef; } catch (_) { subRef = fr.src || docRef; }
                                scanRoot(subDoc, subRef, subDoc.title || docTitle, docPoster);
                                continue;
                            }
                        } catch (_) {}
                        try {
                            if (fr.contentWindow) {
                                var targetOrigin = '';
                                try {
                                    if (fr.src) targetOrigin = new URL(fr.src, docRef).origin;
                                } catch (_) {}
                                if (targetOrigin && targetOrigin !== 'null') {
                                    fr.contentWindow.postMessage('__browson_rescan_media', targetOrigin);
                                }
                            }
                        } catch (_) {}
                    }
                }
                scanRoot(document, pageRef, document.title || '', topPoster);
                return JSON.stringify(results);
            } catch (_) {
                return '[]';
            }
        })();
    """.trimIndent()

    fun parseDomMediaJson(rawJson: String?, pageTitle: String? = null): List<SniffedMediaItem> {
        val cleaned = rawJson?.trim().orEmpty()
        if (cleaned.isEmpty() || cleaned == "null" || cleaned == "\"[]\"") return emptyList()
        val unwrapped = if (cleaned.startsWith("\"") && cleaned.endsWith("\"")) {
            runCatching { org.json.JSONTokener(cleaned).nextValue() as? String }.getOrNull().orEmpty()
        } else {
            cleaned
        }
        if (unwrapped.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(unwrapped)
            parseJsonMediaArray(arr, pageTitle)
        }.getOrDefault(emptyList())
    }

    fun parseFrameBridgeMediaJson(rawJson: String?, pageTitle: String? = null): List<SniffedMediaItem> {
        val cleaned = rawJson?.trim().orEmpty()
        if (cleaned.isEmpty()) return emptyList()
        return runCatching {
            val obj = org.json.JSONObject(cleaned)
            val arr = obj.optJSONArray("items") ?: return emptyList()
            parseJsonMediaArray(arr, pageTitle)
        }.getOrDefault(emptyList())
    }

    private fun parseJsonMediaArray(arr: JSONArray, pageTitle: String?): List<SniffedMediaItem> {
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = obj.optString("url").trim()
                if (url.isBlank()) continue
                val tagKind = obj.optString("kind").lowercase(Locale.ROOT)
                val refererForTitle = obj.optString("refererUrl").trim().ifBlank { null }
                val rawItemTitle = obj.optString("title")
                val title = pickBestMediaTitle(
                    existing = rawItemTitle,
                    candidate = pageTitle,
                    mediaUrl = url,
                    pageUrl = refererForTitle
                )
                val mime = obj.optString("mime").ifBlank {
                    when (tagKind) {
                        "audio" -> "audio/*"
                        "video" -> "video/*"
                        "stream" -> "application/vnd.apple.mpegurl"
                        else -> ""
                    }
                }
                val rawQuality = obj.optString("quality").trim().ifBlank { null }
                val rawQualMulti = rawQuality?.let { extractAllQualitiesFromText(it) }.orEmpty()
                val normalizedQuality = rawQuality?.let {
                    when {
                        it.contains('/') && rawQualMulti.size > 1 -> it
                        rawQualMulti.size > 1 -> rawQualMulti.take(6).joinToString(" / ")
                        it.toIntOrNull()?.takeIf { h -> h >= 120 } != null ->
                            formatQualityFromDimensions(0, it.toInt())
                        else -> extractQualityFromText(it) ?: it
                    }
                }
                val sizeBytes = obj.optLong("sizeBytes", 0L).takeIf { it > 0L }
                val rawAudioLang = obj.optString("audioLanguage").trim().ifBlank { null }
                val refererUrl = obj.optString("refererUrl").trim().ifBlank { null }
                val isMseBlob = obj.optBoolean("isMseBlob", false)
                val isVariantPlaylist = obj.optBoolean("isVariantPlaylist", false)
                val isPlaying = obj.optBoolean("isPlaying", false)
                val hasManifestMetadata = obj.optBoolean("hasManifestMetadata", false)
                val durationSec = obj.optDouble("durationSeconds", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val isDrmProtected = obj.optBoolean("isDrmProtected", false)
                val isLiveOverride = if (obj.has("isLive") && !obj.isNull("isLive")) obj.optBoolean("isLive") else null
                val rawCodec = obj.optString("codecHint").trim().ifBlank { null }
                val codecHint = formatCodecDisplay(rawCodec) ?: rawCodec
                val bitrateBps = obj.optLong("bitrateBps", 0L).takeIf { it > 0L }
                val rawAudioDetails = obj.optString("audioDetails").trim().ifBlank { null }
                val audioDetails = rawAudioDetails?.split(',')
                    ?.mapNotNull { formatAudioChannels(it) ?: it.trim().takeIf { s -> s.isNotEmpty() } }
                    ?.distinct()
                    ?.takeIf { it.isNotEmpty() }
                    ?.joinToString(" • ")
                val frameRate = obj.optDouble("frameRate", 0.0).takeIf { it.isFinite() && it > 0.0 } ?: 0.0
                val formatLabel = obj.optString("formatLabel").trim().ifBlank { null }
                val availQualsArr = obj.optJSONArray("availableQualities")
                val availQuals = buildList {
                    if (availQualsArr != null) {
                        for (qIdx in 0 until availQualsArr.length()) {
                            val qv = availQualsArr.optString(qIdx).trim()
                            if (qv.isNotEmpty()) add(qv)
                        }
                    }
                }.ifEmpty { rawQualMulti }
                val thumbnailUrl = obj.optString("thumbnailUrl").trim().takeIf {
                    it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                }
                val item = classifyMediaResource(
                    url = url,
                    mimeType = mime.ifBlank { null },
                    titleHint = title.ifBlank { null },
                    allowBlob = true,
                    sizeBytes = sizeBytes,
                    qualityLabel = normalizedQuality,
                    audioLanguage = rawAudioLang,
                    refererUrl = refererUrl,
                    isMseBlob = isMseBlob,
                    isVariantPlaylist = isVariantPlaylist,
                    thumbnailUrl = thumbnailUrl,
                    availableQualities = availQuals,
                    isPlaying = isPlaying,
                    hasManifestMetadata = hasManifestMetadata,
                    durationSeconds = durationSec,
                    isDrmProtected = isDrmProtected,
                    isLiveOverride = isLiveOverride,
                    codecHint = codecHint,
                    bitrateBps = bitrateBps,
                    audioDetails = audioDetails,
                    frameRate = frameRate,
                    formatLabel = formatLabel
                )
                if (item != null) {
                    val estimated = if (item.estimatedSizeBytes == null &&
                        item.sizeBytes == null &&
                        item.kind == SniffedMediaKind.STREAM &&
                        isLiveOverride != true &&
                        bitrateBps != null && bitrateBps > 0L &&
                        durationSec >= 1.0
                    ) {
                        ((bitrateBps / 8.0) * durationSec).toLong().takeIf { it > 0L }
                    } else {
                        item.estimatedSizeBytes
                    }
                    add(if (estimated != item.estimatedSizeBytes) item.copy(estimatedSizeBytes = estimated) else item)
                }
            }
        }
    }

    fun parseHlsMasterManifest(manifestText: String): ParsedStreamManifestMetadata {
        if (manifestText.isBlank()) return ParsedStreamManifestMetadata()
        var bestHeight = 0
        var bestWidth = 0
        var bestBandwidth = 0L
        var bestAverageBandwidth = 0L
        var bestCodecs: String? = null
        var bestFrameRate = 0.0
        var firstVariantUrl: String? = null
        val allHeights = linkedSetOf<Int>()
        val defaultAudioLanguages = linkedSetOf<String>()
        val otherAudioLanguages = linkedSetOf<String>()
        val audioChannels = linkedSetOf<String>()
        val audioCodecs = linkedSetOf<String>()
        var audioTrackCount = 0
        var hasSeparateAudioRenditions = false
        var bestEstimatedAudioBw = 0L
        var totalDurationSec = 0.0
        var totalByteRangeBytes = 0L
        var byteRangeCount = 0
        var hasExtInf = false
        var hasEndList = false
        var isDeclaredVod = false
        var isDrmProtected = false

        var pendingStreamInfLine: String? = null
        var pendingStreamInfNeedsHeight = false
        val lines = manifestText.lineSequence()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (pendingStreamInfLine != null && line.isNotEmpty() && !line.startsWith("#")) {
                if (firstVariantUrl == null) firstVariantUrl = line
                if (pendingStreamInfNeedsHeight) {
                    val inferredH = com.example.downloads.DownloadHttpCompat.inferResolutionHeightFromUrl(line)
                    if (inferredH >= 120) {
                        allHeights.add(inferredH)
                        if (inferredH > bestHeight) {
                            bestHeight = inferredH
                        }
                    }
                }
                pendingStreamInfLine = null
                pendingStreamInfNeedsHeight = false
                continue
            }
            when {
                line.startsWith("#EXT-X-ENDLIST", ignoreCase = true) -> {
                    hasEndList = true
                }
                line.startsWith("#EXT-X-PLAYLIST-TYPE:", ignoreCase = true) -> {
                    if (line.substringAfter(':').trim().equals("VOD", ignoreCase = true)) {
                        isDeclaredVod = true
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) ||
                    line.startsWith("#EXT-X-SESSION-KEY:", ignoreCase = true) -> {
                    val attrs = HLS_ATTR_REGEX.findAll(line).associate {
                        it.groupValues[1].uppercase(Locale.ROOT) to (it.groupValues[2].ifEmpty { it.groupValues[3] }).trim()
                    }
                    val method = attrs["METHOD"]?.uppercase(Locale.ROOT).orEmpty()
                    val keyFormat = attrs["KEYFORMAT"].orEmpty()
                    val uri = attrs["URI"].orEmpty()
                    if (method.isNotEmpty() && method != "NONE" && method != "AES-128") {
                        isDrmProtected = true
                    }
                    if (DRM_KEYFORMAT_REGEX.containsMatchIn(keyFormat) || DRM_KEYFORMAT_REGEX.containsMatchIn(uri)) {
                        isDrmProtected = true
                    }
                }
                line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true) -> {
                    val attrs = HLS_ATTR_REGEX.findAll(line).associate {
                        it.groupValues[1].uppercase(Locale.ROOT) to (it.groupValues[2].ifEmpty { it.groupValues[3] }).trim()
                    }
                    val peakBw = attrs["BANDWIDTH"]?.toLongOrNull() ?: 0L
                    val avgBw = attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: 0L
                    val bandwidth = peakBw.takeIf { it > 0L }
                        ?: avgBw.takeIf { it > 0L }
                        ?: HLS_BANDWIDTH_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        ?: 0L
                    val resMatch = HLS_RESOLUTION_REGEX.find(line)
                    val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                    val rawH = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                    val h = if (rawH > 0) effectiveVideoHeight(w, rawH) else {
                        com.example.downloads.DownloadHttpCompat.inferResolutionHeightFromUrl(attrs["NAME"])
                            .takeIf { it > 0 }
                            ?: com.example.downloads.DownloadHttpCompat.inferResolutionHeightFromUrl(attrs["VIDEO"])
                    }
                    pendingStreamInfLine = line
                    pendingStreamInfNeedsHeight = h <= 0
                    if (h >= 120) {
                        allHeights.add(h)
                    }
                    val fps = parseFrameRate(attrs["FRAME-RATE"])
                    val codecs = attrs["CODECS"]?.takeIf { it.isNotBlank() }
                    val isAudioOnlyVariant = h <= 0 &&
                        codecs != null &&
                        formatPrimaryVideoCodecDisplay(codecs) == null &&
                        formatPrimaryAudioCodecDisplay(codecs) != null
                    if (isAudioOnlyVariant) {
                        val aCodec = formatPrimaryAudioCodecDisplay(codecs)
                        if (aCodec != null) audioCodecs.add(aCodec)
                        val aBw = avgBw.takeIf { it > 0L } ?: peakBw
                        if (aBw > bestEstimatedAudioBw) bestEstimatedAudioBw = aBw
                        pendingStreamInfNeedsHeight = false
                    } else if (h > bestHeight || (h == bestHeight && bandwidth > bestBandwidth)) {
                        bestHeight = h
                        bestWidth = w
                        bestBandwidth = bandwidth
                        bestAverageBandwidth = if (avgBw > 0L) avgBw else bandwidth
                        if (codecs != null) bestCodecs = codecs
                        if (fps > 0.0) bestFrameRate = fps
                    } else if (bestHeight == 0 && bandwidth > bestBandwidth) {
                        bestBandwidth = bandwidth
                        bestAverageBandwidth = if (avgBw > 0L) avgBw else bandwidth
                        if (codecs != null) bestCodecs = codecs
                        if (fps > 0.0) bestFrameRate = fps
                    }
                }
                line.startsWith("#EXT-X-MEDIA:", ignoreCase = true) && line.contains("TYPE=AUDIO", ignoreCase = true) -> {
                    val attrs = HLS_ATTR_REGEX.findAll(line).associate {
                        it.groupValues[1].uppercase(Locale.ROOT) to (it.groupValues[2].ifEmpty { it.groupValues[3] }).trim()
                    }
                    audioTrackCount++
                    if (!attrs["URI"].isNullOrBlank()) hasSeparateAudioRenditions = true
                    val lang = normalizeAudioLanguage(attrs["LANGUAGE"])
                        ?: normalizeAudioLanguage(attrs["ASSOC-LANGUAGE"])
                        ?: normalizeAudioLanguage(attrs["NAME"])
                        ?: attrs["NAME"]?.trim()?.takeIf { it.isNotBlank() }
                    if (!lang.isNullOrBlank()) {
                        val isDefault = attrs["DEFAULT"].equals("YES", ignoreCase = true)
                        if (isDefault) defaultAudioLanguages.add(lang) else otherAudioLanguages.add(lang)
                    }
                    val ch = formatAudioChannels(attrs["CHANNELS"])
                    if (ch != null) audioChannels.add(ch)
                    val aCodec = formatPrimaryAudioCodecDisplay(attrs["CODECS"])
                    if (aCodec != null) audioCodecs.add(aCodec)
                    val estAud = estimateAudioBitrateFromHints(attrs["CODECS"], attrs["CHANNELS"])
                    if (estAud > bestEstimatedAudioBw) bestEstimatedAudioBw = estAud
                }
                line.startsWith("#EXT-X-BYTERANGE:", ignoreCase = true) -> {
                    val rangeLen = line.substringAfter(':').trim().substringBefore('@').toLongOrNull()
                    if (rangeLen != null && rangeLen > 0L) {
                        totalByteRangeBytes += rangeLen
                        byteRangeCount++
                    }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    hasExtInf = true
                    HLS_EXTINF_REGEX.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { d ->
                        if (d > 0.0) totalDurationSec += d
                    }
                }
            }
        }

        val audioLanguages = linkedSetOf<String>()
        (defaultAudioLanguages + otherAudioLanguages).forEach { rawLang ->
            val norm = normalizeSingleLanguageToken(rawLang) ?: rawLang.trim()
            if (norm.isNotEmpty() && audioLanguages.none { it.equals(norm, ignoreCase = true) }) {
                audioLanguages.add(norm)
            }
        }
        val specificAudioLangs = audioLanguages.filterNot { it in GENERIC_AUDIO_LABELS }
        val finalAudioLangs = specificAudioLangs.ifEmpty { audioLanguages.toList() }
        val isLive = hasExtInf && !hasEndList && !isDeclaredVod
        val availableQualities = allHeights.sortedDescending().mapNotNull { h ->
            formatQualityBucketLabel(0, h)
        }.distinct()

        val videoCodecDisplay = formatPrimaryVideoCodecDisplay(bestCodecs)
        val audioCodecDisplay = audioCodecs.firstOrNull() ?: formatPrimaryAudioCodecDisplay(bestCodecs)
        val codecHint = listOfNotNull(videoCodecDisplay, audioCodecDisplay).distinct().takeIf { it.isNotEmpty() }?.joinToString(" + ")
            ?: formatCodecDisplay(bestCodecs)
        val audioDetailsParts = buildList {
            if (audioCodecDisplay != null) add(audioCodecDisplay)
            audioChannels.take(2).forEach { add(it) }
        }
        val audioDetails = audioDetailsParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")

        val separateAudioBwForEstimate = if (hasSeparateAudioRenditions && videoCodecDisplay != null && formatPrimaryAudioCodecDisplay(bestCodecs) == null) {
            bestEstimatedAudioBw
        } else {
            0L
        }
        val bitrateForEstimate = (bestAverageBandwidth.takeIf { it > 0L } ?: bestBandwidth) + separateAudioBwForEstimate
        val estimatedSize = if (!isLive && bitrateForEstimate > 0L && totalDurationSec >= 1.0) {
            ((bitrateForEstimate / 8.0) * totalDurationSec).toLong().takeIf { it > 0L }
        } else if (!isLive && byteRangeCount > 0 && totalByteRangeBytes > 0L) {
            totalByteRangeBytes
        } else {
            null
        }

        val qualityLabel = when {
            availableQualities.size > 1 -> {
                val sorted = availableQualities.take(6).joinToString(" / ")
                val bitrate = formatBitrateLabel(bestBandwidth.takeIf { it > 0L })
                if (bitrate != null) "$sorted ($bitrate)" else sorted
            }
            bestHeight > 0 || bestBandwidth > 0L -> formatQualityFromDimensions(
                width = bestWidth,
                height = bestHeight,
                bandwidthBps = bestBandwidth.takeIf { it > 0L }
            )
            totalDurationSec >= 1.0 -> formatDurationLabel(totalDurationSec)?.let { "HLS • $it" }
            else -> null
        }

        val isMediaPlaylistOnly = hasExtInf && allHeights.isEmpty() && audioLanguages.isEmpty() && firstVariantUrl == null
        return ParsedStreamManifestMetadata(
            qualityLabel = qualityLabel,
            audioLanguage = finalAudioLangs.takeIf { it.isNotEmpty() }?.joinToString(", "),
            sizeBytes = estimatedSize,
            isDrmProtected = isDrmProtected,
            isLive = isLive,
            durationSeconds = totalDurationSec,
            availableQualities = availableQualities,
            isMediaPlaylistOnly = isMediaPlaylistOnly,
            bestBandwidthBps = bitrateForEstimate,
            audioBandwidthBps = bestEstimatedAudioBw,
            codecHint = codecHint,
            audioDetails = audioDetails,
            frameRate = bestFrameRate,
            formatLabel = "HLS",
            audioTrackCount = audioTrackCount,
            firstVariantUrl = firstVariantUrl
        )
    }

    internal fun hasActualDashDrm(mpdText: String): Boolean {
        val cpRegex = Regex("""<ContentProtection\b([^>]*)>""", RegexOption.IGNORE_CASE)
        for (match in cpRegex.findAll(mpdText)) {
            val attrs = MPD_ATTR_REGEX.findAll(match.groupValues[1])
                .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2].lowercase(Locale.ROOT) }
            val scheme = attrs["schemeiduri"].orEmpty()
            val value = attrs["value"].orEmpty()
            if (scheme.contains("edef8ba9") || // Widevine
                scheme.contains("9a04f079") || // PlayReady
                scheme.contains("e2719d58") || // ClearKey
                scheme.contains("94ce86fb") || // FairPlay
                scheme.contains("f239e769") || // Adobe PrimeTime
                scheme.contains("mp4protection") ||
                value.contains("cenc") ||
                value.contains("cbcs") ||
                value.contains("cens") ||
                value.contains("cbc1")
            ) {
                return true
            }
        }
        return false
    }

    private fun estimateDashSegmentTimelineDuration(body: String): Double {
        val stBlockRegex = Regex(
            """<SegmentTemplate\b([^>]*)>(.*?)</SegmentTemplate>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val sRegex = Regex("""<S\b([^>]*)/?>""", RegexOption.IGNORE_CASE)
        var maxSec = 0.0
        for (stMatch in stBlockRegex.findAll(body)) {
            val timescale = MPD_ATTR_REGEX.findAll(stMatch.groupValues[1])
                .firstOrNull { it.groupValues[1].equals("timescale", ignoreCase = true) }
                ?.groupValues?.getOrNull(2)?.toLongOrNull()?.coerceAtLeast(1L) ?: 1L
            var totalTicks = 0.0
            for (sMatch in sRegex.findAll(stMatch.groupValues[2])) {
                val attrs = MPD_ATTR_REGEX.findAll(sMatch.groupValues[1])
                    .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                val d = attrs["d"]?.toDoubleOrNull() ?: continue
                if (d <= 0.0) continue
                val r = attrs["r"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                totalTicks += d * (r + 1L)
            }
            val sec = if (totalTicks > 0.0) totalTicks / timescale.toDouble() else 0.0
            if (sec > maxSec) maxSec = sec
        }
        return maxSec
    }

    fun parseDashManifest(mpdText: String): ParsedStreamManifestMetadata {
        if (mpdText.isBlank()) return ParsedStreamManifestMetadata()
        var bestHeight = 0
        var bestWidth = 0
        var bestVideoBandwidth = 0L
        var bestAudioBandwidth = 0L
        var bestVideoCodecs: String? = null
        var bestAudioCodecs: String? = null
        var bestFrameRate = 0.0
        val allHeights = linkedSetOf<Int>()
        val audioLanguages = linkedSetOf<String>()
        val audioChannels = linkedSetOf<String>()
        val audioRoles = linkedSetOf<String>()
        var audioTrackCount = 0
        val isDrmProtected = hasActualDashDrm(mpdText)
        val isLive = MPD_TYPE_DYNAMIC_REGEX.containsMatchIn(mpdText)
        var durationSeconds = MPD_DURATION_ATTR_REGEX.find(mpdText)
            ?.groupValues?.getOrNull(1)
            ?.let { parseIsoDurationSeconds(it) } ?: 0.0
        if (durationSeconds <= 0.0) {
            val periodDurRegex = Regex("""<Period\b[^>]*\bduration\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
            durationSeconds = periodDurRegex.findAll(mpdText)
                .map { parseIsoDurationSeconds(it.groupValues[1]) }
                .filter { it > 0.0 }
                .sum()
        }

        val adaptationBlockRegex = Regex(
            """<AdaptationSet\b([^>]*)(?:>(.*?)</AdaptationSet>|/>)""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        val repRegex = Regex("""<Representation\b([^>]+)(?:>|/>)""", RegexOption.IGNORE_CASE)
        val childLabelRegex = Regex("""<Label[^>]*>([^<]+)</Label>""", RegexOption.IGNORE_CASE)
        val childRoleRegex = Regex("""<Role\b[^>]*\bvalue\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
        val childChannelRegex = Regex("""<AudioChannelConfiguration\b[^>]*\bvalue\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
        val childAudioMimeRegex = Regex("""mimeType\s*=\s*"audio/""", RegexOption.IGNORE_CASE)
        val childVideoMimeRegex = Regex("""mimeType\s*=\s*"video/""", RegexOption.IGNORE_CASE)
        var timelineFallbackDuration = 0.0

        val adaptMatches = adaptationBlockRegex.findAll(mpdText).toList()
        if (adaptMatches.isNotEmpty()) {
            for (match in adaptMatches) {
                val attrs = MPD_ATTR_REGEX.findAll(match.groupValues[1])
                    .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                val body = match.groupValues.getOrNull(2).orEmpty()
                val contentType = attrs["contenttype"]?.lowercase(Locale.ROOT).orEmpty()
                val mimeType = attrs["mimetype"]?.lowercase(Locale.ROOT).orEmpty()
                val isAudioSet = contentType == "audio" ||
                    mimeType.startsWith("audio/") ||
                    (contentType.isEmpty() && mimeType.isEmpty() && childAudioMimeRegex.containsMatchIn(body) && !childVideoMimeRegex.containsMatchIn(body))
                val isVideoSet = contentType == "video" ||
                    mimeType.startsWith("video/") ||
                    (contentType.isEmpty() && mimeType.isEmpty() && childVideoMimeRegex.containsMatchIn(body))

                if (durationSeconds <= 0.0 && timelineFallbackDuration <= 0.0) {
                    val est = estimateDashSegmentTimelineDuration(body)
                    if (est > 0.0) timelineFallbackDuration = est
                }

                if (isAudioSet) {
                    val childLabel = childLabelRegex.find(body)?.groupValues?.getOrNull(1)?.trim()
                    val roleVal = childRoleRegex.find(body)?.groupValues?.getOrNull(1)?.trim()
                    if (!roleVal.isNullOrBlank() && !roleVal.equals("main", ignoreCase = true)) {
                        audioRoles.add(roleVal.replaceFirstChar { it.titlecase(Locale.ENGLISH) })
                    }
                    childChannelRegex.findAll(body).forEach { cm ->
                        formatAudioChannels(cm.groupValues[1])?.let { audioChannels.add(it) }
                    }
                    val adaptLang = normalizeAudioLanguage(attrs["lang"])
                        ?: normalizeAudioLanguage(attrs["label"])
                        ?: normalizeAudioLanguage(childLabel)
                        ?: childLabel?.takeIf { it.isNotBlank() }
                    if (!adaptLang.isNullOrBlank()) {
                        audioLanguages.add(adaptLang)
                    }
                    var repsInAudioSet = 0
                    for (repMatch in repRegex.findAll(body)) {
                        repsInAudioSet++
                        val rAttrs = MPD_ATTR_REGEX.findAll(repMatch.groupValues[1])
                            .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                        val bw = rAttrs["bandwidth"]?.toLongOrNull() ?: 0L
                        val codecs = rAttrs["codecs"] ?: attrs["codecs"]
                        if (bw > bestAudioBandwidth) {
                            bestAudioBandwidth = bw
                            if (!codecs.isNullOrBlank()) bestAudioCodecs = codecs
                        } else if (bestAudioCodecs == null && !codecs.isNullOrBlank()) {
                            bestAudioCodecs = codecs
                        }
                        normalizeAudioLanguage(rAttrs["lang"])?.let { audioLanguages.add(it) }
                    }
                    audioTrackCount += repsInAudioSet.coerceAtLeast(1)
                } else {
                    for (repMatch in repRegex.findAll(body)) {
                        val rAttrs = MPD_ATTR_REGEX.findAll(repMatch.groupValues[1])
                            .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                        val rMime = rAttrs["mimetype"]?.lowercase(Locale.ROOT) ?: mimeType
                        val codecs = rAttrs["codecs"] ?: attrs["codecs"]
                        val inferredAudio = rMime.isEmpty() && codecs != null &&
                            formatPrimaryAudioCodecDisplay(codecs) != null &&
                            formatPrimaryVideoCodecDisplay(codecs) == null
                        val inferredVideo = rMime.isEmpty() && codecs != null &&
                            formatPrimaryVideoCodecDisplay(codecs) != null
                        if (rMime.startsWith("audio/") || inferredAudio) {
                            val bw = rAttrs["bandwidth"]?.toLongOrNull() ?: 0L
                            if (bw > bestAudioBandwidth) {
                                bestAudioBandwidth = bw
                                bestAudioCodecs = codecs
                            } else if (bestAudioCodecs == null && !codecs.isNullOrBlank()) {
                                bestAudioCodecs = codecs
                            }
                            (normalizeAudioLanguage(rAttrs["lang"]) ?: normalizeAudioLanguage(attrs["lang"]))
                                ?.let { audioLanguages.add(it) }
                            audioTrackCount++
                            continue
                        }
                        if (!isVideoSet && !rMime.startsWith("video/") && !inferredVideo &&
                            rAttrs["height"] == null && rAttrs["width"] == null
                        ) {
                            continue
                        }
                        val w = rAttrs["width"]?.toIntOrNull() ?: 0
                        val rawH = rAttrs["height"]?.toIntOrNull() ?: 0
                        val h = effectiveVideoHeight(w, rawH)
                        val bw = rAttrs["bandwidth"]?.toLongOrNull() ?: 0L
                        val fps = parseFrameRate(rAttrs["framerate"] ?: attrs["framerate"])
                        if (h >= 120) {
                            allHeights.add(h)
                            if (h > bestHeight || (h == bestHeight && bw > bestVideoBandwidth)) {
                                bestHeight = h
                                bestWidth = w
                                bestVideoBandwidth = bw
                                if (!codecs.isNullOrBlank()) bestVideoCodecs = codecs
                                if (fps > 0.0) bestFrameRate = fps
                            }
                        } else if (bestHeight == 0 && bw > bestVideoBandwidth) {
                            bestVideoBandwidth = bw
                            if (!codecs.isNullOrBlank()) bestVideoCodecs = codecs
                            if (fps > 0.0) bestFrameRate = fps
                        }
                    }
                }
            }
        } else {
            for (match in repRegex.findAll(mpdText)) {
                val attrs = MPD_ATTR_REGEX.findAll(match.groupValues[1])
                    .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
                val rMime = attrs["mimetype"]?.lowercase(Locale.ROOT).orEmpty()
                val codecs = attrs["codecs"]
                val bw = attrs["bandwidth"]?.toLongOrNull() ?: 0L
                val inferredAudio = rMime.isEmpty() && codecs != null &&
                    formatPrimaryAudioCodecDisplay(codecs) != null &&
                    formatPrimaryVideoCodecDisplay(codecs) == null
                if (rMime.startsWith("audio/") || inferredAudio) {
                    if (bw > bestAudioBandwidth) {
                        bestAudioBandwidth = bw
                        bestAudioCodecs = codecs
                    } else if (bestAudioCodecs == null && !codecs.isNullOrBlank()) {
                        bestAudioCodecs = codecs
                    }
                    normalizeAudioLanguage(attrs["lang"])?.let { audioLanguages.add(it) }
                    audioTrackCount++
                    continue
                }
                val w = attrs["width"]?.toIntOrNull() ?: 0
                val rawH = attrs["height"]?.toIntOrNull() ?: 0
                val h = effectiveVideoHeight(w, rawH)
                if (h >= 120) {
                    allHeights.add(h)
                    if (h > bestHeight || (h == bestHeight && bw > bestVideoBandwidth)) {
                        bestHeight = h
                        bestWidth = w
                        bestVideoBandwidth = bw
                        bestVideoCodecs = attrs["codecs"]
                        val fps = parseFrameRate(attrs["framerate"])
                        if (fps > 0.0) bestFrameRate = fps
                    }
                } else if (bestHeight == 0 && bw > bestVideoBandwidth) {
                    bestVideoBandwidth = bw
                }
            }
        }
        if (durationSeconds <= 0.0 && timelineFallbackDuration > 0.0) {
            durationSeconds = timelineFallbackDuration
        }

        val availableQualities = allHeights.sortedDescending().mapNotNull { h ->
            formatQualityBucketLabel(0, h)
        }.distinct()
        val combinedBandwidth = bestVideoBandwidth + bestAudioBandwidth
        val estimatedSize = if (!isLive && combinedBandwidth > 0L && durationSeconds > 0.0) {
            ((combinedBandwidth / 8.0) * durationSeconds).toLong().takeIf { it > 0L }
        } else {
            null
        }

        val dedupedDashLangs = linkedSetOf<String>()
        audioLanguages.forEach { rawLang ->
            val norm = normalizeSingleLanguageToken(rawLang) ?: rawLang.trim()
            if (norm.isNotEmpty() && dedupedDashLangs.none { it.equals(norm, ignoreCase = true) }) {
                dedupedDashLangs.add(norm)
            }
        }
        val specificDashLangs = dedupedDashLangs.filterNot { it in GENERIC_AUDIO_LABELS }
        val finalDashLangs = specificDashLangs.ifEmpty { dedupedDashLangs.toList() }

        val videoCodecDisplay = formatPrimaryVideoCodecDisplay(bestVideoCodecs)
        val audioCodecDisplay = formatPrimaryAudioCodecDisplay(bestAudioCodecs)
        val codecHint = listOfNotNull(videoCodecDisplay, audioCodecDisplay).distinct().takeIf { it.isNotEmpty() }?.joinToString(" + ")
        val audioDetailsParts = buildList {
            if (audioCodecDisplay != null) add(audioCodecDisplay)
            audioChannels.take(2).forEach { add(it) }
            audioRoles.take(1).forEach { add(it) }
        }
        val audioDetails = audioDetailsParts.takeIf { it.isNotEmpty() }?.joinToString(" • ")

        val qualityLabel = when {
            availableQualities.size > 1 -> {
                val sorted = availableQualities.take(6).joinToString(" / ")
                val bitrate = formatBitrateLabel(bestVideoBandwidth.takeIf { it > 0L })
                if (bitrate != null) "$sorted ($bitrate)" else sorted
            }
            bestHeight > 0 || bestVideoBandwidth > 0L -> formatQualityFromDimensions(
                width = bestWidth,
                height = bestHeight,
                bandwidthBps = bestVideoBandwidth.takeIf { it > 0L }
            )
            else -> null
        }

        return ParsedStreamManifestMetadata(
            qualityLabel = qualityLabel,
            audioLanguage = finalDashLangs.takeIf { it.isNotEmpty() }?.joinToString(", "),
            sizeBytes = estimatedSize,
            isDrmProtected = isDrmProtected,
            isLive = isLive,
            durationSeconds = durationSeconds,
            availableQualities = availableQualities,
            bestBandwidthBps = combinedBandwidth,
            audioBandwidthBps = bestAudioBandwidth,
            codecHint = codecHint,
            audioDetails = audioDetails,
            frameRate = bestFrameRate,
            formatLabel = "DASH",
            audioTrackCount = audioTrackCount
        )
    }

    fun getCachedMetadata(url: String): SniffedMediaItem? = metadataCache[url]

    fun probeMediaMetadata(
        item: SniffedMediaItem,
        pageUrl: String? = null,
        userAgent: String? = null,
        cookieHeader: String? = null
    ): SniffedMediaItem {
        val cleanUrl = item.url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) &&
            !cleanUrl.startsWith("https://", ignoreCase = true)
        ) {
            return item.copy(isMetadataLoading = false)
        }

        metadataCache[cleanUrl]?.let { cached ->
            val mergedCached = item.copy(
                kind = cached.kind,
                isLiveStream = cached.isLiveStream,
                sizeBytes = item.sizeBytes ?: cached.sizeBytes,
                estimatedSizeBytes = item.estimatedSizeBytes ?: cached.estimatedSizeBytes,
                durationSeconds = if (item.durationSeconds > 0.0) item.durationSeconds else cached.durationSeconds,
                availableQualities = if (cached.hasManifestMetadata && cached.availableQualities.isNotEmpty()) {
                    cached.availableQualities
                } else {
                    mergeSortedQualities(item.availableQualities, cached.availableQualities)
                },
                isDrmProtected = item.isDrmProtected || cached.isDrmProtected,
                qualityLabel = if (cached.hasManifestMetadata && !cached.qualityLabel.isNullOrBlank()) {
                    cached.qualityLabel
                } else {
                    item.qualityLabel ?: cached.qualityLabel
                },
                audioLanguage = if (cached.hasManifestMetadata && !cached.audioLanguage.isNullOrBlank()) {
                    cached.audioLanguage
                } else {
                    dedupeLanguages(item.audioLanguage, cached.audioLanguage)
                },
                mimeHint = item.mimeHint ?: cached.mimeHint,
                refererUrl = item.refererUrl ?: cached.refererUrl,
                isMetadataLoading = false,
                hasManifestMetadata = item.hasManifestMetadata || cached.hasManifestMetadata,
                codecHint = item.codecHint ?: cached.codecHint,
                bitrateBps = item.bitrateBps ?: cached.bitrateBps,
                audioDetails = item.audioDetails ?: cached.audioDetails,
                frameRate = if (item.frameRate > 0.0) item.frameRate else cached.frameRate,
                formatLabel = item.formatLabel ?: cached.formatLabel
            )
            if (cleanUrl in completedProbeUrls || mergedCached.sizeBytes != null || mergedCached.hasManifestMetadata) {
                return mergedCached
            }
        }
        if (isProbeRecentlyFailed(cleanUrl)) {
            return item.copy(isMetadataLoading = false)
        }

        val effectiveReferer = item.refererUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: pageUrl?.trim()?.takeIf { it.startsWith("http", ignoreCase = true) }
        val effectiveOrigin = deriveOriginHeader(effectiveReferer)
        val targetDomain = normalizeSiteDomain(cleanUrl)

        fun Request.Builder.applyCommonHeaders(): Request.Builder {
            if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
            if (!effectiveReferer.isNullOrBlank()) header("Referer", effectiveReferer)
            if (!effectiveOrigin.isNullOrBlank()) header("Origin", effectiveOrigin)
            if (!cookieHeader.isNullOrBlank() && targetDomain.isNotBlank()) {
                header("Cookie", cookieHeader)
                tag(CookieOriginTag::class.java, CookieOriginTag(targetDomain))
            }
            return this
        }

        var foundKind = item.kind
        var foundIsLive = item.isLiveStream
        var foundSize = item.sizeBytes
        var foundEstimatedSize = item.estimatedSizeBytes
        var foundDurationSec = item.durationSeconds
        var foundAvailableQualities = item.availableQualities
        var foundIsDrm = item.isDrmProtected
        var foundQuality = item.qualityLabel
        var foundLanguage = item.audioLanguage
        var foundMime = item.mimeHint
        var foundHasManifest = item.hasManifestMetadata
        var foundIsVariant = item.isVariantPlaylist
        var foundCodecHint = item.codecHint
        var foundBitrateBps = item.bitrateBps
        var foundAudioDetails = item.audioDetails
        var foundFrameRate = item.frameRate
        var foundFormatLabel = item.formatLabel
        var probeSucceeded = false

        fun executeManifestGetWithFallback(targetUrl: String): Pair<String?, String>? {
            val profiles = com.example.downloads.DownloadHttpCompat.buildStreamHeaderFallbackOrder(
                referer = effectiveReferer,
                hasCookies = !cookieHeader.isNullOrBlank()
            )
            var idx = 0
            var transientRetries = 0
            val maxTransientRetries = 3
            while (idx < profiles.size) {
                val profile = profiles[idx]
                val reqBuilder = Request.Builder().url(targetUrl).get()
                com.example.downloads.DownloadHttpCompat.applyStreamHeaderProfile(
                    builder = reqBuilder,
                    url = targetUrl,
                    userAgent = userAgent.orEmpty(),
                    referer = effectiveReferer,
                    cookies = cookieHeader,
                    profile = profile
                )
                if (profile.includeCookies && !cookieHeader.isNullOrBlank() && targetDomain.isNotBlank()) {
                    reqBuilder.tag(CookieOriginTag::class.java, CookieOriginTag(targetDomain))
                }
                val baseProbeClient = com.example.proxy.ProxyManager.getOkHttpClient(probeClient, forDownloads = true)
                val client = if (profile.forceHttp1) {
                    com.example.downloads.DownloadHttpCompat.http1ClientFor(baseProbeClient)
                } else {
                    baseProbeClient
                }
                var jumpToHttp1 = false
                var retryAfterMs: Long? = null
                val outcome = runCatching {
                    client.newCall(reqBuilder.build()).execute().use { resp ->
                        if (resp.code == 403) return@use null
                        if (com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(resp.code)) {
                            if (transientRetries < maxTransientRetries) {
                                retryAfterMs = com.example.downloads.DownloadHttpCompat.parseRetryAfterMillis(
                                    resp.header("Retry-After"),
                                    maxMs = 1_500L
                                ) ?: 300L
                                if (resp.code == 502 || resp.code == 504 || resp.code in 520..526) {
                                    jumpToHttp1 = true
                                }
                                transientRetries++
                                return@use null
                            }
                            return@use "" to ""
                        }
                        if (!resp.isSuccessful) return@use "" to ""
                        val respMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
                        val bodyText = resp.body?.source()?.let { src ->
                            src.request(1_048_576L)
                            src.buffer.clone().readUtf8()
                        }.orEmpty()
                        respMime to bodyText
                    }
                }.getOrNull()
                if (outcome != null) {
                    return if (outcome.second.isEmpty() && outcome.first.isNullOrEmpty()) null else outcome
                }
                if (retryAfterMs != null) {
                    runCatching { Thread.sleep(retryAfterMs!!) }
                }
                idx = if (jumpToHttp1) {
                    val http1Idx = profiles.indexOfFirst { it.forceHttp1 }
                    if (http1Idx >= 0 && http1Idx > idx) http1Idx else idx + 1
                } else {
                    idx + 1
                }
            }
            return null
        }

        fun applyParsedManifest(parsed: ParsedStreamManifestMetadata, sourceManifestUrl: String) {
            if (!parsed.qualityLabel.isNullOrBlank()) foundQuality = parsed.qualityLabel
            if (!parsed.audioLanguage.isNullOrBlank()) foundLanguage = parsed.audioLanguage
            if (parsed.sizeBytes != null) foundEstimatedSize = parsed.sizeBytes
            if (parsed.durationSeconds > 0.0) foundDurationSec = parsed.durationSeconds
            if (parsed.availableQualities.isNotEmpty()) {
                foundAvailableQualities = parsed.availableQualities
            }
            if (parsed.isDrmProtected) foundIsDrm = true
            if (!parsed.codecHint.isNullOrBlank()) foundCodecHint = parsed.codecHint
            if (parsed.bestBandwidthBps > 0L) foundBitrateBps = parsed.bestBandwidthBps
            if (!parsed.audioDetails.isNullOrBlank()) foundAudioDetails = parsed.audioDetails
            if (parsed.frameRate > 0.0) foundFrameRate = parsed.frameRate
            if (!parsed.formatLabel.isNullOrBlank()) foundFormatLabel = parsed.formatLabel
            foundIsLive = parsed.isLive
            foundIsVariant = parsed.isMediaPlaylistOnly
            foundHasManifest = true

            // If HLS master playlist has no duration, probe one child variant playlist to compute real duration and estimated size
            if (parsed.formatLabel == "HLS" &&
                !parsed.isMediaPlaylistOnly &&
                parsed.durationSeconds <= 0.0 &&
                !parsed.firstVariantUrl.isNullOrBlank() &&
                parsed.bestBandwidthBps > 0L
            ) {
                val childUrl = com.example.downloads.HlsToMp4Downloader.resolveHlsUrl(sourceManifestUrl, parsed.firstVariantUrl)
                runCatching {
                    executeManifestGetWithFallback(childUrl)?.let { (_, childBody) ->
                        if (childBody.trimStart('\uFEFF').startsWith("#EXTM3U", ignoreCase = true)) {
                            val childParsed = parseHlsMasterManifest(childBody)
                            if (childParsed.durationSeconds >= 1.0) {
                                foundDurationSec = childParsed.durationSeconds
                                foundIsLive = childParsed.isLive
                                if (!childParsed.isLive) {
                                    foundEstimatedSize = ((parsed.bestBandwidthBps / 8.0) * childParsed.durationSeconds)
                                        .toLong().takeIf { it > 0L }
                                }
                            } else if (childParsed.isLive) {
                                foundIsLive = true
                            }
                        }
                    }
                }
            }

            // If a single media-only HLS playlist was sniffed, check sibling master playlists for full quality/audio info
            if (parsed.formatLabel == "HLS" && parsed.isMediaPlaylistOnly) {
                val measuredDur = parsed.durationSeconds
                val siblings = com.example.downloads.HlsToMp4Downloader.buildSiblingMasterCandidates(sourceManifestUrl)
                for (sibUrl in siblings) {
                    val sibBody = runCatching { executeManifestGetWithFallback(sibUrl)?.second }.getOrNull() ?: continue
                    if (!sibBody.trimStart('\uFEFF').startsWith("#EXTM3U", ignoreCase = true)) continue
                    val sibParsed = parseHlsMasterManifest(sibBody)
                    if (sibParsed.availableQualities.size >= 2 || !sibParsed.audioLanguage.isNullOrBlank()) {
                        if (!sibParsed.qualityLabel.isNullOrBlank()) foundQuality = sibParsed.qualityLabel
                        if (!sibParsed.audioLanguage.isNullOrBlank()) foundLanguage = sibParsed.audioLanguage
                        if (sibParsed.availableQualities.isNotEmpty()) foundAvailableQualities = sibParsed.availableQualities
                        if (!sibParsed.codecHint.isNullOrBlank()) foundCodecHint = sibParsed.codecHint
                        if (sibParsed.bestBandwidthBps > 0L) foundBitrateBps = sibParsed.bestBandwidthBps
                        if (!sibParsed.audioDetails.isNullOrBlank()) foundAudioDetails = sibParsed.audioDetails
                        if (sibParsed.frameRate > 0.0) foundFrameRate = sibParsed.frameRate
                        if (sibParsed.isDrmProtected) foundIsDrm = true
                        if (measuredDur >= 1.0 && !parsed.isLive && sibParsed.bestBandwidthBps > 0L) {
                            foundDurationSec = measuredDur
                            foundEstimatedSize = ((sibParsed.bestBandwidthBps / 8.0) * measuredDur).toLong().takeIf { it > 0L }
                        }
                        foundIsVariant = true
                        break
                    }
                }
            }
        }

        if (item.kind == SniffedMediaKind.STREAM) {
            runCatching {
                executeManifestGetWithFallback(cleanUrl)?.let { (respMime, bodyText) ->
                    probeSucceeded = true
                    if (foundMime == null && !respMime.isNullOrBlank()) {
                        foundMime = respMime
                    }
                    val parsed = if (cleanUrl.contains(".mpd", ignoreCase = true) ||
                        bodyText.contains("<MPD", ignoreCase = true) ||
                        respMime == "application/dash+xml"
                    ) {
                        parseDashManifest(bodyText)
                    } else {
                        parseHlsMasterManifest(bodyText)
                    }
                    applyParsedManifest(parsed, cleanUrl)
                }
            }
        } else {
            if (foundSize == null) {
                runCatching {
                    val headAttempts = listOf(false, true)
                    for (useFallback in headAttempts) {
                        val reqBuilder = Request.Builder().url(cleanUrl).head()
                        val baseProbeClient = com.example.proxy.ProxyManager.getOkHttpClient(probeClient, forDownloads = true)
                        val client = if (useFallback) {
                            if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
                            if (!effectiveReferer.isNullOrBlank()) reqBuilder.header("Referer", effectiveReferer)
                            if (!cookieHeader.isNullOrBlank() && targetDomain.isNotBlank()) {
                                reqBuilder.header("Cookie", cookieHeader)
                                reqBuilder.tag(CookieOriginTag::class.java, CookieOriginTag(targetDomain))
                            }
                            com.example.downloads.DownloadHttpCompat.http1ClientFor(baseProbeClient)
                        } else {
                            reqBuilder.applyCommonHeaders()
                            baseProbeClient
                        }
                        var shouldRetryFallback = false
                        client.newCall(reqBuilder.build()).execute().use { resp ->
                            if (!useFallback && (resp.code == 403 || com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(resp.code))) {
                                shouldRetryFallback = true
                                return@use
                            }
                            if (resp.isSuccessful) {
                                probeSucceeded = true
                                val respMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
                                val isNonMediaPayload = respMime != null && (
                                    respMime.startsWith("text/") ||
                                        respMime == "application/json" ||
                                        respMime == "application/vnd.apple.mpegurl" ||
                                        respMime == "application/x-mpegurl" ||
                                        respMime == "application/dash+xml"
                                    )
                                if (!isNonMediaPayload && !isPartialSegmentUrl(cleanUrl)) {
                                    foundSize = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                                }
                                if (foundMime == null && !respMime.isNullOrBlank()) {
                                    foundMime = respMime
                                }
                                if (respMime == "application/vnd.apple.mpegurl" ||
                                    respMime == "application/x-mpegurl" ||
                                    respMime == "application/dash+xml"
                                ) {
                                    foundKind = SniffedMediaKind.STREAM
                                    foundIsLive = false
                                }
                                if (foundLanguage == null) {
                                    foundLanguage = normalizeAudioLanguage(resp.header("Content-Language"))
                                }
                            }
                        }
                        if (!shouldRetryFallback) break
                    }
                }
            }
            if (foundKind == SniffedMediaKind.STREAM && (foundQuality == null || foundLanguage == null || !foundHasManifest)) {
                runCatching {
                    executeManifestGetWithFallback(cleanUrl)?.let { (_, bodyText) ->
                        probeSucceeded = true
                        val parsed = if (foundMime == "application/dash+xml" || bodyText.contains("<MPD", ignoreCase = true)) {
                            parseDashManifest(bodyText)
                        } else {
                            parseHlsMasterManifest(bodyText)
                        }
                        applyParsedManifest(parsed, cleanUrl)
                    }
                }
            } else if (foundSize == null) {
                runCatching {
                    val rangeAttempts = listOf(false, true)
                    for (useFallback in rangeAttempts) {
                        val reqBuilder = Request.Builder()
                            .url(cleanUrl)
                            .get()
                            .header("Range", "bytes=0-0")
                        val baseProbeClient = com.example.proxy.ProxyManager.getOkHttpClient(probeClient, forDownloads = true)
                        val client = if (useFallback) {
                            if (!userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", userAgent)
                            if (!effectiveReferer.isNullOrBlank()) reqBuilder.header("Referer", effectiveReferer)
                            if (!cookieHeader.isNullOrBlank() && targetDomain.isNotBlank()) {
                                reqBuilder.header("Cookie", cookieHeader)
                                reqBuilder.tag(CookieOriginTag::class.java, CookieOriginTag(targetDomain))
                            }
                            com.example.downloads.DownloadHttpCompat.http1ClientFor(baseProbeClient)
                        } else {
                            reqBuilder.applyCommonHeaders()
                            baseProbeClient
                        }
                        var shouldRetryFallback = false
                        client.newCall(reqBuilder.build()).execute().use { resp ->
                            if (!useFallback && (resp.code == 403 || com.example.downloads.DownloadHttpCompat.isRetryableHttpCode(resp.code))) {
                                shouldRetryFallback = true
                                return@use
                            }
                            if (resp.code == 206 || resp.isSuccessful) {
                                probeSucceeded = true
                                val contentRange = resp.header("Content-Range")
                                val rangeTotal = contentRange?.let { cr ->
                                    CONTENT_RANGE_TOTAL_REGEX.find(cr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                                }?.takeIf { it > 0L }
                                val fallbackLen = if (resp.code == 200) {
                                    resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                                } else {
                                    null
                                }
                                val respMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
                                val isNonMediaPayload = respMime != null && (
                                    respMime.startsWith("text/") ||
                                        respMime == "application/json" ||
                                        respMime == "application/vnd.apple.mpegurl" ||
                                        respMime == "application/x-mpegurl" ||
                                        respMime == "application/dash+xml"
                                    )
                                if (!isNonMediaPayload && !isPartialSegmentUrl(cleanUrl)) {
                                    foundSize = rangeTotal ?: fallbackLen
                                }
                                if (foundMime == null && !respMime.isNullOrBlank()) {
                                    foundMime = respMime
                                }
                                if (respMime == "application/vnd.apple.mpegurl" ||
                                    respMime == "application/x-mpegurl" ||
                                    respMime == "application/dash+xml"
                                ) {
                                    foundKind = SniffedMediaKind.STREAM
                                    foundFormatLabel = if (respMime == "application/dash+xml") "DASH" else "HLS"
                                }
                                if (foundLanguage == null) {
                                    foundLanguage = normalizeAudioLanguage(resp.header("Content-Language"))
                                }
                            }
                        }
                        if (!shouldRetryFallback) break
                    }
                }
            }
        }

        val updated = item.copy(
            kind = foundKind,
            isLiveStream = foundIsLive,
            mimeHint = foundMime,
            sizeBytes = foundSize,
            estimatedSizeBytes = foundEstimatedSize,
            durationSeconds = foundDurationSec,
            availableQualities = foundAvailableQualities,
            isDrmProtected = foundIsDrm,
            qualityLabel = foundQuality,
            audioLanguage = foundLanguage,
            refererUrl = effectiveReferer,
            isVariantPlaylist = foundIsVariant,
            isMetadataLoading = false,
            hasManifestMetadata = foundHasManifest,
            codecHint = foundCodecHint,
            bitrateBps = foundBitrateBps,
            audioDetails = foundAudioDetails,
            frameRate = foundFrameRate,
            formatLabel = foundFormatLabel
        )
        if (probeSucceeded || foundSize != null || foundEstimatedSize != null || foundQuality != null || foundLanguage != null) {
            metadataCache[cleanUrl] = updated
            if (probeSucceeded) {
                completedProbeUrls.add(cleanUrl)
                failedProbeTimestamps.remove(cleanUrl)
            }
        } else {
            recordProbeFailure(cleanUrl)
        }
        return updated
    }
}
