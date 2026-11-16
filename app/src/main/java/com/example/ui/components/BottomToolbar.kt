package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.LocalAppTheme

@Composable
fun BottomToolbar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabsCount: Int,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabsClick: () -> Unit,
    onMenuClick: () -> Unit,
    toolbarToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    onHistoryClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onBookmarksClick: () -> Unit = {},
    onNewTabClick: () -> Unit = {},
    onShareClick: () -> Unit = {},
    onDarkModeClick: () -> Unit = {},
    onOtherToolClick: (String) -> Unit = {},
    isViewingWeb: Boolean = false,
    isPageLoading: Boolean = false,
    showLabels: Boolean = false,
    alwaysShowForwardButton: Boolean = true,
    showContextualRefresh: Boolean = true,
    showTabCounterBadge: Boolean = true,
    onRefreshClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val resolvedToolbarIds = if (
        showContextualRefresh &&
        isViewingWeb &&
        "nav_refresh" !in toolbarToolIds
    ) {
        val list = toolbarToolIds.toMutableList()
        val insertIndex = list.indexOf("nav_forward").let { idx ->
            if (idx >= 0) idx + 1 else (list.indexOf("nav_back").takeIf { it >= 0 }?.plus(1) ?: 0)
        }
        list.add(insertIndex, "nav_refresh")
        list
    } else {
        toolbarToolIds
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (appTheme.isAmoled) 0.dp else 4.dp,
                shape = RectangleShape
            )
            .drawBehind {
                drawLine(
                    color = appTheme.toolbarBorder,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx()
                )
            },
        color = appTheme.toolbarBg,
        shape = RectangleShape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(60.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconColor = appTheme.onSurface
            val iconDisabledColor = appTheme.onSurfaceVariant.copy(alpha = 0.35f)

            resolvedToolbarIds.forEach { toolId ->
                when (toolId) {
                    "nav_back" -> {
                        IconButton(
                            onClick = onBackClick,
                            enabled = canGoBack,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(R.string.nav_back),
                                tint = if (canGoBack) iconColor else iconDisabledColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "nav_forward" -> {
                        if (alwaysShowForwardButton || canGoForward) {
                            IconButton(
                                onClick = onForwardClick,
                                enabled = canGoForward,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("toolbar_btn_forward")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                    contentDescription = stringResource(R.string.nav_forward),
                                    tint = if (canGoForward) iconColor else iconDisabledColor,
                                    modifier = Modifier.size(25.dp)
                                )
                            }
                        }
                    }

                    "nav_refresh" -> {
                        IconButton(
                            onClick = onRefreshClick,
                            enabled = isViewingWeb,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_refresh")
                        ) {
                            Icon(
                                imageVector = if (isPageLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                contentDescription = if (isPageLoading) "Stop loading" else "Refresh",
                                tint = if (isViewingWeb) iconColor else iconDisabledColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    "nav_home" -> {
                        IconButton(
                            onClick = onHomeClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_home")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Home,
                                contentDescription = stringResource(R.string.nav_home),
                                tint = iconColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    "nav_tabs" -> {
                        IconButton(
                            onClick = onTabsClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_tabs")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(
                                        width = 2.dp,
                                        color = iconColor,
                                        shape = RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabsCount.toString(),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = iconColor
                                )
                            }
                        }
                    }

                    "nav_menu" -> {
                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_me")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Person,
                                contentDescription = stringResource(R.string.nav_me),
                                tint = iconColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }

                    "history" -> {
                        IconButton(
                            onClick = onHistoryClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_history")
                        ) {
                            val tool = com.example.model.BrowserToolCatalog.getTool("history")
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "downloads" -> {
                        IconButton(
                            onClick = onDownloadsClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_downloads")
                        ) {
                            val tool = com.example.model.BrowserToolCatalog.getTool("downloads")
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "bookmarks" -> {
                        IconButton(
                            onClick = onBookmarksClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_bookmarks")
                        ) {
                            val tool = com.example.model.BrowserToolCatalog.getTool("bookmarks")
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "new_tab" -> {
                        IconButton(
                            onClick = onNewTabClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_new_tab")
                        ) {
                            val tool = com.example.model.BrowserToolCatalog.getTool("new_tab")
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "share" -> {
                        IconButton(
                            onClick = onShareClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_share")
                        ) {
                            val tool = com.example.model.BrowserToolCatalog.getTool("share")
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    "dark_mode" -> {
                        IconButton(
                            onClick = onDarkModeClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_dark_mode")
                        ) {
                            val modeIcon = when {
                                appTheme.isAmoled -> Icons.Filled.Brightness4
                                appTheme.isDark -> Icons.Filled.DarkMode
                                else -> Icons.Filled.LightMode
                            }
                            val iconTint = when {
                                appTheme.isAmoled -> Color(0xFF67E8F9)
                                appTheme.isDark -> Color(0xFF90CAF9)
                                else -> Color(0xFFF59E0B)
                            }
                            Icon(
                                imageVector = modeIcon,
                                contentDescription = "Theme Switcher",
                                tint = iconTint,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }

                    else -> {
                        val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                        IconButton(
                            onClick = { onOtherToolClick(toolId) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("toolbar_btn_$toolId")
                        ) {
                            Icon(
                                imageVector = tool.icon,
                                contentDescription = tool.label,
                                tint = iconColor,
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
