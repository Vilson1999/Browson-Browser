package com.example.ui.components

import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.ThemeMode
import com.example.ui.theme.LocalAppTheme

data class ToolMenuItem(
    val id: String,
    val icon: ImageVector,
    val label: String,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuBottomSheet(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onAddBookmark: () -> Unit,
    onAddSpeedDial: () -> Unit,
    onCloseApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenAdBlockerSettings: () -> Unit = {},
    onClearBrowsingData: () -> Unit = {},
    onExecuteTool: (String) -> Unit = {},
    isDesktopSite: Boolean = false,
    isIncognitoMode: Boolean = false,
    isFullScreenMode: Boolean = false,
    isBlueLightFilterEnabled: Boolean = false,
    isReaderModeActive: Boolean = false,
    webTextZoomPercent: Int = 100,
    adBlockerEnabled: Boolean = true,
    activeToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    currentUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val appTheme = LocalAppTheme.current

    // Colors matching active theme (80% of white for light mode, never pure white)
    val containerColor = when {
        appTheme.isAmoled -> Color(0xFF000000)
        appTheme.isDark -> Color(0xFF0F172A)
        else -> com.example.ui.theme.EightyPercentWhite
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

    // Map activeToolIds to ToolMenuItems, chunked in 3 columns
    val activeToolItems = activeToolIds.map { id ->
        val tool = com.example.model.BrowserToolCatalog.getTool(id)
        ToolMenuItem(tool.id, tool.icon, tool.label, "tool_${tool.id}")
    }
    val chunkedToolRows = activeToolItems.chunked(3)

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
                // Drag Handle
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Browser Tools",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = appTheme.onSurface
                        )
                        if (isIncognitoMode) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF7C3AED).copy(alpha = 0.2f),
                                modifier = Modifier.testTag("tool_menu_incognito_badge")
                            ) {
                                Text(
                                    text = "Incognito",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA78BFA),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (isDesktopSite) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = appTheme.primary.copy(alpha = 0.2f),
                                modifier = Modifier.testTag("tool_menu_desktop_badge")
                            ) {
                                Text(
                                    text = "Desktop",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = toolPillBg,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = { onExecuteTool("share") },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tool_menu_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.tool_share),
                                    tint = if (currentUrl.isNotBlank()) appTheme.primary else appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = toolPillBg,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("tool_menu_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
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
            // 3 Columns Grid of Active Tools

            // 3 Columns Grid of Active Tools
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chunkedToolRows.forEach { rowTools ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        rowTools.forEach { item ->
                            val isToolActive = when (item.id) {
                                "desktop" -> isDesktopSite
                                "incognito" -> isIncognitoMode
                                "full_screen" -> isFullScreenMode
                                "night_light" -> isBlueLightFilterEnabled
                                "reader" -> isReaderModeActive
                                "zoom" -> webTextZoomPercent != 100
                                "ad_block" -> adBlockerEnabled
                                else -> false
                            }
                            ModernToolMenuPill(
                                item = item,
                                backgroundColor = if (isToolActive) appTheme.primary.copy(alpha = 0.16f) else toolPillBg,
                                borderColor = if (isToolActive) appTheme.primary else toolPillBorder,
                                textColor = if (isToolActive) appTheme.primary else appTheme.onSurface,
                                iconTint = appTheme.primary,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onExecuteTool(item.id)
                                }
                            )
                        }
                        repeat((3 - rowTools.size).coerceAtLeast(0)) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Subtle divider
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(toolPillBorder)
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Bottom 4 Action Pills (Bookmark, Speed Dial, Theme Toggle, Settings)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Bookmark pill
                ModernBottomActionPill(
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

                // 2. Add to Speed Dial pill
                ModernBottomActionPill(
                    icon = Icons.Filled.AddCircleOutline,
                    contentDescription = stringResource(R.string.tool_add_speed_dial),
                    backgroundColor = bottomActionBg,
                    iconTint = if (appTheme.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB),
                    testTag = "tool_menu_bottom_speed_dial",
                    modifier = Modifier.weight(1f),
                    onClick = onAddSpeedDial
                )

                // 3. Desktop Site toggle pill
                ModernBottomActionPill(
                    icon = Icons.Filled.DesktopWindows,
                    contentDescription = stringResource(R.string.tool_desktop),
                    backgroundColor = if (isDesktopSite) appTheme.primary.copy(alpha = 0.2f) else bottomActionBg,
                    iconTint = if (isDesktopSite) appTheme.primary else appTheme.onSurfaceVariant,
                    testTag = "tool_menu_bottom_desktop",
                    modifier = Modifier.weight(1f),
                    onClick = { onExecuteTool("desktop") }
                )

                // 4. Theme Icon (only icon, left side of Settings)
                val themeIcon = when (themeMode) {
                    ThemeMode.AMOLED -> Icons.Filled.Brightness4
                    ThemeMode.DARK -> Icons.Filled.DarkMode
                    ThemeMode.LIGHT -> Icons.Filled.LightMode
                    ThemeMode.SYSTEM -> if (appTheme.isDark) Icons.Filled.DarkMode else Icons.Filled.LightMode
                }
                val themeTint = when (themeMode) {
                    ThemeMode.AMOLED -> Color(0xFF67E8F9)
                    ThemeMode.DARK -> Color(0xFF90CAF9)
                    ThemeMode.LIGHT -> Color(0xFFF59E0B)
                    ThemeMode.SYSTEM -> if (appTheme.isDark) Color(0xFF90CAF9) else Color(0xFFF59E0B)
                }
                ModernBottomActionPill(
                    icon = themeIcon,
                    contentDescription = "Switch Theme (Light, Dark, AMOLED)",
                    backgroundColor = bottomActionBg,
                    iconTint = themeTint,
                    testTag = "tool_menu_bottom_theme_icon",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val nextMode = when (themeMode) {
                            ThemeMode.LIGHT -> ThemeMode.DARK
                            ThemeMode.DARK -> ThemeMode.AMOLED
                            ThemeMode.AMOLED -> ThemeMode.LIGHT
                            ThemeMode.SYSTEM -> if (appTheme.isDark) ThemeMode.LIGHT else ThemeMode.DARK
                        }
                        onThemeModeChange(nextMode)
                    }
                )

                // 4. Settings pill
                ModernBottomActionPill(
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
fun ModernToolMenuPill(
    item: ToolMenuItem,
    backgroundColor: Color,
    borderColor: Color,
    textColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .border(width = 0.8.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(item.testTag),
        color = backgroundColor,
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = iconTint.copy(alpha = 0.12f),
                modifier = Modifier.size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = item.label,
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
fun ModernBottomActionPill(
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
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
