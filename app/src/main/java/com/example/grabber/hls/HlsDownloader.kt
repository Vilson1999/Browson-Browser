package com.example.grabber.hls

import android.content.Context
import android.webkit.CookieManager
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DownloadHttpCompat
import com.example.downloads.HlsConversionException
import com.example.downloads.HlsToMp4Downloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object HlsDownloader {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
    private const val DEFAULT_MAX_CONCURRENCY = 4
    private const val DEFAULT_MAX_LIVE_DURATION_MS = 2 * 60 * 60 * 1000L // 2 hours
    private const val MAX_EMPTY_LIVE_POLLS = 10

    private val defaultClient by lazy {
        BrowserDownloadManager.defaultHttpClient().newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private suspend fun httpGet(
        url: String,
        referer: String,
        userAgent: String,
        client: OkHttpClient,
        byteRangeLength: Long? = null,
        byteRangeOffset: Long? = null,
        cookieProvider: (String) -> String? = { target ->
            runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
        },
        isStillActive: () -> Boolean = { true },
        registerCall: (Call) -> Unit = {},
        unregisterCall: (Call) -> Unit = {},
        onThrottleBytes: (suspend (Int) -> Unit)? = null
    ): ByteArray {
        val cookie = cookieProvider(url)
        val profiles = DownloadHttpCompat.buildStreamHeaderFallbackOrder(
            referer = referer.takeIf { it.isNotBlank() },
            hasCookies = !cookie.isNullOrBlank()
        )
        var profileIdx = 0
        var transientAttempt = 0
        var lastError: Throwable? = null
        val maxTransientAttempts = 3
        var totalIterations = 0
        val maxTotalIterations = profiles.size + maxTransientAttempts + 2
        while (totalIterations < maxTotalIterations) {
            totalIterations++
            currentCoroutineContext().ensureActive()
            if (!isStillActive()) throw CancellationException("Download paused or cancelled")
            val profile = profiles[profileIdx.coerceIn(0, profiles.lastIndex)]
            val reqBuilder = Request.Builder().url(url)
            DownloadHttpCompat.applyStreamHeaderProfile(
                builder = reqBuilder,
                url = url,
                userAgent = userAgent.ifBlank { UA },
                referer = referer.takeIf { it.isNotBlank() },
                cookies = cookie,
                profile = profile
            )
            if (byteRangeLength != null && byteRangeLength > 0L) {
                val start = (byteRangeOffset ?: 0L).coerceAtLeast(0L)
                val end = start + byteRangeLength - 1L
                reqBuilder.header("Range", "bytes=$start-$end")
            }
            val activeClient = if (profile.forceHttp1) DownloadHttpCompat.http1ClientFor(client) else client
            val call = activeClient.newCall(reqBuilder.build())
            registerCall(call)
            val watcher = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause != null) runCatching { call.cancel() }
            }
            try {
                return call.execute().use { response ->
                    if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                    val code = response.code
                    if (!response.isSuccessful && code != 206) {
                        if (code == 403 && profileIdx < profiles.lastIndex) {
                            profileIdx++
                            throw RetryProfileException("HTTP 403 retry with fallback profile")
                        }
                        if (DownloadHttpCompat.isRetryableHttpCode(code) && transientAttempt < maxTransientAttempts) {
                            if (code == 502 || code == 504 || code in 520..526) {
                                val http1Idx = profiles.indexOfFirst { it.forceHttp1 }
                                if (http1Idx >= 0 && http1Idx > profileIdx) {
                                    profileIdx = http1Idx
                                } else if (profileIdx < profiles.lastIndex) {
                                    profileIdx++
                                }
                            }
                            val backoff = DownloadHttpCompat.parseRetryAfterMillis(
                                response.header("Retry-After"),
                                maxMs = 3_000L
                            ) ?: when (transientAttempt) {
                                0 -> 450L
                                1 -> 1_100L
                                else -> 2_000L
                            }
                            transientAttempt++
                            throw RetryableHttpException("HTTP $code for $url", backoff)
                        }
                        throw IOException("HTTP $code for $url")
                    }
                    val body = response.body ?: throw IOException("Empty response body for $url")
                    if (onThrottleBytes == null) {
                        body.bytes()
                    } else {
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        body.byteStream().use { input ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                                val read = input.read(buf)
                                if (read == -1) break
                                if (read > 0) {
                                    onThrottleBytes(read)
                                    baos.write(buf, 0, read)
                                }
                            }
                        }
                        baos.toByteArray()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: RetryProfileException) {
                lastError = IOException("HTTP 403 for $url")
            } catch (re: RetryableHttpException) {
                lastError = re
                if (isStillActive()) {
                    delay(re.delayMs)
                }
            } catch (t: Throwable) {
                lastError = t
                if (transientAttempt >= maxTransientAttempts || !isStillActive()) throw t
                if (!profile.forceHttp1 && DownloadHttpCompat.shouldRetryWithHttp1OnFailure(t)) {
                    val http1Idx = profiles.indexOfFirst { it.forceHttp1 }
                    if (http1Idx >= 0 && http1Idx > profileIdx) profileIdx = http1Idx
                }
                val backoff = when (transientAttempt) {
                    0 -> 450L
                    1 -> 1_100L
                    else -> 2_000L
                }
                transientAttempt++
                delay(backoff)
            } finally {
                watcher?.dispose()
                unregisterCall(call)
            }
        }
        throw lastError ?: IOException("Failed to fetch $url")
    }

    private class RetryProfileException(message: String) : IOException(message)
    private class RetryableHttpException(message: String, val delayMs: Long) : IOException(message)

    /**
     * Downloads an HLS media playlist (variant URL) into a single MP4.
     * @param onProgress (segmentsDone, totalSegments)
     */
    suspend fun download(
        context: Context,
        mediaPlaylistUrl: String,
        pageReferer: String,
        output: File,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): Result<Unit> = downloadWithHooks(
        cacheParentDir = context.cacheDir,
        mediaPlaylistUrl = mediaPlaylistUrl,
        playlistBodyOverride = null,
        pageReferer = pageReferer,
        userAgent = UA,
        output = output,
        httpClient = defaultClient,
        onSegmentProgress = onProgress
    ).map { Unit }

    /**
     * Downloads a subtitle HLS playlist (`.m3u8`) or direct `.vtt` file and merges cues
     * into a single clean sidecar WebVTT file.
     */
    suspend fun downloadSubtitleVtt(
        subtitleUrl: String,
        outputVttFile: File,
        pageReferer: String,
        userAgent: String = UA,
        httpClient: OkHttpClient = defaultClient,
        cookieProvider: (String) -> String? = { target ->
            runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
        },
        isStillActive: () -> Boolean = { true },
        registerCall: (Call) -> Unit = {},
        unregisterCall: (Call) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val body = httpGet(
                url = subtitleUrl,
                referer = pageReferer,
                userAgent = userAgent,
                client = httpClient,
                cookieProvider = cookieProvider,
                isStillActive = isStillActive,
                registerCall = registerCall,
                unregisterCall = unregisterCall
            ).decodeToString()

            val merged = if (body.contains("#EXTM3U", ignoreCase = true)) {
                val subPlaylist = HlsMediaPlaylistParser.parse(subtitleUrl, body)
                if (subPlaylist.segments.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Subtitle playlist has no segments"))
                }
                val cueTexts = mutableListOf<String>()
                for (seg in subPlaylist.segments) {
                    if (!isStillActive()) throw CancellationException("Subtitle download cancelled")
                    val raw = runCatching {
                        httpGet(
                            url = seg.url,
                            referer = pageReferer,
                            userAgent = userAgent,
                            client = httpClient,
                            byteRangeLength = seg.byteRangeLength,
                            byteRangeOffset = seg.byteRangeOffset,
                            cookieProvider = cookieProvider,
                            isStillActive = isStillActive,
                            registerCall = registerCall,
                            unregisterCall = unregisterCall
                        )
                    }.getOrNull() ?: continue
                    val decrypted = seg.key?.let { k ->
                        runCatching {
                            val key = Aes128.fetchKey(
                                keyUrl = k.keyUrl,
                                referer = pageReferer,
                                userAgent = userAgent.ifBlank { UA },
                                client = httpClient,
                                cookie = cookieProvider(k.keyUrl)
                            )
                            Aes128.decrypt(raw, key, Aes128.ivFor(seg))
                        }.getOrNull()
                    } ?: raw
                    val text = decrypted.decodeToString()
                    if (text.contains("-->")) {
                        cueTexts += text
                    }
                }
                if (cueTexts.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("No subtitle cues found"))
                }
                HlsMediaPlaylistParser.mergeWebVttSegments(cueTexts)
            } else if (body.contains("-->")) {
                HlsMediaPlaylistParser.mergeWebVttSegments(listOf(body))
            } else {
                return@withContext Result.failure(IllegalStateException("Unsupported subtitle format"))
            }

            outputVttFile.parentFile?.mkdirs()
            outputVttFile.writeText(merged, Charsets.UTF_8)
            Result.success(outputVttFile)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    /**
     * Downloads and segment-by-segment remuxes an HLS media playlist using parallel segment
     * prefetch with strict in-order muxing, resumable checkpoints, and optional live recording mode.
     */
    suspend fun downloadWithHooks(
        cacheParentDir: File,
        mediaPlaylistUrl: String,
        playlistBodyOverride: String? = null,
        pageReferer: String,
        userAgent: String,
        output: File,
        httpClient: OkHttpClient = defaultClient,
        audioOnly: Boolean = false,
        maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
        resumeEnabled: Boolean = true,
        shouldStopLive: (() -> Boolean)? = null,
        onLiveRecordingStateChanged: ((Boolean) -> Unit)? = null,
        maxLiveDurationMs: Long = DEFAULT_MAX_LIVE_DURATION_MS,
        cookieProvider: (String) -> String? = { target ->
            runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
        },
        isStillActive: () -> Boolean = { true },
        registerCall: (Call) -> Unit = {},
        unregisterCall: (Call) -> Unit = {},
        onThrottleBytes: (suspend (Int) -> Unit)? = null,
        onSegmentProgress: (Int, Int) -> Unit = { _, _ -> },
        onBytesProgress: suspend (downloadedBytes: Long, estimatedTotalBytes: Long) -> Unit = { _, _ -> }
    ): Result<Int> = withContext(Dispatchers.IO) {
        val cache = if (resumeEnabled) {
            File(cacheParentDir, "hls_seg_resume").apply { mkdirs() }
        } else {
            File(cacheParentDir, "hls_seg_${System.nanoTime()}").apply { mkdirs() }
        }
        var muxer: TsToMp4Muxer? = null
        var completedCleanly = false
        var liveRecordingActive = false
        try {
            val text = if (!playlistBodyOverride.isNullOrBlank()) {
                playlistBodyOverride
            } else {
                httpGet(
                    url = mediaPlaylistUrl,
                    referer = pageReferer,
                    userAgent = userAgent,
                    client = httpClient,
                    cookieProvider = cookieProvider,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall
                ).decodeToString()
            }
            if (!text.contains("#EXTM3U", ignoreCase = true)) {
                return@withContext Result.failure(IllegalStateException("Not a playlist"))
            }
            val initialPlaylist = HlsMediaPlaylistParser.parse(mediaPlaylistUrl, text)
            if (initialPlaylist.isMasterPlaylist) {
                return@withContext Result.failure(IllegalStateException("Expected media playlist, got master playlist"))
            }
            if (initialPlaylist.segments.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("No segments"))
            }
            initialPlaylist.segments.firstOrNull { !it.unsupportedDrmMethod.isNullOrBlank() }?.let { drmSeg ->
                return@withContext Result.failure(
                    HlsConversionException("DRM-protected stream (${drmSeg.unsupportedDrmMethod}) cannot be converted to MP4")
                )
            }

            output.parentFile?.mkdirs()
            if (output.exists()) output.delete()

            val initMapCache = ConcurrentHashMap<String, ByteArray>()
            val activeMuxer = TsToMp4Muxer(output, audioOnly = audioOnly)
            muxer = activeMuxer

            suspend fun fetchPreparedSegment(seg: HlsSegment, targetFile: File): Long {
                val segRaw = httpGet(
                    url = seg.url,
                    referer = pageReferer,
                    userAgent = userAgent,
                    client = httpClient,
                    byteRangeLength = seg.byteRangeLength,
                    byteRangeOffset = seg.byteRangeOffset,
                    cookieProvider = cookieProvider,
                    isStillActive = isStillActive,
                    registerCall = registerCall,
                    unregisterCall = unregisterCall,
                    onThrottleBytes = onThrottleBytes
                )
                val decrypted = seg.key?.let { k ->
                    val key = Aes128.fetchKey(
                        keyUrl = k.keyUrl,
                        referer = pageReferer,
                        userAgent = userAgent.ifBlank { UA },
                        client = httpClient,
                        cookie = cookieProvider(k.keyUrl)
                    )
                    Aes128.decrypt(segRaw, key, Aes128.ivFor(seg))
                } ?: segRaw
                val cleanSeg = HlsToMp4Downloader.normalizeSegmentPayload(decrypted)

                val payload = if (seg.map != null) {
                    val mapKey = "${seg.map.url}|${seg.map.byteRangeLength ?: -1}|${seg.map.byteRangeOffset ?: -1}"
                    val initBytes = initMapCache[mapKey] ?: httpGet(
                        url = seg.map.url,
                        referer = pageReferer,
                        userAgent = userAgent,
                        client = httpClient,
                        byteRangeLength = seg.map.byteRangeLength,
                        byteRangeOffset = seg.map.byteRangeOffset,
                        cookieProvider = cookieProvider,
                        isStillActive = isStillActive,
                        registerCall = registerCall,
                        unregisterCall = unregisterCall,
                        onThrottleBytes = onThrottleBytes
                    ).also { initMapCache[mapKey] = it }
                    initBytes + cleanSeg
                } else {
                    cleanSeg
                }
                val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                tmp.writeBytes(payload)
                if (targetFile.exists()) targetFile.delete()
                if (!tmp.renameTo(targetFile)) {
                    targetFile.writeBytes(payload)
                    tmp.delete()
                }
                return payload.size.toLong()
            }

            // Live stream recording mode when playlist has no #EXT-X-ENDLIST and caller provides a stop hook.
            if (!initialPlaylist.endList && shouldStopLive != null) {
                liveRecordingActive = true
                onLiveRecordingStateChanged?.invoke(true)
                val seenSequences = LinkedHashSet<Long>()
                var currentPlaylist = initialPlaylist
                var totalBytes = 0L
                var emptyPolls = 0
                val startMs = System.currentTimeMillis()
                var segCounter = 0

                while (isStillActive() && !shouldStopLive() && (System.currentTimeMillis() - startMs) < maxLiveDurationMs) {
                    val newSegments = currentPlaylist.segments.filter { seenSequences.add(it.sequence) }
                    if (newSegments.isEmpty()) {
                        if (currentPlaylist.endList) break
                        emptyPolls++
                        if (emptyPolls >= MAX_EMPTY_LIVE_POLLS) break
                    } else {
                        emptyPolls = 0
                        for (seg in newSegments) {
                            if (!isStillActive() || shouldStopLive()) break
                            val ext = if (seg.map != null) "mp4" else "ts"
                            val segFile = File(cache, "live_${seg.sequence}.$ext")
                            try {
                                val written = fetchPreparedSegment(seg, segFile)
                                activeMuxer.appendSegment(segFile, seg)
                                segFile.delete()
                                totalBytes += written
                                segCounter++
                                onSegmentProgress(segCounter, segCounter + 1)
                                onBytesProgress(totalBytes, totalBytes + 256 * 1024L)
                            } catch (ce: CancellationException) {
                                runCatching { segFile.delete() }
                                throw ce
                            } catch (_: Exception) {
                                runCatching { segFile.delete() }
                            }
                        }
                    }
                    if (currentPlaylist.endList || !isStillActive() || shouldStopLive()) break
                    val pollDelayMs = ((currentPlaylist.targetDurationSec * 1000.0) / 2.0)
                        .toLong()
                        .coerceIn(1500L, 6000L)
                    delay(pollDelayMs)
                    if (!isStillActive() || shouldStopLive()) break
                    val nextText = runCatching {
                        httpGet(
                            url = mediaPlaylistUrl,
                            referer = pageReferer,
                            userAgent = userAgent,
                            client = httpClient,
                            cookieProvider = cookieProvider,
                            isStillActive = { isStillActive() && !shouldStopLive() },
                            registerCall = registerCall,
                            unregisterCall = unregisterCall
                        ).decodeToString()
                    }.getOrNull() ?: continue
                    if (nextText.contains("#EXTM3U", ignoreCase = true)) {
                        val reparsed = HlsMediaPlaylistParser.parse(mediaPlaylistUrl, nextText)
                        if (reparsed.segments.isNotEmpty()) {
                            currentPlaylist = reparsed
                        }
                    }
                }

                activeMuxer.finish()
                muxer = null
                liveRecordingActive = false
                onLiveRecordingStateChanged?.invoke(false)
                if (!activeMuxer.wroteAnySample || !output.exists() || output.length() <= 0L) {
                    output.delete()
                    return@withContext Result.failure(HlsConversionException("Live recording contained no playable media frames"))
                }
                completedCleanly = true
                return@withContext Result.success(activeMuxer.appendedSegmentCount)
            }

            // VOD mode: parallel prefetch with strict in-order muxing + resumable checkpoints.
            val segments = initialPlaylist.segments
            val totalSegments = segments.size
            val windowSize = maxConcurrency.coerceIn(1, 8)
            val semaphore = Semaphore(windowSize)
            val resumeState = if (resumeEnabled) HlsResumeStore.load(cache, mediaPlaylistUrl) else null
            val completedIndices = resumeState?.completedIndices
                ?.filterTo(mutableSetOf()) { idx ->
                    val seg = segments.getOrNull(idx) ?: return@filterTo false
                    val ext = if (seg.map != null) "mp4" else "ts"
                    val f = File(cache, "s$idx.$ext")
                    f.exists() && f.length() > 0L
                } ?: mutableSetOf()
            if (resumeEnabled && resumeState != null && completedIndices.size != resumeState.completedIndices.size) {
                HlsResumeStore.save(cache, mediaPlaylistUrl, totalSegments, completedIndices)
            }
            var totalBytes = 0L
            var skippedSegments = 0

            coroutineScope {
                var nextPrefetchIdx = 0
                val inFlight = ArrayDeque<Pair<Int, kotlinx.coroutines.Deferred<Long?>>>()

                fun enqueueUpToWindow() {
                    while (nextPrefetchIdx < totalSegments && inFlight.size < windowSize) {
                        val idx = nextPrefetchIdx++
                        val seg = segments[idx]
                        val ext = if (seg.map != null) "mp4" else "ts"
                        val segFile = File(cache, "s$idx.$ext")
                        val deferred = async(Dispatchers.IO) {
                            semaphore.withPermit {
                                currentCoroutineContext().ensureActive()
                                if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                                if (resumeEnabled && idx in completedIndices && segFile.exists() && segFile.length() > 0L) {
                                    return@withPermit segFile.length()
                                }
                                var lastSegError: Exception? = null
                                for (segAttempt in 0..1) {
                                    currentCoroutineContext().ensureActive()
                                    if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                                    try {
                                        val size = fetchPreparedSegment(seg, segFile)
                                        if (resumeEnabled) {
                                            HlsResumeStore.markCompleted(cache, mediaPlaylistUrl, totalSegments, idx)
                                        }
                                        return@withPermit size
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (e: Exception) {
                                        lastSegError = e
                                        runCatching { segFile.delete() }
                                        if (segAttempt == 0 && isStillActive()) {
                                            delay(350L)
                                        }
                                    }
                                }
                                if (lastSegError != null) {
                                    runCatching { segFile.delete() }
                                }
                                null
                            }
                        }
                        inFlight.addLast(idx to deferred)
                    }
                }

                enqueueUpToWindow()
                while (inFlight.isNotEmpty()) {
                    currentCoroutineContext().ensureActive()
                    if (!isStillActive()) throw CancellationException("Download paused or cancelled")
                    val (idx, deferred) = inFlight.removeFirst()
                    val seg = segments[idx]
                    val ext = if (seg.map != null) "mp4" else "ts"
                    val segFile = File(cache, "s$idx.$ext")
                    val segBytes = deferred.await()
                    if (segBytes != null && segFile.exists() && segFile.length() > 0L) {
                        activeMuxer.appendSegment(segFile, seg)
                        totalBytes += segBytes
                        segFile.delete()
                        if (resumeEnabled) {
                            HlsResumeStore.unmarkCompleted(cache, mediaPlaylistUrl, idx)
                        }
                    } else {
                        skippedSegments++
                    }
                    val done = idx + 1
                    val estimatedTotal = if (done < totalSegments) {
                        ((totalBytes.toDouble() / done.toDouble()) * totalSegments)
                            .toLong()
                            .coerceAtLeast(totalBytes + 1024L)
                    } else {
                        maxOf(totalBytes, 1L)
                    }
                    onSegmentProgress(done, totalSegments)
                    onBytesProgress(totalBytes, estimatedTotal)
                    enqueueUpToWindow()
                }
            }

            activeMuxer.finish()
            muxer = null
            if (!activeMuxer.wroteAnySample || !output.exists() || output.length() <= 0L) {
                output.delete()
                return@withContext Result.failure(
                    HlsConversionException(
                        if (skippedSegments >= totalSegments) "All HLS segments failed to download"
                        else "Stream contained no playable media frames"
                    )
                )
            }
            completedCleanly = true
            HlsResumeStore.clear(cache)
            Result.success(activeMuxer.appendedSegmentCount)
        } catch (ce: CancellationException) {
            muxer?.finish()
            muxer = null
            output.delete()
            if (liveRecordingActive) onLiveRecordingStateChanged?.invoke(false)
            throw ce
        } catch (e: Exception) {
            muxer?.finish()
            muxer = null
            output.delete()
            if (liveRecordingActive) onLiveRecordingStateChanged?.invoke(false)
            Result.failure(e)
        } finally {
            if (completedCleanly || !resumeEnabled) {
                cache.deleteRecursively()
            }
        }
    }
}
