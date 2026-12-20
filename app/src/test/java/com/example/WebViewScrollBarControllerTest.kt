package com.example

import com.example.webview.ScrollBarDecision
import com.example.webview.WebViewScrollBarController
import com.example.webview.shouldEmitScrollOffset
import com.example.webview.shouldKeepTopBarVisibleOnRelease
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewScrollBarControllerTest {

    private fun newController() = WebViewScrollBarController(
        hideThresholdPx = 168,
        showThresholdPx = 168,
        topSnapThresholdPx = 48,
        minScrollYToHidePx = 480,
        resizeGuardMs = 280L,
        toggleCooldownMs = 340L
    )

    @Test
    fun slowHighRefreshDragDownAccumulatesSinglePixelStepsAndHides() {
        val controller = newController()
        var y = 600
        var lastDecision = ScrollBarDecision.NO_CHANGE
        for (frame in 1..200) {
            val prevY = y
            y += 1 // 1px/frame typical of slow 90/120Hz drags
            lastDecision = controller.onScroll(
                scrollY = y,
                oldScrollY = prevY,
                nowMs = frame * 8L,
                areBarsVisible = true,
                canScrollDown = true,
                isTouchInNestedScroller = false,
                activePointerDown = true,
                netFingerDragY = -200f
            )
            if (lastDecision == ScrollBarDecision.HIDE) {
                assertEquals(169, frame)
                break
            }
        }
        assertEquals(ScrollBarDecision.HIDE, lastDecision)
    }

    @Test
    fun slowHighRefreshDragUpAccumulatesAndShows() {
        val controller = newController()
        var y = 1200
        var lastDecision = ScrollBarDecision.NO_CHANGE
        for (frame in 1..200) {
            val prevY = y
            y -= 2 // 2px/frame slow drag up
            lastDecision = controller.onScroll(
                scrollY = y,
                oldScrollY = prevY,
                nowMs = frame * 8L,
                areBarsVisible = false,
                canScrollDown = true,
                isTouchInNestedScroller = false,
                activePointerDown = true,
                netFingerDragY = 200f
            )
            if (lastDecision == ScrollBarDecision.SHOW) {
                break
            }
        }
        assertEquals(ScrollBarDecision.SHOW, lastDecision)
    }

    @Test
    fun fastFlingHideAndQuickReversalAfterCooldownShowsCleanly() {
        val controller = newController()
        val hide = controller.onScroll(
            scrollY = 900,
            oldScrollY = 600,
            nowMs = 1000L,
            areBarsVisible = true,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.HIDE, hide)

        // Within 340ms cooldown: no reversal flicker
        val blocked = controller.onScroll(
            scrollY = 600,
            oldScrollY = 900,
            nowMs = 1200L,
            areBarsVisible = false,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.NO_CHANGE, blocked)

        // After 340ms cooldown: fast upward reversal shows bars immediately
        val show = controller.onScroll(
            scrollY = 550,
            oldScrollY = 800,
            nowMs = 1350L,
            areBarsVisible = false,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.SHOW, show)
    }

    @Test
    fun topSnapAlwaysShowsAtAbsoluteTopEvenDuringResizeGuard() {
        val controller = newController()
        controller.onLayoutResized(nowMs = 1000L)
        val decision = controller.onScroll(
            scrollY = 0,
            oldScrollY = 30,
            nowMs = 1050L,
            areBarsVisible = false,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.SHOW, decision)
    }

    @Test
    fun layoutResizeGuardSuppressesOscillation() {
        val controller = newController()
        controller.onLayoutResized(nowMs = 1000L)
        val suppressed = controller.onScroll(
            scrollY = 1000,
            oldScrollY = 600,
            nowMs = 1150L,
            areBarsVisible = true,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.NO_CHANGE, suppressed)

        val allowed = controller.onScroll(
            scrollY = 1300,
            oldScrollY = 1000,
            nowMs = 1280L,
            areBarsVisible = true,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = false,
            netFingerDragY = 0f
        )
        assertEquals(ScrollBarDecision.HIDE, allowed)
    }

    @Test
    fun nestedScrollerAndContradictoryBounceAreIgnored() {
        val controller = newController()
        val nested = controller.onScroll(
            scrollY = 1000,
            oldScrollY = 600,
            nowMs = 1000L,
            areBarsVisible = true,
            canScrollDown = true,
            isTouchInNestedScroller = true,
            activePointerDown = true,
            netFingerDragY = -120f
        )
        assertEquals(ScrollBarDecision.NO_CHANGE, nested)

        // Finger dragging downward (+80f) while WebView emits a positive bounce delta
        val bounce = controller.onScroll(
            scrollY = 1000,
            oldScrollY = 700,
            nowMs = 1500L,
            areBarsVisible = true,
            canScrollDown = true,
            isTouchInNestedScroller = false,
            activePointerDown = true,
            netFingerDragY = 80f
        )
        assertEquals(ScrollBarDecision.NO_CHANGE, bounce)
        assertEquals(0, controller.currentAccumulatedDyForTest())
    }

    @Test
    fun shouldEmitScrollOffsetDeduplicatesRedundantZeroAndSubHalfPixelChanges() {
        assertFalse(shouldEmitScrollOffset(0f, 0f))
        assertTrue(shouldEmitScrollOffset(12f, 0f))
        assertFalse(shouldEmitScrollOffset(10f, 10.3f))
        assertTrue(shouldEmitScrollOffset(10f, 10.6f))
    }

    @Test
    fun topBarHidesAtSixtyPercentOrMoreAndReturnsBelowSixtyPercent() {
        // Hidden 60% (visible 40%) -> auto-hide full
        assertFalse(shouldKeepTopBarVisibleOnRelease(scrollY = 400, topSnapThresholdPx = 48, visibleFraction = 0.40f))
        // Hidden 75% (visible 25%) -> auto-hide full
        assertFalse(shouldKeepTopBarVisibleOnRelease(scrollY = 400, topSnapThresholdPx = 48, visibleFraction = 0.25f))
        // Hidden 59% (visible 41%) -> comes back full
        assertTrue(shouldKeepTopBarVisibleOnRelease(scrollY = 400, topSnapThresholdPx = 48, visibleFraction = 0.41f))
        // Hidden 50% (visible 50%) -> comes back full
        assertTrue(shouldKeepTopBarVisibleOnRelease(scrollY = 400, topSnapThresholdPx = 48, visibleFraction = 0.50f))
        // Near top of page always stays visible even if hidden >= 60%
        assertTrue(shouldKeepTopBarVisibleOnRelease(scrollY = 30, topSnapThresholdPx = 48, visibleFraction = 0.10f))
    }
}
