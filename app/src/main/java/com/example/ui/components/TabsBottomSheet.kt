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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.ViewCarousel
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
    onClearClosedTabs: () -> Unit = {},
    onAssignTabGroup: (tabId: String, groupName: String?, groupColorHex: Long?) -> Unit = { _, _, _ -> },
    onTogglePinTab: (String) -> Unit = {},
    onDuplicateTab: (String) -> Unit = {},
    onCloseOtherTabs: (String) -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val activeList = remember(isIncognitoMode, incognitoTabs, tabs) {
        (if (isIncognitoMode) incognitoTabs else tabs).distinctBy { it.id }
    }
    val listState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }
    var showClosedTabsList by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(false) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) }
    var groupAssignTargetTab by remember { mutableStateOf<BrowserTab?>(null) }
    var tabSearchQuery by remember { mutableStateOf("") }
    var showTabSearchBar by remember { mutableStateOf(false) }

    val availableGroups = remember(activeList) {
        activeList.mapNotNull { it.groupName?.takeIf(String::isNotBlank) }.distinct()
    }
    LaunchedEffect(availableGroups) {
        if (selectedGroupFilter != null && selectedGroupFilter !in availableGroups) {
            selectedGroupFilter = null
        }
    }
    val displayedTabs = remember(activeList, isGridView, selectedGroupFilter, tabSearchQuery) {
        val groupFiltered = if (isGridView && selectedGroupFilter != null) {
            activeList.filter { it.groupName == selectedGroupFilter }
        } else {
            activeList
        }
        val query = tabSearchQuery.trim()
        if (query.isEmpty()) {
            groupFiltered
        } else {
            groupFiltered.filter { tab ->
                tab.title.contains(query, ignoreCase = true) ||
                    tab.url.contains(query, ignoreCase = true) ||
                    (tab.groupName?.contains(query, ignoreCase = true) == true)
            }
        }
    }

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
        val isSearchBarVisible = isGridView || showTabSearchBar || tabSearchQuery.isNotEmpty()
        val chromeHeight = if (showTabSearchBar || tabSearchQuery.isNotEmpty()) 124.dp else 80.dp
        val maxAllowedPanelHeight = (maxHeight * 0.74f).coerceAtLeast(280.dp)
        val maxCardHeight = (maxAllowedPanelHeight - chromeHeight).coerceAtLeast(160.dp)
        val rawCardHeight = widthForTwoAndHalf * (16f / 9f)
        val cardHeight = rawCardHeight.coerceAtMost(maxCardHeight)
        val cardWidth = cardHeight * (9f / 16f)
        val panelHeight = cardHeight + chromeHeight
        val effectivePanelHeight = if (isGridView) (maxHeight * 0.78f).coerceAtLeast(panelHeight) else panelHeight

        // Center 1 or 2 posters; when 3+ tabs exist use baseSidePadding so 2 + 50% of 3rd show
        val horizontalContentPadding = when (displayedTabs.size.coerceAtLeast(1)) {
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
                .height(effectivePanelHeight)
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

                if (isSearchBarVisible) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pillContainerBg,
                        border = BorderStroke(1.dp, pillContainerBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp)
                            .height(36.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Search tabs",
                                tint = iconTintInactive,
                                modifier = Modifier.size(16.dp)
                            )
                            BasicTextField(
                                value = tabSearchQuery,
                                onValueChange = { tabSearchQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(color = appTheme.onSurface, fontSize = 13.sp),
                                cursorBrush = SolidColor(appTheme.primary),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tab_search_input"),
                                decorationBox = { inner ->
                                    if (tabSearchQuery.isEmpty()) {
                                        Text(
                                            text = "Search open tabs...",
                                            fontSize = 13.sp,
                                            color = iconTintInactive,
                                            maxLines = 1
                                        )
                                    }
                                    inner()
                                }
                            )
                            if (tabSearchQuery.isNotEmpty()) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Clear tab search",
                                    tint = iconTintInactive,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { tabSearchQuery = "" }
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = if (isGridView) Alignment.TopStart else Alignment.CenterStart
                ) {
                    if (!isGridView) {
                        if (displayedTabs.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No matching tabs",
                                    fontSize = 13.sp,
                                    color = iconTintInactive
                                )
                            }
                        } else {
                            LazyRow(
                                state = listState,
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(spacing),
                                contentPadding = PaddingValues(horizontal = horizontalContentPadding)
                            ) {
                                items(displayedTabs, key = { it.id }) { tab ->
                                    TabPosterView(
                                        tab = tab,
                                        isSelected = tab.id == activeTabId,
                                        cardWidth = cardWidth,
                                        cardHeight = cardHeight,
                                        previewBitmap = tabPreviews[tab.id],
                                        onClick = { onSelectTab(tab.id) },
                                        onClose = { onCloseTab(tab.id) },
                                        onTogglePin = { onTogglePinTab(tab.id) },
                                        modifier = Modifier.testTag("tab_poster_${tab.id}")
                                    )
                                }
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (availableGroups.isNotEmpty()) {
                                LazyRow(
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item {
                                        FilterChip(
                                            selected = selectedGroupFilter == null,
                                            onClick = { selectedGroupFilter = null },
                                            label = { Text("All (${activeList.size})", fontSize = 12.sp) }
                                        )
                                    }
                                    items(availableGroups, key = { it }) { group ->
                                        val count = activeList.count { it.groupName == group }
                                        FilterChip(
                                            selected = selectedGroupFilter == group,
                                            onClick = {
                                                selectedGroupFilter = if (selectedGroupFilter == group) null else group
                                            },
                                            label = { Text("$group ($count)", fontSize = 12.sp) },
                                            modifier = Modifier.testTag("tab_group_chip_$group")
                                        )
                                    }
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize().testTag("tab_grid_container"),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                gridItems(displayedTabs, key = { it.id }) { tab ->
                                    TabGridCard(
                                        tab = tab,
                                        isSelected = tab.id == activeTabId,
                                        previewBitmap = tabPreviews[tab.id],
                                        onClick = { onSelectTab(tab.id) },
                                        onClose = { onCloseTab(tab.id) },
                                        onEditGroup = { groupAssignTargetTab = tab },
                                        onTogglePin = { onTogglePinTab(tab.id) },
                                        onDuplicate = { onDuplicateTab(tab.id) }
                                    )
                                }
                            }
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
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isGridView) appTheme.primary.copy(alpha = 0.14f)
                                    else pillContainerBg
                                )
                                .border(
                                    1.dp,
                                    if (isGridView) appTheme.primary else pillContainerBorder,
                                    CircleShape
                                )
                                .clickable { isGridView = !isGridView }
                                .testTag("tab_view_mode_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Filled.ViewCarousel else Icons.Filled.GridView,
                                contentDescription = if (isGridView) "Switch to Carousel View" else "Switch to Grid View",
                                tint = if (isGridView) appTheme.primary else actionBtnTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }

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
                                val currentTab = activeList.firstOrNull { it.id == activeTabId }
                                DropdownMenuItem(
                                    text = { Text(if (showTabSearchBar) "Hide Tab Search" else "Search Open Tabs") },
                                    modifier = Modifier.testTag("tab_menu_search_tabs"),
                                    onClick = {
                                        showTabMenu = false
                                        val next = !showTabSearchBar
                                        showTabSearchBar = next
                                        if (!next) tabSearchQuery = ""
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Normal Tab") },
                                    onClick = { showTabMenu = false; onNewTab(false) }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Incognito Tab") },
                                    onClick = { showTabMenu = false; onNewTab(true) }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (currentTab?.isPinned == true) "Unpin Current Tab" else "Pin Current Tab") },
                                    onClick = { showTabMenu = false; onTogglePinTab(activeTabId) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate Current Tab") },
                                    onClick = { showTabMenu = false; onDuplicateTab(activeTabId) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Group Current Tab") },
                                    onClick = {
                                        showTabMenu = false
                                        groupAssignTargetTab = currentTab
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Recently Closed Tabs (${sortedClosedTabs.size})") },
                                    onClick = { showTabMenu = false; showClosedTabsList = true }
                                )
                                if (activeList.size > 1) {
                                    DropdownMenuItem(
                                        text = { Text("Close Other Tabs") },
                                        onClick = { showTabMenu = false; onCloseOtherTabs(activeTabId) }
                                    )
                                }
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

        groupAssignTargetTab?.let { target ->
            var draftGroupName by remember(target.id) { mutableStateOf(target.groupName ?: "") }
            val presetColors = listOf(0xFF6366F1L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFF3B82F6L)
            var selectedColorHex by remember(target.id) { mutableStateOf(target.groupColorHex ?: presetColors.first()) }
            AlertDialog(
                onDismissRequest = { groupAssignTargetTab = null },
                title = { Text("Tab Group") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = draftGroupName,
                            onValueChange = { draftGroupName = it },
                            label = { Text("Group Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("tab_group_name_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            presetColors.forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                        .border(
                                            width = if (selectedColorHex == hex) 2.5.dp else 1.dp,
                                            color = if (selectedColorHex == hex) appTheme.onSurface else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .clickable { selectedColorHex = hex }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onAssignTabGroup(target.id, draftGroupName.trim().ifBlank { null }, selectedColorHex)
                            groupAssignTargetTab = null
                        },
                        modifier = Modifier.testTag("tab_group_save_btn")
                    ) { Text("Save") }
                },
                dismissButton = {
                    Row {
                        if (!target.groupName.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    onAssignTabGroup(target.id, null, null)
                                    groupAssignTargetTab = null
                                }
                            ) { Text("Ungroup") }
                        }
                        TextButton(onClick = { groupAssignTargetTab = null }) { Text("Cancel") }
                    }
                }
            )
        }
    }
}

@Composable
private fun TabGridCard(
    tab: BrowserTab,
    isSelected: Boolean,
    previewBitmap: Bitmap?,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onEditGroup: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDuplicate: () -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("tab_grid_card_${tab.id}"),
        color = appTheme.surfaceVariant,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) appTheme.primary else appTheme.cardBorder
        )
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    FaviconImage(
                        url = faviconForUrl(tab.url),
                        contentDescription = null,
                        fallbackText = tab.title,
                        fallbackColor = Color.Transparent,
                        iconSize = 14.dp,
                        fallback = {
                            Icon(Icons.Filled.Language, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(14.dp))
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (tab.isHome || tab.url.isBlank()) "New Tab" else tab.title.ifBlank { domain },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(22.dp).testTag("tab_grid_pin_${tab.id}")) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = if (tab.isPinned) "Unpin Tab" else "Pin Tab",
                            tint = if (tab.isPinned) appTheme.primary else appTheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    IconButton(onClick = onDuplicate, modifier = Modifier.size(22.dp).testTag("tab_grid_duplicate_${tab.id}")) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Duplicate Tab",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    IconButton(onClick = onEditGroup, modifier = Modifier.size(22.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = "Set tab group",
                            tint = tab.groupColorHex?.let { Color(it) } ?: appTheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(22.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Tab", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(13.dp))
                    }
                }
            }
            if (!tab.groupName.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(tab.groupColorHex ?: 0xFF6366F1).copy(alpha = 0.16f),
                    modifier = Modifier.padding(top = 2.dp, bottom = 4.dp)
                ) {
                    Text(
                        text = tab.groupName,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(tab.groupColorHex ?: 0xFF6366F1),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }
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
    onTogglePin: () -> Unit = {},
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

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (tab.isPinned) appTheme.primary.copy(alpha = 0.16f) else appTheme.surface)
                                .clickable { onTogglePin() }
                                .testTag("tab_pin_${tab.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = if (tab.isPinned) "Unpin Tab" else "Pin Tab",
                                tint = if (tab.isPinned) appTheme.primary else appTheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp)
                            )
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
