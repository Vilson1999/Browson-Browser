package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAppTheme
import kotlin.math.hypot
import kotlin.math.roundToInt

data class BlockedPopupNotice(
    val id: Long,
    val domain: String,
    val targetUrl: String? = null,
    val openInNewTab: Boolean = true
)

internal fun formatBlockedPopupDisplayUrl(notice: BlockedPopupNotice): String {
    val raw = notice.targetUrl?.trim().orEmpty().ifBlank { notice.domain.trim() }
    val withoutScheme = when {
        raw.startsWith("https://", ignoreCase = true) -> raw.substring(8)
        raw.startsWith("http://", ignoreCase = true) -> raw.substring(7)
        else -> raw
    }
    return withoutScheme.ifBlank { notice.domain.ifBlank { "popup" } }
}

@Composable
fun BlockedPopupPill(
    notice: BlockedPopupNotice?,
    onOpen: (BlockedPopupNotice) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val fadeMs = appTheme.scaledDuration(200)
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 64.dp.toPx() }
    val closeBgColor = if (appTheme.isDark) {
        Color(0xFFEF4444).copy(alpha = 0.22f)
    } else {
        Color(0xFFFEE2E2)
    }
    val closeTintColor = if (appTheme.isDark) {
        Color(0xFFFCA5A5)
    } else {
        Color(0xFFDC2626)
    }

    val isLiteAnim = appTheme.animationType == com.example.model.AnimationType.LITE
    AnimatedVisibility(
        visible = notice != null,
        enter = when {
            !appTheme.isAnimationEnabled -> androidx.compose.animation.EnterTransition.None
            isLiteAnim -> fadeIn(animationSpec = tween(appTheme.scaledDuration(140)))
            else -> slideInVertically(
                initialOffsetY = { it / 3 },
                animationSpec = appTheme.motionSpec(
                    baseMs = 200,
                    dampingRatio = 0.78f,
                    baseStiffness = 500f
                )
            ) + fadeIn(animationSpec = tween(fadeMs))
        },
        exit = when {
            !appTheme.isAnimationEnabled -> androidx.compose.animation.ExitTransition.None
            isLiteAnim -> fadeOut(animationSpec = tween(appTheme.scaledDuration(110)))
            else -> slideOutVertically(
                targetOffsetY = { it / 3 },
                animationSpec = tween(appTheme.scaledDuration(150))
            ) + fadeOut(animationSpec = tween(appTheme.scaledDuration(130)))
        },
        modifier = modifier
    ) {
        if (notice != null) {
            var dragOffset by remember(notice.id) { mutableStateOf(Offset.Zero) }
            var isDragging by remember(notice.id) { mutableStateOf(false) }
            val animatedOffset by animateOffsetAsState(
                targetValue = dragOffset,
                animationSpec = appTheme.motionSpec(
                    baseMs = 160,
                    dampingRatio = 0.80f,
                    baseStiffness = Spring.StiffnessMedium
                ),
                label = "blocked_popup_pill_drag"
            )
            val activeOffset = if (isDragging) dragOffset else animatedOffset
            val dragDistance = hypot(activeOffset.x, activeOffset.y)
            val dragAlpha = (1f - (dragDistance / (dismissThresholdPx * 2f))).coerceIn(0.25f, 1f)
            val displayUrl = remember(notice.targetUrl, notice.domain) {
                formatBlockedPopupDisplayUrl(notice)
            }

            Surface(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .offset {
                        IntOffset(
                            activeOffset.x.roundToInt(),
                            activeOffset.y.roundToInt()
                        )
                    }
                    .graphicsLayer { alpha = dragAlpha }
                    .pointerInput(notice.id, dismissThresholdPx) {
                        detectDragGestures(
                            onDragStart = {
                                isDragging = true
                            },
                            onDragCancel = {
                                isDragging = false
                                dragOffset = Offset.Zero
                            },
                            onDragEnd = {
                                isDragging = false
                                val dist = hypot(dragOffset.x, dragOffset.y)
                                if (dist >= dismissThresholdPx) {
                                    onDismiss()
                                } else {
                                    dragOffset = Offset.Zero
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                dragOffset += dragAmount
                            }
                        )
                    }
                    .testTag("blocked_popup_pill"),
                shape = RoundedCornerShape(24.dp),
                color = if (appTheme.allowBlur) Color.Transparent else appTheme.cardBg,
                tonalElevation = if (appTheme.allowBlur || appTheme.hasExplicitUiGradient) 0.dp else 6.dp,
                shadowElevation = if (appTheme.allowBlur || appTheme.hasExplicitUiGradient) 0.dp else 10.dp,
                border = if (appTheme.allowBlur || appTheme.hasExplicitUiGradient) null else BorderStroke(1.dp, appTheme.cardBorder)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                if (appTheme.allowBlur) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(24.dp))
                            .browsonBackdropBlur(enabled = true, radius = 14.dp)
                            .background(appTheme.cardBg.frostedSurface(enabled = true, alphaFactor = 0.90f))
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = stringResource(R.string.popup_blocked_label),
                        tint = appTheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = displayUrl,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("blocked_popup_pill_domain")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    BouncyButton(
                        onClick = { onOpen(notice) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appTheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 56.dp, minHeight = 32.dp)
                            .testTag("blocked_popup_pill_open_button")
                    ) {
                        Text(
                            text = stringResource(R.string.popup_blocked_open),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                    BouncyIconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("blocked_popup_pill_dismiss")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(closeBgColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.popup_blocked_dismiss),
                                tint = closeTintColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
                }
            }
        }
    }
}
