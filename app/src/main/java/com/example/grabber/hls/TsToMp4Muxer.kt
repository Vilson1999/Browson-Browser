package com.example.grabber.hls

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import com.example.downloads.MediaRemuxPreflight
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale

/**
 * Appends MPEG-TS (or fMP4 with prepended init segment) segments into one MP4.
 * Works on API 21+ (MediaExtractor demuxes video/mp2t and ISO BMFF).
 * Keeps timestamps strictly monotonic across segment boundaries and discontinuities.
 */
class TsToMp4Muxer(
    private val output: File,
    private val audioOnly: Boolean = false,
    private val preferredAudioLanguage: String? = null
) {
    private val muxer = MediaMuxer(output.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    private val muxTrackByFamily = mutableMapOf<String, Int>()
    private val accumUs = mutableMapOf<String, Long>()
    private val lastWrittenPtsUs = mutableMapOf<String, Long>()
    private val observedFrameDeltaUs = mutableMapOf<String, Long>()
    private var started = false
    private var orientationApplied = false
    private var buffer = ByteBuffer.allocateDirect(2 * 1024 * 1024)

    var finishedProperly: Boolean = false
        private set

    var appendedSegmentCount: Int = 0
        private set

    var wroteAnySample: Boolean = false
        private set

    fun appendSegment(segmentFile: File, segment: HlsSegment): Boolean {
        val ex = MediaExtractor()
        var wroteInSegment = false
        try {
            ex.setDataSource(segmentFile.path)
            val segBase = mutableMapOf<String, Long>()
            val segMaxDelta = mutableMapOf<String, Long>()
            val trackFamilyByExtractorIdx = mutableMapOf<Int, String>()
            var selected = 0

            val discoveredMimes = mutableListOf<String>()
            for (i in 0 until ex.trackCount) {
                val fmt = ex.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                if (mime.startsWith("video/")) {
                    if (!audioOnly) discoveredMimes += mime
                } else if (mime.startsWith("audio/")) {
                    discoveredMimes += mime
                }
            }
            if (!started) {
                val preflight = MediaRemuxPreflight.validateExtractorTracksForMp4(discoveredMimes, audioOnly)
                if (preflight.isFailure) {
                    Log.w("TsToMp4", "Preflight rejected segment ${segment.sequence}: ${preflight.exceptionOrNull()?.message}")
                    return false
                }
            }

            var discontinuityHandled = false
            for (i in 0 until ex.trackCount) {
                val fmt = ex.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                val family = when {
                    mime.startsWith("video/") -> if (audioOnly) null else "video"
                    mime.startsWith("audio/") -> "audio"
                    else -> null
                } ?: continue

                if (!muxTrackByFamily.containsKey(family)) {
                    if (started) {
                        // MediaMuxer cannot add tracks after start().
                        continue
                    }
                    if (family == "audio" && !preferredAudioLanguage.isNullOrBlank() &&
                        !fmt.containsKey(MediaFormat.KEY_LANGUAGE)
                    ) {
                        fmt.setString(MediaFormat.KEY_LANGUAGE, preferredAudioLanguage)
                    }
                    val muxIdx = runCatching { muxer.addTrack(fmt) }.getOrNull() ?: continue
                    muxTrackByFamily[family] = muxIdx
                    accumUs[family] = 0L
                    if (!orientationApplied && family == "video" && fmt.containsKey(MediaFormat.KEY_ROTATION)) {
                        runCatching {
                            muxer.setOrientationHint(fmt.getInteger(MediaFormat.KEY_ROTATION))
                            orientationApplied = true
                        }
                    }
                }

                if (segment.discontinuity && !discontinuityHandled) {
                    val maxLastPts = lastWrittenPtsUs.values.maxOrNull()
                    if (maxLastPts != null) {
                        val gapUs = observedFrameDeltaUs.values.maxOrNull() ?: 33_333L
                        val commonBase = computeDiscontinuityBaseUs(
                            accumUs = accumUs.values.maxOrNull() ?: 0L,
                            lastWrittenPtsUs = maxLastPts,
                            frameDeltaUs = gapUs
                        )
                        muxTrackByFamily.keys.forEach { k -> accumUs[k] = commonBase }
                    }
                    discontinuityHandled = true
                }

                ex.selectTrack(i)
                trackFamilyByExtractorIdx[i] = family
                selected++
            }

            if (selected == 0) return false
            if (!started) {
                muxer.start()
                started = true
            }

            val info = MediaCodec.BufferInfo()
            val segDurUs = (segment.durationSec * 1_000_000.0).toLong().coerceAtLeast(0L)

            // Capture an initial sample window per track to compute true minimum PTS across B-frame GOPs.
            data class BufferedSample(
                val family: String,
                val data: ByteArray,
                val rawPtsUs: Long,
                val codecFlags: Int
            )

            val initialWindows = mutableMapOf<String, MutableList<BufferedSample>>()
            val expectedFamilies = trackFamilyByExtractorIdx.values.toSet()
            var windowsFlushed = false
            val windowSizePerFamily = 24

            fun writeSample(family: String, rawPtsUs: Long, codecFlags: Int, dataBytes: ByteArray?, readSize: Int) {
                if (readSize <= 0) return
                val basePts = segBase.getOrPut(family) { rawPtsUs }
                val relPts = (rawPtsUs - basePts).coerceAtLeast(0L)
                val prevMax = segMaxDelta[family] ?: 0L
                if (relPts > prevMax) segMaxDelta[family] = relPts

                var stitchedPts = relPts + (accumUs[family] ?: 0L)
                val prevWritten = lastWrittenPtsUs[family]
                if (prevWritten != null) {
                    val fallbackDelta = observedFrameDeltaUs[family] ?: if (family == "audio") 23_220L else 33_333L
                    val safeDelta = clampForwardGapUs(stitchedPts - prevWritten, fallbackDelta)
                    stitchedPts = prevWritten + safeDelta
                }
                lastWrittenPtsUs[family] = stitchedPts

                val targetBuf = if (dataBytes != null) {
                    if (dataBytes.size > buffer.capacity()) {
                        buffer = ByteBuffer.allocateDirect(dataBytes.size + 65_536)
                    }
                    buffer.clear()
                    buffer.put(dataBytes)
                    buffer.flip()
                    buffer
                } else {
                    buffer
                }
                info.set(0, readSize, stitchedPts, codecFlags)
                muxer.writeSampleData(muxTrackByFamily.getValue(family), targetBuf, info)
                wroteInSegment = true
                wroteAnySample = true
            }

            fun flushAllInitialWindows() {
                if (windowsFlushed) return
                windowsFlushed = true
                if (initialWindows.isEmpty()) return
                val minByFamily = initialWindows.mapValues { (_, list) ->
                    computeSegmentBasePts(list.map { it.rawPtsUs })
                }
                initialWindows.forEach { (fam, list) ->
                    val sortedPts = list.map { it.rawPtsUs }.sorted()
                    val deltas = sortedPts.zipWithNext { a, b -> b - a }.filter { it in 1_000L..250_000L }
                    if (deltas.isNotEmpty()) {
                        observedFrameDeltaUs[fam] = deltas[deltas.size / 2]
                    }
                }
                val resolvedBases = resolveSegmentTrackBases(minByFamily)
                segBase.putAll(resolvedBases)
                val merged = initialWindows.values.flatten().sortedBy { it.rawPtsUs }
                initialWindows.clear()
                for (sample in merged) {
                    writeSample(sample.family, sample.rawPtsUs, sample.codecFlags, sample.data, sample.data.size)
                }
            }

            while (true) {
                val idx = ex.sampleTrackIndex
                if (idx < 0) break
                val family = trackFamilyByExtractorIdx[idx]
                if (family == null) {
                    ex.advance()
                    continue
                }
                val sampleSizeHint = ex.sampleSize
                if (sampleSizeHint > buffer.capacity() && sampleSizeHint <= MAX_SAMPLE_ALLOC_BYTES) {
                    buffer = ByteBuffer.allocateDirect(sampleSizeHint.toInt() + 65_536)
                }
                buffer.clear()
                val readSize = ex.readSampleData(buffer, 0)
                if (readSize <= 0) {
                    ex.advance()
                    continue
                }
                val rawPts = ex.sampleTime.coerceAtLeast(0L)
                val sampleFlags = ex.sampleFlags
                val codecFlags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else {
                    0
                }

                if (!windowsFlushed) {
                    val window = initialWindows.getOrPut(family) { mutableListOf() }
                    val copy = ByteArray(readSize)
                    buffer.position(0)
                    buffer.get(copy, 0, readSize)
                    window += BufferedSample(family, copy, rawPts, codecFlags)
                    val allReady = expectedFamilies.all { fam ->
                        (initialWindows[fam]?.size ?: 0) >= windowSizePerFamily
                    }
                    val bufferCapped = initialWindows.values.sumOf { it.size } >= windowSizePerFamily * 4
                    if (allReady || bufferCapped) {
                        flushAllInitialWindows()
                    }
                } else {
                    writeSample(family, rawPts, codecFlags, null, readSize)
                }
                ex.advance()
            }

            // Flush any tracks whose total sample count was smaller than the initial window.
            flushAllInitialWindows()

            // Advance stitched timeline strictly forward and keep A/V tracks aligned across segments.
            var commonNextBase = 0L
            muxTrackByFamily.keys.forEach { family ->
                val defaultFrameGap = observedFrameDeltaUs[family] ?: if (family == "audio") 23_220L else 33_333L
                val actualSpanUs = (segMaxDelta[family] ?: 0L) + if (segMaxDelta.containsKey(family)) defaultFrameGap else 0L
                val advanceUs = maxOf(segDurUs, actualSpanUs)
                val nextBase = (accumUs[family] ?: 0L) + advanceUs
                val minAfterLast = (lastWrittenPtsUs[family] ?: -1L) + 1L
                commonNextBase = maxOf(commonNextBase, nextBase, minAfterLast)
            }
            muxTrackByFamily.keys.forEach { family ->
                accumUs[family] = commonNextBase
            }

            if (wroteInSegment) {
                appendedSegmentCount++
            }
            return wroteInSegment
        } catch (e: Exception) {
            Log.w("TsToMp4", "segment ${segment.sequence} failed: ${e.message}")
            if (wroteInSegment) {
                // Keep timeline strictly ahead of any partial samples written before the failure.
                val safeFloor = (lastWrittenPtsUs.values.maxOrNull() ?: -1L) + 33_333L
                muxTrackByFamily.keys.forEach { family ->
                    accumUs[family] = maxOf(accumUs[family] ?: 0L, safeFloor)
                }
            }
            return false
        } finally {
            runCatching { ex.release() }
        }
    }

    fun finish() {
        finishedProperly = try {
            if (started) {
                muxer.stop()
                true
            } else {
                false
            }
        } catch (e: Exception) {
            Log.w("TsToMp4", "muxer stop failed: ${e.message}")
            false
        }
        runCatching { muxer.release() }
    }

    companion object {
        private const val MAX_SHARED_AV_SKEW_US = 2_000_000L
        private const val MAX_NON_DISCONTINUITY_GAP_US = 2_000_000L
        private const val MAX_SAMPLE_ALLOC_BYTES = 16L * 1024L * 1024L

        /** Computes the safe common base timestamp after an explicit `#EXT-X-DISCONTINUITY`. */
        internal fun computeDiscontinuityBaseUs(
            accumUs: Long,
            lastWrittenPtsUs: Long,
            frameDeltaUs: Long
        ): Long = maxOf(accumUs.coerceAtLeast(0L), lastWrittenPtsUs + frameDeltaUs.coerceAtLeast(1L))

        /**
         * Ensures timestamps advance strictly forward and clamps unexpected giant forward jumps
         * (> [maxNonDiscontinuityGapUs]) within a contiguous segment so playback does not freeze.
         */
        internal fun clampForwardGapUs(
            rawDeltaUs: Long,
            fallbackDeltaUs: Long,
            maxNonDiscontinuityGapUs: Long = MAX_NON_DISCONTINUITY_GAP_US
        ): Long = when {
            rawDeltaUs <= 0L -> 1L
            rawDeltaUs > maxNonDiscontinuityGapUs -> fallbackDeltaUs.coerceAtLeast(1L)
            else -> rawDeltaUs
        }

        internal fun computeMedianFrameDeltaUs(windowPtsUs: List<Long>, fallbackUs: Long): Long {
            if (windowPtsUs.size < 2) return fallbackUs
            val sorted = windowPtsUs.sorted()
            val deltas = sorted.zipWithNext { a, b -> b - a }.filter { it in 1_000L..250_000L }
            return if (deltas.isNotEmpty()) deltas[deltas.size / 2] else fallbackUs
        }

        /**
         * Returns the true minimum PTS across the initial sample window so H.264/HEVC
         * B-frames (where decode-order frame 0 has a higher PTS than following B-frames)
         * are not clamped to zero.
         */
        internal fun computeSegmentBasePts(windowPtsUs: List<Long>): Long =
            windowPtsUs.minOrNull()?.coerceAtLeast(0L) ?: 0L

        /**
         * Uses a common base PTS across video and audio tracks when their initial skew is
         * within [MAX_SHARED_AV_SKEW_US], preserving native A/V lip sync inside a segment.
         * Falls back to per-track bases when a track has wildly corrupted timestamps.
         */
        internal fun resolveSegmentTrackBases(minPtsByFamily: Map<String, Long>): Map<String, Long> {
            if (minPtsByFamily.size <= 1) return minPtsByFamily
            val globalMin = minPtsByFamily.values.minOrNull()?.coerceAtLeast(0L) ?: return minPtsByFamily
            val globalMax = minPtsByFamily.values.maxOrNull()?.coerceAtLeast(0L) ?: return minPtsByFamily
            return if (globalMax - globalMin <= MAX_SHARED_AV_SKEW_US) {
                minPtsByFamily.mapValues { globalMin }
            } else {
                minPtsByFamily.mapValues { (_, v) -> v.coerceAtLeast(0L) }
            }
        }
    }
}
