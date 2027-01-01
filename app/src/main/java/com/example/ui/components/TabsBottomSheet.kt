package com.example.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.example.model.MAX_TABS_PER_GROUP
import com.example.model.TabMenuEntry
import com.example.model.buildTabMenuEntries
import com.example.ui.theme.LocalAppTheme
import com.example.webview.SystemWebViewEngine
import kotlinx.coroutines.launch

internal enum class DragHoverZone {
    LEFT_20,
    CENTER_60,
    RIGHT_20
}

internal const val DEFAULT_DRAG_EDGE_ZONE_RATIO = 0.30f
internal const val TAB_DRAG_EDGE_ZONE_RATIO = 0.35f

internal fun resolveDirectionalDragHoverZone(
    relativePos: Float,
    isHoveredOnLeft: Boolean,
    isHoveredOnRight: Boolean,
    allowCenterGrouping: Boolean,
    edgeZoneRatio: Float = DEFAULT_DRAG_EDGE_ZONE_RATIO
): DragHoverZone? {
    val pos = relativePos.coerceIn(0f, 1f)
    val leftBoundary = edgeZoneRatio.coerceIn(0f, 0.5f)
    val rightBoundary = 1f - leftBoundary
    return when {
        pos < leftBoundary -> if (isHoveredOnRight) null else DragHoverZone.LEFT_20
        pos > rightBoundary -> if (isHoveredOnLeft) null else DragHoverZone.RIGHT_20
        allowCenterGrouping -> DragHoverZone.CENTER_60
        isHoveredOnLeft -> DragHoverZone.LEFT_20
        isHoveredOnRight -> DragHoverZone.RIGHT_20
        pos < 0.5f -> DragHoverZone.LEFT_20
        else -> DragHoverZone.RIGHT_20
    }
}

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
    showTabPreviews: Boolean = true,
    closedTabs: List<ClosedTabEntry> = emptyList(),
    onReopenClosedTab: (String) -> Unit = {},
    onClearClosedTabs: () -> Unit = {},
    onAssignTabGroup: (tabId: String, groupName: String?, groupColorHex: Long?) -> Unit = { _, _, _ -> },
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit = { _, _ -> },
    onGroupTabs: (sourceTabId: String, targetTabId: String) -> Unit = { _, _ -> },
    onTogglePinTab: (String) -> Unit = {},
    onDuplicateTab: (String) -> Unit = {},
    onCloseOtherTabs: (String) -> Unit = {},
    onCloseAllTabs: () -> Unit = {},
    onReorderTabEntry: ((sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit)? = null,
    onGroupTabEntries: ((sourceKey: String, targetKey: String) -> Unit)? = null,
    onRenameTabGroup: (oldName: String, newName: String, colorHex: Long?) -> Unit = { _, _, _ -> },
    onUngroupTabGroup: (groupName: String) -> Unit = {},
    onCloseTabGroup: (groupName: String) -> Unit = {},
    frozenTabIds: Set<String> = emptySet(),
    stoppedTabIds: Set<String> = emptySet(),
    smartTabControlEnabled: Boolean = true,
    onToggleSmartTabControl: (Boolean) -> Unit = {},
    runningTabLimitEnabled: Boolean = false,
    onToggleRunningTabLimit: (Boolean) -> Unit = {},
    runningTabLimitCount: Int = 3,
    onRunningTabLimitCountChange: (Int) -> Unit = {},
    tabGroupingEnabled: Boolean = true,
    onFreezeTab: (String) -> Unit = {},
    onUnfreezeTab: (String) -> Unit = {},
    onFreezeTabsMenuAction: () -> Unit = {},
    onToggleTabBackgroundPlay: (String) -> Unit = {},
    playingMediaTabIds: Set<String> = emptySet(),
    backgroundMediaPlaybackEnabled: Boolean = true,
    onToggleTabPlayPause: (String) -> Unit = {}
) {
    val appTheme = LocalAppTheme.current
    val hapticFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current

    val activeList = remember(isIncognitoMode, incognitoTabs, tabs) {
        (if (isIncognitoMode) incognitoTabs else tabs).distinctBy { it.id }
    }
    val mainEntries = remember(activeList) { buildTabMenuEntries(activeList) }

    var openedGroupName by remember { mutableStateOf<String?>(null) }
    val openedFolder = remember(mainEntries, openedGroupName) {
        openedGroupName?.let { targetName ->
            mainEntries.filterIsInstance<TabMenuEntry.GroupFolder>()
                .firstOrNull { it.groupName == targetName }
        }
    }

    LaunchedEffect(openedGroupName, openedFolder) {
        if (openedGroupName != null && openedFolder == null) {
            openedGroupName = null
        }
    }

    val listState = rememberLazyListState()
    val folderListState = rememberLazyListState()
    var showTabMenu by remember { mutableStateOf(false) }
    var showClosedTabsList by remember { mutableStateOf(false) }
    var renamingFolder by remember { mutableStateOf<TabMenuEntry.GroupFolder?>(null) }

    // Drag-to-reposition (30% left/right) & drag-to-group (40% center) state
    var draggedKey by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var hoverTargetKey by remember { mutableStateOf<String?>(null) }
    var hoverZone by remember { mutableStateOf<DragHoverZone?>(null) }

    val currentOnReorderTab by rememberUpdatedState(onReorderTab)
    val currentOnGroupTabs by rememberUpdatedState(onGroupTabs)
    val currentOnReorderTabEntry by rememberUpdatedState(onReorderTabEntry)
    val currentOnGroupTabEntries by rememberUpdatedState(onGroupTabEntries)
    val currentOpenedFolder by rememberUpdatedState(openedFolder)
    val currentMainEntries by rememberUpdatedState(mainEntries)
    val currentTabGroupingEnabled by rememberUpdatedState(tabGroupingEnabled)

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

    var hasCenteredMainInitially by remember(isIncognitoMode) { mutableStateOf(false) }
    var hasCenteredFolderInitially by remember(openedGroupName) { mutableStateOf(false) }
    var lastMovedMainKey by remember { mutableStateOf<String?>(null) }
    var lastMovedFolderKey by remember { mutableStateOf<String?>(null) }
    var suppressMainAutoScroll by remember { mutableStateOf(false) }
    var suppressFolderAutoScroll by remember { mutableStateOf(false) }

    BackHandler {
        when {
            renamingFolder != null -> renamingFolder = null
            showClosedTabsList -> showClosedTabsList = false
            openedGroupName != null -> openedGroupName = null
            else -> onDismiss()
        }
    }

    fun clearDragState() {
        draggedKey = null
        dragOffsetX = 0f
        dragOffsetY = 0f
        hoverTargetKey = null
        hoverZone = null
    }

    fun entryTabCount(key: String): Int {
        val entry = currentMainEntries.firstOrNull { it.key == key } ?: return 1
        return when (entry) {
            is TabMenuEntry.SingleTab -> 1
            is TabMenuEntry.GroupFolder -> entry.tabs.size
        }
    }

    fun canGroupPair(sourceKey: String, targetKey: String): Boolean {
        if (!currentTabGroupingEnabled) return false
        if (currentOpenedFolder != null || sourceKey == targetKey) return false
        return entryTabCount(sourceKey) + entryTabCount(targetKey) <= MAX_TABS_PER_GROUP
    }

    fun handleReorder(sourceKey: String, targetKey: String, placeAfter: Boolean) {
        val handler = currentOnReorderTabEntry
        if (handler != null) {
            handler(sourceKey, targetKey, placeAfter)
        } else if (sourceKey.startsWith("tab:") && targetKey.startsWith("tab:")) {
            currentOnReorderTab(sourceKey.removePrefix("tab:"), targetKey.removePrefix("tab:"))
        }
    }

    fun handleGroup(sourceKey: String, targetKey: String) {
        if (!canGroupPair(sourceKey, targetKey)) return
        val handler = currentOnGroupTabEntries
        if (handler != null) {
            handler(sourceKey, targetKey)
        } else if (sourceKey.startsWith("tab:") && targetKey.startsWith("tab:")) {
            currentOnGroupTabs(sourceKey.removePrefix("tab:"), targetKey.removePrefix("tab:"))
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val spacing = 10.dp
        val baseSidePadding = 14.dp
        val basePosterWidth = ((maxWidth - (baseSidePadding + spacing * 2)) / 2.5f)
            .coerceIn(104.dp, 196.dp)
        val enlargedPosterWidth = (basePosterWidth * 1.2f)
            .coerceIn(124.dp, 236.dp)
        val folderBarHeight = if (openedFolder != null) 44.dp else 0.dp
        val chromeHeight = 80.dp + folderBarHeight
        val maxAllowedPanelHeight = (maxHeight * 0.80f).coerceAtLeast(320.dp)
        val maxCardHeight = (maxAllowedPanelHeight - chromeHeight).coerceAtLeast(180.dp)
        val rawCardHeight = enlargedPosterWidth * (16f / 9f)
        val cardHeight = rawCardHeight.coerceAtMost(maxCardHeight)
        val cardWidth = cardHeight * (9f / 16f)
        val panelHeight = cardHeight + chromeHeight

        val horizontalContentPadding = ((maxWidth - cardWidth) / 2f).coerceAtLeast(baseSidePadding)
        val viewportWidthPx = with(density) { maxWidth.toPx() }
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val horizontalPaddingPx = with(density) { horizontalContentPadding.toPx() }
        val centerScrollOffsetPx = (horizontalPaddingPx - (viewportWidthPx - cardWidthPx) / 2f).toInt()

        val mainEntryKeys = remember(mainEntries) { mainEntries.map { it.key } }
        LaunchedEffect(activeTabId, isIncognitoMode, mainEntryKeys, openedGroupName, centerScrollOffsetPx, lastMovedMainKey) {
            if (openedGroupName != null) return@LaunchedEffect
            val movedIdx = lastMovedMainKey?.let { key -> mainEntryKeys.indexOf(key) } ?: -1
            if (movedIdx >= 0) {
                lastMovedMainKey = null
                suppressMainAutoScroll = false
                runCatching {
                    if (appTheme.isAnimationEnabled) {
                        listState.animateScrollToItem(movedIdx, centerScrollOffsetPx)
                    } else {
                        listState.scrollToItem(movedIdx, centerScrollOffsetPx)
                    }
                }
                return@LaunchedEffect
            }
            if (hasCenteredMainInitially || suppressMainAutoScroll) {
                return@LaunchedEffect
            }
            val selectedIndex = mainEntries.indexOfFirst { entry ->
                when (entry) {
                    is TabMenuEntry.SingleTab -> entry.tab.id == activeTabId
                    is TabMenuEntry.GroupFolder -> entry.tabs.any { it.id == activeTabId }
                }
            }
            if (selectedIndex >= 0) {
                runCatching {
                    listState.scrollToItem(selectedIndex, centerScrollOffsetPx)
                    hasCenteredMainInitially = true
                }
            }
        }

        val folderTabIds = remember(openedFolder) { openedFolder?.tabs?.map { "tab:${it.id}" }.orEmpty() }
        LaunchedEffect(openedGroupName, activeTabId, folderTabIds, centerScrollOffsetPx, lastMovedFolderKey) {
            val folder = openedFolder ?: return@LaunchedEffect
            val movedIdx = lastMovedFolderKey?.let { key -> folderTabIds.indexOf(key) } ?: -1
            if (movedIdx >= 0) {
                lastMovedFolderKey = null
                suppressFolderAutoScroll = false
                runCatching {
                    if (appTheme.isAnimationEnabled) {
                        folderListState.animateScrollToItem(movedIdx, centerScrollOffsetPx)
                    } else {
                        folderListState.scrollToItem(movedIdx, centerScrollOffsetPx)
                    }
                }
                return@LaunchedEffect
            }
            if (hasCenteredFolderInitially || suppressFolderAutoScroll) {
                return@LaunchedEffect
            }
            val selectedIdx = folder.tabs.indexOfFirst { it.id == activeTabId }
                .takeIf { it >= 0 }
                ?: if (folder.tabs.isNotEmpty()) 0 else -1
            if (selectedIdx >= 0) {
                runCatching {
                    folderListState.scrollToItem(selectedIdx, centerScrollOffsetPx)
                    hasCenteredFolderInitially = true
                }
            }
        }

        val slotStepPx = with(density) { (cardWidth + spacing).toPx() }
        val spacingPx = with(density) { spacing.toPx() }
        val activeOrderedKeys = remember(openedFolder, mainEntries) {
            if (openedFolder != null) {
                openedFolder.tabs.map { "tab:${it.id}" }
            } else {
                mainEntries.map { it.key }
            }
        }
        val activeSlotCenters = remember(activeOrderedKeys.size, slotStepPx) {
            List(activeOrderedKeys.size) { idx ->
                androidx.compose.ui.geometry.Offset(idx * slotStepPx, 0f)
            }
        }
        val draggedIndex = draggedKey?.let { activeOrderedKeys.indexOf(it) } ?: -1
        val previewInsertIndex = run {
            val tgt = hoverTargetKey ?: return@run null
            val zone = hoverZone ?: return@run null
            if (zone != DragHoverZone.LEFT_20 && zone != DragHoverZone.RIGHT_20) return@run null
            computeReorderInsertionIndex(
                fromIndex = draggedIndex,
                targetIndex = activeOrderedKeys.indexOf(tgt),
                placeAfter = zone == DragHoverZone.RIGHT_20,
                itemCount = activeOrderedKeys.size
            )
        }

        fun updateDragHover(
            currentKey: String,
            dx: Float,
            dy: Float,
            activeListState: androidx.compose.foundation.lazy.LazyListState,
            allowCenterGrouping: Boolean
        ) {
            dragOffsetX += dx
            dragOffsetY += dy

            val visibleItems = activeListState.layoutInfo.visibleItemsInfo
            val draggedInfo = visibleItems.firstOrNull { it.key == currentKey } ?: return
            val draggedCenterX = draggedInfo.offset + (draggedInfo.size / 2f) + dragOffsetX

            val halfGap = spacingPx * 0.5f
            val otherItems = visibleItems.filter { it.key != currentKey }
            val hovered = otherItems.firstOrNull { item ->
                draggedCenterX >= item.offset - halfGap &&
                    draggedCenterX <= item.offset + item.size + halfGap
            }

            if (hovered != null) {
                val hoveredKey = hovered.key as? String ?: return
                val relativePos = ((draggedCenterX - hovered.offset) / hovered.size.toFloat()).coerceIn(0f, 1f)
                var nextZone = resolveDirectionalDragHoverZone(
                    relativePos = relativePos,
                    isHoveredOnLeft = hovered.offset < draggedInfo.offset,
                    isHoveredOnRight = hovered.offset > draggedInfo.offset,
                    allowCenterGrouping = allowCenterGrouping,
                    edgeZoneRatio = TAB_DRAG_EDGE_ZONE_RATIO
                )
                if (nextZone == null) {
                    // Keep the open gap steady when crossing onto the inner edge of a non-adjacent tab card.
                    val inferredZone = if (relativePos < 0.5f) DragHoverZone.LEFT_20 else DragHoverZone.RIGHT_20
                    val wouldMove = computeReorderInsertionIndex(
                        fromIndex = activeOrderedKeys.indexOf(currentKey),
                        targetIndex = activeOrderedKeys.indexOf(hoveredKey),
                        placeAfter = inferredZone == DragHoverZone.RIGHT_20,
                        itemCount = activeOrderedKeys.size
                    ) != null
                    if (wouldMove) {
                        nextZone = inferredZone
                    }
                }
                if (nextZone != null) {
                    hoverTargetKey = hoveredKey
                    hoverZone = nextZone
                } else {
                    hoverTargetKey = null
                    hoverZone = null
                }
            } else {
                val firstOther = otherItems.minByOrNull { it.offset }
                val lastOther = otherItems.maxByOrNull { it.offset + it.size }
                when {
                    firstOther != null &&
                        draggedCenterX < firstOther.offset - halfGap &&
                        firstOther.offset < draggedInfo.offset -> {
                        hoverTargetKey = firstOther.key as? String
                        hoverZone = DragHoverZone.LEFT_20
                    }
                    lastOther != null &&
                        draggedCenterX > lastOther.offset + lastOther.size + halfGap &&
                        lastOther.offset > draggedInfo.offset -> {
                        hoverTargetKey = lastOther.key as? String
                        hoverZone = DragHoverZone.RIGHT_20
                    }
                    else -> {
                        hoverTargetKey = null
                        hoverZone = null
                    }
                }
            }
        }

        fun finishDrag(allowCenterGrouping: Boolean) {
            val src = draggedKey
            val tgt = hoverTargetKey
            val zone = hoverZone
            clearDragState()
            if (src != null && tgt != null && src != tgt && zone != null) {
                when (zone) {
                    DragHoverZone.LEFT_20 -> {
                        if (openedFolder != null) lastMovedFolderKey = src else lastMovedMainKey = src
                        handleReorder(src, tgt, placeAfter = false)
                    }
                    DragHoverZone.RIGHT_20 -> {
                        if (openedFolder != null) lastMovedFolderKey = src else lastMovedMainKey = src
                        handleReorder(src, tgt, placeAfter = true)
                    }
                    DragHoverZone.CENTER_60 -> if (allowCenterGrouping) handleGroup(src, tgt)
                }
            }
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
                        showClosedTabsList -> showClosedTabsList = false
                        openedGroupName != null -> openedGroupName = null
                        else -> onDismiss()
                    }
                }
        )

        val panelShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        val gradientMenuBrush = appTheme.uiGradientMenuBrush
        val useTransparentPanel = appTheme.allowBlur || gradientMenuBrush != null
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
            color = if (useTransparentPanel) Color.Transparent else panelBgColor,
            shape = panelShape,
            border = if (useTransparentPanel) null else BorderStroke(1.dp, panelBorderColor),
            tonalElevation = 0.dp,
            shadowElevation = 0.dp
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (appTheme.allowBlur) {
                    val frostedMenuBrush = appTheme.uiGradientFrostedMenuBrush(enabled = true, alphaFactor = 0.55f)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(panelShape)
                            .browsonBackdropBlur(enabled = true, radius = 18.dp)
                            .then(
                                if (frostedMenuBrush != null) {
                                    Modifier.background(frostedMenuBrush)
                                } else {
                                    Modifier.background(panelBgColor.frostedSurface(enabled = true, alphaFactor = 0.55f))
                                }
                            )
                    )
                } else if (gradientMenuBrush != null) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(panelShape)
                            .background(gradientMenuBrush)
                    )
                }
                if (isIncognitoMode) {
                    IncognitoLogoWatermark(
                        color = incognitoSheetWatermarkColor(isDark = appTheme.isDark),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 12.dp, horizontal = 24.dp)
                            .testTag("tabs_menu_incognito_watermark")
                    )
                }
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

                if (openedFolder != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .padding(horizontal = 8.dp)
                            .testTag("tab_folder_header_${openedFolder.groupName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = 48.dp, height = 42.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        clearDragState()
                                        openedGroupName = null
                                    }
                                    .testTag("tab_folder_back_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to all tabs",
                                    tint = appTheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = Color(openedFolder.colorHex),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = openedFolder.groupName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = appTheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { renamingFolder = openedFolder }
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = Color(openedFolder.colorHex).copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${openedFolder.tabs.size}/$MAX_TABS_PER_GROUP",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(openedFolder.colorHex),
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .bouncyClickable(pressedScale = 0.86f) { renamingFolder = openedFolder }
                                    .testTag("tab_folder_rename_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = stringResource(R.string.tab_group_rename),
                                    tint = appTheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            BouncyTextButton(
                                onClick = {
                                    val name = openedFolder.groupName
                                    openedGroupName = null
                                    onUngroupTabGroup(name)
                                },
                                modifier = Modifier.testTag("tab_folder_ungroup_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.tab_group_ungroup),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.primary
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (openedFolder != null) {
                        LazyRow(
                            state = folderListState,
                            userScrollEnabled = draggedKey == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tab_folder_tabs_row_${openedFolder.groupName}"),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            contentPadding = PaddingValues(horizontal = horizontalContentPadding)
                        ) {
                            items(openedFolder.tabs, key = { "tab:${it.id}" }) { tab ->
                                val itemKey = "tab:${tab.id}"
                                val isBeingDragged = draggedKey == itemKey
                                val myIndex = activeOrderedKeys.indexOf(itemKey)
                                val isDropSpaceSlot = previewInsertIndex != null && myIndex == previewInsertIndex
                                val targetShiftX = if (!isBeingDragged && previewInsertIndex != null && draggedIndex != -1) {
                                    computeDisplacedSlotOffset(
                                        itemIndex = myIndex,
                                        fromIndex = draggedIndex,
                                        toIndex = previewInsertIndex,
                                        slotCenters = activeSlotCenters
                                    ).x
                                } else {
                                    0f
                                }
                                val animatedShiftX by animateFloatAsState(
                                    targetValue = targetShiftX,
                                    animationSpec = appTheme.motionSpec(
                                        baseMs = 180,
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        baseStiffness = 460f
                                    ),
                                    label = "folder_tab_shift"
                                )

                                TabPosterView(
                                    tab = tab,
                                    isSelected = tab.id == activeTabId,
                                    isFrozen = !tab.isHome && tab.url.isNotBlank() && tab.id in frozenTabIds,
                                    isStopped = !tab.isHome && tab.url.isNotBlank() && tab.id in stoppedTabIds,
                                    isInGroupFolder = true,
                                    isMediaPlaying = tab.id in playingMediaTabIds,
                                    showCenterPlayPause = !tab.isHome && tab.id in playingMediaTabIds,
                                    cardWidth = cardWidth,
                                    cardHeight = cardHeight,
                                    previewBitmap = tabPreviews[tab.id],
                                    showTabPreviews = showTabPreviews,
                                    isDragging = isBeingDragged,
                                    dragOffsetX = if (isBeingDragged) dragOffsetX else animatedShiftX,
                                    dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                    isGroupDropTarget = false,
                                    canGroupDrop = false,
                                    groupDropHint = "",
                                    dropSpaceEdge = null,
                                    showDropSpacePlaceholder = isDropSpaceSlot,
                                    onClick = { onSelectTab(tab.id) },
                                    onClose = {
                                        suppressFolderAutoScroll = true
                                        suppressMainAutoScroll = true
                                        onCloseTab(tab.id)
                                    },
                                    onTogglePin = { onTogglePinTab(tab.id) },
                                    onDuplicate = { onDuplicateTab(tab.id) },
                                    onUngroup = { onAssignTabGroup(tab.id, null, null) },
                                    onToggleFreeze = {
                                        if (tab.id in frozenTabIds) onUnfreezeTab(tab.id) else onFreezeTab(tab.id)
                                    },
                                    onToggleBackgroundPlay = { onToggleTabBackgroundPlay(tab.id) },
                                    onTogglePlayPause = { onToggleTabPlayPause(tab.id) },
                                    onDragStart = {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedKey = itemKey
                                        dragOffsetX = 0f
                                        dragOffsetY = 0f
                                        hoverTargetKey = null
                                        hoverZone = null
                                    },
                                    onDragDelta = { dx, dy ->
                                        val activeKey = draggedKey ?: return@TabPosterView
                                        updateDragHover(
                                            currentKey = activeKey,
                                            dx = dx,
                                            dy = dy,
                                            activeListState = folderListState,
                                            allowCenterGrouping = false
                                        )
                                    },
                                    onDragEnd = { finishDrag(allowCenterGrouping = false) },
                                    onDragCancel = { clearDragState() },
                                    modifier = Modifier
                                        .zIndex(if (isBeingDragged) 10f else 0f)
                                        .testTag("tab_poster_${tab.id}")
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            state = listState,
                            userScrollEnabled = draggedKey == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tabs_main_row"),
                            horizontalArrangement = Arrangement.spacedBy(spacing),
                            contentPadding = PaddingValues(horizontal = horizontalContentPadding)
                        ) {
                            items(mainEntries, key = { it.key }) { entry ->
                                val itemKey = entry.key
                                val isBeingDragged = draggedKey == itemKey
                                val isHoverTarget = !isBeingDragged && hoverTargetKey == itemKey
                                val isGroupTarget = isHoverTarget && hoverZone == DragHoverZone.CENTER_60
                                val canDropGroup = isGroupTarget && draggedKey?.let { canGroupPair(it, itemKey) } == true
                                val myIndex = activeOrderedKeys.indexOf(itemKey)
                                val isDropSpaceSlot = previewInsertIndex != null && myIndex == previewInsertIndex
                                val targetShiftX = if (!isBeingDragged && previewInsertIndex != null && draggedIndex != -1) {
                                    computeDisplacedSlotOffset(
                                        itemIndex = myIndex,
                                        fromIndex = draggedIndex,
                                        toIndex = previewInsertIndex,
                                        slotCenters = activeSlotCenters
                                    ).x
                                } else {
                                    0f
                                }
                                val animatedShiftX by animateFloatAsState(
                                    targetValue = targetShiftX,
                                    animationSpec = appTheme.motionSpec(
                                        baseMs = 180,
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        baseStiffness = 460f
                                    ),
                                    label = "main_tab_shift"
                                )

                                when (entry) {
                                    is TabMenuEntry.SingleTab -> {
                                        val tab = entry.tab
                                        val dropHint = if (!canDropGroup) {
                                            stringResource(R.string.tab_group_full_hint)
                                        } else {
                                            stringResource(R.string.tab_group_drop_hint)
                                        }
                                        TabPosterView(
                                            tab = tab,
                                            isSelected = tab.id == activeTabId,
                                            isFrozen = !tab.isHome && tab.url.isNotBlank() && tab.id in frozenTabIds,
                                            isStopped = !tab.isHome && tab.url.isNotBlank() && tab.id in stoppedTabIds,
                                            isMediaPlaying = tab.id in playingMediaTabIds,
                                            showCenterPlayPause = !tab.isHome && tab.id in playingMediaTabIds,
                                            cardWidth = cardWidth,
                                            cardHeight = cardHeight,
                                            previewBitmap = tabPreviews[tab.id],
                                            showTabPreviews = showTabPreviews,
                                            isDragging = isBeingDragged,
                                            dragOffsetX = if (isBeingDragged) dragOffsetX else animatedShiftX,
                                            dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                            isGroupDropTarget = isGroupTarget,
                                            canGroupDrop = canDropGroup,
                                            groupDropHint = dropHint,
                                            dropSpaceEdge = null,
                                            showDropSpacePlaceholder = isDropSpaceSlot,
                                            onClick = { onSelectTab(tab.id) },
                                            onClose = {
                                                suppressMainAutoScroll = true
                                                onCloseTab(tab.id)
                                            },
                                            onTogglePin = { onTogglePinTab(tab.id) },
                                            onDuplicate = { onDuplicateTab(tab.id) },
                                            onUngroup = { onAssignTabGroup(tab.id, null, null) },
                                            onToggleFreeze = {
                                                if (tab.id in frozenTabIds) onUnfreezeTab(tab.id) else onFreezeTab(tab.id)
                                            },
                                            onToggleBackgroundPlay = { onToggleTabBackgroundPlay(tab.id) },
                                            onTogglePlayPause = { onToggleTabPlayPause(tab.id) },
                                            onDragStart = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggedKey = itemKey
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                hoverTargetKey = null
                                                hoverZone = null
                                            },
                                            onDragDelta = { dx, dy ->
                                                val activeKey = draggedKey ?: return@TabPosterView
                                                updateDragHover(
                                                    currentKey = activeKey,
                                                    dx = dx,
                                                    dy = dy,
                                                    activeListState = listState,
                                                    allowCenterGrouping = true
                                                )
                                            },
                                            onDragEnd = { finishDrag(allowCenterGrouping = true) },
                                            onDragCancel = { clearDragState() },
                                            modifier = Modifier
                                                .zIndex(if (isBeingDragged) 10f else 0f)
                                                .testTag("tab_poster_${tab.id}")
                                        )
                                    }

                                    is TabMenuEntry.GroupFolder -> {
                                        val dropHint = if (!canDropGroup) {
                                            stringResource(R.string.tab_group_full_hint)
                                        } else {
                                            "Add (${entry.tabs.size}/$MAX_TABS_PER_GROUP)"
                                        }
                                        TabGroupFolderCard(
                                            folder = entry,
                                            isSelected = entry.tabs.any { it.id == activeTabId },
                                            cardWidth = cardWidth,
                                            cardHeight = cardHeight,
                                            tabPreviews = tabPreviews,
                                            showTabPreviews = showTabPreviews,
                                            isDragging = isBeingDragged,
                                            dragOffsetX = if (isBeingDragged) dragOffsetX else animatedShiftX,
                                            dragOffsetY = if (isBeingDragged) dragOffsetY else 0f,
                                            isGroupDropTarget = isGroupTarget,
                                            canGroupDrop = canDropGroup,
                                            groupDropHint = dropHint,
                                            dropSpaceEdge = null,
                                            showDropSpacePlaceholder = isDropSpaceSlot,
                                            onOpenFolder = { openedGroupName = entry.groupName },
                                            onRenameFolder = { renamingFolder = entry },
                                            onUngroupFolder = { onUngroupTabGroup(entry.groupName) },
                                            onCloseFolder = {
                                                suppressMainAutoScroll = true
                                                onCloseTabGroup(entry.groupName)
                                            },
                                            onDragStart = {
                                                hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggedKey = itemKey
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                hoverTargetKey = null
                                                hoverZone = null
                                            },
                                            onDragDelta = { dx, dy ->
                                                val activeKey = draggedKey ?: return@TabGroupFolderCard
                                                updateDragHover(
                                                    currentKey = activeKey,
                                                    dx = dx,
                                                    dy = dy,
                                                    activeListState = listState,
                                                    allowCenterGrouping = true
                                                )
                                            },
                                            onDragEnd = { finishDrag(allowCenterGrouping = true) },
                                            onDragCancel = { clearDragState() },
                                            modifier = Modifier
                                                .zIndex(if (isBeingDragged) 10f else 0f)
                                                .testTag("tab_folder_card_${entry.groupName}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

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
                                .clickable {
                                    openedGroupName = null
                                    onToggleIncognito(false)
                                },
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
                                .clickable {
                                    openedGroupName = null
                                    onToggleIncognito(true)
                                },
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
                                .background(if (showClosedTabsList) pillActiveBg else Color.Transparent)
                                .clickable { showClosedTabsList = !showClosedTabsList }
                                .testTag("tab_menu_undo_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Reopen Closed Tabs",
                                tint = when {
                                    showClosedTabsList -> iconTintActive
                                    sortedClosedTabs.isNotEmpty() -> actionBtnTint
                                    else -> iconTintInactive.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(2.dp))
                        Box {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (showTabMenu) pillActiveBg else Color.Transparent)
                                    .clickable { showTabMenu = true }
                                    .testTag("tab_menu_options_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Filled.MoreVert,
                                    contentDescription = "Options",
                                    tint = if (showTabMenu) iconTintActive else actionBtnTint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            BrowsonDropdownMenu(
                                expanded = showTabMenu,
                                onDismissRequest = { showTabMenu = false }
                            ) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.tabs_new_normal)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Tab,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_menu_new_normal_tab"),
                                    onClick = {
                                        showTabMenu = false
                                        onNewTab(false)
                                    }
                                )
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.tabs_new_incognito)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.VisibilityOff,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_menu_new_incognito_tab"),
                                    onClick = {
                                        showTabMenu = false
                                        onNewTab(true)
                                    }
                                )
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.tabs_freeze_manual)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.AcUnit,
                                            contentDescription = null,
                                            tint = Color(0xFF38BDF8),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_menu_freeze_tab"),
                                    onClick = {
                                        showTabMenu = false
                                        onFreezeTabsMenuAction()
                                    }
                                )
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.tabs_close_all),
                                            color = Color(0xFFEF4444)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteSweep,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("tab_menu_close_all_tabs"),
                                    onClick = {
                                        showTabMenu = false
                                        openedGroupName = null
                                        onCloseAllTabs()
                                    }
                                )
                            }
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
                            BouncyIconButton(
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

        renamingFolder?.let { targetFolder ->
            var draftGroupName by remember(targetFolder.groupName) { mutableStateOf(targetFolder.groupName) }
            val presetColors = listOf(0xFF6366F1L, 0xFF10B981L, 0xFFF59E0BL, 0xFFEF4444L, 0xFF3B82F6L)
            var selectedColorHex by remember(targetFolder.groupName) { mutableStateOf(targetFolder.colorHex) }
            AlertDialog(
                onDismissRequest = { renamingFolder = null },
                title = { Text(stringResource(R.string.tab_group_rename)) },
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
                                        .bouncyClickable(pressedScale = 0.84f) { selectedColorHex = hex }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    BouncyTextButton(
                        onClick = {
                            val trimmed = draftGroupName.trim()
                            if (trimmed.isNotEmpty()) {
                                val oldName = targetFolder.groupName
                                onRenameTabGroup(oldName, trimmed, selectedColorHex)
                                if (openedGroupName == oldName) {
                                    openedGroupName = trimmed
                                }
                            }
                            renamingFolder = null
                        },
                        modifier = Modifier.testTag("tab_group_save_btn")
                    ) { Text(stringResource(R.string.dialog_save)) }
                },
                dismissButton = {
                    BouncyTextButton(onClick = { renamingFolder = null }) {
                        Text(stringResource(R.string.dialog_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun TabGroupFolderCard(
    folder: TabMenuEntry.GroupFolder,
    isSelected: Boolean,
    cardWidth: Dp,
    cardHeight: Dp,
    tabPreviews: Map<String, Bitmap>,
    showTabPreviews: Boolean = true,
    isDragging: Boolean = false,
    dragOffsetX: Float = 0f,
    dragOffsetY: Float = 0f,
    isGroupDropTarget: Boolean = false,
    canGroupDrop: Boolean = false,
    groupDropHint: String = "",
    dropSpaceEdge: DragHoverZone? = null,
    showDropSpacePlaceholder: Boolean = false,
    onOpenFolder: () -> Unit,
    onRenameFolder: () -> Unit,
    onUngroupFolder: () -> Unit,
    onCloseFolder: () -> Unit,
    onDragStart: () -> Unit = {},
    onDragDelta: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    var showFolderMenu by remember { mutableStateOf(false) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    val cardShape = RoundedCornerShape(14.dp)
    val verticalInset = cardHeight * 0.04f
    val folderAccent = Color(folder.colorHex)

    val borderColor = when {
        isGroupDropTarget -> if (canGroupDrop) appTheme.primary else Color(0xFFEF4444)
        isDragging -> appTheme.primary
        isSelected -> appTheme.primary
        else -> folderAccent.copy(alpha = 0.65f)
    }
    val borderWidth = when {
        isGroupDropTarget -> 3.dp
        isDragging -> 2.5.dp
        isSelected -> 2.dp
        else -> 1.5.dp
    }

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .aspectRatio(9f / 16f)
            .pointerInput(folder.groupName) {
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
    ) {
        if (showDropSpacePlaceholder) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = verticalInset, bottom = verticalInset)
                    .clip(cardShape)
                    .background(appTheme.primary.copy(alpha = if (appTheme.isDark) 0.14f else 0.09f))
                    .border(1.5.dp, appTheme.primary.copy(alpha = 0.45f), cardShape)
                    .testTag("tab_drop_space_folder_${folder.groupName}")
            )
        } else if (dropSpaceEdge != null) {
            Box(
                modifier = Modifier
                    .align(if (dropSpaceEdge == DragHoverZone.LEFT_20) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(vertical = verticalInset + 10.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(appTheme.primary)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = dragOffsetX
                    translationY = dragOffsetY
                    val scale = if (isDragging) 1.06f else if (isGroupDropTarget) 0.96f else 1f
                    scaleX = scale
                    scaleY = scale
                    alpha = if (isDragging) 0.94f else 1f
                }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = verticalInset, bottom = verticalInset)
                    .clip(cardShape)
                    .clickable(enabled = !isDragging, onClick = onOpenFolder)
                    .testTag("tab_folder_surface_${folder.groupName}"),
                color = appTheme.surfaceVariant,
                shape = cardShape,
                border = BorderStroke(width = borderWidth, color = borderColor),
                shadowElevation = if (isDragging) 8.dp else 0.dp,
                tonalElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = folderAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = folder.groupName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = folderAccent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = "${folder.tabs.size}/$MAX_TABS_PER_GROUP",
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = folderAccent,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(appTheme.surface)
                                        .clickable { showFolderMenu = true }
                                        .testTag("tab_folder_menu_${folder.groupName}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "Folder options",
                                        tint = appTheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                BrowsonDropdownMenu(
                                    expanded = showFolderMenu,
                                    onDismissRequest = { showFolderMenu = false }
                                ) {
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_group_open_folder)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.FolderOpen,
                                                contentDescription = null,
                                                tint = folderAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showFolderMenu = false
                                            onOpenFolder()
                                        }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_group_rename)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Edit,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showFolderMenu = false
                                            onRenameFolder()
                                        }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_group_ungroup)) },
                                        onClick = {
                                            showFolderMenu = false
                                            onUngroupFolder()
                                        }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.tab_group_close_all),
                                                color = Color(0xFFEF4444)
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = null,
                                                tint = Color(0xFFEF4444),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showFolderMenu = false
                                            onCloseFolder()
                                        }
                                    )
                                }
                            }
                        }

                        // 2x2 mini-tab grid inside folder (max 4 slots)
                        val folderPreviewTabs = folder.tabs.take(MAX_TABS_PER_GROUP)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            for (rowIndex in 0..1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    for (colIndex in 0..1) {
                                        val miniTab = folderPreviewTabs.getOrNull(rowIndex * 2 + colIndex)
                                        FolderMiniTabSlot(
                                            tab = miniTab,
                                            previewBitmap = miniTab?.let { tabPreviews[it.id] },
                                            showTabPreviews = showTabPreviews,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isGroupDropTarget) {
                        val badgeColor = if (canGroupDrop) appTheme.primary else Color(0xFFEF4444)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(badgeColor.copy(alpha = 0.18f))
                                .testTag("tab_folder_drop_overlay_${folder.groupName}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor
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
                                        text = groupDropHint,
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
}

@Composable
private fun FolderMiniTabSlot(
    tab: BrowserTab?,
    previewBitmap: Bitmap?,
    showTabPreviews: Boolean = true,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val slotShape = RoundedCornerShape(8.dp)

    if (tab == null) {
        Box(
            modifier = modifier
                .clip(slotShape)
                .background(appTheme.surface.copy(alpha = 0.42f))
                .border(1.dp, appTheme.cardBorder.copy(alpha = 0.55f), slotShape)
        )
        return
    }

    val imageBitmap = remember(previewBitmap, showTabPreviews) {
        if (showTabPreviews && previewBitmap != null && !previewBitmap.isRecycled) {
            runCatching { previewBitmap.asImageBitmap() }.getOrNull()
        } else {
            null
        }
    }
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    val label = if (tab.isHome || tab.url.isBlank()) "New Tab" else domain

    Surface(
        modifier = modifier.clip(slotShape),
        shape = slotShape,
        color = appTheme.surface,
        border = BorderStroke(1.dp, appTheme.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        if (imageBitmap != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    filterQuality = FilterQuality.Medium,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.50f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (tab.isHome || tab.url.isBlank()) {
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = stringResource(R.string.home_label),
                        tint = appTheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    TabWebsiteLogo(
                        tab = tab,
                        domain = domain,
                        size = if (showTabPreviews) 18.dp else 26.dp,
                        cornerRadius = if (showTabPreviews) 5.dp else 7.dp,
                        fontSize = if (showTabPreviews) 10.sp else 13.sp,
                        accentColor = appTheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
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
        }
    }
}

@Composable
private fun TabPosterView(
    tab: BrowserTab,
    isSelected: Boolean,
    isFrozen: Boolean = false,
    isStopped: Boolean = false,
    isInGroupFolder: Boolean = false,
    isMediaPlaying: Boolean = false,
    showCenterPlayPause: Boolean = false,
    cardWidth: Dp,
    cardHeight: Dp,
    previewBitmap: Bitmap?,
    showTabPreviews: Boolean = true,
    isDragging: Boolean = false,
    dragOffsetX: Float = 0f,
    dragOffsetY: Float = 0f,
    isGroupDropTarget: Boolean = false,
    canGroupDrop: Boolean = false,
    groupDropHint: String = "",
    dropSpaceEdge: DragHoverZone? = null,
    showDropSpacePlaceholder: Boolean = false,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onTogglePin: () -> Unit = {},
    onDuplicate: () -> Unit = {},
    onUngroup: () -> Unit = {},
    onToggleFreeze: () -> Unit = {},
    onToggleBackgroundPlay: () -> Unit = {},
    onTogglePlayPause: () -> Unit = {},
    onDragStart: () -> Unit = {},
    onDragDelta: (dx: Float, dy: Float) -> Unit = { _, _ -> },
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val swipeOffsetY = remember { Animatable(0f) }
    var activeSwipeY by remember { mutableFloatStateOf(0f) }
    var isSwipingVertically by remember { mutableStateOf(false) }
    var isDismissed by remember { mutableStateOf(false) }
    var showPosterMenu by remember { mutableStateOf(false) }
    val cardHeightPx = with(density) { cardHeight.toPx() }.coerceAtLeast(1f)
    val dismissThresholdPx = (cardHeightPx * 0.16f).coerceIn(80f, 140f)
    val dismissTargetPx = (cardHeightPx * 1.35f).coerceAtLeast(600f)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)

    if (isDismissed) return

    val faviconUrl = faviconForUrl(tab.url)
    val cardShape = RoundedCornerShape(14.dp)
    val verticalInset = cardHeight * 0.04f

    val cardBorder: BorderStroke? = when {
        isGroupDropTarget -> BorderStroke(3.dp, if (canGroupDrop) appTheme.primary else Color(0xFFEF4444))
        isDragging -> BorderStroke(2.5.dp, appTheme.primary)
        isSelected -> null
        else -> BorderStroke(1.dp, appTheme.cardBorder)
    }
    val onSelectedHeaderColor = MaterialTheme.colorScheme.onPrimary
    val cardBackgroundColor = if (isSelected) appTheme.primary else appTheme.surfaceVariant
    val framePadding = if (isSelected) 4.dp else 6.dp
    val headerIconTint = if (isSelected) onSelectedHeaderColor else appTheme.primary
    val headerTextColor = if (isSelected) onSelectedHeaderColor else appTheme.onSurface
    val headerMenuBg = if (isSelected) Color.Transparent else appTheme.surface
    val headerMenuIconTint = if (isSelected) onSelectedHeaderColor else appTheme.onSurfaceVariant

    Box(
        modifier = modifier
            .width(cardWidth)
            .height(cardHeight)
            .aspectRatio(9f / 16f)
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
            .pointerInput(tab.id, tab.isPinned, isDragging, dismissThresholdPx, dismissTargetPx) {
                if (!isDragging && !tab.isPinned) {
                    detectVerticalDragGestures(
                        onDragStart = {
                            isSwipingVertically = true
                            activeSwipeY = swipeOffsetY.value
                        },
                        onDragEnd = {
                            val releaseY = activeSwipeY
                            isSwipingVertically = false
                            coroutineScope.launch {
                                swipeOffsetY.snapTo(releaseY)
                                if (releaseY < -dismissThresholdPx) {
                                    if (!appTheme.isAnimationEnabled) {
                                        swipeOffsetY.snapTo(-dismissTargetPx)
                                    } else {
                                        swipeOffsetY.animateTo(
                                            targetValue = -dismissTargetPx,
                                            animationSpec = tween(
                                                durationMillis = appTheme.scaledDuration(190, minMs = 16),
                                                easing = FastOutLinearInEasing
                                            )
                                        )
                                    }
                                    isDismissed = true
                                    onClose()
                                } else {
                                    activeSwipeY = 0f
                                    if (!appTheme.isAnimationEnabled) {
                                        swipeOffsetY.snapTo(0f)
                                    } else {
                                        swipeOffsetY.animateTo(
                                            targetValue = 0f,
                                            animationSpec = appTheme.motionSpec(
                                                baseMs = 150,
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                baseStiffness = 500f
                                            )
                                        )
                                    }
                                }
                            }
                        },
                        onDragCancel = {
                            val releaseY = activeSwipeY
                            isSwipingVertically = false
                            activeSwipeY = 0f
                            coroutineScope.launch {
                                swipeOffsetY.snapTo(releaseY)
                                if (!appTheme.isAnimationEnabled) {
                                    swipeOffsetY.snapTo(0f)
                                } else {
                                    swipeOffsetY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = appTheme.motionSpec(
                                            baseMs = 150,
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            baseStiffness = 500f
                                        )
                                    )
                                }
                            }
                        },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount < 0f || activeSwipeY < 0f) {
                                activeSwipeY = (activeSwipeY + dragAmount).coerceAtMost(0f)
                            }
                        }
                    )
                }
            }
    ) {
        if (showDropSpacePlaceholder) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = verticalInset, bottom = verticalInset)
                    .clip(cardShape)
                    .background(appTheme.primary.copy(alpha = if (appTheme.isDark) 0.14f else 0.09f))
                    .border(1.5.dp, appTheme.primary.copy(alpha = 0.45f), cardShape)
                    .testTag("tab_drop_space_${tab.id}")
            )
        } else if (dropSpaceEdge != null) {
            Box(
                modifier = Modifier
                    .align(if (dropSpaceEdge == DragHoverZone.LEFT_20) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(vertical = verticalInset + 10.dp)
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(appTheme.primary)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val currentSwipeY = if (isSwipingVertically) activeSwipeY else swipeOffsetY.value
                    val swipeProgress = if (!isDragging) {
                        ((-currentSwipeY) / dismissTargetPx).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    translationX = dragOffsetX
                    translationY = if (isDragging) dragOffsetY else currentSwipeY
                    val scale = if (isDragging) 1.06f else if (isGroupDropTarget) 0.96f else 1f
                    scaleX = scale
                    scaleY = scale
                    alpha = if (isDragging) 0.94f else (1f - swipeProgress * 0.92f).coerceIn(0f, 1f)
                }
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = verticalInset, bottom = verticalInset)
                    .clip(cardShape)
                    .clickable(enabled = !isDragging, onClick = onClick)
                    .testTag("tab_poster_card_${tab.id}"),
                color = cardBackgroundColor,
                shape = cardShape,
                border = cardBorder,
                shadowElevation = if (isDragging) 8.dp else 0.dp,
                tonalElevation = 0.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(framePadding),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = if (isSelected) 6.dp else 4.dp,
                                    end = if (isSelected) 2.dp else 0.dp,
                                    top = 2.dp,
                                    bottom = if (isSelected) 0.dp else 2.dp
                                ),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (tab.isHome || tab.url.isBlank()) {
                                    Icon(
                                        imageVector = Icons.Filled.Home,
                                        contentDescription = stringResource(R.string.home_label),
                                        tint = headerIconTint,
                                        modifier = Modifier
                                            .size(15.dp)
                                            .testTag("tab_poster_home_icon_${tab.id}")
                                    )
                                } else {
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
                                                tint = headerIconTint,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.width(5.dp))
                                if (tab.isPinned) {
                                    Icon(
                                        imageVector = Icons.Filled.PushPin,
                                        contentDescription = "Pinned",
                                        tint = headerIconTint,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                }
                                val displayName = if (tab.isHome || tab.url.isBlank()) "New Tab" else extractDomain(tab.url).ifBlank { tab.title }
                                Text(
                                    text = displayName,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = headerTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            if (tab.isIncognito) {
                                Icon(
                                    imageVector = Icons.Filled.VisibilityOff,
                                    contentDescription = stringResource(R.string.incognito_tab_desc),
                                    tint = headerIconTint,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .size(14.dp)
                                        .testTag("tab_poster_incognito_icon_${tab.id}")
                                )
                            }

                            Box {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(headerMenuBg)
                                        .clickable { showPosterMenu = true }
                                        .testTag("tab_poster_menu_${tab.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.MoreVert,
                                        contentDescription = "Tab options",
                                        tint = headerMenuIconTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                BrowsonDropdownMenu(
                                    expanded = showPosterMenu,
                                    onDismissRequest = { showPosterMenu = false }
                                ) {
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                if (tab.isPinned) stringResource(R.string.tab_unpin)
                                                else stringResource(R.string.tab_pin)
                                            )
                                        },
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
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.tab_duplicate)) },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.ContentCopy,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("tab_poster_menu_duplicate_${tab.id}"),
                                        onClick = {
                                            showPosterMenu = false
                                            onDuplicate()
                                        }
                                    )
                                    if (isInGroupFolder && !tab.groupName.isNullOrBlank()) {
                                        BouncyDropdownMenuItem(
                                            text = { Text(stringResource(R.string.tab_remove_from_group)) },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.Folder,
                                                    contentDescription = null,
                                                    tint = tab.groupColorHex?.let { Color(it) } ?: appTheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("tab_poster_menu_ungroup_${tab.id}"),
                                            onClick = {
                                                showPosterMenu = false
                                                onUngroup()
                                            }
                                        )
                                    }
                                    if (!tab.isHome && tab.url.isNotBlank()) {
                                        BouncyDropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (isFrozen) stringResource(R.string.tab_unfreeze_action)
                                                    else stringResource(R.string.tab_freeze_action)
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = Icons.Filled.AcUnit,
                                                    contentDescription = null,
                                                    tint = Color(0xFF38BDF8),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            },
                                            modifier = Modifier.testTag("tab_poster_menu_freeze_${tab.id}"),
                                            onClick = {
                                                showPosterMenu = false
                                                onToggleFreeze()
                                            }
                                        )
                                    }
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.tab_close),
                                                color = if (tab.isPinned) appTheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                else Color(0xFFEF4444)
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = null,
                                                tint = if (tab.isPinned) appTheme.onSurfaceVariant.copy(alpha = 0.45f)
                                                else Color(0xFFEF4444),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        enabled = !tab.isPinned,
                                        modifier = Modifier.testTag("tab_poster_menu_close_${tab.id}"),
                                        onClick = {
                                            if (tab.isPinned) return@BouncyDropdownMenuItem
                                            showPosterMenu = false
                                            coroutineScope.launch {
                                                if (!appTheme.isAnimationEnabled) {
                                                    swipeOffsetY.snapTo(-400f)
                                                } else {
                                                    swipeOffsetY.animateTo(
                                                        -400f,
                                                        appTheme.motionSpec(baseMs = 140, dampingRatio = Spring.DampingRatioNoBouncy, baseStiffness = 520f)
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

                        Spacer(modifier = Modifier.height(4.dp))
                        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                            if (tab.isHome || tab.url.isBlank()) {
                                HomeScreenPreview()
                            } else {
                                WebsitePreview(
                                    tab = tab,
                                    previewBitmap = previewBitmap,
                                    showTabPreviews = showTabPreviews,
                                    isFrozen = isFrozen,
                                    isStopped = isStopped
                                )
                            }
                            if (showCenterPlayPause) {
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onTogglePlayPause()
                                        }
                                        .testTag("tab_poster_center_play_pause_${tab.id}"),
                                    shape = CircleShape,
                                    color = if (isMediaPlaying) {
                                        appTheme.primary.copy(alpha = 0.90f)
                                    } else {
                                        Color.Black.copy(alpha = 0.72f)
                                    },
                                    border = BorderStroke(
                                        width = 1.5.dp,
                                        color = if (isMediaPlaying) {
                                            Color.White.copy(alpha = 0.85f)
                                        } else {
                                            appTheme.primary.copy(alpha = 0.85f)
                                        }
                                    ),
                                    tonalElevation = 0.dp,
                                    shadowElevation = 4.dp
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isMediaPlaying) {
                                                Icons.Filled.Pause
                                            } else {
                                                Icons.Filled.PlayArrow
                                            },
                                            contentDescription = if (isMediaPlaying) {
                                                stringResource(R.string.tab_direct_pause)
                                            } else {
                                                stringResource(R.string.tab_direct_play)
                                            },
                                            tint = Color.White,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (isGroupDropTarget) {
                        val badgeColor = if (canGroupDrop) appTheme.primary else Color(0xFFEF4444)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(badgeColor.copy(alpha = 0.18f))
                                .testTag("tab_group_drop_overlay_${tab.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeColor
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
                                        text = groupDropHint.ifBlank { stringResource(R.string.tab_group_drop_hint) },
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

private val TAB_LOGO_BADGE_COLORS = listOf(
    Color(0xFF2563EB),
    Color(0xFF7C3AED),
    Color(0xFFDB2777),
    Color(0xFFEA580C),
    Color(0xFF0D9488),
    Color(0xFF16A34A),
    Color(0xFF4F46E5),
    Color(0xFFDC2626)
)

internal fun resolveTabDomainInitial(url: String, title: String = ""): String {
    val cleanDomain = extractDomain(url)
        .trim()
        .removePrefix("www.")
    val candidate = cleanDomain.firstOrNull { it.isLetterOrDigit() }
        ?: title.trim().firstOrNull { it.isLetterOrDigit() }
        ?: 'W'
    return candidate.uppercaseChar().toString()
}

private fun resolveTabLogoBadgeColor(domainKey: String, fallback: Color): Color {
    val normalized = domainKey.trim().lowercase()
    if (normalized.isEmpty()) return fallback
    val index = (normalized.hashCode() and Int.MAX_VALUE) % TAB_LOGO_BADGE_COLORS.size
    return TAB_LOGO_BADGE_COLORS[index]
}

@Composable
private fun TabWebsiteLogo(
    tab: BrowserTab,
    domain: String,
    size: Dp,
    cornerRadius: Dp,
    fontSize: androidx.compose.ui.unit.TextUnit,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val initial = remember(tab.url, tab.title) { resolveTabDomainInitial(tab.url, tab.title) }
    val badgeColor = remember(domain, accentColor) { resolveTabLogoBadgeColor(domain, accentColor) }
    val isHttpUrl = tab.url.startsWith("http://", ignoreCase = true) ||
        tab.url.startsWith("https://", ignoreCase = true)

    val letterFallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(cornerRadius))
                .background(badgeColor)
                .testTag("tab_logo_fallback_${tab.id}"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1
            )
        }
    }

    if (isHttpUrl) {
        FaviconImage(
            url = faviconForUrl(tab.url, sizePx = 128),
            contentDescription = "${domain.ifBlank { tab.title }} logo",
            fallbackText = initial,
            fallbackColor = badgeColor,
            iconSize = size,
            fallbackCornerRadius = cornerRadius,
            modifier = modifier
                .clip(RoundedCornerShape(cornerRadius))
                .testTag("tab_logo_icon_${tab.id}"),
            fallback = letterFallback
        )
    } else {
        Box(modifier = modifier.testTag("tab_logo_icon_${tab.id}")) {
            letterFallback()
        }
    }
}

@Composable
private fun WebsitePreview(
    tab: BrowserTab,
    previewBitmap: Bitmap? = null,
    showTabPreviews: Boolean = true,
    isFrozen: Boolean = false,
    isStopped: Boolean = false
) {
    val appTheme = LocalAppTheme.current
    val domain = extractDomain(tab.url).ifBlank { tab.title }
    val imageBitmap = remember(previewBitmap, showTabPreviews) {
        if (showTabPreviews && previewBitmap != null && !previewBitmap.isRecycled) {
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
                filterQuality = FilterQuality.Medium,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("tab_preview_image_${tab.id}")
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    if (tab.isHome || tab.url.isBlank()) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = stringResource(R.string.home_label),
                            tint = appTheme.primary,
                            modifier = Modifier
                                .size(if (showTabPreviews) 26.dp else 44.dp)
                                .testTag("tab_preview_home_icon_${tab.id}")
                        )
                    } else {
                        TabWebsiteLogo(
                            tab = tab,
                            domain = domain,
                            size = if (showTabPreviews) 34.dp else 62.dp,
                            cornerRadius = if (showTabPreviews) 9.dp else 16.dp,
                            fontSize = if (showTabPreviews) 16.sp else 28.sp,
                            accentColor = appTheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(if (showTabPreviews) 6.dp else 10.dp))
                    Text(
                        text = if (showTabPreviews) tab.title.ifEmpty { domain } else domain.ifEmpty { tab.title },
                        fontSize = if (showTabPreviews) 11.sp else 12.sp,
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
        } else if (isStopped) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .testTag("tab_stopped_badge_${tab.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.StopCircle,
                        contentDescription = stringResource(R.string.tab_stopped_label),
                        tint = Color(0xFFFCA5A5),
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = stringResource(R.string.tab_stopped_label),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}
