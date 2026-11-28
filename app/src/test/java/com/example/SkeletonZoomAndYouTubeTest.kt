package com.example

import com.example.blocker.AdBlockerMode
import com.example.blocker.ContentBlockerEngine
import com.example.ui.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkeletonZoomAndYouTubeTest {

    @Test
    fun textZoomCyclesThroughAllStepsAndReturnsToDefault() {
        val viewModel = BrowserViewModel()
        assertEquals(100, viewModel.uiState.value.textZoomPercent)

        assertEquals(125, viewModel.cycleTextZoomPercent())
        assertEquals(125, viewModel.uiState.value.textZoomPercent)

        assertEquals(150, viewModel.cycleTextZoomPercent())
        assertEquals(150, viewModel.uiState.value.textZoomPercent)

        assertEquals(100, viewModel.cycleTextZoomPercent())
        assertEquals(100, viewModel.uiState.value.textZoomPercent)

        viewModel.setTextZoomPercent(300)
        assertEquals(250, viewModel.uiState.value.textZoomPercent)

        viewModel.setTextZoomPercent(10)
        assertEquals(50, viewModel.uiState.value.textZoomPercent)

        viewModel.setTextZoomPercent(100)
        assertEquals(100, viewModel.uiState.value.textZoomPercent)
    }

    @Test
    fun youtubePlaybackAllowedWhileAdHostsBlocked() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)

        val viewModel = BrowserViewModel()
        viewModel.submitSearch("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(viewModel.uiState.value.isViewingWeb)
        assertEquals("https://m.youtube.com/watch?v=dQw4w9WgXcQ", viewModel.uiState.value.currentUrl)

        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertNotNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/id",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
    }
}
