package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.FaviconImage
import com.example.ui.components.SquareIconButton
import com.example.ui.components.bouncyClickable
import com.example.ui.components.bouncyCombinedClickable
import com.example.ui.components.bouncyScale
import com.example.ui.components.extractDomain
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.theme.LocalAppTheme

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BookmarkScreen(
    bookmarks: List<BookmarkItem>,
    folders: List<BookmarkFolder>,
    selectedFolderId: String,
    onSelectFolder: (String) -> Unit,
    onCreateFolder: (String, Long) -> Unit,
    onDeleteFolder: (String) -> Unit,
    onNavigateToUrl: (String, String?) -> Unit,
    onDeleteBookmarks: (Set<String>?) -> Unit,
    onAddToSpeedDial: (BookmarkItem) -> Boolean,
    onAddBookmark: (String, String, String?, String?) -> Unit,
    onEditBookmark: (BookmarkItem) -> Unit,
    onMoveBookmark: (String, String, String) -> Unit,
    onImportBookmarks: (String, String, String) -> Int,
    onExportJson: () -> String,
    onExportHtml: () -> String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onExportToFile: ((format: String) -> Unit)? = null,
    onImportFromFile: ((targetFolderId: String, targetFolderName: String) -> Unit)? = null
) {
    val context = LocalContext.current
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var bookmarkToMove by remember { mutableStateOf<BookmarkItem?>(null) }

    BackHandler {
        when {
            isSelectionMode -> { isSelectionMode = false; selectedIds.clear() }
            isSearching -> { isSearching = false; searchQuery = "" }
            else -> onClose()
        }
    }

    val filteredBookmarks = remember(bookmarks, selectedFolderId, searchQuery) {
        bookmarks.filter { bm ->
            val matchesFolder = selectedFolderId == "folder-all" || bm.folderId == selectedFolderId
            val matchesSearch = searchQuery.isBlank() ||
                bm.title.contains(searchQuery, ignoreCase = true) ||
                bm.url.contains(searchQuery, ignoreCase = true)
            matchesFolder && matchesSearch
        }.distinctBy { it.id }
    }

    val appTheme = LocalAppTheme.current

    Surface(modifier = modifier.fillMaxSize().testTag("bookmark_screen"), color = appTheme.background, tonalElevation = 0.dp) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            Column(modifier = Modifier.fillMaxWidth().background(appTheme.topBarBg)) {
                Row(
                    modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        BouncyIconButton(
                            onClick = {
                                when {
                                    isSelectionMode -> { isSelectionMode = false; selectedIds.clear() }
                                    isSearching -> { isSearching = false; searchQuery = "" }
                                    else -> onClose()
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("bookmark_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = if (isSelectionMode) "Cancel selection" else "Back", tint = appTheme.onSurface, modifier = Modifier.size(20.dp))
                        }
                        when {
                            isSelectionMode -> Text("${selectedIds.size} selected", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.primary)
                            isSearching -> OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search bookmarks...", fontSize = 14.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).padding(end = 8.dp).testTag("bookmark_search_input"),
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        BouncyIconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            )
                            else -> Column {
                                Text(stringResource(R.string.bookmark_menu_title), fontWeight = FontWeight.Bold, fontSize = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                                Text("${filteredBookmarks.size} item${if (filteredBookmarks.size == 1) "" else "s"}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isSelectionMode) {
                            SquareIconButton(
                                icon = Icons.Filled.SelectAll,
                                contentDescription = "Select All",
                                onClick = {
                                    if (selectedIds.size == filteredBookmarks.size) selectedIds.clear()
                                    else {
                                        selectedIds.clear()
                                        selectedIds.addAll(filteredBookmarks.map { it.id })
                                    }
                                },
                                testTag = "bookmark_select_all"
                            )
                            SquareIconButton(
                                icon = Icons.Filled.Delete,
                                contentDescription = "Delete Selected",
                                iconTint = MaterialTheme.colorScheme.error,
                                bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                                onClick = { if (selectedIds.isNotEmpty()) showClearConfirmDialog = true },
                                testTag = "bookmark_delete_selected"
                            )
                        } else if (!isSearching) {
                            SquareIconButton(Icons.Filled.Search, "Search Bookmarks", { isSearching = true }, testTag = "bookmark_search_btn")
                            SquareIconButton(
                                icon = Icons.Filled.CreateNewFolder,
                                contentDescription = stringResource(R.string.bookmark_create_folder),
                                iconTint = MaterialTheme.colorScheme.secondary,
                                bgColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                                onClick = { showCreateFolderDialog = true },
                                testTag = "bookmark_top_create_folder_btn"
                            )
                            Box {
                                SquareIconButton(Icons.Filled.MoreVert, "Bookmark Options", { showTopOverflowMenu = true }, testTag = "bookmark_top_overflow_menu")
                                DropdownMenu(expanded = showTopOverflowMenu, onDismissRequest = { showTopOverflowMenu = false }) {
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.bookmark_create_folder)) },
                                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = { showTopOverflowMenu = false; showCreateFolderDialog = true }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.add_bookmark)) },
                                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = { showTopOverflowMenu = false; showAddDialog = true }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.bookmark_import)) },
                                        leadingIcon = { Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = { showTopOverflowMenu = false; showImportDialog = true }
                                    )
                                    BouncyDropdownMenuItem(
                                        text = { Text(stringResource(R.string.bookmark_export)) },
                                        leadingIcon = { Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = { showTopOverflowMenu = false; showExportDialog = true }
                                    )
                                    val selectedFolder = folders.firstOrNull { it.id == selectedFolderId }
                                    if (selectedFolder != null && !selectedFolder.isDefault) {
                                        BouncyDropdownMenuItem(
                                            text = { Text("Delete Folder '${selectedFolder.name}'", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopOverflowMenu = false
                                                onDeleteFolder(selectedFolder.id)
                                            }
                                        )
                                    }
                                    BouncyDropdownMenuItem(
                                        text = { Text("Clear Bookmarks", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                        onClick = { showTopOverflowMenu = false; showClearConfirmDialog = true }
                                    )
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(appTheme.topBarBg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                folders.forEach { folder ->
                    val isSelected = folder.id == selectedFolderId
                    val count = if (folder.id == "folder-all") bookmarks.size else bookmarks.count { it.folderId == folder.id }
                    val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.92f)
                    FilterChip(
                        selected = isSelected,
                        onClick = chipBounce.wrap { onSelectFolder(folder.id) },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(folder.name, fontSize = 12.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium)
                                Spacer(modifier = Modifier.width(6.dp))
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("$count", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        },
                        leadingIcon = { Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(folder.colorHex))) },
                        shape = RoundedCornerShape(16.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .bouncyScale(chipBounce)
                            .testTag("folder_chip_${folder.id}")
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).bouncyClickable { showCreateFolderDialog = true }.testTag("create_folder_chip")
                ) {
                    Row(modifier = Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.bookmark_create_folder), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(folders.firstOrNull { it.id == selectedFolderId }?.name ?: "Bookmarks", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelectionMode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .bouncyClickable {
                                isSelectionMode = !isSelectionMode
                                if (!isSelectionMode) selectedIds.clear()
                            }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isSelectionMode) "Done" else "Select", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (isSelectionMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (filteredBookmarks.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f), modifier = Modifier.size(72.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Filled.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.bookmark_empty), fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            BouncyButton(onClick = { showAddDialog = true }, shape = RoundedCornerShape(20.dp)) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Bookmark")
                            }
                            BouncyButton(
                                onClick = { showImportDialog = true },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)
                            ) {
                                Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Import")
                            }
                        }
                    }
                }
            } else {
                val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("bookmark_list"),
                    contentPadding = PaddingValues(start = 14.dp, top = 14.dp, end = 14.dp, bottom = 14.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredBookmarks, key = { it.id }) { item ->
                        BookmarkRowItem(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = item.id in selectedIds,
                            onItemClick = {
                                if (isSelectionMode) {
                                    if (item.id in selectedIds) selectedIds.remove(item.id) else selectedIds.add(item.id)
                                } else {
                                    onNavigateToUrl(item.url, item.title)
                                    onClose()
                                }
                            },
                            onLongClick = {
                                isSelectionMode = true
                                if (item.id !in selectedIds) selectedIds.add(item.id)
                            },
                            onSendClick = { sendBookmark(context, item) },
                            onAddToSpeedDial = {
                                val added = onAddToSpeedDial(item)
                                Toast.makeText(context, if (added) "Added '${item.title}' to Speed Dials" else "Already in Speed Dials", Toast.LENGTH_SHORT).show()
                            },
                            onEditClick = { onEditBookmark(item) },
                            onDeleteClick = { onDeleteBookmarks(setOf(item.id)) },
                            onMoveClick = { bookmarkToMove = item }
                        )
                    }
                }
            }
        }
    }

    if (showCreateFolderDialog) {
        CreateFolderDialog(
            onDismiss = { showCreateFolderDialog = false },
            onConfirm = { name, colorHex ->
                onCreateFolder(name, colorHex)
                showCreateFolderDialog = false
                Toast.makeText(context, "Folder '$name' created", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showImportDialog) {
        ImportBookmarksDialog(
            folders = folders.filter { it.id != "folder-all" },
            onDismiss = { showImportDialog = false },
            onImport = { content, fId, fName ->
                val count = onImportBookmarks(content, fId, fName)
                showImportDialog = false
                Toast.makeText(context, "Successfully imported $count bookmarks", Toast.LENGTH_LONG).show()
            },
            onImportFromFile = onImportFromFile?.let { handler ->
                { fId, fName ->
                    showImportDialog = false
                    handler(fId, fName)
                }
            }
        )
    }

    if (showExportDialog) {
        ExportBookmarksDialog(
            onDismiss = { showExportDialog = false },
            onExportJson = onExportJson,
            onExportHtml = onExportHtml,
            context = context,
            onExportToFile = onExportToFile
        )
    }

    if (showClearConfirmDialog) {
        val deleteAllInView = selectedIds.isEmpty()
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(stringResource(R.string.bookmark_delete_confirm), fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (deleteAllInView) "Are you sure you want to clear all bookmarks in this view?"
                    else "Are you sure you want to delete ${selectedIds.size} selected bookmark${if (selectedIds.size == 1) "" else "s"}?"
                )
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        onDeleteBookmarks(if (deleteAllInView) null else selectedIds.toSet())
                        selectedIds.clear()
                        isSelectionMode = false
                        showClearConfirmDialog = false
                    },
                    modifier = Modifier.testTag("confirm_delete_bookmarks")
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                BouncyTextButton(onClick = { showClearConfirmDialog = false }) { Text(stringResource(R.string.dialog_cancel)) }
            }
        )
    }

    if (showAddDialog) {
        AddBookmarkWithFolderDialog(
            folders = folders.filter { it.id != "folder-all" },
            initialFolderId = if (selectedFolderId != "folder-all") selectedFolderId else "folder-mobile",
            onDismiss = { showAddDialog = false },
            onConfirm = { title, url, fId, fName ->
                onAddBookmark(title, url, fId, fName)
                showAddDialog = false
                Toast.makeText(context, "Added bookmark '$title'", Toast.LENGTH_SHORT).show()
            }
        )
    }

    bookmarkToMove?.let { bm ->
        MoveBookmarkFolderDialog(
            bookmark = bm,
            folders = folders.filter { it.id != "folder-all" },
            onDismiss = { bookmarkToMove = null },
            onMove = { newFolderId, newFolderName ->
                onMoveBookmark(bm.id, newFolderId, newFolderName)
                bookmarkToMove = null
                Toast.makeText(context, "Moved to '$newFolderName'", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BookmarkRowItem(
    item: BookmarkItem,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onItemClick: () -> Unit,
    onLongClick: () -> Unit,
    onSendClick: () -> Unit,
    onAddToSpeedDial: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onMoveClick: () -> Unit
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    var showItemMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .bouncyCombinedClickable(pressedScale = 0.96f, onClick = onItemClick, onLongClick = onLongClick)
            .testTag("bookmark_item_${item.id}"),
        color = if (isSelected) appTheme.primary.copy(alpha = 0.08f) else appTheme.cardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) appTheme.primary else appTheme.cardBorder),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isSelectionMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onItemClick() }, colors = CheckboxDefaults.colors(checkedColor = appTheme.primary), modifier = Modifier.padding(end = 6.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 68.dp, height = 52.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(item.colorHex).copy(alpha = 0.16f))
                ) {
                    val fallbackBg = Color(item.colorHex).copy(alpha = 0.2f)
                    SubcomposeAsyncImage(
                        model = ImageRequest.Builder(context).data(item.displayPosterUrl).crossfade(false).build(),
                        contentDescription = "${item.title} Poster",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        loading = { Box(Modifier.fillMaxSize().background(fallbackBg)) },
                        error = { Box(Modifier.fillMaxSize().background(fallbackBg)) }
                    )
                    Box(modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)) {
                        WebsiteFaviconBadge(item = item, size = 24.dp)
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
            }

            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(item.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(2.dp))
                Text(extractDomain(item.url), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(3.dp))
                Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
                    Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(item.colorHex), modifier = Modifier.size(10.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(item.folderName, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (!isSelectionMode) {
                Box {
                    BouncyIconButton(onClick = { showItemMenu = true }, modifier = Modifier.testTag("bookmark_row_menu_${item.id}")) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Bookmark Options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = showItemMenu, onDismissRequest = { showItemMenu = false }) {
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.bookmark_copy_link)) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) },
                            onClick = {
                                showItemMenu = false
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("Bookmark URL", item.url))
                                Toast.makeText(context, context.getString(R.string.history_link_copied), Toast.LENGTH_SHORT).show()
                            }
                        )
                        BouncyDropdownMenuItem(text = { Text("Send") }, leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) }, onClick = { showItemMenu = false; onSendClick() })
                        BouncyDropdownMenuItem(text = { Text("Add to Home") }, leadingIcon = { Icon(Icons.Filled.Home, null, Modifier.size(18.dp)) }, onClick = { showItemMenu = false; onAddToSpeedDial() })
                        BouncyDropdownMenuItem(text = { Text("Move to Folder") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, Modifier.size(18.dp)) }, onClick = { showItemMenu = false; onMoveClick() })
                        BouncyDropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)) }, onClick = { showItemMenu = false; onEditClick() })
                        BouncyDropdownMenuItem(text = { Text("Delete", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }, onClick = { showItemMenu = false; onDeleteClick() })
                    }
                }
            }
        }
    }
}

@Composable
private fun WebsiteFaviconBadge(item: BookmarkItem, size: Dp) {
    Surface(
        modifier = Modifier.size(size).clip(RoundedCornerShape(14.dp)),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            FaviconImage(
                url = item.faviconUrl,
                contentDescription = "${item.title} icon",
                fallbackText = item.initial.ifBlank { item.title.take(1) },
                fallbackColor = Color(item.colorHex),
                iconSize = size * 0.55f,
                fallbackCornerRadius = 4.dp
            )
        }
    }
}

@Composable
private fun CreateFolderDialog(onDismiss: () -> Unit, onConfirm: (String, Long) -> Unit) {
    var folderName by remember { mutableStateOf("") }
    val colors = listOf(0xFF10B981, 0xFF3B82F6, 0xFF8B5CF6, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4, 0xFFEF4444)
    var selectedColor by remember { mutableStateOf(colors[0]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmark_create_folder), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(stringResource(R.string.bookmark_folder_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("folder_name_input")
                )
                Text("Pick Folder Color", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    colors.forEach { colorHex ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(colorHex))
                                .border(if (selectedColor == colorHex) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                .bouncyClickable(pressedScale = 0.86f) { selectedColor = colorHex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selectedColor == colorHex) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = { if (folderName.isNotBlank()) onConfirm(folderName, selectedColor) },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_folder")
            ) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
    )
}

@Composable
private fun ImportBookmarksDialog(
    folders: List<BookmarkFolder>,
    onDismiss: () -> Unit,
    onImport: (String, String, String) -> Unit,
    onImportFromFile: ((String, String) -> Unit)? = null
) {
    var importText by remember { mutableStateOf("") }
    val defaultFolder = folders.firstOrNull()
    val targetFolderId = defaultFolder?.id ?: "folder-mobile"
    val targetFolderName = defaultFolder?.name ?: "Mobile Bookmarks"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FileDownload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.bookmark_import_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onImportFromFile != null) {
                    BouncyOutlinedButton(
                        onClick = { onImportFromFile(targetFolderId, targetFolderName) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().testTag("bookmark_import_file_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Choose File (.html / .json)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("Or paste JSON, HTML bookmark format (<a href='...'>), or line-by-line URLs:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text(stringResource(R.string.bookmark_import_hint)) },
                    modifier = Modifier.fillMaxWidth().height(120.dp).testTag("import_text_input")
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).bouncyClickable {
                        importText = """[{"title":"Jetpack Compose Docs","url":"https://developer.android.com/jetpack/compose","folder":"Work & Tools"},{"title":"Kotlin Language","url":"https://kotlinlang.org","folder":"Work & Tools"}]"""
                    }
                ) {
                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.bookmark_import_sample), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = { if (importText.isNotBlank()) onImport(importText, targetFolderId, targetFolderName) },
                enabled = importText.isNotBlank(),
                modifier = Modifier.testTag("confirm_import_bookmarks")
            ) { Text(stringResource(R.string.bookmark_import)) }
        },
        dismissButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
    )
}

@Composable
private fun ExportBookmarksDialog(
    onDismiss: () -> Unit,
    onExportJson: () -> String,
    onExportHtml: () -> String,
    context: Context,
    onExportToFile: ((String) -> Unit)? = null
) {
    var exportFormat by remember { mutableStateOf("JSON") }
    val exportedData = remember(exportFormat) { if (exportFormat == "JSON") onExportJson() else onExportHtml() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.FileUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.bookmark_export_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val jsonBounce = rememberBouncyClickAnimation(pressedScale = 0.92f)
                    val htmlBounce = rememberBouncyClickAnimation(pressedScale = 0.92f)
                    FilterChip(selected = exportFormat == "JSON", onClick = jsonBounce.wrap { exportFormat = "JSON" }, label = { Text("JSON Format") }, modifier = Modifier.weight(1f).bouncyScale(jsonBounce))
                    FilterChip(selected = exportFormat == "HTML", onClick = htmlBounce.wrap { exportFormat = "HTML" }, label = { Text("HTML (Netscape)") }, modifier = Modifier.weight(1f).bouncyScale(htmlBounce))
                }
                OutlinedTextField(
                    value = exportedData,
                    onValueChange = {},
                    readOnly = true,
                    modifier = Modifier.fillMaxWidth().height(150.dp).testTag("export_text_preview")
                )
                if (onExportToFile != null) {
                    BouncyButton(
                        onClick = { onExportToFile(exportFormat) },
                        modifier = Modifier.fillMaxWidth().testTag("bookmark_export_save_file_btn")
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save as ${if (exportFormat == "JSON") ".json" else ".html"} File")
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BouncyButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Bookmarks", exportedData))
                            Toast.makeText(context, "Copied bookmarks to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                    BouncyButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_SUBJECT, "Browson Bookmarks Export")
                                putExtra(Intent.EXTRA_TEXT, exportedData)
                                type = if (exportFormat == "JSON") "application/json" else "text/html"
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Export Bookmarks via"))
                            }.onFailure {
                                Toast.makeText(context, "No app available to share", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
            }
        },
        confirmButton = { BouncyTextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
private fun AddBookmarkWithFolderDialog(folders: List<BookmarkFolder>, initialFolderId: String, onDismiss: () -> Unit, onConfirm: (String, String, String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf(initialFolderId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_bookmark), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(stringResource(R.string.dialog_title)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("add_bookmark_title_input"))
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(stringResource(R.string.dialog_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("add_bookmark_url_input"))
                Text("Save in Folder:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    folders.forEach { f ->
                        val chipBounce = rememberBouncyClickAnimation(pressedScale = 0.92f)
                        FilterChip(selected = f.id == selectedFolderId, onClick = chipBounce.wrap { selectedFolderId = f.id }, label = { Text(f.name, fontSize = 11.sp) }, modifier = Modifier.bouncyScale(chipBounce))
                    }
                }
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = {
                    if (title.isNotBlank() && url.isNotBlank()) {
                        val folderName = folders.firstOrNull { it.id == selectedFolderId }?.name ?: "Mobile Bookmarks"
                        onConfirm(title, url, selectedFolderId, folderName)
                    }
                },
                enabled = title.isNotBlank() && url.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_bookmark_btn")
            ) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
    )
}

@Composable
private fun MoveBookmarkFolderDialog(bookmark: BookmarkItem, folders: List<BookmarkFolder>, onDismiss: () -> Unit, onMove: (String, String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move '${bookmark.title}'", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Select destination folder:", fontSize = 13.sp)
                folders.forEach { folder ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).bouncyClickable { onMove(folder.id, folder.name) }.padding(vertical = 2.dp),
                        color = if (bookmark.folderId == folder.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(folder.colorHex), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(folder.name, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { BouncyTextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun sendBookmark(context: Context, item: BookmarkItem) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        putExtra(Intent.EXTRA_SUBJECT, item.title)
        putExtra(Intent.EXTRA_TEXT, "${item.title}\n${item.url}")
        type = "text/plain"
    }
    runCatching {
        context.startActivity(Intent.createChooser(sendIntent, "Send bookmark via"))
    }.onFailure {
        Toast.makeText(context, "No app available to share", Toast.LENGTH_SHORT).show()
    }
}
