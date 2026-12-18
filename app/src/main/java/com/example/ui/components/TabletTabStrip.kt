package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BrowserTab
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine

@Composable
fun TabletTabStrip(
    tabs: List<BrowserTab>,
    activeTabId: String,
    isIncognitoMode: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onOpenTabsOverview: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleTabBackgroundPlay: (String) -> Unit = {},
    playingMediaTabIds: Set<String> = emptySet(),
    onToggleTabPlayPause: (String) -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val listState = rememberLazyListState()

    LaunchedEffect(activeTabId, tabs.size) {
        val activeIndex = tabs.indexOfFirst { it.id == activeTabId }
        if (activeIndex >= 0) {
            runCatching { listState.animateScrollToItem(activeIndex) }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tablet_tab_strip"),
        color = appTheme.topBarBg,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isIncognitoMode) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = appTheme.primary.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, appTheme.primary.copy(alpha = 0.3f)),
                        modifier = Modifier.testTag("tablet_incognito_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.VisibilityOff,
                                contentDescription = "Incognito mode",
                                tint = appTheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Private",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.primary
                            )
                        }
                    }
                }

                LazyRow(
                    state = listState,
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        val isActive = tab.id == activeTabId
                        val tabBg = if (isActive) {
                            appTheme.cardBg
                        } else {
                            appTheme.surfaceVariant.copy(alpha = 0.6f)
                        }
                        val tabBorder = if (isActive) {
                            appTheme.primary.copy(alpha = 0.5f)
                        } else {
                            appTheme.cardBorder
                        }
                        val label = when {
                            tab.title.isNotBlank() -> tab.title
                            tab.isHome -> stringResource(R.string.home_label)
                            else -> tab.url.ifBlank { stringResource(R.string.new_tab_title) }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = tabBg,
                            border = BorderStroke(if (isActive) 1.5.dp else 1.dp, tabBorder),
                            modifier = Modifier
                                .height(40.dp)
                                .widthIn(min = 110.dp, max = 210.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Tab) { onSelectTab(tab.id) }
                                .testTag("tablet_tab_chip_${tab.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (tab.groupColorHex != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(Color(tab.groupColorHex))
                                    )
                                }
                                if (tab.isHome || tab.url.isBlank()) {
                                    Icon(
                                        imageVector = Icons.Filled.Home,
                                        contentDescription = null,
                                        tint = if (isActive) appTheme.primary else appTheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                } else {
                                    FaviconImage(
                                        url = faviconForUrl(tab.url, sizePx = 32),
                                        contentDescription = null,
                                        fallbackText = label.take(1),
                                        fallbackColor = appTheme.primary,
                                        iconSize = 15.dp
                                    )
                                }
                                if (!tab.isHome && tab.id in playingMediaTabIds) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(appTheme.primary.copy(alpha = 0.18f))
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = stringResource(R.string.tab_direct_pause)
                                            ) { onToggleTabPlayPause(tab.id) }
                                            .testTag("tablet_tab_media_play_pause_${tab.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Pause,
                                            contentDescription = stringResource(R.string.tab_direct_pause),
                                            tint = appTheme.primary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                if (!tab.isHome && SystemWebViewEngine.isYouTubeUrl(tab.url)) {
                                    val bgPlayOn = tab.youtubeBackgroundPlayEnabled
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (bgPlayOn) appTheme.primary.copy(alpha = 0.16f) else Color.Transparent
                                            )
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = stringResource(R.string.tab_bg_play_toggle)
                                            ) { onToggleTabBackgroundPlay(tab.id) }
                                            .testTag("tablet_tab_bg_play_${tab.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = if (bgPlayOn) {
                                                stringResource(R.string.tab_bg_play_on)
                                            } else {
                                                stringResource(R.string.tab_bg_play_off)
                                            },
                                            tint = if (bgPlayOn) {
                                                appTheme.primary
                                            } else {
                                                appTheme.onSurfaceVariant.copy(alpha = 0.42f)
                                            },
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                if (tab.isPinned) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "Pinned",
                                        tint = appTheme.primary,
                                        modifier = Modifier.size(11.dp)
                                    )
                                }
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isActive) appTheme.onSurface else appTheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (!tab.isPinned) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Close tab $label"
                                            ) { onCloseTab(tab.id) }
                                            .testTag("tablet_tab_close_${tab.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Close tab",
                                            tint = appTheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                BouncyIconButton(
                    onClick = onNewTab,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tablet_new_tab_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.new_tab_title),
                        tint = appTheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                BouncyIconButton(
                    onClick = onOpenTabsOverview,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("tablet_tabs_overview_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = "All tabs (${tabs.size})",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
        }
    }
}
