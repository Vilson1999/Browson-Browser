package com.example.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BookmarkItem
import com.example.ui.theme.LocalAppTheme

@Composable
fun BookmarkSection(
    items: List<BookmarkItem>,
    onItemClick: (BookmarkItem) -> Unit,
    onEditClick: (BookmarkItem) -> Unit,
    onDeleteClick: (String) -> Unit,
    onRemoveClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val iconBg = when {
        appTheme.isAmoled -> Color(0xFF082215)
        appTheme.isDark -> Color(0xFF1E3326)
        else -> Color(0xFFDCFCE7)
    }
    val iconTint = if (appTheme.isDark) Color(0xFF4ADE80) else Color(0xFF15803D)

    Column(modifier = modifier.fillMaxWidth()) {
        HomeSectionHeader(
            icon = Icons.Filled.Bookmark,
            iconBg = iconBg,
            iconTint = iconTint,
            title = stringResource(R.string.bookmarks_title),
            count = items.size
        )
        Spacer(modifier = Modifier.height(10.dp))

        val columns = 5
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            items.chunked(columns).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    rowItems.forEach { item ->
                        BookmarkIconItem(
                            item = item,
                            onClick = { onItemClick(item) },
                            onEdit = { onEditClick(item) },
                            onDelete = { onDeleteClick(item.id) },
                            onRemove = { onRemoveClick(item.id) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkIconItem(
    item: BookmarkItem,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showContextMenu by remember { mutableStateOf(false) }
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    val tileShape = RoundedCornerShape(if (isMaterialUi) 16.dp else 12.dp)

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier
                    .size(52.dp)
                    .clip(tileShape)
                    .combinedClickable(onClick = onClick, onLongClick = { showContextMenu = true })
                    .then(if (isMaterialUi) Modifier.border(1.dp, appTheme.iconBorder, tileShape) else Modifier)
                    .testTag("bookmark_${item.title.lowercase()}"),
                color = if (isMaterialUi) appTheme.iconBg else appTheme.surfaceVariant.copy(alpha = 0.5f),
                shape = tileShape,
                shadowElevation = if (isMaterialUi) 2.dp else 0.dp
            ) {
                Box(modifier = Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                    FaviconImage(
                        url = item.faviconUrl,
                        contentDescription = "${item.title} Logo",
                        fallbackText = item.initial,
                        fallbackColor = Color(item.colorHex),
                        iconSize = 28.dp
                    )
                }
            }

            DropdownMenu(
                expanded = showContextMenu,
                onDismissRequest = { showContextMenu = false },
                modifier = Modifier.testTag("bookmark_context_menu")
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_edit), fontSize = 14.sp, fontWeight = FontWeight.Medium) },
                    leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onEdit() },
                    modifier = Modifier.testTag("menu_action_edit_bookmark")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onDelete() },
                    modifier = Modifier.testTag("menu_action_delete_bookmark")
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_remove), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface) },
                    leadingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove from Home", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)) },
                    onClick = { showContextMenu = false; onRemove() },
                    modifier = Modifier.testTag("menu_action_remove_bookmark")
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = item.title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
