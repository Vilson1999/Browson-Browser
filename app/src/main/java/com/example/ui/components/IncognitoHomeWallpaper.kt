package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

fun incognitoHomeDominantColorArgb(isDark: Boolean): Int =
    if (isDark) 0xFF3B0764.toInt() else 0xFFDDD6FE.toInt()

fun incognitoSheetWatermarkColor(isDark: Boolean): Color =
    if (isDark) Color(0xFFC084FC).copy(alpha = 0.14f) else Color(0xFF7C3AED).copy(alpha = 0.12f)

@Composable
fun IncognitoLogoWatermark(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val side = size.minDimension
        if (side <= 0f) return@Canvas
        val offsetX = (size.width - side) * 0.5f
        val offsetY = (size.height - side) * 0.5f
        translate(left = offsetX, top = offsetY) {
            val w = side
            val h = side
            val cx = w * 0.5f

            // Fedora hat crown
            val hatCrown = Path().apply {
                moveTo(cx - w * 0.26f, h * 0.43f)
                lineTo(cx - w * 0.19f, h * 0.18f)
                quadraticTo(cx - w * 0.16f, h * 0.12f, cx - w * 0.09f, h * 0.15f)
                quadraticTo(cx, h * 0.19f, cx + w * 0.09f, h * 0.15f)
                quadraticTo(cx + w * 0.16f, h * 0.12f, cx + w * 0.19f, h * 0.18f)
                lineTo(cx + w * 0.26f, h * 0.43f)
                close()
            }
            drawPath(path = hatCrown, color = color)

            // Wide curved hat brim
            val brimWidth = w * 0.86f
            val brimHeight = h * 0.085f
            drawRoundRect(
                color = color,
                topLeft = Offset(cx - brimWidth * 0.5f, h * 0.455f),
                size = Size(brimWidth, brimHeight),
                cornerRadius = CornerRadius(brimHeight * 0.5f, brimHeight * 0.5f)
            )

            // Subtle hatband line accent carved via open arc below crown
            val strokeWidth = w * 0.055f
            val lensRadius = w * 0.135f
            val lensY = h * 0.72f
            val leftLensX = cx - w * 0.20f
            val rightLensX = cx + w * 0.20f

            // Left & right glasses rims
            drawCircle(
                color = color,
                radius = lensRadius,
                center = Offset(leftLensX, lensY),
                style = Stroke(width = strokeWidth)
            )
            drawCircle(
                color = color,
                radius = lensRadius,
                center = Offset(rightLensX, lensY),
                style = Stroke(width = strokeWidth)
            )

            // Nose bridge connecting glasses
            val bridgePath = Path().apply {
                moveTo(leftLensX + lensRadius * 0.88f, lensY - lensRadius * 0.16f)
                quadraticTo(cx, lensY - lensRadius * 0.52f, rightLensX - lensRadius * 0.88f, lensY - lensRadius * 0.16f)
            }
            drawPath(
                path = bridgePath,
                color = color,
                style = Stroke(width = strokeWidth * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

@Composable
fun IncognitoHomeWallpaper(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val gradientColors = if (isDark) {
        listOf(
            Color(0xFF1E103B),
            Color(0xFF3B0764),
            Color(0xFF581C87),
            Color(0xFF1E1B4B)
        )
    } else {
        listOf(
            Color(0xFFEDE9FE),
            Color(0xFFDDD6FE),
            Color(0xFFC4B5FD),
            Color(0xFFDDD6FE)
        )
    }
    val glowColor = if (isDark) {
        Color(0xFFA855F7).copy(alpha = 0.22f)
    } else {
        Color(0xFF7C3AED).copy(alpha = 0.14f)
    }
    val watermarkColor = if (isDark) {
        Color(0xFFE9D5FF).copy(alpha = 0.16f)
    } else {
        Color(0xFF5B21B6).copy(alpha = 0.15f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors))
            .testTag("incognito_home_wallpaper"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor, Color.Transparent),
                    center = center,
                    radius = size.minDimension * 0.62f
                ),
                radius = size.minDimension * 0.62f,
                center = center
            )
        }

        IncognitoLogoWatermark(
            color = watermarkColor,
            modifier = Modifier
                .size(220.dp)
                .testTag("incognito_home_watermark")
        )
    }
}
