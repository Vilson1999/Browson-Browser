package com.example

import com.example.downloads.DashToMp4Downloader
import com.example.downloads.HlsToMp4Downloader
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MediaGrabberUpgradeTest {

    @Test
    fun parseHlsMasterManifest_extractsPortrait4k8kCodecsFpsChannelsAverageBwAndDrm() {
        val manifest = """
            #EXTM3U
            #EXT-X-VERSION:6
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en-US",DEFAULT=YES,AUTOSELECT=YES,CHANNELS="2",URI="aud_en_2.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="English",LANGUAGE="en-US",DEFAULT=NO,AUTOSELECT=YES,CHANNELS="6",URI="aud_en_51.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Director Commentary",LANGUAGE="en",CHARACTERISTICS="public.accessibility.describes-video",CHANNELS="2",URI="aud_comm.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud",NAME="Brazilian Portuguese",LANGUAGE="pt-BR",CHANNELS="6",URI="aud_ptbr.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=30000000,AVERAGE-BANDWIDTH=22000000,RESOLUTION=7680x4320,FRAME-RATE=60.000,CODECS="hvc1.2.4.L183,mp4a.40.2",AUDIO="aud"
            8k.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=18000000,AVERAGE-BANDWIDTH=12000000,RESOLUTION=2160x3840,FRAME-RATE=59.94,CODECS="avc1.640033",AUDIO="aud"
            4k_portrait.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4500000,RESOLUTION=1080x1920,FRAME-RATE=30,CODECS="avc1.640028,mp4a.40.2",AUDIO="aud"
            1080_portrait.m3u8
            #EXT-X-ENDLIST
        """.trimIndent()

        val parsed = PageMediaSniffer.parseHlsMasterManifest(manifest)
        assertEquals("HLS", parsed.formatLabel)
        assertFalse(parsed.isLive)
        assertFalse(parsed.isDrmProtected)
        assertTrue(parsed.availableQualities.contains("8K"))
        assertTrue(parsed.availableQualities.contains("4K"))
        assertTrue(parsed.availableQualities.contains("1080p"))
        assertEquals(60.0, parsed.frameRate, 0.01)
        assertEquals(22_000_000L, parsed.bestBandwidthBps)
        assertNotNull(parsed.firstVariantUrl)
        assertEquals("8k.m3u8", parsed.firstVariantUrl)
        assertTrue(parsed.codecHint.orEmpty().contains("HEVC", ignoreCase = true) || parsed.codecHint.orEmpty().contains("H.265", ignoreCase = true))
        assertTrue(parsed.audioLanguage.orEmpty().contains("English"))
        assertTrue(parsed.audioLanguage.orEmpty().contains("Portuguese"))
    }

    @Test
    fun parseHlsMasterManifest_detectsSampleAesAndLive() {
        val drmMaster = """
            #EXTM3U
            #EXT-X-KEY:METHOD=SAMPLE-AES,URI="skd://fairplay.example/key"
            #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1280x720
            live_720.m3u8
        """.trimIndent()

        val parsedDrm = PageMediaSniffer.parseHlsMasterManifest(drmMaster)
        assertTrue(parsedDrm.isDrmProtected)
        assertEquals("HLS", parsedDrm.formatLabel)

        val liveMedia = """
            #EXTM3U
            #EXT-X-TARGETDURATION:4
            #EXTINF:4.0,
            seg_1.ts
            #EXTINF:4.0,
            seg_2.ts
        """.trimIndent()

        val parsedLive = PageMediaSniffer.parseHlsMasterManifest(liveMedia)
        assertTrue(parsedLive.isLive)
        assertEquals("HLS", parsedLive.formatLabel)
    }

    @Test
    fun parseDashManifest_isolatesAudioBandwidthAndUsesSegmentTimelineDuration() {
        val mpd = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD xmlns="urn:mpeg:dash:schema:mpd:2011" type="static">
              <Period id="1">
                <AdaptationSet contentType="video" mimeType="video/mp4" frameRate="60000/1001">
                  <Representation id="v1080" bandwidth="5000000" width="1920" height="1080" codecs="avc1.640028">
                    <SegmentTemplate timescale="1000" initialization="init.mp4" media="seg_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline>
                        <S t="0" d="4000" r="14"/>
                      </SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                  <Representation id="v4k" bandwidth="15000000" width="3840" height="2160" codecs="hvc1.1.6.L150">
                    <SegmentTemplate timescale="1000" initialization="init4k.mp4" media="seg4k_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline>
                        <S t="0" d="4000" r="14"/>
                      </SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4">
                  <Representation id="a_en_main" bandwidth="384000" codecs="ec-3" lang="en-US">
                    <Label>English Surround</Label>
                    <Role value="main"/>
                    <AudioChannelConfiguration value="6"/>
                    <SegmentTemplate timescale="1000" initialization="a_init.mp4" media="a_seg_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline>
                        <S t="0" d="4000" r="14"/>
                      </SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                  <Representation id="a_hi" bandwidth="192000" codecs="mp4a.40.2" lang="hi">
                    <Role value="dub"/>
                    <AudioChannelConfiguration value="2"/>
                    <SegmentTemplate timescale="1000" initialization="hi_init.mp4" media="hi_seg_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline>
                        <S t="0" d="4000" r="14"/>
                      </SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val parsed = PageMediaSniffer.parseDashManifest(mpd)
        assertEquals("DASH", parsed.formatLabel)
        assertFalse(parsed.isLive)
        assertEquals(60.0, parsed.durationSeconds, 0.5)
        assertEquals(15_384_000L, parsed.bestBandwidthBps)
        assertEquals(384_000L, parsed.audioBandwidthBps)
        assertTrue(parsed.availableQualities.contains("4K"))
        assertTrue(parsed.availableQualities.contains("1080p"))
        assertEquals(59.94, parsed.frameRate, 0.05)
        val expectedEst = (((15_000_000L + 384_000L).toDouble() / 8.0) * 60.0).toLong()
        assertEquals(expectedEst, parsed.sizeBytes)
        assertTrue(parsed.audioLanguage.orEmpty().contains("English"))
        assertTrue(parsed.audioLanguage.orEmpty().contains("Hindi"))
    }

    @Test
    fun normalizeAudioLanguage_supportsBcp47CompositeAndNewCodes() {
        assertEquals("Portuguese (BR)", PageMediaSniffer.normalizeAudioLanguage("pt-BR"))
        assertEquals("Chinese (Simplified)", PageMediaSniffer.normalizeAudioLanguage("zh-Hans"))
        assertEquals("Spanish (Latin America)", PageMediaSniffer.normalizeAudioLanguage("es-419"))
        assertEquals("Persian", PageMediaSniffer.normalizeAudioLanguage("fa"))
        assertEquals("Ukrainian", PageMediaSniffer.normalizeAudioLanguage("uk"))
        assertEquals("Hindi", PageMediaSniffer.normalizeAudioLanguage("Hindi (5.1)"))
        assertEquals(null, PageMediaSniffer.normalizeAudioLanguage("und"))
    }

    @Test
    fun documentStartJs_containsUpgradedDashAndHeaderHooks() {
        val js = PageMediaSniffer.buildDocumentStartMediaHookJs()
        assertTrue(js.contains("parseDashManifestInJs"))
        assertTrue(js.contains("parseContentRangeTotal"))
        assertTrue(js.contains("AVERAGE-BANDWIDTH"))
        assertTrue(js.contains("content-language"))
    }

    @Test
    fun hlsAndDashDownloaders_extractRichQualityAudioAndEstimatedSize() {
        val hlsManifest = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a1",NAME="English",LANGUAGE="en",DEFAULT=YES,CHANNELS="2",CODECS="mp4a.40.2",URI="en_stereo.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a1",NAME="English",LANGUAGE="en",DEFAULT=NO,CHANNELS="6",CODECS="ec-3",URI="en_51.m3u8"
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="a1",NAME="English",LANGUAGE="en",DEFAULT=NO,CHARACTERISTICS="public.accessibility.describes-video",CHANNELS="2",URI="en_desc.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=10000000,AVERAGE-BANDWIDTH=6000000,RESOLUTION=3840x2160,FRAME-RATE=60,CODECS="avc1.640033",AUDIO="a1"
            4k.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,AVERAGE-BANDWIDTH=2500000,RESOLUTION=1920x1080,FRAME-RATE=30,CODECS="avc1.640028,mp4a.40.2",AUDIO="a1"
            1080.m3u8
        """.trimIndent()
        val parsedHls = HlsToMp4Downloader.parsePlaylist("https://cdn.example/master.m3u8", hlsManifest)
            as com.example.downloads.ParsedHlsPlaylist.Master
        val hlsOptions = HlsToMp4Downloader.extractMasterQualityOptions(parsedHls.master, durationSeconds = 100.0, isLive = false)
        val fourK = hlsOptions.first { it.label == "4K" }
        assertEquals(60.0, fourK.frameRate, 0.01)
        assertEquals(100.0, fourK.durationSeconds, 0.01)
        assertFalse(fourK.isLive)
        assertTrue(fourK.codecLabel.contains("H.264", ignoreCase = true))
        // Should disambiguate the 3 English tracks by channels / role
        assertEquals(3, fourK.audioOptions.size)
        assertTrue(fourK.audioOptions.any { it.channelsLabel == "5.1" })
        assertTrue(fourK.audioOptions.any { it.roleLabel == "Description" })
        // 4K video-only uses AVERAGE-BANDWIDTH (6 Mbps) + default audio (128 kbps)
        val expectedFourKBytes = (((6_000_000L + 128_000L).toDouble() / 8.0) * 100.0).toLong()
        assertEquals(expectedFourKBytes, fourK.estimatedBytes)

        val dashXml = """
            <MPD type="static">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4" frameRate="60">
                  <Representation id="v8k" bandwidth="20000000" width="7680" height="4320" codecs="hvc1.2.4.L183">
                    <SegmentTemplate timescale="1000" initialization="i.mp4" media="s_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline><S d="5000" r="11"/></SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4">
                  <Representation id="a_hi" bandwidth="128000" codecs="mp4a.40.2" lang="hi">
                    <Role value="main"/>
                    <AudioChannelConfiguration value="2"/>
                    <SegmentTemplate timescale="1000" initialization="ai.mp4" media="as_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline><S d="5000" r="11"/></SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                  <Representation id="a_en" bandwidth="384000" codecs="ec-3" lang="en">
                    <Role value="alternate"/>
                    <AudioChannelConfiguration value="6"/>
                    <SegmentTemplate timescale="1000" initialization="aei.mp4" media="aes_${'$'}Number${'$'}.m4s">
                      <SegmentTimeline><S d="5000" r="11"/></SegmentTimeline>
                    </SegmentTemplate>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedDash = DashToMp4Downloader.parseMpd("https://cdn.example/video.mpd", dashXml)
        assertEquals(60.0, parsedDash.durationSeconds, 0.1)
        val dashOptions = DashToMp4Downloader.extractDashQualityOptions(parsedDash)
        val eightK = dashOptions.first { it.label == "8K" }
        assertEquals(60.0, eightK.frameRate, 0.01)
        assertEquals("Hindi", eightK.audioLabel) // main role wins over higher bitrate alternate
        assertEquals("5.1", eightK.audioOptions.first { it.languageCode == "en" }.channelsLabel)
    }

    @Test
    fun probeMediaMetadata_fetchesChildPlaylistDurationAndUpgradesSiblingMaster() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val executor = Executors.newSingleThreadExecutor()
        val masterBody = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=640x360,CODECS="avc1.4d401e,mp4a.40.2"
            360p/index.m3u8
        """.trimIndent()
        val childBody = """
            #EXTM3U
            #EXTINF:10.0,
            seg1.ts
            #EXTINF:10.0,
            seg2.ts
            #EXTINF:10.0,
            seg3.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val future = executor.submit {
            repeat(6) {
                val socket = runCatching { server.accept() }.getOrNull() ?: return@repeat
                socket.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    val reqLine = reader.readLine().orEmpty()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val path = reqLine.split(" ").getOrNull(1).orEmpty()
                    val (status, contentType, body) = when {
                        path == "/v1/master.m3u8" || path == "/v2/master.m3u8" ->
                            Triple("200 OK", "application/vnd.apple.mpegurl", masterBody)
                        path.endsWith("1080p/index.m3u8") || path.endsWith("360p/index.m3u8") ->
                            Triple("200 OK", "application/vnd.apple.mpegurl", childBody)
                        else -> Triple("404 Not Found", "text/plain", "not found")
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    val out = s.getOutputStream()
                    out.write(
                        (
                            "HTTP/1.1 $status\r\n" +
                                "Content-Type: $contentType\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            ).toByteArray(Charsets.US_ASCII)
                    )
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        try {
            // (a) HLS master probes child variant for duration + estimated size
            val masterItem = SniffedMediaItem(
                url = "http://127.0.0.1:$port/v1/master.m3u8",
                title = "Master",
                kind = SniffedMediaKind.STREAM,
                mimeHint = "application/vnd.apple.mpegurl"
            )
            val probedMaster = PageMediaSniffer.probeMediaMetadata(masterItem, "http://127.0.0.1:$port/", null)
            assertEquals(30.0, probedMaster.durationSeconds, 0.1)
            assertFalse(probedMaster.isLiveStream)
            assertTrue((probedMaster.estimatedSizeBytes ?: 0L) > 1_000_000L)
            assertEquals("HLS", probedMaster.formatLabel)

            // (b) Media-only variant upgrades via sibling master
            val mediaItem = SniffedMediaItem(
                url = "http://127.0.0.1:$port/v2/360p/index.m3u8",
                title = "Variant",
                kind = SniffedMediaKind.STREAM,
                mimeHint = "application/vnd.apple.mpegurl"
            )
            val probedVariant = PageMediaSniffer.probeMediaMetadata(mediaItem, "http://127.0.0.1:$port/", null)
            assertTrue(probedVariant.availableQualities.contains("1080p"))
            assertTrue(probedVariant.availableQualities.contains("360p"))
            assertEquals(30.0, probedVariant.durationSeconds, 0.1)
        } finally {
            server.close()
            future.cancel(true)
            executor.shutdownNow()
        }
    }

    @Test
    fun hlsDownloader_mediaOnlyFallbackReturnsBestAndAudioOnly() = runBlocking {
        val server = ServerSocket(0)
        val port = server.localPort
        val executor = Executors.newSingleThreadExecutor()
        val mediaBody = """
            #EXTM3U
            #EXTINF:6.0,
            s1.ts
            #EXTINF:6.0,
            s2.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val future = executor.submit {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                socket.use { s ->
                    val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                    val reqLine = reader.readLine().orEmpty()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val path = reqLine.split(" ").getOrNull(1).orEmpty()
                    val (status, body) = if (path == "/only/720p/stream.m3u8") {
                        "200 OK" to mediaBody
                    } else {
                        "404 Not Found" to "missing"
                    }
                    val bytes = body.toByteArray(Charsets.UTF_8)
                    val out = s.getOutputStream()
                    out.write(
                        (
                            "HTTP/1.1 $status\r\n" +
                                "Content-Type: application/vnd.apple.mpegurl\r\n" +
                                "Content-Length: ${bytes.size}\r\n" +
                                "Connection: close\r\n\r\n"
                            ).toByteArray(Charsets.US_ASCII)
                    )
                    out.write(bytes)
                    out.flush()
                }
            }
        }

        try {
            val downloader = HlsToMp4Downloader(OkHttpClient())
            val opts = downloader.probeMasterQualities(
                playlistUrl = "http://127.0.0.1:$port/only/720p/stream.m3u8",
                userAgent = "TestUA",
                referer = null
            )
            assertEquals(2, opts.size)
            assertEquals("720p", opts[0].label)
            assertEquals(12.0, opts[0].durationSeconds, 0.1)
            assertTrue(opts[1].isAudioOnly)
            assertTrue(opts[1].estimatedBytes > 0L)
        } finally {
            server.close()
            future.cancel(true)
            executor.shutdownNow()
        }
    }
}
