package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface

private const val MIN_ZOOM_PERCENT = 70
private const val MAX_ZOOM_PERCENT = 150
private const val ZOOM_STEP_PERCENT = 5

@Composable
fun FloatingZoomPill(
    visible: Boolean,
    zoomPercent: Int,
    onZoomChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val clampedZoom = zoomPercent.coerceIn(MIN_ZOOM_PERCENT, MAX_ZOOM_PERCENT)

    AnimatedVisibility(
        visible = visible,
        enter = appTheme.popupEnterTransition(160),
        exit = appTheme.popupExitTransition(120),
        modifier = modifier
    ) {
        val pillShape = RoundedCornerShape(999.dp)
        val pillBaseColor = appTheme.surfaceVariant.copy(alpha = 0.97f)
        val useCleanPill = appTheme.allowBlur || appTheme.hasExplicitUiGradient
        Surface(
            shape = pillShape,
            color = if (appTheme.allowBlur) Color.Transparent else pillBaseColor,
            border = if (useCleanPill) null else BorderStroke(1.dp, appTheme.cardBorder),
            tonalElevation = if (useCleanPill) 0.dp else 4.dp,
            shadowElevation = if (useCleanPill) 0.dp else 6.dp,
            modifier = Modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .testTag("floating_zoom_pill")
        ) {
            Box {
            if (appTheme.allowBlur) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(pillShape)
                        .browsonBackdropBlur(enabled = true, radius = 14.dp)
                        .background(pillBaseColor.frostedSurface(enabled = true, alphaFactor = 0.90f))
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .height(48.dp)
                    .padding(horizontal = 4.dp)
            ) {
                BouncyIconButton(
                    onClick = {
                        onZoomChange((clampedZoom - ZOOM_STEP_PERCENT).coerceAtLeast(MIN_ZOOM_PERCENT))
                    },
                    enabled = clampedZoom > MIN_ZOOM_PERCENT,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("floating_zoom_out_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "Decrease page zoom",
                        tint = if (clampedZoom > MIN_ZOOM_PERCENT) appTheme.onSurface else appTheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(48.dp)
                        .widthIn(min = 52.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .bouncyClickable(pressedScale = 0.88f) { onZoomChange(100) }
                        .padding(horizontal = 6.dp)
                        .testTag("floating_zoom_value")
                ) {
                    Text(
                        text = "$clampedZoom",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (clampedZoom != 100) appTheme.primary else appTheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }

                BouncyIconButton(
                    onClick = {
                        onZoomChange((clampedZoom + ZOOM_STEP_PERCENT).coerceAtMost(MAX_ZOOM_PERCENT))
                    },
                    enabled = clampedZoom < MAX_ZOOM_PERCENT,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("floating_zoom_in_btn")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Increase page zoom",
                        tint = if (clampedZoom < MAX_ZOOM_PERCENT) appTheme.onSurface else appTheme.onSurfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            }
        }
    }
}
