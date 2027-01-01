package com.example

import com.example.downloads.DownloadBandwidthLimiter
import com.example.network.DataSavingOptimizer
import com.example.webview.SystemWebViewEngine
import com.example.webview.WebViewMediaScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPolicyAndDataSaverTest {

    @Test
    fun `download bandwidth limiter selects adaptive chunk sizes`() {
        assertEquals(
            DownloadBandwidthLimiter.TURTLE_READ_CHUNK_BYTES,
            DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = true, rateLimited = false)
        )
        assertEquals(
            DownloadBandwidthLimiter.TURTLE_READ_CHUNK_BYTES,
            DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = true, rateLimited = true)
        )
        assertEquals(
            DownloadBandwidthLimiter.DEFAULT_READ_CHUNK_BYTES,
            DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = false, rateLimited = true)
        )
        assertEquals(
            DownloadBandwidthLimiter.FAST_READ_CHUNK_BYTES,
            DownloadBandwidthLimiter.readChunkBytes(turtleEnabled = false, rateLimited = false)
        )
    }

    @Test
    fun `data saver optimizes twitter, medium, audio, offscreen gifs, and syncs quality ceiling`() {
        val js = DataSavingOptimizer.buildDataSavingJs()
        assertTrue(js.contains("pbs.twimg.com"))
        assertTrue(js.contains("miro.medium.com"))
        assertTrue(js.contains("tag === 'AUDIO'"))
        assertTrue(js.contains("IntersectionObserver"))
        assertTrue(js.contains("__browsonSyncMediaQualityPolicy"))
        assertTrue(js.contains("isYouTubePageHost"))
    }

    @Test
    fun `media playback policy blocks non-YouTube autoplay and ramps quality 240p to 720p`() {
        val js = WebViewMediaScripts.buildMediaPlaybackPolicyJs()
        assertTrue(js.contains("youtube.com"))
        assertTrue(js.contains("youtu.be"))
        assertTrue(js.contains("NotAllowedError"))
        assertTrue(js.contains("Autoplay blocked by Browson"))
        assertTrue(js.contains("{ height: 240, yt: 'small', minPlayedSec: 0 }"))
        assertTrue(js.contains("{ height: 360, yt: 'medium', minPlayedSec: 4 }"))
        assertTrue(js.contains("{ height: 480, yt: 'large', minPlayedSec: 8 }"))
        assertTrue(js.contains("{ height: 720, yt: 'hd720', minPlayedSec: 14 }"))
        assertTrue(js.contains("__browsonDataSavingEnabled === true ? 2 : 3"))
        assertTrue(js.contains("__browsonUserQualityOverride"))
        assertTrue(js.contains("getSortedVideoSources"))
        assertTrue(js.contains("applyHlsQualityStep"))

        // Verify notification/internal play controls remain allowed
        assertTrue(WebViewMediaScripts.buildPlayMediaJs().contains("__browsonAllowProgrammaticPlay"))
        assertTrue(WebViewMediaScripts.buildTogglePlayPauseMediaJs().contains("__browsonAllowProgrammaticPlay"))
        assertEquals(js, SystemWebViewEngine.buildMediaPlaybackPolicyJs())
    }
}
