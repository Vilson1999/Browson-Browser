package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppTheme

@Composable
fun SettingsIconBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    cornerRadius: Dp = 12.dp,
    contentDescription: String? = null
) {
    val appTheme = LocalAppTheme.current
    val expressive = appTheme.usesExpressiveTiles
    val effectiveRadius = appTheme.iconContainerCornerRadius
    val bgAlpha = when (appTheme.uiDesignTier) {
        com.example.model.UiDesignTier.LITE -> if (appTheme.isDark) 0.15f else 0.09f
        com.example.model.UiDesignTier.LITE_BALANCE -> if (appTheme.isDark) 0.18f else 0.11f
        com.example.model.UiDesignTier.NORMAL -> if (appTheme.isDark) 0.20f else 0.12f
        com.example.model.UiDesignTier.HIGH_BALANCE -> if (appTheme.isDark) 0.24f else 0.14f
        com.example.model.UiDesignTier.HIGH -> if (appTheme.isDark) 0.28f else 0.17f
    }
    Box(
        modifier = modifier
            .size(if (expressive) size + 2.dp else size)
            .clip(RoundedCornerShape(effectiveRadius))
            .background(tint.copy(alpha = bgAlpha)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun SettingsMenuCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    onClick: () -> Unit,
    testTag: String,
    trailingValue: String? = null
) {
    val appTheme = LocalAppTheme.current
    val cardShape = RoundedCornerShape(appTheme.cardCornerRadius)
    val cardElevation = appTheme.cardElevationDp
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.96f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .bouncyScale(bounce)
            .clip(cardShape)
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                onClick = bounce.wrap(onClick)
            )
            .testTag(testTag),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        border = BorderStroke(appTheme.cardBorderWidthDp, appTheme.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsIconBadge(
                icon = icon,
                tint = iconTint,
                size = 40.dp,
                iconSize = 20.dp,
                cornerRadius = 12.dp
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!trailingValue.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = trailingValue,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = appTheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SettingsOptionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = LocalAppTheme.current.primary,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val cardShape = RoundedCornerShape(appTheme.cardCornerRadius)
    val cardElevation = appTheme.cardElevationDp
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        border = BorderStroke(appTheme.cardBorderWidthDp, appTheme.cardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = cardElevation)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            if (!title.isNullOrBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (icon != null) {
                        SettingsIconBadge(
                            icon = icon,
                            tint = iconTint,
                            size = 32.dp,
                            iconSize = 17.dp,
                            cornerRadius = 10.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                fontSize = 11.sp,
                                color = appTheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            content()
        }
    }
}

@Composable
fun SettingsIconToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    iconTint: Color = LocalAppTheme.current.primary,
    subtitle: String? = null
) {
    val appTheme = LocalAppTheme.current
    val rowRadius = appTheme.iconContainerCornerRadius
    val bounce = rememberBouncyClickAnimation(pressedScale = 0.97f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .bouncyScale(bounce)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(rowRadius))
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                onClick = bounce.wrap { onCheckedChange(!checked) }
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            SettingsIconBadge(
                icon = icon,
                tint = iconTint,
                size = 34.dp,
                iconSize = 18.dp,
                cornerRadius = 10.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (appTheme.usesExpressiveTiles) FontWeight.SemiBold else FontWeight.Medium,
                color = appTheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = appTheme.primary,
                uncheckedTrackColor = if (appTheme.usesExpressiveTiles) appTheme.surfaceVariant else Color.Unspecified
            )
        )
    }
}
