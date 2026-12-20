package com.example.webview

import kotlin.math.abs

internal enum class ScrollBarDecision {
    NO_CHANGE,
    SHOW,
    HIDE
}

/**
 * Pure scroll-bar visibility state machine tuned for both slow 120Hz drags (1-2px/frame)
 * and fast flings without oscillation when WebView resizes.
 */
internal class WebViewScrollBarController(
    private val hideThresholdPx: Int,
    private val showThresholdPx: Int,
    private val topSnapThresholdPx: Int,
    private val minScrollYToHidePx: Int,
    private val resizeGuardMs: Long = 280L,
    private val toggleCooldownMs: Long = 340L
) {
    private var accumulatedScrollDy: Int = 0
    private var lastBarToggleTimeMs: Long = -toggleCooldownMs
    private var lastLayoutResizeTimeMs: Long = -resizeGuardMs

    fun resetAccumulated() {
        accumulatedScrollDy = 0
    }

    fun onLayoutResized(nowMs: Long) {
        lastLayoutResizeTimeMs = nowMs
        accumulatedScrollDy = 0
    }

    fun onScroll(
        scrollY: Int,
        oldScrollY: Int,
        nowMs: Long,
        areBarsVisible: Boolean,
        canScrollDown: Boolean,
        isTouchInNestedScroller: Boolean,
        activePointerDown: Boolean,
        netFingerDragY: Float
    ): ScrollBarDecision {
        if (scrollY <= topSnapThresholdPx && !isTouchInNestedScroller) {
            accumulatedScrollDy = 0
            val canSnapShow = scrollY <= 2 ||
                (nowMs - lastLayoutResizeTimeMs >= resizeGuardMs && nowMs - lastBarToggleTimeMs >= 220L)
            return if (!areBarsVisible && canSnapShow) {
                lastBarToggleTimeMs = nowMs
                ScrollBarDecision.SHOW
            } else {
                ScrollBarDecision.NO_CHANGE
            }
        }

        if (nowMs - lastLayoutResizeTimeMs < resizeGuardMs || isTouchInNestedScroller) {
            accumulatedScrollDy = 0
            return ScrollBarDecision.NO_CHANGE
        }

        val dy = scrollY - oldScrollY
        if (dy == 0) return ScrollBarDecision.NO_CHANGE

        if (nowMs - lastBarToggleTimeMs < toggleCooldownMs) {
            accumulatedScrollDy = 0
            return ScrollBarDecision.NO_CHANGE
        }

        // Ignore scroll deltas that directly contradict the user's active finger drag
        // (e.g., Chromium rubber-band bounce or anchor adjustments).
        if (activePointerDown &&
            ((netFingerDragY < -18f && dy < 0) || (netFingerDragY > 18f && dy > 0))
        ) {
            accumulatedScrollDy = 0
            return ScrollBarDecision.NO_CHANGE
        }

        if ((dy > 0 && accumulatedScrollDy < 0) || (dy < 0 && accumulatedScrollDy > 0)) {
            accumulatedScrollDy = 0
        }
        // Accumulate every non-zero delta so slow 1-2px/frame drags on 90/120Hz displays still trigger smoothly.
        accumulatedScrollDy += dy

        return when {
            accumulatedScrollDy > hideThresholdPx &&
                scrollY > minScrollYToHidePx &&
                canScrollDown -> {
                accumulatedScrollDy = 0
                if (areBarsVisible) {
                    lastBarToggleTimeMs = nowMs
                    ScrollBarDecision.HIDE
                } else {
                    ScrollBarDecision.NO_CHANGE
                }
            }
            accumulatedScrollDy < -showThresholdPx -> {
                accumulatedScrollDy = 0
                if (!areBarsVisible) {
                    lastBarToggleTimeMs = nowMs
                    ScrollBarDecision.SHOW
                } else {
                    ScrollBarDecision.NO_CHANGE
                }
            }
            else -> ScrollBarDecision.NO_CHANGE
        }
    }

    internal fun currentAccumulatedDyForTest(): Int = accumulatedScrollDy
}

internal fun shouldEmitScrollOffset(previousPx: Float, nextPx: Float): Boolean {
    if (previousPx == nextPx) return false
    if (nextPx == 0f) return previousPx != 0f
    return abs(previousPx - nextPx) >= 0.5f
}

internal const val TOP_BAR_HIDE_SNAP_RATIO = 0.60f

internal fun shouldKeepTopBarVisibleOnRelease(
    scrollY: Int,
    topSnapThresholdPx: Int,
    visibleFraction: Float
): Boolean {
    if (scrollY <= topSnapThresholdPx) return true
    val hiddenFraction = 1f - visibleFraction.coerceIn(0f, 1f)
    return hiddenFraction < TOP_BAR_HIDE_SNAP_RATIO - 1e-4f
}
