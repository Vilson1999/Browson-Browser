package com.example.downloads

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.example.grabber.hls.Aes128
import com.example.grabber.hls.AesKeyInfo
import com.example.grabber.hls.HlsDownloader
import com.example.grabber.hls.HlsResumeStore
import com.example.grabber.hls.HlsSegment as GrabberHlsSegment
import com.example.grabber.hls.InitMap
import com.example.grabber.hls.SubtitleTrack
import com.example.grabber.hls.TsToMp4Muxer
import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import com.example.webview.PageMediaSniffer
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.math.BigInteger
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class HlsConversionException(message: String, cause: Throwable? = null) : IOException(message, cause)

class DashManifestRedirectException(
    val mpdUrl: String,
    val manifestBody: String
) : IOException("Redirecting HLS request to DASH manifest")

data class HlsVariant(
    val url: String,
    val bandwidth: Long,
    val width: Int,
    val height: Int,
    val codecs: String? = null,
    val audioGroupId: String? = null,
    val averageBandwidth: Long = 0L,
    val frameRate: Double = 0.0
)

data class HlsMediaRendition(
    val type: String,
    val groupId: String,
    val name: String? = null,
    val language: String? = null,
    val isDefault: Boolean = false,
    val isAutoSelect: Boolean = false,
    val uri: String? = null,
    val channels: String? = null,
    val characteristics: String? = null,
    val assocLanguage: String? = null,
    val codecs: String? = null
)

data class HlsKey(
    val method: String,
    val uri: String? = null,
    val ivHex: String? = null
)

data class HlsInitMap(
    val uri: String,
    val byteRangeLength: Long? = null,
    val byteRangeOffset: Long? = null
)

data class HlsSegment(
    val index: Int,
    val sequenceNumber: Long,
    val url: String,
    val durationSeconds: Double,
    val key: HlsKey? = null,
    val initMap: HlsInitMap? = null,
    val byteRangeLength: Long? = null,
    val byteRangeOffset: Long? = null,
    val discontinuityBefore: Boolean = false
)

data class HlsMasterPlaylist(
    val baseUrl: String,
    val variants: List<HlsVariant>,
    val mediaRenditions: List<HlsMediaRendition>
)

data class HlsMediaPlaylist(
    val baseUrl: String,
    val mediaSequence: Long,
    val segments: List<HlsSegment>,
    val isEndList: Boolean
)

sealed class ParsedHlsPlaylist {
    data class Master(val master: HlsMasterPlaylist) : ParsedHlsPlaylist()
    data class Media(val media: HlsMediaPlaylist) : ParsedHlsPlaylist()
}

data class HlsTrackRun(
    val file: File,
    val isFmp4: Boolean,
    val audioOnly: Boolean = false,
    val language: String? = null
)

fun interface HlsMp4MuxerEngine {
    fun muxRunsToMp4(
        videoRuns: List<HlsTrackRun>,
        audioRuns: List<HlsTrackRun>,
        outputMp4File: File,
        onProgress: (Float) -> Unit
    )
}

object AndroidMediaMuxerEngine : HlsMp4MuxerEngine {
    override fun muxRunsToMp4(
        videoRuns: List<HlsTrackRun>,
        audioRuns: List<HlsTrackRun>,
        outputMp4File: File,
        onProgress: (Float) -> Unit
    ) {
        if (videoRuns.isEmpty() && audioRuns.isEmpty()) {
            throw HlsConversionException("No video or audio data downloaded to convert")
        }
        val primaryRuns = if (videoRuns.isNotEmpty()) videoRuns else audioRuns
        val secondaryAudioRuns = if (videoRuns.isNotEmpty()) audioRuns else emptyList()

        val parentDir = outputMp4File.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
        }
        if (outputMp4File.exists()) {
            outputMp4File.delete()
        }

        val audioOnlyMode = primaryRuns.any { it.audioOnly }
        val muxResult = runCatching {
            muxWithMediaExtractorAndMuxer(
                videoRuns = primaryRuns,
                audioRuns = secondaryAudioRuns,
                outputMp4File = outputMp4File,
                excludeVideo = audioOnlyMode,
                onProgress = onProgress
            )
        }
        if (muxResult.isSuccess) return

        val err = muxResult.exceptionOrNull()
        if (err is CancellationException) throw err

        // Fallback only for intact single-run fMP4 streams if the device MediaExtractor cannot re-mux fMP4 atoms
        val singlePrimary = primaryRuns.singleOrNull()
        if (singlePrimary != null &&
            !audioOnlyMode &&
            singlePrimary.isFmp4 &&
            secondaryAudioRuns.isEmpty() &&
            isValidIsoBmffContainer(singlePrimary.file)
        ) {
            runCatching {
                singlePrimary.file.copyTo(outputMp4File, overwrite = true)
                onProgress(1f)
                return
            }
        }

        if (outputMp4File.exists()) {
            outputMp4File.delete()
        }
        throw HlsConversionException(
            err?.message?.takeIf { it.isNotBlank() } ?: "Unable to convert stream to MP4",
            err
        )
    }

    private fun muxWithMediaExtractorAndMuxer(
        videoRuns: List<HlsTrackRun>,
        audioRuns: List<HlsTrackRun>,
        outputMp4File: File,
        excludeVideo: Boolean = false,
        onProgress: (Float) -> Unit
    ) {
        if (audioRuns.isNotEmpty()) {
            muxSeparateVideoAndAudioRuns(videoRuns, audioRuns, outputMp4File, onProgress)
            return
        }

        var muxer: MediaMuxer? = null
        var muxerStarted = false
        val targetExt = outputMp4File.extension.lowercase(Locale.US)
        val outputFormat = if (targetExt == "webm") {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        } else {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        }
        try {
            muxer = MediaMuxer(outputMp4File.absolutePath, outputFormat)
            val mimeToMuxTrack = mutableMapOf<String, Int>()
            val lastWrittenPts = mutableMapOf<Int, Long>()
            var orientationHintApplied = false
            var runBaseOffsetUs = 0L

            for ((runIdx, run) in videoRuns.withIndex()) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(run.file.absolutePath)
                    val trackMap = mutableMapOf<Int, Int>()
                    val trackStartPts = mutableMapOf<Int, Long>()
                    var maxBufSize = 1024 * 1024

                    val discoveredMimes = mutableListOf<String>()
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                        if (!excludeVideo && !run.audioOnly && mime.startsWith("video/")) {
                            discoveredMimes += mime
                        } else if (mime.startsWith("audio/")) {
                            discoveredMimes += mime
                        }
                    }
                    if (runIdx == 0) {
                        val preflight = MediaRemuxPreflight.validateExtractorTracksForContainer(
                            mimeTypes = discoveredMimes,
                            audioOnly = excludeVideo || run.audioOnly,
                            targetExtension = targetExt
                        )
                        if (preflight.isFailure) {
                            throw preflight.exceptionOrNull()
                                ?: HlsConversionException("Unsupported codec for ${targetExt.uppercase(Locale.US)} muxing")
                        }
                    }

                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                        val family = when {
                            mime.startsWith("video/") -> if (excludeVideo || run.audioOnly) null else "video"
                            mime.startsWith("audio/") -> "audio"
                            else -> null
                        } ?: continue

                        if (runIdx == 0) {
                            if (family == "audio" && !run.language.isNullOrBlank() &&
                                !format.containsKey(MediaFormat.KEY_LANGUAGE)
                            ) {
                                format.setString(MediaFormat.KEY_LANGUAGE, run.language)
                            }
                            val muxIdx = runCatching { muxer.addTrack(format) }.getOrNull()
                            if (muxIdx != null) {
                                trackMap[i] = muxIdx
                                mimeToMuxTrack[family] = muxIdx
                                extractor.selectTrack(i)
                                if (!orientationHintApplied && family == "video" &&
                                    format.containsKey(MediaFormat.KEY_ROTATION)
                                ) {
                                    runCatching {
                                        muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION))
                                        orientationHintApplied = true
                                    }
                                }
                                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                    maxBufSize = maxOf(maxBufSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                                }
                            }
                        } else {
                            val existingMuxTrack = mimeToMuxTrack[family]
                            if (existingMuxTrack != null) {
                                trackMap[i] = existingMuxTrack
                                extractor.selectTrack(i)
                                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                    maxBufSize = maxOf(maxBufSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                                }
                            }
                        }
                    }

                    if (runIdx == 0) {
                        if (trackMap.isEmpty()) {
                            throw HlsConversionException("No supported H.264/HEVC video or AAC audio tracks found in stream")
                        }
                        muxer.start()
                        muxerStarted = true
                    }

                    if (trackMap.isEmpty()) continue

                    var buffer = ByteBuffer.allocateDirect(maxBufSize.coerceIn(65_536, 8 * 1024 * 1024))
                    val info = MediaCodec.BufferInfo()
                    val trackFamilyByMux = mimeToMuxTrack.entries.associate { (fam, idx) -> idx to fam }
                    val expectedMuxTracks = trackMap.values.toSet()
                    val runBaseByMux = mutableMapOf<Int, Long>()
                    val observedDeltaByMux = mutableMapOf<Int, Long>()
                    data class BufferedRunSample(
                        val muxTrack: Int,
                        val data: ByteArray,
                        val rawPtsUs: Long,
                        val codecFlags: Int
                    )
                    val initialWindows = mutableMapOf<Int, MutableList<BufferedRunSample>>()
                    val windowSizePerTrack = 24
                    var windowsFlushed = false
                    var sampleCounter = 0

                    fun emitSample(muxTrack: Int, rawPts: Long, codecFlags: Int, dataBytes: ByteArray?, readSize: Int) {
                        if (readSize <= 0) return
                        val basePts = runBaseByMux.getOrPut(muxTrack) { rawPts }
                        var adjustedPts = (rawPts - basePts).coerceAtLeast(0L) + runBaseOffsetUs
                        val prevPts = lastWrittenPts[muxTrack]
                        if (prevPts != null && adjustedPts <= prevPts) {
                            adjustedPts = prevPts + 1L
                        }
                        lastWrittenPts[muxTrack] = adjustedPts

                        val targetBuf = if (dataBytes != null) {
                            if (dataBytes.size > buffer.capacity()) {
                                buffer = ByteBuffer.allocateDirect(dataBytes.size + 65536)
                            }
                            buffer.clear()
                            buffer.put(dataBytes)
                            buffer.flip()
                            buffer
                        } else {
                            buffer
                        }
                        info.set(0, readSize, adjustedPts, codecFlags)
                        muxer.writeSampleData(muxTrack, targetBuf, info)
                        sampleCounter++
                        if (sampleCounter % 250 == 0) {
                            onProgress(((runIdx + 0.5f) / videoRuns.size.toFloat()).coerceIn(0f, 0.99f))
                        }
                    }

                    fun flushInitialWindows() {
                        if (windowsFlushed) return
                        windowsFlushed = true
                        if (initialWindows.isEmpty()) return
                        val minByFamily = initialWindows.entries.associate { (muxTrack, list) ->
                            val fam = trackFamilyByMux[muxTrack] ?: "track_$muxTrack"
                            fam to TsToMp4Muxer.computeSegmentBasePts(list.map { it.rawPtsUs })
                        }
                        val resolvedByFamily = TsToMp4Muxer.resolveSegmentTrackBases(minByFamily)
                        initialWindows.forEach { (muxTrack, list) ->
                            val fam = trackFamilyByMux[muxTrack] ?: "track_$muxTrack"
                            runBaseByMux[muxTrack] = resolvedByFamily[fam] ?: (minByFamily[fam] ?: 0L)
                            val fallbackDelta = if (fam == "audio") 23_220L else 33_333L
                            observedDeltaByMux[muxTrack] = TsToMp4Muxer.computeMedianFrameDeltaUs(
                                list.map { it.rawPtsUs },
                                fallbackDelta
                            )
                        }
                        val merged = initialWindows.values.flatten().sortedBy { it.rawPtsUs }
                        initialWindows.clear()
                        for (sample in merged) {
                            emitSample(sample.muxTrack, sample.rawPtsUs, sample.codecFlags, sample.data, sample.data.size)
                        }
                    }

                    while (true) {
                        val trackIdx = extractor.sampleTrackIndex
                        if (trackIdx < 0) break
                        val muxTrack = trackMap[trackIdx]
                        if (muxTrack == null) {
                            extractor.advance()
                            continue
                        }
                        val sampleSizeHint = extractor.sampleSize
                        if (sampleSizeHint > buffer.capacity() && sampleSizeHint <= 16L * 1024L * 1024L) {
                            buffer = ByteBuffer.allocateDirect(sampleSizeHint.toInt() + 65536)
                        }
                        buffer.clear()
                        val readSize = extractor.readSampleData(buffer, 0)
                        if (readSize <= 0) {
                            extractor.advance()
                            continue
                        }
                        val rawPts = extractor.sampleTime.coerceAtLeast(0L)
                        val sampleFlags = extractor.sampleFlags
                        val codecFlags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                            MediaCodec.BUFFER_FLAG_KEY_FRAME
                        } else {
                            0
                        }
                        if (!windowsFlushed) {
                            val window = initialWindows.getOrPut(muxTrack) { mutableListOf() }
                            val copy = ByteArray(readSize)
                            buffer.position(0)
                            buffer.get(copy, 0, readSize)
                            window += BufferedRunSample(muxTrack, copy, rawPts, codecFlags)
                            val allReady = expectedMuxTracks.all { mt -> (initialWindows[mt]?.size ?: 0) >= windowSizePerTrack }
                            val bufferCapped = initialWindows.values.sumOf { it.size } >= windowSizePerTrack * 4
                            if (allReady || bufferCapped) {
                                flushInitialWindows()
                            }
                        } else {
                            emitSample(muxTrack, rawPts, codecFlags, null, readSize)
                        }
                        extractor.advance()
                    }
                    flushInitialWindows()

                    val nextRunGapUs = observedDeltaByMux.values.maxOrNull() ?: 33_333L
                    runBaseOffsetUs = (lastWrittenPts.values.maxOrNull() ?: 0L) + nextRunGapUs
                    onProgress(((runIdx + 1).toFloat() / videoRuns.size.toFloat()).coerceIn(0f, 0.99f))
                } finally {
                    runCatching { extractor.release() }
                }
            }

            if ((lastWrittenPts.isEmpty())) {
                throw HlsConversionException("Stream contained no playable media frames")
            }
            onProgress(1f)
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
        }
    }

    private class RunTrackCursor(
        private val runs: List<HlsTrackRun>,
        private val familyPrefix: String,
        private val discontinuityGapUs: Long
    ) {
        var runIndex: Int = -1
            private set
        var extractor: MediaExtractor? = null
            private set
        var muxTrack: Int = -1
            private set
        var maxInputSize: Int = 1024 * 1024
            private set
        private data class BufferedCursorSample(
            val data: ByteArray,
            val rawPtsUs: Long,
            val codecFlags: Int
        )

        private var runMinPtsUs: Long? = null
        private var runBaseOffsetUs: Long = 0L
        private val pendingSamples = ArrayDeque<BufferedCursorSample>()
        private var preloadedWindow = false
        private var observedFrameDeltaUs: Long = discontinuityGapUs
        private var prevRawPtsForDelta: Long? = null
        var lastWrittenPtsUs: Long = -1L
            private set
        var wroteAnySample: Boolean = false
            private set

        private fun preloadWindowIfNeeded() {
            if (preloadedWindow) return
            val ext = extractor ?: return
            preloadedWindow = true
            val ptsWindow = mutableListOf<Long>()
            var tmpBuf = ByteBuffer.allocateDirect(maxInputSize.coerceAtLeast(65_536))
            repeat(24) {
                if (ext.sampleTrackIndex < 0) return@repeat
                val sizeHint = ext.sampleSize
                if (sizeHint > tmpBuf.capacity()) {
                    tmpBuf = ByteBuffer.allocateDirect(sizeHint.toInt() + 65_536)
                }
                tmpBuf.clear()
                val readSize = ext.readSampleData(tmpBuf, 0)
                if (readSize >= 0) {
                    val rawPts = ext.sampleTime.coerceAtLeast(0L)
                    val flags = if ((ext.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    val copy = ByteArray(readSize)
                    tmpBuf.position(0)
                    tmpBuf.get(copy, 0, readSize)
                    pendingSamples.addLast(BufferedCursorSample(copy, rawPts, flags))
                    ptsWindow += rawPts
                }
                ext.advance()
            }
            if (ptsWindow.isNotEmpty()) {
                runMinPtsUs = TsToMp4Muxer.computeSegmentBasePts(ptsWindow)
                val sorted = ptsWindow.sorted()
                val deltas = sorted.zipWithNext { a, b -> b - a }.filter { it in 1_000L..250_000L }
                if (deltas.isNotEmpty()) {
                    observedFrameDeltaUs = deltas[deltas.size / 2]
                }
            }
        }

        fun initializeTrack(muxer: MediaMuxer, targetExtension: String = "mp4"): Boolean {
            if (runs.isEmpty()) return false
            for (idx in runs.indices) {
                val ext = MediaExtractor()
                val added = runCatching {
                    ext.setDataSource(runs[idx].file.absolutePath)
                    val discoveredMimes = mutableListOf<String>()
                    for (i in 0 until ext.trackCount) {
                        val format = ext.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                        if (mime.startsWith(familyPrefix)) discoveredMimes += mime
                    }
                    if (discoveredMimes.isNotEmpty()) {
                        val preflight = MediaRemuxPreflight.validateExtractorTracksForContainer(
                            mimeTypes = discoveredMimes,
                            audioOnly = familyPrefix == "audio/",
                            targetExtension = targetExtension
                        )
                        if (preflight.isFailure) {
                            throw preflight.exceptionOrNull()
                                ?: HlsConversionException("Unsupported codec for ${targetExtension.uppercase(Locale.US)} muxing")
                        }
                    }
                    for (i in 0 until ext.trackCount) {
                        val format = ext.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                        if (mime.startsWith(familyPrefix)) {
                            val trackLang = runs[idx].language
                            if (familyPrefix == "audio/" && !trackLang.isNullOrBlank() &&
                                !format.containsKey(MediaFormat.KEY_LANGUAGE)
                            ) {
                                format.setString(MediaFormat.KEY_LANGUAGE, trackLang)
                            }
                            val trackId = muxer.addTrack(format)
                            ext.selectTrack(i)
                            muxTrack = trackId
                            runIndex = idx
                            if (familyPrefix == "video/" && format.containsKey(MediaFormat.KEY_ROTATION)) {
                                runCatching { muxer.setOrientationHint(format.getInteger(MediaFormat.KEY_ROTATION)) }
                            }
                            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                maxInputSize = maxOf(maxInputSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                            }
                            return@runCatching true
                        }
                    }
                    false
                }.getOrDefault(false)
                if (added) {
                    extractor = ext
                    ensureReadySample()
                    return true
                }
                runCatching { ext.release() }
            }
            return false
        }

        fun ensureReadySample(): Boolean {
            if (muxTrack < 0) return false
            while (true) {
                if (pendingSamples.isNotEmpty()) return true
                val current = extractor
                if (current != null && !preloadedWindow) {
                    preloadWindowIfNeeded()
                    if (pendingSamples.isNotEmpty()) return true
                }
                if (current != null && current.sampleTrackIndex >= 0) {
                    return true
                }
                releaseCurrentExtractor()
                val nextIdx = runIndex + 1
                if (nextIdx >= runs.size) {
                    return false
                }
                runIndex = nextIdx
                if (lastWrittenPtsUs >= 0L) {
                    runBaseOffsetUs = lastWrittenPtsUs + observedFrameDeltaUs
                }
                runMinPtsUs = null
                preloadedWindow = false
                prevRawPtsForDelta = null

                val nextExt = MediaExtractor()
                val opened = runCatching {
                    nextExt.setDataSource(runs[nextIdx].file.absolutePath)
                    var selected = false
                    for (i in 0 until nextExt.trackCount) {
                        val format = nextExt.getTrackFormat(i)
                        val mime = format.getString(MediaFormat.KEY_MIME)?.lowercase(Locale.US) ?: continue
                        if (mime.startsWith(familyPrefix)) {
                            nextExt.selectTrack(i)
                            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                                maxInputSize = maxOf(maxInputSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                            }
                            selected = true
                            break
                        }
                    }
                    selected
                }.getOrDefault(false)
                if (opened) {
                    extractor = nextExt
                } else {
                    runCatching { nextExt.release() }
                }
            }
        }

        fun peekNormalizedPtsUs(): Long {
            val rawPts = if (pendingSamples.isNotEmpty()) {
                pendingSamples.first().rawPtsUs
            } else {
                val ext = extractor ?: return Long.MAX_VALUE
                ext.sampleTime.coerceAtLeast(0L)
            }
            val minPts = runMinPtsUs ?: rawPts.also { runMinPtsUs = it }
            val candidate = (rawPts - minPts).coerceAtLeast(0L) + runBaseOffsetUs
            return if (lastWrittenPtsUs >= 0L) {
                val clampedDelta = TsToMp4Muxer.clampForwardGapUs(
                    rawDeltaUs = candidate - lastWrittenPtsUs,
                    fallbackDeltaUs = observedFrameDeltaUs
                )
                lastWrittenPtsUs + clampedDelta
            } else {
                candidate
            }
        }

        fun readNextSample(targetBuffer: ByteBuffer): Triple<ByteBuffer, Int, Int>? {
            if (pendingSamples.isNotEmpty()) {
                val sample = pendingSamples.removeFirst()
                val outBuf = if (sample.data.size > targetBuffer.capacity()) {
                    ByteBuffer.allocateDirect(sample.data.size + 65_536)
                } else {
                    targetBuffer
                }
                outBuf.clear()
                outBuf.put(sample.data)
                outBuf.flip()
                prevRawPtsForDelta = sample.rawPtsUs
                return Triple(outBuf, sample.data.size, sample.codecFlags)
            }
            val ext = extractor ?: return null
            val sizeHint = ext.sampleSize
            val outBuf = if (sizeHint > targetBuffer.capacity()) {
                ByteBuffer.allocateDirect(sizeHint.toInt() + 65_536)
            } else {
                targetBuffer
            }
            outBuf.clear()
            val readSize = ext.readSampleData(outBuf, 0)
            if (readSize <= 0) {
                ext.advance()
                return null
            }
            val rawPts = ext.sampleTime.coerceAtLeast(0L)
            prevRawPtsForDelta?.let { prev ->
                val delta = rawPts - prev
                if (delta in 1_000L..250_000L) {
                    observedFrameDeltaUs = (observedFrameDeltaUs * 3L + delta) / 4L
                }
            }
            prevRawPtsForDelta = rawPts
            val flags = if ((ext.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                MediaCodec.BUFFER_FLAG_KEY_FRAME
            } else {
                0
            }
            ext.advance()
            return Triple(outBuf, readSize, flags)
        }

        fun commitPtsUs(ptsUs: Long) {
            lastWrittenPtsUs = ptsUs
            wroteAnySample = true
        }

        private fun releaseCurrentExtractor() {
            extractor?.let { runCatching { it.release() } }
            extractor = null
        }

        fun release() {
            releaseCurrentExtractor()
        }
    }

    private fun muxSeparateVideoAndAudioRuns(
        videoRuns: List<HlsTrackRun>,
        audioRuns: List<HlsTrackRun>,
        outputMp4File: File,
        onProgress: (Float) -> Unit
    ) {
        val videoCursor = RunTrackCursor(videoRuns, "video/", discontinuityGapUs = 33_333L)
        val audioCursor = RunTrackCursor(audioRuns, "audio/", discontinuityGapUs = 23_220L)
        val targetExt = outputMp4File.extension.lowercase(Locale.US)
        val outputFormat = if (targetExt == "webm") {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM
        } else {
            MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
        }
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        try {
            muxer = MediaMuxer(outputMp4File.absolutePath, outputFormat)
            val hasVideoTrack = videoCursor.initializeTrack(muxer, targetExt)
            val hasAudioTrack = audioCursor.initializeTrack(muxer, targetExt)

            if (!hasVideoTrack && !hasAudioTrack) {
                throw HlsConversionException("No supported video or audio tracks found")
            }

            muxer.start()
            muxerStarted = true

            val initialBufBytes = maxOf(videoCursor.maxInputSize, audioCursor.maxInputSize)
                .coerceIn(65_536, 8 * 1024 * 1024)
            var buffer = ByteBuffer.allocateDirect(initialBufBytes)
            val info = MediaCodec.BufferInfo()
            val totalRuns = (videoRuns.size + audioRuns.size).coerceAtLeast(1)
            var sampleCounter = 0

            while (true) {
                val hasVideo = videoCursor.ensureReadySample()
                val hasAudio = audioCursor.ensureReadySample()
                if (!hasVideo && !hasAudio) break

                val pickVideo = when {
                    hasVideo && hasAudio -> videoCursor.peekNormalizedPtsUs() <= audioCursor.peekNormalizedPtsUs()
                    hasVideo -> true
                    else -> false
                }

                val activeCursor = if (pickVideo) videoCursor else audioCursor
                val muxTrack = activeCursor.muxTrack
                val pts = activeCursor.peekNormalizedPtsUs()
                val sample = activeCursor.readNextSample(buffer) ?: continue
                buffer = sample.first
                activeCursor.commitPtsUs(pts)
                info.set(0, sample.second, pts, sample.third)
                muxer.writeSampleData(muxTrack, buffer, info)

                sampleCounter++
                if (sampleCounter % 250 == 0) {
                    val completedRuns = (videoCursor.runIndex.coerceAtLeast(0) + audioCursor.runIndex.coerceAtLeast(0)).toFloat()
                    onProgress((completedRuns / totalRuns.toFloat()).coerceIn(0f, 0.99f))
                }
            }
            if (!videoCursor.wroteAnySample && !audioCursor.wroteAnySample) {
                throw HlsConversionException("Stream contained no playable media frames")
            }
            onProgress(1f)
        } finally {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            videoCursor.release()
            audioCursor.release()
        }
    }

    private fun isValidIsoBmffContainer(file: File): Boolean {
        if (!file.exists() || file.length() < 16L) return false
        return runCatching {
            val head = ByteArray(12)
            file.inputStream().use { input ->
                if (input.read(head) < 12) return@runCatching false
            }
            val type = String(head, 4, 4, Charsets.US_ASCII)
            type == "ftyp" || type == "styp" || type == "moof"
        }.getOrDefault(false)
    }
}

class HlsToMp4Downloader(
    private val httpClient: OkHttpClient,
    private val muxerEngine: HlsMp4MuxerEngine = AndroidMediaMuxerEngine,
    private val cookieProvider: (String) -> String? = { url ->
        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
    },
    private val maxConcurrentSegments: Int = 4
) {
    private val fetchMutexes = ConcurrentHashMap<String, Mutex>()

    private fun fetchMutexFor(key: String): Mutex =
        fetchMutexes.getOrPut(key) { Mutex() }

    data class ConversionResult(
        val outputFile: File,
        val outputBytes: Long,
        val segmentCount: Int
    )

    suspend fun probeMasterQualities(
        playlistUrl: String,
        userAgent: String,
        referer: String?,
        initialManifestBody: String? = null
    ): List<StreamQualityOption> = withContext(Dispatchers.IO) {
        runCatching {
            val (effectiveUrl, bodyText) = if (!initialManifestBody.isNullOrBlank() && isManifestContent(initialManifestBody)) {
                playlistUrl to initialManifestBody
            } else {
                fetchText(
                    url = playlistUrl,
                    userAgent = userAgent,
                    referer = referer,
                    isStillActive = { true },
                    registerCall = {},
                    unregisterCall = {}
                )
            }
            val parsed = parsePlaylist(effectiveUrl, bodyText)
            when (parsed) {
                is ParsedHlsPlaylist.Master -> {
                    val orderedProbeCandidates = buildList {
                        pickBestVariant(parsed.master.variants)?.url?.let { add(it) }
                        parsed.master.variants
                            .sortedByDescending { it.height }
                            .map { it.url }
                            .forEach { if (it !in this) add(it) }
                        parsed.master.mediaRenditions
                            .firstOrNull { it.type == "AUDIO" && !it.uri.isNullOrBlank() }
                            ?.uri?.let { if (it !in this) add(it) }
                    }.take(3)
                    var durationSec = 0.0
                    var isLive = false
                    val exactBytesByUrl = mutableMapOf<String, Long>()
                    for (candidateUrl in orderedProbeCandidates) {
                        val probedMedia = runCatching {
                            val (mediaUrl, mediaBody) = fetchText(
                                url = candidateUrl,
                                userAgent = userAgent,
                                referer = referer,
                                isStillActive = { true },
                                registerCall = {},
                                unregisterCall = {}
                            )
                            val mediaParsed = parsePlaylist(mediaUrl, mediaBody)
                            if (mediaParsed is ParsedHlsPlaylist.Media) {
                                val dur = mediaParsed.media.segments.sumOf { it.durationSeconds }
                                val live = !mediaParsed.media.isEndList &&
                                    !mediaBody.contains("#EXT-X-PLAYLIST-TYPE:VOD", ignoreCase = true)
                                val exactBytes = if (!live) computeExactByteRangeSize(mediaParsed.media) else -1L
                                Triple(dur, live, exactBytes)
                            } else null
                        }.getOrNull()
                        if (probedMedia != null) {
                            durationSec = probedMedia.first
                            isLive = probedMedia.second
                            if (probedMedia.third > 0L) {
                                exactBytesByUrl[candidateUrl] = probedMedia.third
                            }
                            if (durationSec > 0.0 || isLive) break
                        }
                    }
                    extractMasterQualityOptions(
                        master = parsed.master,
                        durationSeconds = durationSec,
                        isLive = isLive,
                        exactBytesByVariantUrl = exactBytesByUrl
                    )
                }
                is ParsedHlsPlaylist.Media -> {
                    val dur = parsed.media.segments.sumOf { it.durationSeconds }
                    val isLive = !parsed.media.isEndList &&
                        !bodyText.contains("#EXT-X-PLAYLIST-TYPE:VOD", ignoreCase = true)
                    val exactTotalBytes = if (!isLive) computeExactByteRangeSize(parsed.media) else -1L
                    // If a single variant playlist was sniffed (e.g. /360p/index.m3u8), check real sibling master playlists
                    val siblingCandidates = buildSiblingMasterCandidates(effectiveUrl)
                    for (candidateUrl in siblingCandidates) {
                        val siblingParsed = runCatching {
                            val (sibFinalUrl, sibBody) = fetchText(
                                url = candidateUrl,
                                userAgent = userAgent,
                                referer = referer,
                                isStillActive = { true },
                                registerCall = {},
                                unregisterCall = {}
                            )
                            if (isManifestContent(sibBody)) parsePlaylist(sibFinalUrl, sibBody) else null
                        }.getOrNull()
                        if (siblingParsed is ParsedHlsPlaylist.Master && siblingParsed.master.variants.size >= 2) {
                            val exactMap = if (exactTotalBytes > 0L) mapOf(effectiveUrl to exactTotalBytes) else emptyMap()
                            return@withContext extractMasterQualityOptions(
                                master = siblingParsed.master,
                                durationSeconds = dur,
                                isLive = isLive,
                                exactBytesByVariantUrl = exactMap
                            )
                        }
                    }
                    val inferredH = DownloadHttpCompat.inferResolutionHeightFromUrl(effectiveUrl)
                    val videoLabel = if (inferredH > 0) "${inferredH}p" else "Best / Original"
                    val estAudioBytes = if (!isLive && dur > 0.0) {
                        ((128_000.0 / 8.0) * dur).toLong().coerceAtLeast(1024L)
                    } else -1L
                    val inferredBitrate = if (exactTotalBytes > 0L && dur > 0.0) {
                        ((exactTotalBytes * 8.0) / dur).toLong().coerceAtLeast(0L)
                    } else 0L
                    val videoSub = when {
                        isLive -> "Live"
                        inferredBitrate > 0L -> PageMediaSniffer.formatBitrateDisplay(inferredBitrate) ?: "HLS"
                        else -> "HLS"
                    }
                    listOf(
                        StreamQualityOption(
                            id = "hls_media_best",
                            label = videoLabel,
                            subtitle = videoSub,
                            height = inferredH,
                            bandwidth = inferredBitrate,
                            isAudioOnly = false,
                            variantUrl = effectiveUrl,
                            audioLabel = "Default",
                            estimatedBytes = exactTotalBytes,
                            durationSeconds = if (!isLive) dur else 0.0,
                            isLive = isLive,
                            isEstimatedSize = exactTotalBytes <= 0L
                        ),
                        StreamQualityOption(
                            id = "audio_only",
                            label = "Audio Only",
                            subtitle = ".m4a",
                            isAudioOnly = true,
                            audioLabel = "Default",
                            estimatedBytes = estAudioBytes,
                            durationSeconds = if (!isLive) dur else 0.0,
                            isLive = isLive,
                            isEstimatedSize = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun downloadAndConvertToMp4(
        playlistUrl: String,
        initialManifestBody: String? = null,
        userAgent: String,
        referer: String?,
        workDir: File,
        outputPartMp4File: File,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        preferredVariantUrl: String? = null,
        preferredAudioRenditionUrl: String? = null,
        preferredAudioLanguage: String? = null,
        audioOnly: Boolean = false,
        subtitleOutputFile: File? = null,
        preferredSubtitleLanguage: String? = null,
        shouldStopLive: (() -> Boolean)? = null,
        onLiveRecordingStateChanged: ((Boolean) -> Unit)? = null,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onPhaseChanged: suspend (DownloadPhase, Float?) -> Unit = { _, _ -> },
        onProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
    ): ConversionResult = withContext(Dispatchers.IO) {
        if (!workDir.exists()) workDir.mkdirs()
        onPhaseChanged(DownloadPhase.PREPARING, null)

        val resolved = resolveMediaPlaylists(
            url = playlistUrl,
            initialBody = initialManifestBody,
            userAgent = userAgent,
            referer = referer,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall,
            preferredVariantUrl = preferredVariantUrl,
            preferredAudioRenditionUrl = preferredAudioRenditionUrl,
            preferredAudioLanguage = preferredAudioLanguage,
            audioOnly = audioOnly,
            depth = 0
        )

        val videoPlaylist = resolved.videoPlaylist
        val audioPlaylist = resolved.audioPlaylist

        val activeVideoSegments = videoPlaylist?.segments.orEmpty()
        val activeAudioSegments = audioPlaylist?.segments.orEmpty()
        if (activeVideoSegments.isEmpty() && activeAudioSegments.isEmpty()) {
            throw HlsConversionException("Stream playlist contains no playable segments")
        }

        val allSegments = activeVideoSegments + activeAudioSegments
        allSegments.firstOrNull { seg ->
            val method = seg.key?.method
            !method.isNullOrBlank() &&
                !method.equals("NONE", ignoreCase = true) &&
                !method.equals("AES-128", ignoreCase = true)
        }?.let { drmSeg ->
            throw HlsConversionException("DRM-protected stream (${drmSeg.key?.method}) cannot be converted to MP4")
        }

        val totalSegments = allSegments.size
        val completedSegments = AtomicInteger(0)
        val downloadedBytesTotal = AtomicLong(0L)
        val lastReportTimeMs = AtomicLong(0L)

        suspend fun reportProgress(force: Boolean = false) {
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
            val done = completedSegments.get()
            val bytes = downloadedBytesTotal.get().coerceAtLeast(0L)
            val now = System.currentTimeMillis()
            val prev = lastReportTimeMs.get()
            if (!force && now - prev < 250L) return
            if (force || lastReportTimeMs.compareAndSet(prev, now)) {
                val estimatedTotal = if (done > 0 && totalSegments > done) {
                    val perSeg = bytes.toDouble() / done.toDouble()
                    (perSeg * totalSegments).toLong().coerceAtLeast(bytes + 1024L)
                } else {
                    maxOf(bytes, 1L)
                }
                onProgress(bytes, estimatedTotal)
            }
        }

        val keyCache = ConcurrentHashMap<String, ByteArray>()
        val initCache = ConcurrentHashMap<String, ByteArray>()
        val useDirectSegmentMuxer = muxerEngine === AndroidMediaMuxerEngine &&
            videoPlaylist != null &&
            videoPlaylist.segments.isNotEmpty() &&
            (audioPlaylist == null || audioPlaylist.segments.isEmpty())

        if (useDirectSegmentMuxer) {
            val singlePlaylist = videoPlaylist!!

            // Live stream recording mode: poll non-#EXT-X-ENDLIST playlists until Stop & Save.
            if (!singlePlaylist.isEndList && shouldStopLive != null) {
                val liveResult = HlsDownloader.downloadWithHooks(
                    cacheParentDir = workDir,
                    mediaPlaylistUrl = singlePlaylist.baseUrl,
                    playlistBodyOverride = null,
                    pageReferer = referer.orEmpty(),
                    userAgent = userAgent,
                    output = outputPartMp4File,
                    httpClient = httpClient,
                    audioOnly = audioOnly,
                    resumeEnabled = false,
                    shouldStopLive = shouldStopLive,
                    onLiveRecordingStateChanged = onLiveRecordingStateChanged,
                    cookieProvider = cookieProvider,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall,
                    onThrottleBytes = onThrottleBytes,
                    onBytesProgress = onProgress
                )
                if (liveResult.isSuccess && outputPartMp4File.exists() && outputPartMp4File.length() > 0L) {
                    maybeDownloadSubtitleSidecar(
                        subtitleTracks = resolved.subtitleTracks,
                        outputFile = subtitleOutputFile,
                        preferredLanguage = preferredSubtitleLanguage,
                        userAgent = userAgent,
                        referer = referer,
                        isStillActive = isStillActive,
                        registerCall = registerCall,
                        unregisterCall = unregisterCall
                    )
                    return@withContext ConversionResult(
                        outputFile = outputPartMp4File,
                        outputBytes = outputPartMp4File.length().coerceAtLeast(1L),
                        segmentCount = liveResult.getOrDefault(totalSegments)
                    )
                }
                throw HlsConversionException(
                    liveResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                        ?: "Live recording contained no playable media frames",
                    liveResult.exceptionOrNull()
                )
            }

            onPhaseChanged(DownloadPhase.DOWNLOADING, 0f)
            val segmentFiles = downloadSegmentFiles(
                trackPrefix = "video",
                playlist = singlePlaylist,
                workDir = workDir,
                userAgent = userAgent,
                referer = referer,
                keyCache = keyCache,
                initCache = initCache,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                fetchInitMap = true,
                skipBrokenSegments = singlePlaylist.segments.size > 1,
                onThrottleBytes = onThrottleBytes,
                onChunkBytesDownloaded = { addedBytes, segCompleted ->
                    downloadedBytesTotal.addAndGet(addedBytes)
                    if (segCompleted) completedSegments.incrementAndGet()
                    reportProgress(force = segCompleted && completedSegments.get() == totalSegments)
                }
            )
            currentCoroutineContext().ensureActive()
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")

            val finalDownloaded = downloadedBytesTotal.get().coerceAtLeast(1L)
            onProgress(finalDownloaded, (finalDownloaded * 1.03).toLong())
            onPhaseChanged(DownloadPhase.REMUXING, 0f)

            val segMuxOk = muxSegmentsWithTsToMp4Muxer(
                segments = singlePlaylist.segments,
                segmentFiles = segmentFiles,
                initCache = initCache,
                workDir = workDir,
                outputMp4File = outputPartMp4File,
                audioOnly = audioOnly,
                preferredAudioLanguage = preferredAudioLanguage
            )
            if (segMuxOk) {
                segmentFiles.forEach { file -> file?.let { runCatching { it.delete() } } }
                HlsResumeStore.clear(workDir)
                maybeDownloadSubtitleSidecar(
                    subtitleTracks = resolved.subtitleTracks,
                    outputFile = subtitleOutputFile,
                    preferredLanguage = preferredSubtitleLanguage,
                    userAgent = userAgent,
                    referer = referer,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall
                )
                val finalSize = outputPartMp4File.length().coerceAtLeast(1L)
                return@withContext ConversionResult(
                    outputFile = outputPartMp4File,
                    outputBytes = finalSize,
                    segmentCount = totalSegments
                )
            }

            // Fallback: stitch contiguous runs and pass through AndroidMediaMuxerEngine
            val fallbackRuns = buildTrackRunsFromSegmentFiles(
                trackPrefix = "video",
                segments = singlePlaylist.segments,
                chunkFiles = segmentFiles,
                workDir = workDir,
                userAgent = userAgent,
                referer = referer,
                initCache = initCache,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                audioOnly = audioOnly,
                onThrottleBytes = onThrottleBytes
            )
            if (fallbackRuns.isNotEmpty()) {
                val runMuxResult = runCatching {
                    muxerEngine.muxRunsToMp4(
                        videoRuns = fallbackRuns,
                        audioRuns = emptyList(),
                        outputMp4File = outputPartMp4File,
                        onProgress = { muxFraction ->
                            kotlinx.coroutines.runBlocking {
                                runCatching { onPhaseChanged(DownloadPhase.REMUXING, muxFraction.coerceIn(0f, 1f)) }
                            }
                        }
                    )
                }
                if (runMuxResult.isSuccess && outputPartMp4File.exists() && outputPartMp4File.length() > 0L) {
                    return@withContext ConversionResult(
                        outputFile = outputPartMp4File,
                        outputBytes = outputPartMp4File.length().coerceAtLeast(1L),
                        segmentCount = totalSegments
                    )
                }
            }

            // Final fallback: direct HlsDownloader orchestrator with segment-by-segment skipping
            val orchestratorResult = HlsDownloader.downloadWithHooks(
                cacheParentDir = workDir,
                mediaPlaylistUrl = singlePlaylist.baseUrl,
                playlistBodyOverride = null,
                pageReferer = referer.orEmpty(),
                userAgent = userAgent,
                output = outputPartMp4File,
                httpClient = httpClient,
                audioOnly = audioOnly,
                cookieProvider = cookieProvider,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                onThrottleBytes = onThrottleBytes,
                onBytesProgress = onProgress
            )
            if (orchestratorResult.isSuccess && outputPartMp4File.exists() && outputPartMp4File.length() > 0L) {
                return@withContext ConversionResult(
                    outputFile = outputPartMp4File,
                    outputBytes = outputPartMp4File.length().coerceAtLeast(1L),
                    segmentCount = orchestratorResult.getOrDefault(totalSegments)
                )
            }
            throw HlsConversionException(
                orchestratorResult.exceptionOrNull()?.message?.takeIf { it.isNotBlank() }
                    ?: "Converted MP4 file is empty",
                orchestratorResult.exceptionOrNull()
            )
        }

        onPhaseChanged(DownloadPhase.DOWNLOADING, 0f)
        val videoRuns = if (videoPlaylist != null && videoPlaylist.segments.isNotEmpty()) {
            downloadTrackRuns(
                trackPrefix = "video",
                playlist = videoPlaylist,
                workDir = workDir,
                userAgent = userAgent,
                referer = referer,
                keyCache = keyCache,
                initCache = initCache,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                onThrottleBytes = onThrottleBytes,
                onChunkBytesDownloaded = { addedBytes, segCompleted ->
                    downloadedBytesTotal.addAndGet(addedBytes)
                    if (segCompleted) completedSegments.incrementAndGet()
                    reportProgress(force = segCompleted && completedSegments.get() == totalSegments)
                }
            )
        } else {
            emptyList()
        }

        val audioRuns = if (audioPlaylist != null && audioPlaylist.segments.isNotEmpty()) {
            downloadTrackRuns(
                trackPrefix = "audio",
                playlist = audioPlaylist,
                workDir = workDir,
                userAgent = userAgent,
                referer = referer,
                keyCache = keyCache,
                initCache = initCache,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                audioOnly = audioOnly,
                onThrottleBytes = onThrottleBytes,
                onChunkBytesDownloaded = { addedBytes, segCompleted ->
                    downloadedBytesTotal.addAndGet(addedBytes)
                    if (segCompleted) completedSegments.incrementAndGet()
                    reportProgress(force = segCompleted && completedSegments.get() == totalSegments)
                }
            )
        } else {
            emptyList()
        }

        currentCoroutineContext().ensureActive()
        if (!isStillActive()) throw CancellationException("Download paused or cancelled")

        val finalDownloaded = downloadedBytesTotal.get().coerceAtLeast(1L)
        onProgress(finalDownloaded, (finalDownloaded * 1.03).toLong())
        onPhaseChanged(DownloadPhase.REMUXING, 0f)

        val labeledAudioRuns = if (!preferredAudioLanguage.isNullOrBlank()) {
            audioRuns.map { if (it.language.isNullOrBlank()) it.copy(language = preferredAudioLanguage) else it }
        } else {
            audioRuns
        }
        muxerEngine.muxRunsToMp4(
            videoRuns = videoRuns,
            audioRuns = labeledAudioRuns,
            outputMp4File = outputPartMp4File,
            onProgress = { muxFraction ->
                kotlinx.coroutines.runBlocking {
                    runCatching { onPhaseChanged(DownloadPhase.REMUXING, muxFraction.coerceIn(0f, 1f)) }
                }
            }
        )

        val finalSize = outputPartMp4File.length().coerceAtLeast(1L)
        if (!outputPartMp4File.exists() || finalSize <= 0L) {
            throw HlsConversionException("Converted MP4 file is empty")
        }

        HlsResumeStore.clear(workDir)
        maybeDownloadSubtitleSidecar(
            subtitleTracks = resolved.subtitleTracks,
            outputFile = subtitleOutputFile,
            preferredLanguage = preferredSubtitleLanguage,
            userAgent = userAgent,
            referer = referer,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall
        )
        ConversionResult(
            outputFile = outputPartMp4File,
            outputBytes = finalSize,
            segmentCount = totalSegments
        )
    }

    private suspend fun maybeDownloadSubtitleSidecar(
        subtitleTracks: List<SubtitleTrack>,
        outputFile: File?,
        preferredLanguage: String?,
        userAgent: String,
        referer: String?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit
    ) {
        if (outputFile == null || subtitleTracks.isEmpty() || !isStillActive()) return
        val chosen = selectPreferredSubtitleTrack(subtitleTracks, preferredLanguage) ?: return
        runCatching {
            HlsDownloader.downloadSubtitleVtt(
                subtitleUrl = chosen.url,
                outputVttFile = outputFile,
                pageReferer = referer.orEmpty(),
                userAgent = userAgent,
                httpClient = httpClient,
                cookieProvider = cookieProvider,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall
            )
        }
    }

    private fun selectPreferredSubtitleTrack(
        tracks: List<SubtitleTrack>,
        preferredLanguage: String?
    ): SubtitleTrack? {
        if (tracks.isEmpty()) return null
        val pref = preferredLanguage?.trim()?.lowercase(Locale.US).orEmpty()
        if (pref.isNotEmpty()) {
            tracks.firstOrNull {
                it.language?.lowercase(Locale.US) == pref ||
                    it.language?.lowercase(Locale.US)?.startsWith("$pref-") == true ||
                    it.name?.lowercase(Locale.US) == pref
            }?.let { return it }
        }
        return tracks.firstOrNull { it.isDefault }
            ?: tracks.firstOrNull { it.isAutoSelect }
            ?: tracks.firstOrNull {
                val lang = it.language?.lowercase(Locale.US).orEmpty()
                lang == "en" || lang.startsWith("en-") || it.name?.contains("english", ignoreCase = true) == true
            }
            ?: tracks.firstOrNull()
    }

    private data class ResolvedPlaylists(
        val videoPlaylist: HlsMediaPlaylist?,
        val audioPlaylist: HlsMediaPlaylist?,
        val subtitleTracks: List<SubtitleTrack> = emptyList()
    )

    private suspend fun resolveMediaPlaylists(
        url: String,
        initialBody: String?,
        userAgent: String,
        referer: String?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        preferredVariantUrl: String? = null,
        preferredAudioRenditionUrl: String? = null,
        preferredAudioLanguage: String? = null,
        audioOnly: Boolean = false,
        depth: Int
    ): ResolvedPlaylists {
        if (depth > 4) {
            throw HlsConversionException("Too many nested HLS playlist redirects")
        }
        val (effectiveUrl, bodyText) = if (!initialBody.isNullOrBlank()) {
            url to initialBody
        } else {
            fetchText(url, userAgent, referer, isStillActive, registerCall, unregisterCall)
        }
        if (depth == 0) {
            val headBytes = bodyText.take(1024).toByteArray(Charsets.UTF_8)
            if (DashToMp4Downloader.isDashManifestBytes(headBytes, headBytes.size)) {
                throw DashManifestRedirectException(effectiveUrl, bodyText)
            }
        }

        return when (val parsed = parsePlaylist(effectiveUrl, bodyText)) {
            is ParsedHlsPlaylist.Media -> if (audioOnly) {
                ResolvedPlaylists(videoPlaylist = null, audioPlaylist = parsed.media)
            } else {
                ResolvedPlaylists(videoPlaylist = parsed.media, audioPlaylist = null)
            }
            is ParsedHlsPlaylist.Master -> {
                val chosenVariant = if (audioOnly) {
                    val audioCandidates = parsed.master.mediaRenditions.filter {
                        it.type == "AUDIO" && !it.uri.isNullOrBlank()
                    }
                    val audioRendition = findPreferredAudioRendition(
                        candidates = audioCandidates,
                        preferredAudioUrl = preferredAudioRenditionUrl,
                        preferredAudioLanguage = preferredAudioLanguage
                    ) ?: audioCandidates.firstOrNull { it.isDefault || it.isAutoSelect }
                        ?: audioCandidates.firstOrNull()
                    if (audioRendition?.uri != null) {
                        val resolvedAudio = resolveMediaPlaylists(
                            url = audioRendition.uri,
                            initialBody = null,
                            userAgent = userAgent,
                            referer = referer,
                            isStillActive = isStillActive,
                            registerCall = registerCall,
                            unregisterCall = unregisterCall,
                            preferredVariantUrl = null,
                            preferredAudioRenditionUrl = null,
                            preferredAudioLanguage = null,
                            audioOnly = true,
                            depth = depth + 1
                        )
                        return ResolvedPlaylists(
                            videoPlaylist = null,
                            audioPlaylist = resolvedAudio.audioPlaylist ?: resolvedAudio.videoPlaylist
                        )
                    }
                    parsed.master.variants.minByOrNull {
                        it.bandwidth.takeIf { bw -> bw > 0L } ?: Long.MAX_VALUE
                    } ?: pickBestVariant(parsed.master.variants)
                } else {
                    preferredVariantUrl?.let { target ->
                        parsed.master.variants.firstOrNull { it.url == target }
                    } ?: pickBestVariant(parsed.master.variants)
                } ?: throw HlsConversionException("No playable stream variants found in playlist")

                val matchedAudioUri = selectAudioRenditionUri(
                    master = parsed.master,
                    variant = chosenVariant,
                    preferredAudioUrl = preferredAudioRenditionUrl,
                    preferredAudioLanguage = preferredAudioLanguage
                )
                val resolvedVideo = resolveMediaPlaylists(
                    url = chosenVariant.url,
                    initialBody = null,
                    userAgent = userAgent,
                    referer = referer,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall,
                    preferredVariantUrl = null,
                    audioOnly = audioOnly,
                    depth = depth + 1
                )
                if (audioOnly) {
                    val separateAudio = if (!matchedAudioUri.isNullOrBlank() && matchedAudioUri != chosenVariant.url) {
                        runCatching {
                            val res = resolveMediaPlaylists(
                                url = matchedAudioUri,
                                initialBody = null,
                                userAgent = userAgent,
                                referer = referer,
                                isStillActive = isStillActive,
                                registerCall = registerCall,
                                unregisterCall = unregisterCall,
                                preferredVariantUrl = null,
                                audioOnly = true,
                                depth = depth + 1
                            )
                            res.audioPlaylist ?: res.videoPlaylist
                        }.getOrNull()
                    } else null
                    ResolvedPlaylists(
                        videoPlaylist = null,
                        audioPlaylist = separateAudio ?: resolvedVideo.audioPlaylist ?: resolvedVideo.videoPlaylist
                    )
                } else {
                    var audioFetchError: Throwable? = null
                    val resolvedAudio = if (!matchedAudioUri.isNullOrBlank() && matchedAudioUri != chosenVariant.url) {
                        try {
                            val res = resolveMediaPlaylists(
                                url = matchedAudioUri,
                                initialBody = null,
                                userAgent = userAgent,
                                referer = referer,
                                isStillActive = isStillActive,
                                registerCall = registerCall,
                                unregisterCall = unregisterCall,
                                preferredVariantUrl = null,
                                audioOnly = false,
                                depth = depth + 1
                            )
                            res.videoPlaylist ?: res.audioPlaylist
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            audioFetchError = t
                            null
                        }
                    } else {
                        null
                    }
                    if (resolvedAudio == null && audioFetchError != null && !variantHasEmbeddedAudio(chosenVariant.codecs)) {
                        throw HlsConversionException(
                            "Failed to download separate audio track: ${audioFetchError.message ?: "unavailable"}",
                            audioFetchError
                        )
                    }
                    val subtitleTracks = parsed.master.mediaRenditions
                        .filter { it.type == "SUBTITLES" && !it.uri.isNullOrBlank() }
                        .map { r ->
                            SubtitleTrack(
                                url = r.uri!!,
                                language = r.language,
                                name = r.name,
                                groupId = r.groupId,
                                isDefault = r.isDefault,
                                isAutoSelect = r.isAutoSelect
                            )
                        }
                    ResolvedPlaylists(
                        videoPlaylist = resolvedVideo.videoPlaylist,
                        audioPlaylist = resolvedAudio ?: resolvedVideo.audioPlaylist,
                        subtitleTracks = subtitleTracks
                    )
                }
            }
        }
    }

    private suspend fun downloadTrackRuns(
        trackPrefix: String,
        playlist: HlsMediaPlaylist,
        workDir: File,
        userAgent: String,
        referer: String?,
        keyCache: ConcurrentHashMap<String, ByteArray>,
        initCache: ConcurrentHashMap<String, ByteArray>,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        audioOnly: Boolean = false,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onChunkBytesDownloaded: suspend (addedBytes: Long, segmentCompleted: Boolean) -> Unit
    ): List<HlsTrackRun> {
        val chunkFiles = downloadSegmentFiles(
            trackPrefix = trackPrefix,
            playlist = playlist,
            workDir = workDir,
            userAgent = userAgent,
            referer = referer,
            keyCache = keyCache,
            initCache = initCache,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall,
            fetchInitMap = false,
            skipBrokenSegments = false,
            onThrottleBytes = onThrottleBytes,
            onChunkBytesDownloaded = onChunkBytesDownloaded
        )
        return buildTrackRunsFromSegmentFiles(
            trackPrefix = trackPrefix,
            segments = playlist.segments,
            chunkFiles = chunkFiles,
            workDir = workDir,
            userAgent = userAgent,
            referer = referer,
            initCache = initCache,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall,
            audioOnly = audioOnly,
            onThrottleBytes = onThrottleBytes
        )
    }

    private suspend fun downloadSegmentFiles(
        trackPrefix: String,
        playlist: HlsMediaPlaylist,
        workDir: File,
        userAgent: String,
        referer: String?,
        keyCache: ConcurrentHashMap<String, ByteArray>,
        initCache: ConcurrentHashMap<String, ByteArray>,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        fetchInitMap: Boolean,
        skipBrokenSegments: Boolean,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onChunkBytesDownloaded: suspend (addedBytes: Long, segmentCompleted: Boolean) -> Unit
    ): Array<File?> {
        val segments = playlist.segments
        val chunkFiles = arrayOfNulls<File>(segments.size)
        val semaphore = Semaphore(maxConcurrentSegments.coerceIn(1, 8))
        val successCount = AtomicInteger(0)
        val firstFailure = java.util.concurrent.atomic.AtomicReference<Throwable?>(null)
        val resumeKey = "${trackPrefix}|${playlist.baseUrl}"
        val resumeState = HlsResumeStore.load(workDir, resumeKey)

        coroutineScope {
            segments.mapIndexed { idx, seg ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        if (!isStillActive()) throw CancellationException("Download paused or cancelled")

                        val chunkFile = File(workDir, "${trackPrefix}_seg_${idx}.bin")
                        val alreadyDone = idx in resumeState.completedIndices ||
                            (chunkFile.exists() && chunkFile.length() > 0L)
                        if (alreadyDone && chunkFile.exists() && chunkFile.length() > 0L) {
                            chunkFiles[idx] = chunkFile
                            successCount.incrementAndGet()
                            onChunkBytesDownloaded(chunkFile.length(), true)
                            return@withPermit
                        }

                        var lastError: Throwable? = null
                        val maxOuterAttempts = if (skipBrokenSegments) 2 else 1
                        var succeeded = false
                        for (outerAttempt in 0 until maxOuterAttempts) {
                            currentCoroutineContext().ensureActive()
                            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                            try {
                                var rawBytes = fetchBytes(
                                    url = seg.url,
                                    userAgent = userAgent,
                                    referer = referer,
                                    byteRangeLength = seg.byteRangeLength,
                                    byteRangeOffset = seg.byteRangeOffset,
                                    isStillActive = isStillActive,
                                    registerCall = registerCall,
                                    unregisterCall = unregisterCall,
                                    onThrottleBytes = onThrottleBytes
                                )

                                val segKey = seg.key
                                if (segKey != null && !segKey.method.equals("NONE", ignoreCase = true)) {
                                    if (segKey.method.equals("AES-128", ignoreCase = true)) {
                                        val keyUri = segKey.uri?.takeIf { it.isNotBlank() }
                                            ?: throw HlsConversionException("Missing AES-128 decryption key URL")
                                        val keyBytes = keyCache[keyUri] ?: run {
                                            val keyLock = fetchMutexFor("key:$keyUri")
                                            keyLock.lock()
                                            try {
                                                keyCache[keyUri] ?: fetchBytes(
                                                    url = keyUri,
                                                    userAgent = userAgent,
                                                    referer = referer,
                                                    byteRangeLength = null,
                                                    byteRangeOffset = null,
                                                    isStillActive = isStillActive,
                                                    registerCall = registerCall,
                                                    unregisterCall = unregisterCall
                                                ).also { fetched ->
                                                    if (fetched.size != 16) {
                                                        throw HlsConversionException("Invalid AES-128 key size (${fetched.size} bytes)")
                                                    }
                                                    keyCache[keyUri] = fetched
                                                }
                                            } finally {
                                                keyLock.unlock()
                                            }
                                        }
                                        val ivBytes = buildHlsIv(segKey.ivHex, seg.sequenceNumber)
                                        rawBytes = Aes128.decrypt(rawBytes, keyBytes, ivBytes)
                                    } else {
                                        throw HlsConversionException("DRM-protected stream (${segKey.method}) cannot be converted to MP4")
                                    }
                                }

                                val cleanBytes = normalizeSegmentPayload(rawBytes)
                                if (cleanBytes.isEmpty()) {
                                    throw IOException("Empty HLS media segment")
                                }
                                if (fetchInitMap && seg.initMap != null) {
                                    val initMap = seg.initMap
                                    val initKey = "${initMap.uri}|${initMap.byteRangeLength ?: -1}|${initMap.byteRangeOffset ?: -1}"
                                    if (!initCache.containsKey(initKey)) {
                                        val initLock = fetchMutexFor("init:$initKey")
                                        initLock.lock()
                                        try {
                                            if (!initCache.containsKey(initKey)) {
                                                val initBytes = fetchBytes(
                                                    url = initMap.uri,
                                                    userAgent = userAgent,
                                                    referer = referer,
                                                    byteRangeLength = initMap.byteRangeLength,
                                                    byteRangeOffset = initMap.byteRangeOffset,
                                                    isStillActive = isStillActive,
                                                    registerCall = registerCall,
                                                    unregisterCall = unregisterCall,
                                                    onThrottleBytes = onThrottleBytes
                                                )
                                                if (initBytes.isNotEmpty()) {
                                                    initCache[initKey] = initBytes
                                                }
                                            }
                                        } finally {
                                            initLock.unlock()
                                        }
                                    }
                                }

                                val tmpChunk = File(workDir, "${trackPrefix}_seg_${idx}.tmp")
                                tmpChunk.writeBytes(cleanBytes)
                                if (chunkFile.exists()) chunkFile.delete()
                                if (!tmpChunk.renameTo(chunkFile)) {
                                    chunkFile.writeBytes(cleanBytes)
                                    tmpChunk.delete()
                                }
                                chunkFiles[idx] = chunkFile
                                HlsResumeStore.markCompleted(workDir, resumeKey, segments.size, idx)
                                successCount.incrementAndGet()
                                onChunkBytesDownloaded(cleanBytes.size.toLong(), true)
                                succeeded = true
                                break
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (t: Throwable) {
                                val isDrmError = t is HlsConversionException &&
                                    t.message?.contains("DRM", ignoreCase = true) == true
                                if (!skipBrokenSegments || isDrmError) {
                                    throw t
                                }
                                lastError = t
                                if (outerAttempt == 0 && isStillActive()) {
                                    delay(350L)
                                }
                            }
                        }
                        if (!succeeded) {
                            firstFailure.compareAndSet(null, lastError)
                            onChunkBytesDownloaded(0L, true)
                        }
                    }
                }
            }.awaitAll()
        }

        if (successCount.get() == 0) {
            throw firstFailure.get() ?: HlsConversionException("Failed to download any HLS segments")
        }
        return chunkFiles
    }

    private fun muxSegmentsWithTsToMp4Muxer(
        segments: List<HlsSegment>,
        segmentFiles: Array<File?>,
        initCache: ConcurrentHashMap<String, ByteArray>,
        workDir: File,
        outputMp4File: File,
        audioOnly: Boolean,
        preferredAudioLanguage: String? = null
    ): Boolean {
        val parent = outputMp4File.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        if (outputMp4File.exists()) outputMp4File.delete()

        val muxer = runCatching {
            TsToMp4Muxer(
                output = outputMp4File,
                audioOnly = audioOnly,
                preferredAudioLanguage = preferredAudioLanguage
            )
        }.getOrNull()
            ?: return false
        return try {
            for (idx in segments.indices) {
                val segFile = segmentFiles.getOrNull(idx) ?: continue
                if (!segFile.exists() || segFile.length() <= 0L) continue
                val seg = segments[idx]
                val grabberSeg = GrabberHlsSegment(
                    url = seg.url,
                    durationSec = seg.durationSeconds,
                    sequence = seg.sequenceNumber,
                    key = seg.key?.takeIf { it.method.equals("AES-128", ignoreCase = true) && !it.uri.isNullOrBlank() }?.let {
                        AesKeyInfo(
                            keyUrl = it.uri!!,
                            iv = it.ivHex?.let { hex -> buildHlsIv(hex, seg.sequenceNumber) }
                        )
                    },
                    map = seg.initMap?.let {
                        InitMap(url = it.uri, byteRangeLength = it.byteRangeLength, byteRangeOffset = it.byteRangeOffset)
                    },
                    discontinuity = seg.discontinuityBefore,
                    byteRangeLength = seg.byteRangeLength,
                    byteRangeOffset = seg.byteRangeOffset
                )
                val initBytes = seg.initMap?.let { initMap ->
                    initCache["${initMap.uri}|${initMap.byteRangeLength ?: -1}|${initMap.byteRangeOffset ?: -1}"]
                }
                if (initBytes != null && initBytes.isNotEmpty()) {
                    val tempFmp4 = File(workDir, "mux_tmp_$idx.mp4")
                    try {
                        FileOutputStream(tempFmp4, false).use { out ->
                            out.write(initBytes)
                            segFile.inputStream().use { input -> input.copyTo(out) }
                        }
                        muxer.appendSegment(tempFmp4, grabberSeg)
                    } finally {
                        runCatching { tempFmp4.delete() }
                    }
                } else {
                    muxer.appendSegment(segFile, grabberSeg)
                }
            }
            muxer.finish()
            val ok = muxer.finishedProperly && muxer.wroteAnySample && outputMp4File.exists() && outputMp4File.length() > 0L
            if (!ok) {
                runCatching { outputMp4File.delete() }
            }
            ok
        } catch (_: Throwable) {
            runCatching { muxer.finish() }
            runCatching { outputMp4File.delete() }
            false
        }
    }

    private suspend fun buildTrackRunsFromSegmentFiles(
        trackPrefix: String,
        segments: List<HlsSegment>,
        chunkFiles: Array<File?>,
        workDir: File,
        userAgent: String,
        referer: String?,
        initCache: ConcurrentHashMap<String, ByteArray>,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        audioOnly: Boolean,
        onThrottleBytes: (suspend (Int) -> Unit)?
    ): List<HlsTrackRun> {
        // Group segments by discontinuity / init map so timestamps remain monotonic across discontinuities
        val runs = mutableListOf<HlsTrackRun>()
        var currentRunIdx = 0
        var currentInitKey: String? = null
        var currentRunFile: File? = null
        var currentOut: FileOutputStream? = null
        var currentIsFmp4 = false

        fun closeCurrentRun() {
            runCatching {
                currentOut?.flush()
                currentOut?.close()
            }
            val f = currentRunFile
            if (f != null && f.exists() && f.length() > 0L) {
                runs += HlsTrackRun(file = f, isFmp4 = currentIsFmp4, audioOnly = audioOnly)
            }
            currentOut = null
            currentRunFile = null
        }

        try {
            for (idx in segments.indices) {
                val chunkFile = chunkFiles.getOrNull(idx) ?: continue
                if (!chunkFile.exists() || chunkFile.length() <= 0L) continue
                val seg = segments[idx]
                val initMap = seg.initMap
                val initKey = initMap?.let { "${it.uri}|${it.byteRangeLength ?: -1}|${it.byteRangeOffset ?: -1}" }
                val segLooksFmp4 = initMap != null || startsWithIsoBmffBox(chunkFile)

                val needNewRun = currentOut == null ||
                    seg.discontinuityBefore ||
                    (initKey != null && initKey != currentInitKey) ||
                    (segLooksFmp4 != currentIsFmp4)

                if (needNewRun) {
                    closeCurrentRun()
                    currentIsFmp4 = segLooksFmp4
                    currentInitKey = initKey
                    val ext = if (currentIsFmp4) "mp4" else "ts"
                    val runFile = File(workDir, "${trackPrefix}_run_${currentRunIdx++}.$ext")
                    currentRunFile = runFile
                    currentOut = FileOutputStream(runFile, false)

                    if (initMap != null) {
                        val initBytes = initCache[initKey!!] ?: fetchBytes(
                            url = initMap.uri,
                            userAgent = userAgent,
                            referer = referer,
                            byteRangeLength = initMap.byteRangeLength,
                            byteRangeOffset = initMap.byteRangeOffset,
                            isStillActive = isStillActive,
                            registerCall = registerCall,
                            unregisterCall = unregisterCall,
                            onThrottleBytes = onThrottleBytes
                        ).also { initCache[initKey] = it }
                        currentOut!!.write(initBytes)
                    }
                }

                chunkFile.inputStream().use { input ->
                    input.copyTo(currentOut!!)
                }
                runCatching { chunkFile.delete() }
            }
            closeCurrentRun()
        } catch (t: Throwable) {
            runCatching { currentOut?.close() }
            throw t
        }

        return runs
    }

    private suspend fun fetchText(
        url: String,
        userAgent: String,
        referer: String?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit
    ): Pair<String, String> {
        val (effectiveUrl, bytes) = fetchBytesWithFinalUrl(
            url = url,
            userAgent = userAgent,
            referer = referer,
            byteRangeLength = null,
            byteRangeOffset = null,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall,
            onThrottleBytes = null
        )
        return effectiveUrl to bytes.toString(Charsets.UTF_8)
    }

    private suspend fun fetchBytes(
        url: String,
        userAgent: String,
        referer: String?,
        byteRangeLength: Long?,
        byteRangeOffset: Long?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        onThrottleBytes: (suspend (Int) -> Unit)? = null
    ): ByteArray = fetchBytesWithFinalUrl(
        url = url,
        userAgent = userAgent,
        referer = referer,
        byteRangeLength = byteRangeLength,
        byteRangeOffset = byteRangeOffset,
        isStillActive = isStillActive,
        registerCall = registerCall,
        unregisterCall = unregisterCall,
        onThrottleBytes = onThrottleBytes
    ).second

    private suspend fun fetchBytesWithFinalUrl(
        url: String,
        userAgent: String,
        referer: String?,
        byteRangeLength: Long?,
        byteRangeOffset: Long?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        onThrottleBytes: (suspend (Int) -> Unit)? = null
    ): Pair<String, ByteArray> {
        var lastError: Throwable? = null
        val cookies = cookieProvider(url)
        val headerProfiles = DownloadHttpCompat.buildStreamHeaderFallbackOrder(
            referer = referer,
            hasCookies = !cookies.isNullOrBlank()
        )
        var profileIdx = 0
        var attempt = 0
        val maxAttempts = 4
        var totalIterations = 0
        val maxTotalIterations = headerProfiles.size + maxAttempts + 2
        while (totalIterations < maxTotalIterations) {
            totalIterations++
            currentCoroutineContext().ensureActive()
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")

            val profile = headerProfiles[profileIdx.coerceIn(0, headerProfiles.lastIndex)]
            val builder = Request.Builder().url(url)
            DownloadHttpCompat.applyStreamHeaderProfile(
                builder = builder,
                url = url,
                userAgent = userAgent,
                referer = referer,
                cookies = cookies,
                profile = profile
            )
            if (byteRangeLength != null && byteRangeLength > 0L) {
                val start = (byteRangeOffset ?: 0L).coerceAtLeast(0L)
                val end = start + byteRangeLength - 1L
                builder.header("Range", "bytes=$start-$end")
            }

            val proxiedClient = com.example.proxy.ProxyManager.getOkHttpClient(httpClient, forDownloads = true)
            val activeClient = if (profile.forceHttp1) DownloadHttpCompat.http1ClientFor(proxiedClient) else proxiedClient
            val call = activeClient.newCall(builder.build())
            registerCall(call)
            val job = currentCoroutineContext()[kotlinx.coroutines.Job]
            val watcher = job?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { call.cancel() }
            }
            var response: Response? = null
            var retryDelayMs: Long? = null
            try {
                response = call.execute()
                if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                val code = response.code
                if (!response.isSuccessful && code != 206) {
                    if (code == 403 && profileIdx < headerProfiles.lastIndex) {
                        profileIdx++
                        continue
                    }
                    val retryable = DownloadHttpCompat.isRetryableHttpCode(code)
                    val msg = DownloadHttpCompat.formatHttpErrorMessage(code, notFoundLabel = "Stream segment not found")
                    if (retryable && attempt < maxAttempts - 1) {
                        if (code == 502 || code == 504 || code in 520..526) {
                            val http1Idx = headerProfiles.indexOfFirst { it.forceHttp1 }
                            if (http1Idx >= 0 && http1Idx > profileIdx) {
                                profileIdx = http1Idx
                            } else if (profileIdx < headerProfiles.lastIndex) {
                                profileIdx++
                            }
                        }
                        retryDelayMs = DownloadHttpCompat.parseRetryAfterMillis(response.header("Retry-After"), maxMs = 3_000L)
                            ?: when (attempt) {
                                0 -> 450L
                                1 -> 1_100L
                                else -> 2_000L
                            }
                    }
                    throw IOException(msg)
                }
                val body = response.body ?: throw IOException("Empty stream response")
                val finalUrl = response.request.url.toString()
                if (onThrottleBytes == null) {
                    return finalUrl to body.bytes()
                }
                val baos = ByteArrayOutputStream()
                val chunk = ByteArray(16 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                        val read = input.read(chunk)
                        if (read == -1) break
                        if (read > 0) {
                            onThrottleBytes(read)
                            baos.write(chunk, 0, read)
                        }
                    }
                }
                return finalUrl to baos.toByteArray()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                lastError = t
                if (attempt >= maxAttempts - 1 || !isStillActive()) throw t
                if (!profile.forceHttp1 && DownloadHttpCompat.shouldRetryWithHttp1OnFailure(t)) {
                    val http1Idx = headerProfiles.indexOfFirst { it.forceHttp1 }
                    if (http1Idx >= 0 && http1Idx > profileIdx) profileIdx = http1Idx
                }
                val waitMs = retryDelayMs ?: when (attempt) {
                    0 -> 450L
                    1 -> 1_100L
                    else -> 2_000L
                }
                delay(waitMs)
            } finally {
                watcher?.dispose()
                unregisterCall(call)
                runCatching { response?.close() }
            }
            attempt++
        }
        throw lastError ?: IOException("Stream download failed")
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val EXTINF_DURATION_REGEX = Regex("""^#EXTINF:\s*([0-9]+(?:\.[0-9]+)?)""")
        private val BYTERANGE_REGEX = Regex("""^(\d+)(?:@(\d+))?$""")
        private val ATTR_REGEX = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|([^,\r\n]*))""")
        private val ISO_BMFF_BOX_TYPES = setOf("ftyp", "styp", "moof", "sidx", "mdat", "free")

        internal fun buildSiblingMasterCandidates(variantUrl: String): List<String> {
            val parsed = variantUrl.toHttpUrlOrNull() ?: return emptyList()
            val segments = parsed.pathSegments.filter { it.isNotBlank() }
            if (segments.isEmpty()) return emptyList()
            val query = parsed.encodedQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
            val baseOrigin = deriveOriginHeader(variantUrl) ?: return emptyList()
            val sameDir = segments.dropLast(1)
            val parentDir = if (sameDir.isNotEmpty()) sameDir.dropLast(1) else emptyList()
            val normalizedVariant = variantUrl.substringBefore('?').substringBefore('#')
            val samePrefix = if (sameDir.isNotEmpty()) sameDir.joinToString("/", prefix = "/", postfix = "/") else "/"
            val parentPrefix = if (parentDir.isNotEmpty()) parentDir.joinToString("/", prefix = "/", postfix = "/") else "/"
            return buildList {
                if (parentDir.isNotEmpty()) {
                    add("$baseOrigin${parentPrefix}master.m3u8$query")
                }
                if (sameDir.isNotEmpty()) {
                    add("$baseOrigin${samePrefix}master.m3u8$query")
                }
                if (parentDir.isNotEmpty()) {
                    add("$baseOrigin${parentPrefix}playlist.m3u8$query")
                    add("$baseOrigin${parentPrefix}index.m3u8$query")
                } else if (sameDir.isNotEmpty()) {
                    add("$baseOrigin/master.m3u8$query")
                }
                if (sameDir.isNotEmpty()) {
                    add("$baseOrigin${samePrefix}playlist.m3u8$query")
                }
            }.distinct().filterNot { it.substringBefore('?').equals(normalizedVariant, ignoreCase = true) }.take(5)
        }

        fun isManifestContent(textOrPrefix: String?): Boolean {
            val cleaned = textOrPrefix?.trimStart('\uFEFF', ' ', '\t', '\r', '\n').orEmpty()
            return cleaned.startsWith("#EXTM3U", ignoreCase = true)
        }

        fun isManifestBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
            if (length <= 0) return false
            val slice = String(bytes, 0, minOf(length, 128), Charsets.UTF_8)
            return isManifestContent(slice)
        }

        fun parseHlsAttributes(attrText: String): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            ATTR_REGEX.findAll(attrText).forEach { match ->
                val key = match.groupValues[1].trim().uppercase(Locale.US)
                val valQuoted = match.groupValues[2]
                val valUnquoted = match.groupValues[3]
                val value = (if (match.groups[2] != null) valQuoted else valUnquoted).trim()
                if (key.isNotEmpty()) {
                    out[key] = value
                }
            }
            return out
        }

        fun resolveHlsUrl(baseUrl: String, relativeOrAbsolute: String): String {
            val cleanRef = relativeOrAbsolute.trim().replace("&amp;", "&")
            if (cleanRef.isEmpty()) return cleanRef
            val baseHttp = baseUrl.toHttpUrlOrNull()
            return baseHttp?.resolve(cleanRef)?.toString() ?: cleanRef
        }

        fun parsePlaylist(baseUrl: String, playlistBody: String): ParsedHlsPlaylist {
            val lines = playlistBody.trimStart('\uFEFF')
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val hasVariantTag = lines.any { it.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true) }
            if (hasVariantTag) {
                val variants = mutableListOf<HlsVariant>()
                val mediaRenditions = mutableListOf<HlsMediaRendition>()
                var pendingAttrs: Map<String, String>? = null

                for (line in lines) {
                    when {
                        line.startsWith("#EXT-X-MEDIA:", ignoreCase = true) -> {
                            val attrs = parseHlsAttributes(line.substringAfter(':'))
                            val type = attrs["TYPE"]?.uppercase(Locale.US).orEmpty()
                            val groupId = attrs["GROUP-ID"].orEmpty()
                            val uri = attrs["URI"]?.takeIf { it.isNotBlank() }?.let { resolveHlsUrl(baseUrl, it) }
                            mediaRenditions += HlsMediaRendition(
                                type = type,
                                groupId = groupId,
                                name = attrs["NAME"],
                                language = attrs["LANGUAGE"],
                                isDefault = attrs["DEFAULT"].equals("YES", ignoreCase = true),
                                isAutoSelect = attrs["AUTOSELECT"].equals("YES", ignoreCase = true),
                                uri = uri,
                                channels = attrs["CHANNELS"]?.takeIf { it.isNotBlank() },
                                characteristics = attrs["CHARACTERISTICS"]?.takeIf { it.isNotBlank() },
                                assocLanguage = attrs["ASSOC-LANGUAGE"]?.takeIf { it.isNotBlank() },
                                codecs = attrs["CODECS"]?.takeIf { it.isNotBlank() }
                            )
                        }
                        line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true) -> {
                            pendingAttrs = parseHlsAttributes(line.substringAfter(':'))
                        }
                        !line.startsWith("#") && pendingAttrs != null -> {
                            val attrs = pendingAttrs
                            pendingAttrs = null
                            val resolvedUrl = resolveHlsUrl(baseUrl, line)
                            val avgBandwidth = attrs["AVERAGE-BANDWIDTH"]?.toLongOrNull() ?: 0L
                            val bandwidth = attrs["BANDWIDTH"]?.toLongOrNull()
                                ?: avgBandwidth.takeIf { it > 0L }
                                ?: 0L
                            val resParts = attrs["RESOLUTION"]?.lowercase(Locale.US)?.split('x')
                            val w = resParts?.getOrNull(0)?.toIntOrNull() ?: 0
                            val rawH = resParts?.getOrNull(1)?.toIntOrNull() ?: 0
                            val h = if (rawH > 0) {
                                PageMediaSniffer.effectiveVideoHeight(w, rawH)
                            } else {
                                DownloadHttpCompat.inferResolutionHeightFromUrl(attrs["NAME"])
                                    .takeIf { it > 0 }
                                    ?: DownloadHttpCompat.inferResolutionHeightFromUrl(attrs["VIDEO"])
                                    .takeIf { it > 0 }
                                    ?: DownloadHttpCompat.inferResolutionHeightFromUrl(resolvedUrl)
                            }
                            val frameRate = PageMediaSniffer.parseFrameRate(attrs["FRAME-RATE"])
                            variants += HlsVariant(
                                url = resolvedUrl,
                                bandwidth = bandwidth,
                                width = w,
                                height = h,
                                codecs = attrs["CODECS"],
                                audioGroupId = attrs["AUDIO"],
                                averageBandwidth = avgBandwidth,
                                frameRate = frameRate
                            )
                        }
                    }
                }
                return ParsedHlsPlaylist.Master(HlsMasterPlaylist(baseUrl, variants, mediaRenditions))
            }

            // Media playlist
            var mediaSequence = 0L
            var currentKey: HlsKey? = null
            var currentInitMap: HlsInitMap? = null
            var pendingDuration: Double? = null
            var pendingByteRangeLen: Long? = null
            var pendingByteRangeOff: Long? = null
            var lastByteRangeEnd = 0L
            var pendingDiscontinuity = false
            var isEndList = false
            val segments = mutableListOf<HlsSegment>()

            for (line in lines) {
                when {
                    line.startsWith("#EXT-X-MEDIA-SEQUENCE:", ignoreCase = true) -> {
                        mediaSequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    }
                    line.startsWith("#EXT-X-KEY:", ignoreCase = true) -> {
                        val attrs = parseHlsAttributes(line.substringAfter(':'))
                        val method = attrs["METHOD"]?.uppercase(Locale.US) ?: "NONE"
                        val keyUri = attrs["URI"]?.takeIf { it.isNotBlank() }?.let { resolveHlsUrl(baseUrl, it) }
                        currentKey = HlsKey(method = method, uri = keyUri, ivHex = attrs["IV"])
                    }
                    line.startsWith("#EXT-X-MAP:", ignoreCase = true) -> {
                        val attrs = parseHlsAttributes(line.substringAfter(':'))
                        val mapUri = attrs["URI"]?.takeIf { it.isNotBlank() }?.let { resolveHlsUrl(baseUrl, it) }
                        if (mapUri != null) {
                            val brMatch = attrs["BYTERANGE"]?.let { BYTERANGE_REGEX.find(it.trim()) }
                            val brLen = brMatch?.groupValues?.getOrNull(1)?.toLongOrNull()
                            val brOff = brMatch?.groupValues?.getOrNull(2)?.toLongOrNull()
                            currentInitMap = HlsInitMap(uri = mapUri, byteRangeLength = brLen, byteRangeOffset = brOff)
                        }
                    }
                    line.startsWith("#EXT-X-DISCONTINUITY", ignoreCase = true) -> {
                        pendingDiscontinuity = true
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
                        val dur = EXTINF_DURATION_REGEX.find(line)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
                        pendingDuration = dur
                    }
                    line.equals("#EXT-X-ENDLIST", ignoreCase = true) -> {
                        isEndList = true
                    }
                    !line.startsWith("#") && pendingDuration != null -> {
                        val idx = segments.size
                        segments += HlsSegment(
                            index = idx,
                            sequenceNumber = mediaSequence + idx.toLong(),
                            url = resolveHlsUrl(baseUrl, line),
                            durationSeconds = pendingDuration,
                            key = currentKey,
                            initMap = currentInitMap,
                            byteRangeLength = pendingByteRangeLen,
                            byteRangeOffset = pendingByteRangeOff,
                            discontinuityBefore = pendingDiscontinuity
                        )
                        pendingDuration = null
                        pendingByteRangeLen = null
                        pendingByteRangeOff = null
                        pendingDiscontinuity = false
                    }
                }
            }

            return ParsedHlsPlaylist.Media(
                HlsMediaPlaylist(
                    baseUrl = baseUrl,
                    mediaSequence = mediaSequence,
                    segments = segments,
                    isEndList = isEndList
                )
            )
        }

        fun isMp4CompatibleVariant(variant: HlsVariant): Boolean {
            val c = variant.codecs.orEmpty().lowercase(Locale.US)
            if (c.isBlank()) return true
            val parts = c.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return true
            val hasIncompatibleVideo = parts.any {
                it.startsWith("vp09") || it.startsWith("vp9") || it.startsWith("vp8") ||
                    it.startsWith("av01") || it.startsWith("av1")
            }
            val hasCompatibleVideo = parts.any {
                it.startsWith("avc1") || it.startsWith("avc3") ||
                    it.startsWith("hvc1") || it.startsWith("hev1")
            }
            return if (hasIncompatibleVideo && !hasCompatibleVideo) false else true
        }

        fun variantHasEmbeddedAudio(codecs: String?): Boolean {
            val c = codecs.orEmpty().lowercase(Locale.US)
            if (c.isBlank()) return true // unknown: allow fallback rather than false failure
            return c.contains("mp4a") || c.contains("aac") || c.contains("mp3") || c.contains("ac-3") || c.contains("ec-3")
        }

        fun videoCodecReliabilityRank(codecs: String?): Int {
            val c = codecs.orEmpty().lowercase(Locale.US)
            if (c.isBlank()) return 2
            val parts = c.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return 2
            return when {
                parts.any { it.startsWith("avc1") || it.startsWith("avc3") } -> 3
                parts.any { it.startsWith("hvc1") || it.startsWith("hev1") } -> 1
                parts.any { it.startsWith("vp09") || it.startsWith("vp9") || it.startsWith("vp8") || it.startsWith("av01") || it.startsWith("av1") } -> 0
                else -> 2
            }
        }

        fun pickBestVariant(variants: List<HlsVariant>): HlsVariant? {
            if (variants.isEmpty()) return null
            val compatible = variants.filter { isMp4CompatibleVariant(it) }.ifEmpty { variants }
            return compatible.maxWithOrNull(
                compareBy<HlsVariant>(
                    { it.height },
                    { videoCodecReliabilityRank(it.codecs) },
                    { it.width },
                    { it.bandwidth }
                )
            )
        }

        private fun formatRenditionRole(characteristics: String?): String {
            val lower = characteristics.orEmpty().lowercase(Locale.US)
            return when {
                lower.isBlank() -> ""
                lower.contains("accessibility") || lower.contains("describes-video") || lower.contains("description") -> "Description"
                lower.contains("commentary") -> "Commentary"
                lower.contains("original") -> "Original"
                lower.contains("dub") -> "Dub"
                else -> ""
            }
        }

        private fun formatRenditionLabel(rendition: HlsMediaRendition): String {
            val raw = rendition.name?.takeIf { it.isNotBlank() }
                ?: rendition.language?.takeIf { it.isNotBlank() }
                ?: rendition.assocLanguage
            return PageMediaSniffer.normalizeAudioLanguage(raw)
                ?: DashToMp4Downloader.formatStreamLanguageLabel(raw)
        }

        private fun findPreferredAudioRendition(
            candidates: List<HlsMediaRendition>,
            preferredAudioUrl: String?,
            preferredAudioLanguage: String?
        ): HlsMediaRendition? {
            if (candidates.isEmpty()) return null
            val targetUrl = preferredAudioUrl?.trim()?.takeIf { it.isNotBlank() }
            if (targetUrl != null) {
                candidates.firstOrNull { it.uri == targetUrl }?.let { return it }
            }
            val targetLang = preferredAudioLanguage?.trim()?.takeIf { it.isNotBlank() }
            if (targetLang != null) {
                val targetLabel = PageMediaSniffer.normalizeAudioLanguage(targetLang)
                    ?: DashToMp4Downloader.formatStreamLanguageLabel(targetLang)
                val targetLower = targetLang.lowercase(Locale.US)
                candidates.firstOrNull { r ->
                    val rLang = r.language?.trim()?.lowercase(Locale.US).orEmpty()
                    val rName = r.name?.trim()?.lowercase(Locale.US).orEmpty()
                    val rLabel = formatRenditionLabel(r)
                    rLang == targetLower ||
                        rName == targetLower ||
                        rLabel.equals(targetLabel, ignoreCase = true) ||
                        rLabel.equals(targetLang, ignoreCase = true)
                }?.let { return it }
            }
            return null
        }

        fun collectAudioOptions(
            master: HlsMasterPlaylist,
            groupId: String? = null
        ): List<StreamAudioOption> {
            val allAudio = master.mediaRenditions.filter { it.type == "AUDIO" }
            if (allAudio.isEmpty()) return emptyList()
            val cleanGroup = groupId?.trim()?.takeIf { it.isNotBlank() }
            val scoped = if (cleanGroup != null) {
                allAudio.filter { it.groupId == cleanGroup }.ifEmpty { allAudio }
            } else {
                allAudio
            }
            val bestByKey = linkedMapOf<String, HlsMediaRendition>()
            scoped.forEach { rendition ->
                val baseLabel = formatRenditionLabel(rendition)
                val chLabel = PageMediaSniffer.formatAudioChannels(rendition.channels).orEmpty()
                val roleLabel = formatRenditionRole(rendition.characteristics)
                val key = listOf(baseLabel.lowercase(Locale.US), chLabel.lowercase(Locale.US), roleLabel.lowercase(Locale.US))
                    .joinToString("|")
                val existing = bestByKey[key]
                if (existing == null || renditionScore(rendition) > renditionScore(existing)) {
                    bestByKey[key] = rendition
                }
            }
            val labelCounts = bestByKey.values.groupingBy { formatRenditionLabel(it).lowercase(Locale.US) }.eachCount()
            val ordered = bestByKey.entries.map { (key, rendition) ->
                val baseLabel = formatRenditionLabel(rendition)
                val chLabel = PageMediaSniffer.formatAudioChannels(rendition.channels).orEmpty()
                val roleLabel = formatRenditionRole(rendition.characteristics)
                val needsDisambig = (labelCounts[baseLabel.lowercase(Locale.US)] ?: 0) > 1
                val displayLabel = if (needsDisambig) {
                    val extras = listOf(roleLabel, chLabel).filter { it.isNotBlank() && !baseLabel.contains(it, ignoreCase = true) }
                    if (extras.isNotEmpty()) "$baseLabel (${extras.joinToString(" ")})" else baseLabel
                } else {
                    baseLabel
                }
                val rawCode = rendition.language?.trim()?.takeIf { it.isNotBlank() } ?: baseLabel
                Triple(key, displayLabel, rawCode to rendition)
            }
            val defaultKey = ordered.firstOrNull { it.third.second.isDefault }?.first
                ?: ordered.firstOrNull { it.third.second.isAutoSelect }?.first
                ?: ordered.firstOrNull()?.first
            return ordered.mapIndexed { idx, (key, label, pair) ->
                val (rawCode, rendition) = pair
                val chLabel = PageMediaSniffer.formatAudioChannels(rendition.channels).orEmpty()
                val roleLabel = formatRenditionRole(rendition.characteristics)
                val codecLabel = PageMediaSniffer.formatPrimaryAudioCodecDisplay(rendition.codecs).orEmpty()
                val estAudioBps = if (!rendition.codecs.isNullOrBlank() || !rendition.channels.isNullOrBlank()) {
                    PageMediaSniffer.estimateAudioBitrateFromHints(rendition.codecs, rendition.channels)
                } else 0L
                val slug = label.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "track" }
                StreamAudioOption(
                    id = "hls_aud_${slug}_$idx",
                    label = label,
                    languageCode = rawCode,
                    renditionUrl = rendition.uri,
                    isDefault = key == defaultKey,
                    codecLabel = codecLabel,
                    channelsLabel = chLabel,
                    bitrateBps = estAudioBps,
                    roleLabel = roleLabel
                )
            }
        }

        private fun renditionScore(rendition: HlsMediaRendition): Int {
            var score = 0
            if (rendition.isDefault) score += 8
            if (rendition.isAutoSelect) score += 4
            if (!rendition.uri.isNullOrBlank()) score += 2
            val role = formatRenditionRole(rendition.characteristics)
            if (role == "Original") score += 2
            else if (role == "Commentary" || role == "Description") score -= 3
            return score
        }

        fun isAudioOnlyVariant(variant: HlsVariant): Boolean {
            if (variant.height > 0 || variant.width > 0) return false
            val codecs = variant.codecs.orEmpty().trim()
            if (codecs.isEmpty()) return false
            val hasVideo = PageMediaSniffer.formatPrimaryVideoCodecDisplay(codecs) != null
            val hasAudio = PageMediaSniffer.formatPrimaryAudioCodecDisplay(codecs) != null
            return !hasVideo && hasAudio
        }

        internal fun computeExactByteRangeSize(media: HlsMediaPlaylist): Long {
            if (media.segments.isEmpty()) return -1L
            var total = 0L
            for (seg in media.segments) {
                val len = seg.byteRangeLength ?: return -1L
                if (len <= 0L) return -1L
                total += len
            }
            val initLen = media.segments.firstOrNull()?.initMap?.byteRangeLength
            if (initLen != null && initLen > 0L) {
                total += initLen
            }
            return total.takeIf { it > 0L } ?: -1L
        }

        private fun containerFamilyForVariant(variant: HlsVariant): String =
            if (MediaRemuxPreflight.shouldUseWebmContainer(url = variant.url, videoCodec = variant.codecs.orEmpty())) {
                "webm"
            } else {
                "mp4"
            }

        fun extractMasterQualityOptions(
            master: HlsMasterPlaylist,
            durationSeconds: Double = 0.0,
            isLive: Boolean = false,
            exactBytesByVariantUrl: Map<String, Long> = emptyMap()
        ): List<StreamQualityOption> {
            val options = mutableListOf<StreamQualityOption>()
            val audioOnlyVariants = master.variants.filter { isAudioOnlyVariant(it) }
                .sortedByDescending { it.averageBandwidth.takeIf { avg -> avg > 0L } ?: it.bandwidth }
            val videoVariants = master.variants.filterNot { isAudioOnlyVariant(it) }
            val sortedVariants = videoVariants.sortedWith(
                compareByDescending<HlsVariant> { it.height }
                    .thenByDescending { isMp4CompatibleVariant(it) }
                    .thenByDescending { videoCodecReliabilityRank(it.codecs) }
                    .thenByDescending { it.width }
                    .thenByDescending { it.frameRate }
                    .thenByDescending { it.bandwidth }
            )
            val seenKeys = HashSet<String>()
            sortedVariants.forEachIndexed { idx, variant ->
                val primaryLabel = when {
                    variant.height > 0 || variant.width > 0 ->
                        PageMediaSniffer.formatQualityBucketLabel(variant.width, variant.height)?.takeIf { it.isNotBlank() }
                            ?: if (variant.height > 0) "${variant.height}p" else "Stream ${idx + 1}"
                    variant.bandwidth > 0L -> "${(variant.bandwidth / 1000L).coerceAtLeast(1L)} kbps"
                    else -> "Stream ${idx + 1}"
                }
                val containerFamily = containerFamilyForVariant(variant)
                val dedupKey = if (variant.height == 0 && variant.bandwidth == 0L) {
                    "$primaryLabel|$containerFamily|${variant.url}"
                } else {
                    "$primaryLabel|$containerFamily"
                }
                if (seenKeys.add(dedupKey)) {
                    val effectiveBw = variant.averageBandwidth.takeIf { it > 0L } ?: variant.bandwidth
                    val bwSub = if (effectiveBw > 0L) {
                        PageMediaSniffer.formatBitrateDisplay(effectiveBw).orEmpty()
                    } else ""
                    val audioOptions = collectAudioOptions(master, variant.audioGroupId)
                    val defaultAudioOpt = audioOptions.firstOrNull { it.isDefault } ?: audioOptions.firstOrNull()
                    val audioLabel = defaultAudioOpt?.label ?: "Default"
                    val videoOnlyHasSeparateAudio = !variantHasEmbeddedAudio(variant.codecs) && defaultAudioOpt != null
                    val sepAudioBw = if (videoOnlyHasSeparateAudio) {
                        defaultAudioOpt?.bitrateBps?.takeIf { it > 0L } ?: 128_000L
                    } else 0L
                    val exactBytes = exactBytesByVariantUrl[variant.url]?.takeIf { it > 0L && !videoOnlyHasSeparateAudio }
                    val estBytes = exactBytes ?: if (!isLive && durationSeconds > 0.0 && effectiveBw > 0L) {
                        (((effectiveBw + sepAudioBw).toDouble() / 8.0) * durationSeconds).toLong().coerceAtLeast(1024L)
                    } else -1L
                    val videoCodecLabel = PageMediaSniffer.formatPrimaryVideoCodecDisplay(variant.codecs).orEmpty()
                    val resolvedCodec = videoCodecLabel.ifBlank { PageMediaSniffer.formatCodecDisplay(variant.codecs).orEmpty() }
                    options += StreamQualityOption(
                        id = "hls_${variant.height}_${variant.bandwidth}_$idx",
                        label = primaryLabel,
                        subtitle = bwSub,
                        height = variant.height,
                        bandwidth = variant.bandwidth,
                        isAudioOnly = false,
                        variantUrl = variant.url,
                        audioLabel = audioLabel,
                        estimatedBytes = estBytes,
                        audioOptions = audioOptions,
                        selectedAudioOption = defaultAudioOpt,
                        codecLabel = resolvedCodec,
                        channelsLabel = defaultAudioOpt?.channelsLabel.orEmpty(),
                        frameRate = variant.frameRate,
                        durationSeconds = if (!isLive) durationSeconds else 0.0,
                        isLive = isLive,
                        isEstimatedSize = exactBytes == null
                    )
                }
            }
            val audioOnlyOptions = collectAudioOptions(master, null)
            val defaultAudioOpt = audioOnlyOptions.firstOrNull { it.isDefault } ?: audioOnlyOptions.firstOrNull()
            val bestAudioOnlyVariant = audioOnlyVariants.firstOrNull()
            val hasAudioTrack = audioOnlyOptions.any { !it.renditionUrl.isNullOrBlank() } ||
                bestAudioOnlyVariant != null ||
                videoVariants.isNotEmpty()
            if (hasAudioTrack) {
                val audioLabel = defaultAudioOpt?.label ?: "Default"
                val defaultRendition = master.mediaRenditions.firstOrNull {
                    it.type == "AUDIO" && (it.uri != null && it.uri == defaultAudioOpt?.renditionUrl)
                } ?: master.mediaRenditions.firstOrNull { it.type == "AUDIO" && it.isDefault }
                    ?: master.mediaRenditions.firstOrNull { it.type == "AUDIO" }
                val variantAudioBw = bestAudioOnlyVariant?.let {
                    it.averageBandwidth.takeIf { avg -> avg > 0L } ?: it.bandwidth
                }?.takeIf { it > 0L } ?: 0L
                val audioBps = variantAudioBw.takeIf { it > 0L }
                    ?: defaultAudioOpt?.bitrateBps?.takeIf { it > 0L }
                    ?: PageMediaSniffer.estimateAudioBitrateFromHints(
                        defaultRendition?.codecs ?: bestAudioOnlyVariant?.codecs,
                        defaultRendition?.channels
                    )
                val exactAudioBytes = bestAudioOnlyVariant?.url?.let { exactBytesByVariantUrl[it] }?.takeIf { it > 0L }
                val estAudioBytes = exactAudioBytes ?: if (!isLive && durationSeconds > 0.0) {
                    ((audioBps.toDouble() / 8.0) * durationSeconds).toLong().coerceAtLeast(1024L)
                } else -1L
                val audioCodec = defaultAudioOpt?.codecLabel?.takeIf { it.isNotBlank() }
                    ?: PageMediaSniffer.formatPrimaryAudioCodecDisplay(defaultRendition?.codecs ?: bestAudioOnlyVariant?.codecs).orEmpty()
                val audioChannels = defaultAudioOpt?.channelsLabel?.takeIf { it.isNotBlank() }
                    ?: PageMediaSniffer.formatAudioChannels(defaultRendition?.channels).orEmpty()
                val audioExtFallback = if (MediaRemuxPreflight.isWebmCodec(audioCodec)) ".webm" else ".m4a"
                val audioSub = listOfNotNull(
                    audioCodec.takeIf { it.isNotBlank() },
                    audioChannels.takeIf { it.isNotBlank() },
                    if (audioBps > 0L && (audioCodec.isNotBlank() || audioChannels.isNotBlank())) {
                        PageMediaSniffer.formatBitrateDisplay(audioBps)?.takeIf { it.isNotBlank() }
                    } else null
                ).joinToString(" • ").ifBlank { audioExtFallback }
                options += StreamQualityOption(
                    id = "audio_only",
                    label = "Audio Only",
                    subtitle = audioSub,
                    height = 0,
                    bandwidth = audioBps,
                    isAudioOnly = true,
                    variantUrl = bestAudioOnlyVariant?.url,
                    audioLabel = audioLabel,
                    estimatedBytes = estAudioBytes,
                    audioOptions = audioOnlyOptions,
                    selectedAudioOption = defaultAudioOpt,
                    codecLabel = audioCodec,
                    channelsLabel = audioChannels,
                    durationSeconds = if (!isLive) durationSeconds else 0.0,
                    isLive = isLive,
                    isEstimatedSize = exactAudioBytes == null
                )
            }
            return options
        }

        fun selectAudioRenditionUri(
            master: HlsMasterPlaylist,
            variant: HlsVariant,
            preferredAudioUrl: String? = null,
            preferredAudioLanguage: String? = null
        ): String? {
            val allUriAudio = master.mediaRenditions.filter {
                it.type == "AUDIO" && !it.uri.isNullOrBlank()
            }
            val targetUrl = preferredAudioUrl?.trim()?.takeIf { it.isNotBlank() }
            if (targetUrl != null) {
                allUriAudio.firstOrNull { it.uri == targetUrl }?.uri?.let { return it }
            }
            val groupId = variant.audioGroupId?.takeIf { it.isNotBlank() }
            val candidates = if (groupId != null) {
                allUriAudio.filter { it.groupId == groupId }
            } else {
                emptyList()
            }
            val preferred = findPreferredAudioRendition(
                candidates = candidates.ifEmpty { allUriAudio },
                preferredAudioUrl = targetUrl,
                preferredAudioLanguage = preferredAudioLanguage
            )
            if (preferred?.uri != null && (candidates.isEmpty() || preferred.groupId == groupId)) {
                return preferred.uri
            }
            if (groupId == null) return null
            return (candidates.firstOrNull { it.isDefault }
                ?: candidates.firstOrNull { it.isAutoSelect }
                ?: candidates.firstOrNull())?.uri
        }

        fun buildHlsIv(ivHex: String?, sequenceNumber: Long): ByteArray {
            if (!ivHex.isNullOrBlank()) {
                val stripped = ivHex.trim().removePrefix("0x").removePrefix("0X")
                val bigInt = runCatching { BigInteger(stripped, 16) }.getOrNull()
                if (bigInt != null) {
                    val raw = bigInt.toByteArray()
                    val out = ByteArray(16)
                    val copyLen = minOf(raw.size, 16)
                    System.arraycopy(raw, raw.size - copyLen, out, 16 - copyLen, copyLen)
                    return out
                }
            }
            val out = ByteArray(16)
            var seq = sequenceNumber
            for (i in 15 downTo 8) {
                out[i] = (seq and 0xFFL).toByte()
                seq = seq ushr 8
            }
            return out
        }

        fun decryptAes128Cbc(encrypted: ByteArray, keyBytes: ByteArray, ivBytes: ByteArray): ByteArray =
            Aes128.decrypt(encrypted, keyBytes, ivBytes)

        fun findMpegTsSyncOffset(bytes: ByteArray, length: Int = bytes.size): Int {
            if (length < 16) return -1
            if (bytes[0] == 0x47.toByte() && (length < 189 || bytes[188] == 0x47.toByte())) {
                return 0
            }
            if (length < 190) return -1
            val scanLimit = minOf(length - 189, 65536)
            for (offset in 0..scanLimit) {
                if (bytes[offset] == 0x47.toByte() && bytes[offset + 188] == 0x47.toByte()) {
                    val doubleCheckOk = (offset + 376 >= length) || bytes[offset + 376] == 0x47.toByte()
                    if (doubleCheckOk) {
                        return offset
                    }
                }
            }
            return -1
        }

        fun looksLikeMpegTsBytes(bytes: ByteArray, length: Int = bytes.size): Boolean =
            findMpegTsSyncOffset(bytes, length) >= 0

        /**
         * Anime CDNs frequently disguise MPEG-TS segments with .png/.jpg/.gif/.html/.ico headers
         * prepended before the first 0x47 MPEG-TS sync byte. Detect and strip fake headers safely.
         */
        fun normalizeSegmentPayload(bytes: ByteArray): ByteArray {
            if (bytes.size < 16) return bytes
            if (startsWithIsoBmffBytes(bytes)) return bytes
            val syncOffset = findMpegTsSyncOffset(bytes, bytes.size)
            return if (syncOffset > 0) {
                bytes.copyOfRange(syncOffset, bytes.size)
            } else {
                bytes
            }
        }

        fun startsWithIsoBmffBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
            if (length < 8) return false
            val boxType = String(bytes, 4, 4, Charsets.US_ASCII)
            return boxType in ISO_BMFF_BOX_TYPES
        }

        fun startsWithIsoBmffBox(file: File): Boolean {
            if (!file.exists() || file.length() < 8L) return false
            val buf = ByteArray(8)
            val read = runCatching {
                file.inputStream().use { it.read(buf) }
            }.getOrDefault(0)
            return read >= 8 && startsWithIsoBmffBytes(buf, read)
        }

        private fun deriveOriginHeader(url: String?): String? {
            val httpUrl = url?.trim()?.toHttpUrlOrNull() ?: return null
            val portSuffix = if ((httpUrl.scheme == "http" && httpUrl.port != 80) ||
                (httpUrl.scheme == "https" && httpUrl.port != 443)
            ) {
                ":${httpUrl.port}"
            } else {
                ""
            }
            return "${httpUrl.scheme}://${httpUrl.host}$portSuffix"
        }
    }
}
