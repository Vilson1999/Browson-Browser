package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BrowserTab
import com.example.model.ClosedTabEntry
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch

@Composable
fun TabsBottomSheet(
    tabs: List<BrowserTab>,
    incognitoTabs: List<BrowserTab>,
    isIncognitoMode: Boolean,
    activeTabId: String,
    showClosedTabPopup: Boolean = false,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit,
    onToggleIncognito: (Boolean) -> Unit,
    onUndoCloseTab: () -> Unit,
    onDismissClosedTabPopup: () -> Unit = {},
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    tabPreviews: Map<String, Bitmap> = emptyMap(),
    closedTabs: List<ClosedTabEntry> = emptyList(),
    onReopenClosedTab: (String) -> Unit = {},
    onClearClosedTabs: () -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val activeList = remember(isIncognitoMode, incognitoTabs, tabs) {
        (if (isIncognitoMode) incognitoTabs else tabs).distinctBy { it.id }
    }
    val listState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }
    var showClosedTabsList by remember { mutableStateOf(false) }

    val sortedClosedTabs = remember(closedTabs) {
        closedTabs.distinctBy { "${it.tab.id}_${it.closedAtMillis}" }.sortedByDescending { it.closedAtMillis }
    }

    val panelBgColor = appTheme.surface
    val panelBorderColor = appTheme.cardBorder
    val dragHandleColor = appTheme.onSurfaceVariant.copy(alpha = 0.35f)
    val pillContainerBg = appTheme.surfaceVariant
    val pillContainerBorder = appTheme.cardBorder
    val pillActiveBg = appTheme.primary.copy(alpha = 0.14f)
    val iconTintActive = appTheme.primary
    val iconTintInactive = appTheme.onSurfaceVariant
    val actionBtnTint = appTheme.onSurface

    LaunchedEffect(activeTabId, isIncognitoMode, activeList.size) {
        val selectedIndex = activeList.indexOfFirst { it.id == activeTabId }
        if (selectedIndex >= 0) listState.scrollToItem(selectedIndex)
    }

    BackHandler {
        if (showClosedTabsList) showClosedTabsList = false else onDismiss()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val spacing = 10.dp
        val baseSidePadding = 14.dp
        // Size posters so 2 full posters + 50% of the 3rd poster fit across width
        val widthForTwoAndHalf = ((maxWidth - (baseSidePadding + spacing * 2)) / 2.5f)
            .coerceIn(104.dp, 196.dp)
        val chromeHeight = 80.dp
        val maxAllowedPanelHeight = (maxHeight * 0.72f).coerceAtLeast(260.dp)
        val maxCardHeight = (maxAllowedPanelHeight - chromeHeight).coerceAtLeast(170.dp)
        val rawCardHeight = widthForTwoAndHalf * (16f / 9f)
        val cardHeight = rawCardHeight.coerceAtMost(maxCardHeight)
        val cardWidth = cardHeight * (9f / 16f)
        val panelHeight = cardHeight + chromeHeight

        // Center 1 or 2 posters; when 3+ tabs exist use baseSidePadding so 2 + 50% of 3rd show
        val horizontalContentPadding = when (activeList.size) {
            1 -> ((maxWidth - cardWidth) / 2f).coerceAtLeast(baseSidePadding)
            2 -> ((maxWidth - (cardWidth * 2 + spacing)) / 2f).coerceAtLeast(baseSidePadding)
            else -> baseSidePadding
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showClosedTabsList) showClosedTabsList = false else onDismiss()
                }
        )

        val panelShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(panelHeight)
                .align(Alignment.BottomCenter)
                .clip(panelShape)
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount -> if (dragAmount > 20) onDismiss() }
                }
                .testTag("tabs_menu_panel"),
            color = panelBgColor,
            shape = panelShape,
            border = BorderStroke(1.dp, panelBorderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(dragHandleColor)
                    )
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    LazyRow(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        contentPadding = PaddingValues(horizontal = horizontalContentPadding)
                    ) {
                        items(activeList, key = { it.id }) { tab ->
                            TabPosterView(
                                tab = tab,
                                isSelected = tab.id == activeTabId,
                                cardWidth = cardWidth,
                                cardHeight = cardHeight,
                                previewBitmap = tabPreviews[tab.id],
                                onClick = { onSelectTab(tab.id) },
                                onClose = { onCloseTab(tab.id) },
                                modifier = Modifier.testTag("tab_poster_${tab.id}")
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = panelBorderColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(pillContainerBg)
                            .border(1.dp, pillContainerBorder, RoundedCornerShape(20.dp))
                            .padding(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (!isIncognitoMode) pillActiveBg else Color.Transparent)
                                .clickable { onToggleIncognito(false) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Tab,
                                contentDescription = "Normal Tabs",
                                tint = if (!isIncognitoMode) iconTintActive else iconTintInactive,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isIncognitoMode) pillActiveBg else Color.Transparent)
                                .clickable { onToggleIncognito(true) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.VisibilityOff,
                                contentDescription = "Incognito Tabs",
                                tint = if (isIncognitoMode) Color(0xFF9333EA) else iconTintInactive,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(appTheme.primary)
                            .clickable { onNewTab(isIncognitoMode) }
                            .testTag("tab_menu_add_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "New Tab",
                            tint = Color.White,
                            modifier = Modifier.size(25.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(modifier = Modifier.size(42.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .align(Alignment.Center)
                                    .clip(CircleShape)
                                    .background(
                                        if (showClosedTabsList) appTheme.primary.copy(alpha = 0.14f)
                                        else pillContainerBg
                                    )
                                    .border(
                                        1.dp,
                                        if (showClosedTabsList) appTheme.primary else pillContainerBorder,
                                        CircleShape
                                    )
                                    .clickable { showClosedTabsList = !showClosedTabsList }
                                    .testTag("tab_menu_undo_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.Undo,
                                    contentDescription = "Reopen Closed Tabs",
                                    tint = if (sortedClosedTabs.isNotEmpty() || showClosedTabsList) {
                                        if (showClosedTabsList) appTheme.primary else actionBtnTint
                                    } else {
                                        iconTintInactive.copy(alpha = 0.5f)
                                    },
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            if (sortedClosedTabs.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(appTheme.primary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sortedClosedTabs.size.coerceAtMost(99).toString(),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        Box {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(pillContainerBg)
                                    .border(1.dp, pillContainerBorder, CircleShape)
                                    .clickable { showTabMenu = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Options",
                                    tint = actionBtnTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(expanded = showTabMenu, onDismissRequest = { showTabMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("New Normal Tab") },
                                    onClick = { showTabMenu = false; onNewTab(false) }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Incognito Tab") },
                                    onClick = { showTabMenu = false; onNewTab(true) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Recently Closed Tabs (${sortedClosedTabs.size})") },
                                    onClick = { showTabMenu = false; showClosedTabsList = true }
                                )
                                DropdownMenuItem(
                                    text = { Text("Close Current Tab") },
                                    onClick = { showTabMenu = false; onCloseTab(activeTabId) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // All closed tabs overlay list (sorted recently closed at top)
        AnimatedVisibility(
            visible = showClosedTabsList,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(80)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 64.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = (maxHeight - 88.dp).coerceAtLeast(220.dp))
                    .testTag("closed_tabs_list_panel"),
                shape = RoundedCornerShape(16.dp),
                color = panelBgColor,
                border = BorderStroke(1.dp, panelBorderColor),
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
                                TextButton(
                                    onClick = { onClearClosedTabs() },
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
                            IconButton(
                                onClick = { showClosedTabsList = false },
                                modifier = Modifier.size(36.dp).testTag("closed_tabs_close_btn")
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
                    HorizontalDivider(color = panelBorderColor)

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
                                        showClosedTabsList = false
                                        onReopenClosedTab(entry.tab.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClosedTabRowItem(
    entry: ClosedTabEntry,
    onClick: () -> Unit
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
                        imageVector = Icons.Filled.Tab,
                        contentDescription = null,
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
        }
    }
}

@Composable
private fun TabPosterView(
    tab: BrowserTab,
    isSelected: Boolean,
    cardWidth: Dp,
    cardHeight: Dp,
    previewBitmap: Bitmap?,
    onClick: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val coroutineScope = rememberCoroutineScope()
    val offsetY = remember { Animatable(0f) }
    var isDismissed by remember { mutableStateOf(false) }
    if (isDismissed) return

    val faviconUrl = faviconForUrl(tab.url)
    val cardShape = RoundedCornerShape(14.dp)
    val verticalInset = cardHeight * 0.10f

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .aspectRatio(9f / 16f)
            .graphicsLayer { translationY = offsetY.value }
            .pointerInput(tab.id) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        coroutineScope.launch {
                            if (offsetY.value < -80f) {
                                offsetY.animateTo(-400f, tween(130))
                                isDismissed = true
                                onClose()
                            } else {
                                offsetY.animateTo(0f, tween(90))
                            }
                        }
                    },
                    onDragCancel = { coroutineScope.launch { offsetY.animateTo(0f) } },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount < 0 || offsetY.value < 0) coroutineScope.launch { offsetY.snapTo(offsetY.value + dragAmount) }
                    }
                )
            }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = verticalInset, bottom = verticalInset)
                .clip(cardShape)
                .clickable(onClick = onClick)
                .testTag("tab_poster_card_${tab.id}"),
            color = appTheme.surfaceVariant,
            shape = cardShape,
            border = BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) appTheme.primary else appTheme.cardBorder
            ),
            shadowElevation = 0.dp,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        FaviconImage(
                            url = faviconUrl,
                            contentDescription = "${tab.title} Icon",
                            fallbackText = tab.title,
                            fallbackColor = Color.Transparent,
                            iconSize = 15.dp,
                            modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                            fallback = {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(14.dp))
                            }
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        val displayName = if (tab.isHome || tab.url.isBlank()) "New Tab" else extractDomain(tab.url).ifBlank { tab.title }
                        Text(displayName, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(appTheme.surface)
                            .clickable {
                                coroutineScope.launch {
                                    offsetY.animateTo(-400f, tween(130))
                                    isDismissed = true
                                    onClose()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Tab", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (tab.isHome || tab.url.isBlank()) {
                        HomeScreenPreview()
                    } else {
                        WebsitePreview(tab = tab, previewBitmap = previewBitmap)
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreenPreview() {
    val appTheme = LocalAppTheme.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(appTheme.surface)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(appTheme.surfaceVariant)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(10.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Box(modifier = Modifier.fillMaxWidth(0.55f).height(3.dp).background(appTheme.onSurfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(2.dp)))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            repeat(3) { idx ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (idx == 0) appTheme.primary.copy(alpha = 0.22f) else appTheme.surfaceVariant)
                )
            }
        }
        listOf(
            listOf(0xFF4285F4, 0xFFFF0000, 0xFF2D3748, 0xFF181717),
            listOf(0xFF3DDC84, 0xFF0A9928, 0xFFFF6600, 0xFF6366F1)
        ).forEach { palette ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                palette.forEach { Box(modifier = Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(Color(it))) }
            }
        }
    }
}

@Composable
private fun WebsitePreview(
    tab: BrowserTab,
    previewBitmap: Bitmap? = null
) {
    val appTheme = LocalAppTheme.current
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    val imageBitmap = remember(previewBitmap) {
        if (previewBitmap != null && !previewBitmap.isRecycled) {
            runCatching { previewBitmap.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }
    if (imageBitmap != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(appTheme.surface)
                .testTag("tab_preview_page_${tab.id}")
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = "${tab.title.ifBlank { domain }} page preview",
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tab_preview_image_${tab.id}")
            )
        }
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(appTheme.surface)
                .padding(8.dp)
                .testTag("tab_preview_page_${tab.id}"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                FaviconImage(
                    url = faviconForUrl(tab.url),
                    contentDescription = null,
                    fallbackText = tab.title,
                    fallbackColor = Color.Transparent,
                    iconSize = 26.dp,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)),
                    fallback = {
                        Icon(
                            Icons.Filled.Language,
                            contentDescription = null,
                            tint = appTheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = tab.title.ifEmpty { domain },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
