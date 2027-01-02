package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.ClosedTabEntry
import com.example.ui.theme.LocalAppTheme

@Composable
internal fun ClosedTabsListPanel(
    visible: Boolean,
    sortedClosedTabs: List<ClosedTabEntry>,
    maxHeight: Dp,
    panelBgColor: Color,
    panelBorderColor: Color,
    onClearClosedTabs: () -> Unit,
    onReopenClosedTab: (String) -> Unit,
    onRemoveClosedTab: (String) -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    AnimatedVisibility(
        visible = visible,
        enter = appTheme.panelEnterTransition(160),
        exit = appTheme.panelExitTransition(120),
        modifier = modifier
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 64.dp)
    ) {
        val closedTabsShape = RoundedCornerShape(16.dp)
        val closedTabsBrush = appTheme.uiGradientMenuBrush
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = ((maxHeight - 88.dp) * 0.7f).coerceAtLeast(154.dp))
                .then(if (closedTabsBrush != null) Modifier.clip(closedTabsShape).background(closedTabsBrush) else Modifier)
                .testTag("closed_tabs_list_panel"),
            shape = closedTabsShape,
            color = if (closedTabsBrush != null) Color.Transparent else panelBgColor,
            border = if (closedTabsBrush != null || appTheme.allowBlur) null else BorderStroke(1.dp, panelBorderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = appTheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Recently Closed (${sortedClosedTabs.size})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (sortedClosedTabs.isNotEmpty()) {
                            BouncyTextButton(
                                onClick = onClearClosedTabs,
                                modifier = Modifier.testTag("closed_tabs_clear_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteSweep,
                                    contentDescription = "Clear Closed Tabs",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear", fontSize = 12.sp, color = appTheme.onSurfaceVariant)
                            }
                        }
                        BouncyIconButton(
                            onClick = onClosePanel,
                            modifier = Modifier.testTag("closed_tabs_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close List",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (sortedClosedTabs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No recently closed tabs",
                            fontSize = 13.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().testTag("closed_tabs_list"),
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(sortedClosedTabs, key = { "${it.tab.id}_${it.closedAtMillis}" }) { entry ->
                            ClosedTabRowItem(
                                entry = entry,
                                onClick = {
                                    onClosePanel()
                                    onReopenClosedTab(entry.tab.id)
                                },
                                onRemove = { onRemoveClosedTab(entry.tab.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ClosedTabRowItem(
    entry: ClosedTabEntry,
    onClick: () -> Unit,
    onRemove: () -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val tab = entry.tab
    val domain = extractDomain(tab.url).ifBlank { tab.url }
    val titleText = if (tab.isHome || tab.url.isBlank()) "New Tab" else tab.title.ifBlank { domain }
    val elapsedSec = ((System.currentTimeMillis() - entry.closedAtMillis) / 1000L).coerceAtLeast(0L)
    val timeLabel = when {
        elapsedSec < 5L -> "Just now"
        elapsedSec < 60L -> "${elapsedSec}s ago"
        elapsedSec < 3600L -> "${elapsedSec / 60L}m ago"
        else -> "${elapsedSec / 3600L}h ago"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("closed_tab_item_${tab.id}"),
        shape = RoundedCornerShape(12.dp),
        color = appTheme.cardBg,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(appTheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (tab.isHome || tab.url.isBlank()) {
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = stringResource(R.string.home_label),
                        tint = appTheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    FaviconImage(
                        url = faviconForUrl(tab.url),
                        contentDescription = null,
                        fallbackText = titleText,
                        fallbackColor = appTheme.primary.copy(alpha = 0.14f),
                        fallbackContentColor = appTheme.primary,
                        iconSize = 18.dp,
                        fallbackCornerRadius = 6.dp
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (domain.isNotBlank()) append("$domain • ")
                        append(timeLabel)
                        if (tab.isIncognito) append(" • Incognito")
                    },
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.Undo,
                contentDescription = "Reopen tab",
                tint = appTheme.primary,
                modifier = Modifier.size(18.dp)
            )
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("closed_tab_remove_${tab.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Remove closed tab",
                    tint = appTheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
