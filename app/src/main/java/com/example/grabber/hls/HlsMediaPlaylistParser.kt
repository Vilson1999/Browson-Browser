package com.example.grabber.hls

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale

data class AesKeyInfo(
    val keyUrl: String,
    val iv: ByteArray?
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AesKeyInfo) return false
        return keyUrl == other.keyUrl &&
            ((iv == null && other.iv == null) || (iv != null && other.iv != null && iv.contentEquals(other.iv)))
    }

    override fun hashCode(): Int {
        var result = keyUrl.hashCode()
        result = 31 * result + (iv?.contentHashCode() ?: 0)
        return result
    }
}

data class InitMap(
    val url: String,
    val byteRangeLength: Long? = null,
    val byteRangeOffset: Long? = null
)

data class HlsSegment(
    val url: String,
    val durationSec: Double,
    val sequence: Long,          // media sequence number -> default IV
    val key: AesKeyInfo?,
    val map: InitMap?,
    val discontinuity: Boolean,
    val byteRangeLength: Long? = null,
    val byteRangeOffset: Long? = null,
    val unsupportedDrmMethod: String? = null
)

data class SubtitleTrack(
    val url: String,
    val language: String? = null,
    val name: String? = null,
    val groupId: String? = null,
    val isDefault: Boolean = false,
    val isAutoSelect: Boolean = false
)

data class HlsMediaPlaylist(
    val segments: List<HlsSegment>,
    val endList: Boolean,
    val totalDurationSec: Double,
    val mediaSequence: Long = 0L,
    val isMasterPlaylist: Boolean = false,
    val targetDurationSec: Double = 4.0,
    val subtitleTracks: List<SubtitleTrack> = emptyList()
)

object HlsMediaPlaylistParser {
    private val ATTR_REGEX = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|([^,\r\n]*))""")
    private val EXTINF_REGEX = Regex("""^#EXTINF:\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)
    private val BYTERANGE_REGEX = Regex("""^(\d+)(?:@(\d+))?$""")
    private val TARGETDURATION_REGEX = Regex("""^#EXT-X-TARGETDURATION:\s*([0-9]+(?:\.[0-9]+)?)""", RegexOption.IGNORE_CASE)

    fun parseSubtitles(playlistUrl: String, text: String): List<SubtitleTrack> {
        val baseHttp = playlistUrl.trim().toHttpUrlOrNull()
        val baseFallback = playlistUrl.substringBefore("?").substringBefore("#").substringBeforeLast("/") + "/"
        val resolve: (String) -> String = { rawUri ->
            resolveUrl(playlistUrl, baseHttp, baseFallback, rawUri)
        }
        val tracks = mutableListOf<SubtitleTrack>()
        for (rawLine in text.trimStart('\uFEFF').lines()) {
            val line = rawLine.trim()
            if (!line.startsWith("#EXT-X-MEDIA:", ignoreCase = true)) continue
            val attrs = parseAttrs(line.substringAfter(':'))
            if (!attrs["TYPE"].equals("SUBTITLES", ignoreCase = true)) continue
            val rawUri = attrs["URI"]?.removeSurrounding("\"").orEmpty()
            if (rawUri.isBlank()) continue
            tracks += SubtitleTrack(
                url = resolve(rawUri),
                language = attrs["LANGUAGE"]?.takeIf { it.isNotBlank() },
                name = attrs["NAME"]?.takeIf { it.isNotBlank() },
                groupId = attrs["GROUP-ID"]?.takeIf { it.isNotBlank() },
                isDefault = attrs["DEFAULT"].equals("YES", ignoreCase = true),
                isAutoSelect = attrs["AUTOSELECT"].equals("YES", ignoreCase = true)
            )
        }
        return tracks
    }

    fun mergeWebVttSegments(segmentTexts: List<String>): String {
        val out = StringBuilder("WEBVTT\n\n")
        val seenCues = LinkedHashSet<String>()
        for (raw in segmentTexts) {
            val cleaned = raw.trimStart('\uFEFF')
                .replace("\r\n", "\n")
                .replace('\r', '\n')
            val blocks = cleaned.split(Regex("\n{2,}"))
            for (rawBlock in blocks) {
                val block = rawBlock.trim()
                if (block.isEmpty()) continue
                if (block.startsWith("WEBVTT", ignoreCase = true)) continue
                if (block.startsWith("NOTE", ignoreCase = true)) continue
                if (block.startsWith("STYLE", ignoreCase = true)) continue
                if (block.startsWith("REGION", ignoreCase = true)) continue
                if (block.contains("-->") && seenCues.add(block)) {
                    out.append(block).append("\n\n")
                }
            }
        }
        return out.toString().trimEnd() + "\n"
    }

    private fun resolveUrl(
        playlistUrl: String,
        baseHttp: okhttp3.HttpUrl?,
        baseFallback: String,
        rawUri: String
    ): String {
        val u = rawUri.trim().replace("&amp;", "&")
        return when {
            u.isEmpty() -> u
            baseHttp != null -> baseHttp.resolve(u)?.toString() ?: u
            u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true) -> u
            u.startsWith("//") -> {
                val scheme = playlistUrl.substringBefore("://", "https")
                "$scheme:$u"
            }
            u.startsWith("/") -> {
                val scheme = playlistUrl.substringBefore("://", "https")
                val host = playlistUrl.substringAfter("://").substringBefore("/")
                "$scheme://$host$u"
            }
            else -> baseFallback + u
        }
    }

    fun parse(playlistUrl: String, text: String): HlsMediaPlaylist {
        val baseHttp = playlistUrl.trim().toHttpUrlOrNull()
        val baseFallback = playlistUrl.substringBefore("?").substringBefore("#").substringBeforeLast("/") + "/"
        val resolve: (String) -> String = { rawUri ->
            resolveUrl(playlistUrl, baseHttp, baseFallback, rawUri)
        }

        val cleanedText = text.trimStart('\uFEFF')
        val lines = cleanedText.lines()
        val isMaster = lines.any { it.trim().startsWith("#EXT-X-STREAM-INF:", ignoreCase = true) }
        if (isMaster) {
            return HlsMediaPlaylist(
                segments = emptyList(),
                endList = false,
                totalDurationSec = 0.0,
                mediaSequence = 0L,
                isMasterPlaylist = true,
                subtitleTracks = parseSubtitles(playlistUrl, cleanedText)
            )
        }

        val segments = mutableListOf<HlsSegment>()
        var currentKey: AesKeyInfo? = null
        var currentDrmMethod: String? = null
        var currentMap: InitMap? = null
        var pendingDuration = 0.0
        var pendingDisc = false
        var pendingByteRangeLen: Long? = null
        var pendingByteRangeOff: Long? = null
        var lastByteRangeEnd = 0L
        var startSeq = 0L
        var seq = 0L
        var endList = false
        var targetDurationSec = 4.0
        var total = 0.0
        var seenSeg = false

        fun flush(uri: String) {
            val resolvedUri = resolve(uri)
            if (resolvedUri.isNotBlank()) {
                segments.add(
                    HlsSegment(
                        url = resolvedUri,
                        durationSec = pendingDuration,
                        sequence = seq++,
                        key = currentKey,
                        map = currentMap,
                        discontinuity = pendingDisc,
                        byteRangeLength = pendingByteRangeLen,
                        byteRangeOffset = pendingByteRangeOff,
                        unsupportedDrmMethod = currentDrmMethod
                    )
                )
                total += pendingDuration
                seenSeg = true
            }
            pendingDuration = 0.0
            pendingDisc = false
            pendingByteRangeLen = null
            pendingByteRangeOff = null
        }

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            when {
                line.startsWith("#EXT-X-TARGETDURATION:", ignoreCase = true) -> {
                    targetDurationSec = TARGETDURATION_REGEX.find(line)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?.toDoubleOrNull()
                        ?.takeIf { it > 0.0 }
                        ?: 4.0
                }
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                    val parsedSeq = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    if (!seenSeg) {
                        startSeq = parsedSeq
                        seq = parsedSeq
                    }
                }
                line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                    val attrs = parseAttrs(line.substringAfter(':'))
                    val method = attrs["METHOD"]?.uppercase(Locale.US) ?: "NONE"
                    when (method) {
                        "AES-128" -> {
                            val rawKeyUri = attrs["URI"]?.removeSurrounding("\"").orEmpty()
                            currentKey = if (rawKeyUri.isNotBlank()) {
                                AesKeyInfo(
                                    keyUrl = resolve(rawKeyUri),
                                    iv = attrs["IV"]
                                        ?.removePrefix("0x")
                                        ?.removePrefix("0X")
                                        ?.takeIf { it.isNotBlank() }
                                        ?.let { hexToBytes(it) }
                                )
                            } else {
                                null
                            }
                            currentDrmMethod = null
                        }
                        "NONE" -> {
                            currentKey = null
                            currentDrmMethod = null
                        }
                        else -> {
                            currentKey = null
                            currentDrmMethod = method
                        }
                    }
                }
                line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                    val attrs = parseAttrs(line.substringAfter(':'))
                    val rawMapUri = attrs["URI"]?.removeSurrounding("\"").orEmpty()
                    if (rawMapUri.isNotBlank()) {
                        val brMatch = attrs["BYTERANGE"]?.let { BYTERANGE_REGEX.find(it.trim()) }
                        val brLen = brMatch?.groupValues?.getOrNull(1)?.toLongOrNull()
                        val brOff = brMatch?.groupValues?.getOrNull(2)?.takeIf { it.isNotBlank() }?.toLongOrNull()
                        currentMap = InitMap(
                            url = resolve(rawMapUri),
                            byteRangeLength = brLen,
                            byteRangeOffset = brOff
                        )
                    }
                }
                line.startsWith("#EXT-X-DISCONTINUITY", ignoreCase = true) -> {
                    pendingDisc = true
                }
                line.startsWith("#EXT-X-BYTERANGE:", ignoreCase = true) -> {
                    val match = BYTERANGE_REGEX.find(line.substringAfter(':').trim())
                    if (match != null) {
                        val len = match.groupValues[1].toLongOrNull()
                        val explicitOff = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toLongOrNull()
                        val resolvedOff = explicitOff ?: lastByteRangeEnd
                        if (len != null && len > 0L) {
                            pendingByteRangeLen = len
                            pendingByteRangeOff = resolvedOff
                            lastByteRangeEnd = resolvedOff + len
                        }
                    }
                }
                line.startsWith("#EXTINF:", ignoreCase = true) -> {
                    pendingDuration = EXTINF_REGEX.find(line)
                        ?.groupValues
                        ?.getOrNull(1)
                        ?.toDoubleOrNull()
                        ?: 0.0
                }
                line.equals("#EXT-X-ENDLIST", ignoreCase = true) -> {
                    endList = true
                }
                !line.startsWith("#") -> {
                    flush(line)
                }
            }
        }

        return HlsMediaPlaylist(
            segments = segments,
            endList = endList,
            totalDurationSec = total,
            mediaSequence = startSeq,
            isMasterPlaylist = false,
            targetDurationSec = targetDurationSec
        )
    }

    internal fun parseAttrs(attrLine: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        ATTR_REGEX.findAll(attrLine).forEach { match ->
            val key = match.groupValues[1].trim().uppercase(Locale.US)
            val value = (if (match.groups[2] != null) match.groupValues[2] else match.groupValues[3]).trim()
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    internal fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim().removePrefix("0x").removePrefix("0X")
        if (clean.isEmpty()) return ByteArray(16)
        val normalized = if (clean.length % 2 != 0) "0$clean" else clean
        val raw = ByteArray(normalized.length / 2) { i ->
            val hi = normalized[i * 2].digitToIntOrNull(16) ?: 0
            val lo = normalized[i * 2 + 1].digitToIntOrNull(16) ?: 0
            ((hi shl 4) or lo).toByte()
        }
        if (raw.size == 16) return raw
        val padded = ByteArray(16)
        val copyLen = minOf(raw.size, 16)
        System.arraycopy(raw, raw.size - copyLen, padded, 16 - copyLen, copyLen)
        return padded
    }
}
