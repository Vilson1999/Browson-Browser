package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BookmarkItem
import com.example.model.HomeGridEntry
import com.example.model.HomeIconFolder
import com.example.model.applyCustomItemOrder
import com.example.model.buildHomeGridEntries
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.frostedSurface

@Composable
fun BookmarkSection(
    items: List<BookmarkItem>,
    onItemClick: (BookmarkItem) -> Unit,
    onEditClick: (BookmarkItem) -> Unit,
    onDeleteClick: (String) -> Unit,
    onRemoveClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    folders: List<HomeIconFolder> = emptyList(),
    customOrder: List<String> = emptyList(),
    onMergeToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onReorderItem: (sourceKey: String, targetKey: String, placeAfter: Boolean) -> Unit = { _, _, _ -> },
    onOpenFolder: (HomeIconFolder) -> Unit = {},
    onUngroupFolder: (String) -> Unit = {},
    onRemoveFolder: ((String) -> Unit)? = null,
    onDragActiveChange: (Boolean) -> Unit = {},
    columns: Int = 5,
    onAddToSpeedDialClick: ((BookmarkItem) -> Unit)? = null,
    onCopyFolderToSpeedDial: ((HomeIconFolder) -> Unit)? = null,
    tileBackgroundAlpha: Float = 1f,
    dragState: HomeGridDragState = rememberHomeGridDragState(),
    showFloatingOverlay: Boolean = true,
    rowMetrics: HomeGridRowMetrics = HomeGridRowMetrics()
) {
    val orderedItems = remember(items, customOrder) {
        applyCustomItemOrder(items = items, customOrderKeys = customOrder, keySelector = { it.id })
    }
    val gridEntries = remember(orderedItems, folders) {
        buildHomeGridEntries(items = orderedItems, folders = folders, idSelector = { it.id })
    }
    val orderedEntryIds = remember(gridEntries) {
        gridEntries.map { entry ->
            when (entry) {
                is HomeGridEntry.Single -> entry.item.id
                is HomeGridEntry.Folder -> entry.folder.id
            }
        }
    }
    androidx.compose.runtime.SideEffect { dragState.orderedIds = orderedEntryIds }
    val handleDrop: (String, String, DragHoverZone) -> Unit = { sourceId, targetId, zone ->
        when (zone) {
            DragHoverZone.LEFT_20 -> onReorderItem(sourceId, targetId, false)
            DragHoverZone.RIGHT_20 -> onReorderItem(sourceId, targetId, true)
            DragHoverZone.CENTER_60 -> onMergeToFolder(sourceId, targetId)
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                dragState.containerRootOrigin = coords.positionInRoot()
            }
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            val resolvedColumns = columns.coerceAtLeast(1)
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(rowMetrics.rowSpacing)) {
                gridEntries.chunked(resolvedColumns).forEach { rowEntries ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        rowEntries.forEach { entry ->
                            when (entry) {
                                is HomeGridEntry.Single -> {
                                    val item = entry.item
                                    BookmarkIconItem(
                                        item = item,
                                        dragState = dragState,
                                        onClick = { onItemClick(item) },
                                        onEdit = { onEditClick(item) },
                                        onDelete = { onDeleteClick(item.id) },
                                        onRemove = { onRemoveClick(item.id) },
                                        onDrop = handleDrop,
                                        onDragActiveChange = onDragActiveChange,
                                        onAddToSpeedDial = onAddToSpeedDialClick?.let { handler -> { handler(item) } },
                                        tileBackgroundAlpha = tileBackgroundAlpha,
                                        rowMetrics = rowMetrics,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                is HomeGridEntry.Folder -> {
                                    HomeFolderTile(
                                        folder = entry.folder,
                                        items = remember(entry.items) { entry.items.map { it.toTileVisual() } },
                                        dragState = dragState,
                                        onOpenFolder = { onOpenFolder(entry.folder) },
                                        onUngroupFolder = { onUngroupFolder(entry.folder.id) },
                                        onRemoveFolder = onRemoveFolder?.let { handler -> { handler(entry.folder.id) } },
                                        onDropAction = handleDrop,
                                        onDragActiveChange = onDragActiveChange,
                                        tileTagPrefix = "bookmark",
                                        tileBackgroundAlpha = tileBackgroundAlpha,
                                        copyFolderLabel = stringResource(R.string.folder_add_to_speed_dial),
                                        copyFolderIcon = Icons.Filled.Speed,
                                        onCopyFolder = onCopyFolderToSpeedDial?.let { handler -> { handler(entry.folder) } },
                                        rowMetrics = rowMetrics,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        repeat(resolvedColumns - rowEntries.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                }
            }
        }

        if (showFloatingOverlay) {
            FloatingHomeDragOverlay(dragState = dragState)
        }
    }
}

@Composable
internal fun BookmarkIconItem(
    item: BookmarkItem,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    dragState: HomeGridDragState = rememberHomeGridDragState(),
    onDrop: (sourceId: String, targetId: String, zone: DragHoverZone) -> Unit = { _, _, _ -> },
    onDragActiveChange: (Boolean) -> Unit = {},
    onAddToSpeedDial: (() -> Unit)? = null,
    tileBackgroundAlpha: Float = 1f,
    rowMetrics: HomeGridRowMetrics = HomeGridRowMetrics()
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val tileShape = RoundedCornerShape(rowMetrics.cornerRadius)
    val tapBounce = rememberBouncyClickAnimation(pressedScale = 0.88f)
    val resolvedTileAlpha = tileBackgroundAlpha.coerceIn(0f, 1f)

    HomeGridSlotDropWrapper(
        targetId = item.id,
        dragState = dragState,
        modifier = modifier
    ) { _, isDropTarget ->
        val tileBg = if (isDropTarget) {
            appTheme.primary.copy(alpha = if (appTheme.isDark) 0.26f else 0.16f)
        } else {
            appTheme.surfaceVariant.copy(alpha = appTheme.surfaceVariant.alpha * resolvedTileAlpha)
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(rowMetrics.tileSize), contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(rowMetrics.tileSize)
                        .graphicsLayer {
                            val s = (if (isDropTarget) 1.08f else 1f) * tapBounce.scale
                            scaleX = s
                            scaleY = s
                        }
                        .clip(tileShape)
                        .background(tileBg)
                        .then(
                            if (isDropTarget) Modifier.border(2.dp, appTheme.primary, tileShape)
                            else Modifier
                        )
                        .homeIconGrabDropGesture(
                            itemId = item.id,
                            visual = item.toTileVisual(),
                            dragState = dragState,
                            onTap = tapBounce.wrap(onClick),
                            onStationaryLongPress = { showContextMenu = true },
                            onDismissMenu = { showContextMenu = false },
                            onDrop = onDrop,
                            onDragActiveChange = onDragActiveChange
                        )
                        .padding(3.dp)
                        .testTag("bookmark_${item.title.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    FaviconImage(
                        url = item.faviconUrl,
                        contentDescription = "${item.title} Logo",
                        fallbackText = item.initial,
                        fallbackColor = Color(item.colorHex),
                        iconSize = rowMetrics.iconSize
                    )
                }

                BrowsonDropdownMenu(
                    expanded = showContextMenu,
                    onDismissRequest = { showContextMenu = false },
                    modifier = HomeContextMenuModifier.testTag("bookmark_context_menu")
                ) {
                    if (onAddToSpeedDial != null) {
                        BouncyDropdownMenuItem(
                            text = { Text("Add to Speed Dial", fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Speed,
                                    contentDescription = "Add to Speed Dial",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            contentPadding = HomeContextMenuItemPadding,
                            onClick = { showContextMenu = false; onAddToSpeedDial() },
                            modifier = Modifier.testTag("menu_action_bookmark_add_speed_dial")
                        )
                    }
                    BouncyDropdownMenuItem(
                        text = { Text(stringResource(R.string.action_edit), fontSize = 13.sp, fontWeight = FontWeight.Medium) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Edit",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = HomeContextMenuItemPadding,
                        onClick = { showContextMenu = false; onEdit() },
                        modifier = Modifier.testTag("menu_action_edit_bookmark")
                    )
                    BouncyDropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.action_delete),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.error
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = HomeContextMenuItemPadding,
                        onClick = { showContextMenu = false; onDelete() },
                        modifier = Modifier.testTag("menu_action_delete_bookmark")
                    )
                    BouncyDropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.action_remove),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = "Remove from Home",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        contentPadding = HomeContextMenuItemPadding,
                        onClick = { showContextMenu = false; onRemove() },
                        modifier = Modifier.testTag("menu_action_remove_bookmark")
                    )
                }
            }

            Spacer(modifier = Modifier.height(rowMetrics.labelGap))

            Box(
                modifier = Modifier.height(rowMetrics.labelHeight),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = item.title,
                    fontSize = 10.5.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
