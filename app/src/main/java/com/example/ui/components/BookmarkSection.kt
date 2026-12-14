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
import androidx.compose.ui.draw.alpha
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
import com.example.model.buildHomeGridEntries
import com.example.ui.theme.LocalAppTheme

@Composable
fun BookmarkSection(
    items: List<BookmarkItem>,
    onItemClick: (BookmarkItem) -> Unit,
    onEditClick: (BookmarkItem) -> Unit,
    onDeleteClick: (String) -> Unit,
    onRemoveClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    folders: List<HomeIconFolder> = emptyList(),
    onMergeToFolder: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onOpenFolder: (HomeIconFolder) -> Unit = {},
    onUngroupFolder: (String) -> Unit = {},
    onDragActiveChange: (Boolean) -> Unit = {},
    columns: Int = 5,
    onAddToSpeedDialClick: ((BookmarkItem) -> Unit)? = null
) {
    val dragState = rememberHomeGridDragState()
    val gridEntries = remember(items, folders) {
        buildHomeGridEntries(items = items, folders = folders, idSelector = { it.id })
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
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                        onDropOnTarget = onMergeToFolder,
                                        onDragActiveChange = onDragActiveChange,
                                        onAddToSpeedDial = onAddToSpeedDialClick?.let { handler -> { handler(item) } },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                is HomeGridEntry.Folder -> {
                                    HomeFolderTile(
                                        folder = entry.folder,
                                        items = remember(entry.items) { entry.items.map { it.toTileVisual() } },
                                        isDropTarget = dragState.hoveredTargetId == entry.folder.id,
                                        dragState = dragState,
                                        onOpenFolder = { onOpenFolder(entry.folder) },
                                        onUngroupFolder = { onUngroupFolder(entry.folder.id) },
                                        tileTagPrefix = "bookmark",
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

        FloatingHomeDragOverlay(dragState = dragState)
    }
}

@Composable
fun BookmarkIconItem(
    item: BookmarkItem,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
    dragState: HomeGridDragState = rememberHomeGridDragState(),
    onDropOnTarget: (sourceId: String, targetId: String) -> Unit = { _, _ -> },
    onDragActiveChange: (Boolean) -> Unit = {},
    onAddToSpeedDial: (() -> Unit)? = null
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val tileShape = RoundedCornerShape(14.dp)
    val isBeingDragged = dragState.draggedItemId == item.id
    val isDropTarget = dragState.hoveredTargetId == item.id
    val tapBounce = rememberBouncyClickAnimation(pressedScale = 0.88f)
    val tileBg = if (isDropTarget) {
        appTheme.primary.copy(alpha = if (appTheme.isDark) 0.26f else 0.16f)
    } else {
        appTheme.surfaceVariant
    }
    val tileBorder = if (isDropTarget) appTheme.primary else appTheme.cardBorder
    val tileBorderWidth = if (isDropTarget) 2.dp else 1.dp

    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .alpha(if (isBeingDragged) 0.25f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .registerHomeDropTarget(item.id, dragState)
                    .graphicsLayer {
                        val s = (if (isDropTarget) 1.08f else 1f) * tapBounce.scale
                        scaleX = s
                        scaleY = s
                    }
                    .clip(tileShape)
                    .background(tileBg)
                    .border(tileBorderWidth, tileBorder, tileShape)
                    .homeIconGrabDropGesture(
                        itemId = item.id,
                        visual = item.toTileVisual(),
                        dragState = dragState,
                        onTap = tapBounce.wrap(onClick),
                        onStationaryLongPress = { showContextMenu = true },
                        onDropOnTarget = onDropOnTarget,
                        onDragActiveChange = onDragActiveChange
                    )
                    .padding(8.dp)
                    .testTag("bookmark_${item.title.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                FaviconImage(
                    url = item.faviconUrl,
                    contentDescription = "${item.title} Logo",
                    fallbackText = item.initial,
                    fallbackColor = Color(item.colorHex),
                    iconSize = 28.dp
                )
            }

            DropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = { showContextMenu = false },
                modifier = Modifier.testTag("bookmark_context_menu")
            ) {
                if (onAddToSpeedDial != null) {
                    BouncyDropdownMenuItem(
                        text = { Text("Add to Speed Dial", fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                        leadingIcon = { Icon(Icons.Filled.Speed, contentDescription = "Add to Speed Dial", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                        onClick = { showContextMenu = false; onAddToSpeedDial() },
                        modifier = Modifier.testTag("menu_action_bookmark_add_speed_dial")
                    )
                }
                BouncyDropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit), fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onEdit() },
                    modifier = Modifier.testTag("menu_action_edit_bookmark")
                )
                BouncyDropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onDelete() },
                    modifier = Modifier.testTag("menu_action_delete_bookmark")
                )
                BouncyDropdownMenuItem(
                    text = { Text(stringResource(R.string.action_remove), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface) },
                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove from Home", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onRemove() },
                    modifier = Modifier.testTag("menu_action_remove_bookmark")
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
