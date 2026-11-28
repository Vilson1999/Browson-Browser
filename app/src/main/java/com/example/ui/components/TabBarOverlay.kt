package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserTab
import com.example.ui.theme.LocalAppTheme

@Composable
fun TabBarOverlay(
    tabs: List<BrowserTab>,
    incognitoTabs: List<BrowserTab>,
    isIncognitoMode: Boolean,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onToggleIncognito: (Boolean) -> Unit,
    onOpenTabsSheet: () -> Unit,
    onDismissOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val activeList = if (isIncognitoMode) incognitoTabs else tabs
    val listState = rememberLazyListState()

    LaunchedEffect(activeTabId, isIncognitoMode, activeList.size) {
        val selectedIndex = activeList.indexOfFirst { it.id == activeTabId }
        if (selectedIndex >= 0) {
            listState.animateScrollToItem(selectedIndex)
        }
    }

    val incognitoAccent = Color(0xFFAB47BC)
    val accentColor = if (isIncognitoMode) incognitoAccent else appTheme.primary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tab_bar_overlay"),
        color = appTheme.toolbarBg,
        tonalElevation = 4.dp,
        border = BorderStroke(0.5.dp, appTheme.toolbarBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onToggleIncognito(!isIncognitoMode) },
                modifier = Modifier
                    .size(40.dp)
                    .testTag("tab_bar_mode_toggle")
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isIncognitoMode) incognitoAccent.copy(alpha = 0.2f) else appTheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier.size(30.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isIncognitoMode) Icons.Filled.VisibilityOff else Icons.Filled.Tab,
                            contentDescription = if (isIncognitoMode) stringResource(R.string.tabs_incognito_title) else stringResource(R.string.tabs_sheet_title),
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            LazyRow(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tab_bar_list"),
                contentPadding = PaddingValues(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(activeList, key = { it.id }) { tab ->
                    val isSelected = tab.id == activeTabId
                    val titleText = when {
                        tab.isHome || tab.url.isBlank() -> stringResource(R.string.tabs_new_tab)
                        tab.title.isNotBlank() && !tab.title.equals("Home", ignoreCase = true) -> tab.title
                        else -> extractDomain(tab.url).ifBlank { tab.url }
                    }
                    val pillBg = if (isSelected) {
                        accentColor.copy(alpha = 0.16f)
                    } else {
                        appTheme.cardBg.copy(alpha = 0.72f)
                    }
                    val pillBorder = if (isSelected) {
                        accentColor
                    } else {
                        appTheme.cardBorder
                    }

                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .widthIn(min = 104.dp, max = 168.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pillBg)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = pillBorder,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectTab(tab.id) }
                            .padding(start = 8.dp, end = 4.dp)
                            .testTag("tab_bar_item_${tab.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (tab.isHome || tab.url.isBlank()) {
                            Icon(
                                imageVector = if (tab.isIncognito) Icons.Filled.VisibilityOff else Icons.Filled.Home,
                                contentDescription = null,
                                tint = if (isSelected) accentColor else appTheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            FaviconImage(
                                url = faviconForUrl(tab.url),
                                contentDescription = null,
                                fallbackText = titleText,
                                fallbackColor = Color.Transparent,
                                iconSize = 15.dp,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                                fallback = {
                                    Icon(
                                        imageVector = Icons.Filled.Language,
                                        contentDescription = null,
                                        tint = if (isSelected) accentColor else appTheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            text = titleText,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) appTheme.onSurface else appTheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(modifier = Modifier.width(2.dp))

                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .clickable { onCloseTab(tab.id) }
                                .testTag("tab_bar_close_${tab.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.tabs_close_tab),
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = { onNewTab(isIncognitoMode) },
                modifier = Modifier
                    .size(38.dp)
                    .testTag("tab_bar_add_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = stringResource(R.string.tabs_new_tab),
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onOpenTabsSheet,
                modifier = Modifier
                    .size(38.dp)
                    .testTag("tab_bar_expand_sheet_btn")
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .border(1.6.dp, appTheme.onSurface, RoundedCornerShape(5.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeList.size.toString(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = appTheme.onSurface
                    )
                }
            }

            IconButton(
                onClick = onDismissOverlay,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("tab_bar_collapse_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.tabs_hide_bar),
                    tint = appTheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
