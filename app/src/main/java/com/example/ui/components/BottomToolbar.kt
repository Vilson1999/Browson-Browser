package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserToolCatalog
import com.example.ui.theme.LocalAppTheme

@OptIn(ExperimentalFoundationApi::class)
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
    toolbarToolIds: List<String> = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    onHistoryClick: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onBookmarksClick: () -> Unit = {},
    onNewTabClick: () -> Unit = {},
    onShareClick: () -> Unit = {},
    onDarkModeClick: () -> Unit = {},
    onOtherToolClick: (String) -> Unit = {},
    isViewingWeb: Boolean = false,
    isPageLoading: Boolean = false,
    onRefreshClick: () -> Unit = {},
    showLabels: Boolean = true,
    showContextualRefresh: Boolean = true,
    showTabCounterBadge: Boolean = true,
    alwaysShowForwardButton: Boolean = true,
    isTopPlacement: Boolean = false,
    onCustomizeToolbarClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

    val effectiveToolIds = remember(
        toolbarToolIds,
        isViewingWeb,
        showContextualRefresh,
        alwaysShowForwardButton,
        canGoForward
    ) {
        val base = toolbarToolIds.filterNot { id ->
            id == "nav_forward" && !alwaysShowForwardButton && !canGoForward
        }.toMutableList()

        if (isViewingWeb && showContextualRefresh && "nav_refresh" !in base) {
            val forwardIdx = base.indexOf("nav_forward")
            val backIdx = base.indexOf("nav_back")
            val insertIdx = when {
                forwardIdx >= 0 -> forwardIdx + 1
                backIdx >= 0 -> backIdx + 1
                else -> 0
            }
            base.add(insertIdx, "nav_refresh")
        }
        base
    }

    val insetModifier = if (isTopPlacement) {
        Modifier.statusBarsPadding()
    } else {
        Modifier.navigationBarsPadding()
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (appTheme.isAmoled) 0.dp else 4.dp,
                shape = RectangleShape
            )
            .drawBehind {
                val y = if (isTopPlacement) size.height else 0f
                drawLine(
                    color = appTheme.toolbarBorder,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
                onLongClick = onCustomizeToolbarClick
            )
            .testTag("bottom_navigation_bar"),
        color = appTheme.toolbarBg,
        tonalElevation = if (appTheme.isAmoled) 0.dp else 3.dp,
        shape = RectangleShape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(insetModifier)
                .height(if (showLabels) 64.dp else 56.dp)
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val iconColor = appTheme.onSurface
            val iconDisabledColor = appTheme.onSurfaceVariant.copy(alpha = 0.35f)
            val activePillColor = appTheme.primary.copy(alpha = 0.14f)

            effectiveToolIds.forEach { toolId ->
                when (toolId) {
                    "nav_back" -> {
                        NavBarItem(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            label = stringResource(R.string.nav_back),
                            contentDescription = stringResource(R.string.nav_back),
                            enabled = canGoBack,
                            showLabel = showLabels,
                            tint = if (canGoBack) iconColor else iconDisabledColor,
                            activePillColor = null,
                            onClick = onBackClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_back")
                        )
                    }

                    "nav_forward" -> {
                        NavBarItem(
                            icon = Icons.AutoMirrored.Filled.ArrowForward,
                            label = stringResource(R.string.nav_forward),
                            contentDescription = stringResource(R.string.nav_forward),
                            enabled = canGoForward,
                            showLabel = showLabels,
                            tint = if (canGoForward) iconColor else iconDisabledColor,
                            activePillColor = null,
                            onClick = onForwardClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_forward")
                        )
                    }

                    "nav_refresh" -> {
                        val isStop = isViewingWeb && isPageLoading
                        val label = stringResource(if (isStop) R.string.nav_stop else R.string.nav_refresh)
                        NavBarItem(
                            icon = if (isStop) Icons.Filled.Close else Icons.Filled.Refresh,
                            label = label,
                            contentDescription = label,
                            enabled = isViewingWeb,
                            showLabel = showLabels,
                            tint = if (isViewingWeb) {
                                if (isStop) MaterialTheme.colorScheme.error else iconColor
                            } else {
                                iconDisabledColor
                            },
                            activePillColor = if (isStop) MaterialTheme.colorScheme.error.copy(alpha = 0.12f) else null,
                            onClick = onRefreshClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_refresh")
                        )
                    }

                    "nav_home" -> {
                        val isHomeActive = !isViewingWeb
                        NavBarItem(
                            icon = Icons.Filled.Home,
                            label = stringResource(R.string.nav_home),
                            contentDescription = stringResource(R.string.nav_home),
                            enabled = true,
                            showLabel = showLabels,
                            tint = if (isHomeActive) appTheme.primary else iconColor,
                            activePillColor = if (isHomeActive) activePillColor else null,
                            onClick = onHomeClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_home")
                        )
                    }

                    "nav_tabs" -> {
                        NavBarCustomIconItem(
                            label = stringResource(R.string.nav_tabs),
                            showLabel = showLabels,
                            textColor = iconColor,
                            onClick = onTabsClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_tabs")
                        ) {
                            if (showTabCounterBadge) {
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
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
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Black,
                                        color = iconColor
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Layers,
                                    contentDescription = stringResource(R.string.nav_tabs),
                                    tint = iconColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    "nav_menu" -> {
                        NavBarItem(
                            icon = Icons.Filled.Person,
                            label = stringResource(R.string.nav_me),
                            contentDescription = stringResource(R.string.nav_me),
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onMenuClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_me")
                        )
                    }

                    "history" -> {
                        val tool = BrowserToolCatalog.getTool("history")
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onHistoryClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_history")
                        )
                    }

                    "downloads" -> {
                        val tool = BrowserToolCatalog.getTool("downloads")
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onDownloadsClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_downloads")
                        )
                    }

                    "bookmarks" -> {
                        val tool = BrowserToolCatalog.getTool("bookmarks")
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onBookmarksClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_bookmarks")
                        )
                    }

                    "new_tab" -> {
                        val tool = BrowserToolCatalog.getTool("new_tab")
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onNewTabClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_new_tab")
                        )
                    }

                    "share" -> {
                        val tool = BrowserToolCatalog.getTool("share")
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = onShareClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_share")
                        )
                    }

                    "dark_mode" -> {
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
                        NavBarItem(
                            icon = modeIcon,
                            label = "Theme",
                            contentDescription = "Theme Switcher",
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconTint,
                            activePillColor = null,
                            onClick = onDarkModeClick,
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_dark_mode")
                        )
                    }

                    else -> {
                        val tool = BrowserToolCatalog.getTool(toolId)
                        NavBarItem(
                            icon = tool.icon,
                            label = tool.label,
                            contentDescription = tool.label,
                            enabled = true,
                            showLabel = showLabels,
                            tint = iconColor,
                            activePillColor = null,
                            onClick = { onOtherToolClick(toolId) },
                            onLongClick = onCustomizeToolbarClick,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toolbar_btn_$toolId")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavBarItem(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    enabled: Boolean,
    showLabel: Boolean,
    tint: Color,
    activePillColor: Color?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (activePillColor != null) {
                        Modifier.background(activePillColor)
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = if (activePillColor != null) FontWeight.Bold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NavBarCustomIconItem(
    label: String,
    showLabel: Boolean,
    textColor: Color,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconContent: @Composable () -> Unit
) {
    Column(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            iconContent()
        }
        if (showLabel) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
