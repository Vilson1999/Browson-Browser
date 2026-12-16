package com.example.webview

import android.net.Uri
import org.json.JSONArray
import java.util.Locale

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
    val isLiveStream: Boolean = false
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
        allowBlob: Boolean = false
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

        return SniffedMediaItem(
            url = cleanUrl,
            title = derivedTitle,
            kind = kind,
            mimeHint = cleanMime,
            isLiveStream = kind == SniffedMediaKind.STREAM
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
            if (prev == null || (prev.mimeHint == null && item.mimeHint != null)) {
                byUrl[item.url] = item
            }
        }
        return byUrl.values.toList().takeLast(maxItems)
    }

    fun buildDomMediaExtractJs(): String = """
        (function() {
            try {
                var results = [];
                var seen = {};
                function pushItem(url, kind, title, mime) {
                    if (!url || typeof url !== 'string') return;
                    var u = url.trim();
                    if (!u || u.indexOf('data:') === 0 || seen[u]) return;
                    seen[u] = true;
                    results.push({
                        url: u,
                        kind: kind || '',
                        title: (title || '').trim(),
                        mime: (mime || '').trim()
                    });
                }
                var els = document.querySelectorAll('video, audio');
                for (var i = 0; i < els.length; i++) {
                    var el = els[i];
                    var tagKind = el.tagName.toLowerCase();
                    var title = el.getAttribute('title') || el.getAttribute('aria-label') || document.title || '';
                    if (el.currentSrc) pushItem(el.currentSrc, tagKind, title, '');
                    if (el.src) pushItem(el.src, tagKind, title, '');
                    var sources = el.querySelectorAll('source');
                    for (var j = 0; j < sources.length; j++) {
                        var s = sources[j];
                        pushItem(s.src, tagKind, title, s.type || '');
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
                    classifyMediaResource(
                        url = url,
                        mimeType = mime.ifBlank { null },
                        titleHint = title.ifBlank { null },
                        allowBlob = true
                    )?.let { add(it) }
                }
            }
        }.getOrDefault(emptyList())
    }
}
