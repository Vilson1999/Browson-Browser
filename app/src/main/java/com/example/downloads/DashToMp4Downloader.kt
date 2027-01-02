package com.example.downloads

import android.webkit.CookieManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import com.example.model.StreamAudioOption
import com.example.model.StreamQualityOption
import com.example.webview.PageMediaSniffer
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
    val segments: List<DashSegmentRef>,
    val indexRange: Pair<Long, Long>? = null,
    val baseFileUrl: String? = null,
    val language: String? = null,
    val label: String? = null,
    val role: String? = null,
    val channels: String? = null,
    val frameRate: Double = 0.0
)

data class ParsedDashMpd(
    val baseUrl: String,
    val durationSeconds: Double,
    val videoTracks: List<DashRepresentationTrack>,
    val audioTracks: List<DashRepresentationTrack>,
    val isDynamic: Boolean = false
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
        referer: String?,
        initialManifestBody: String? = null
    ): List<StreamQualityOption> = withContext(Dispatchers.IO) {
        runCatching {
            val (finalUrl, bodyText) = if (!initialManifestBody.isNullOrBlank() && isDashManifestContent(initialManifestBody)) {
                mpdUrl to initialManifestBody
            } else {
                val (resolvedUrl, raw) = fetchBytesWithFinalUrl(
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
                resolvedUrl to raw.toString(Charsets.UTF_8)
            }
            val parsed = parseMpd(finalUrl, bodyText)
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
        preferredAudioTrackId: String? = null,
        audioOnly: Boolean = false,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onPhaseChanged: suspend (DownloadPhase, Float?) -> Unit = { _, _ -> },
        onProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit
    ): HlsToMp4Downloader.ConversionResult = withContext(Dispatchers.IO) {
        if (!workDir.exists()) workDir.mkdirs()
        onPhaseChanged(DownloadPhase.PREPARING, null)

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
        val bestAudio = preferredAudioTrackId?.takeIf { it.isNotBlank() }?.let { targetId ->
            parsed.audioTracks.firstOrNull { !it.isDrmProtected && it.id == targetId }
        } ?: pickBestAudioTrack(parsed.audioTracks)

        if (bestVideo == null && bestAudio == null) {
            val hasDrm = (parsed.videoTracks + parsed.audioTracks).any { it.isDrmProtected }
            if (hasDrm) {
                throw HlsConversionException("DRM-protected DASH stream cannot be converted to MP4")
            }
            if (parsed.isDynamic) {
                throw HlsConversionException("Live/dynamic DASH streams without fixed segments are not supported yet")
            }
            throw HlsConversionException("No playable video or audio tracks found in DASH manifest")
        }

        if ((bestVideo?.isDrmProtected == true) || (bestVideo == null && bestAudio?.isDrmProtected == true)) {
            throw HlsConversionException("DRM-protected DASH stream cannot be converted to MP4")
        }

        val safeAudio = bestAudio?.takeUnless { it.isDrmProtected }
        val targetIsWebm = outputPartMp4File.extension.equals("webm", ignoreCase = true)
        val videoIsWebm = bestVideo != null && isWebmTrack(bestVideo.mimeType, bestVideo.codecs)
        val audioIsWebm = safeAudio != null && isWebmTrack(safeAudio.mimeType, safeAudio.codecs)

        if (!targetIsWebm) {
            if (videoIsWebm) {
                throw HlsConversionException(
                    "Unsupported video codec (${bestVideo!!.codecs ?: bestVideo.mimeType}) cannot be muxed into a valid MP4"
                )
            }
            if (audioIsWebm) {
                throw HlsConversionException(
                    "Unsupported audio codec (${safeAudio!!.codecs ?: safeAudio.mimeType}) cannot be muxed into a valid MP4"
                )
            }
        } else {
            if (bestVideo != null && !videoIsWebm) {
                throw HlsConversionException(
                    "Unsupported video codec (${bestVideo.codecs ?: bestVideo.mimeType}) cannot be muxed into a valid WebM"
                )
            }
            if (safeAudio != null && !audioIsWebm) {
                throw HlsConversionException(
                    "Unsupported audio codec (${safeAudio.codecs ?: safeAudio.mimeType}) cannot be muxed into a valid WebM"
                )
            }
        }

        suspend fun resolveSidxIfNeeded(track: DashRepresentationTrack?): DashRepresentationTrack? {
            if (track == null) return null
            val idxRange = track.indexRange ?: return track
            val sourceUrl = track.baseFileUrl ?: track.segments.firstOrNull()?.url ?: return track
            val sidxBytes = runCatching {
                fetchBytesWithFinalUrl(
                    url = sourceUrl,
                    userAgent = userAgent,
                    referer = referer,
                    rangeStart = idxRange.first,
                    rangeEnd = idxRange.second,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall,
                    onThrottleBytes = null
                ).second
            }.getOrNull() ?: return track
            val subsegments = parseSidxSegmentRanges(
                sidxBytes = sidxBytes,
                firstReferencedOffset = idxRange.second + 1L,
                sourceUrl = sourceUrl
            )
            return if (subsegments.isNotEmpty()) {
                track.copy(segments = subsegments)
            } else {
                track
            }
        }

        val (resolvedVideo, resolvedAudio) = coroutineScope {
            val videoDeferred = async(Dispatchers.IO) { resolveSidxIfNeeded(bestVideo) }
            val audioDeferred = async(Dispatchers.IO) { resolveSidxIfNeeded(safeAudio) }
            videoDeferred.await() to audioDeferred.await()
        }

        val totalSegments = (resolvedVideo?.segments?.size ?: 0) + (resolvedAudio?.segments?.size ?: 0) +
            (if (resolvedVideo?.initSegment != null) 1 else 0) +
            (if (resolvedAudio?.initSegment != null) 1 else 0)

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

        val sharedSemaphore = Semaphore(maxConcurrentSegments.coerceIn(1, 8))

        suspend fun downloadTrackFile(prefix: String, track: DashRepresentationTrack, markAudioOnly: Boolean): HlsTrackRun {
            val initBytes = track.initSegment?.let { initRef ->
                val initCacheFile = File(workDir, "${prefix}_init.bin")
                val data = if (initCacheFile.exists() && initCacheFile.length() > 0L) {
                    initCacheFile.readBytes()
                } else {
                    val fetched = fetchBytesWithFinalUrl(
                        url = initRef.url,
                        userAgent = userAgent,
                        referer = referer,
                        rangeStart = initRef.byteRangeStart,
                        rangeEnd = initRef.byteRangeEnd,
                        isStillActive = isStillActive,
                        registerCall = registerCall,
                        unregisterCall = unregisterCall,
                        onThrottleBytes = onThrottleBytes,
                        rejectHtmlBody = true
                    ).second
                    if (fetched.isEmpty()) throw IOException("Empty DASH init segment")
                    runCatching { initCacheFile.writeBytes(fetched) }
                    fetched
                }
                downloadedBytes.addAndGet(data.size.toLong())
                completedUnits.incrementAndGet()
                reportProgress()
                data
            }

            val segFiles = Array(track.segments.size) { idx ->
                File(workDir, "${prefix}_seg_$idx.bin")
            }
            coroutineScope {
                track.segments.mapIndexed { idx, segRef ->
                    async(Dispatchers.IO) {
                        sharedSemaphore.withPermit {
                            currentCoroutineContext().ensureActive()
                            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                            val target = segFiles[idx]
                            if (target.exists() && target.length() > 0L) {
                                downloadedBytes.addAndGet(target.length())
                                completedUnits.incrementAndGet()
                                reportProgress(completedUnits.get() == totalSegments)
                                return@withPermit
                            }
                            val tmp = File(workDir, "${prefix}_seg_$idx.tmp")
                            val written = try {
                                fetchToFileWithFinalUrl(
                                    url = segRef.url,
                                    userAgent = userAgent,
                                    referer = referer,
                                    rangeStart = segRef.byteRangeStart,
                                    rangeEnd = segRef.byteRangeEnd,
                                    targetFile = tmp,
                                    isStillActive = isStillActive,
                                    registerCall = registerCall,
                                    unregisterCall = unregisterCall,
                                    onThrottleBytes = onThrottleBytes,
                                    rejectHtmlBody = true
                                ).second
                            } catch (t: Throwable) {
                                runCatching { tmp.delete() }
                                throw t
                            }
                            if (written <= 0L) {
                                runCatching { tmp.delete() }
                                throw IOException("Empty DASH media segment")
                            }
                            if (target.exists()) target.delete()
                            if (!tmp.renameTo(target)) {
                                tmp.copyTo(target, overwrite = true)
                                tmp.delete()
                            }
                            downloadedBytes.addAndGet(written)
                            completedUnits.incrementAndGet()
                            reportProgress(completedUnits.get() == totalSegments)
                        }
                    }
                }.awaitAll()
            }

            val trackIsWebm = isWebmTrack(track.mimeType, track.codecs)
            val ext = if (trackIsWebm) "webm" else "mp4"
            val runFile = File(workDir, "${prefix}_run_0.$ext")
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
            val initCacheFile = File(workDir, "${prefix}_init.bin")
            runCatching { initCacheFile.delete() }
            return HlsTrackRun(
                file = runFile,
                isFmp4 = !trackIsWebm,
                audioOnly = markAudioOnly,
                language = track.language
            )
        }

        onPhaseChanged(DownloadPhase.DOWNLOADING, 0f)
        val (videoRuns, audioRuns) = coroutineScope {
            val videoDeferred = resolvedVideo?.let { videoTrack ->
                async(Dispatchers.IO) { listOf(downloadTrackFile("dash_video", videoTrack, markAudioOnly = false)) }
            }
            val audioDeferred = resolvedAudio?.let { audioTrack ->
                async(Dispatchers.IO) { listOf(downloadTrackFile("dash_audio", audioTrack, markAudioOnly = audioOnly)) }
            }
            (videoDeferred?.await() ?: emptyList()) to (audioDeferred?.await() ?: emptyList())
        }

        currentCoroutineContext().ensureActive()
        if (!isStillActive()) throw CancellationException("Download paused or cancelled")

        val finalDownloaded = downloadedBytes.get().coerceAtLeast(1L)
        val estimatedMuxTotal = (finalDownloaded * 1.03).toLong().coerceAtLeast(finalDownloaded + 1L)
        onProgress(finalDownloaded, estimatedMuxTotal)
        onPhaseChanged(DownloadPhase.REMUXING, 0f)

        val lastMuxProgressMs = AtomicLong(0L)
        muxerEngine.muxRunsToMp4(
            videoRuns = videoRuns,
            audioRuns = audioRuns,
            outputMp4File = outputPartMp4File,
            onProgress = { muxFraction ->
                val now = System.currentTimeMillis()
                val prev = lastMuxProgressMs.get()
                if (muxFraction >= 1f || (now - prev >= 200L && lastMuxProgressMs.compareAndSet(prev, now))) {
                    val clamped = muxFraction.coerceIn(0f, 1f)
                    val shown = finalDownloaded + ((estimatedMuxTotal - finalDownloaded) * clamped).toLong()
                    kotlinx.coroutines.runBlocking {
                        runCatching {
                            onPhaseChanged(DownloadPhase.REMUXING, clamped)
                            onProgress(shown, estimatedMuxTotal)
                        }
                    }
                }
            }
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
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        rejectHtmlBody: Boolean = false
    ): Pair<String, ByteArray> {
        val baos = ByteArrayOutputStream()
        val finalUrl = executeWithRetries(
            url = url,
            userAgent = userAgent,
            referer = referer,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall
        ) { response ->
            if (rejectHtmlBody && isHtmlErrorResponse(response)) {
                throw NonRetryableDashHttpException("DASH segment returned an HTML error page")
            }
            baos.reset()
            val body = response.body ?: throw IOException("Empty DASH response")
            if (onThrottleBytes == null) {
                baos.write(body.bytes())
            } else {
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
            }
        }
        return finalUrl to baos.toByteArray()
    }

    private suspend fun fetchToFileWithFinalUrl(
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long?,
        rangeEnd: Long?,
        targetFile: File,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        rejectHtmlBody: Boolean = false
    ): Pair<String, Long> {
        var bytesWritten = 0L
        val finalUrl = executeWithRetries(
            url = url,
            userAgent = userAgent,
            referer = referer,
            rangeStart = rangeStart,
            rangeEnd = rangeEnd,
            isStillActive = isStillActive,
            registerCall = registerCall,
            unregisterCall = unregisterCall
        ) { response ->
            if (rejectHtmlBody && isHtmlErrorResponse(response)) {
                throw NonRetryableDashHttpException("DASH segment returned an HTML error page")
            }
            bytesWritten = 0L
            val body = response.body ?: throw IOException("Empty DASH response")
            FileOutputStream(targetFile, false).use { out ->
                val chunk = ByteArray(32 * 1024)
                body.byteStream().use { input ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                        val read = input.read(chunk)
                        if (read == -1) break
                        if (read > 0) {
                            if (onThrottleBytes != null) onThrottleBytes(read)
                            out.write(chunk, 0, read)
                            bytesWritten += read.toLong()
                        }
                    }
                }
                out.flush()
            }
        }
        return finalUrl to bytesWritten
    }

    private suspend fun executeWithRetries(
        url: String,
        userAgent: String,
        referer: String?,
        rangeStart: Long?,
        rangeEnd: Long?,
        isStillActive: () -> Boolean,
        registerCall: (Call) -> Unit,
        unregisterCall: (Call) -> Unit,
        consumer: suspend (Response) -> Unit
    ): String {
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
            if (rangeStart != null && rangeStart >= 0L) {
                val rangeValue = if (rangeEnd != null && rangeEnd >= rangeStart) {
                    "bytes=$rangeStart-$rangeEnd"
                } else {
                    "bytes=$rangeStart-"
                }
                builder.header("Range", rangeValue)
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
                    val msg = DownloadHttpCompat.formatHttpErrorMessage(code, notFoundLabel = "DASH segment not found")
                    if (!retryable) {
                        throw NonRetryableDashHttpException(msg)
                    }
                    if (attempt < maxAttempts - 1) {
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
                val finalUrl = response.request.url.toString()
                consumer(response)
                return finalUrl
            } catch (ce: CancellationException) {
                throw ce
            } catch (nr: NonRetryableDashHttpException) {
                throw nr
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
        throw lastError ?: IOException("DASH download failed")
    }

    private class NonRetryableDashHttpException(message: String) : IOException(message)

    companion object {
        internal fun isHtmlErrorResponse(response: Response): Boolean {
            val ct = response.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
            return ct == "text/html" || ct == "application/xhtml+xml"
        }

        private const val DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private val ISO_DURATION_REGEX =
            Regex("""^P(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?)?$""", RegexOption.IGNORE_CASE)
        private val DASH_TOKEN_REGEX = Regex("""\$([A-Za-z]+)(?:%0(\d+)d)?\$""")

        private val MPD_TAG_REGEX = Regex("""<MPD(?:\s|>|/)""", RegexOption.IGNORE_CASE)

        fun isDashManifestBytes(bytes: ByteArray, length: Int = bytes.size): Boolean {
            if (length <= 0) return false
            val slice = String(bytes, 0, minOf(length, 2048), Charsets.UTF_8)
            return isDashManifestContent(slice)
        }

        fun isDashManifestContent(textOrPrefix: String?): Boolean {
            val cleaned = textOrPrefix?.trimStart('\uFEFF', ' ', '\t', '\r', '\n').orEmpty()
            if (cleaned.isEmpty()) return false
            val window = if (cleaned.length > 4096) cleaned.substring(0, 4096) else cleaned
            if (window.startsWith("<MPD", ignoreCase = true)) return true
            return (window.startsWith("<?xml", ignoreCase = true) || window.startsWith("<!--")) &&
                MPD_TAG_REGEX.containsMatchIn(window)
        }

        fun isWebmTrack(mimeType: String?, codecs: String?): Boolean {
            val m = mimeType.orEmpty().lowercase(Locale.US)
            val c = codecs.orEmpty().lowercase(Locale.US)
            return m.contains("webm") ||
                c.startsWith("vp8") || c.startsWith("vp9") || c.startsWith("vp09") ||
                c.contains("opus") || c.contains("vorbis")
        }

        fun isMp4CompatibleVideo(mimeType: String?, codecs: String?): Boolean {
            val m = mimeType.orEmpty().lowercase(Locale.US)
            val c = codecs.orEmpty().lowercase(Locale.US)
            if (isWebmTrack(m, c)) return false
            if (c.startsWith("av01") || c.startsWith("av1")) return false
            return m.contains("mp4") || c.contains("avc") || c.contains("hev") || c.contains("hvc") || c.isBlank()
        }

        fun isMp4CompatibleAudio(mimeType: String?, codecs: String?): Boolean {
            val m = mimeType.orEmpty().lowercase(Locale.US)
            val c = codecs.orEmpty().lowercase(Locale.US)
            if (isWebmTrack(m, c)) return false
            return m.contains("mp4") || c.contains("mp4a") || c.contains("aac") || c.isBlank()
        }

        fun videoCodecReliabilityRank(mimeType: String?, codecs: String?): Int {
            val m = mimeType.orEmpty().lowercase(Locale.US)
            val c = codecs.orEmpty().lowercase(Locale.US)
            return when {
                isWebmTrack(m, c) || c.startsWith("av01") || c.startsWith("av1") -> 0
                c.contains("avc1") || c.contains("avc3") -> 3
                c.contains("hvc1") || c.contains("hev1") -> 1
                else -> 2
            }
        }

        fun audioCodecReliabilityRank(mimeType: String?, codecs: String?): Int {
            val m = mimeType.orEmpty().lowercase(Locale.US)
            val c = codecs.orEmpty().lowercase(Locale.US)
            return when {
                isWebmTrack(m, c) -> 0
                c.contains("ac-3") || c.contains("ec-3") || c.contains("eac3") || c.contains("ac3") -> 0
                c.contains("mp4a") || c.contains("aac") -> 3
                c.contains("mp3") || m.contains("mpeg") -> 1
                else -> 2
            }
        }

        fun parseSidxSegmentRanges(
            sidxBytes: ByteArray,
            firstReferencedOffset: Long,
            sourceUrl: String
        ): List<DashSegmentRef> {
            if (sidxBytes.size < 32) return emptyList()
            fun readU32(off: Int): Long =
                ((sidxBytes[off].toLong() and 0xFF) shl 24) or
                    ((sidxBytes[off + 1].toLong() and 0xFF) shl 16) or
                    ((sidxBytes[off + 2].toLong() and 0xFF) shl 8) or
                    (sidxBytes[off + 3].toLong() and 0xFF)
            fun readU16(off: Int): Int =
                ((sidxBytes[off].toInt() and 0xFF) shl 8) or (sidxBytes[off + 1].toInt() and 0xFF)
            fun readU64(off: Int): Long =
                (readU32(off) shl 32) or (readU32(off + 4) and 0xFFFFFFFFL)

            var pos = 0
            while (pos + 8 <= sidxBytes.size) {
                val boxSize = readU32(pos).toInt()
                val boxType = String(sidxBytes, pos + 4, 4, Charsets.US_ASCII)
                if (boxSize < 8) return emptyList()
                if (boxType == "sidx") {
                    val end = minOf(pos + boxSize, sidxBytes.size)
                    var p = pos + 8
                    if (p + 4 > end) return emptyList()
                    val version = sidxBytes[p].toInt() and 0xFF
                    p += 4 // version + flags
                    p += 8 // reference_ID + timescale
                    if (version == 0) {
                        if (p + 8 > end) return emptyList()
                        p += 4 // earliest_presentation_time
                        val firstOffset = readU32(p)
                        p += 4
                        if (p + 4 > end) return emptyList()
                        p += 2 // reserved
                        val refCount = readU16(p)
                        p += 2
                        var cursor = firstReferencedOffset + firstOffset
                        val out = ArrayList<DashSegmentRef>(minOf(refCount, 5000))
                        repeat(minOf(refCount, 5000)) {
                            if (p + 12 > end) return out
                            val word0 = readU32(p)
                            val refType = (word0 ushr 31) and 1L
                            val refSize = word0 and 0x7FFFFFFFL
                            p += 12
                            if (refType == 0L && refSize > 0L) {
                                out += DashSegmentRef(
                                    url = sourceUrl,
                                    byteRangeStart = cursor,
                                    byteRangeEnd = cursor + refSize - 1L
                                )
                            }
                            cursor += refSize
                        }
                        return out
                    } else {
                        if (p + 16 > end) return emptyList()
                        p += 8 // earliest_presentation_time
                        val firstOffset = readU64(p)
                        p += 8
                        if (p + 4 > end) return emptyList()
                        p += 2 // reserved
                        val refCount = readU16(p)
                        p += 2
                        var cursor = firstReferencedOffset + firstOffset
                        val out = ArrayList<DashSegmentRef>(minOf(refCount, 5000))
                        repeat(minOf(refCount, 5000)) {
                            if (p + 12 > end) return out
                            val word0 = readU32(p)
                            val refType = (word0 ushr 31) and 1L
                            val refSize = word0 and 0x7FFFFFFFL
                            p += 12
                            if (refType == 0L && refSize > 0L) {
                                out += DashSegmentRef(
                                    url = sourceUrl,
                                    byteRangeStart = cursor,
                                    byteRangeEnd = cursor + refSize - 1L
                                )
                            }
                            cursor += refSize
                        }
                        return out
                    }
                }
                pos += boxSize
            }
            return emptyList()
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
            var timescale: Long? = null,
            var duration: Long? = null,
            var startNumber: Long? = null,
            val timeline: MutableList<Triple<Long?, Long, Long>> = mutableListOf() // (t, d, r)
        )

        private data class MutableSegmentList(
            var initUrl: String? = null,
            var initRange: String? = null,
            val mediaUrls: MutableList<Pair<String, String?>> = mutableListOf()
        )

        private data class MutableSegmentBase(
            var indexRange: String? = null,
            var initUrl: String? = null,
            var initRange: String? = null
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
            var segmentList: MutableSegmentList? = null,
            var segmentBase: MutableSegmentBase? = null,
            var lang: String? = null,
            var label: String? = null,
            var role: String? = null,
            var channels: String? = null,
            var frameRate: Double = 0.0
        )

        private fun mergeTemplates(
            parent: MutableSegmentTemplate?,
            child: MutableSegmentTemplate?
        ): MutableSegmentTemplate? {
            if (parent == null) return child
            if (child == null) return parent
            return MutableSegmentTemplate(
                initialization = child.initialization ?: parent.initialization,
                media = child.media ?: parent.media,
                timescale = child.timescale ?: parent.timescale,
                duration = child.duration ?: parent.duration,
                startNumber = child.startNumber ?: parent.startNumber,
                timeline = if (child.timeline.isNotEmpty()) child.timeline else parent.timeline
            )
        }

        private fun mergeSegmentBases(
            parent: MutableSegmentBase?,
            child: MutableSegmentBase?
        ): MutableSegmentBase? {
            if (parent == null) return child
            if (child == null) return parent
            return MutableSegmentBase(
                indexRange = child.indexRange ?: parent.indexRange,
                initUrl = child.initUrl ?: parent.initUrl,
                initRange = child.initRange ?: parent.initRange
            )
        }

        private data class PeriodCandidate(
            val durationSeconds: Double,
            val videoTracks: List<DashRepresentationTrack>,
            val audioTracks: List<DashRepresentationTrack>
        ) {
            val totalSegments: Int
                get() = (videoTracks.maxOfOrNull { it.segments.size } ?: 0) +
                    (audioTracks.maxOfOrNull { it.segments.size } ?: 0)
        }

        fun parseMpd(mpdUrl: String, xmlBody: String): ParsedDashMpd {
            val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
            val parser = factory.newPullParser()
            parser.setInput(StringReader(xmlBody.trimStart('\uFEFF')))

            var mpdBaseUrl = mpdUrl
            var durationSeconds = 0.0
            var isDynamic = false
            var periodBaseUrl: String? = null
            var periodDurationSec = 0.0

            var inPeriod = false
            var inAdaptationSet = false
            var inRepresentation = false

            var adaptContentType: String? = null
            var adaptMimeType: String? = null
            var adaptCodecs: String? = null
            var adaptLang: String? = null
            var adaptLabel: String? = null
            var adaptRole: String? = null
            var adaptChannels: String? = null
            var adaptFrameRate = 0.0
            var adaptBaseUrl: String? = null
            var adaptHasDrm = false
            var adaptSegTemplate: MutableSegmentTemplate? = null
            var adaptSegList: MutableSegmentList? = null
            var adaptSegBase: MutableSegmentBase? = null
            var periodMaxTimelineDurationSec = 0.0

            var currentRep: MutableRepBuilder? = null
            var activeTemplateTarget: MutableSegmentTemplate? = null
            var activeListTarget: MutableSegmentList? = null
            var activeBaseTarget: MutableSegmentBase? = null

            var periodVideoTracks = mutableListOf<DashRepresentationTrack>()
            var periodAudioTracks = mutableListOf<DashRepresentationTrack>()
            val periods = mutableListOf<PeriodCandidate>()

            fun buildTrackFromRep(rep: MutableRepBuilder): DashRepresentationTrack? {
                val effectiveMime = (rep.mimeType ?: adaptMimeType).orEmpty().lowercase(Locale.US)
                val effectiveContentType = adaptContentType.orEmpty().lowercase(Locale.US)
                val codecs = rep.codecs ?: adaptCodecs
                val inferredVideoFromCodec = codecs != null && PageMediaSniffer.formatPrimaryVideoCodecDisplay(codecs) != null
                val inferredAudioFromCodec = codecs != null && PageMediaSniffer.formatPrimaryAudioCodecDisplay(codecs) != null
                val kind = when {
                    effectiveContentType == "video" || effectiveMime.startsWith("video/") -> "video"
                    effectiveContentType == "audio" || effectiveMime.startsWith("audio/") -> "audio"
                    inferredVideoFromCodec -> "video"
                    inferredAudioFromCodec -> "audio"
                    else -> return null
                }
                val repBase = rep.baseUrl ?: adaptBaseUrl ?: periodBaseUrl ?: mpdBaseUrl
                val isDrm = rep.hasDrm || adaptHasDrm

                val tpl = mergeTemplates(adaptSegTemplate, rep.segmentTemplate)
                val list = rep.segmentList ?: adaptSegList
                val segBase = mergeSegmentBases(adaptSegBase, rep.segmentBase)

                var initRef: DashSegmentRef? = null
                var indexRange: Pair<Long, Long>? = null
                val segRefs = mutableListOf<DashSegmentRef>()

                if (tpl != null && !tpl.media.isNullOrBlank()) {
                    val timescale = (tpl.timescale ?: 1L).coerceAtLeast(1L)
                    val durationVal = tpl.duration ?: 0L
                    val startNumber = tpl.startNumber ?: 1L
                    if (!tpl.initialization.isNullOrBlank()) {
                        val initRel = formatDashTemplate(tpl.initialization!!, rep.id, rep.bandwidth, startNumber, 0L)
                        initRef = DashSegmentRef(resolveUrl(repBase, initRel))
                    }
                    val entries = mutableListOf<DashTimelineEntry>()
                    if (tpl.timeline.isNotEmpty()) {
                        var currentNum = startNumber
                        var currentTime = 0L
                        for ((explicitT, d, r) in tpl.timeline) {
                            if (explicitT != null) currentTime = explicitT
                            val repeats = when {
                                r >= 0L -> r
                                d > 0L && periodDurationSec > 0.0 ->
                                    ((periodDurationSec * timescale - currentTime) / d.toDouble()).toLong().coerceAtLeast(0L)
                                else -> 0L
                            }.coerceAtMost(5000L)
                            for (k in 0L..repeats) {
                                entries += DashTimelineEntry(currentNum++, currentTime)
                                currentTime += d
                            }
                        }
                    } else if (durationVal > 0L) {
                        val totalDur = if (periodDurationSec > 0.0) periodDurationSec else durationSeconds
                        val segSec = durationVal.toDouble() / timescale.toDouble()
                        val count = if (totalDur > 0.0 && segSec > 0.0) {
                            ceil(totalDur / segSec).toInt().coerceIn(1, 5000)
                        } else if (isDynamic) {
                            0
                        } else {
                            1
                        }
                        var currentNum = startNumber
                        var currentTime = 0L
                        for (i in 0 until count) {
                            entries += DashTimelineEntry(currentNum++, currentTime)
                            currentTime += durationVal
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
                } else if (segBase != null) {
                    val initRange = parseRangePair(segBase.initRange)
                    val parsedIndex = parseRangePair(segBase.indexRange)
                    indexRange = parsedIndex
                    val initTarget = if (!segBase.initUrl.isNullOrBlank()) {
                        resolveUrl(repBase, segBase.initUrl!!)
                    } else {
                        repBase
                    }
                    if (initRange != null || !segBase.initUrl.isNullOrBlank()) {
                        initRef = DashSegmentRef(initTarget, initRange?.first, initRange?.second)
                    }
                    val mediaStart = when {
                        parsedIndex != null -> parsedIndex.second + 1L
                        initRange != null && initTarget == repBase -> initRange.second + 1L
                        else -> null
                    }
                    segRefs += DashSegmentRef(repBase, mediaStart, null)
                } else if (!rep.baseUrl.isNullOrBlank() || !adaptBaseUrl.isNullOrBlank()) {
                    segRefs += DashSegmentRef(repBase)
                }

                if (segRefs.isEmpty()) return null
                val rawH = rep.height
                val effH = if (kind == "video" && rawH > 0) {
                    PageMediaSniffer.effectiveVideoHeight(rep.width, rawH)
                } else rawH
                return DashRepresentationTrack(
                    id = rep.id.ifBlank { "rep_${rep.bandwidth}" },
                    kind = kind,
                    mimeType = effectiveMime,
                    codecs = codecs,
                    width = rep.width,
                    height = effH,
                    bandwidth = rep.bandwidth,
                    isDrmProtected = isDrm,
                    initSegment = initRef,
                    segments = segRefs,
                    indexRange = indexRange,
                    baseFileUrl = if (indexRange != null) repBase else null,
                    language = rep.lang?.takeIf { it.isNotBlank() } ?: adaptLang,
                    label = rep.label?.takeIf { it.isNotBlank() } ?: adaptLabel,
                    role = rep.role?.takeIf { it.isNotBlank() } ?: adaptRole,
                    channels = rep.channels?.takeIf { it.isNotBlank() } ?: adaptChannels,
                    frameRate = if (rep.frameRate > 0.0) rep.frameRate else adaptFrameRate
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
                                isDynamic = parser.getAttributeValue(null, "type")
                                    .equals("dynamic", ignoreCase = true)
                            }
                            name.equals("Period", ignoreCase = true) -> {
                                inPeriod = true
                                periodBaseUrl = mpdBaseUrl
                                periodDurationSec = parseIsoDurationSeconds(
                                    parser.getAttributeValue(null, "duration")
                                ).takeIf { it > 0.0 } ?: durationSeconds
                                periodMaxTimelineDurationSec = 0.0
                                periodVideoTracks = mutableListOf()
                                periodAudioTracks = mutableListOf()
                            }
                            inPeriod && name.equals("AdaptationSet", ignoreCase = true) -> {
                                inAdaptationSet = true
                                adaptContentType = parser.getAttributeValue(null, "contentType")
                                adaptMimeType = parser.getAttributeValue(null, "mimeType")
                                adaptCodecs = parser.getAttributeValue(null, "codecs")
                                adaptLang = parser.getAttributeValue(null, "lang")
                                adaptLabel = null
                                adaptRole = null
                                adaptChannels = null
                                adaptFrameRate = PageMediaSniffer.parseFrameRate(
                                    parser.getAttributeValue(null, "frameRate")
                                )
                                adaptBaseUrl = periodBaseUrl ?: mpdBaseUrl
                                adaptHasDrm = false
                                adaptSegTemplate = null
                                adaptSegList = null
                                adaptSegBase = null
                            }
                            inAdaptationSet && name.equals("Representation", ignoreCase = true) -> {
                                inRepresentation = true
                                currentRep = MutableRepBuilder(
                                    id = parser.getAttributeValue(null, "id").orEmpty(),
                                    bandwidth = parser.getAttributeValue(null, "bandwidth")?.toLongOrNull() ?: 0L,
                                    width = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0,
                                    height = parser.getAttributeValue(null, "height")?.toIntOrNull() ?: 0,
                                    codecs = parser.getAttributeValue(null, "codecs"),
                                    mimeType = parser.getAttributeValue(null, "mimeType"),
                                    lang = parser.getAttributeValue(null, "lang"),
                                    frameRate = PageMediaSniffer.parseFrameRate(
                                        parser.getAttributeValue(null, "frameRate")
                                    )
                                )
                            }
                            inAdaptationSet && name.equals("Label", ignoreCase = true) -> {
                                val text = runCatching { parser.nextText() }.getOrNull()?.trim().orEmpty()
                                if (text.isNotEmpty()) {
                                    if (inRepresentation && currentRep != null) {
                                        currentRep.label = text
                                    } else {
                                        adaptLabel = text
                                    }
                                }
                            }
                            inAdaptationSet && name.equals("Role", ignoreCase = true) -> {
                                val roleVal = parser.getAttributeValue(null, "value")?.trim().orEmpty()
                                if (roleVal.isNotEmpty()) {
                                    if (inRepresentation && currentRep != null) {
                                        currentRep.role = roleVal
                                    } else {
                                        adaptRole = roleVal
                                    }
                                }
                            }
                            inAdaptationSet && name.equals("AudioChannelConfiguration", ignoreCase = true) -> {
                                val chVal = parser.getAttributeValue(null, "value")?.trim().orEmpty()
                                if (chVal.isNotEmpty()) {
                                    if (inRepresentation && currentRep != null) {
                                        currentRep.channels = chVal
                                    } else {
                                        adaptChannels = chVal
                                    }
                                }
                            }
                            name.equals("ContentProtection", ignoreCase = true) -> {
                                val scheme = parser.getAttributeValue(null, "schemeIdUri").orEmpty().lowercase(Locale.US)
                                val valAttr = parser.getAttributeValue(null, "value").orEmpty().lowercase(Locale.US)
                                val isActualDrm = scheme.contains("edef8ba9") || // Widevine
                                    scheme.contains("9a04f079") || // PlayReady
                                    scheme.contains("e2719d58") || // ClearKey
                                    scheme.contains("94ce86fb") || // FairPlay
                                    scheme.contains("f239e769") || // Adobe PrimeTime
                                    scheme.contains("mp4protection") ||
                                    valAttr.contains("cenc") ||
                                    valAttr.contains("cbcs") ||
                                    valAttr.contains("cens") ||
                                    valAttr.contains("cbc1")
                                if (isActualDrm) {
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
                                    timescale = parser.getAttributeValue(null, "timescale")?.toLongOrNull(),
                                    duration = parser.getAttributeValue(null, "duration")?.toLongOrNull(),
                                    startNumber = parser.getAttributeValue(null, "startNumber")?.toLongOrNull()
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
                            name.equals("SegmentBase", ignoreCase = true) -> {
                                val segBase = MutableSegmentBase(
                                    indexRange = parser.getAttributeValue(null, "indexRange")
                                )
                                activeBaseTarget = segBase
                                if (inRepresentation) currentRep?.segmentBase = segBase
                                else if (inAdaptationSet) adaptSegBase = segBase
                            }
                            name.equals("Initialization", ignoreCase = true) -> {
                                val srcUrl = parser.getAttributeValue(null, "sourceURL")
                                val range = parser.getAttributeValue(null, "range")
                                if (activeListTarget != null) {
                                    activeListTarget!!.initUrl = srcUrl
                                    activeListTarget!!.initRange = range
                                } else if (activeBaseTarget != null) {
                                    activeBaseTarget!!.initUrl = srcUrl
                                    activeBaseTarget!!.initRange = range
                                }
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
                            name.equals("SegmentTemplate", ignoreCase = true) -> {
                                activeTemplateTarget?.let { tpl ->
                                    val ts = (tpl.timescale ?: 1L).coerceAtLeast(1L).toDouble()
                                    if (tpl.timeline.isNotEmpty() && ts > 0.0) {
                                        var totalTicks = 0L
                                        for ((_, d, r) in tpl.timeline) {
                                            if (d > 0L && r >= 0L) {
                                                totalTicks += d * (r + 1L).coerceAtMost(5001L)
                                            }
                                        }
                                        val sec = totalTicks.toDouble() / ts
                                        if (sec > periodMaxTimelineDurationSec) {
                                            periodMaxTimelineDurationSec = sec
                                        }
                                    }
                                }
                                activeTemplateTarget = null
                            }
                            name.equals("SegmentList", ignoreCase = true) -> activeListTarget = null
                            name.equals("SegmentBase", ignoreCase = true) -> activeBaseTarget = null
                            name.equals("Representation", ignoreCase = true) -> {
                                currentRep?.let { rep ->
                                    buildTrackFromRep(rep)?.let { built ->
                                        if (built.kind == "video") periodVideoTracks += built
                                        else if (built.kind == "audio") periodAudioTracks += built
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
                                adaptLang = null
                                adaptLabel = null
                                adaptRole = null
                                adaptChannels = null
                                adaptFrameRate = 0.0
                                adaptBaseUrl = null
                                adaptHasDrm = false
                                adaptSegTemplate = null
                                adaptSegList = null
                                adaptSegBase = null
                            }
                            name.equals("Period", ignoreCase = true) && inPeriod -> {
                                if (periodVideoTracks.isNotEmpty() || periodAudioTracks.isNotEmpty()) {
                                    val resolvedPeriodDur = when {
                                        periodDurationSec > 0.0 -> periodDurationSec
                                        periodMaxTimelineDurationSec > 0.0 -> periodMaxTimelineDurationSec
                                        else -> 0.0
                                    }
                                    periods += PeriodCandidate(
                                        durationSeconds = resolvedPeriodDur,
                                        videoTracks = periodVideoTracks.toList(),
                                        audioTracks = periodAudioTracks.toList()
                                    )
                                }
                                inPeriod = false
                            }
                        }
                    }
                }
                eventType = parser.next()
            }

            val bestPeriod = periods.maxWithOrNull(
                compareBy<PeriodCandidate>(
                    { (it.videoTracks + it.audioTracks).any { t -> !t.isDrmProtected } },
                    { it.durationSeconds },
                    { it.totalSegments }
                )
            )
            return ParsedDashMpd(
                baseUrl = mpdBaseUrl,
                durationSeconds = bestPeriod?.durationSeconds?.takeIf { it > 0.0 } ?: durationSeconds,
                videoTracks = bestPeriod?.videoTracks.orEmpty(),
                audioTracks = bestPeriod?.audioTracks.orEmpty(),
                isDynamic = isDynamic
            )
        }

        fun pickBestVideoTrack(tracks: List<DashRepresentationTrack>): DashRepresentationTrack? {
            if (tracks.isEmpty()) return null
            val unencrypted = tracks.filterNot { it.isDrmProtected }.ifEmpty { tracks }
            val mp4Compatible = unencrypted.filter { isMp4CompatibleVideo(it.mimeType, it.codecs) }
                .ifEmpty { unencrypted }
            return mp4Compatible.maxWithOrNull(
                compareBy<DashRepresentationTrack>(
                    { it.height },
                    { videoCodecReliabilityRank(it.mimeType, it.codecs) },
                    { it.width },
                    { it.bandwidth }
                )
            )
        }

        fun pickBestAudioTrack(tracks: List<DashRepresentationTrack>): DashRepresentationTrack? {
            if (tracks.isEmpty()) return null
            val unencrypted = tracks.filterNot { it.isDrmProtected }.ifEmpty { tracks }
            val mp4Compatible = unencrypted.filter { isMp4CompatibleAudio(it.mimeType, it.codecs) }
                .ifEmpty { unencrypted }
            return mp4Compatible.maxWithOrNull(
                compareBy<DashRepresentationTrack>(
                    { audioCodecReliabilityRank(it.mimeType, it.codecs) },
                    { it.bandwidth }
                )
            )
        }

        private fun formatDashRole(role: String?): String {
            val lower = role.orEmpty().trim().lowercase(Locale.US)
            return when (lower) {
                "" -> ""
                "main" -> "Main"
                "alternate" -> "Alternate"
                "dub" -> "Dub"
                "commentary" -> "Commentary"
                "description" -> "Description"
                "supplementary" -> "Supplementary"
                else -> lower.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }

        private fun dashRolePriority(role: String?): Int {
            return when (role.orEmpty().trim().lowercase(Locale.US)) {
                "main" -> 3
                "alternate", "dub" -> 2
                "" -> 1
                "commentary", "description", "supplementary" -> 0
                else -> 1
            }
        }

        private fun formatDashChannels(rawChannels: String?): String =
            PageMediaSniffer.formatAudioChannels(rawChannels).orEmpty()

        fun formatStreamLanguageLabel(raw: String?): String {
            val clean = raw?.trim().orEmpty()
            if (clean.isEmpty()) return "Default"
            PageMediaSniffer.normalizeAudioLanguage(clean)?.let { return it }
            val code = clean.substringBefore('-').substringBefore('_').lowercase(Locale.US)
            return when (code) {
                "und", "mul" -> "Default"
                else -> clean.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            }
        }

        fun collectAudioOptions(parsed: ParsedDashMpd): List<StreamAudioOption> {
            val unencrypted = parsed.audioTracks.filterNot { it.isDrmProtected }
            if (unencrypted.isEmpty()) return emptyList()
            val hasExplicitMainRole = unencrypted.any { it.role.equals("main", ignoreCase = true) }
            val bestAudioId = pickBestAudioTrack(unencrypted)?.id
            val sorted = unencrypted.sortedWith(
                compareByDescending<DashRepresentationTrack> { isMp4CompatibleAudio(it.mimeType, it.codecs) }
                    .thenByDescending { audioCodecReliabilityRank(it.mimeType, it.codecs) }
                    .thenByDescending { if (hasExplicitMainRole) dashRolePriority(it.role) else 0 }
                    .thenByDescending { it.id == bestAudioId }
                    .thenByDescending { it.bandwidth }
            )
            val bestByKey = linkedMapOf<String, DashRepresentationTrack>()
            sorted.forEach { track ->
                val baseLabel = formatStreamLanguageLabel(
                    track.label?.takeIf { it.isNotBlank() } ?: track.language
                )
                val chLabel = formatDashChannels(track.channels)
                val roleLabel = formatDashRole(track.role)
                val key = listOf(baseLabel.lowercase(Locale.US), chLabel.lowercase(Locale.US), roleLabel.lowercase(Locale.US))
                    .joinToString("|")
                if (!bestByKey.containsKey(key)) {
                    bestByKey[key] = track
                }
            }
            val entries = bestByKey.values.toList()
            val labelCounts = entries.groupingBy {
                formatStreamLanguageLabel(it.label?.takeIf { l -> l.isNotBlank() } ?: it.language).lowercase(Locale.US)
            }.eachCount()
            val defaultTrackId = if (hasExplicitMainRole) {
                entries.firstOrNull { it.role.equals("main", ignoreCase = true) }?.id
                    ?: entries.firstOrNull { it.id == bestAudioId }?.id
                    ?: entries.firstOrNull()?.id
            } else {
                entries.firstOrNull { it.id == bestAudioId }?.id ?: entries.firstOrNull()?.id
            }
            return entries.mapIndexed { idx, track ->
                val baseLabel = formatStreamLanguageLabel(
                    track.label?.takeIf { it.isNotBlank() } ?: track.language
                )
                val chLabel = formatDashChannels(track.channels)
                val roleLabel = formatDashRole(track.role)
                val needsDisambig = (labelCounts[baseLabel.lowercase(Locale.US)] ?: 0) > 1
                val displayLabel = if (needsDisambig) {
                    val extras = listOf(roleLabel, chLabel).filter { it.isNotBlank() && !baseLabel.contains(it, ignoreCase = true) }
                    if (extras.isNotEmpty()) "$baseLabel (${extras.joinToString(" ")})" else baseLabel
                } else {
                    baseLabel
                }
                val codecLabel = PageMediaSniffer.formatPrimaryAudioCodecDisplay(track.codecs).orEmpty()
                val slug = displayLabel.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "track" }
                StreamAudioOption(
                    id = "dash_aud_${slug}_${track.id.ifBlank { idx.toString() }}",
                    label = displayLabel,
                    languageCode = track.language?.trim().orEmpty(),
                    trackId = track.id,
                    isDefault = track.id == defaultTrackId,
                    codecLabel = codecLabel,
                    channelsLabel = chLabel,
                    bitrateBps = track.bandwidth,
                    roleLabel = roleLabel
                )
            }
        }

        fun extractDashQualityOptions(parsed: ParsedDashMpd): List<StreamQualityOption> {
            val options = mutableListOf<StreamQualityOption>()
            val audioOptions = collectAudioOptions(parsed)
            val defaultAudioOpt = audioOptions.firstOrNull { it.isDefault } ?: audioOptions.firstOrNull()
            val bestAudio = pickBestAudioTrack(parsed.audioTracks)?.takeUnless { it.isDrmProtected }
            val audioLabel = defaultAudioOpt?.label ?: formatStreamLanguageLabel(
                bestAudio?.label?.takeIf { it.isNotBlank() } ?: bestAudio?.language
            )
            val rawAudioBw = defaultAudioOpt?.bitrateBps?.takeIf { it > 0L } ?: bestAudio?.bandwidth ?: 0L
            val audioBw = if (rawAudioBw > 0L) {
                rawAudioBw
            } else if (bestAudio != null) {
                PageMediaSniffer.estimateAudioBitrateFromHints(bestAudio.codecs, bestAudio.channels)
            } else {
                0L
            }
            val durSec = parsed.durationSeconds
            val isLive = parsed.isDynamic
            val unencryptedVideos = parsed.videoTracks.filterNot { it.isDrmProtected }
                .sortedWith(
                    compareByDescending<DashRepresentationTrack> { it.height }
                        .thenByDescending { isMp4CompatibleVideo(it.mimeType, it.codecs) }
                        .thenByDescending { videoCodecReliabilityRank(it.mimeType, it.codecs) }
                        .thenByDescending { it.width }
                        .thenByDescending { it.frameRate }
                        .thenByDescending { it.bandwidth }
                )
            val seenKeys = HashSet<String>()
            unencryptedVideos.forEachIndexed { idx, track ->
                val label = when {
                    track.height > 0 || track.width > 0 ->
                        PageMediaSniffer.formatQualityBucketLabel(track.width, track.height)?.takeIf { it.isNotBlank() }
                            ?: if (track.height > 0) "${track.height}p" else "Video ${idx + 1}"
                    track.bandwidth > 0L -> "${(track.bandwidth / 1000L).coerceAtLeast(1L)} kbps"
                    else -> "Video ${idx + 1}"
                }
                val containerFamily = if (isWebmTrack(track.mimeType, track.codecs)) "webm" else "mp4"
                val key = if (track.height > 0) "$label|$containerFamily" else "${track.id.ifBlank { label }}|$containerFamily"
                if (seenKeys.add(key)) {
                    val bwSub = if (track.bandwidth > 0L) {
                        PageMediaSniffer.formatBitrateDisplay(track.bandwidth).orEmpty()
                    } else ""
                    val estBytes = if (!isLive && durSec > 0.0 && track.bandwidth > 0L) {
                        (((track.bandwidth + audioBw).toDouble() / 8.0) * durSec).toLong().coerceAtLeast(1024L)
                    } else -1L
                    val videoCodec = PageMediaSniffer.formatPrimaryVideoCodecDisplay(track.codecs).orEmpty()
                        .ifBlank { PageMediaSniffer.formatCodecDisplay(track.codecs).orEmpty() }
                    options += StreamQualityOption(
                        id = "dash_${track.id}_${track.height}_$idx",
                        label = label,
                        subtitle = bwSub,
                        height = track.height,
                        bandwidth = track.bandwidth,
                        isAudioOnly = false,
                        trackId = track.id,
                        audioLabel = audioLabel,
                        estimatedBytes = estBytes,
                        audioOptions = audioOptions,
                        selectedAudioOption = defaultAudioOpt,
                        codecLabel = videoCodec,
                        channelsLabel = defaultAudioOpt?.channelsLabel.orEmpty(),
                        frameRate = track.frameRate,
                        durationSeconds = if (!isLive) durSec else 0.0,
                        isLive = isLive,
                        isEstimatedSize = true
                    )
                }
            }
            if (bestAudio != null) {
                val audioEstBytes = if (!isLive && durSec > 0.0 && audioBw > 0L) {
                    ((audioBw.toDouble() / 8.0) * durSec).toLong().coerceAtLeast(1024L)
                } else -1L
                val audioCodec = defaultAudioOpt?.codecLabel?.takeIf { it.isNotBlank() }
                    ?: PageMediaSniffer.formatPrimaryAudioCodecDisplay(bestAudio.codecs).orEmpty()
                val audioChannels = defaultAudioOpt?.channelsLabel?.takeIf { it.isNotBlank() }
                    ?: formatDashChannels(bestAudio.channels)
                val audioExtFallback = if (isWebmTrack(bestAudio.mimeType, bestAudio.codecs)) ".webm" else ".m4a"
                val audioSub = listOfNotNull(
                    audioCodec.takeIf { it.isNotBlank() },
                    audioChannels.takeIf { it.isNotBlank() },
                    if (audioBw > 0L) PageMediaSniffer.formatBitrateDisplay(audioBw)?.takeIf { it.isNotBlank() } else null
                ).joinToString(" • ").ifBlank { audioExtFallback }
                options += StreamQualityOption(
                    id = "audio_only",
                    label = "Audio Only",
                    subtitle = audioSub,
                    height = 0,
                    bandwidth = audioBw,
                    isAudioOnly = true,
                    audioLabel = audioLabel,
                    estimatedBytes = audioEstBytes,
                    audioOptions = audioOptions,
                    selectedAudioOption = defaultAudioOpt,
                    codecLabel = audioCodec,
                    channelsLabel = audioChannels,
                    durationSeconds = if (!isLive) durSec else 0.0,
                    isLive = isLive,
                    isEstimatedSize = true
                )
            }
            return options
        }

    }
}
