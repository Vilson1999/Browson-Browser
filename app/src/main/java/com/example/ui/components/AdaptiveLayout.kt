package com.example.ui.components

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.CancellationException

enum class BrowserWindowWidthClass {
    COMPACT,
    MEDIUM,
    EXPANDED
}

fun computeWindowWidthClass(maxWidth: Dp): BrowserWindowWidthClass = when {
    maxWidth >= 840.dp -> BrowserWindowWidthClass.EXPANDED
    maxWidth >= 600.dp -> BrowserWindowWidthClass.MEDIUM
    else -> BrowserWindowWidthClass.COMPACT
}

fun shouldShowTabletTabStrip(
    widthClass: BrowserWindowWidthClass,
    viewMode: com.example.model.BrowserViewMode
): Boolean = widthClass == BrowserWindowWidthClass.EXPANDED ||
    viewMode == com.example.model.BrowserViewMode.TABLET ||
    viewMode == com.example.model.BrowserViewMode.DESKTOP

fun adaptiveHomeGridColumns(widthClass: BrowserWindowWidthClass): Int = when (widthClass) {
    BrowserWindowWidthClass.COMPACT -> 5
    BrowserWindowWidthClass.MEDIUM -> 7
    BrowserWindowWidthClass.EXPANDED -> 8
}

fun adaptiveMaxContentWidth(
    widthClass: BrowserWindowWidthClass,
    compactFallback: Dp = Dp.Unspecified
): Dp = when (widthClass) {
    BrowserWindowWidthClass.COMPACT -> compactFallback
    BrowserWindowWidthClass.MEDIUM -> 680.dp
    BrowserWindowWidthClass.EXPANDED -> 860.dp
}

const val HOME_GRID_VISIBLE_ROWS = 8

data class HomeGridRowMetrics(
    val tileSize: Dp = 44.dp,
    val iconSize: Dp = 34.dp,
    val rowSpacing: Dp = 6.dp,
    val labelGap: Dp = 2.dp,
    val labelHeight: Dp = 15.dp,
    val cornerRadius: Dp = 12.dp
)

fun computeHomeGridRowMetrics(
    viewportHeight: Dp,
    topPadding: Dp,
    columns: Int,
    containerWidth: Dp,
    fontScale: Float = 1f,
    visibleRows: Int = HOME_GRID_VISIBLE_ROWS
): HomeGridRowMetrics {
    val safeRows = visibleRows.coerceAtLeast(1)
    val safeFontScale = fontScale.coerceAtLeast(0.85f)
    val labelHeight = (15f * safeFontScale).dp
    val labelGap = 3.dp

    val usableHeight = (viewportHeight - topPadding).coerceAtLeast(0.dp)
    if (usableHeight <= 0.dp || viewportHeight < 420.dp) {
        return HomeGridRowMetrics(
            tileSize = 44.dp,
            iconSize = 34.dp,
            rowSpacing = 6.dp,
            labelGap = 2.dp,
            labelHeight = labelHeight,
            cornerRadius = 12.dp
        )
    }

    val targetRowPitch = usableHeight / safeRows.toFloat()
    val desiredSpacing = (targetRowPitch * 0.14f).coerceIn(6.dp, 20.dp)
    val safeColumns = columns.coerceAtLeast(1)
    val maxTileByWidth = if (containerWidth > 0.dp) {
        ((containerWidth / safeColumns.toFloat()) - 10.dp).coerceIn(44.dp, 58.dp)
    } else {
        56.dp
    }
    val rawTileSize = targetRowPitch - desiredSpacing - labelGap - labelHeight
    val tileSize = rawTileSize.coerceIn(44.dp, maxTileByWidth)
    val actualRowSpacing = (targetRowPitch - tileSize - labelGap - labelHeight).coerceAtLeast(6.dp)
    val iconSize = (tileSize * 0.76f).coerceIn(32.dp, 44.dp)
    val cornerRadius = (tileSize * 0.27f).coerceIn(12.dp, 16.dp)

    return HomeGridRowMetrics(
        tileSize = tileSize,
        iconSize = iconSize,
        rowSpacing = actualRowSpacing,
        labelGap = labelGap,
        labelHeight = labelHeight,
        cornerRadius = cornerRadius
    )
}

@Composable
fun PredictiveBackSurface(
    enabled: Boolean = true,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val density = LocalDensity.current
    var backProgress by remember { mutableFloatStateOf(0f) }
    var swipeEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_LEFT) }

    PredictiveBackHandler(enabled = enabled) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                backProgress = backEvent.progress.coerceIn(0f, 1f)
                swipeEdge = backEvent.swipeEdge
            }
            backProgress = 0f
            onBack()
        } catch (e: CancellationException) {
            backProgress = 0f
            throw e
        } finally {
            backProgress = 0f
        }
    }

    val animateGesture = appTheme.isAnimationEnabled && backProgress > 0f
    Box(
        modifier = modifier.graphicsLayer {
            if (animateGesture) {
                val scale = 1f - (0.06f * backProgress)
                val direction = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                scaleX = scale
                scaleY = scale
                translationX = direction * backProgress * 28f * density.density
                shape = RoundedCornerShape((24f * backProgress).dp)
                clip = true
            }
        }
    ) {
        content()
    }
}
