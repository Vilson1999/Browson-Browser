package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.example.ui.theme.LocalAppTheme

enum class ExpressiveGroupPosition {
    SINGLE,
    TOP,
    MIDDLE,
    BOTTOM
}

fun expressiveGroupShape(
    position: ExpressiveGroupPosition,
    expressive: Boolean = true
): RoundedCornerShape {
    if (!expressive) return RoundedCornerShape(16.dp)
    return when (position) {
        ExpressiveGroupPosition.SINGLE -> RoundedCornerShape(24.dp)
        ExpressiveGroupPosition.TOP -> RoundedCornerShape(
            topStart = 24.dp,
            topEnd = 24.dp,
            bottomStart = 8.dp,
            bottomEnd = 8.dp
        )
        ExpressiveGroupPosition.MIDDLE -> RoundedCornerShape(8.dp)
        ExpressiveGroupPosition.BOTTOM -> RoundedCornerShape(
            topStart = 8.dp,
            topEnd = 8.dp,
            bottomStart = 24.dp,
            bottomEnd = 24.dp
        )
    }
}

fun expressiveIconContainerShape(expressive: Boolean = true): Shape {
    return if (expressive) {
        RoundedCornerShape(
            topStart = 16.dp,
            topEnd = 10.dp,
            bottomEnd = 16.dp,
            bottomStart = 10.dp
        )
    } else {
        RoundedCornerShape(12.dp)
    }
}

@Composable
fun ExpressiveIconBadge(
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
    contentDescription: String? = null,
    isActive: Boolean = false
) {
    val appTheme = LocalAppTheme.current
    val expressive = appTheme.materialExpressiveEnabled
    val shape = expressiveIconContainerShape(expressive)
    val startAlpha = if (isActive) 0.30f else if (appTheme.isDark) 0.24f else 0.18f
    val endAlpha = if (isActive) 0.14f else if (appTheme.isDark) 0.10f else 0.06f

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = startAlpha),
                        accentColor.copy(alpha = endAlpha)
                    )
                )
            )
            .border(
                width = if (isActive) 1.3.dp else 1.dp,
                color = accentColor.copy(alpha = if (isActive) 0.55f else 0.26f),
                shape = shape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = accentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun ExpressiveSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentTint: Color = LocalAppTheme.current.primary
) {
    val appTheme = LocalAppTheme.current
    val expressive = appTheme.materialExpressiveEnabled

    val checkedTrack by animateColorAsState(
        targetValue = accentTint,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressive_switch_checked_track"
    )
    val uncheckedTrack by animateColorAsState(
        targetValue = if (appTheme.isAmoled) {
            Color(0xFF18181B)
        } else if (appTheme.isDark) {
            Color(0xFF1E293B)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressive_switch_unchecked_track"
    )
    val uncheckedBorder by animateColorAsState(
        targetValue = if (appTheme.isDark) Color(0xFF64748B) else Color(0xFF94A3B8),
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "expressive_switch_unchecked_border"
    )
    val thumbIconSize by animateDpAsState(
        targetValue = if (checked) 16.dp else 12.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "expressive_switch_thumb_icon_size"
    )

    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = modifier.minimumInteractiveComponentSize(),
        thumbContent = if (expressive) {
            {
                Icon(
                    imageVector = if (checked) Icons.Rounded.Check else Icons.Rounded.Close,
                    contentDescription = null,
                    modifier = Modifier.size(thumbIconSize)
                )
            }
        } else {
            null
        },
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = checkedTrack,
            checkedBorderColor = checkedTrack,
            checkedIconColor = checkedTrack,
            uncheckedThumbColor = if (appTheme.isDark) Color(0xFFCBD5E1) else Color(0xFF475569),
            uncheckedTrackColor = uncheckedTrack,
            uncheckedBorderColor = uncheckedBorder,
            uncheckedIconColor = if (appTheme.isDark) Color(0xFF0F172A) else Color.White,
            disabledCheckedThumbColor = Color.White.copy(alpha = 0.7f),
            disabledCheckedTrackColor = checkedTrack.copy(alpha = 0.4f),
            disabledUncheckedThumbColor = appTheme.onSurfaceVariant.copy(alpha = 0.4f),
            disabledUncheckedTrackColor = uncheckedTrack.copy(alpha = 0.45f)
        )
    )
}

@Composable
fun ExpressiveDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    properties: PopupProperties = PopupProperties(focusable = true),
    content: @Composable ColumnScope.() -> Unit
) {
    val appTheme = LocalAppTheme.current
    val shape = if (appTheme.materialExpressiveEnabled) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(14.dp)
    }
    val containerColor = when {
        appTheme.isAmoled -> Color(0xFF0D0D10)
        appTheme.isDark -> Color(0xFF171E2E)
        else -> appTheme.surface
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.padding(horizontal = 4.dp),
        offset = offset,
        properties = properties,
        shape = shape,
        containerColor = containerColor,
        tonalElevation = if (appTheme.isAmoled) 0.dp else 6.dp,
        shadowElevation = 10.dp,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        content = content
    )
}

@Composable
fun ExpressiveDropdownMenuItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingIconTint: Color = LocalAppTheme.current.primary,
    trailingIcon: @Composable (() -> Unit)? = null,
    selected: Boolean = false,
    enabled: Boolean = true
) {
    val appTheme = LocalAppTheme.current
    val expressive = appTheme.materialExpressiveEnabled
    val itemBgColor = if (selected) {
        leadingIconTint.copy(alpha = 0.14f)
    } else {
        Color.Transparent
    }
    val itemShape = if (expressive) RoundedCornerShape(14.dp) else RoundedCornerShape(8.dp)

    Surface(
        color = itemBgColor,
        shape = itemShape,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        DropdownMenuItem(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            leadingIcon = if (leadingIcon != null) {
                {
                    if (expressive) {
                        ExpressiveIconBadge(
                            icon = leadingIcon,
                            accentColor = if (enabled) leadingIconTint else appTheme.onSurfaceVariant.copy(alpha = 0.5f),
                            size = 30.dp,
                            iconSize = 16.dp,
                            isActive = selected
                        )
                    } else {
                        Icon(
                            imageVector = leadingIcon,
                            contentDescription = null,
                            tint = if (enabled) leadingIconTint else appTheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                null
            },
            trailingIcon = if (trailingIcon != null) {
                trailingIcon
            } else if (selected) {
                {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = leadingIconTint.copy(alpha = 0.16f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = leadingIconTint,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            } else {
                null
            },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            colors = MenuDefaults.itemColors(
                textColor = appTheme.onSurface,
                disabledTextColor = appTheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        )
    }
}
