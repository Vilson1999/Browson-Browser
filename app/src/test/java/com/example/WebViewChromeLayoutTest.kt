package com.example

import com.example.ui.computeWebViewBottomChromeLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewChromeLayoutTest {

    @Test
    fun `classic overlay scroll-up keeps webview height steady and aligns bottom edge to rising toolbar`() {
        val navPx = 48
        val toolbarPx = 147 // 49dp at 3x

        for (step in 1..9) {
            val vis = step / 10f
            val layout = computeWebViewBottomChromeLayout(
                hasScaffoldBottomBar = false,
                useOverlayBottomToolbar = true,
                showBottomToolbar = true,
                pinToolbarImmediately = false,
                effectiveVisibility = vis,
                navBarBottomPx = navPx,
                toolbarContentHeightPx = toolbarPx,
                expressiveTopMarginPx = 0
            )
            assertFalse(layout.settledVisible)
            // Layout height stays steady (nav bar only) — zero per-frame Chromium resize
            assertEquals(navPx, layout.bottomOverlayHeightPx)
            // WebView upward shift matches the visible portion of the rising toolbar exactly
            val toolbarTopFromNavBottom = toolbarPx - layout.toolbarTranslationYPx
            assertEquals(layout.bottomToolbarSlidePx.toFloat(), toolbarTopFromNavBottom, 0.01f)
        }
    }

    @Test
    fun `classic overlay settled visible commits reserved height and clears slide offset atomically`() {
        val navPx = 48
        val toolbarPx = 147

        val layout = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = true,
            pinToolbarImmediately = false,
            effectiveVisibility = 0.995f,
            navBarBottomPx = navPx,
            toolbarContentHeightPx = toolbarPx,
            expressiveTopMarginPx = 0
        )

        assertTrue(layout.settledVisible)
        assertEquals(navPx + toolbarPx, layout.bottomOverlayHeightPx)
        assertEquals(0, layout.bottomToolbarSlidePx)
        assertEquals(0f, layout.toolbarTranslationYPx, 0.01f)
    }

    @Test
    fun `expressive pill overlay excludes top margin so webview meets pill top edge with zero gap or overlap`() {
        val navPx = 48
        val toolbarPx = 198 // 66dp at 3x (6dp top + 54dp pill + 6dp bottom)
        val topMarginPx = 18 // 6dp at 3x
        val reservedPx = toolbarPx - topMarginPx // 180px (60dp)

        // Early frame before pill clears the 6dp transparent top margin: no shift yet
        val early = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = true,
            pinToolbarImmediately = false,
            effectiveVisibility = 0.05f,
            navBarBottomPx = navPx,
            toolbarContentHeightPx = toolbarPx,
            expressiveTopMarginPx = topMarginPx
        )
        assertEquals(0, early.bottomToolbarSlidePx)
        assertEquals(navPx, early.bottomOverlayHeightPx)

        // Mid slide-in: WebView visual bottom == pill top edge from nav bar bottom
        val mid = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = true,
            pinToolbarImmediately = false,
            effectiveVisibility = 0.5f,
            navBarBottomPx = navPx,
            toolbarContentHeightPx = toolbarPx,
            expressiveTopMarginPx = topMarginPx
        )
        val pillTopFromNavBottom = (toolbarPx - mid.toolbarTranslationYPx) - topMarginPx
        assertEquals(mid.bottomToolbarSlidePx.toFloat(), pillTopFromNavBottom, 0.01f)
        assertEquals(navPx, mid.bottomOverlayHeightPx)

        // Settled: reserves pill + bottom margin (180px), slide resets to 0
        val settled = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = true,
            pinToolbarImmediately = false,
            effectiveVisibility = 1f,
            navBarBottomPx = navPx,
            toolbarContentHeightPx = toolbarPx,
            expressiveTopMarginPx = topMarginPx
        )
        assertTrue(settled.settledVisible)
        assertEquals(navPx + reservedPx, settled.bottomOverlayHeightPx)
        assertEquals(0, settled.bottomToolbarSlidePx)
    }

    @Test
    fun `scroll-down hide expands webview immediately without upward shift so retracting bar masks repaint`() {
        val navPx = 48
        val toolbarPx = 147

        val hiding = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = false,
            pinToolbarImmediately = false,
            effectiveVisibility = 0.5f,
            navBarBottomPx = navPx,
            toolbarContentHeightPx = toolbarPx,
            expressiveTopMarginPx = 0
        )

        assertFalse(hiding.settledVisible)
        assertEquals(navPx, hiding.bottomOverlayHeightPx)
        assertEquals(0, hiding.bottomToolbarSlidePx)
        assertTrue(hiding.toolbarTranslationYPx > 0f)
    }

    @Test
    fun `pinToolbarImmediately reserves height on frame zero without sliding webview`() {
        val layout = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = false,
            useOverlayBottomToolbar = true,
            showBottomToolbar = true,
            pinToolbarImmediately = true,
            effectiveVisibility = 1f,
            navBarBottomPx = 36,
            toolbarContentHeightPx = 147,
            expressiveTopMarginPx = 0
        )

        assertTrue(layout.settledVisible)
        assertEquals(183, layout.bottomOverlayHeightPx)
        assertEquals(0, layout.bottomToolbarSlidePx)
    }

    @Test
    fun `scaffold bottom bar disables overlay height and slide offset`() {
        val layout = computeWebViewBottomChromeLayout(
            hasScaffoldBottomBar = true,
            useOverlayBottomToolbar = false,
            showBottomToolbar = true,
            pinToolbarImmediately = false,
            effectiveVisibility = 1f,
            navBarBottomPx = 48,
            toolbarContentHeightPx = 147,
            expressiveTopMarginPx = 0
        )

        assertEquals(0, layout.bottomOverlayHeightPx)
        assertEquals(0, layout.bottomToolbarSlidePx)
        assertEquals(0, layout.overlayToolbarVisiblePx)
    }
}
