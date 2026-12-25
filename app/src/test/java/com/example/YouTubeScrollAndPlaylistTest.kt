package com.example

import com.example.webview.SystemWebViewEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeScrollAndPlaylistTest {

    @Test
    fun `youtube layout script keeps playlist scrollable without overflow hidden deadlock`() {
        val script = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        assertNotNull(script)
        val js = script!!

        // Previously forced overflow: hidden on direct panel wrappers, blocking playlist scroll
        assertFalse(js.contains("display: flex !important; flex-direction: column !important; overflow: hidden !important;"))

        // Panel wrappers & item containers must allow vertical touch scrolling cleanly
        assertTrue(js.contains("[data-browson-panel-offset=\"1\"] .playlist-items"))
        assertTrue(js.contains("[data-browson-panel-offset=\"1\"] #contents"))
        assertTrue(js.contains("touch-action: pan-y !important"))
        assertTrue(js.contains("overscroll-behavior-y: contain !important"))
        assertTrue(js.contains("padding-bottom: 72px !important"))
    }

    @Test
    fun `youtube layout script stabilizes spacer and header measurements during fast scroll`() {
        val js = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=dQw4w9WgXcQ")!!

        // Sticky spacer is not removed mid-scroll when scrollY > 4
        assertTrue(js.contains("isOutOfFlowFixed || scrollY <= 4"))
        // Panel style writes are diff-guarded to avoid per-frame layout invalidation
        assertTrue(js.contains("browsonPanelTop"))
        assertTrue(js.contains("browsonPanelH"))
        // Header re-measurement skips transient scrolled-away state while scrolled down
        assertTrue(js.contains("curScrollY <= 8"))

        // Preserve existing required tokens for YouTube layout suite compatibility
        assertTrue(js.contains("syncBelowPlayerSpacing"))
        assertTrue(js.contains("browson-yt-below-spacer"))
        assertTrue(js.contains("ytm-playlist-panel-renderer"))
        assertTrue(js.contains("findOverlayContainer"))
        assertTrue(js.contains("hasPlaylistOrPanel"))
        assertTrue(js.contains("isOutOfFlowFixed"))
        assertTrue(js.contains("scrollSyncRaf"))
        assertTrue(js.contains("z-index: 25 !important"))
        assertTrue(js.contains("rawPlayerBottom + 2"))
        assertTrue(js.contains("docPlayerBottom + 2"))
        assertTrue(js.contains("hasActivePanelOffset"))
        assertTrue(js.contains("browsonShortsCardCount"))
    }

    @Test
    fun `nested scroll detector script notifies native bridge for playlists and scrollable panels`() {
        val detectorJs = SystemWebViewEngine.buildNestedScrollDetectorJs()
        assertTrue(detectorJs.contains("BrowsonTouchBridge"))
        assertTrue(detectorJs.contains("setNestedScrollActive"))
        assertTrue(detectorJs.contains("YTM-PLAYLIST-PANEL-RENDERER"))
        assertTrue(detectorJs.contains("YTM-ENGAGEMENT-PANEL"))
        assertTrue(detectorJs.contains("playlist-items"))
        assertTrue(detectorJs.contains("scrollHeight > el.clientHeight + 2"))
    }

    @Test
    fun `youtube watch page shows related shorts in a single horizontal row only`() {
        val js = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=dQw4w9WgXcQ")!!
        assertTrue(js.contains("html.browson-yt-watch ytm-reel-shelf-renderer .reel-shelf-items, html.browson-yt-watch [data-browson-shorts-track=\"1\"] { display: flex !important; flex-direction: row !important; flex-wrap: nowrap !important;"))
        assertTrue(js.contains("overflow-x: auto !important; overflow-y: hidden !important;"))
        assertTrue(js.contains("html.browson-yt-watch ytm-reel-shelf-renderer .reel-shelf-items > *, html.browson-yt-watch [data-browson-shorts-card=\"1\"] { width: 140px !important;"))
        assertTrue(js.contains("var isWatchCtx = docEl.classList.contains('browson-yt-watch');"))
        assertFalse(js.contains("if (!docEl || docEl.classList.contains('browson-yt-shorts') || docEl.classList.contains('browson-yt-watch')) return;"))
    }
}
