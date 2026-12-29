package com.example

import com.example.grabber.hls.Aes128
import com.example.grabber.hls.AesKeyInfo
import com.example.grabber.hls.HlsDownloader
import com.example.grabber.hls.HlsMediaPlaylistParser
import com.example.grabber.hls.HlsSegment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HlsGrabberTest {

    @Test
    fun `HlsMediaPlaylistParser parses sequence, AES-128 key, explicit IV, MAP, BYTERANGE, discontinuity, and ENDLIST`() {
        val m3u8 = """
            #EXTM3U
            #EXT-X-VERSION:7
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:42
            #EXT-X-MAP:URI="init.mp4",BYTERANGE="720@0"
            #EXT-X-KEY:METHOD=AES-128,URI="/keys/video.key",IV=0x000000000000000000000000000000AA
            #EXTINF:4.5,
            seg_0.m4s
            #EXT-X-DISCONTINUITY
            #EXT-X-KEY:METHOD=NONE
            #EXT-X-BYTERANGE:1024@720
            #EXTINF:3.25,
            https://other.cdn.example/seg_1.m4s
            #EXT-X-ENDLIST
        """.trimIndent()

        val parsed = HlsMediaPlaylistParser.parse(
            playlistUrl = "https://stream.example.org/videos/ep1/index.m3u8?token=xyz",
            text = m3u8
        )

        assertFalse(parsed.isMasterPlaylist)
        assertTrue(parsed.endList)
        assertEquals(42L, parsed.mediaSequence)
        assertEquals(2, parsed.segments.size)
        assertEquals(7.75, parsed.totalDurationSec, 0.001)

        val seg0 = parsed.segments[0]
        assertEquals("https://stream.example.org/videos/ep1/seg_0.m4s", seg0.url)
        assertEquals(42L, seg0.sequence)
        assertEquals(4.5, seg0.durationSec, 0.001)
        assertFalse(seg0.discontinuity)
        assertNotNull(seg0.map)
        assertEquals("https://stream.example.org/videos/ep1/init.mp4", seg0.map?.url)
        assertEquals(720L, seg0.map?.byteRangeLength)
        assertEquals(0L, seg0.map?.byteRangeOffset)
        assertNotNull(seg0.key)
        assertEquals("https://stream.example.org/keys/video.key", seg0.key?.keyUrl)
        assertEquals(0xAA.toByte(), seg0.key?.iv?.last())

        val seg1 = parsed.segments[1]
        assertEquals("https://other.cdn.example/seg_1.m4s", seg1.url)
        assertEquals(43L, seg1.sequence)
        assertTrue(seg1.discontinuity)
        assertNull(seg1.key)
        assertEquals(1024L, seg1.byteRangeLength)
        assertEquals(720L, seg1.byteRangeOffset)
    }

    @Test
    fun `HlsMediaPlaylistParser detects master playlists and unsupported DRM methods`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720
            720p.m3u8
        """.trimIndent()
        val parsedMaster = HlsMediaPlaylistParser.parse("https://cdn.example/master.m3u8", master)
        assertTrue(parsedMaster.isMasterPlaylist)
        assertTrue(parsedMaster.segments.isEmpty())

        val drmPlaylist = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://drm.example/key"
            #EXTINF:4.0,
            seg0.ts
            #EXT-X-ENDLIST
        """.trimIndent()
        val parsedDrm = HlsMediaPlaylistParser.parse("https://cdn.example/drm.m3u8", drmPlaylist)
        assertEquals("SAMPLE-AES", parsedDrm.segments.single().unsupportedDrmMethod)
    }

    @Test
    fun `Aes128 derives explicit and sequence IVs and decrypts CBC payload`() {
        val key = "FEDCBA9876543210".toByteArray(Charsets.US_ASCII)
        val plain = "Hello Browson HLS Video Grabber!".toByteArray(Charsets.UTF_8)

        val seqSeg = HlsSegment(
            url = "https://cdn.example/s1.ts",
            durationSec = 4.0,
            sequence = 0x0102L,
            key = AesKeyInfo(keyUrl = "https://cdn.example/k.bin", iv = null),
            map = null,
            discontinuity = false
        )
        val seqIv = Aes128.ivFor(seqSeg)
        assertEquals(16, seqIv.size)
        assertEquals(0x01.toByte(), seqIv[14])
        assertEquals(0x02.toByte(), seqIv[15])

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(seqIv))
        val encrypted = cipher.doFinal(plain)
        assertArrayEquals(plain, Aes128.decrypt(encrypted, key, seqIv))
    }

    @Test
    fun `HlsDownloader fails clearly on non-playlist and DRM playlists`() = runBlocking {
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            repeat(2) {
                runCatching {
                    serverSocket.accept().use { sock ->
                        val reader = sock.getInputStream().bufferedReader()
                        val path = reader.readLine()?.substringAfter(' ')?.substringBefore(' ').orEmpty()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                        }
                        val body = if (path.contains("drm")) {
                            "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://k\"\n#EXTINF:4.0,\ns0.ts\n#EXT-X-ENDLIST"
                        } else {
                            "<html>not a playlist</html>"
                        }.toByteArray(Charsets.UTF_8)
                        val hdr = ("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                            .toByteArray(Charsets.US_ASCII)
                        sock.getOutputStream().write(hdr)
                        sock.getOutputStream().write(body)
                        sock.getOutputStream().flush()
                    }
                }
            }
        }
        val tmpDir = kotlin.io.path.createTempDirectory("hls_grabber_test_").toFile()
        try {
            val nonPlaylistResult = HlsDownloader.downloadWithHooks(
                cacheParentDir = tmpDir,
                mediaPlaylistUrl = "http://127.0.0.1:$port/page.html",
                pageReferer = "https://example.org",
                userAgent = "TestUA",
                output = File(tmpDir, "out1.mp4")
            )
            assertTrue(nonPlaylistResult.isFailure)

            val drmResult = HlsDownloader.downloadWithHooks(
                cacheParentDir = tmpDir,
                mediaPlaylistUrl = "http://127.0.0.1:$port/drm.m3u8",
                pageReferer = "https://example.org",
                userAgent = "TestUA",
                output = File(tmpDir, "out2.mp4")
            )
            assertTrue(drmResult.isFailure)
            assertTrue(drmResult.exceptionOrNull()?.message?.contains("DRM", ignoreCase = true) == true)
        } finally {
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `HlsDownloader retries HTTP 403 without Origin and HTTP 503 when fetching playlist`() = runBlocking {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { s ->
                            val reader = s.getInputStream().bufferedReader()
                            reader.readLine()
                            var hasOrigin = false
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Origin:", ignoreCase = true)) hasOrigin = true
                            }
                            val n = attempts.incrementAndGet()
                            val (status, body) = when {
                                hasOrigin -> "403 Forbidden" to ByteArray(0)
                                n == 2 -> "503 Service Unavailable" to ByteArray(0)
                                else -> "200 OK" to "#EXTM3U\n#EXT-X-KEY:METHOD=SAMPLE-AES,URI=\"skd://k\"\n#EXTINF:2.0,\ns0.ts\n#EXT-X-ENDLIST"
                                    .toByteArray(Charsets.UTF_8)
                            }
                            val hdr = ("HTTP/1.1 $status\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(Charsets.US_ASCII)
                            s.getOutputStream().write(hdr)
                            s.getOutputStream().write(body)
                            s.getOutputStream().flush()
                        }
                    }
                }
            }
        }
        val tmpDir = kotlin.io.path.createTempDirectory("hls_retry_grabber_").toFile()
        try {
            val result = HlsDownloader.downloadWithHooks(
                cacheParentDir = tmpDir,
                mediaPlaylistUrl = "http://127.0.0.1:$port/retry.m3u8",
                pageReferer = "https://strict.example.org/watch",
                userAgent = "TestUA",
                output = File(tmpDir, "out.mp4")
            )
            // After retrying 403 (dropped Origin) and 503, it must successfully read the playlist and report DRM.
            assertTrue(result.isFailure)
            assertTrue(
                "Expected DRM error after retry, got: ${result.exceptionOrNull()?.message}",
                result.exceptionOrNull()?.message?.contains("DRM", ignoreCase = true) == true
            )
            assertTrue("Expected at least 3 attempts, got ${attempts.get()}", attempts.get() >= 3)
        } finally {
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `HlsMediaPlaylistParser parses subtitles, merges WebVTT cues, and reads live target duration`() {
        val master = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="English",LANGUAGE="en",DEFAULT=YES,AUTOSELECT=YES,URI="subs/en.m3u8"
            #EXT-X-MEDIA:TYPE=SUBTITLES,GROUP-ID="subs",NAME="Spanish",LANGUAGE="es",DEFAULT=NO,URI="/subs/es.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1800000,RESOLUTION=1280x720,SUBTITLES="subs"
            720p.m3u8
        """.trimIndent()
        val parsedMaster = HlsMediaPlaylistParser.parse("https://cdn.example/video/master.m3u8", master)
        assertTrue(parsedMaster.isMasterPlaylist)
        assertEquals(2, parsedMaster.subtitleTracks.size)
        assertEquals("https://cdn.example/video/subs/en.m3u8", parsedMaster.subtitleTracks[0].url)
        assertTrue(parsedMaster.subtitleTracks[0].isDefault)
        assertEquals("https://cdn.example/subs/es.m3u8", parsedMaster.subtitleTracks[1].url)
        assertEquals("es", parsedMaster.subtitleTracks[1].language)

        val merged = HlsMediaPlaylistParser.mergeWebVttSegments(
            listOf(
                "WEBVTT\n\nNOTE header\n\n00:00:01.000 --> 00:00:03.000\nHello world\n",
                "WEBVTT\n\n00:00:01.000 --> 00:00:03.000\nHello world\n\n00:00:03.500 --> 00:00:06.000\nSecond cue\n"
            )
        )
        assertTrue(merged.startsWith("WEBVTT\n\n"))
        assertEquals(1, Regex("Hello world").findAll(merged).count())
        assertTrue(merged.contains("00:00:03.500 --> 00:00:06.000"))
        assertFalse(merged.contains("NOTE header"))

        val livePlaylist = """
            #EXTM3U
            #EXT-X-TARGETDURATION:6
            #EXT-X-MEDIA-SEQUENCE:100
            #EXTINF:5.5,
            live_100.ts
        """.trimIndent()
        val parsedLive = HlsMediaPlaylistParser.parse("https://live.example/stream.m3u8", livePlaylist)
        assertFalse(parsedLive.endList)
        assertEquals(6.0, parsedLive.targetDurationSec, 0.001)
        assertEquals(100L, parsedLive.mediaSequence)
    }

    @Test
    fun `TsToMp4Muxer computeSegmentBasePts picks minimum PTS for B-frame reordering`() {
        val reordered = listOf(2_000_000L, 1_966_667L, 1_933_333L, 2_033_333L, 2_066_667L)
        assertEquals(1_933_333L, com.example.grabber.hls.TsToMp4Muxer.computeSegmentBasePts(reordered))
        assertEquals(0L, com.example.grabber.hls.TsToMp4Muxer.computeSegmentBasePts(emptyList()))
        assertEquals(0L, com.example.grabber.hls.TsToMp4Muxer.computeSegmentBasePts(listOf(-500L, 1000L)))
    }

    @Test
    fun `TsToMp4Muxer resolveSegmentTrackBases preserves normal AV sync and isolates severe skew`() {
        val synced = com.example.grabber.hls.TsToMp4Muxer.resolveSegmentTrackBases(
            mapOf("video" to 1_450_000L, "audio" to 1_400_000L)
        )
        assertEquals(1_400_000L, synced["video"])
        assertEquals(1_400_000L, synced["audio"])

        val skewed = com.example.grabber.hls.TsToMp4Muxer.resolveSegmentTrackBases(
            mapOf("video" to 10_000_000L, "audio" to 1_000_000L)
        )
        assertEquals(10_000_000L, skewed["video"])
        assertEquals(1_000_000L, skewed["audio"])

        val single = com.example.grabber.hls.TsToMp4Muxer.resolveSegmentTrackBases(
            mapOf("video" to 500_000L)
        )
        assertEquals(500_000L, single["video"])
    }

    @Test
    fun `HlsResumeStore persists, guards against URL mismatch, and clears checkpoints`() {
        val tmpDir = kotlin.io.path.createTempDirectory("hls_resume_test_").toFile()
        try {
            val urlA = "https://cdn.example/a/index.m3u8"
            val urlB = "https://cdn.example/b/index.m3u8"
            com.example.grabber.hls.HlsResumeStore.markCompleted(tmpDir, urlA, 10, 0)
            com.example.grabber.hls.HlsResumeStore.markCompleted(tmpDir, urlA, 10, 2)
            com.example.grabber.hls.HlsResumeStore.markCompleted(tmpDir, urlA, 10, 5)

            val loadedA = com.example.grabber.hls.HlsResumeStore.load(tmpDir, urlA)
            assertEquals(10, loadedA.totalSegments)
            assertEquals(setOf(0, 2, 5), loadedA.completedIndices)

            val mismatch = com.example.grabber.hls.HlsResumeStore.load(tmpDir, urlB)
            assertTrue(mismatch.completedIndices.isEmpty())

            com.example.grabber.hls.HlsResumeStore.unmarkCompleted(tmpDir, urlA, 2)
            assertEquals(setOf(0, 5), com.example.grabber.hls.HlsResumeStore.load(tmpDir, urlA).completedIndices)

            com.example.grabber.hls.HlsResumeStore.clear(tmpDir)
            assertTrue(com.example.grabber.hls.HlsResumeStore.load(tmpDir, urlA).completedIndices.isEmpty())
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `HlsDownloader downloadSubtitleVtt fetches and merges subtitle HLS playlist`() = runBlocking {
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        sock.use { s ->
                            val reader = s.getInputStream().bufferedReader()
                            val path = reader.readLine()?.substringAfter(' ')?.substringBefore(' ').orEmpty()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                            }
                            val body = when {
                                path.endsWith("sub.m3u8") -> "#EXTM3U\n#EXTINF:4.0,\nc1.vtt\n#EXTINF:4.0,\nc2.vtt\n#EXT-X-ENDLIST"
                                path.endsWith("c1.vtt") -> "WEBVTT\n\n00:00:00.500 --> 00:00:02.000\nLine one\n"
                                path.endsWith("c2.vtt") -> "WEBVTT\n\n00:00:02.500 --> 00:00:04.000\nLine two\n"
                                else -> ""
                            }.toByteArray(Charsets.UTF_8)
                            val hdr = ("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                .toByteArray(Charsets.US_ASCII)
                            s.getOutputStream().write(hdr)
                            s.getOutputStream().write(body)
                            s.getOutputStream().flush()
                        }
                    }
                }
            }
        }
        val tmpDir = kotlin.io.path.createTempDirectory("hls_sub_test_").toFile()
        try {
            val outVtt = File(tmpDir, "movie.vtt")
            val result = HlsDownloader.downloadSubtitleVtt(
                subtitleUrl = "http://127.0.0.1:$port/sub.m3u8",
                outputVttFile = outVtt,
                pageReferer = "https://example.org",
                userAgent = "TestUA"
            )
            assertTrue(result.isSuccess)
            val text = outVtt.readText(Charsets.UTF_8)
            assertTrue(text.startsWith("WEBVTT"))
            assertTrue(text.contains("Line one"))
            assertTrue(text.contains("Line two"))
        } finally {
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun `DownloadItem computes kind, progress, and displaySize accurately`() {
        val streamItem = com.example.model.DownloadItem(
            id = "s1",
            fileName = "ep1-1080p.mp4",
            url = "https://cdn.example/master.m3u8",
            totalBytes = -1L,
            downloadedBytes = 1024L * 1024L,
            status = com.example.model.DownloadStatus.RUNNING,
            qualityLabel = "1080p",
            estimatedBytes = 128L * 1024L * 1024L
        )
        assertEquals(com.example.model.DownloadKind.STREAM, streamItem.kind)
        assertEquals(-1f, streamItem.progress, 0.01f)
        assertEquals("~128.0 MB", streamItem.displaySize)

        val completedStream = streamItem.copy(
            status = com.example.model.DownloadStatus.COMPLETED,
            totalBytes = 120L * 1024L * 1024L,
            downloadedBytes = 120L * 1024L * 1024L
        )
        assertEquals(100f, completedStream.progress, 0.01f)
        assertEquals("120.0 MB", completedStream.displaySize)

        val unknownNormal = com.example.model.DownloadItem(
            id = "n1",
            fileName = "archive.zip",
            url = "https://files.example/archive.zip",
            totalBytes = -1L,
            downloadedBytes = 0L
        )
        assertEquals(com.example.model.DownloadKind.NORMAL, unknownNormal.kind)
        assertEquals("Unknown size", unknownNormal.displaySize)
    }

    @Test
    fun `HlsDownloader rotates past 3 HTTP 403s and recovers from HTTP 502`() = runBlocking {
        val playlistHits = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(isDaemon = true) {
            while (!serverSocket.isClosed) {
                val sock = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        sock.use { s ->
                            val reader = s.getInputStream().bufferedReader()
                            val path = reader.readLine()?.substringAfter(' ')?.substringBefore(' ').orEmpty()
                            var ref: String? = null
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Referer:", ignoreCase = true)) {
                                    ref = line.substringAfter(':').trim()
                                }
                            }
                            val out = s.getOutputStream()
                            when {
                                path.endsWith("sub_403_502.m3u8") -> {
                                    val hit = playlistHits.incrementAndGet()
                                    if (hit == 1) {
                                        out.write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                    } else if (ref != null) {
                                        // Force rotation through profiles until no-Referer profile arrives (beyond attempt 3!)
                                        out.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                    } else {
                                        val body = "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\nRecovered\n".toByteArray()
                                        out.write("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                                        out.write(body)
                                    }
                                }
                                else -> out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                            }
                            out.flush()
                        }
                    }
                }
            }
        }
        val tmpDir = kotlin.io.path.createTempDirectory("hls_403_502_test_").toFile()
        try {
            val outVtt = File(tmpDir, "recovered.vtt")
            val result = HlsDownloader.downloadSubtitleVtt(
                subtitleUrl = "http://127.0.0.1:$port/sub_403_502.m3u8",
                outputVttFile = outVtt,
                pageReferer = "https://toono.app/episode/sample-1x1/",
                userAgent = "TestUA"
            )
            assertTrue("Expected success after 502 + repeated 403 rotations, hits=${playlistHits.get()}, err=${result.exceptionOrNull()}", result.isSuccess)
            assertTrue(outVtt.readText().contains("Recovered"))
        } finally {
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
            tmpDir.deleteRecursively()
        }
    }
}
