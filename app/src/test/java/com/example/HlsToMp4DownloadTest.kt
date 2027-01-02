package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.downloads.DownloadRepository
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.downloads.DashToMp4Downloader
import com.example.downloads.HlsConversionException
import com.example.downloads.HlsMp4MuxerEngine
import com.example.downloads.HlsToMp4Downloader
import com.example.downloads.ParsedHlsPlaylist
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.BrowserViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HlsToMp4DownloadTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private lateinit var context: Context
    private lateinit var database: BrowsonDatabase
    private lateinit var repository: DownloadRepository

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        ensureTestNetworkConnected(context)
        database = Room.inMemoryDatabaseBuilder(context, BrowsonDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DownloadRepository(database.downloadDao())
    }

    @After
    fun teardown() {
        database.close()
        Dispatchers.resetMain()
    }

    @Test
    fun `parsePlaylist selects highest resolution master variant and matching default audio rendition`() {
        val masterBody = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Japanese",LANGUAGE="ja",DEFAULT=YES,AUTOSELECT=YES,URI="audio/jpn.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=NO,AUTOSELECT=NO,URI="audio/eng.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=854x480,AUDIO="aud"
            480p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,AUDIO="aud"
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720,AUDIO="aud"
            720p/index.m3u8
        """.trimIndent()

        val parsed = HlsToMp4Downloader.parsePlaylist(
            baseUrl = "https://cdn.example.org/watch/ep16/master.m3u8?token=abc",
            playlistBody = masterBody
        )
        assertTrue(parsed is ParsedHlsPlaylist.Master)
        val master = (parsed as ParsedHlsPlaylist.Master).master
        val best = HlsToMp4Downloader.pickBestVariant(master.variants)
        assertNotNull(best)
        assertEquals("https://cdn.example.org/watch/ep16/1080p/index.m3u8", best!!.url)
        assertEquals(1920, best.width)
        assertEquals(1080, best.height)

        val audioUri = HlsToMp4Downloader.selectAudioRenditionUri(master, best)
        assertEquals("https://cdn.example.org/watch/ep16/audio/jpn.m3u8", audioUri)
    }

    @Test
    fun `parseMpd resolves SegmentTemplate timeline, SegmentList, and detects DRM`() {
        val mpdXml = """
            <?xml version="1.0" encoding="utf-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" mediaPresentationDuration="PT12S">
              <Period duration="PT12S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <SegmentTemplate timescale="1000" initialization="v-${'$'}RepresentationID${'$'}/init.mp4" media="v-${'$'}RepresentationID${'$'}/seg-${'$'}Number%03d${'$'}-${'$'}Time${'$'}.m4s" startNumber="1">
                    <SegmentTimeline>
                      <S t="0" d="4000" r="1"/>
                      <S d="4000"/>
                    </SegmentTimeline>
                  </SegmentTemplate>
                  <Representation id="720p" width="1280" height="720" bandwidth="1800000" codecs="avc1.64001f"/>
                  <Representation id="1080p" width="1920" height="1080" bandwidth="4200000" codecs="avc1.640028"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4">
                  <Representation id="aac" bandwidth="128000" codecs="mp4a.40.2">
                    <SegmentList>
                      <Initialization sourceURL="a/init.mp4"/>
                      <SegmentURL media="a/seg-1.m4s"/>
                      <SegmentURL media="a/seg-2.m4s"/>
                    </SegmentList>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val parsed = DashToMp4Downloader.parseMpd("https://cdn.example.org/dash/manifest.mpd", mpdXml)
        val bestVideo = DashToMp4Downloader.pickBestVideoTrack(parsed.videoTracks)!!
        assertEquals("1080p", bestVideo.id)
        assertEquals("https://cdn.example.org/dash/v-1080p/init.mp4", bestVideo.initSegment?.url)
        assertEquals(3, bestVideo.segments.size)
        assertEquals("https://cdn.example.org/dash/v-1080p/seg-001-0.m4s", bestVideo.segments[0].url)
        assertEquals("https://cdn.example.org/dash/v-1080p/seg-002-4000.m4s", bestVideo.segments[1].url)
        assertEquals("https://cdn.example.org/dash/v-1080p/seg-003-8000.m4s", bestVideo.segments[2].url)

        val bestAudio = DashToMp4Downloader.pickBestAudioTrack(parsed.audioTracks)!!
        assertEquals("https://cdn.example.org/dash/a/init.mp4", bestAudio.initSegment?.url)
        assertEquals(2, bestAudio.segments.size)
        assertFalse(bestVideo.isDrmProtected)

        val drmMpd = """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                  <Representation id="drm" width="1920" height="1080" bandwidth="3000000">
                    <BaseURL>https://cdn.example.org/drm.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedDrm = DashToMp4Downloader.parseMpd("https://cdn.example.org/drm.mpd", drmMpd)
        assertTrue(parsedDrm.videoTracks.first().isDrmProtected)
    }

    @Test
    fun `normalizeSegmentPayload strips disguised png header before 188-byte MPEG-TS packets`() {
        val tsPacket1 = ByteArray(188) { 0x11 }.apply { set(0, 0x47) }
        val tsPacket2 = ByteArray(188) { 0x22 }.apply { set(0, 0x47) }
        val fakePngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
        )
        val combined = fakePngHeader + tsPacket1 + tsPacket2
        val normalized = HlsToMp4Downloader.normalizeSegmentPayload(combined)
        assertArrayEquals(tsPacket1 + tsPacket2, normalized)
    }

    @Test
    fun `requestDownloadConfirmation converts m3u8 dash mpd and ts video streams to mp4 while keeping typescript code plain`() {
        val viewModel = BrowserViewModel()
        viewModel.requestDownloadConfirmation(
            url = "https://xanivsrc3.org/v1/a-master.m3u8?t=999",
            contentDisposition = "attachment; filename=\"Episode 16.mp4\"",
            mimeType = "application/vnd.apple.mpegurl",
            contentLength = 420L,
            referer = "https://xanime.app/"
        )
        val pending = viewModel.uiState.value.pendingDownloadRequest!!
        assertEquals("Episode 16.mp4", pending.fileName)
        assertEquals("video/mp4", pending.mimeType)
        assertEquals(-1L, pending.contentLength)
        assertTrue(pending.isStreamConversion)

        viewModel.requestDownloadConfirmation(
            url = "https://cdn.anikage.cc/dash/episode_01.mpd",
            mimeType = "application/dash+xml",
            contentLength = 512L
        )
        val pendingDash = viewModel.uiState.value.pendingDownloadRequest!!
        assertEquals("episode_01.mp4", pendingDash.fileName)
        assertEquals("video/mp4", pendingDash.mimeType)
        assertEquals(-1L, pendingDash.contentLength)
        assertTrue(pendingDash.isStreamConversion)

        viewModel.requestDownloadConfirmation(
            url = "https://cdn.anikototv.bz/direct/episode_12.ts",
            mimeType = "video/mp2t",
            contentLength = 2048L
        )
        val pendingTs = viewModel.uiState.value.pendingDownloadRequest!!
        assertEquals("episode_12.mp4", pendingTs.fileName)
        assertEquals("video/mp4", pendingTs.mimeType)
        assertTrue(pendingTs.isStreamConversion)

        viewModel.requestDownloadConfirmation(
            url = "https://raw.githubusercontent.com/org/repo/main/src/index.ts",
            mimeType = "text/plain",
            contentLength = 256L
        )
        val pendingCode = viewModel.uiState.value.pendingDownloadRequest!!
        assertEquals("index.ts", pendingCode.fileName)
        assertEquals("text/plain", pendingCode.mimeType)
        assertFalse(pendingCode.isStreamConversion)
    }

    @Test
    fun `enqueueWebDownload resolves AES-128 encrypted HLS master playlist and converts disguised segments to mp4`(): Unit = runBlocking {
        val aesKey = "0123456789ABCDEF".toByteArray(Charsets.US_ASCII)
        val tsSeg0 = ByteArray(376) { 0x0A }.apply {
            set(0, 0x47)
            set(188, 0x47)
        }
        val tsSeg1 = ByteArray(376) { 0x0B }.apply {
            set(0, 0x47)
            set(188, 0x47)
        }

        fun encryptSegment(plain: ByteArray, seqNum: Long): ByteArray {
            val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
            val iv = HlsToMp4Downloader.buildHlsIv(null, seqNum)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), IvParameterSpec(iv))
            return cipher.doFinal(plain)
        }

        val cleanEncSeg0 = encryptSegment(tsSeg0, 10L)
        val cleanEncSeg1 = encryptSegment(tsSeg1, 11L)

        var lastRefererObserved: String? = null
        var lastOriginObserved: String? = null

        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            val requestLine = reader.readLine() ?: return@use
                            val path = requestLine.substringAfter(' ').substringBefore(' ')
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Referer:", ignoreCase = true)) {
                                    lastRefererObserved = line.substringAfter(':').trim()
                                } else if (line.startsWith("Origin:", ignoreCase = true)) {
                                    lastOriginObserved = line.substringAfter(':').trim()
                                }
                            }
                            val out = sock.getOutputStream()
                            fun respond(status: String, contentType: String, body: ByteArray) {
                                val hdr = (
                                    "HTTP/1.1 $status\r\n" +
                                        "Content-Type: $contentType\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(hdr)
                                out.write(body)
                                out.flush()
                            }
                            when {
                                path.startsWith("/disguised/thumb.ico") -> {
                                    val master = """
                                        #EXTM3U
                                        #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
                                        /hls/low.m3u8
                                        #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080
                                        /hls/high.m3u8
                                    """.trimIndent().toByteArray(Charsets.UTF_8)
                                    respond("200 OK", "image/x-icon", master)
                                }
                                path.startsWith("/hls/high.m3u8") -> {
                                    val media = """
                                        #EXTM3U
                                        #EXT-X-MEDIA-SEQUENCE:10
                                        #EXT-X-KEY:METHOD=AES-128,URI="/hls/key.bin"
                                        #EXTINF:4.0,
                                        /hls/seg0.jpg
                                        #EXTINF:4.0,
                                        /hls/seg1.html
                                        #EXT-X-ENDLIST
                                    """.trimIndent().toByteArray(Charsets.UTF_8)
                                    respond("200 OK", "application/vnd.apple.mpegurl", media)
                                }
                                path.startsWith("/hls/key.bin") -> respond("200 OK", "application/octet-stream", aesKey)
                                path.startsWith("/hls/seg0.jpg") -> respond("200 OK", "image/jpeg", cleanEncSeg0)
                                path.startsWith("/hls/seg1.html") -> respond("200 OK", "text/html", cleanEncSeg1)
                                else -> respond("404 Not Found", "text/plain", ByteArray(0))
                            }
                        }
                    }
                }
            }
        }

        val capturedMuxedTs = java.util.concurrent.atomic.AtomicReference<ByteArray?>()
        val fakeMp4Signature = byteArrayOf(
            0x00, 0x00, 0x00, 0x10, 0x66, 0x74, 0x79, 0x70, 0x6D, 0x70, 0x34, 0x32, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x10, 0x6D, 0x6F, 0x6F, 0x76, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val fakeMuxerEngine = HlsMp4MuxerEngine { videoRuns, _, outputMp4File, onProgress ->
            val combined = videoRuns.flatMap { it.file.readBytes().toList() }.toByteArray()
            capturedMuxedTs.set(combined)
            outputMp4File.writeBytes(fakeMp4Signature + combined)
            onProgress(1f)
        }

        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            httpClient = OkHttpClient.Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build(),
            hlsMuxerEngine = fakeMuxerEngine
        )
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/disguised/thumb.ico",
                referer = "https://xanime.app/title/92532/32060152-episode-16",
                streamHint = com.example.model.DownloadStreamHint.MEDIA_GRABBER_HLS
            )

            val terminal = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }

            assertEquals("Expected COMPLETED but got ${terminal.status}: ${terminal.errorReason}", DownloadStatus.COMPLETED, terminal.status)
            assertEquals("mp4", terminal.extension)
            assertTrue("Expected .mp4 extension, got ${terminal.fileName}", terminal.fileName.endsWith(".mp4"))
            assertEquals("video/mp4", terminal.mimeType)
            assertEquals("https://xanime.app/title/92532/32060152-episode-16", lastRefererObserved)
            assertEquals("https://xanime.app", lastOriginObserved)
            assertArrayEquals(tsSeg0 + tsSeg1, capturedMuxedTs.get())

            val saved = readDownloadedBytes(terminal)
            assertNotNull(saved)
            assertArrayEquals(fakeMp4Signature + tsSeg0 + tsSeg1, saved)
            cleanupDownloadedItem(terminal)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `enqueueWebDownload converts disguised MPEG-DASH manifest with separate video and audio into mp4`(): Unit = runBlocking {
        val vInit = byteArrayOf(0x00, 0x00, 0x00, 0x10, 0x66, 0x74, 0x79, 0x70, 0x69, 0x73, 0x6F, 0x35, 0, 0, 0, 0)
        val vSeg1 = byteArrayOf(0x11, 0x22, 0x33, 0x44)
        val aInit = byteArrayOf(0x00, 0x00, 0x00, 0x10, 0x66, 0x74, 0x79, 0x70, 0x6D, 0x34, 0x61, 0x20, 0, 0, 0, 0)
        val aSeg1 = byteArrayOf(0x55, 0x66, 0x77, 0x88.toByte())

        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            val requestLine = reader.readLine() ?: return@use
                            val path = requestLine.substringAfter(' ').substringBefore(' ')
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                            }
                            val out = sock.getOutputStream()
                            fun respond(contentType: String, body: ByteArray) {
                                val hdr = (
                                    "HTTP/1.1 200 OK\r\n" +
                                        "Content-Type: $contentType\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(hdr)
                                out.write(body)
                                out.flush()
                            }
                            when {
                                path.startsWith("/dash/disguised.png") -> {
                                    val mpd = """
                                        <?xml version="1.0" encoding="utf-8"?>
                                        <MPD mediaPresentationDuration="PT4S">
                                          <Period duration="PT4S">
                                            <AdaptationSet contentType="video" mimeType="video/mp4">
                                              <Representation id="1080p" width="1920" height="1080" bandwidth="3000000">
                                                <SegmentTemplate timescale="1000" duration="4000" initialization="/dash/v_init.mp4" media="/dash/v_${'$'}Number${'$'}.m4s" startNumber="1"/>
                                              </Representation>
                                            </AdaptationSet>
                                            <AdaptationSet contentType="audio" mimeType="audio/mp4">
                                              <Representation id="jp" bandwidth="128000">
                                                <SegmentTemplate timescale="1000" duration="4000" initialization="/dash/a_init.mp4" media="/dash/a_${'$'}Number${'$'}.m4s" startNumber="1"/>
                                              </Representation>
                                            </AdaptationSet>
                                          </Period>
                                        </MPD>
                                    """.trimIndent().toByteArray(Charsets.UTF_8)
                                    respond("image/png", mpd)
                                }
                                path.startsWith("/dash/v_init.mp4") -> respond("video/mp4", vInit)
                                path.startsWith("/dash/v_1.m4s") -> respond("video/mp4", vSeg1)
                                path.startsWith("/dash/a_init.mp4") -> respond("audio/mp4", aInit)
                                path.startsWith("/dash/a_1.m4s") -> respond("audio/mp4", aSeg1)
                                else -> respond("text/plain", ByteArray(0))
                            }
                        }
                    }
                }
            }
        }

        val capturedVideo = java.util.concurrent.atomic.AtomicReference<ByteArray?>()
        val capturedAudio = java.util.concurrent.atomic.AtomicReference<ByteArray?>()
        val fakeMp4Signature = byteArrayOf(
            0x00, 0x00, 0x00, 0x10, 0x66, 0x74, 0x79, 0x70, 0x6D, 0x70, 0x34, 0x32, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x10, 0x6D, 0x6F, 0x6F, 0x76, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val fakeMuxerEngine = HlsMp4MuxerEngine { videoRuns, audioRuns, outputMp4File, onProgress ->
            val vBytes = videoRuns.flatMap { it.file.readBytes().toList() }.toByteArray()
            val aBytes = audioRuns.flatMap { it.file.readBytes().toList() }.toByteArray()
            capturedVideo.set(vBytes)
            capturedAudio.set(aBytes)
            outputMp4File.writeBytes(fakeMp4Signature + vBytes + aBytes)
            onProgress(1f)
        }

        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            hlsMuxerEngine = fakeMuxerEngine
        )
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/dash/disguised.png",
                mimeType = "application/vnd.apple.mpegurl",
                overrideFileName = "Anime DASH Ep 1.mp4",
                referer = "https://reanime.cz/watch/demo"
            )

            val terminal = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }

            assertEquals("Expected COMPLETED but got ${terminal.status}: ${terminal.errorReason}", DownloadStatus.COMPLETED, terminal.status)
            assertEquals("mp4", terminal.extension)
            assertEquals("video/mp4", terminal.mimeType)
            assertArrayEquals(vInit + vSeg1, capturedVideo.get())
            assertArrayEquals(aInit + aSeg1, capturedAudio.get())
            cleanupDownloadedItem(terminal)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `enqueueWebDownload converts direct disguised MPEG-TS stream to mp4`(): Unit = runBlocking {
        val tsPacket0 = ByteArray(188) { 0x3A }.apply { set(0, 0x47) }
        val tsPacket1 = ByteArray(188) { 0x4B }.apply { set(0, 0x47) }
        val tsPacket2 = ByteArray(188) { 0x5C }.apply { set(0, 0x47) }
        val fakePngHeader = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D
        )
        val rawBody = fakePngHeader + tsPacket0 + tsPacket1 + tsPacket2

        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            runCatching {
                serverSocket.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val hdr = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: video/mp2t\r\n" +
                            "Content-Length: ${rawBody.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    sock.getOutputStream().apply {
                        write(hdr)
                        write(rawBody)
                        flush()
                    }
                }
            }
        }

        val capturedTs = java.util.concurrent.atomic.AtomicReference<ByteArray?>()
        val fakeMp4Signature = byteArrayOf(
            0x00, 0x00, 0x00, 0x10, 0x66, 0x74, 0x79, 0x70, 0x6D, 0x70, 0x34, 0x32, 0x00, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x10, 0x6D, 0x6F, 0x6F, 0x76, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val fakeMuxerEngine = HlsMp4MuxerEngine { videoRuns, audioRuns, outputMp4File, onProgress ->
            assertTrue(audioRuns.isEmpty())
            val bytes = videoRuns.flatMap { it.file.readBytes().toList() }.toByteArray()
            capturedTs.set(bytes)
            outputMp4File.writeBytes(fakeMp4Signature + bytes)
            onProgress(1f)
        }

        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            hlsMuxerEngine = fakeMuxerEngine
        )
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/stream/direct_clip.ts",
                mimeType = "video/mp2t"
            )
            assertTrue(queued.fileName.endsWith(".mp4"))

            val terminal = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }

            assertEquals("Expected COMPLETED but got ${terminal.status}: ${terminal.errorReason}", DownloadStatus.COMPLETED, terminal.status)
            assertEquals("mp4", terminal.extension)
            assertEquals("video/mp4", terminal.mimeType)
            assertArrayEquals(tsPacket0 + tsPacket1 + tsPacket2, capturedTs.get())
            cleanupDownloadedItem(terminal)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `drm SAMPLE-AES playlist fails clearly without hanging`(): Unit = runBlocking {
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            runCatching {
                serverSocket.accept().use { client ->
                    val reader = client.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val body = """
                        #EXTM3U
                        #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://drm.example.com/key"
                        #EXTINF:5.0,
                        seg0.ts
                        #EXT-X-ENDLIST
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                    val hdr = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: application/vnd.apple.mpegurl\r\n" +
                            "Content-Length: ${body.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    client.getOutputStream().write(hdr)
                    client.getOutputStream().write(body)
                    client.getOutputStream().flush()
                }
            }
        }

        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            hlsMuxerEngine = HlsMp4MuxerEngine { _, _, _, _ -> }
        )
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/protected/master.m3u8",
                mimeType = "application/vnd.apple.mpegurl"
            )
            assertTrue(queued.fileName.endsWith(".mp4"))

            val failed = withTimeout(5_000L) {
                repository.allDownloads.first { list ->
                    list.firstOrNull { it.id == queued.id }?.status == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }
            assertEquals(DownloadStatus.FAILED, failed.status)
            assertTrue(
                "Expected DRM message, got ${failed.errorReason}",
                failed.errorReason?.contains("DRM", ignoreCase = true) == true
            )
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `parseMpd merges SegmentTemplate, parses SegmentBase sidx, picks longest period, and ignores non-DRM ContentProtection`() {
        val mpd = """
            <?xml version="1.0" encoding="utf-8"?>
            <!-- long comment header before MPD -->
            <MPD type="static" mediaPresentationDuration="PT30S">
              <Period duration="PT5S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="bumper" width="1280" height="720" bandwidth="1500000">
                    <BaseURL>https://cdn.example.org/bumper.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
              <Period duration="PT25S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <ContentProtection schemeIdUri="urn:example:custom-non-drm-metadata"/>
                  <SegmentTemplate timescale="1000" duration="5000" initialization="v-${'$'}RepresentationID${'$'}/init.mp4" media="v-${'$'}RepresentationID${'$'}/seg-${'$'}Number${'$'}.m4s"/>
                  <Representation id="1080p" width="1920" height="1080" bandwidth="4000000" codecs="avc1.640028">
                    <SegmentTemplate startNumber="10"/>
                  </Representation>
                  <Representation id="1080p_vp9" width="1920" height="1080" bandwidth="5000000" codecs="vp09.00.40.08"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        assertTrue(DashToMp4Downloader.isDashManifestContent(mpd))
        val parsed = DashToMp4Downloader.parseMpd("https://cdn.example.org/dash/manifest.mpd", mpd)
        assertEquals(25.0, parsed.durationSeconds, 0.01)
        val best = DashToMp4Downloader.pickBestVideoTrack(parsed.videoTracks)!!
        assertEquals("1080p", best.id)
        assertFalse(best.isDrmProtected)
        assertEquals("https://cdn.example.org/dash/v-1080p/init.mp4", best.initSegment?.url)
        assertEquals(5, best.segments.size)
        assertEquals("https://cdn.example.org/dash/v-1080p/seg-10.m4s", best.segments[0].url)

        val segBaseMpd = """
            <MPD mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="vod" width="1280" height="720" bandwidth="2000000" codecs="avc1.4d401f">
                    <BaseURL>https://cdn.example.org/vod.mp4</BaseURL>
                    <SegmentBase indexRange="800-843">
                      <Initialization range="0-799"/>
                    </SegmentBase>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedBase = DashToMp4Downloader.parseMpd("https://cdn.example.org/vod.mpd", segBaseMpd)
        val track = parsedBase.videoTracks.single()
        assertEquals(0L, track.initSegment?.byteRangeStart)
        assertEquals(799L, track.initSegment?.byteRangeEnd)
        assertEquals(800L to 843L, track.indexRange)

        // Build minimal sidx v0 box with 2 subsegments (1000 bytes and 2000 bytes, first_offset = 0)
        val sidx = ByteArray(44)
        sidx[3] = 44 // box size
        sidx[4] = 's'.code.toByte()
        sidx[5] = 'i'.code.toByte()
        sidx[6] = 'd'.code.toByte()
        sidx[7] = 'x'.code.toByte()
        // refCount = 2 at offset 30..31
        sidx[31] = 2
        // ref 0 size = 1000 at offset 32..35
        sidx[34] = ((1000 shr 8) and 0xFF).toByte()
        sidx[35] = (1000 and 0xFF).toByte()
        // ref 1 size = 2000 at offset 44? Oops ref 1 is at 44 so total size 56!
        val sidxFull = ByteArray(56)
        System.arraycopy(sidx, 0, sidxFull, 0, 44)
        sidxFull[3] = 56
        sidxFull[46] = ((2000 shr 8) and 0xFF).toByte()
        sidxFull[47] = (2000 and 0xFF).toByte()
        val refs = DashToMp4Downloader.parseSidxSegmentRanges(sidxFull, 844L, "https://cdn.example.org/vod.mp4")
        assertEquals(2, refs.size)
        assertEquals(844L, refs[0].byteRangeStart)
        assertEquals(1843L, refs[0].byteRangeEnd)
        assertEquals(1844L, refs[1].byteRangeStart)
        assertEquals(3843L, refs[1].byteRangeEnd)
    }

    @Test
    fun `pickBestVariant prefers MP4-compatible H264 over AV1 and VP9`() {
        val masterBody = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=3840x2160,CODECS="av01.0.12M.08,opus"
            4k_av1.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p_h264.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080,CODECS="vp09.00.40.08,opus"
            1080p_vp9.m3u8
        """.trimIndent()
        val master = (HlsToMp4Downloader.parsePlaylist("https://cdn.example.org/master.m3u8", masterBody)
            as ParsedHlsPlaylist.Master).master
        val best = HlsToMp4Downloader.pickBestVariant(master.variants)!!
        assertEquals("https://cdn.example.org/1080p_h264.m3u8", best.url)

        val options = HlsToMp4Downloader.extractMasterQualityOptions(master)
        val opt1080 = options.first { it.label == "1080p" }
        assertEquals("https://cdn.example.org/1080p_h264.m3u8", opt1080.variantUrl)
    }

    @Test
    fun `normalizeSegmentPayload strips fake headers larger than 4KB`() {
        val tsPacket1 = ByteArray(188) { 0x11 }.apply { set(0, 0x47) }
        val tsPacket2 = ByteArray(188) { 0x22 }.apply { set(0, 0x47) }
        val largeFakeHeader = ByteArray(12_000) { 0x55 }
        val normalized = HlsToMp4Downloader.normalizeSegmentPayload(largeFakeHeader + tsPacket1 + tsPacket2)
        assertArrayEquals(tsPacket1 + tsPacket2, normalized)
    }

    @Test
    fun `HLS downloader retries without Origin on 403 and backs off on 503`(): Unit = runBlocking {
        val tsPacket = ByteArray(376) { 0x1A }.apply {
            set(0, 0x47)
            set(188, 0x47)
        }
        val segAttempts = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            while (!serverSocket.isClosed) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            val requestLine = reader.readLine() ?: return@use
                            val path = requestLine.substringAfter(' ').substringBefore(' ')
                            var hasOrigin = false
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Origin:", ignoreCase = true)) hasOrigin = true
                            }
                            val out = sock.getOutputStream()
                            fun respond(status: String, ct: String, body: ByteArray) {
                                val hdr = (
                                    "HTTP/1.1 $status\r\n" +
                                        "Content-Type: $ct\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(hdr)
                                out.write(body)
                                out.flush()
                            }
                            when {
                                path.startsWith("/strict/index.m3u8") -> {
                                    if (hasOrigin) {
                                        respond("403 Forbidden", "text/plain", ByteArray(0))
                                    } else {
                                        val body = "#EXTM3U\n#EXTINF:2.0,\n/strict/seg0.ts\n#EXT-X-ENDLIST".toByteArray()
                                        respond("200 OK", "application/vnd.apple.mpegurl", body)
                                    }
                                }
                                path.startsWith("/strict/seg0.ts") -> {
                                    if (segAttempts.incrementAndGet() == 1) {
                                        respond("503 Service Unavailable", "text/plain", ByteArray(0))
                                    } else {
                                        respond("200 OK", "video/mp2t", tsPacket)
                                    }
                                }
                                else -> respond("404 Not Found", "text/plain", ByteArray(0))
                            }
                        }
                    }
                }
            }
        }

        val workDir = File(context.cacheDir, "hls_retry_test").apply { mkdirs() }
        val outFile = File(workDir, "out.mp4")
        try {
            val downloader = HlsToMp4Downloader(
                httpClient = OkHttpClient.Builder().build(),
                muxerEngine = HlsMp4MuxerEngine { videoRuns, _, dst, cb ->
                    dst.writeBytes(videoRuns.flatMap { it.file.readBytes().toList() }.toByteArray())
                    cb(1f)
                }
            )
            val result = downloader.downloadAndConvertToMp4(
                playlistUrl = "http://127.0.0.1:$port/strict/index.m3u8",
                userAgent = "TestAgent",
                referer = "https://strict.example.org/watch",
                workDir = workDir,
                outputPartMp4File = outFile,
                isStillActive = { true },
                registerCall = {},
                unregisterCall = {},
                onProgress = { _, _ -> }
            )
            assertEquals(1, result.segmentCount)
            assertArrayEquals(tsPacket, outFile.readBytes())
        } finally {
            workDir.deleteRecursively()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    private fun readDownloadedBytes(item: DownloadItem): ByteArray? {
        val parsed = item.localUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (parsed?.scheme == "content") {
            context.contentResolver.openInputStream(parsed)?.use { return it.readBytes() }
        }
        val file = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            else -> File(BrowserDownloadManager.getDownloadsDirectory(context), item.fileName)
        }
        return if (file.exists()) file.readBytes() else null
    }

    private fun cleanupDownloadedItem(item: DownloadItem) {
        val parsed = item.localUri?.takeIf { it.isNotBlank() }?.let(Uri::parse)
        if (parsed?.scheme == "content") {
            runCatching { context.contentResolver.delete(parsed, null, null) }
        }
        val file = when {
            parsed?.scheme == "file" && !parsed.path.isNullOrBlank() -> File(parsed.path!!)
            else -> File(BrowserDownloadManager.getDownloadsDirectory(context), item.fileName)
        }
        if (file.exists()) file.delete()
    }

    @Test
    fun `extractMasterQualityOptions and selectAudioRenditionUri support multi-language HLS selection`() {
        val masterBody = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Hindi",LANGUAGE="hi",DEFAULT=YES,AUTOSELECT=YES,URI="audio/hi.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en",DEFAULT=NO,AUTOSELECT=YES,URI="audio/en.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Bengali",LANGUAGE="bn",DEFAULT=NO,AUTOSELECT=NO,URI="audio/bn.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Tamil",LANGUAGE="ta",DEFAULT=NO,AUTOSELECT=NO,URI="audio/ta.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Telugu",LANGUAGE="te",DEFAULT=NO,AUTOSELECT=NO,URI="audio/te.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1920x1080,AUDIO="aud"
            1080p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2200000,RESOLUTION=1280x720,AUDIO="aud"
            720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1000000,RESOLUTION=854x480,AUDIO="aud"
            480p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=600000,RESOLUTION=640x360,AUDIO="aud"
            360p.m3u8
        """.trimIndent()
        val parsed = HlsToMp4Downloader.parsePlaylist("https://cdn.example.org/watch/master.m3u8", masterBody) as ParsedHlsPlaylist.Master
        val options = HlsToMp4Downloader.extractMasterQualityOptions(parsed.master, durationSeconds = 120.0)
        val videoOptions = options.filterNot { it.isAudioOnly }
        assertEquals(listOf("1080p", "720p", "480p", "360p"), videoOptions.map { it.label })
        val audioLabels = videoOptions.first().audioOptions.map { it.label }
        assertEquals(listOf("Hindi", "English", "Bengali", "Tamil", "Telugu"), audioLabels)
        assertEquals("Hindi", videoOptions.first().selectedAudioOption?.label)

        val best = HlsToMp4Downloader.pickBestVariant(parsed.master.variants)!!
        assertEquals(
            "https://cdn.example.org/watch/audio/hi.m3u8",
            HlsToMp4Downloader.selectAudioRenditionUri(parsed.master, best)
        )
        assertEquals(
            "https://cdn.example.org/watch/audio/bn.m3u8",
            HlsToMp4Downloader.selectAudioRenditionUri(parsed.master, best, preferredAudioLanguage = "Bengali")
        )
        assertEquals(
            "https://cdn.example.org/watch/audio/ta.m3u8",
            HlsToMp4Downloader.selectAudioRenditionUri(
                parsed.master,
                best,
                preferredAudioUrl = "https://cdn.example.org/watch/audio/ta.m3u8"
            )
        )
    }

    @Test
    fun `extractDashQualityOptions exposes all distinct unencrypted audio language tracks`() {
        val mpdXml = """
            <MPD mediaPresentationDuration="PT60S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v1080" width="1920" height="1080" bandwidth="4000000" codecs="avc1.640028"/>
                  <Representation id="v720" width="1280" height="720" bandwidth="2000000" codecs="avc1.64001f"/>
                  <Representation id="v480" width="854" height="480" bandwidth="900000" codecs="avc1.4d401e"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="hi">
                  <Representation id="a_hi" bandwidth="128000" codecs="mp4a.40.2"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="en">
                  <Representation id="a_en" bandwidth="192000" codecs="mp4a.40.2"/>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="bn">
                  <Representation id="a_bn" bandwidth="96000" codecs="mp4a.40.2"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsed = DashToMp4Downloader.parseMpd("https://cdn.example.org/dash/manifest.mpd", mpdXml)
        val options = DashToMp4Downloader.extractDashQualityOptions(parsed)
        val videoOpts = options.filterNot { it.isAudioOnly }
        assertEquals(listOf("1080p", "720p", "480p"), videoOpts.map { it.label })
        val audioOpts = videoOpts.first().audioOptions
        assertEquals(setOf("English", "Hindi", "Bengali"), audioOpts.map { it.label }.toSet())
        assertEquals(3, audioOpts.size)
        assertEquals("a_en", audioOpts.first { it.isDefault }.trackId)
        val audioOnlyOpt = options.first { it.isAudioOnly }
        assertEquals(3, audioOnlyOpt.audioOptions.size)
    }

    @Test
    fun `probeMasterQualities discovers sibling master playlist, recovers from 403 Origin, and infers resolutions from URLs`(): Unit = runBlocking {
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(start = true, isDaemon = true) {
            while (running.get()) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true, isDaemon = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            val requestLine = reader.readLine() ?: return@use
                            val path = requestLine.substringAfter(' ').substringBefore(' ')
                            var hasOrigin = false
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                                if (line.startsWith("Origin:", ignoreCase = true)) hasOrigin = true
                            }
                            val out = sock.getOutputStream()
                            fun respond(status: String, ct: String, body: ByteArray) {
                                val hdr = (
                                    "HTTP/1.1 $status\r\n" +
                                        "Content-Type: $ct\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Connection: close\r\n\r\n"
                                    ).toByteArray(Charsets.US_ASCII)
                                out.write(hdr)
                                out.write(body)
                                out.flush()
                            }
                            if (hasOrigin) {
                                respond("403 Forbidden", "text/plain", ByteArray(0))
                                return@use
                            }
                            when {
                                path.startsWith("/hls/ep1/360p/index.m3u8") -> {
                                    val body = "#EXTM3U\n#EXTINF:4.0,\nseg0.ts\n#EXT-X-ENDLIST".toByteArray(Charsets.UTF_8)
                                    respond("200 OK", "application/vnd.apple.mpegurl", body)
                                }
                                path.startsWith("/hls/ep1/master.m3u8") -> {
                                    val body = """
                                        #EXTM3U
                                        #EXT-X-STREAM-INF:BANDWIDTH=4500000
                                        1080p/index.m3u8
                                        #EXT-X-STREAM-INF:BANDWIDTH=2400000
                                        720p/index.m3u8
                                        #EXT-X-STREAM-INF:BANDWIDTH=800000
                                        360p/index.m3u8
                                    """.trimIndent().toByteArray(Charsets.UTF_8)
                                    respond("200 OK", "application/vnd.apple.mpegurl", body)
                                }
                                else -> respond("404 Not Found", "text/plain", ByteArray(0))
                            }
                        }
                    }
                }
            }
        }

        try {
            val downloader = HlsToMp4Downloader(httpClient = OkHttpClient.Builder().build())
            val options = downloader.probeMasterQualities(
                playlistUrl = "http://127.0.0.1:$port/hls/ep1/360p/index.m3u8",
                userAgent = "TestAgent",
                referer = "https://toono.app/episode/test"
            )
            val videoLabels = options.filterNot { it.isAudioOnly }.map { it.label }
            assertEquals(listOf("1080p", "720p", "360p"), videoLabels)
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `PageMediaSniffer parseHlsMasterManifest infers heights from NAME and relative variant URLs`() {
        val manifest = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,NAME="1080P FHD"
            high/stream.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000
            720p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=800000
            360p/index.m3u8
        """.trimIndent()
        val parsed = com.example.webview.PageMediaSniffer.parseHlsMasterManifest(manifest)
        assertFalse(parsed.isMediaPlaylistOnly)
        assertEquals(listOf("1080p", "720p", "360p"), parsed.availableQualities)
        assertTrue(
            "Expected qualityLabel to start with 1080p, got ${parsed.qualityLabel}",
            parsed.qualityLabel?.startsWith("1080p") == true
        )
    }

    @Test
    fun `PageMediaSniffer parseHlsMasterManifest treats EXT-X-PLAYLIST-TYPE VOD as non-live`() {
        val vodWithoutEndList = """
            #EXTM3U
            #EXT-X-VERSION:3
            #EXT-X-PLAYLIST-TYPE:VOD
            #EXT-X-TARGETDURATION:6
            #EXTINF:6.0,
            seg0.ts
            #EXTINF:6.0,
            seg1.ts
        """.trimIndent()
        val parsed = com.example.webview.PageMediaSniffer.parseHlsMasterManifest(vodWithoutEndList)
        assertFalse("VOD playlist must not be flagged as live", parsed.isLive)
        assertEquals(12.0, parsed.durationSeconds, 0.01)
    }

    @Test
    fun `NORMAL download does not trigger HLS conversion on disguised manifest`(): Unit = runBlocking {
        val fakeManifest = "#EXTM3U\n#EXTINF:4.0,\nseg0.ts\n#EXT-X-ENDLIST".toByteArray(Charsets.UTF_8)
        val serverSocket = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val serverThread = thread(start = true) {
            runCatching {
                serverSocket.accept().use { sock ->
                    val reader = sock.getInputStream().bufferedReader()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val hdr = (
                        "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: image/x-icon\r\n" +
                            "Content-Length: ${fakeManifest.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        ).toByteArray(Charsets.US_ASCII)
                    sock.getOutputStream().apply {
                        write(hdr)
                        write(fakeManifest)
                        flush()
                    }
                }
            }
        }

        val muxerCalled = java.util.concurrent.atomic.AtomicBoolean(false)
        val manager = BrowserDownloadManager(
            context = context,
            repository = repository,
            hlsMuxerEngine = HlsMp4MuxerEngine { _, _, _, _ -> muxerCalled.set(true) }
        )
        try {
            val queued = manager.enqueueWebDownload(
                url = "http://127.0.0.1:$port/normal/thumb.ico",
                streamHint = com.example.model.DownloadStreamHint.NORMAL
            )
            assertFalse("NORMAL download must not be renamed to .mp4", queued.fileName.endsWith(".mp4"))

            val terminal = withTimeout(10_000L) {
                repository.allDownloads.first { list ->
                    val st = list.firstOrNull { it.id == queued.id }?.status
                    st == DownloadStatus.COMPLETED || st == DownloadStatus.FAILED
                }.first { it.id == queued.id }
            }
            assertEquals(DownloadStatus.COMPLETED, terminal.status)
            assertFalse("Muxer must never run for NORMAL download without hint", muxerCalled.get())
            assertArrayEquals(fakeManifest, readDownloadedBytes(terminal))
            cleanupDownloadedItem(terminal)
        } finally {
            manager.release()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `PageMediaSniffer parseDashManifest handles real vs non-DRM ContentProtection, period duration sum, and child audio mime`() {
        val nonDrmMpd = """
            <MPD type="static">
              <Period duration="PT10S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <ContentProtection schemeIdUri="urn:example:custom-non-drm-metadata"/>
                  <Representation id="v1" width="1920" height="1080" bandwidth="3200000"/>
                </AdaptationSet>
                <AdaptationSet lang="hi">
                  <Representation id="a1" mimeType="audio/mp4" bandwidth="128000"/>
                </AdaptationSet>
              </Period>
              <Period duration="PT20S">
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v2" width="1280" height="720" bandwidth="1800000"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedNonDrm = com.example.webview.PageMediaSniffer.parseDashManifest(nonDrmMpd)
        assertFalse("Non-DRM metadata ContentProtection must not trigger DRM", parsedNonDrm.isDrmProtected)
        assertEquals(30.0, parsedNonDrm.durationSeconds, 0.01)
        assertEquals("Hindi", parsedNonDrm.audioLanguage)
        assertEquals(listOf("1080p", "720p"), parsedNonDrm.availableQualities)

        val drmMpd = """
            <MPD type="static" mediaPresentationDuration="PT10S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <ContentProtection schemeIdUri="urn:uuid:edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"/>
                  <Representation id="v1" width="1920" height="1080" bandwidth="3200000"/>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        assertTrue(com.example.webview.PageMediaSniffer.parseDashManifest(drmMpd).isDrmProtected)
    }

    @Test
    fun `PageMediaSniffer parseHlsMasterManifest prefers BANDWIDTH over AVERAGE-BANDWIDTH`() {
        val manifest = """
            #EXTM3U
            #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=1500000,BANDWIDTH=3000000,RESOLUTION=1920x1080
            1080p.m3u8
        """.trimIndent()
        val parsed = com.example.webview.PageMediaSniffer.parseHlsMasterManifest(manifest)
        assertTrue(
            "Expected peak 3 Mbps label, got ${parsed.qualityLabel}",
            parsed.qualityLabel?.contains("3.0 Mbps") == true || parsed.qualityLabel?.contains("3 Mbps") == true
        )
    }

    @Test
    fun `DashToMp4Downloader fails fast on 404 and rejects HTML 200 segment responses`(): Unit = runBlocking {
        val hitCount404 = java.util.concurrent.atomic.AtomicInteger(0)
        val serverSocket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = serverSocket.localPort
        val running = java.util.concurrent.atomic.AtomicBoolean(true)
        val serverThread = thread(start = true, isDaemon = true) {
            while (running.get()) {
                val client = runCatching { serverSocket.accept() }.getOrNull() ?: break
                thread(start = true, isDaemon = true) {
                    runCatching {
                        client.use { sock ->
                            val reader = sock.getInputStream().bufferedReader()
                            val path = reader.readLine()?.substringAfter(' ')?.substringBefore(' ').orEmpty()
                            while (true) {
                                val line = reader.readLine() ?: break
                                if (line.isEmpty()) break
                            }
                            val out = sock.getOutputStream()
                            fun respond(status: String, ct: String, body: ByteArray) {
                                out.write(
                                    ("HTTP/1.1 $status\r\nContent-Type: $ct\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                                        .toByteArray(Charsets.US_ASCII)
                                )
                                out.write(body)
                                out.flush()
                            }
                            when {
                                path.startsWith("/missing.m4s") -> {
                                    hitCount404.incrementAndGet()
                                    respond("404 Not Found", "text/plain", ByteArray(0))
                                }
                                path.startsWith("/html.m4s") -> {
                                    respond("200 OK", "text/html; charset=utf-8", "<html>blocked</html>".toByteArray())
                                }
                                else -> respond("404 Not Found", "text/plain", ByteArray(0))
                            }
                        }
                    }
                }
            }
        }

        val workDir = File(context.cacheDir, "dash_fail_fast_test").apply { mkdirs() }
        val outFile = File(workDir, "out.mp4")
        try {
            val downloader = DashToMp4Downloader(httpClient = OkHttpClient.Builder().build())
            val mpd404 = """
                <MPD mediaPresentationDuration="PT4S"><Period><AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v1" width="1280" height="720" bandwidth="1000000">
                    <BaseURL>http://127.0.0.1:$port/missing.m4s</BaseURL>
                  </Representation>
                </AdaptationSet></Period></MPD>
            """.trimIndent()
            var threw404 = false
            try {
                downloader.downloadAndConvertToMp4(
                    mpdUrl = "http://127.0.0.1:$port/a.mpd",
                    initialManifestBody = mpd404,
                    userAgent = "Test",
                    referer = null,
                    workDir = workDir,
                    outputPartMp4File = outFile,
                    isStillActive = { true },
                    registerCall = {},
                    unregisterCall = {},
                    onProgress = { _, _ -> }
                )
            } catch (_: Exception) {
                threw404 = true
            }
            assertTrue("Expected 404 DASH download to throw", threw404)
            assertEquals("Non-retryable 404 must not retry", 1, hitCount404.get())

            val mpdHtml = """
                <MPD mediaPresentationDuration="PT4S"><Period><AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v1" width="1280" height="720" bandwidth="1000000">
                    <BaseURL>http://127.0.0.1:$port/html.m4s</BaseURL>
                  </Representation>
                </AdaptationSet></Period></MPD>
            """.trimIndent()
            var htmlErrorMsg = ""
            try {
                downloader.downloadAndConvertToMp4(
                    mpdUrl = "http://127.0.0.1:$port/b.mpd",
                    initialManifestBody = mpdHtml,
                    userAgent = "Test",
                    referer = null,
                    workDir = workDir,
                    outputPartMp4File = outFile,
                    isStillActive = { true },
                    registerCall = {},
                    unregisterCall = {},
                    onProgress = { _, _ -> }
                )
            } catch (e: Exception) {
                htmlErrorMsg = e.message.orEmpty()
            }
            assertTrue("Expected HTML error rejection, got: $htmlErrorMsg", htmlErrorMsg.contains("HTML", ignoreCase = true))
        } finally {
            running.set(false)
            workDir.deleteRecursively()
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000L) }
        }
    }

    @Test
    fun `TsToMp4Muxer computeMedianFrameDeltaUs computes true cadence and handles outliers`() {
        val pts60fps = listOf(0L, 16_666L, 33_333L, 50_000L, 66_666L, 500_000L)
        assertEquals(16_667L, com.example.grabber.hls.TsToMp4Muxer.computeMedianFrameDeltaUs(pts60fps, 33_333L))
        assertEquals(33_333L, com.example.grabber.hls.TsToMp4Muxer.computeMedianFrameDeltaUs(listOf(0L), 33_333L))
    }

    @Test
    fun `DownloadStreamHint round-trips wire values safely`() {
        com.example.model.DownloadStreamHint.entries.forEach { hint ->
            assertEquals(hint, com.example.model.DownloadStreamHint.fromWireValue(hint.wireValue))
        }
        assertEquals(com.example.model.DownloadStreamHint.NORMAL, com.example.model.DownloadStreamHint.fromWireValue("unknown_value"))
        assertEquals(com.example.model.DownloadStreamHint.NORMAL, com.example.model.DownloadStreamHint.fromWireValue(null))
        assertFalse(com.example.model.DownloadStreamHint.NORMAL.isFromMediaGrabber)
        assertTrue(com.example.model.DownloadStreamHint.MEDIA_GRABBER_DIRECT.isFromMediaGrabber)
        assertFalse(com.example.model.DownloadStreamHint.MEDIA_GRABBER_DIRECT.isAdaptiveStream)
        assertTrue(com.example.model.DownloadStreamHint.MEDIA_GRABBER_HLS.isAdaptiveStream)
        assertTrue(com.example.model.DownloadStreamHint.MEDIA_GRABBER_DASH.isAdaptiveStream)
    }
}
