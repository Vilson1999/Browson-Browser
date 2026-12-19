package com.example.ui

import kotlin.math.roundToInt

/**
 * Computed layout metrics coordinating the WebView viewport with the overlay bottom browser toolbar.
 *
 * Guarantees:
 * - During scroll-up slide-in, the WebView layout height stays steady (avoiding per-frame Chromium
 *   resize lag or blank strips), while [bottomToolbarSlidePx] shifts the WebView upward in exact
 *   1:1 lockstep with the rising toolbar so fixed website bottom navbars (YouTube, Flipkart,
 *   Pinterest, etc.) are never hidden underneath the browser toolbar.
 * - Once settled visible, [bottomOverlayHeightPx] reserves the exact toolbar height atomically
 *   with [bottomToolbarSlidePx] resetting to 0.
 * - During scroll-down hide, the WebView expands once immediately behind the retracting toolbar so
 *   Chromium rasterizes the newly revealed bottom area before the toolbar clears it (no blank bar).
 */
internal data class WebViewBottomChromeLayout(
    val bottomOverlayHeightPx: Int,
    val bottomToolbarSlidePx: Int,
    val overlayToolbarVisiblePx: Int,
    val toolbarTranslationYPx: Float,
    val settledVisible: Boolean
)

internal fun computeWebViewBottomChromeLayout(
    hasScaffoldBottomBar: Boolean,
    useOverlayBottomToolbar: Boolean,
    showBottomToolbar: Boolean,
    pinToolbarImmediately: Boolean,
    effectiveVisibility: Float,
    navBarBottomPx: Int,
    toolbarContentHeightPx: Int,
    expressiveTopMarginPx: Int
): WebViewBottomChromeLayout {
    val safeNavBottomPx = navBarBottomPx.coerceAtLeast(0)
    val safeContentHeightPx = toolbarContentHeightPx.coerceAtLeast(0)
    val safeTopMarginPx = expressiveTopMarginPx.coerceIn(0, safeContentHeightPx)
    val clampedVisibility = effectiveVisibility.coerceIn(0f, 1f)
    val reservedPx = (safeContentHeightPx - safeTopMarginPx).coerceAtLeast(0)

    val settledVisible = showBottomToolbar && (pinToolbarImmediately || clampedVisibility >= 0.99f)

    val overlayToolbarVisiblePx = when {
        !useOverlayBottomToolbar -> 0
        settledVisible -> safeContentHeightPx
        showBottomToolbar || clampedVisibility > 0.01f ->
            (safeContentHeightPx * clampedVisibility).roundToInt().coerceIn(0, safeContentHeightPx)
        else -> 0
    }

    val bottomOverlayHeightPx = when {
        hasScaffoldBottomBar -> 0
        useOverlayBottomToolbar && settledVisible -> safeNavBottomPx + reservedPx
        else -> safeNavBottomPx
    }

    val bottomToolbarSlidePx = when {
        !useOverlayBottomToolbar -> 0
        settledVisible -> 0
        showBottomToolbar -> (overlayToolbarVisiblePx - safeTopMarginPx).coerceIn(0, reservedPx)
        else -> 0
    }

    val toolbarTranslationYPx = (safeContentHeightPx - overlayToolbarVisiblePx).toFloat()

    return WebViewBottomChromeLayout(
        bottomOverlayHeightPx = bottomOverlayHeightPx,
        bottomToolbarSlidePx = bottomToolbarSlidePx,
        overlayToolbarVisiblePx = overlayToolbarVisiblePx,
        toolbarTranslationYPx = toolbarTranslationYPx,
        settledVisible = settledVisible
    )
}
