package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Speed
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.ui.theme.LocalAppTheme
import kotlin.math.roundToInt

data class HomeTileVisualData(
    val id: String,
    val title: String,
    val faviconUrl: String,
    val initial: String,
    val colorHex: Long,
    val useAccentTileBackground: Boolean = false
)

fun SpeedDialItem.toTileVisual(): HomeTileVisualData = HomeTileVisualData(
    id = id,
    title = title,
    faviconUrl = faviconUrl,
    initial = initial,
    colorHex = colorHex,
    useAccentTileBackground = true
)

fun BookmarkItem.toTileVisual(): HomeTileVisualData = HomeTileVisualData(
    id = id,
    title = title,
    faviconUrl = faviconUrl,
    initial = initial,
    colorHex = colorHex,
    useAccentTileBackground = false
)

@Stable
class HomeGridDragState {
    var containerRootOrigin by mutableStateOf(Offset.Zero)
    val tileBoundsMap = mutableMapOf<String, Rect>()

    var draggedItemId by mutableStateOf<String?>(null)
        private set
    var draggedVisual by mutableStateOf<HomeTileVisualData?>(null)
        private set
    var pointerRootPos by mutableStateOf(Offset.Zero)
        private set
    var hoveredTargetId by mutableStateOf<String?>(null)
        private set

    val isDragging: Boolean
        get() = draggedItemId != null

    fun startDrag(itemId: String, visual: HomeTileVisualData, rootPos: Offset) {
        draggedItemId = itemId
        draggedVisual = visual
        pointerRootPos = rootPos
        hoveredTargetId = null
    }

    fun updateDrag(rootPos: Offset, expandMarginPx: Float) {
        pointerRootPos = rootPos
        val sourceId = draggedItemId ?: return
        var bestTargetId: String? = null
        var bestDistSq = Float.MAX_VALUE
        for ((targetId, rect) in tileBoundsMap) {
            if (targetId == sourceId) continue
            val expanded = Rect(
                left = rect.left - expandMarginPx,
                top = rect.top - expandMarginPx,
                right = rect.right + expandMarginPx,
                bottom = rect.bottom + expandMarginPx
            )
            if (expanded.contains(rootPos)) {
                val center = rect.center
                val dx = rootPos.x - center.x
                val dy = rootPos.y - center.y
                val distSq = dx * dx + dy * dy
                if (distSq < bestDistSq) {
                    bestDistSq = distSq
                    bestTargetId = targetId
                }
            }
        }
        hoveredTargetId = bestTargetId
    }

    fun endDrag() {
        draggedItemId = null
        draggedVisual = null
        hoveredTargetId = null
    }
}

@Composable
fun rememberHomeGridDragState(): HomeGridDragState = remember { HomeGridDragState() }

fun Modifier.registerHomeDropTarget(
    targetId: String,
    dragState: HomeGridDragState
): Modifier = composed {
    DisposableEffect(targetId, dragState) {
        onDispose {
            dragState.tileBoundsMap.remove(targetId)
        }
    }
    this.onGloballyPositioned { coords ->
        dragState.tileBoundsMap[targetId] = coords.boundsInRoot()
    }
}

fun Modifier.homeIconGrabDropGesture(
    itemId: String,
    visual: HomeTileVisualData,
    dragState: HomeGridDragState,
    onTap: () -> Unit,
    onStationaryLongPress: () -> Unit,
    onDropOnTarget: (sourceId: String, targetId: String) -> Unit,
    onDragActiveChange: (Boolean) -> Unit
): Modifier = composed {
    val density = LocalDensity.current
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnLongPress by rememberUpdatedState(onStationaryLongPress)
    val currentOnDrop by rememberUpdatedState(onDropOnTarget)
    val currentOnDragActive by rememberUpdatedState(onDragActiveChange)
    val currentVisual by rememberUpdatedState(visual)

    this
        .semantics(mergeDescendants = true) {
            onClick {
                currentOnTap()
                true
            }
            onLongClick {
                currentOnLongPress()
                true
            }
        }
        .pointerInput(itemId, dragState) {
            val dragTriggerDistancePx = with(density) { 14.dp.toPx() }
            val expandMarginPx = with(density) { 6.dp.toPx() }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val touchSlop = viewConfiguration.touchSlop
                val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                var exitedEarly = false
                var tapped = false

                this@awaitEachGesture.withTimeoutOrNull(longPressTimeout) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            exitedEarly = true
                            break
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            if (!change.isConsumed && (change.position - down.position).getDistance() <= touchSlop) {
                                change.consume()
                                tapped = true
                            }
                            exitedEarly = true
                            break
                        }
                        if ((change.position - down.position).getDistance() > touchSlop) {
                            exitedEarly = true
                            break
                        }
                    }
                }

                if (tapped) {
                    currentOnTap()
                    return@awaitEachGesture
                }
                if (exitedEarly) {
                    return@awaitEachGesture
                }

                val startOrigin = dragState.tileBoundsMap[itemId]?.topLeft ?: Offset.Zero
                dragState.startDrag(itemId, currentVisual, startOrigin + down.position)
                currentOnDragActive(true)
                var maxDisplacement = 0f

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || change.changedToUpIgnoreConsumed()) {
                            change?.consume()
                            val dropTarget = dragState.hoveredTargetId
                            if (dropTarget != null && maxDisplacement >= dragTriggerDistancePx) {
                                currentOnDrop(itemId, dropTarget)
                            } else if (maxDisplacement < dragTriggerDistancePx) {
                                currentOnLongPress()
                            }
                            break
                        }
                        val currentOrigin = dragState.tileBoundsMap[itemId]?.topLeft ?: startOrigin
                        val rootPos = currentOrigin + change.position
                        val dist = (change.position - down.position).getDistance()
                        if (dist > maxDisplacement) {
                            maxDisplacement = dist
                        }
                        change.consume()
                        dragState.updateDrag(rootPos = rootPos, expandMarginPx = expandMarginPx)
                    }
                } finally {
                    dragState.endDrag()
                    currentOnDragActive(false)
                }
            }
        }
}

@Composable
fun BoxScope.FloatingHomeDragOverlay(dragState: HomeGridDragState) {
    val visual = dragState.draggedVisual ?: return
    val appTheme = LocalAppTheme.current
    val density = LocalDensity.current
    val tileSizePx = with(density) { 50.dp.toPx() }
    val localOffset = dragState.pointerRootPos - dragState.containerRootOrigin
    val itemColor = Color(visual.colorHex)
    val tileShape = RoundedCornerShape(14.dp)
    val tileBg = if (visual.useAccentTileBackground && appTheme.isMaterialDesignUi) {
        itemColor.copy(alpha = if (appTheme.isDark) 0.24f else 0.14f)
    } else {
        appTheme.surfaceVariant
    }

    Surface(
        shape = tileShape,
        color = tileBg,
        border = BorderStroke(2.dp, appTheme.primary),
        shadowElevation = 8.dp,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (localOffset.x - tileSizePx / 2f).roundToInt(),
                    y = (localOffset.y - tileSizePx / 2f).roundToInt()
                )
            }
            .size(50.dp)
            .graphicsLayer {
                scaleX = 1.12f
                scaleY = 1.12f
            }
            .zIndex(20f)
            .testTag("home_drag_floating_tile")
    ) {
        Box(
            modifier = Modifier.padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            FaviconImage(
                url = visual.faviconUrl,
                contentDescription = null,
                fallbackText = visual.initial,
                fallbackColor = itemColor,
                iconSize = 28.dp
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeFolderTile(
    folder: HomeIconFolder,
    items: List<HomeTileVisualData>,
    isDropTarget: Boolean,
    dragState: HomeGridDragState,
    onOpenFolder: () -> Unit,
    onUngroupFolder: () -> Unit,
    tileTagPrefix: String,
    modifier: Modifier = Modifier
) {
    var showFolderMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val tileBounce = rememberBouncyClickAnimation(pressedScale = 0.88f)
    val tileShape = RoundedCornerShape(14.dp)
    val tileBg = if (isDropTarget) {
        appTheme.primary.copy(alpha = if (appTheme.isDark) 0.26f else 0.16f)
    } else {
        appTheme.surfaceVariant
    }
    val tileBorderColor = if (isDropTarget) appTheme.primary else appTheme.cardBorder
    val tileBorderWidth = if (isDropTarget) 2.dp else 1.dp

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .registerHomeDropTarget(folder.id, dragState)
                    .graphicsLayer {
                        val s = (if (isDropTarget) 1.08f else 1f) * tileBounce.scale
                        scaleX = s
                        scaleY = s
                    }
                    .clip(tileShape)
                    .background(tileBg)
                    .border(tileBorderWidth, tileBorderColor, tileShape)
                    .combinedClickable(
                        interactionSource = tileBounce.interactionSource,
                        indication = LocalIndication.current,
                        onClick = tileBounce.wrap(onOpenFolder),
                        onLongClick = { showFolderMenu = true }
                    )
                    .padding(5.dp)
                    .testTag("${tileTagPrefix}_folder_${folder.id}"),
                contentAlignment = Alignment.Center
            ) {
                val preview = items.take(4)
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    for (rowIdx in 0..1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (colIdx in 0..1) {
                                val visual = preview.getOrNull(rowIdx * 2 + colIdx)
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(
                                            if (visual != null) {
                                                appTheme.cardBg.copy(alpha = 0.85f)
                                            } else {
                                                Color.Transparent
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (visual != null) {
                                        FaviconImage(
                                            url = visual.faviconUrl,
                                            contentDescription = null,
                                            fallbackText = visual.initial,
                                            fallbackColor = Color(visual.colorHex),
                                            iconSize = 14.dp,
                                            fallbackCornerRadius = 4.dp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            DropdownMenu(
                expanded = showFolderMenu,
                onDismissRequest = { showFolderMenu = false },
                modifier = Modifier.testTag("home_folder_context_menu")
            ) {
                BouncyDropdownMenuItem(
                    text = { Text("Open folder", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.FolderOpen,
                            contentDescription = "Open folder",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showFolderMenu = false
                        onOpenFolder()
                    },
                    modifier = Modifier.testTag("folder_menu_open")
                )
                BouncyDropdownMenuItem(
                    text = { Text("Ungroup folder", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Ungroup folder",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    onClick = {
                        showFolderMenu = false
                        onUngroupFolder()
                    },
                    modifier = Modifier.testTag("folder_menu_ungroup")
                )
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = folder.name,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = appTheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeFolderPopupDialog(
    folder: HomeIconFolder,
    items: List<HomeTileVisualData>,
    onDismiss: () -> Unit,
    onRenameFolder: (String) -> Unit,
    onItemClick: (HomeTileVisualData) -> Unit,
    onEditItem: (HomeTileVisualData) -> Unit,
    onDeleteItem: (HomeTileVisualData) -> Unit,
    onRemoveFromFolder: (HomeTileVisualData) -> Unit,
    onSecondaryAction: ((HomeTileVisualData) -> Unit)? = null,
    secondaryActionLabel: String? = null
) {
    val appTheme = LocalAppTheme.current
    var isRenaming by remember(folder.id) { mutableStateOf(false) }
    var renameText by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    var activeItemMenuId by remember(folder.id) { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(isRenaming) {
        if (isRenaming) {
            focusRequester.requestFocus()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .widthIn(max = 360.dp)
                .testTag("home_folder_popup"),
            shape = RoundedCornerShape(24.dp),
            color = appTheme.surface,
            border = BorderStroke(1.dp, appTheme.cardBorder),
            tonalElevation = 0.dp,
            shadowElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isRenaming) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            singleLine = true,
                            placeholder = { Text("Folder name") },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    val trimmed = renameText.trim()
                                    if (trimmed.isNotEmpty()) {
                                        onRenameFolder(trimmed)
                                    }
                                    isRenaming = false
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .testTag("home_folder_rename_input")
                        )
                        BouncyIconButton(
                            onClick = {
                                val trimmed = renameText.trim()
                                if (trimmed.isNotEmpty()) {
                                    onRenameFolder(trimmed)
                                }
                                isRenaming = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_folder_rename_confirm")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = "Save folder name",
                                tint = appTheme.primary
                            )
                        }
                    } else {
                        Text(
                            text = folder.name,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = appTheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .bouncyClickable(pressedScale = 0.95f) {
                                    renameText = folder.name
                                    isRenaming = true
                                }
                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                .testTag("home_folder_title_text")
                        )
                        BouncyIconButton(
                            onClick = {
                                renameText = folder.name
                                isRenaming = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_folder_rename_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = "Rename folder",
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    BouncyIconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("home_folder_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close folder",
                            tint = appTheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = appTheme.cardBorder)
                Spacer(modifier = Modifier.height(14.dp))

                val columns = 4
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                        .testTag("home_folder_grid"),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items.chunked(columns).forEachIndexed { rowIdx, rowItems ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("home_folder_row_$rowIdx"),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowItems.forEach { item ->
                                val itemColor = Color(item.colorHex)
                                val tileShape = RoundedCornerShape(14.dp)
                                val tileBg = if (item.useAccentTileBackground && appTheme.isMaterialDesignUi) {
                                    itemColor.copy(alpha = if (appTheme.isDark) 0.18f else 0.10f)
                                } else {
                                    appTheme.surfaceVariant
                                }
                                val tileBorder = if (item.useAccentTileBackground && appTheme.isMaterialDesignUi) {
                                    itemColor.copy(alpha = 0.28f)
                                } else {
                                    appTheme.cardBorder
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(tileShape)
                                                .background(tileBg)
                                                .border(1.dp, tileBorder, tileShape)
                                                .bouncyCombinedClickable(
                                                    pressedScale = 0.88f,
                                                    onClick = {
                                                        onItemClick(item)
                                                        onDismiss()
                                                    },
                                                    onLongClick = { activeItemMenuId = item.id }
                                                )
                                                .padding(8.dp)
                                                .testTag("folder_item_${item.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            FaviconImage(
                                                url = item.faviconUrl,
                                                contentDescription = "${item.title} Logo",
                                                fallbackText = item.initial,
                                                fallbackColor = itemColor,
                                                iconSize = 28.dp
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = activeItemMenuId == item.id,
                                            onDismissRequest = { activeItemMenuId = null },
                                            modifier = Modifier.testTag("folder_item_context_menu")
                                        ) {
                                            if (onSecondaryAction != null && !secondaryActionLabel.isNullOrBlank()) {
                                                BouncyDropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            text = secondaryActionLabel,
                                                            fontSize = 14.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    },
                                                    leadingIcon = {
                                                        Icon(
                                                            if (folder.section == com.example.model.HomeFolderSection.SPEED_DIAL) Icons.Filled.BookmarkAdd else Icons.Filled.Speed,
                                                            contentDescription = secondaryActionLabel,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    },
                                                    onClick = {
                                                        activeItemMenuId = null
                                                        onSecondaryAction(item)
                                                    },
                                                    modifier = Modifier.testTag("folder_menu_secondary_action")
                                                )
                                            }
                                            BouncyDropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Remove from folder",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.AutoMirrored.Filled.DriveFileMove,
                                                        contentDescription = "Remove from folder",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    activeItemMenuId = null
                                                    onRemoveFromFolder(item)
                                                },
                                                modifier = Modifier.testTag("folder_menu_remove_out")
                                            )
                                            BouncyDropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.action_edit),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.Edit,
                                                        contentDescription = "Edit",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    activeItemMenuId = null
                                                    onEditItem(item)
                                                },
                                                modifier = Modifier.testTag("folder_menu_edit")
                                            )
                                            BouncyDropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = stringResource(R.string.action_delete),
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Filled.Delete,
                                                        contentDescription = "Delete",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                },
                                                onClick = {
                                                    activeItemMenuId = null
                                                    onDeleteItem(item)
                                                },
                                                modifier = Modifier.testTag("folder_menu_delete")
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(5.dp))

                                    Text(
                                        text = item.title,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            repeat(columns - rowItems.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
