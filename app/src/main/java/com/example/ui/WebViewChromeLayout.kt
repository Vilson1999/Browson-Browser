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

/**
 * Computes the WebView container's bottom padding without double-counting any bottom inset
 * already applied by an ancestor (such as Scaffold's bottomBar innerPadding).
 */
internal fun computeWebViewBottomPaddingDp(
    isVideoFullscreenActive: Boolean,
    isEditingUrl: Boolean,
    bottomOverlayDp: androidx.compose.ui.unit.Dp,
    imeBottomInsetDp: androidx.compose.ui.unit.Dp,
    parentBottomInsetDp: androidx.compose.ui.unit.Dp
): androidx.compose.ui.unit.Dp {
    if (isVideoFullscreenActive) return androidx.compose.ui.unit.Dp(0f)
    val safeOverlayDp = if (bottomOverlayDp.value > 0f) bottomOverlayDp else androidx.compose.ui.unit.Dp(0f)
    if (isEditingUrl || imeBottomInsetDp.value <= 0f) return safeOverlayDp
    val safeParentDp = if (parentBottomInsetDp.value > 0f) parentBottomInsetDp else androidx.compose.ui.unit.Dp(0f)
    val imeAboveParentDp = androidx.compose.ui.unit.Dp(
        (imeBottomInsetDp.value - safeParentDp.value).coerceAtLeast(0f)
    )
    return if (imeAboveParentDp.value > safeOverlayDp.value) imeAboveParentDp else safeOverlayDp
}

internal const val SCROLL_BAR_SHOW_ANIMATION_MS = 280
internal const val SCROLL_BAR_HIDE_ANIMATION_MS = 260
internal const val SCROLL_BAR_MIN_ANIMATION_MS = 180

internal val ScrollBarVisibilityEasing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.2f, 1f)

/**
 * Ensures scroll-driven address bar / toolbar hide-show animations stay silky smooth even on
 * lower RAM presets (where global animationScale may be 0.25x), while still honoring an explicit
 * animations-off setting (isAnimationEnabled == false).
 */
internal fun resolveScrollBarAnimationDurationMs(
    isShowing: Boolean,
    isAnimationEnabled: Boolean,
    scaledDurationMs: Int
): Int {
    if (!isAnimationEnabled) return 0
    val baseMs = if (isShowing) SCROLL_BAR_SHOW_ANIMATION_MS else SCROLL_BAR_HIDE_ANIMATION_MS
    return scaledDurationMs.coerceIn(SCROLL_BAR_MIN_ANIMATION_MS, baseMs)
}

/**
 * Maps bar visibility (0f..1f) to a smooth fade curve that stays crisp near fully visible and
 * dissolves softly as the bar glides off screen.
 */
internal fun computeScrollBarAlpha(visibility: Float): Float {
    val clamped = visibility.coerceIn(0f, 1f)
    if (clamped <= 0.01f) return 0f
    return ((clamped - 0.01f) / 0.89f).coerceIn(0f, 1f)
}


internal const val SCROLL_BAR_SHOW_ANIMATION_MS = 280
internal const val SCROLL_BAR_HIDE_ANIMATION_MS = 260
internal const val SCROLL_BAR_MIN_ANIMATION_MS = 180

internal val ScrollBarVisibilityEasing = androidx.compose.animation.core.CubicBezierEasing(0.3f, 0f, 0.2f, 1f)

/**
 * Ensures scroll-driven address bar / toolbar hide-show animations stay silky smooth even on
 * lower RAM presets (where global animationScale may be 0.25x), while still honoring an explicit
 * animations-off setting (isAnimationEnabled == false).
 */
internal fun resolveScrollBarAnimationDurationMs(
    isShowing: Boolean,
    isAnimationEnabled: Boolean,
    scaledDurationMs: Int
): Int {
    if (!isAnimationEnabled) return 0
    val baseMs = if (isShowing) SCROLL_BAR_SHOW_ANIMATION_MS else SCROLL_BAR_HIDE_ANIMATION_MS
    return scaledDurationMs.coerceIn(SCROLL_BAR_MIN_ANIMATION_MS, baseMs)
}

/**
 * Maps bar visibility (0f..1f) to a smooth fade curve that stays crisp near fully visible and
 * dissolves softly as the bar glides off screen.
 */
internal fun computeScrollBarAlpha(visibility: Float): Float {
    val clamped = visibility.coerceIn(0f, 1f)
    if (clamped <= 0.01f) return 0f
    return ((clamped - 0.01f) / 0.89f).coerceIn(0f, 1f)
}

