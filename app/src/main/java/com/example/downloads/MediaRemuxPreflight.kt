package com.example.downloads

import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import java.util.Locale

enum class TrackMuxSupport(val label: String) {
    SUPPORTED("Supported"),
    CONDITIONAL("Device-dependent"),
    UNSUPPORTED("Unsupported")
}

data class RemuxFormatMatrixEntry(
    val category: String,
    val format: String,
    val mp4Support: TrackMuxSupport,
    val notes: String
)

data class RemuxPreflightReport(
    val canMuxToMp4: Boolean,
    val outputExtension: String,
    val outputSummary: String,
    val videoCodecSupport: TrackMuxSupport,
    val audioCodecSupport: TrackMuxSupport,
    val selectedLanguage: String = "",
    val warnings: List<String> = emptyList(),
    val blockingReason: String? = null,
    val formatMatrix: List<RemuxFormatMatrixEntry> = MediaRemuxPreflight.SUPPORTED_FORMAT_MATRIX,
    val canMux: Boolean = canMuxToMp4
)

object MediaRemuxPreflight {
    val SUPPORTED_FORMAT_MATRIX: List<RemuxFormatMatrixEntry> = listOf(
        RemuxFormatMatrixEntry("Container", "HLS MPEG-TS (.ts)", TrackMuxSupport.SUPPORTED, "Remuxed to MP4 / M4A"),
        RemuxFormatMatrixEntry("Container", "HLS fMP4 (.m4s / .mp4)", TrackMuxSupport.SUPPORTED, "Preserves init segments"),
        RemuxFormatMatrixEntry("Container", "DASH fMP4 (.mpd)", TrackMuxSupport.SUPPORTED, "Separate A/V tracks muxed"),
        RemuxFormatMatrixEntry("Container", "WebM (VP8/VP9 + Opus/Vorbis)", TrackMuxSupport.SUPPORTED, "Saved natively as .webm (API 21+)"),
        RemuxFormatMatrixEntry("Video", "H.264 / AVC (avc1)", TrackMuxSupport.SUPPORTED, "Best compatibility across Android"),
        RemuxFormatMatrixEntry("Video", "HEVC / H.265 (hvc1 / hev1)", TrackMuxSupport.CONDITIONAL, "Requires device MediaMuxer support"),
        RemuxFormatMatrixEntry("Video", "AV1 (av01)", TrackMuxSupport.CONDITIONAL, "Android 10+ / vendor stack dependent"),
        RemuxFormatMatrixEntry("Video", "VP8 / VP9 (vp09)", TrackMuxSupport.SUPPORTED, "Saved natively in .webm container"),
        RemuxFormatMatrixEntry("Audio", "AAC-LC / HE-AAC (mp4a.40)", TrackMuxSupport.SUPPORTED, "Best compatibility across Android"),
        RemuxFormatMatrixEntry("Audio", "AC-3 / E-AC-3", TrackMuxSupport.CONDITIONAL, "Android 10+ / Dolby-capable devices"),
        RemuxFormatMatrixEntry("Audio", "MP3 (mp4a.69 / 6b)", TrackMuxSupport.CONDITIONAL, "Support varies by device vendor"),
        RemuxFormatMatrixEntry("Audio", "Opus / Vorbis", TrackMuxSupport.SUPPORTED, "Saved natively in .webm container"),
        RemuxFormatMatrixEntry("Audio", "FLAC", TrackMuxSupport.UNSUPPORTED, "Cannot mux reliably into MP4 or WebM"),
        RemuxFormatMatrixEntry("Protection", "DRM (Widevine / FairPlay / PlayReady)", TrackMuxSupport.UNSUPPORTED, "Encrypted streams cannot be downloaded")
    )

    fun isWebmCodec(rawCodec: String): Boolean {
        val c = rawCodec.trim().lowercase(Locale.US)
        if (c.isBlank()) return false
        return c.contains("vp9") || c.contains("vp09") || c.contains("vp8") || c.contains("vp08") ||
            c.contains("opus") || c.contains("vorbis") || c.contains("webm")
    }

    fun isFlacOrUnsupportedCodec(rawCodec: String): Boolean {
        val c = rawCodec.trim().lowercase(Locale.US)
        if (c.isBlank()) return false
        return c.contains("flac") || c.contains("theora")
    }

    fun shouldUseWebmContainer(
        url: String = "",
        videoCodec: String = "",
        audioCodec: String = "",
        isAudioOnly: Boolean = false
    ): Boolean {
        val lowerUrl = url.lowercase(Locale.US)
        if (lowerUrl.endsWith(".webm")) return true
        if (!isAudioOnly && isWebmCodec(videoCodec)) return true
        if (isWebmCodec(audioCodec)) return true
        return false
    }

    fun evaluateVideoCodec(rawCodec: String): TrackMuxSupport {
        val c = rawCodec.trim().lowercase(Locale.US)
        if (c.isBlank()) return TrackMuxSupport.SUPPORTED
        return when {
            c.contains("vp9") || c.contains("vp09") || c.contains("vp8") || c.contains("vp08") ||
                c.contains("theora") || c.contains("webm") -> TrackMuxSupport.UNSUPPORTED
            c.contains("avc") || c.contains("h264") || c.contains("h.264") -> TrackMuxSupport.SUPPORTED
            c.contains("hev") || c.contains("hvc") || c.contains("h265") || c.contains("h.265") ||
                c.contains("hevc") || c.contains("av01") || c.contains("av1") || c.contains("mp4v") ->
                TrackMuxSupport.CONDITIONAL
            else -> TrackMuxSupport.CONDITIONAL
        }
    }

    fun evaluateAudioCodec(rawCodec: String): TrackMuxSupport {
        val c = rawCodec.trim().lowercase(Locale.US)
        if (c.isBlank()) return TrackMuxSupport.SUPPORTED
        return when {
            c.contains("opus") || c.contains("vorbis") || c.contains("flac") -> TrackMuxSupport.UNSUPPORTED
            c.contains("aac") || c.contains("mp4a.40") -> TrackMuxSupport.SUPPORTED
            c.contains("ac-3") || c.contains("ec-3") || c.contains("ac3") || c.contains("eac3") ||
                c.contains("dolby") || c.contains("mp3") || c.contains("mp4a.69") || c.contains("mp4a.6b") ->
                TrackMuxSupport.CONDITIONAL
            else -> TrackMuxSupport.CONDITIONAL
        }
    }

    /**
     * Validates MIME types discovered directly from Android's [android.media.MediaExtractor]
     * before calling [android.media.MediaMuxer.start] so incompatible tracks never produce a broken MP4.
     */
    fun validateExtractorTracksForMp4(mimeTypes: List<String>, audioOnly: Boolean): Result<Unit> {
        val relevant = mimeTypes.map { it.lowercase(Locale.US) }.filter {
            if (audioOnly) it.startsWith("audio/") else it.startsWith("video/") || it.startsWith("audio/")
        }
        if (relevant.isEmpty()) {
            return Result.failure(HlsConversionException("No supported ${if (audioOnly) "audio" else "video or audio"} tracks found"))
        }
        val unsupported = relevant.firstOrNull { mime ->
            mime.contains("vp8") || mime.contains("vp9") || mime.contains("vpx") ||
                mime.contains("theora") || mime.contains("opus") || mime.contains("vorbis") ||
                mime.contains("flac")
        }
        if (unsupported != null) {
            return Result.failure(
                HlsConversionException("Unsupported codec for MP4 muxing: $unsupported")
            )
        }
        return Result.success(Unit)
    }

    fun validateExtractorTracksForWebm(mimeTypes: List<String>, audioOnly: Boolean): Result<Unit> {
        val relevant = mimeTypes.map { it.lowercase(Locale.US) }.filter {
            if (audioOnly) it.startsWith("audio/") else it.startsWith("video/") || it.startsWith("audio/")
        }
        if (relevant.isEmpty()) {
            return Result.failure(HlsConversionException("No supported ${if (audioOnly) "audio" else "video or audio"} tracks found"))
        }
        val unsupported = relevant.firstOrNull { mime ->
            val okVideo = mime.startsWith("video/") && (
                mime.contains("vp8") || mime.contains("vp9") || mime.contains("x-vnd.on2.vp")
                )
            val okAudio = mime.startsWith("audio/") && (
                mime.contains("opus") || mime.contains("vorbis")
                )
            !(okVideo || okAudio)
        }
        if (unsupported != null) {
            return Result.failure(
                HlsConversionException("Unsupported codec for WebM muxing: $unsupported")
            )
        }
        return Result.success(Unit)
    }

    fun validateExtractorTracksForContainer(
        mimeTypes: List<String>,
        audioOnly: Boolean,
        targetExtension: String
    ): Result<Unit> {
        return if (targetExtension.equals("webm", ignoreCase = true)) {
            validateExtractorTracksForWebm(mimeTypes, audioOnly)
        } else {
            validateExtractorTracksForMp4(mimeTypes, audioOnly)
        }
    }

    fun inspect(
        url: String,
        quality: StreamQualityOption?,
        audioOption: StreamAudioOption?,
        isAudioOnly: Boolean = quality?.isAudioOnly == true,
        isLive: Boolean = quality?.isLive == true,
        drmDetected: Boolean = false
    ): RemuxPreflightReport {
        val warnings = mutableListOf<String>()
        val lowerUrl = url.lowercase(Locale.US)

        if (drmDetected || lowerUrl.contains("widevine") || lowerUrl.contains("playready") || lowerUrl.contains("fairplay")) {
            return RemuxPreflightReport(
                canMuxToMp4 = false,
                canMux = false,
                outputExtension = "",
                outputSummary = "Blocked • DRM-protected stream",
                videoCodecSupport = TrackMuxSupport.UNSUPPORTED,
                audioCodecSupport = TrackMuxSupport.UNSUPPORTED,
                blockingReason = "DRM-protected streams cannot be converted or saved offline."
            )
        }

        val videoCodecRaw = if (isAudioOnly) "" else quality?.codecLabel.orEmpty()
        val audioCodecRaw = audioOption?.codecLabel?.takeIf { it.isNotBlank() }
            ?: (if (isAudioOnly) quality?.codecLabel?.takeIf { it.isNotBlank() } else null)
            ?: quality?.audioLabel.orEmpty()

        val rawVideoSupport = if (isAudioOnly) TrackMuxSupport.SUPPORTED else evaluateVideoCodec(videoCodecRaw)
        val rawAudioSupport = evaluateAudioCodec(audioCodecRaw)
        val lang = audioOption?.languageCode?.ifBlank { audioOption.label }.orEmpty()

        val videoIsWebm = !isAudioOnly && (isWebmCodec(videoCodecRaw) || lowerUrl.endsWith(".webm"))
        val audioIsWebm = isWebmCodec(audioCodecRaw)
        val wantsWebm = videoIsWebm || audioIsWebm

        val videoIsFlacOrTheora = !isAudioOnly && isFlacOrUnsupportedCodec(videoCodecRaw)
        val audioIsFlacOrTheora = isFlacOrUnsupportedCodec(audioCodecRaw)
        val isMixedMp4AndWebm = !isAudioOnly && (
            (videoIsWebm && audioCodecRaw.isNotBlank() && !audioIsWebm && rawAudioSupport != TrackMuxSupport.UNSUPPORTED) ||
                (!videoIsWebm && videoCodecRaw.isNotBlank() && audioIsWebm)
            )

        val blocking = when {
            lowerUrl.endsWith(".mkv") ->
                "MKV containers cannot be remuxed into MP4 or WebM on Android MediaMuxer."
            videoIsFlacOrTheora ->
                "Video codec (${videoCodecRaw.ifBlank { "Unsupported" }}) cannot be muxed on Android MediaMuxer."
            audioIsFlacOrTheora ->
                "Audio codec (${audioCodecRaw.ifBlank { "FLAC" }}) cannot be muxed reliably on Android MediaMuxer."
            isMixedMp4AndWebm ->
                "Mixed MP4/WebM codecs ($videoCodecRaw + $audioCodecRaw) cannot share one container."
            else -> null
        }

        val outputExt = when {
            blocking != null -> ""
            wantsWebm -> "webm"
            isAudioOnly -> "m4a"
            else -> "mp4"
        }
        val canMuxAny = blocking == null
        val canMuxMp4 = canMuxAny && !wantsWebm

        val effectiveVideoSupport = when {
            videoIsWebm && canMuxAny -> TrackMuxSupport.SUPPORTED
            else -> rawVideoSupport
        }
        val effectiveAudioSupport = when {
            audioIsWebm && canMuxAny -> TrackMuxSupport.SUPPORTED
            else -> rawAudioSupport
        }

        if (wantsWebm && canMuxAny) {
            warnings += "VP8/VP9/Opus tracks will be saved natively as .webm."
        }
        if (effectiveVideoSupport == TrackMuxSupport.CONDITIONAL && videoCodecRaw.isNotBlank()) {
            warnings += "$videoCodecRaw support varies by Android device media stack."
        }
        if (effectiveAudioSupport == TrackMuxSupport.CONDITIONAL && audioCodecRaw.isNotBlank()) {
            warnings += "$audioCodecRaw audio support varies by Android device."
        }
        if (audioOption != null && (audioOption.renditionUrl != null || audioOption.trackId != null) && !isAudioOnly && canMuxAny) {
            warnings += "Separate video and audio tracks will be muxed into one ${outputExt.uppercase(Locale.US)}."
        }
        if (isLive) {
            warnings += "Live stream will record until you tap Stop & Save."
        }

        val summary = buildString {
            append(
                when {
                    wantsWebm && isAudioOnly -> "WebM Audio"
                    wantsWebm -> "WebM Video"
                    isAudioOnly -> "M4A Audio"
                    else -> "MP4 Video"
                }
            )
            if (!isAudioOnly && quality != null) {
                val res = quality.label.ifBlank { if (quality.height > 0) "${quality.height}p" else "" }
                if (res.isNotBlank()) append(" • ").append(res)
                if (videoCodecRaw.isNotBlank()) append(" ").append(videoCodecRaw)
            }
            val audioParts = listOfNotNull(
                lang.takeIf { it.isNotBlank() },
                audioCodecRaw.takeIf { it.isNotBlank() && (!isAudioOnly || it != videoCodecRaw) },
                audioOption?.channelsLabel?.takeIf { it.isNotBlank() }
            )
            if (audioParts.isNotEmpty()) {
                append(" • Audio: ").append(audioParts.joinToString(" "))
            } else if (!isAudioOnly && quality?.audioOptions?.isNotEmpty() == true) {
                append(" • Audio included")
            }
            val est = quality?.estimatedBytes ?: -1L
            if (!isLive && est > 0L) {
                append(" • ~").append(formatBytesCompact(est))
            }
        }

        return RemuxPreflightReport(
            canMuxToMp4 = canMuxMp4,
            canMux = canMuxAny,
            outputExtension = outputExt,
            outputSummary = summary,
            videoCodecSupport = effectiveVideoSupport,
            audioCodecSupport = effectiveAudioSupport,
            selectedLanguage = lang,
            warnings = warnings,
            blockingReason = blocking
        )
    }

    private fun formatBytesCompact(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }
}
