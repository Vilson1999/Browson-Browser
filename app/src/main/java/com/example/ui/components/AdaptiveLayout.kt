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
