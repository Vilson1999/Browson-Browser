package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.ThemeMode
import com.example.ui.theme.EightyPercentWhite
import com.example.ui.theme.LocalAppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuBottomSheet(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAddSpeedDial: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onToolSelected: (String) -> Unit,
    activeToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    desktopMode: Boolean = false,
    isIncognito: Boolean = false,
    adBlockEnabled: Boolean = true,
    readerModeActive: Boolean = false,
    onOpenPrivacyDashboard: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appTheme = LocalAppTheme.current

    val containerColor = when {
        appTheme.isAmoled -> Color.Black
        appTheme.isDark -> Color(0xFF0F172A)
        else -> EightyPercentWhite
    }
    val toolPillBg = when {
        appTheme.isAmoled -> Color(0xFF121214)
        appTheme.isDark -> Color(0xFF1E293B)
        else -> Color(0xFFD6D9E0)
    }
    val toolPillBorder = when {
        appTheme.isAmoled -> Color(0xFF27272A)
        appTheme.isDark -> Color(0xFF334155)
        else -> Color(0xFFB8BCC6)
    }
    val bottomActionBg = when {
        appTheme.isAmoled -> Color(0xFF18181B)
        appTheme.isDark -> Color(0xFF243044)
        else -> Color(0xFFD0D4DB)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = containerColor,
        scrimColor = Color.Black.copy(alpha = 0.5f),
        dragHandle = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(if (appTheme.isDark) Color(0xFF475569) else Color(0xFFCBD5E1))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Browser Tools",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = appTheme.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = appTheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    onDismiss()
                                    onOpenPrivacyDashboard()
                                }
                                .testTag("menu_privacy_dashboard_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Filled.Security, contentDescription = "Privacy Dashboard", tint = appTheme.primary, modifier = Modifier.size(15.dp))
                                Text("Privacy", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = appTheme.primary)
                            }
                        }
                        Surface(shape = CircleShape, color = toolPillBg, modifier = Modifier.size(34.dp)) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(34.dp).testTag("tool_menu_close_button")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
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
                            ToolMenuPill(
                                icon = tool.icon,
                                label = tool.label,
                                testTag = "tool_${tool.id}",
                                backgroundColor = if (isActive) appTheme.primary.copy(alpha = 0.16f) else toolPillBg,
                                borderColor = if (isActive) appTheme.primary else toolPillBorder,
                                textColor = appTheme.onSurface,
                                iconTint = appTheme.primary,
                                modifier = Modifier.weight(1f),
                                onClick = { onToolSelected(id) }
                            )
                        }
                        repeat((3 - rowTools.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider(color = toolPillBorder)
            Spacer(modifier = Modifier.height(14.dp))

            val (themeIcon, themeTint) = when (themeMode) {
                ThemeMode.AMOLED -> Icons.Filled.Brightness4 to Color(0xFF67E8F9)
                ThemeMode.DARK -> Icons.Filled.DarkMode to Color(0xFF90CAF9)
                ThemeMode.LIGHT -> Icons.Filled.LightMode to Color(0xFFF59E0B)
                ThemeMode.SYSTEM -> if (appTheme.isDark) Icons.Filled.DarkMode to Color(0xFF90CAF9) else Icons.Filled.LightMode to Color(0xFFF59E0B)
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomActionPill(
                    icon = Icons.Filled.Bookmark,
                    contentDescription = stringResource(R.string.bookmark_menu_title),
                    backgroundColor = bottomActionBg,
                    iconTint = if (appTheme.isDark) Color(0xFF34D399) else Color(0xFF059669),
                    testTag = "tool_menu_bottom_bookmark",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenBookmarks()
                    }
                )
                BottomActionPill(
                    icon = Icons.Filled.AddCircleOutline,
                    contentDescription = stringResource(R.string.tool_add_speed_dial),
                    backgroundColor = bottomActionBg,
                    iconTint = if (appTheme.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                    testTag = "tool_menu_bottom_speed_dial",
                    modifier = Modifier.weight(1f),
                    onClick = onAddSpeedDial
                )
                BottomActionPill(
                    icon = themeIcon,
                    contentDescription = "Switch Theme (Light, Dark, AMOLED)",
                    backgroundColor = bottomActionBg,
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
                    backgroundColor = bottomActionBg,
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
private fun ToolMenuPill(
    icon: ImageVector,
    label: String,
    testTag: String,
    backgroundColor: Color,
    borderColor: Color,
    textColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val isMaterialUi = LocalAppTheme.current.isMaterialDesignUi
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(if (isMaterialUi) 16.dp else 10.dp))
            .then(if (isMaterialUi) Modifier.border(0.8.dp, borderColor, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (isMaterialUi) backgroundColor else Color.Transparent,
        tonalElevation = if (isMaterialUi) 2.dp else 0.dp,
        shape = RoundedCornerShape(if (isMaterialUi) 16.dp else 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isMaterialUi) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = iconTint.copy(alpha = 0.14f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                    }
                }
            } else {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
            }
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
}

@Composable
private fun BottomActionPill(
    icon: ImageVector,
    contentDescription: String,
    backgroundColor: Color,
    iconTint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = backgroundColor,
        shape = RoundedCornerShape(16.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = iconTint, modifier = Modifier.size(22.dp))
        }
    }
}
