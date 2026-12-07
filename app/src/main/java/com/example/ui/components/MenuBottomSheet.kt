package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.ThemeMode
import com.example.ui.theme.LocalAppTheme
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MenuBottomSheet(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAddSpeedDial: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBookmarks: () -> Unit = {},
    onAddBookmark: () -> Unit = {},
    onToolSelected: (String) -> Unit,
    onToolLongPress: (String) -> Unit = {},
    activeToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    desktopMode: Boolean = false,
    isIncognito: Boolean = false,
    adBlockEnabled: Boolean = true,
    readerModeActive: Boolean = false,
    blockedAdsCount: Int = 0,
    blockedTrackersCount: Int = 0,
    blockedPrivacyCount: Int = 0,
    onOpenPrivacyDashboard: () -> Unit = {},
    onCloseApp: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appTheme = LocalAppTheme.current
    val haptic = LocalHapticFeedback.current

    val containerColor = appTheme.surface
    val tileBg = appTheme.surfaceVariant
    val tileBorder = appTheme.cardBorder
    val adsColor = if (appTheme.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val trackerColor = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val privacyColor = if (appTheme.isDark) Color(0xFF34D399) else Color(0xFF059669)
    val closeAppColor = if (appTheme.isDark) Color(0xFFF87171) else Color(0xFFDC2626)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = containerColor,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.45f),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(appTheme.onSurfaceVariant.copy(alpha = 0.3f))
            )
        },
        modifier = Modifier.testTag("tool_menu_bottom_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("menu_blocker_stats_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.Block,
                        label = "Ads",
                        count = blockedAdsCount,
                        accentColor = adsColor,
                        backgroundColor = tileBg,
                        borderColor = tileBorder,
                        textColor = appTheme.onSurface,
                        subTextColor = appTheme.onSurfaceVariant,
                        testTag = "menu_stat_ad_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.VisibilityOff,
                        label = "Tracker",
                        count = blockedTrackersCount,
                        accentColor = trackerColor,
                        backgroundColor = tileBg,
                        borderColor = tileBorder,
                        textColor = appTheme.onSurface,
                        subTextColor = appTheme.onSurfaceVariant,
                        testTag = "menu_stat_tracker_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                    HeaderBlockerStatChip(
                        icon = Icons.Filled.Security,
                        label = "Privacy",
                        count = blockedPrivacyCount,
                        accentColor = privacyColor,
                        backgroundColor = tileBg,
                        borderColor = tileBorder,
                        textColor = appTheme.onSurface,
                        subTextColor = appTheme.onSurfaceVariant,
                        testTag = "menu_stat_privacy_blocker",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenPrivacyDashboard()
                        }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(appTheme.primary.copy(alpha = 0.12f))
                            .border(1.dp, appTheme.primary.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                            .clickable {
                                onDismiss()
                                onOpenPrivacyDashboard()
                            }
                            .padding(horizontal = 9.dp)
                            .testTag("menu_privacy_dashboard_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Filled.Security, contentDescription = "Privacy Dashboard", tint = appTheme.primary, modifier = Modifier.size(15.dp))
                        Text("Privacy", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary, maxLines = 1)
                    }
                    IconButton(
                        onClick = onCloseApp,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(closeAppColor.copy(alpha = 0.12f))
                            .border(1.dp, closeAppColor.copy(alpha = 0.28f), CircleShape)
                            .testTag("tool_menu_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = stringResource(R.string.tool_close_app),
                            tint = closeAppColor,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                activeToolIds.chunked(3).forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowTools.forEach { id ->
                            val tool = BrowserToolCatalog.getTool(id)
                            val isActive = when (id) {
                                "desktop" -> desktopMode
                                "incognito" -> isIncognito
                                "ad_block" -> adBlockEnabled
                                "reader" -> readerModeActive
                                else -> false
                            }
                            val hasRelatedSettings = BrowserToolCatalog.settingsPageForTool(id) != null
                            ToolMenuPill(
                                icon = tool.icon,
                                label = tool.label,
                                testTag = "tool_${tool.id}",
                                backgroundColor = if (isActive) appTheme.primary.copy(alpha = 0.12f) else tileBg,
                                borderColor = if (isActive) appTheme.primary else tileBorder,
                                textColor = appTheme.onSurface,
                                iconTint = if (isActive) appTheme.primary else appTheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                onClick = { onToolSelected(id) },
                                onLongClick = if (hasRelatedSettings) {
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToolLongPress(id)
                                    }
                                } else null
                            )
                        }
                        repeat((3 - rowTools.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = tileBorder)
            Spacer(modifier = Modifier.height(12.dp))

            val (themeIcon, themeTint) = when (themeMode) {
                ThemeMode.AMOLED -> Icons.Filled.Brightness4 to Color(0xFF67E8F9)
                ThemeMode.DARK -> Icons.Filled.DarkMode to Color(0xFF90CAF9)
                ThemeMode.LIGHT -> Icons.Filled.LightMode to Color(0xFFF59E0B)
                ThemeMode.SYSTEM -> if (appTheme.isDark) Icons.Filled.DarkMode to Color(0xFF90CAF9) else Icons.Filled.LightMode to Color(0xFFF59E0B)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomActionPill(
                    icon = Icons.Filled.BookmarkAdd,
                    contentDescription = stringResource(R.string.add_bookmark),
                    backgroundColor = tileBg,
                    borderColor = tileBorder,
                    iconTint = if (appTheme.isDark) Color(0xFF34D399) else Color(0xFF059669),
                    testTag = "tool_menu_bottom_bookmark",
                    modifier = Modifier.weight(1f),
                    onClick = onAddBookmark
                )
                BottomActionPill(
                    icon = Icons.Filled.AddCircleOutline,
                    contentDescription = stringResource(R.string.tool_add_speed_dial),
                    backgroundColor = tileBg,
                    borderColor = tileBorder,
                    iconTint = if (appTheme.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                    testTag = "tool_menu_bottom_speed_dial",
                    modifier = Modifier.weight(1f),
                    onClick = onAddSpeedDial
                )
                BottomActionPill(
                    icon = themeIcon,
                    contentDescription = "Switch Theme (Light, Dark, AMOLED)",
                    backgroundColor = tileBg,
                    borderColor = tileBorder,
                    iconTint = themeTint,
                    testTag = "tool_menu_bottom_theme_icon",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onThemeModeChange(
                            when (themeMode) {
                                ThemeMode.LIGHT -> ThemeMode.DARK
                                ThemeMode.DARK -> ThemeMode.AMOLED
                                ThemeMode.AMOLED -> ThemeMode.LIGHT
                                ThemeMode.SYSTEM -> if (appTheme.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                            }
                        )
                    }
                )
                BottomActionPill(
                    icon = Icons.Filled.Settings,
                    contentDescription = stringResource(R.string.tool_settings),
                    backgroundColor = tileBg,
                    borderColor = tileBorder,
                    iconTint = if (appTheme.isDark) Color(0xFFFBBF24) else Color(0xFFD97706),
                    testTag = "tool_menu_bottom_settings",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSettings
                )
            }
        }
    }
}

@Composable
private fun HeaderBlockerStatChip(
    icon: ImageVector,
    label: String,
    count: Int,
    accentColor: Color,
    backgroundColor: Color,
    borderColor: Color,
    textColor: Color,
    subTextColor: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .height(40.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = formatCompactStat(count),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                softWrap = false
            )
        }
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
            color = subTextColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatCompactStat(count: Int): String {
    return when {
        count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000f).removeSuffix(".0")
        count >= 10_000 -> "${count / 1_000}K"
        count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000f).removeSuffix(".0")
        else -> count.toString()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolMenuPill(
    icon: ImageVector,
    label: String,
    testTag: String,
    backgroundColor: Color,
    borderColor: Color,
    textColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = if (onLongClick != null) "Open related settings" else null
            )
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomActionPill(
    icon: ImageVector,
    contentDescription: String,
    backgroundColor: Color,
    borderColor: Color,
    iconTint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(backgroundColor)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(21.dp))
    }
}
