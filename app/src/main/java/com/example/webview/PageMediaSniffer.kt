package com.example.webview

import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs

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
    val isMetadataLoading: Boolean = false
)

data class ParsedStreamManifestMetadata(
    val qualityLabel: String? = null,
    val audioLanguage: String? = null,
    val sizeBytes: Long? = null
)

object PageMediaSniffer {
    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mov", "m4v", "mkv", "3gp", "avi", "flv")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "weba")
    private val STREAM_EXTENSIONS = setOf("m3u8", "mpd")

    private val IGNORED_SEGMENT_PREFIXES = listOf("seg-", "seg_", "chunk-", "chunk_", "frag-", "frag_")
    private val AD_OR_BEACON_TOKENS = listOf(
        "doubleclick",
        "googlesyndication",
        "pagead",
        "/ads/",
        "adservice",
        "analytics",
        "pixel."
    )

    private val ALL_MEDIA_EXTENSIONS = VIDEO_EXTENSIONS + AUDIO_EXTENSIONS + STREAM_EXTENSIONS

    private val DIMENSIONS_REGEX = Regex("""(?i)\b(\d{3,4})\s*[x×]\s*(\d{3,4})\b""")
    private val P_RES_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(4320|2160|1440|1080|720|540|480|360|240|144)p(?:[^a-z0-9]|$)""")
    private val KEYWORD_RES_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(8k|4k|uhd|qhd|2k|full\s*hd|fhd|hd|sd)(?:[^a-z0-9]|$)""")
    private val AUDIO_KBPS_REGEX = Regex("""(?i)(?:^|[^a-z0-9])(\d{2,4})\s*k(?:bps)?(?:[^a-z0-9]|$)""")
    private val CONTENT_RANGE_TOTAL_REGEX = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE)
    private val HLS_BANDWIDTH_REGEX = Regex("""BANDWIDTH=(\d+)""")
    private val HLS_RESOLUTION_REGEX = Regex("""RESOLUTION=(\d+)x(\d+)""")
    private val HLS_AUDIO_TAG_REGEX = Regex("""#EXT-X-MEDIA:([^\r\n]+)""")
    private val MPD_ATTR_REGEX = Regex("""(\w+)\s*=\s*"([^"]*)"""")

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
        "pa" to "Punjabi",
        "pan" to "Punjabi",
        "punjabi" to "Punjabi",
        "mr" to "Marathi",
        "mar" to "Marathi",
        "marathi" to "Marathi",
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
        "zh" to "Chinese",
        "zho" to "Chinese",
        "chi" to "Chinese",
        "chinese" to "Chinese",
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
        "punjabi", "marathi", "arabic", "russian", "portuguese", "italian",
        "turkish", "indonesian", "chinese", "mandarin", "cantonese"
    )

    private val metadataCache: MutableMap<String, SniffedMediaItem> = Collections.synchronizedMap(
        object : LinkedHashMap<String, SniffedMediaItem>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SniffedMediaItem>?): Boolean {
                return size > 120
            }
        }
    )

    private val probeClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3500L, TimeUnit.MILLISECONDS)
            .readTimeout(3500L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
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
        val parts = cleaned.split(',', ';', '/')
            .mapNotNull { token -> normalizeSingleLanguageToken(token) }
            .distinct()
        return parts.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }

    private fun normalizeSingleLanguageToken(rawToken: String?): String? {
        val token = rawToken?.trim()
            ?.trim('"', '\'', '[', ']', '(', ')')
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        if (token.isEmpty() || token == "und" || token == "unknown" || token == "none" || token == "null") {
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
        return null
    }

    fun extractAudioLanguageFromHints(vararg hints: String?): String? {
        for (raw in hints) {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) continue
            val lower = text.lowercase(Locale.ROOT)
            for (word in LONG_LANGUAGE_WORDS) {
                val pattern = Regex("""(?:^|[^a-z])${Regex.escape(word)}(?:[^a-z]|$)""")
                if (pattern.containsMatchIn(lower)) {
                    normalizeSingleLanguageToken(word)?.let { return it }
                }
            }
        }
        return null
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
        if (url.contains(".m3u8", ignoreCase = true)) return true
        val lastSlash = url.lastIndexOf('/', pathEnd - 1).coerceAtLeast(pathStart - 1)
        val dotIdx = url.lastIndexOf('.', pathEnd - 1)
        if (dotIdx <= lastSlash || dotIdx >= pathEnd - 1) return false
        val ext = url.substring(dotIdx + 1, pathEnd).lowercase(Locale.ROOT)
        return ext in ALL_MEDIA_EXTENSIONS
    }

    fun classifyMediaResource(
        url: String,
        mimeType: String? = null,
        titleHint: String? = null,
        allowBlob: Boolean = false,
        sizeBytes: Long? = null,
        qualityLabel: String? = null,
        audioLanguage: String? = null
    ): SniffedMediaItem? {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return null
        val isHttp = cleanUrl.regionMatches(0, "https://", 0, 8, ignoreCase = true) ||
            cleanUrl.regionMatches(0, "http://", 0, 7, ignoreCase = true)
        val isBlob = allowBlob && cleanUrl.regionMatches(0, "blob:", 0, 5, ignoreCase = true)
        if (!isHttp && !isBlob) return null
        if (mimeType == null && !isBlob && !hasPotentialMediaExtension(cleanUrl)) return null

        val lowerUrl = cleanUrl.lowercase(Locale.ROOT)
        if (AD_OR_BEACON_TOKENS.any { lowerUrl.contains(it) }) return null

        val uri = runCatching { Uri.parse(cleanUrl) }.getOrNull()
        val path = uri?.path?.lowercase(Locale.ROOT).orEmpty()
        val lastSegment = uri?.lastPathSegment?.lowercase(Locale.ROOT).orEmpty()
        val ext = lastSegment.substringAfterLast('.', "").takeIf { lastSegment.contains('.') }.orEmpty()

        // Skip individual HLS/DASH media chunks (.ts / .m4s / init fragments)
        if (ext == "ts" || ext == "m4s") return null
        if (IGNORED_SEGMENT_PREFIXES.any { lastSegment.startsWith(it) } && ext !in STREAM_EXTENSIONS) return null

        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
        val detectedKind: SniffedMediaKind? = when {
            ext in STREAM_EXTENSIONS ||
                cleanMime == "application/vnd.apple.mpegurl" ||
                cleanMime == "application/x-mpegurl" ||
                cleanMime == "application/dash+xml" -> SniffedMediaKind.STREAM

            ext in VIDEO_EXTENSIONS ||
                (cleanMime?.startsWith("video/") == true && !cleanMime.contains("mp2t")) -> SniffedMediaKind.VIDEO

            ext in AUDIO_EXTENSIONS ||
                cleanMime?.startsWith("audio/") == true -> SniffedMediaKind.AUDIO

            isBlob && cleanMime != null && cleanMime.startsWith("audio/") -> SniffedMediaKind.AUDIO
            isBlob -> SniffedMediaKind.VIDEO
            path.contains(".m3u8") -> SniffedMediaKind.STREAM
            else -> null
        }

        val kind = detectedKind ?: return null
        val derivedTitle = titleHint?.trim()?.takeIf { it.isNotBlank() }
            ?: lastSegment.takeIf { it.isNotBlank() && it != "/" }
            ?: uri?.host?.takeIf { it.isNotBlank() }?.let { host -> "${kind.label} from $host" }
            ?: "${kind.label} file"

        val resolvedSize = sizeBytes?.takeIf { it > 0L } ?: extractSizeFromUri(uri)
        val resolvedQuality = qualityLabel?.trim()?.takeIf { it.isNotBlank() }
            ?: extractQualityFromUri(uri)
            ?: extractQualityFromText(titleHint, lastSegment, cleanUrl)
        val resolvedLanguage = normalizeAudioLanguage(audioLanguage)
            ?: extractAudioLanguageFromUri(uri)
            ?: extractAudioLanguageFromHints(titleHint)

        return SniffedMediaItem(
            url = cleanUrl,
            title = derivedTitle,
            kind = kind,
            mimeHint = cleanMime,
            isLiveStream = kind == SniffedMediaKind.STREAM,
            sizeBytes = resolvedSize,
            qualityLabel = resolvedQuality,
            audioLanguage = resolvedLanguage
        )
    }

    fun mergeMediaLists(
        existing: List<SniffedMediaItem>,
        incoming: List<SniffedMediaItem>,
        maxItems: Int = 40
    ): List<SniffedMediaItem> {
        if (incoming.isEmpty()) return existing
        val byUrl = LinkedHashMap<String, SniffedMediaItem>()
        existing.forEach { byUrl[it.url] = it }
        incoming.forEach { item ->
            val prev = byUrl[item.url]
            if (prev == null) {
                byUrl[item.url] = item
            } else {
                byUrl[item.url] = prev.copy(
                    title = item.title.takeIf { it.isNotBlank() && it != prev.url } ?: prev.title,
                    mimeHint = item.mimeHint ?: prev.mimeHint,
                    sizeBytes = item.sizeBytes ?: prev.sizeBytes,
                    qualityLabel = item.qualityLabel ?: prev.qualityLabel,
                    audioLanguage = item.audioLanguage ?: prev.audioLanguage,
                    isMetadataLoading = item.isMetadataLoading &&
                        (item.sizeBytes == null || item.qualityLabel == null || item.audioLanguage == null)
                )
            }
        }
        return byUrl.values.toList().takeLast(maxItems)
    }

    fun buildDomMediaExtractJs(): String = """
        (function() {
            try {
                var results = [];
                var seen = {};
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
                function pushItem(url, kind, title, mime, quality, sizeBytes, audioLang) {
                    if (!url || typeof url !== 'string') return;
                    var u = url.trim();
                    if (!u || u.indexOf('data:') === 0 || seen[u]) return;
                    seen[u] = true;
                    results.push({
                        url: u,
                        kind: kind || '',
                        title: (title || '').trim(),
                        mime: (mime || '').trim(),
                        quality: (quality || '').trim(),
                        sizeBytes: sizeBytes > 0 ? sizeBytes : 0,
                        audioLanguage: (audioLang || '').trim()
                    });
                }
                var els = document.querySelectorAll('video, audio');
                for (var i = 0; i < els.length; i++) {
                    var el = els[i];
                    var tagKind = el.tagName.toLowerCase();
                    var title = el.getAttribute('title') || el.getAttribute('aria-label') || document.title || '';
                    var vw = el.videoWidth || 0;
                    var vh = el.videoHeight || 0;
                    var domQuality = (vw > 0 && vh > 0)
                        ? (vw + 'x' + vh)
                        : (el.getAttribute('data-quality') || el.getAttribute('data-res') || '');
                    var domSize = parseInt(el.getAttribute('data-size') || el.getAttribute('data-bytes') || '0', 10) || 0;
                    var elLang = el.getAttribute('data-audio-lang') || el.getAttribute('data-lang') ||
                        (tagKind === 'audio' ? (el.getAttribute('lang') || '') : '');
                    var audioLang = extractAudioLangs(el, elLang);
                    if (el.currentSrc) pushItem(el.currentSrc, tagKind, title, '', domQuality, domSize, audioLang);
                    if (el.src) pushItem(el.src, tagKind, title, '', domQuality, domSize, audioLang);
                    var sources = el.querySelectorAll('source');
                    for (var j = 0; j < sources.length; j++) {
                        var s = sources[j];
                        var srcQuality = s.getAttribute('data-quality') || s.getAttribute('data-res') ||
                            s.getAttribute('res') || s.getAttribute('label') || domQuality;
                        var srcSize = parseInt(s.getAttribute('data-size') || s.getAttribute('data-bytes') || s.getAttribute('size') || '0', 10) || domSize;
                        var srcLang = s.getAttribute('data-audio-lang') || s.getAttribute('data-lang') ||
                            s.getAttribute('srclang') || s.getAttribute('lang') || audioLang;
                        pushItem(s.src, tagKind, title, s.type || '', srcQuality, srcSize, srcLang);
                    }
                }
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
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isBlank()) continue
                    val tagKind = obj.optString("kind").lowercase(Locale.ROOT)
                    val title = obj.optString("title").ifBlank { pageTitle.orEmpty() }
                    val mime = obj.optString("mime").ifBlank {
                        if (tagKind == "audio") "audio/*" else if (tagKind == "video") "video/*" else ""
                    }
                    val rawQuality = obj.optString("quality").trim().ifBlank { null }
                    val normalizedQuality = rawQuality?.let {
                        it.toIntOrNull()?.takeIf { h -> h >= 120 }?.let { h -> formatQualityFromDimensions(0, h) }
                            ?: extractQualityFromText(it)
                            ?: it
                    }
                    val sizeBytes = obj.optLong("sizeBytes", 0L).takeIf { it > 0L }
                    val rawAudioLang = obj.optString("audioLanguage").trim().ifBlank { null }
                    classifyMediaResource(
                        url = url,
                        mimeType = mime.ifBlank { null },
                        titleHint = title.ifBlank { null },
                        allowBlob = true,
                        sizeBytes = sizeBytes,
                        qualityLabel = normalizedQuality,
                        audioLanguage = rawAudioLang
                    )?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun parseHlsMasterManifest(manifestText: String): ParsedStreamManifestMetadata {
        if (manifestText.isBlank()) return ParsedStreamManifestMetadata()
        var bestHeight = 0
        var bestWidth = 0
        var bestBandwidth = 0L
        val allHeights = linkedSetOf<Int>()
        val audioLanguages = linkedSetOf<String>()

        val lines = manifestText.lineSequence()
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                val bandwidth = HLS_BANDWIDTH_REGEX.find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val resMatch = HLS_RESOLUTION_REGEX.find(line)
                val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                if (h >= 120) {
                    allHeights.add(h)
                }
                if (h > bestHeight || (h == bestHeight && bandwidth > bestBandwidth)) {
                    bestHeight = h
                    bestWidth = w
                    bestBandwidth = bandwidth
                } else if (bestHeight == 0 && bandwidth > bestBandwidth) {
                    bestBandwidth = bandwidth
                }
            } else if (line.startsWith("#EXT-X-MEDIA:", ignoreCase = true) && line.contains("TYPE=AUDIO", ignoreCase = true)) {
                val attrs = MPD_ATTR_REGEX.findAll(line).associate { it.groupValues[1].uppercase(Locale.ROOT) to it.groupValues[2] }
                val lang = normalizeAudioLanguage(attrs["LANGUAGE"])
                    ?: normalizeAudioLanguage(attrs["NAME"])
                    ?: attrs["NAME"]?.trim()?.takeIf { it.isNotBlank() }
                if (!lang.isNullOrBlank()) {
                    audioLanguages.add(lang)
                }
            }
        }

        val qualityLabel = when {
            allHeights.size > 1 -> {
                val sorted = allHeights.sortedDescending().take(3).joinToString(" / ") { h ->
                    when {
                        h >= 2160 -> "4K"
                        h >= 1440 -> "1440p"
                        else -> "${h}p"
                    }
                }
                val bitrate = formatBitrateLabel(bestBandwidth.takeIf { it > 0L })
                if (bitrate != null) "$sorted ($bitrate)" else sorted
            }
            bestHeight > 0 || bestBandwidth > 0L -> formatQualityFromDimensions(
                width = bestWidth,
                height = bestHeight,
                bandwidthBps = bestBandwidth.takeIf { it > 0L }
            )
            else -> null
        }

        return ParsedStreamManifestMetadata(
            qualityLabel = qualityLabel,
            audioLanguage = audioLanguages.takeIf { it.isNotEmpty() }?.joinToString(", ")
        )
    }

    fun parseDashManifest(mpdText: String): ParsedStreamManifestMetadata {
        if (mpdText.isBlank()) return ParsedStreamManifestMetadata()
        var bestHeight = 0
        var bestWidth = 0
        var bestBandwidth = 0L
        val allHeights = linkedSetOf<Int>()
        val audioLanguages = linkedSetOf<String>()

        val repRegex = Regex("""<Representation\b([^>]+)>""", RegexOption.IGNORE_CASE)
        for (match in repRegex.findAll(mpdText)) {
            val attrs = MPD_ATTR_REGEX.findAll(match.groupValues[1])
                .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
            val w = attrs["width"]?.toIntOrNull() ?: 0
            val h = attrs["height"]?.toIntOrNull() ?: 0
            val bw = attrs["bandwidth"]?.toLongOrNull() ?: 0L
            if (h >= 120) {
                allHeights.add(h)
                if (h > bestHeight || (h == bestHeight && bw > bestBandwidth)) {
                    bestHeight = h
                    bestWidth = w
                    bestBandwidth = bw
                }
            } else if (bestHeight == 0 && bw > bestBandwidth) {
                bestBandwidth = bw
            }
        }

        val adaptationRegex = Regex("""<AdaptationSet\b([^>]+)>""", RegexOption.IGNORE_CASE)
        for (match in adaptationRegex.findAll(mpdText)) {
            val attrs = MPD_ATTR_REGEX.findAll(match.groupValues[1])
                .associate { it.groupValues[1].lowercase(Locale.ROOT) to it.groupValues[2] }
            val contentType = attrs["contenttype"]?.lowercase(Locale.ROOT).orEmpty()
            val mimeType = attrs["mimetype"]?.lowercase(Locale.ROOT).orEmpty()
            if (contentType == "audio" || mimeType.startsWith("audio/")) {
                val lang = normalizeAudioLanguage(attrs["lang"])
                    ?: normalizeAudioLanguage(attrs["label"])
                if (!lang.isNullOrBlank()) {
                    audioLanguages.add(lang)
                }
            }
        }

        val qualityLabel = when {
            allHeights.size > 1 -> {
                val sorted = allHeights.sortedDescending().take(3).joinToString(" / ") { h ->
                    if (h >= 2160) "4K" else "${h}p"
                }
                val bitrate = formatBitrateLabel(bestBandwidth.takeIf { it > 0L })
                if (bitrate != null) "$sorted ($bitrate)" else sorted
            }
            bestHeight > 0 || bestBandwidth > 0L -> formatQualityFromDimensions(
                width = bestWidth,
                height = bestHeight,
                bandwidthBps = bestBandwidth.takeIf { it > 0L }
            )
            else -> null
        }

        return ParsedStreamManifestMetadata(
            qualityLabel = qualityLabel,
            audioLanguage = audioLanguages.takeIf { it.isNotEmpty() }?.joinToString(", ")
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
                sizeBytes = item.sizeBytes ?: cached.sizeBytes,
                qualityLabel = item.qualityLabel ?: cached.qualityLabel,
                audioLanguage = item.audioLanguage ?: cached.audioLanguage,
                mimeHint = item.mimeHint ?: cached.mimeHint,
                isMetadataLoading = false
            )
            if (mergedCached.sizeBytes != null || mergedCached.kind == SniffedMediaKind.STREAM) {
                return mergedCached
            }
        }

        fun Request.Builder.applyCommonHeaders(): Request.Builder {
            if (!userAgent.isNullOrBlank()) header("User-Agent", userAgent)
            if (!pageUrl.isNullOrBlank() && pageUrl.startsWith("http", ignoreCase = true)) {
                header("Referer", pageUrl)
            }
            if (!cookieHeader.isNullOrBlank()) header("Cookie", cookieHeader)
            return this
        }

        var foundSize = item.sizeBytes
        var foundQuality = item.qualityLabel
        var foundLanguage = item.audioLanguage
        var foundMime = item.mimeHint

        if (item.kind == SniffedMediaKind.STREAM) {
            runCatching {
                val req = Request.Builder().url(cleanUrl).get().applyCommonHeaders().build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val contentLen = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                        val bodyText = resp.body?.source()?.let { src ->
                            src.request(262_144L)
                            src.buffer.clone().readUtf8()
                        }.orEmpty()
                        val parsed = if (cleanUrl.contains(".mpd", ignoreCase = true) ||
                            bodyText.contains("<MPD", ignoreCase = true)
                        ) {
                            parseDashManifest(bodyText)
                        } else {
                            parseHlsMasterManifest(bodyText)
                        }
                        if (foundQuality == null) foundQuality = parsed.qualityLabel
                        if (foundLanguage == null) foundLanguage = parsed.audioLanguage
                        if (foundSize == null) foundSize = parsed.sizeBytes ?: contentLen
                    }
                }
            }
        } else {
            if (foundSize == null) {
                runCatching {
                    val headReq = Request.Builder().url(cleanUrl).head().applyCommonHeaders().build()
                    probeClient.newCall(headReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            foundSize = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                            if (foundMime == null) {
                                foundMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
                            }
                            if (foundLanguage == null) {
                                foundLanguage = normalizeAudioLanguage(resp.header("Content-Language"))
                            }
                        }
                    }
                }
            }
            if (foundSize == null) {
                runCatching {
                    val rangeReq = Request.Builder()
                        .url(cleanUrl)
                        .get()
                        .header("Range", "bytes=0-0")
                        .applyCommonHeaders()
                        .build()
                    probeClient.newCall(rangeReq).execute().use { resp ->
                        if (resp.code == 206 || resp.isSuccessful) {
                            val contentRange = resp.header("Content-Range")
                            val rangeTotal = contentRange?.let { cr ->
                                CONTENT_RANGE_TOTAL_REGEX.find(cr)?.groupValues?.getOrNull(1)?.toLongOrNull()
                            }?.takeIf { it > 0L }
                            val fallbackLen = if (resp.code == 200) {
                                resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                            } else {
                                null
                            }
                            foundSize = rangeTotal ?: fallbackLen
                            if (foundMime == null) {
                                foundMime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT)
                            }
                            if (foundLanguage == null) {
                                foundLanguage = normalizeAudioLanguage(resp.header("Content-Language"))
                            }
                        }
                    }
                }
            }
        }

        val updated = item.copy(
            mimeHint = foundMime,
            sizeBytes = foundSize,
            qualityLabel = foundQuality,
            audioLanguage = foundLanguage,
            isMetadataLoading = false
        )
        metadataCache[cleanUrl] = updated
        return updated
    }
}
