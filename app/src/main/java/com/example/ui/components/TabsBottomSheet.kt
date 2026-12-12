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
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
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
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit = { _, _ -> },
    onGroupTabs: (sourceTabId: String, targetTabId: String) -> Unit = { _, _ -> },
    onTogglePinTab: (String) -> Unit = {},
    onDuplicateTab: (String) -> Unit = {},
    onCloseOtherTabs: (String) -> Unit = {},
    frozenTabIds: Set<String> = emptySet(),
    smartTabControlEnabled: Boolean = true,
    onToggleSmartTabControl: (Boolean) -> Unit = {},
    runningTabLimitEnabled: Boolean = false,
    onToggleRunningTabLimit: (Boolean) -> Unit = {},
    runningTabLimitCount: Int = 3,
    onRunningTabLimitCountChange: (Int) -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val hapticFeedback = LocalHapticFeedback.current
    val activeList = remember(isIncognitoMode, incognitoTabs, tabs) {
        (if (isIncognitoMode) incognitoTabs else tabs).distinctBy { it.id }
    }
    val listState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }
    var showClosedTabsList by remember { mutableStateOf(false) }
    var showTabSettingsPanel by remember { mutableStateOf(false) }
    var selectedGroupFilter by remember { mutableStateOf<String?>(null) }
    var groupAssignTargetTab by remember { mutableStateOf<BrowserTab?>(null) }
    var tabSearchQuery by remember { mutableStateOf("") }
    var showTabSearchBar by remember { mutableStateOf(false) }

    // Drag-to-reposition / drag-over-to-group state
    var draggedTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var hoverTargetTabId by remember { mutableStateOf<String?>(null) }
    var isGroupDropCandidate by remember { mutableStateOf(false) }
    val currentOnReorderTab by rememberUpdatedState(onReorderTab)
    val currentOnGroupTabs by rememberUpdatedState(onGroupTabs)

    val availableGroups = remember(activeList) {
        activeList.mapNotNull { it.groupName?.takeIf(String::isNotBlank) }.distinct()
    }
    LaunchedEffect(availableGroups) {
        if (selectedGroupFilter != null && selectedGroupFilter !in availableGroups) {
            selectedGroupFilter = null
        }
    }
    val displayedTabs = remember(activeList, selectedGroupFilter, tabSearchQuery) {
        val groupFiltered = if (selectedGroupFilter != null) {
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
    val currentDisplayedTabs by rememberUpdatedState(displayedTabs)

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
        when {
            showTabSettingsPanel -> showTabSettingsPanel = false
            showClosedTabsList -> showClosedTabsList = false
            else -> onDismiss()
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val spacing = 10.dp
        val baseSidePadding = 14.dp
        // Increase tab poster size by 20% over the previous 2.5-per-width baseline
        val basePosterWidth = ((maxWidth - (baseSidePadding + spacing * 2)) / 2.5f)
            .coerceIn(104.dp, 196.dp)
        val enlargedPosterWidth = (basePosterWidth * 1.2f)
            .coerceIn(124.dp, 236.dp)
        val isSearchBarVisible = showTabSearchBar || tabSearchQuery.isNotEmpty()
        val hasGroupChips = availableGroups.isNotEmpty()
        val chromeHeight = 80.dp +
            (if (isSearchBarVisible) 44.dp else 0.dp) +
            (if (hasGroupChips) 42.dp else 0.dp)
        val maxAllowedPanelHeight = (maxHeight * 0.80f).coerceAtLeast(320.dp)
        val maxCardHeight = (maxAllowedPanelHeight - chromeHeight).coerceAtLeast(180.dp)
        val rawCardHeight = enlargedPosterWidth * (16f / 9f)
        val cardHeight = rawCardHeight.coerceAtMost(maxCardHeight)
        val cardWidth = cardHeight * (9f / 16f)
        val panelHeight = cardHeight + chromeHeight
        val effectivePanelHeight = panelHeight

        // Center 1 or 2 posters; when 3+ tabs exist use baseSidePadding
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
                    when {
                        showTabSettingsPanel -> showTabSettingsPanel = false
                        showClosedTabsList -> showClosedTabsList = false
                        else -> onDismiss()
                    }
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

                if (hasGroupChips) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp),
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

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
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
                            userScrollEnabled = draggedTabId == null,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            contentPadding = PaddingValues(horizontal = horizontalContentPadding)
                        ) {
                            items(displayedTabs, key = { it.id }) { tab ->
                                val isBeingDragged = draggedTabId == tab.id
                                val isGroupTarget = isGroupDropCandidate && hoverTargetTabId == tab.id && draggedTabId != tab.id

                                TabPosterView(
                                    tab = tab,
                                    isSelected = tab.id == activeTabId,
                                    isFrozen = !tab.isHome && tab.url.isNotBlank() && tab.id in frozenTabIds,
                                    cardWidth = cardWidth,
                                    cardHeight = cardHeight,
                                    previewBitmap = tabPreviews[tab.id],
                                    isDragging = isBeingDragged,
                                    dragOffsetX = if (isBeingDragged) dragOffsetX else 0f,
                                    dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                    isGroupDropTarget = isGroupTarget,
                                    canCloseOthers = activeList.size > 1,
                                    isSearchBarVisible = showTabSearchBar,
                                    closedTabsCount = sortedClosedTabs.size,
                                    onClick = { onSelectTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                    onTogglePin = { onTogglePinTab(tab.id) },
                                    onDuplicate = { onDuplicateTab(tab.id) },
                                    onOpenGroupDialog = { groupAssignTargetTab = tab },
                                    onUngroup = { onAssignTabGroup(tab.id, null, null) },
                                    onCloseOthers = { onCloseOtherTabs(tab.id) },
                                    onNewNormalTab = { onNewTab(false) },
                                    onNewIncognitoTab = { onNewTab(true) },
                                    onToggleSearch = {
                                        val next = !showTabSearchBar
                                        showTabSearchBar = next
                                        if (!next) tabSearchQuery = ""
                                    },
                                    onOpenClosedTabs = {
                                        showTabSettingsPanel = false
                                        showClosedTabsList = true
                                    },
                                    onOpenTabSettings = {
                                        showClosedTabsList = false
                                        showTabSettingsPanel = true
                                    },
                                    onDragStart = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedTabId = tab.id
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        hoverTargetTabId = null
                                        isGroupDropCandidate = false
                                    },
                                    onDragDelta = { dx, dy ->
                                        val currentId = draggedTabId ?: return@TabPosterView
                                        dragOffsetX += dx
                                        dragOffsetY += dy

                                        val visibleItems = listState.layoutInfo.visibleItemsInfo
                                        val draggedInfo = visibleItems.firstOrNull { it.key == currentId }
                                            ?: return@TabPosterView
                                        val draggedCenterX = draggedInfo.offset + (draggedInfo.size / 2f) + dragOffsetX

                                        val hovered = visibleItems.firstOrNull { item ->
                                            item.key != currentId &&
                                                draggedCenterX >= item.offset &&
                                                draggedCenterX <= item.offset + item.size
                                        }

                                        if (hovered != null) {
                                            val hoveredId = hovered.key as? String
                                            if (hoveredId != null) {
                                                val relativePos = (draggedCenterX - hovered.offset) / hovered.size.toFloat()
                                                if (relativePos in 0.22f..0.78f) {
                                                    // Dropped/held directly over the other tab poster -> Group
                                                    hoverTargetTabId = hoveredId
                                                    isGroupDropCandidate = true
                                                } else {
                                                    // Moved past the outer left/right edge -> Reposition
                                                    isGroupDropCandidate = false
                                                    hoverTargetTabId = null
                                                    val currentTabs = currentDisplayedTabs
                                                    val fromIdx = currentTabs.indexOfFirst { it.id == currentId }
                                                    val toIdx = currentTabs.indexOfFirst { it.id == hoveredId }
                                                    if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                        val shift = hovered.offset - draggedInfo.offset
                                                        currentOnReorderTab(currentId, hoveredId)
                                                        dragOffsetX -= shift
                                                    }
                                                }
                                            }
                                        } else {
                                            hoverTargetTabId = null
                                            isGroupDropCandidate = false
                                        }
                                    },
                                    onDragEnd = {
                                        val src = draggedTabId
                                        val tgt = hoverTargetTabId
                                        val shouldGroup = isGroupDropCandidate && src != null && tgt != null && src != tgt
                                        draggedTabId = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        hoverTargetTabId = null
                                        isGroupDropCandidate = false
                                        if (shouldGroup && src != null && tgt != null) {
                                            currentOnGroupTabs(src, tgt)
                                        }
                                    },
                                    onDragCancel = {
                                        draggedTabId = null
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        hoverTargetTabId = null
                                        isGroupDropCandidate = false
                                    },
                                    modifier = Modifier
                                        .zIndex(if (isBeingDragged) 10f else 0f)
                                        .testTag("tab_poster_${tab.id}")
                                )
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
                                    .background(if (showTabSettingsPanel) appTheme.primary.copy(alpha = 0.14f) else pillContainerBg)
                                    .border(
                                        1.dp,
                                        if (showTabSettingsPanel) appTheme.primary else pillContainerBorder,
                                        CircleShape
                                    )
                                    .clickable { showTabMenu = true }
                                    .testTag("tab_menu_options_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Options",
                                    tint = if (showTabSettingsPanel) appTheme.primary else actionBtnTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            DropdownMenu(expanded = showTabMenu, onDismissRequest = { showTabMenu = false }) {
                                val currentTab = activeList.firstOrNull { it.id == activeTabId }
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tabs_settings_title)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_menu_settings"),
                                    onClick = {
                                        showTabMenu = false
                                        showClosedTabsList = false
                                        showTabSettingsPanel = true
                                    }
                                )
                                HorizontalDivider(color = panelBorderColor)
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
                                    onClick = {
                                        showTabMenu = false
                                        showTabSettingsPanel = false
                                        showClosedTabsList = true
                                    }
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
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120),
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

        // Tabs Settings overlay (Smart Tab Control & Running Tab 1-20)
        AnimatedVisibility(
            visible = showTabSettingsPanel,
            enter = appTheme.panelEnterTransition(160),
            exit = appTheme.panelExitTransition(120),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 64.dp)
        ) {
            val webTabsTotal = remember(tabs, incognitoTabs) {
                (tabs + incognitoTabs).count { !it.isHome && it.url.isNotBlank() }
            }
            val frozenCount = remember(tabs, incognitoTabs, frozenTabIds) {
                (tabs + incognitoTabs).count { !it.isHome && it.url.isNotBlank() && it.id in frozenTabIds }
            }
            val runningCount = (webTabsTotal - frozenCount).coerceAtLeast(0)
            val clampedRunningLimit = runningTabLimitCount.coerceIn(1, 20)

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = (maxHeight - 84.dp).coerceAtLeast(240.dp))
                    .testTag("tab_settings_panel"),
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Tune,
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.tabs_settings_title),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = appTheme.onSurface
                            )
                            if (webTabsTotal > 0) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = appTheme.surfaceVariant,
                                    border = BorderStroke(1.dp, panelBorderColor),
                                    modifier = Modifier.testTag("tab_settings_summary_pill")
                                ) {
                                    Text(
                                        text = "$runningCount active • $frozenCount frozen",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showTabSettingsPanel = false },
                            modifier = Modifier.size(48.dp).testTag("tab_settings_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close Tabs Settings",
                                tint = appTheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    HorizontalDivider(color = panelBorderColor)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Smart Tab Control
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = appTheme.cardBg,
                            border = BorderStroke(1.dp, appTheme.cardBorder),
                            modifier = Modifier.fillMaxWidth().testTag("smart_tab_control_card")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(appTheme.primary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Bolt,
                                                contentDescription = null,
                                                tint = appTheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = stringResource(R.string.tabs_smart_control_title),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = appTheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(R.string.tabs_smart_control_desc),
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                color = appTheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = smartTabControlEnabled,
                                        onCheckedChange = onToggleSmartTabControl,
                                        colors = SwitchDefaults.colors(checkedTrackColor = appTheme.primary),
                                        modifier = Modifier.testTag("toggle_smart_tab_control")
                                    )
                                }
                                Text(
                                    text = when {
                                        runningTabLimitEnabled -> "Running Tab limit ($clampedRunningLimit) is currently active."
                                        smartTabControlEnabled -> "On by default — automatically freezes older tabs when 10–50+ tabs are open."
                                        else -> "Off — background tabs stay in memory until closed."
                                    },
                                    fontSize = 11.sp,
                                    color = if (smartTabControlEnabled && !runningTabLimitEnabled) appTheme.primary else appTheme.onSurfaceVariant
                                )
                            }
                        }

                        // 2. Running Tab (1 to 20)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = appTheme.cardBg,
                            border = BorderStroke(1.dp, appTheme.cardBorder),
                            modifier = Modifier.fillMaxWidth().testTag("running_tab_card")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(appTheme.primary.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Tab,
                                                contentDescription = null,
                                                tint = appTheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Column {
                                            Text(
                                                text = stringResource(R.string.tabs_running_tab_title),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = appTheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(R.string.tabs_running_tab_desc),
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                color = appTheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = runningTabLimitEnabled,
                                        onCheckedChange = onToggleRunningTabLimit,
                                        colors = SwitchDefaults.colors(checkedTrackColor = appTheme.primary),
                                        modifier = Modifier.testTag("toggle_running_tab")
                                    )
                                }

                                HorizontalDivider(color = panelBorderColor)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Active tabs limit (1–20)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (runningTabLimitEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (runningTabLimitEnabled) appTheme.primary.copy(alpha = 0.14f) else appTheme.surfaceVariant,
                                        border = BorderStroke(
                                            1.dp,
                                            if (runningTabLimitEnabled) appTheme.primary.copy(alpha = 0.4f) else panelBorderColor
                                        ),
                                        modifier = Modifier.testTag("running_tab_status_pill")
                                    ) {
                                        Text(
                                            text = if (runningTabLimitEnabled) {
                                                "$clampedRunningLimit active"
                                            } else {
                                                "Off"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (runningTabLimitEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .alpha(if (runningTabLimitEnabled) 1f else 0.45f)
                                        .testTag("running_tab_number_grid"),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    (1..20).chunked(5).forEach { rowNumbers ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            rowNumbers.forEach { num ->
                                                val selected = runningTabLimitEnabled && clampedRunningLimit == num
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (selected) appTheme.primary.copy(alpha = 0.18f) else appTheme.surfaceVariant,
                                                    border = BorderStroke(
                                                        width = if (selected) 1.5.dp else 1.dp,
                                                        color = if (selected) appTheme.primary else panelBorderColor
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable(enabled = runningTabLimitEnabled) {
                                                            onRunningTabLimitCountChange(num)
                                                        }
                                                        .testTag("running_tab_count_$num")
                                                ) {
                                                    Box(
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = num.toString(),
                                                            fontSize = 13.sp,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            color = if (selected) appTheme.primary else appTheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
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
    isFrozen: Boolean = false,
    cardWidth: Dp,
    cardHeight: Dp,
    previewBitmap: Bitmap?,
    isDragging: Boolean = false,
    dragOffsetX: Float = 0f,
    dragOffsetY: Float = 0f,
    isGroupDropTarget: Boolean = false,
    canCloseOthers: Boolean = false,
    isSearchBarVisible: Boolean = false,
    closedTabsCount: Int = 0,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onOpenGroupDialog: () -> Unit = {},
    onUngroup: () -> Unit = {},
    onCloseOthers: () -> Unit = {},
    onNewNormalTab: () -> Unit = {},
    onNewIncognitoTab: () -> Unit = {},
    onToggleSearch: () -> Unit = {},
    onOpenClosedTabs: () -> Unit = {},
    onOpenTabSettings: () -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragDelta: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val coroutineScope = rememberCoroutineScope()
    val swipeOffsetY = remember { Animatable(0f) }
    var isDismissed by remember { mutableStateOf(false) }
    var showPosterMenu by remember { mutableStateOf(false) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    if (isDismissed) return

    val faviconUrl = faviconForUrl(tab.url)
    val cardShape = RoundedCornerShape(14.dp)
    val verticalInset = cardHeight * 0.04f

    val borderColor = when {
        isGroupDropTarget -> appTheme.primary
        isDragging -> appTheme.primary
        isSelected -> appTheme.primary
        else -> appTheme.cardBorder
    }
    val borderWidth = when {
        isGroupDropTarget -> 3.dp
        isDragging -> 2.5.dp
        isSelected -> 2.dp
        else -> 1.dp
    }

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .aspectRatio(9f / 16f)
            .graphicsLayer {
                translationX = dragOffsetX
                translationY = if (isDragging) dragOffsetY else swipeOffsetY.value
                val scale = if (isDragging) 1.06f else if (isGroupDropTarget) 0.96f else 1f
                scaleX = scale
                scaleY = scale
                alpha = if (isDragging) 0.94f else 1f
            }
            .pointerInput(tab.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { currentOnDragStart() },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        currentOnDragDelta(dragAmount.x, dragAmount.y)
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragCancel() }
                )
            }
            .pointerInput(tab.id, isDragging) {
                if (!isDragging) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            coroutineScope.launch {
                                if (swipeOffsetY.value < -80f) {
                                    if (!appTheme.isAnimationEnabled) {
                                        swipeOffsetY.snapTo(-400f)
                                    } else {
                                        swipeOffsetY.animateTo(
                                            -400f,
                                            appTheme.motionSpec(baseMs = 140, dampingRatio = 0.78f, baseStiffness = 520f)
                                        )
                                    }
                                    isDismissed = true
                                    onClose()
                                } else {
                                    if (!appTheme.isAnimationEnabled) {
                                        swipeOffsetY.snapTo(0f)
                                    } else {
                                        swipeOffsetY.animateTo(
                                            0f,
                                            appTheme.motionSpec(baseMs = 150, dampingRatio = 0.62f, baseStiffness = 480f)
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                if (!appTheme.isAnimationEnabled) {
                                    swipeOffsetY.snapTo(0f)
                                } else {
                                    swipeOffsetY.animateTo(
                                        0f,
                                        appTheme.motionSpec(baseMs = 150, dampingRatio = 0.62f, baseStiffness = 480f)
                                    )
                                }
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount < 0 || swipeOffsetY.value < 0) {
                                coroutineScope.launch { swipeOffsetY.snapTo(swipeOffsetY.value + dragAmount) }
                            }
                        }
                    )
                }
            }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = verticalInset, bottom = verticalInset)
                .clip(cardShape)
                .clickable(enabled = !isDragging, onClick = onClick)
                .testTag("tab_poster_card_${tab.id}"),
            color = appTheme.surfaceVariant,
            shape = cardShape,
            border = BorderStroke(width = borderWidth, color = borderColor),
            shadowElevation = if (isDragging) 8.dp else 0.dp,
            tonalElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(6.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            FaviconImage(
                                url = faviconUrl,
                                contentDescription = "${tab.title} Icon",
                                fallbackText = tab.title,
                                fallbackColor = Color.Transparent,
                                iconSize = 15.dp,
                                modifier = Modifier.clip(RoundedCornerShape(4.dp)),
                                fallback = {
                                    Icon(
                                        Icons.Filled.Language,
                                        contentDescription = null,
                                        tint = appTheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            if (tab.isPinned) {
                                Icon(
                                    imageVector = Icons.Filled.PushPin,
                                    contentDescription = "Pinned",
                                    tint = appTheme.primary,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                            }
                            val displayName = if (tab.isHome || tab.url.isBlank()) "New Tab" else extractDomain(tab.url).ifBlank { tab.title }
                            Text(
                                text = displayName,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box {
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(appTheme.surface)
                                    .clickable { showPosterMenu = true }
                                    .testTag("tab_poster_menu_${tab.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = "Tab options",
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            DropdownMenu(
                                expanded = showPosterMenu,
                                onDismissRequest = { showPosterMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.tabs_settings_title)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Tune,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_poster_menu_settings_${tab.id}"),
                                    onClick = {
                                        showPosterMenu = false
                                        onOpenTabSettings()
                                    }
                                )
                                HorizontalDivider(color = appTheme.cardBorder)
                                DropdownMenuItem(
                                    text = { Text(if (tab.isPinned) "Unpin Tab" else "Pin Tab") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.PushPin,
                                            contentDescription = null,
                                            tint = if (tab.isPinned) appTheme.primary else appTheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_poster_menu_pin_${tab.id}"),
                                    onClick = {
                                        showPosterMenu = false
                                        onTogglePin()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Duplicate Tab") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showPosterMenu = false
                                        onDuplicate()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (tab.groupName.isNullOrBlank()) "Add to Tab Group" else "Edit Tab Group") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = tab.groupColorHex?.let { Color(it) } ?: appTheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showPosterMenu = false
                                        onOpenGroupDialog()
                                    }
                                )
                                if (!tab.groupName.isNullOrBlank()) {
                                    DropdownMenuItem(
                                        text = { Text("Remove from Group") },
                                        onClick = {
                                            showPosterMenu = false
                                            onUngroup()
                                        }
                                    )
                                }
                                HorizontalDivider(color = appTheme.cardBorder)
                                DropdownMenuItem(
                                    text = { Text(if (isSearchBarVisible) "Hide Tab Search" else "Search Open Tabs") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showPosterMenu = false
                                        onToggleSearch()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Normal Tab") },
                                    onClick = {
                                        showPosterMenu = false
                                        onNewNormalTab()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("New Incognito Tab") },
                                    onClick = {
                                        showPosterMenu = false
                                        onNewIncognitoTab()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Recently Closed ($closedTabsCount)") },
                                    onClick = {
                                        showPosterMenu = false
                                        onOpenClosedTabs()
                                    }
                                )
                                HorizontalDivider(color = appTheme.cardBorder)
                                if (canCloseOthers) {
                                    DropdownMenuItem(
                                        text = { Text("Close Other Tabs") },
                                        onClick = {
                                            showPosterMenu = false
                                            onCloseOthers()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Close Tab", color = Color(0xFFEF4444)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_poster_menu_close_${tab.id}"),
                                    onClick = {
                                        showPosterMenu = false
                                        coroutineScope.launch {
                                            if (!appTheme.isAnimationEnabled) {
                                                swipeOffsetY.snapTo(-400f)
                                            } else {
                                                swipeOffsetY.animateTo(
                                                    -400f,
                                                    appTheme.motionSpec(baseMs = 140, dampingRatio = 0.78f, baseStiffness = 520f)
                                                )
                                            }
                                            isDismissed = true
                                            onClose()
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (!tab.groupName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = Color(tab.groupColorHex ?: 0xFF6366F1).copy(alpha = 0.16f),
                            modifier = Modifier
                                .padding(start = 4.dp, bottom = 3.dp)
                                .testTag("tab_poster_group_badge_${tab.id}")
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
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        if (tab.isHome || tab.url.isBlank()) {
                            HomeScreenPreview()
                        } else {
                            WebsitePreview(tab = tab, previewBitmap = previewBitmap, isFrozen = isFrozen)
                        }
                    }
                }

                if (isGroupDropTarget) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(appTheme.primary.copy(alpha = 0.18f))
                            .testTag("tab_group_drop_overlay_${tab.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = appTheme.primary
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Drop to group",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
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
    previewBitmap: Bitmap? = null,
    isFrozen: Boolean = false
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(appTheme.surface)
            .testTag("tab_preview_page_${tab.id}")
    ) {
        if (imageBitmap != null) {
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
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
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
        if (isFrozen) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .testTag("tab_frozen_badge_${tab.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AcUnit,
                        contentDescription = "Frozen tab",
                        tint = Color(0xFF93C5FD),
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "Frozen",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
