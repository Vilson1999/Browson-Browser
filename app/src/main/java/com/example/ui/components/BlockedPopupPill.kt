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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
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
                shape = RoundedCornerShape(26.dp),
                color = appTheme.cardBg,
                tonalElevation = 6.dp,
                shadowElevation = 10.dp,
                border = BorderStroke(1.dp, appTheme.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Row 1: Blocked popup domain name
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = appTheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = notice.domain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("blocked_popup_pill_domain")
                        )
                        BouncyIconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("blocked_popup_pill_dismiss")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.popup_blocked_dismiss),
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    // Row 2: "Popup blocked" label on left, "Open" button on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.popup_blocked_label),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("blocked_popup_pill_status")
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        BouncyButton(
                            onClick = { onOpen(notice) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = appTheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 72.dp, minHeight = 36.dp)
                                .testTag("blocked_popup_pill_open_button")
                        ) {
                            Text(
                                text = stringResource(R.string.popup_blocked_open),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
