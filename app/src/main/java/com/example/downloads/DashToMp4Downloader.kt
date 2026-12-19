package com.example.downloads

import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.example.model.StreamQualityOption
import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil

data class DashTimelineEntry(
    val number: Long,
    val time: Long
)

data class DashSegmentRef(
    val url: String,
    val byteRangeStart: Long? = null,
    val byteRangeEnd: Long? = null
)

data class DashRepresentationTrack(
    val id: String,
    val kind: String, // "video" or "audio"
    val mimeType: String,
    val codecs: String?,
    val width: Int,
    val height: Int,
    val bandwidth: Long,
    val isDrmProtected: Boolean,
    val initSegment: DashSegmentRef?,
    val segments: List<DashSegmentRef>
)

data class ParsedDashMpd(
    val baseUrl: String,
    val durationSeconds: Double,
    val videoTracks: List<DashRepresentationTrack>,
    val audioTracks: List<DashRepresentationTrack>
)

class DashToMp4Downloader(
    private val httpClient: OkHttpClient,
    private val muxerEngine: HlsMp4MuxerEngine = AndroidMediaMuxerEngine,
    private val cookieProvider: (String) -> String? = { url ->
        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
    },
    private val maxConcurrentSegments: Int = 4
) {

    suspend fun probeDashQualities(
        mpdUrl: String,
        userAgent: String,
        referer: String?
    ): List<StreamQualityOption> = withContext(Dispatchers.IO) {
        runCatching {
            val (finalUrl, raw) = fetchBytesWithFinalUrl(
                url = mpdUrl,
                userAgent = userAgent,
                referer = referer,
                rangeStart = null,
                rangeEnd = null,
                isStillActive = { true },
                registerCall = {},
                unregisterCall = {},
                onThrottleBytes = null
            )
            val parsed = parseMpd(finalUrl, raw.toString(Charsets.UTF_8))
            extractDashQualityOptions(parsed)
        }.getOrDefault(emptyList())
    }

    suspend fun downloadAndConvertToMp4(
        mpdUrl: String,
        initialManifestBody: String? = null,
        userAgent: String,
        referer: String?,
        workDir: File,
        outputPartMp4File: File,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        preferredVideoTrackId: String? = null,
        audioOnly: Boolean = false,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
    ): HlsToMp4Downloader.ConversionResult = withContext(Dispatchers.IO) {
        if (!workDir.exists()) workDir.mkdirs()

        val (effectiveUrl, bodyText) = if (!initialManifestBody.isNullOrBlank()) {
            mpdUrl to initialManifestBody
        } else {
            val (finalUrl, raw) = fetchBytesWithFinalUrl(
                url = mpdUrl,
                userAgent = userAgent,
                referer = referer,
                rangeStart = null,
                rangeEnd = null,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall,
                onThrottleBytes = null
            )
            finalUrl to raw.toString(Charsets.UTF_8)
        }

        val parsed = parseMpd(effectiveUrl, bodyText)
        val bestVideo = if (audioOnly) {
            null
        } else {
            preferredVideoTrackId?.let { targetId ->
                parsed.videoTracks.firstOrNull { !it.isDrmProtected && it.id == targetId }
            } ?: pickBestVideoTrack(parsed.videoTracks)
        }
        val bestAudio = pickBestAudioTrack(parsed.audioTracks)

        if (bestVideo == null && bestAudio == null) {
            val hasDrm = (parsed.videoTracks + parsed.audioTracks).any { it.isDrmProtected }
            if (hasDrm) {
                throw HlsConversionException("DRM-protected DASH stream cannot be converted to MP4")
            }
            throw HlsConversionException("No playable video or audio tracks found in DASH manifest")
        }

        if ((bestVideo?.isDrmProtected == true) || (bestVideo == null && bestAudio?.isDrmProtected == true)) {
            throw HlsConversionException("DRM-protected DASH stream cannot be converted to MP4")
        }

        val safeAudio = bestAudio?.takeUnless { it.isDrmProtected }
        val totalSegments = (bestVideo?.segments?.size ?: 0) + (safeAudio?.segments?.size ?: 0) +
            (if (bestVideo?.initSegment != null) 1 else 0) +
            (if (safeAudio?.initSegment != null) 1 else 0)

        if (totalSegments <= 0) {
            throw HlsConversionException("DASH manifest contains no media segments")
        }

        val completedUnits = AtomicInteger(0)
        val downloadedBytes = AtomicLong(0L)
        val lastReportTimeMs = AtomicLong(0L)

        suspend fun reportProgress(force: Boolean = false) {
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
            val done = completedUnits.get()
            val bytes = downloadedBytes.get().coerceAtLeast(0L)
            val now = System.currentTimeMillis()
            val prev = lastReportTimeMs.get()
            if (!force && now - prev < 250L) return
            if (force || lastReportTimeMs.compareAndSet(prev, now)) {
                val estimatedTotal = if (done > 0 && totalSegments > done) {
                    (bytes.toDouble() / done.toDouble() * totalSegments).toLong().coerceAtLeast(bytes + 1024L)
                } else {
                    maxOf(bytes, 1L)
                }
                onProgress(bytes, estimatedTotal)
            }
        }

        suspend fun downloadTrackFile(prefix: String, track: DashRepresentationTrack, markAudioOnly: Boolean): HlsTrackRun {
            val initBytes = track.initSegment?.let { initRef ->
                val data = fetchBytesWithFinalUrl(
                    url = initRef.url,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = initRef.byteRangeStart,
                    rangeEnd = initRef.byteRangeEnd,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall,
                    onThrottleBytes = onThrottleBytes
                ).second
                downloadedBytes.addAndGet(data.size.toLong())
                completedUnits.incrementAndGet()
                reportProgress()
                data
            }

            val segFiles = Array(track.segments.size) { idx ->
                File(workDir, "${prefix}_seg_$idx.bin")
            }
            val semaphore = Semaphore(maxConcurrentSegments.coerceIn(1, 6))
            coroutineScope {
                track.segments.mapIndexed { idx, segRef ->
                    async(Dispatchers.IO) {
                        semaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                            val target = segFiles[idx]
                            if (target.exists() && target.length() > 0L) {
                                downloadedBytes.addAndGet(target.length())
                                completedUnits.incrementAndGet()
                                reportProgress(completedUnits.get() == totalSegments)
                                return@withPermit
                            }
                            val data = fetchBytesWithFinalUrl(
                                url = segRef.url,
                                userAgent = userAgent,
                                referer = referer,
                                rangeStart = segRef.byteRangeStart,
                                rangeEnd = segRef.byteRangeEnd,
                                isStillActive = isStillActive,
                                registerCall = registerCall,
                                unregisterCall = unregisterCall,
                                onThrottleBytes = onThrottleBytes
                            ).second
                            val tmp = File(workDir, "${prefix}_seg_$idx.tmp")
                            tmp.writeBytes(data)
                            if (target.exists()) target.delete()
                            if (!tmp.renameTo(target)) {
                                target.writeBytes(data)
                                tmp.delete()
                            }
                            downloadedBytes.addAndGet(data.size.toLong())
                            completedUnits.incrementAndGet()
                            reportProgress(completedUnits.get() == totalSegments)
                        }
                    }
                }.awaitAll()
            }

            val runFile = File(workDir, "${prefix}_run_0.mp4")
            FileOutputStream(runFile, false).use { out ->
                if (initBytes != null) {
                    out.write(initBytes)
                }
                for (segFile in segFiles) {
                    segFile.inputStream().use { input -> input.copyTo(out) }
                    runCatching { segFile.delete() }
                }
                out.flush()
            }
            return HlsTrackRun(file = runFile, isFmp4 = true, audioOnly = markAudioOnly)
        }

        val videoRuns = if (bestVideo != null) {
            listOf(downloadTrackFile("dash_video", bestVideo, markAudioOnly = false))
        } else {
            emptyList()
        }
        val audioRuns = if (safeAudio != null) {
            listOf(downloadTrackFile("dash_audio", safeAudio, markAudioOnly = audioOnly))
        } else {
            emptyList()
        }

        currentCoroutineContext().ensureActive()
        if (!isStillActive()) throw CancellationException("Download paused or cancelled")

        val finalDownloaded = downloadedBytes.get().coerceAtLeast(1L)
        onProgress(finalDownloaded, (finalDownloaded * 1.03).toLong())

        muxerEngine.muxRunsToMp4(
            videoRuns = videoRuns,
            audioRuns = audioRuns,
            outputMp4File = outputPartMp4File,
            onProgress = { _ -> }
        )

        val finalSize = outputPartMp4File.length().coerceAtLeast(1L)
        if (!outputPartMp4File.exists() || finalSize <= 0L) {
            throw HlsConversionException("Converted MP4 file is empty")
        }

        HlsToMp4Downloader.ConversionResult(
            outputFile = outputPartMp4File,
            outputBytes = finalSize,
            segmentCount = totalSegments
        )
    }

    private suspend fun fetchBytesWithFinalUrl(
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long?,
        rangeEnd: Long?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        onThrottleBytes: (suspend (Int) -> Unit)? = null
    ): Pair<String, ByteArray> {
        var lastError: Throwable? = null
        for (attempt in 0..1) {
            currentCoroutineContext().ensureActive()
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")

            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent.ifBlank { DEFAULT_UA })
                .header("Accept", "*/*")
            if (!referer.isNullOrBlank()) {
                builder.header("Referer", referer)
                deriveOriginHeader(referer)?.let { origin ->
                    builder.header("Origin", origin)
                }
            }
            val cookies = cookieProvider(url)
            if (!cookies.isNullOrBlank()) {
                builder.header("Cookie", cookies)
            }
            if (rangeStart != null && rangeEnd != null && rangeEnd >= rangeStart) {
                builder.header("Range", "bytes=$rangeStart-$rangeEnd")
            }

            val call = httpClient.newCall(builder.build())
            registerCall(call)
            val job = currentCoroutineContext()[kotlinx.coroutines.Job]
            val watcher = job?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { call.cancel() }
            }
            var response: Response? = null
            try {
                response = call.execute()
                if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                if (!response.isSuccessful && response.code != 206) {
                    val msg = when (response.code) {
                        401, 403 -> "Access denied (HTTP ${response.code})"
                        404 -> "DASH segment not found (HTTP 404)"
                        else -> "HTTP ${response.code}"
                    }
                    throw IOException(msg)
                }
                val body = response.body ?: throw IOException("Empty DASH response")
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
                if (attempt == 1 || !isStillActive()) throw t
            } finally {
                watcher?.dispose()
                unregisterCall(call)
                runCatching { response?.close() }
            }
        }
        throw lastError ?: IOException("DASH download failed")
    }

    companion object {
        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val ISO_DURATION_REGEX =
            Regex("""^P(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?$""", RegexOption.IGNORE_CASE)
        private val DASH_TOKEN_REGEX = Regex("""\$([A-Za-z]+)(?:%0(\d+)d)?\$""")

        fun isDashManifestBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
            if (length <= 0) return false
            val slice = String(bytes, 0, minOf(length, 512), Charsets.UTF_8)
            return isDashManifestContent(slice)
        }

        fun isDashManifestContent(textOrPrefix: String?): Boolean {
            val cleaned = textOrPrefix?.trimStart('\uFEFF', ' ', '\t', '\r', '\n').orEmpty()
            if (cleaned.startsWith("<MPD", ignoreCase = true)) return true
            return cleaned.startsWith("<?xml", ignoreCase = true) &&
                cleaned.contains("<MPD", ignoreCase = true)
        }

        fun parseIsoDurationSeconds(raw: String?): Double {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return 0.0
            val m = ISO_DURATION_REGEX.find(clean) ?: return 0.0
            val days = m.groupValues[3].toDoubleOrNull() ?: 0.0
            val hours = m.groupValues[4].toDoubleOrNull() ?: 0.0
            val minutes = m.groupValues[5].toDoubleOrNull() ?: 0.0
            val seconds = m.groupValues[6].toDoubleOrNull() ?: 0.0
            return days * 86400.0 + hours * 3600.0 + minutes * 60.0 + seconds
        }

        private fun resolveUrl(base: String, ref: String): String {
            val cleanRef = ref.trim().replace("&amp;", "&")
            if (cleanRef.isEmpty()) return base
            return base.toHttpUrlOrNull()?.resolve(cleanRef)?.toString() ?: cleanRef
        }

        private fun parseRangePair(rangeAttr: String?): Pair<Long, Long>? {
            val clean = rangeAttr?.trim().orEmpty()
            if (!clean.contains('-')) return null
            val start = clean.substringBefore('-').trim().toLongOrNull() ?: return null
            val end = clean.substringAfter('-').trim().toLongOrNull() ?: return null
            return if (start >= 0L && end >= start) start to end else null
        }

        fun formatDashTemplate(
            template: String,
            repId: String,
            bandwidth: Long,
            number: Long,
            time: Long
        ): String {
            val sb = StringBuilder()
            var idx = 0
            while (idx < template.length) {
                val ch = template[idx]
                if (ch == '$') {
                    if (idx + 1 < template.length && template[idx + 1] == '$') {
                        sb.append('$')
                        idx += 2
                        continue
                    }
                    val match = DASH_TOKEN_REGEX.find(template, idx)
                    if (match != null && match.range.first == idx) {
                        val token = match.groupValues[1]
                        val width = match.groupValues[2].toIntOrNull()
                        val replacement = when (token) {
                            "RepresentationID" -> repId
                            "Bandwidth" -> formatNumberToken(bandwidth, width)
                            "Number" -> formatNumberToken(number, width)
                            "Time" -> formatNumberToken(time, width)
                            else -> match.value
                        }
                        sb.append(replacement)
                        idx = match.range.last + 1
                        continue
                    }
                }
                sb.append(ch)
                idx++
            }
            return sb.toString()
        }

        private fun formatNumberToken(value: Long, zeroPadWidth: Int?): String {
            val s = value.toString()
            return if (zeroPadWidth != null && zeroPadWidth > s.length) {
                s.padStart(zeroPadWidth, '0')
            } else {
                s
            }
        }

        private data class MutableSegmentTemplate(
            var initialization: String? = null,
            var media: String? = null,
            var timescale: Long = 1L,
            var duration: Long = 0L,
            var startNumber: Long = 1L,
            val timeline: MutableList<Triple<Long?, Long, Long>> = mutableListOf() // (t, d, r)
        )

        private data class MutableSegmentList(
            var initUrl: String? = null,
            var initRange: String? = null,
            val mediaUrls: MutableList<Pair<String, String?>> = mutableListOf()
        )

        private data class MutableRepBuilder(
            var id: String = "",
            var bandwidth: Long = 0L,
            var width: Int = 0,
            var height: Int = 0,
            var codecs: String? = null,
            var mimeType: String? = null,
            var baseUrl: String? = null,
            var hasDrm: Boolean = false,
            var segmentTemplate: MutableSegmentTemplate? = null,
            var segmentList: MutableSegmentList? = null
        )

        fun parseMpd(mpdUrl: String, xmlBody: String): ParsedDashMpd {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xmlBody.trimStart('\uFEFF')))

            var mpdBaseUrl = mpdUrl
            var durationSeconds = 0.0
            var periodBaseUrl: String? = null
            var periodDurationSec = 0.0

            var inPeriod = false
            var periodCaptured = false
            var inAdaptationSet = false
            var inRepresentation = false

            var adaptContentType: String? = null
            var adaptMimeType: String? = null
            var adaptCodecs: String? = null
            var adaptBaseUrl: String? = null
            var adaptHasDrm = false
            var adaptSegTemplate: MutableSegmentTemplate? = null
            var adaptSegList: MutableSegmentList? = null

            var currentRep: MutableRepBuilder? = null
            var activeTemplateTarget: MutableSegmentTemplate? = null
            var activeListTarget: MutableSegmentList? = null

            val videoTracks = mutableListOf<DashRepresentationTrack>()
            val audioTracks = mutableListOf<DashRepresentationTrack>()

            fun buildTrackFromRep(rep: MutableRepBuilder): DashRepresentationTrack? {
                val effectiveMime = (rep.mimeType ?: adaptMimeType).orEmpty().lowercase(Locale.US)
                val effectiveContentType = adaptContentType.orEmpty().lowercase(Locale.US)
                val kind = when {
                    effectiveContentType == "video" || effectiveMime.startsWith("video/") -> "video"
                    effectiveContentType == "audio" || effectiveMime.startsWith("audio/") -> "audio"
                    else -> return null
                }
                val repBase = rep.baseUrl ?: adaptBaseUrl ?: periodBaseUrl ?: mpdBaseUrl
                val codecs = rep.codecs ?: adaptCodecs
                val isDrm = rep.hasDrm || adaptHasDrm

                val tpl = rep.segmentTemplate ?: adaptSegTemplate
                val list = rep.segmentList ?: adaptSegList

                var initRef: DashSegmentRef? = null
                val segRefs = mutableListOf<DashSegmentRef>()

                if (tpl != null && !tpl.media.isNullOrBlank()) {
                    if (!tpl.initialization.isNullOrBlank()) {
                        val initRel = formatDashTemplate(tpl.initialization!!, rep.id, rep.bandwidth, tpl.startNumber, 0L)
                        initRef = DashSegmentRef(resolveUrl(repBase, initRel))
                    }
                    val entries = mutableListOf<DashTimelineEntry>()
                    if (tpl.timeline.isNotEmpty()) {
                        var currentNum = tpl.startNumber
                        var currentTime = 0L
                        for ((explicitT, d, r) in tpl.timeline) {
                            if (explicitT != null) currentTime = explicitT
                            val repeats = when {
                                r >= 0L -> r
                                d > 0L && periodDurationSec > 0.0 ->
                                    ((periodDurationSec * tpl.timescale - currentTime) / d.toDouble()).toLong().coerceAtLeast(0L)
                                else -> 0L
                            }.coerceAtMost(5000L)
                            for (k in 0L..repeats) {
                                entries += DashTimelineEntry(currentNum++, currentTime)
                                currentTime += d
                            }
                        }
                    } else if (tpl.duration > 0L) {
                        val totalDur = if (periodDurationSec > 0.0) periodDurationSec else durationSeconds
                        val segSec = tpl.duration.toDouble() / tpl.timescale.coerceAtLeast(1L).toDouble()
                        val count = if (totalDur > 0.0 && segSec > 0.0) {
                            ceil(totalDur / segSec).toInt().coerceIn(1, 5000)
                        } else {
                            1
                        }
                        var currentNum = tpl.startNumber
                        var currentTime = 0L
                        for (i in 0 until count) {
                            entries += DashTimelineEntry(currentNum++, currentTime)
                            currentTime += tpl.duration
                        }
                    }
                    for (entry in entries) {
                        val rel = formatDashTemplate(tpl.media!!, rep.id, rep.bandwidth, entry.number, entry.time)
                        segRefs += DashSegmentRef(resolveUrl(repBase, rel))
                    }
                } else if (list != null && list.mediaUrls.isNotEmpty()) {
                    if (!list.initUrl.isNullOrBlank()) {
                        val r = parseRangePair(list.initRange)
                        initRef = DashSegmentRef(resolveUrl(repBase, list.initUrl!!), r?.first, r?.second)
                    }
                    for ((mUrl, mRange) in list.mediaUrls) {
                        val r = parseRangePair(mRange)
                        segRefs += DashSegmentRef(resolveUrl(repBase, mUrl), r?.first, r?.second)
                    }
                } else if (!rep.baseUrl.isNullOrBlank() || !adaptBaseUrl.isNullOrBlank()) {
                    segRefs += DashSegmentRef(repBase)
                }

                if (segRefs.isEmpty()) return null
                return DashRepresentationTrack(
                    id = rep.id.ifBlank { "rep_${rep.bandwidth}" },
                    kind = kind,
                    mimeType = effectiveMime,
                    codecs = codecs,
                    width = rep.width,
                    height = rep.height,
                    bandwidth = rep.bandwidth,
                    isDrmProtected = isDrm,
                    initSegment = initRef,
                    segments = segRefs
                )
            }

            var eventType = parser.eventType
            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        val name = parser.name.substringAfter(':')
                        when {
                            name.equals("MPD", ignoreCase = true) -> {
                                durationSeconds = parseIsoDurationSeconds(
                                    parser.getAttributeValue(null, "mediaPresentationDuration")
                                )
                            }
                            name.equals("Period", ignoreCase = true) && !periodCaptured -> {
                                inPeriod = true
                                periodBaseUrl = mpdBaseUrl
                                periodDurationSec = parseIsoDurationSeconds(
                                    parser.getAttributeValue(null, "duration")
                                ).takeIf { it > 0.0 } ?: durationSeconds
                            }
                            inPeriod && name.equals("AdaptationSet", ignoreCase = true) -> {
                                inAdaptationSet = true
                                adaptContentType = parser.getAttributeValue(null, "contentType")
                                adaptMimeType = parser.getAttributeValue(null, "mimeType")
                                adaptCodecs = parser.getAttributeValue(null, "codecs")
                                adaptBaseUrl = periodBaseUrl ?: mpdBaseUrl
                                adaptHasDrm = false
                                adaptSegTemplate = null
                                adaptSegList = null
                            }
                            inAdaptationSet && name.equals("Representation", ignoreCase = true) -> {
                                inRepresentation = true
                                currentRep = MutableRepBuilder(
                                    id = parser.getAttributeValue(null, "id").orEmpty(),
                                    bandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L,
                                    width = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0,
                                    height = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0,
                                    codecs = parser.getAttributeValue(null, "codecs"),
                                    mimeType = parser.getAttributeValue(null, "mimeType")
                                )
                            }
                            name.equals("ContentProtection", ignoreCase = true) -> {
                                val scheme = parser.getAttributeValue(null, "schemeIdUri").orEmpty().lowercase(Locale.US)
                                val valAttr = parser.getAttributeValue(null, "value").orEmpty().lowercase(Locale.US)
                                val isActualDrm = scheme.contains("edef8ba9") || // Widevine
                                    scheme.contains("9a04f079") || // PlayReady
                                    scheme.contains("e2719d58") || // ClearKey
                                    scheme.contains("mp4protection") ||
                                    valAttr.contains("cenc") ||
                                    valAttr.contains("cbcs")
                                if (isActualDrm || scheme.isNotBlank()) {
                                    if (inRepresentation) currentRep?.hasDrm = true
                                    else if (inAdaptationSet) adaptHasDrm = true
                                }
                            }
                            name.equals("BaseURL", ignoreCase = true) -> {
                                val text = runCatching { parser.nextText() }.getOrNull()?.trim().orEmpty()
                                if (text.isNotEmpty()) {
                                    when {
                                        inRepresentation && currentRep != null -> {
                                            val parentBase = adaptBaseUrl ?: periodBaseUrl ?: mpdBaseUrl
                                            currentRep.baseUrl = resolveUrl(parentBase, text)
                                        }
                                        inAdaptationSet -> {
                                            val parentBase = periodBaseUrl ?: mpdBaseUrl
                                            adaptBaseUrl = resolveUrl(parentBase, text)
                                        }
                                        inPeriod -> {
                                            periodBaseUrl = resolveUrl(mpdBaseUrl, text)
                                        }
                                        else -> {
                                            mpdBaseUrl = resolveUrl(mpdBaseUrl, text)
                                        }
                                    }
                                }
                            }
                            name.equals("SegmentTemplate", ignoreCase = true) -> {
                                val tpl = MutableSegmentTemplate(
                                    initialization = parser.getAttributeValue(null, "initialization"),
                                    media = parser.getAttributeValue(null, "media"),
                                    timescale = parser.getAttributeValue(null, "timescale")?.toLongOrNull() ?: 1L,
                                    duration = parser.getAttributeValue(null, "duration")?.toLongOrNull() ?: 0L,
                                    startNumber = parser.getAttributeValue(null, "startNumber")?.toLongOrNull() ?: 1L
                                )
                                activeTemplateTarget = tpl
                                if (inRepresentation) currentRep?.segmentTemplate = tpl
                                else if (inAdaptationSet) adaptSegTemplate = tpl
                            }
                            name.equals("S", ignoreCase = true) && activeTemplateTarget != null -> {
                                val t = parser.getAttributeValue(null, "t")?.toLongOrNull()
                                val d = parser.getAttributeValue(null, "d")?.toLongOrNull() ?: 0L
                                val r = parser.getAttributeValue(null, "r")?.toLongOrNull() ?: 0L
                                if (d > 0L) {
                                    activeTemplateTarget!!.timeline += Triple(t, d, r)
                                }
                            }
                            name.equals("SegmentList", ignoreCase = true) -> {
                                val list = MutableSegmentList()
                                activeListTarget = list
                                if (inRepresentation) currentRep?.segmentList = list
                                else if (inAdaptationSet) adaptSegList = list
                            }
                            name.equals("Initialization", ignoreCase = true) && activeListTarget != null -> {
                                activeListTarget!!.initUrl = parser.getAttributeValue(null, "sourceURL")
                                activeListTarget!!.initRange = parser.getAttributeValue(null, "range")
                            }
                            name.equals("SegmentURL", ignoreCase = true) && activeListTarget != null -> {
                                val media = parser.getAttributeValue(null, "media")
                                val range = parser.getAttributeValue(null, "mediaRange")
                                if (!media.isNullOrBlank()) {
                                    activeListTarget!!.mediaUrls += media to range
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val name = parser.name.substringAfter(':')
                        when {
                            name.equals("SegmentTemplate", ignoreCase = true) -> activeTemplateTarget = null
                            name.equals("SegmentList", ignoreCase = true) -> activeListTarget = null
                            name.equals("Representation", ignoreCase = true) -> {
                                currentRep?.let { rep ->
                                    buildTrackFromRep(rep)?.let { built ->
                                        if (built.kind == "video") videoTracks += built
                                        else if (built.kind == "audio") audioTracks += built
                                    }
                                }
                                currentRep = null
                                inRepresentation = false
                            }
                            name.equals("AdaptationSet", ignoreCase = true) -> {
                                inAdaptationSet = false
                                adaptContentType = null
                                adaptMimeType = null
                                adaptCodecs = null
                                adaptBaseUrl = null
                                adaptHasDrm = false
                                adaptSegTemplate = null
                                adaptSegList = null
                            }
                            name.equals("Period", ignoreCase = true) && inPeriod -> {
                                inPeriod = false
                                periodCaptured = true
                            }
                        }
                    }
                }
                eventType = parser.next()
            }

            return ParsedDashMpd(
                baseUrl = mpdBaseUrl,
                durationSeconds = periodDurationSec.takeIf { it > 0.0 } ?: durationSeconds,
                videoTracks = videoTracks,
                audioTracks = audioTracks
            )
        }

        fun pickBestVideoTrack(tracks: List<DashRepresentationTrack>): DashRepresentationTrack? {
            if (tracks.isEmpty()) return null
            val unencrypted = tracks.filterNot { it.isDrmProtected }.ifEmpty { tracks }
            val mp4Compatible = unencrypted.filter { t ->
                val c = t.codecs.orEmpty().lowercase(Locale.US)
                t.mimeType.contains("mp4") || c.contains("avc") || c.contains("hev") || c.contains("hvc")
            }.ifEmpty { unencrypted }
            return mp4Compatible.maxWithOrNull(
                compareBy<DashRepresentationTrack>({ it.height }, { it.width }, { it.bandwidth })
            )
        }

        fun pickBestAudioTrack(tracks: List<DashRepresentationTrack>): DashRepresentationTrack? {
            if (tracks.isEmpty()) return null
            val unencrypted = tracks.filterNot { it.isDrmProtected }.ifEmpty { tracks }
            val mp4Compatible = unencrypted.filter { t ->
                val c = t.codecs.orEmpty().lowercase(Locale.US)
                t.mimeType.contains("mp4") || c.contains("mp4a") || c.contains("aac")
            }.ifEmpty { unencrypted }
            return mp4Compatible.maxByOrNull { it.bandwidth }
        }

        fun extractDashQualityOptions(parsed: ParsedDashMpd): List<StreamQualityOption> {
            val options = mutableListOf<StreamQualityOption>()
            val unencryptedVideos = parsed.videoTracks.filterNot { it.isDrmProtected }
                .sortedWith(
                    compareByDescending<DashRepresentationTrack> { it.height }
                        .thenByDescending { it.width }
                        .thenByDescending { it.bandwidth }
                )
            val seenHeights = HashSet<String>()
            unencryptedVideos.forEachIndexed { idx, track ->
                val label = when {
                    track.height > 0 -> "${track.height}p"
                    track.bandwidth > 0L -> "${(track.bandwidth / 1000L).coerceAtLeast(1L)} kbps"
                    else -> "Video ${idx + 1}"
                }
                val key = if (track.height > 0) "${track.height}p" else track.id.ifBlank { label }
                if (seenHeights.add(key)) {
                    val bwSub = if (track.bandwidth > 0L) {
                        val mbps = track.bandwidth / 1_000_000.0
                        if (mbps >= 1.0) String.format(Locale.US, "%.1f Mbps", mbps)
                        else "${(track.bandwidth / 1000L).coerceAtLeast(1L)} kbps"
                    } else ""
                    options += StreamQualityOption(
                        id = "dash_${track.id}_${track.height}_$idx",
                        label = label,
                        subtitle = bwSub,
                        height = track.height,
                        bandwidth = track.bandwidth,
                        isAudioOnly = false,
                        trackId = track.id
                    )
                }
            }
            val hasUnencryptedAudio = parsed.audioTracks.any { !it.isDrmProtected }
            if (hasUnencryptedAudio) {
                options += StreamQualityOption(
                    id = "audio_only",
                    label = "Audio Only",
                    subtitle = ".m4a",
                    height = 0,
                    bandwidth = 0L,
                    isAudioOnly = true
                )
            }
            return options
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
