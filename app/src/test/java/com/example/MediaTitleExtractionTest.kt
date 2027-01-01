package com.example

import android.app.Application
import com.example.webview.PageMediaSniffer
import com.example.webview.SniffedMediaItem
import com.example.webview.SniffedMediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class MediaTitleExtractionTest {

    @Test
    fun decodeHtmlEntities_decodesNamedDecimalAndHex() {
        assertEquals("Tom & Jerry", PageMediaSniffer.decodeHtmlEntities("Tom &amp; Jerry"))
        assertEquals("It's \"Live\"", PageMediaSniffer.decodeHtmlEntities("It&#39;s &quot;Live&quot;"))
        assertEquals("Director’s Cut", PageMediaSniffer.decodeHtmlEntities("Director&#8217;s Cut"))
        assertEquals("Rock'n'Roll", PageMediaSniffer.decodeHtmlEntities("Rock&#x27;n&#x27;Roll"))
    }

    @Test
    fun cleanMediaTitle_stripsClutterAndRejectsGenericOrHashTitles() {
        assertEquals(
            "Breaking News Live",
            PageMediaSniffer.cleanMediaTitle("(3) Breaking News Live - YouTube", "https://youtube.com/watch?v=123")
        )
        assertEquals(
            "Nature Documentary 4K",
            PageMediaSniffer.cleanMediaTitle("Nature Documentary 4K - example.com", "https://www.example.com/watch/1")
        )
        assertEquals(
            "My Show - Episode 1",
            PageMediaSniffer.cleanMediaTitle("My Show - Episode 1", "https://example.com/watch/ep1")
        )
        assertEquals(
            "Big_Buck_Bunny",
            PageMediaSniffer.cleanMediaTitle("Big_Buck_Bunny.mp4", "https://example.com/v")
        )
        assertNull(PageMediaSniffer.cleanMediaTitle("Player", "https://example.com/embed"))
        assertNull(PageMediaSniffer.cleanMediaTitle("Embed", "https://example.com/embed"))
        assertNull(PageMediaSniffer.cleanMediaTitle("master", "https://example.com/video"))
        assertNull(PageMediaSniffer.cleanMediaTitle("playlist", "https://example.com/video"))
        assertNull(PageMediaSniffer.cleanMediaTitle("index", "https://example.com/video"))
        assertNull(PageMediaSniffer.cleanMediaTitle("Loading...", "https://example.com/video"))
        assertNull(PageMediaSniffer.cleanMediaTitle("550e8400-e29b-41d4-a716-446655440000"))
        assertNull(PageMediaSniffer.cleanMediaTitle("deadbeef0123456789abcdef"))
        assertNull(PageMediaSniffer.cleanMediaTitle("https://cdn.example.com/video.mp4"))
        assertNull(PageMediaSniffer.cleanMediaTitle("Stream from cdn.example.com"))
    }

    @Test
    fun pickBestMediaTitle_prefersRealTitleOverFilenameJunkOrUrl() {
        val mediaUrl = "https://cdn.example.com/Big_Buck_Bunny_1080p.mp4"
        assertEquals(
            "Big Buck Bunny Official Movie",
            PageMediaSniffer.pickBestMediaTitle(
                existing = "Big Buck Bunny 1080p",
                candidate = "Big Buck Bunny Official Movie",
                mediaUrl = mediaUrl,
                pageUrl = "https://example.com/watch"
            )
        )
        assertEquals(
            "Solar Eclipse Documentary",
            PageMediaSniffer.pickBestMediaTitle(
                existing = "Player",
                candidate = "Solar Eclipse Documentary - example.com",
                mediaUrl = mediaUrl,
                pageUrl = "https://example.com/watch"
            )
        )
        assertEquals(
            "Solar Eclipse Documentary",
            PageMediaSniffer.pickBestMediaTitle(
                existing = "Solar Eclipse Documentary",
                candidate = "https://cdn.example.com/master.m3u8",
                mediaUrl = mediaUrl,
                pageUrl = "https://example.com/watch"
            )
        )
    }

    @Test
    fun classifyMediaResource_decodesReadableFilenameAndRejectsMasterStreamName() {
        val directItem = PageMediaSniffer.classifyMediaResource(
            url = "https://cdn.example.com/media/Summer%20Road_Trip%2B2026.mp4",
            mimeType = "video/mp4",
            sizeBytes = 12_000_000L,
            titleHint = "Player"
        )
        assertEquals("Summer Road Trip 2026", directItem?.title)

        val streamItem = PageMediaSniffer.classifyMediaResource(
            url = "https://cdn.example.com/hls/master.m3u8",
            mimeType = "application/vnd.apple.mpegurl",
            sizeBytes = 0L,
            titleHint = ""
        )
        assertEquals("Stream from cdn.example.com", streamItem?.title)

        val titledStream = PageMediaSniffer.classifyMediaResource(
            url = "https://cdn.example.com/hls/index.mpd",
            mimeType = "application/dash+xml",
            sizeBytes = 0L,
            titleHint = "(2) Ocean Wonders - YouTube"
        )
        assertEquals("Ocean Wonders", titledStream?.title)
    }

    @Test
    fun mergeMediaLists_preservesBetterExistingTitleAndUpgradesWeakTitle() {
        val realItem = SniffedMediaItem(
            url = "https://cdn.example.com/video/master.m3u8",
            title = "Cosmos Episode 4: A Sky Full of Ghosts",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "",
            detectedAtMs = 1000L
        )
        val weakIncoming = SniffedMediaItem(
            url = "https://cdn.example.com/video/master.m3u8",
            title = "Player",
            kind = SniffedMediaKind.STREAM,
            qualityLabel = "1080p",
            detectedAtMs = 2000L
        )
        val mergedKeepReal = PageMediaSniffer.mergeMediaLists(listOf(realItem), listOf(weakIncoming))
        assertEquals(1, mergedKeepReal.size)
        assertEquals("Cosmos Episode 4: A Sky Full of Ghosts", mergedKeepReal.first().title)
        assertEquals("1080p", mergedKeepReal.first().qualityLabel)

        val upgraded = PageMediaSniffer.mergeMediaLists(
            listOf(realItem.copy(title = "master")),
            listOf(weakIncoming.copy(title = "Cosmos Episode 4: A Sky Full of Ghosts"))
        )
        assertEquals("Cosmos Episode 4: A Sky Full of Ghosts", upgraded.first().title)
    }

    @Test
    fun parseFrameBridgeAndDomMediaJson_fallBackToTopLevelPageTitleOnJunkItemTitle() {
        val iframeJson = """
            {
              "items": [
                {
                  "url": "https://cdn.example.com/embed/master.m3u8",
                  "kind": "stream",
                  "title": "Embed Player",
                  "mime": "application/vnd.apple.mpegurl",
                  "refererUrl": "https://player.example.org/e/1"
                }
              ]
            }
        """.trimIndent()
        val parsed = PageMediaSniffer.parseFrameBridgeMediaJson(
            rawJson = iframeJson,
            pageTitle = "Interstellar Official Trailer - YouTube"
        )
        assertEquals(1, parsed.size)
        assertEquals("Interstellar Official Trailer", parsed.first().title)

        val domJson = """
            [
              {
                "url": "https://cdn.example.com/embed/clip.mp4",
                "kind": "video",
                "title": "Full Match Highlights &amp; Goals",
                "mime": "video/mp4"
              }
            ]
        """.trimIndent()
        val parsedDom = PageMediaSniffer.parseDomMediaJson(
            rawJson = domJson,
            pageTitle = "Video Player"
        )
        assertEquals(1, parsedDom.size)
        assertEquals("Full Match Highlights & Goals", parsedDom.first().title)
    }

    @Test
    fun injectedScriptsContainStructuredTitleExtractionHelpers() {
        val bridgeJs = PageMediaSniffer.buildDocumentStartMediaHookJs()
        val domJs = PageMediaSniffer.buildDomMediaExtractJs()
        assertTrue(bridgeJs.contains("extractBestPageTitle"))
        assertTrue(bridgeJs.contains("pickElementTitle"))
        assertTrue(bridgeJs.contains("application/ld+json"))
        assertTrue(bridgeJs.contains("og:title"))
        assertTrue(bridgeJs.contains("titleHint"))
        assertTrue(domJs.contains("extractDomBestPageTitle"))
        assertTrue(domJs.contains("pickDomElTitle"))
        assertTrue(domJs.contains("application/ld+json"))
        assertTrue(domJs.contains("og:title"))
    }

    @Test
    fun resolveBestMediaTitle_upgradesWeakItemTitleUsingPageTitle() {
        val item = SniffedMediaItem(
            url = "https://cdn.example.com/stream/index.m3u8",
            title = "Stream from cdn.example.com",
            kind = SniffedMediaKind.STREAM,
            refererUrl = "https://example.com/watch"
        )
        assertEquals(
            "Dune Part Two Preview",
            PageMediaSniffer.resolveBestMediaTitle(
                item = item,
                pageTitle = "Dune Part Two Preview - example.com",
                pageUrl = "https://example.com/watch"
            )
        )
    }
}
