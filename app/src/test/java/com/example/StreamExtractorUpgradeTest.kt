package com.example

import com.example.downloads.DashToMp4Downloader
import com.example.downloads.HlsToMp4Downloader
import com.example.downloads.ParsedHlsPlaylist
import com.example.webview.PageMediaSniffer
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamExtractorUpgradeTest {

    @Test
    fun `hls audio-only stream-inf variants route to Audio Only with real codec bitrate and url`() {
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=3200000,RESOLUTION=1280x720,CODECS="avc1.64001f"
            video_720p.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=192000,AVERAGE-BANDWIDTH=160000,CODECS="mp4a.40.2"
            audio_high.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=96000,CODECS="mp4a.40.5"
            audio_low.m3u8
        """.trimIndent()

        val parsed = HlsToMp4Downloader.parsePlaylist(
            "https://cdn.example.com/media/master.m3u8",
            masterM3u8
        )
        assertTrue(parsed is ParsedHlsPlaylist.Master)
        val master = (parsed as ParsedHlsPlaylist.Master).master

        val options = HlsToMp4Downloader.extractMasterQualityOptions(master, durationSeconds = 100.0)
        val videoOptions = options.filterNot { it.isAudioOnly }
        val audioOnlyOption = options.firstOrNull { it.isAudioOnly }

        assertEquals(1, videoOptions.size)
        assertEquals("720p", videoOptions.first().label)
        assertNotNull(audioOnlyOption)
        assertEquals("https://cdn.example.com/media/audio_high.m3u8", audioOnlyOption!!.variantUrl)
        assertEquals(160_000L, audioOnlyOption.bandwidth)
        assertTrue("Expected AAC codec label, got '${audioOnlyOption.codecLabel}'", audioOnlyOption.codecLabel.contains("AAC", ignoreCase = true))
        assertEquals(2_000_000L, audioOnlyOption.estimatedBytes)

        val sniffed = PageMediaSniffer.parseHlsMasterManifest(masterM3u8)
        assertTrue("Expected 720p qualityLabel, got '${sniffed.qualityLabel}'", sniffed.qualityLabel.orEmpty().startsWith("720p"))
        assertEquals(3_200_000L, sniffed.bestBandwidthBps)
        assertEquals(160_000L, sniffed.audioBandwidthBps)
        assertTrue("Expected AAC in audioDetails, got '${sniffed.audioDetails}'", sniffed.audioDetails.orEmpty().contains("AAC", ignoreCase = true))
    }

    @Test
    fun `hls keeps both mp4 and webm options at same resolution while deduplicating same container`() {
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=5000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p_h264_high.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4100000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p_h264_low.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3800000,RESOLUTION=1920x1080,CODECS="vp09.00.40.08,opus"
            1080p_vp9.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3400000,RESOLUTION=1920x1080,CODECS="vp09.00.40.08,opus"
            1080p_vp9_alt.m3u8
        """.trimIndent()

        val parsed = HlsToMp4Downloader.parsePlaylist("https://cdn.example.com/hls/master.m3u8", masterM3u8)
        val master = (parsed as ParsedHlsPlaylist.Master).master
        val videos = HlsToMp4Downloader.extractMasterQualityOptions(master).filterNot { it.isAudioOnly }

        assertEquals(2, videos.size)
        assertEquals("https://cdn.example.com/hls/1080p_h264_high.m3u8", videos[0].variantUrl)
        assertEquals("https://cdn.example.com/hls/1080p_vp9.m3u8", videos[1].variantUrl)
        assertTrue(videos[0].codecLabel.contains("H.264", ignoreCase = true) || videos[0].codecLabel.contains("AVC", ignoreCase = true))
        assertTrue(videos[1].codecLabel.contains("VP9", ignoreCase = true))
    }

    @Test
    fun `dash keeps both mp4 and webm options at same resolution and estimates audio size when bandwidth is zero`() {
        val mpd = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD type="static" mediaPresentationDuration="PT60S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v_h264_hi" codecs="avc1.640028" width="1920" height="1080" bandwidth="4800000">
                    <BaseURL>https://cdn.example.com/1080_h264_hi.mp4</BaseURL>
                  </Representation>
                  <Representation id="v_h264_lo" codecs="avc1.640028" width="1920" height="1080" bandwidth="3900000">
                    <BaseURL>https://cdn.example.com/1080_h264_lo.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="video" mimeType="video/webm">
                  <Representation id="v_vp9" codecs="vp09.00.40.08" width="1920" height="1080" bandwidth="3500000">
                    <BaseURL>https://cdn.example.com/1080_vp9.webm</BaseURL>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/webm" lang="en">
                  <Representation id="a_opus" codecs="opus" bandwidth="0">
                    <AudioChannelConfiguration value="2" />
                    <BaseURL>https://cdn.example.com/audio_opus.webm</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val parsed = DashToMp4Downloader.parseMpd("https://cdn.example.com/manifest.mpd", mpd)
        val options = DashToMp4Downloader.extractDashQualityOptions(parsed)
        val videos = options.filterNot { it.isAudioOnly }
        val audioOnly = options.firstOrNull { it.isAudioOnly }

        assertEquals(2, videos.size)
        assertEquals("v_h264_hi", videos[0].trackId)
        assertEquals("v_vp9", videos[1].trackId)
        assertNotNull(audioOnly)
        assertTrue("Expected positive hinted audio bitrate", audioOnly!!.bandwidth > 0L)
        assertTrue("Expected positive estimated audio size", audioOnly.estimatedBytes > 0L)
        assertEquals("Opus", audioOnly.codecLabel)
        assertTrue("Expected .webm fallback or Opus subtitle", audioOnly.subtitle.contains("Opus", ignoreCase = true))
    }

    @Test
    fun `hls byte range computes exact size in downloader probe and sniffer manifest parser`() = runBlocking {
        val vodByteRange = """
            #EXTM3U
            #EXT-X-VERSION:4
            #EXT-X-PLAYLIST-TYPE:VOD
            #EXT-X-TARGETDURATION:6
            #EXT-X-MAP:URI="stream.mp4",BYTERANGE="1000@0"
            #EXTINF:5.0,
            #EXT-X-BYTERANGE:50000@1000
            stream.mp4
            #EXTINF:5.0,
            #EXT-X-BYTERANGE:70000@51000
            stream.mp4
            #EXT-X-ENDLIST
        """.trimIndent()

        val parsed = HlsToMp4Downloader.parsePlaylist("https://cdn.example.com/vod/720p.m3u8", vodByteRange)
        assertTrue(parsed is ParsedHlsPlaylist.Media)
        val exactBytes = HlsToMp4Downloader.computeExactByteRangeSize((parsed as ParsedHlsPlaylist.Media).media)
        assertEquals(121_000L, exactBytes)

        val sniffed = PageMediaSniffer.parseHlsMasterManifest(vodByteRange)
        assertEquals(120_000L, sniffed.sizeBytes)
        assertFalse(sniffed.isLive)

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.endsWith("720p.m3u8")) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(vodByteRange.toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(404)
                        .message("Not Found")
                        .body("missing".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            }
            .build()
        val downloader = HlsToMp4Downloader(httpClient = client)
        val options = downloader.probeMasterQualities(
            playlistUrl = "https://cdn.example.com/vod/720p.m3u8",
            userAgent = "Test",
            referer = null,
            initialManifestBody = vodByteRange
        )
        val videoOpt = options.first { !it.isAudioOnly }
        assertEquals(121_000L, videoOpt.estimatedBytes)
        assertFalse("Byte-range VOD size should be exact, not estimated", videoOpt.isEstimatedSize)
        assertEquals(10.0, videoOpt.durationSeconds, 0.01)
    }

    @Test
    fun `hls probeMasterQualities falls back to secondary variant when top variant fails`() = runBlocking {
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p_dead.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=2400000,RESOLUTION=1280x720,CODECS="avc1.64001f,mp4a.40.2"
            720p_ok.m3u8
        """.trimIndent()
        val media720 = """
            #EXTM3U
            #EXT-X-TARGETDURATION:10
            #EXTINF:10.0,
            #EXT-X-BYTERANGE:300000@0
            seg1.ts
            #EXTINF:10.0,
            #EXT-X-BYTERANGE:300000@300000
            seg2.ts
            #EXT-X-ENDLIST
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                if (url.endsWith("1080p_dead.m3u8")) {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .body("denied".toResponseBody("text/plain".toMediaType()))
                        .build()
                } else {
                    Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(media720.toResponseBody("application/vnd.apple.mpegurl".toMediaType()))
                        .build()
                }
            }
            .build()
        val downloader = HlsToMp4Downloader(httpClient = client)
        val options = downloader.probeMasterQualities(
            playlistUrl = "https://cdn.example.com/multi/master.m3u8",
            userAgent = "Test",
            referer = null,
            initialManifestBody = masterM3u8
        )
        val opt1080 = options.first { it.label == "1080p" }
        val opt720 = options.first { it.label == "720p" }
        assertEquals(20.0, opt1080.durationSeconds, 0.01)
        assertTrue("1080p should get estimated size from fallback duration", opt1080.estimatedBytes > 0L)
        assertTrue(opt1080.isEstimatedSize)
        assertEquals(600_000L, opt720.estimatedBytes)
        assertFalse("720p byte-range size should be exact", opt720.isEstimatedSize)
    }

    @Test
    fun `dash parseMpd and sniffer infer video and audio tracks from codecs when mimeType is omitted`() {
        val mpdNoMime = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD type="static" mediaPresentationDuration="PT30S">
              <Period>
                <AdaptationSet>
                  <Representation id="v1" codecs="avc1.640028" width="1280" height="720" bandwidth="2000000">
                    <BaseURL>https://cdn.example.com/v720.mp4</BaseURL>
                  </Representation>
                </AdaptationSet>
                <AdaptationSet lang="es">
                  <Representation id="a1" codecs="mp4a.40.2" bandwidth="128000">
                    <BaseURL>https://cdn.example.com/a_es.m4a</BaseURL>
                  </Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()

        val parsed = DashToMp4Downloader.parseMpd("https://cdn.example.com/no_mime.mpd", mpdNoMime)
        assertEquals(1, parsed.videoTracks.size)
        assertEquals("v1", parsed.videoTracks.first().id)
        assertEquals(1, parsed.audioTracks.size)
        assertEquals("a1", parsed.audioTracks.first().id)

        val sniffed = PageMediaSniffer.parseDashManifest(mpdNoMime)
        assertTrue("Expected 720p qualityLabel, got '${sniffed.qualityLabel}'", sniffed.qualityLabel.orEmpty().startsWith("720p"))
        assertEquals(2_128_000L, sniffed.bestBandwidthBps)
        assertEquals(128_000L, sniffed.audioBandwidthBps)
        assertEquals(1, sniffed.audioTrackCount)
        assertTrue(sniffed.audioLanguage.orEmpty().contains("Spanish", ignoreCase = true))

        val flatMpdNoMime = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD type="static" mediaPresentationDuration="PT30S">
              <Representation id="v_flat" codecs="vp09.00.40.08" width="1920" height="1080" bandwidth="3000000" />
              <Representation id="a_flat" codecs="opus" bandwidth="0" lang="fr" />
            </MPD>
        """.trimIndent()
        val sniffedFlat = PageMediaSniffer.parseDashManifest(flatMpdNoMime)
        assertTrue("Expected 1080p qualityLabel, got '${sniffedFlat.qualityLabel}'", sniffedFlat.qualityLabel.orEmpty().startsWith("1080p"))
        assertEquals(1, sniffedFlat.audioTrackCount)
        assertTrue(sniffedFlat.audioDetails.orEmpty().contains("Opus", ignoreCase = true))
    }

    @Test
    fun `hls and dash strictly prefer H264 and AAC over HEVC AC3 and WebM at same resolution`() {
        val hlsMaster = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=6000000,RESOLUTION=1920x1080,CODECS="hvc1.1.6.L120.90,mp4a.40.2"
            1080p_hevc.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=4200000,RESOLUTION=1920x1080,CODECS="avc1.640028,mp4a.40.2"
            1080p_h264.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3800000,RESOLUTION=1920x1080,CODECS="vp09.00.40.08,opus"
            1080p_vp9.m3u8
        """.trimIndent()
        val master = (HlsToMp4Downloader.parsePlaylist("https://cdn.example.com/master.m3u8", hlsMaster) as ParsedHlsPlaylist.Master).master
        val bestHls = HlsToMp4Downloader.pickBestVariant(master.variants)!!
        assertEquals("https://cdn.example.com/1080p_h264.m3u8", bestHls.url)

        val dashMpd = """
            <?xml version="1.0" encoding="UTF-8"?>
            <MPD type="static" mediaPresentationDuration="PT60S">
              <Period>
                <AdaptationSet contentType="video" mimeType="video/mp4">
                  <Representation id="v_hevc" codecs="hvc1.1.6.L120.90" width="1920" height="1080" bandwidth="6000000" />
                  <Representation id="v_h264" codecs="avc1.640028" width="1920" height="1080" bandwidth="4000000" />
                </AdaptationSet>
                <AdaptationSet contentType="audio" mimeType="audio/mp4" lang="en">
                  <Representation id="a_eac3" codecs="ec-3" bandwidth="640000" />
                  <Representation id="a_aac" codecs="mp4a.40.2" bandwidth="128000" />
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedDash = DashToMp4Downloader.parseMpd("https://cdn.example.com/movie.mpd", dashMpd)
        assertEquals("v_h264", DashToMp4Downloader.pickBestVideoTrack(parsedDash.videoTracks)!!.id)
        assertEquals("a_aac", DashToMp4Downloader.pickBestAudioTrack(parsedDash.audioTracks)!!.id)
    }

    @Test
    fun `mergeMediaLists collapses 4 duplicate mirror master streams into one card with combined metadata`() {
        val pageRef = "https://vegamovies34.example/movie-2026/"
        val title = "Download Avengers: Doomsday 2026 Hindi English"
        val mirror1 = com.example.webview.SniffedMediaItem(
            url = "https://edge1.cdn.example/s1/master.m3u8?tok=aaa",
            title = title,
            kind = com.example.webview.SniffedMediaKind.STREAM,
            refererUrl = pageRef,
            qualityLabel = "798p / 532p / 356p / 266p (3.0 Mbps)",
            availableQualities = listOf("798p", "532p", "356p", "266p"),
            audioLanguage = "Hindi, English",
            estimatedSizeBytes = 2_600_000_000L,
            durationSeconds = 8160.0,
            formatLabel = "HLS",
            hasManifestMetadata = true,
            isVariantPlaylist = false
        )
        val mirror2 = mirror1.copy(
            url = "https://edge2.cdn.example/s2/master.m3u8?tok=bbb",
            audioLanguage = "Hindi, English, Tamil, Telugu",
            estimatedSizeBytes = 2_860_000_000L
        )
        val mirror3 = mirror1.copy(
            url = "https://edge3.cdn.example/s3/master.m3u8?tok=ccc",
            availableQualities = listOf("1080p", "798p", "532p"),
            qualityLabel = "1080p / 798p / 532p"
        )
        val mirror4 = mirror1.copy(
            url = "https://edge4.cdn.example/s4/master.m3u8?tok=ddd",
            estimatedSizeBytes = 2_860_000_000L
        )
        val distinctTrailer = mirror1.copy(
            url = "https://edge5.cdn.example/trailer/master.m3u8",
            title = "Official Trailer 2026",
            durationSeconds = 150.0,
            estimatedSizeBytes = 40_000_000L
        )

        val merged = PageMediaSniffer.mergeMediaLists(
            existing = emptyList(),
            incoming = listOf(mirror1, mirror2, mirror3, mirror4, distinctTrailer)
        )
        assertEquals(2, merged.size)
        val main = merged.first { it.durationSeconds > 1000.0 }
        assertTrue(main.availableQualities.containsAll(listOf("1080p", "798p", "532p", "356p", "266p")))
        assertTrue(main.audioLanguage.orEmpty().contains("Tamil", ignoreCase = true))
        assertTrue(main.audioLanguage.orEmpty().contains("Telugu", ignoreCase = true))
        assertEquals(2_860_000_000L, main.estimatedSizeBytes)
        assertTrue(merged.any { it.url == distinctTrailer.url })
    }
}
