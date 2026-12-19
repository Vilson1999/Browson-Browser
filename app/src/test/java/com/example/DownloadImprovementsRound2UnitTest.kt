package com.example

import com.example.downloads.DashRepresentationTrack
import com.example.downloads.DashSegmentRef
import com.example.downloads.DashToMp4Downloader
import com.example.downloads.DownloadBandwidthLimiter
import com.example.downloads.DownloadMetadataUtils
import com.example.downloads.HlsToMp4Downloader
import com.example.downloads.ParsedDashMpd
import com.example.downloads.ParsedHlsPlaylist
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.model.DuplicateResolutionMode
import com.example.model.ExistingDownloadMatch
import com.example.model.PendingDownloadRequest
import com.example.model.PendingDuplicateDownloadPrompt
import com.example.model.StreamQualityOption
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong

class DownloadImprovementsRound2UnitTest {

    @Test
    fun `bandwidth limiter sanitizes and formats speed presets`() {
        assertEquals(listOf(0, 512, 1024, 2048, 5120, 20), DownloadBandwidthLimiter.SPEED_LIMIT_OPTIONS_KBPS)
        assertEquals(20, DownloadBandwidthLimiter.SPEED_LIMIT_OPTIONS_KBPS.last())
        assertEquals(0, DownloadBandwidthLimiter.sanitizeKbps(0))
        assertEquals(0, DownloadBandwidthLimiter.sanitizeKbps(-256))
        assertEquals(20, DownloadBandwidthLimiter.sanitizeKbps(20))
        assertEquals(128, DownloadBandwidthLimiter.sanitizeKbps(32))
        assertEquals(1024, DownloadBandwidthLimiter.sanitizeKbps(1024))
        assertEquals(102_400, DownloadBandwidthLimiter.sanitizeKbps(500_000))

        assertEquals(0L, DownloadBandwidthLimiter.kbpsToBytesPerSec(0))
        assertEquals(20L * 1024L, DownloadBandwidthLimiter.kbpsToBytesPerSec(20))
        assertEquals(512L * 1024L, DownloadBandwidthLimiter.kbpsToBytesPerSec(512))
        assertEquals(2048L * 1024L, DownloadBandwidthLimiter.kbpsToBytesPerSec(2048))

        assertEquals("Unlimited", DownloadBandwidthLimiter.formatLimitLabel(0))
        assertEquals("512 KB/s", DownloadBandwidthLimiter.formatLimitLabel(512))
        assertEquals("1 MB/s", DownloadBandwidthLimiter.formatLimitLabel(1024))
        assertEquals("2 MB/s", DownloadBandwidthLimiter.formatLimitLabel(2048))
        assertEquals("5 MB/s", DownloadBandwidthLimiter.formatLimitLabel(5120))
        assertEquals("Turtle Mode (20 KB/s)", DownloadBandwidthLimiter.formatLimitLabel(20))

        assertEquals(2 * 1024, DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = true))
        assertEquals(64 * 1024, DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = false))
    }

    @Test
    fun `foreground service keeps alive on task removal and throttles duplicate notifications`() {
        assertFalse(com.example.downloads.DownloadForegroundService.shouldKeepAliveOnTaskRemoved(0))
        assertTrue(com.example.downloads.DownloadForegroundService.shouldKeepAliveOnTaskRemoved(1))
        assertTrue(com.example.downloads.DownloadForegroundService.shouldKeepAliveOnTaskRemoved(3))

        assertTrue(
            com.example.downloads.DownloadForegroundService.shouldThrottleNotificationUpdate(
                lastUpdateMs = 1_000L,
                nowMs = 1_300L,
                lastSignature = "1|file.zip|10",
                newSignature = "1|file.zip|10"
            )
        )
        assertFalse(
            com.example.downloads.DownloadForegroundService.shouldThrottleNotificationUpdate(
                lastUpdateMs = 1_000L,
                nowMs = 1_800L,
                lastSignature = "1|file.zip|10",
                newSignature = "1|file.zip|10"
            )
        )
        assertFalse(
            com.example.downloads.DownloadForegroundService.shouldThrottleNotificationUpdate(
                lastUpdateMs = 1_000L,
                nowMs = 1_100L,
                lastSignature = "1|file.zip|10",
                newSignature = "1|file.zip|11"
            )
        )
    }

    @Test
    fun `separate turtle mode limiters do not throttle each other`() {
        val virtualClock = AtomicLong(1_000_000_000L)
        val fileALimiter = DownloadBandwidthLimiter(
            initialKbps = DownloadBandwidthLimiter.TURTLE_MODE_KBPS,
            nanoClock = { virtualClock.get() }
        )
        val fileBLimiter = DownloadBandwidthLimiter(
            initialKbps = DownloadBandwidthLimiter.TURTLE_MODE_KBPS,
            nanoClock = { virtualClock.get() }
        )
        // Consume ~20 KB on file A (1000 ms worth of tokens at 20 KB/s).
        fileALimiter.reserveDelayMs(20 * 1024)
        val fileANextDelay = fileALimiter.reserveDelayMs(2 * 1024)
        assertTrue("File A should be delayed after consuming 20 KB/s budget", fileANextDelay >= 700L)
        // File B has its own separate 20 KB/s budget and should not be delayed by file A.
        val fileBFirstDelay = fileBLimiter.reserveDelayMs(2 * 1024)
        assertEquals(0L, fileBFirstDelay)
    }

    @Test
    fun `bandwidth limiter paces bursts above cap and resets when set unlimited`() = runBlocking {
        val virtualClock = AtomicLong(1_000_000_000L)
        val limiter = DownloadBandwidthLimiter(initialKbps = 0, nanoClock = { virtualClock.get() })
        assertEquals(0L, limiter.reserveDelayMs(128 * 1024))
        limiter.acquire(64 * 1024)

        // Cap at 1024 KB/s (1 MB/s): 250 ms burst window allows ~256 KB immediately,
        // then subsequent chunks accumulate positive delay.
        limiter.setLimitKbps(1024)
        assertEquals(1024L * 1024L, limiter.getLimitBytesPerSec())
        val firstChunkDelay = limiter.reserveDelayMs(512 * 1024)
        assertEquals(0L, firstChunkDelay)
        val secondChunkDelay = limiter.reserveDelayMs(256 * 1024)
        assertTrue("Second chunk within same instant should wait (~250ms), was $secondChunkDelay", secondChunkDelay >= 200L)

        // Resetting to unlimited clears accumulated wait debt immediately.
        limiter.setLimitKbps(0)
        assertEquals(0L, limiter.getLimitBytesPerSec())
        assertEquals(0L, limiter.reserveDelayMs(512 * 1024))
    }

    @Test
    fun `hls master playlist quality extractor orders resolutions descending and includes audio only`() {
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aac",NAME="English",DEFAULT=YES,URI="audio/eng.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=850000,RESOLUTION=854x480,AUDIO="aac"
            480p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5200000,RESOLUTION=1920x1080,AUDIO="aac"
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2600000,RESOLUTION=1280x720,AUDIO="aac"
            720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2100000,RESOLUTION=1280x720,AUDIO="aac"
            720p_alt.m3u8
        """.trimIndent()

        val parsed = HlsToMp4Downloader.parsePlaylist("https://cdn.example.com/live/master.m3u8", masterM3u8)
        assertTrue(parsed is ParsedHlsPlaylist.Master)
        val master = (parsed as ParsedHlsPlaylist.Master).master
        val options = HlsToMp4Downloader.extractMasterQualityOptions(master)

        assertEquals(4, options.size)
        assertEquals("1080p", options[0].label)
        assertEquals("https://cdn.example.com/live/1080p.m3u8", options[0].variantUrl)
        assertEquals("5.2 Mbps", options[0].subtitle)
        assertEquals("720p", options[1].label)
        assertEquals("480p", options[2].label)
        assertTrue(options[3].isAudioOnly)
        assertEquals("Audio Only", options[3].label)
        assertEquals(".m4a", options[3].subtitle)
    }

    @Test
    fun `dash mpd quality extractor filters drm tracks orders heights and includes audio only`() {
        val parsed = ParsedDashMpd(
            baseUrl = "https://cdn.example.com/dash/manifest.mpd",
            durationSeconds = 30.0,
            videoTracks = listOf(
                DashRepresentationTrack(
                    id = "v360",
                    kind = "video",
                    mimeType = "video/mp4",
                    codecs = "avc1.4d401e",
                    width = 640,
                    height = 360,
                    bandwidth = 600_000L,
                    isDrmProtected = false,
                    initSegment = DashSegmentRef("https://cdn.example.com/dash/v360_init.mp4"),
                    segments = listOf(DashSegmentRef("https://cdn.example.com/dash/v360.mp4"))
                ),
                DashRepresentationTrack(
                    id = "v2160_drm",
                    kind = "video",
                    mimeType = "video/mp4",
                    codecs = "avc1.640033",
                    width = 3840,
                    height = 2160,
                    bandwidth = 12_000_000L,
                    isDrmProtected = true,
                    initSegment = null,
                    segments = listOf(DashSegmentRef("https://cdn.example.com/dash/v2160_drm.mp4"))
                ),
                DashRepresentationTrack(
                    id = "v1080",
                    kind = "video",
                    mimeType = "video/mp4",
                    codecs = "avc1.640028",
                    width = 1920,
                    height = 1080,
                    bandwidth = 4_500_000L,
                    isDrmProtected = false,
                    initSegment = null,
                    segments = listOf(DashSegmentRef("https://cdn.example.com/dash/v1080.mp4"))
                ),
                DashRepresentationTrack(
                    id = "v720",
                    kind = "video",
                    mimeType = "video/mp4",
                    codecs = "avc1.4d401f",
                    width = 1280,
                    height = 720,
                    bandwidth = 2_200_000L,
                    isDrmProtected = false,
                    initSegment = null,
                    segments = listOf(DashSegmentRef("https://cdn.example.com/dash/v720.mp4"))
                )
            ),
            audioTracks = listOf(
                DashRepresentationTrack(
                    id = "a128",
                    kind = "audio",
                    mimeType = "audio/mp4",
                    codecs = "mp4a.40.2",
                    width = 0,
                    height = 0,
                    bandwidth = 128_000L,
                    isDrmProtected = false,
                    initSegment = null,
                    segments = listOf(DashSegmentRef("https://cdn.example.com/dash/a128.m4a"))
                )
            )
        )
        val options = DashToMp4Downloader.extractDashQualityOptions(parsed)

        assertEquals(4, options.size)
        assertEquals("1080p", options[0].label)
        assertEquals("v1080", options[0].trackId)
        assertEquals("720p", options[1].label)
        assertEquals("v720", options[1].trackId)
        assertEquals("360p", options[2].label)
        assertEquals("v360", options[2].trackId)
        assertTrue(options[3].isAudioOnly)
        assertEquals("audio_only", options[3].id)
    }

    @Test
    fun `stream filename switching and duplicate filename deduplication preserve extensions`() {
        assertEquals("concert.m4a", DownloadMetadataUtils.ensureM4aFileName("concert.mp4"))
        assertEquals("concert.mp4", DownloadMetadataUtils.ensureMp4FileName("concert.m4a"))
        assertEquals("audio_track.m4a", DownloadMetadataUtils.ensureM4aFileName("audio_track"))

        val tempDir = Files.createTempDirectory("browson_dup_test").toFile()
        try {
            File(tempDir, "movie.mp4").writeText("existing")
            val next1 = DownloadMetadataUtils.deduplicateFileName(
                baseName = "movie.mp4",
                dir = tempDir,
                partFileProvider = { d, name -> File(d, "$name.part") }
            )
            assertEquals("movie (1).mp4", next1)

            val next2 = DownloadMetadataUtils.deduplicateFileName(
                baseName = "movie.mp4",
                dir = tempDir,
                partFileProvider = { d, name -> File(d, "$name.part") },
                reservedFileNames = setOf("movie (1).mp4")
            )
            assertEquals("movie (2).mp4", next2)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `duplicate prompt and stream quality models retain defaults and options cleanly`() {
        val option720 = StreamQualityOption(id = "hls_720", label = "720p", subtitle = "2.5 Mbps", height = 720)
        val audioOnly = StreamQualityOption(id = "audio_only", label = "Audio Only", subtitle = ".m4a", isAudioOnly = true)
        val request = PendingDownloadRequest(
            id = "req-1",
            url = "https://example.com/master.m3u8",
            fileName = "stream.mp4",
            isStreamConversion = true,
            streamQualityOptions = listOf(option720, audioOnly),
            selectedStreamOptionId = audioOnly.id,
            isProbingStreamQualities = false
        )
        val existing = DownloadItem(
            id = "old-1",
            fileName = "stream.m4a",
            url = "https://example.com/master.m3u8",
            totalBytes = 4096L,
            downloadedBytes = 4096L,
            status = DownloadStatus.COMPLETED
        )
        val prompt = PendingDuplicateDownloadPrompt(
            request = request,
            finalFileName = "stream.m4a",
            match = ExistingDownloadMatch(
                existingItem = existing,
                fileExistsOnDisk = true,
                existingUriString = "file:///downloads/stream.m4a",
                existingBytes = 4096L
            ),
            resolvedLocationLabel = "Downloads/Browson"
        )

        assertFalse(request.isProbingStreamQualities)
        assertEquals(audioOnly.id, prompt.request.selectedStreamOptionId)
        assertEquals(4096L, prompt.match.existingBytes)
        assertEquals(DuplicateResolutionMode.KEEP_BOTH.name, "KEEP_BOTH")
        assertEquals(DuplicateResolutionMode.OVERWRITE.name, "OVERWRITE")
    }
}
