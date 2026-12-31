package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.FaviconImage
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.SquareIconButton
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.extractDomain
import com.example.ui.components.rememberBouncyClickAnimation
import com.example.ui.components.bouncyScale
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.frostedSurface

private const val ROOT_FOLDER_ID = "folder-all"
private const val MOBILE_FOLDER_ID = "folder-mobile"
private const val MAX_VISUAL_TREE_DEPTH = 5

private data class FolderTreeNode(
    val folder: BookmarkFolder,
    val depth: Int,
    val hasChildren: Boolean,
    val isExpanded: Boolean,
    val isLastChild: Boolean,
    val ancestorHasMore: List<Boolean>
)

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
    onImportFromFile: ((targetFolderId: String, targetFolderName: String) -> Unit)? = null,
    onDeleteFolders: (Set<String>) -> Unit = { ids -> ids.forEach(onDeleteFolder) },
    onCreateSubfolder: (name: String, colorHex: Long, parentFolderId: String) -> Unit = { name, color, _ ->
        onCreateFolder(name, color)
    },
    onRenameFolder: (folderId: String, newName: String, newColorHex: Long) -> Unit = { _, _, _ -> },
    onMoveFolder: (folderId: String, newParentFolderId: String?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var isSelectionMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var isFolderSelectionMode by remember { mutableStateOf(false) }
    val selectedFolderIds = remember { mutableStateListOf<String>() }
    val expandedFolderIds = remember { mutableStateMapOf<String, Boolean>() }

    var pendingDeleteFolderIds by remember { mutableStateOf<Set<String>?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var createFolderParent by remember { mutableStateOf<BookmarkFolder?>(null) }
    var folderToRename by remember { mutableStateOf<BookmarkFolder?>(null) }
    var folderToMove by remember { mutableStateOf<BookmarkFolder?>(null) }
    var addBookmarkInitialFolderId by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showTopOverflowMenu by remember { mutableStateOf(false) }
    var bookmarkToMove by remember { mutableStateOf<BookmarkItem?>(null) }

    val visibleFolders = remember(folders) {
        folders.filter { it.id != ROOT_FOLDER_ID }.distinctBy { it.id }
    }
    val folderById = remember(visibleFolders) {
        visibleFolders.associateBy { it.id }
    }
    val childrenByParent = remember(visibleFolders, folderById) {
        val grouped = LinkedHashMap<String?, MutableList<BookmarkFolder>>()
        visibleFolders.forEach { folder ->
            val rawParent = folder.parentFolderId?.trim()?.takeIf { it.isNotEmpty() && it != ROOT_FOLDER_ID }
            val resolvedParent = if (rawParent != null && rawParent != folder.id && folderById.containsKey(rawParent)) {
                rawParent
            } else {
                null
            }
            grouped.getOrPut(resolvedParent) { mutableListOf() }.add(folder)
        }
        grouped
    }

    val currentFolder = remember(selectedFolderId, folderById) {
        if (selectedFolderId.isBlank() || selectedFolderId == ROOT_FOLDER_ID) null else folderById[selectedFolderId]
    }
    val isAtRoot = currentFolder == null

    val deletableFolders = remember(visibleFolders) {
        visibleFolders.filter { it.id != MOBILE_FOLDER_ID }
    }
    val fallbackFolderName = remember(visibleFolders) {
        visibleFolders.firstOrNull { it.id == MOBILE_FOLDER_ID }?.name ?: "Mobile Bookmarks"
    }

    val breadcrumbs = remember(currentFolder, folderById) {
        val chain = ArrayList<BookmarkFolder>()
        var cursor = currentFolder
        val visited = HashSet<String>()
        while (cursor != null && visited.add(cursor.id)) {
            chain.add(cursor)
            val parentId = cursor.parentFolderId?.takeIf { it.isNotBlank() && it != ROOT_FOLDER_ID }
            cursor = parentId?.let { folderById[it] }
        }
        chain.reverse()
        chain
    }

    val directBookmarkCounts = remember(bookmarks) {
        val counts = HashMap<String, Int>()
        bookmarks.distinctBy { it.id }.forEach { bm ->
            counts[bm.folderId] = (counts[bm.folderId] ?: 0) + 1
        }
        counts
    }

    fun buildSubtreeNodes(rootParentId: String?): List<FolderTreeNode> {
        val result = ArrayList<FolderTreeNode>()
        val visited = HashSet<String>()
        fun visit(parentId: String?, depth: Int, ancestorHasMore: List<Boolean>) {
            val children = childrenByParent[parentId].orEmpty()
            children.forEachIndexed { index, child ->
                if (!visited.add(child.id)) return@forEachIndexed
                val hasChildren = !childrenByParent[child.id].isNullOrEmpty()
                val isExpanded = expandedFolderIds[child.id] ?: false
                val isLastChild = index == children.lastIndex
                result.add(
                    FolderTreeNode(
                        folder = child,
                        depth = depth,
                        hasChildren = hasChildren,
                        isExpanded = isExpanded,
                        isLastChild = isLastChild,
                        ancestorHasMore = ancestorHasMore
                    )
                )
                if (hasChildren && isExpanded) {
                    val nextAncestors = if (depth == 0) emptyList() else ancestorHasMore + (!isLastChild)
                    visit(child.id, depth + 1, nextAncestors)
                }
            }
        }
        visit(rootParentId, depth = 0, ancestorHasMore = emptyList())
        return result
    }

    val activeSearch = isSearching && searchQuery.isNotBlank()
    val folderTreeNodes = remember(
        visibleFolders,
        childrenByParent,
        currentFolder?.id,
        activeSearch,
        searchQuery,
        expandedFolderIds.toMap()
    ) {
        if (activeSearch) {
            visibleFolders
                .filter { it.name.contains(searchQuery, ignoreCase = true) }
                .mapIndexed { idx, folder ->
                    FolderTreeNode(
                        folder = folder,
                        depth = 0,
                        hasChildren = false,
                        isExpanded = false,
                        isLastChild = idx == visibleFolders.lastIndex,
                        ancestorHasMore = emptyList()
                    )
                }
        } else {
            buildSubtreeNodes(currentFolder?.id)
        }
    }

    // Never show an "All Bookmarks" flat list at root. Show bookmarks only inside a selected folder or during search.
    val visibleBookmarks = remember(bookmarks, currentFolder?.id, activeSearch, searchQuery) {
        val unique = bookmarks.distinctBy { it.id }
        when {
            activeSearch -> unique.filter { bm ->
                bm.title.contains(searchQuery, ignoreCase = true) ||
                    bm.url.contains(searchQuery, ignoreCase = true)
            }
            currentFolder != null -> unique.filter { it.folderId == currentFolder.id }
            else -> emptyList()
        }
    }

    val directChildFolderCount = remember(currentFolder?.id, childrenByParent) {
        childrenByParent[currentFolder?.id]?.size ?: 0
    }

    val navigateUp: () -> Unit = {
        when {
            isFolderSelectionMode -> {
                isFolderSelectionMode = false
                selectedFolderIds.clear()
            }
            isSelectionMode -> {
                isSelectionMode = false
                selectedIds.clear()
            }
            isSearching -> {
                isSearching = false
                searchQuery = ""
            }
            !isAtRoot -> {
                val parentId = currentFolder?.parentFolderId?.takeIf { folderById.containsKey(it) }
                onSelectFolder(parentId ?: ROOT_FOLDER_ID)
            }
            else -> onClose()
        }
    }

    val appTheme = LocalAppTheme.current

    PredictiveBackSurface(
        enabled = true,
        onBack = navigateUp,
        modifier = modifier.fillMaxSize()
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().testTag("bookmark_screen"),
            color = appTheme.background,
            tonalElevation = 0.dp
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                Column(modifier = Modifier.fillMaxWidth().background(appTheme.topBarBg)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            BouncyIconButton(
                                onClick = navigateUp,
                                modifier = Modifier.size(48.dp).testTag("bookmark_back_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (isSelectionMode || isFolderSelectionMode) "Cancel selection" else "Back",
                                    tint = appTheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            when {
                                isFolderSelectionMode -> Text(
                                    "${selectedFolderIds.size} folder${if (selectedFolderIds.size == 1) "" else "s"} selected",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                isSelectionMode -> Text(
                                    "${selectedIds.size} selected",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                isSearching -> OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search bookmarks & folders...", fontSize = 14.sp) },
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
                                else -> Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentFolder?.name ?: stringResource(R.string.bookmark_menu_title),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 19.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitle = if (isAtRoot) {
                                        "${visibleFolders.size} folder${if (visibleFolders.size == 1) "" else "s"}"
                                    } else {
                                        val parts = buildList {
                                            if (directChildFolderCount > 0) {
                                                add("$directChildFolderCount folder${if (directChildFolderCount == 1) "" else "s"}")
                                            }
                                            add("${visibleBookmarks.size} item${if (visibleBookmarks.size == 1) "" else "s"}")
                                        }
                                        parts.joinToString(" · ")
                                    }
                                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (isFolderSelectionMode) {
                                SquareIconButton(
                                    icon = Icons.Filled.SelectAll,
                                    contentDescription = "Select All Folders",
                                    onClick = {
                                        if (selectedFolderIds.size == deletableFolders.size) {
                                            selectedFolderIds.clear()
                                        } else {
                                            selectedFolderIds.clear()
                                            selectedFolderIds.addAll(deletableFolders.map { it.id })
                                        }
                                    },
                                    testTag = "bookmark_select_all_folders"
                                )
                                SquareIconButton(
                                    icon = Icons.Filled.Delete,
                                    contentDescription = "Delete Selected Folders",
                                    iconTint = MaterialTheme.colorScheme.error,
                                    bgColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f),
                                    onClick = {
                                        if (selectedFolderIds.isNotEmpty()) {
                                            pendingDeleteFolderIds = selectedFolderIds.toSet()
                                        }
                                    },
                                    testTag = "bookmark_delete_selected_folders"
                                )
                            } else if (isSelectionMode) {
                                SquareIconButton(
                                    icon = Icons.Filled.SelectAll,
                                    contentDescription = "Select All",
                                    onClick = {
                                        if (selectedIds.size == visibleBookmarks.size) selectedIds.clear()
                                        else {
                                            selectedIds.clear()
                                            selectedIds.addAll(visibleBookmarks.map { it.id })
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
                                SquareIconButton(
                                    icon = Icons.Filled.Search,
                                    contentDescription = "Search Bookmarks",
                                    onClick = { isSearching = true },
                                    testTag = "bookmark_search_btn"
                                )
                                SquareIconButton(
                                    icon = Icons.Filled.CreateNewFolder,
                                    contentDescription = stringResource(R.string.bookmark_create_folder),
                                    iconTint = MaterialTheme.colorScheme.secondary,
                                    bgColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.8f),
                                    onClick = {
                                        createFolderParent = currentFolder
                                        showCreateFolderDialog = true
                                    },
                                    testTag = "bookmark_top_create_folder_btn"
                                )
                                Box {
                                    SquareIconButton(
                                        icon = Icons.Filled.MoreVert,
                                        contentDescription = "Bookmark Options",
                                        onClick = { showTopOverflowMenu = true },
                                        testTag = "bookmark_top_overflow_menu"
                                    )
                                    BrowsonDropdownMenu(
                                        expanded = showTopOverflowMenu,
                                        onDismissRequest = { showTopOverflowMenu = false }
                                    ) {
                                        BouncyDropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (currentFolder != null) stringResource(R.string.bookmark_new_subfolder)
                                                    else stringResource(R.string.bookmark_create_folder)
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopOverflowMenu = false
                                                createFolderParent = currentFolder
                                                showCreateFolderDialog = true
                                            }
                                        )
                                        BouncyDropdownMenuItem(
                                            text = { Text(stringResource(R.string.add_bookmark)) },
                                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopOverflowMenu = false
                                                addBookmarkInitialFolderId = currentFolder?.id ?: MOBILE_FOLDER_ID
                                            }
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
                                        if (deletableFolders.isNotEmpty()) {
                                            BouncyDropdownMenuItem(
                                                text = { Text(stringResource(R.string.bookmark_select_folders)) },
                                                leadingIcon = { Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showTopOverflowMenu = false
                                                    isSelectionMode = false
                                                    selectedIds.clear()
                                                    selectedFolderIds.clear()
                                                    isFolderSelectionMode = true
                                                },
                                                modifier = Modifier.testTag("bookmark_select_folders_menu_item")
                                            )
                                        }
                                        if (currentFolder != null && currentFolder.id != MOBILE_FOLDER_ID) {
                                            BouncyDropdownMenuItem(
                                                text = { Text("Delete Folder '${currentFolder.name}'", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showTopOverflowMenu = false
                                                    pendingDeleteFolderIds = setOf(currentFolder.id)
                                                }
                                            )
                                        }
                                        if (!isAtRoot) {
                                            BouncyDropdownMenuItem(
                                                text = { Text("Clear Folder Bookmarks", color = MaterialTheme.colorScheme.error) },
                                                leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                                onClick = { showTopOverflowMenu = false; showClearConfirmDialog = true }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
                }

                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    val contentMaxWidth = adaptiveMaxContentWidth(computeWindowWidthClass(maxWidth), compactFallback = maxWidth)
                    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (!isAtRoot && !activeSearch) {
                            FolderBreadcrumbBar(
                                breadcrumbs = breadcrumbs,
                                contentMaxWidth = contentMaxWidth,
                                onSelectRoot = {
                                    isSelectionMode = false
                                    selectedIds.clear()
                                    onSelectFolder(ROOT_FOLDER_ID)
                                },
                                onSelectFolder = { folderId ->
                                    isSelectionMode = false
                                    selectedIds.clear()
                                    onSelectFolder(folderId)
                                }
                            )
                            HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
                        }

                        val isListEmpty = folderTreeNodes.isEmpty() && visibleBookmarks.isEmpty()
                        if (isListEmpty) {
                            Box(
                                modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize().padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                        modifier = Modifier.size(72.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isAtRoot) Icons.Filled.Folder else Icons.Filled.Bookmark,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = when {
                                            activeSearch -> "No matching folders or bookmarks"
                                            isAtRoot -> stringResource(R.string.bookmark_no_folders)
                                            else -> stringResource(R.string.bookmark_empty)
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 15.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (isAtRoot && !activeSearch) {
                                            BouncyButton(
                                                onClick = {
                                                    createFolderParent = null
                                                    showCreateFolderDialog = true
                                                },
                                                shape = RoundedCornerShape(20.dp)
                                            ) {
                                                Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(stringResource(R.string.bookmark_create_folder))
                                            }
                                        } else if (!activeSearch) {
                                            BouncyButton(
                                                onClick = { addBookmarkInitialFolderId = currentFolder?.id ?: MOBILE_FOLDER_ID },
                                                shape = RoundedCornerShape(20.dp)
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Add Bookmark")
                                            }
                                        }
                                        if (!activeSearch) {
                                            BouncyButton(
                                                onClick = { showImportDialog = true },
                                                shape = RoundedCornerShape(20.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                                )
                                            ) {
                                                Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Import")
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            LazyColumn(
                                modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize().testTag("bookmark_list"),
                                contentPadding = PaddingValues(top = 2.dp, bottom = 12.dp + navBottomPadding),
                                verticalArrangement = Arrangement.spacedBy(0.dp)
                            ) {
                                if (folderTreeNodes.isNotEmpty()) {
                                    items(folderTreeNodes, key = { "folder:${it.folder.id}" }) { node ->
                                        val folder = node.folder
                                        val isAnchor = folder.id == MOBILE_FOLDER_ID
                                        val subfolderCount = childrenByParent[folder.id]?.size ?: 0
                                        val itemCount = directBookmarkCounts[folder.id] ?: 0
                                        val isSelectedForDelete = isFolderSelectionMode && folder.id in selectedFolderIds

                                        FolderRowItem(
                                            node = node,
                                            subfolderCount = subfolderCount,
                                            bookmarkCount = itemCount,
                                            isAnchor = isAnchor,
                                            isSelectionMode = isFolderSelectionMode,
                                            isSelectedForDelete = isSelectedForDelete,
                                            onToggleExpand = {
                                                expandedFolderIds[folder.id] = !(expandedFolderIds[folder.id] ?: false)
                                            },
                                            onClick = {
                                                if (isFolderSelectionMode) {
                                                    if (!isAnchor) {
                                                        if (folder.id in selectedFolderIds) selectedFolderIds.remove(folder.id)
                                                        else selectedFolderIds.add(folder.id)
                                                    }
                                                } else {
                                                    isSelectionMode = false
                                                    selectedIds.clear()
                                                    onSelectFolder(folder.id)
                                                }
                                            },
                                            onLongClick = {
                                                if (!isAnchor) {
                                                    isSelectionMode = false
                                                    selectedIds.clear()
                                                    isFolderSelectionMode = true
                                                    if (folder.id in selectedFolderIds) selectedFolderIds.remove(folder.id)
                                                    else selectedFolderIds.add(folder.id)
                                                }
                                            },
                                            onNewSubfolder = {
                                                createFolderParent = folder
                                                showCreateFolderDialog = true
                                            },
                                            onAddBookmark = {
                                                addBookmarkInitialFolderId = folder.id
                                            },
                                            onRename = { folderToRename = folder },
                                            onMove = { folderToMove = folder },
                                            onDelete = { pendingDeleteFolderIds = setOf(folder.id) }
                                        )
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = appTheme.cardBorder.copy(alpha = 0.6f),
                                            modifier = Modifier.padding(start = 58.dp + (minOf(node.depth, MAX_VISUAL_TREE_DEPTH) * 20).dp)
                                        )
                                    }
                                }

                                if (visibleBookmarks.isNotEmpty()) {
                                    items(visibleBookmarks, key = { "bm:${it.id}" }) { item ->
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
                                                isFolderSelectionMode = false
                                                selectedFolderIds.clear()
                                                isSelectionMode = true
                                                if (item.id !in selectedIds) selectedIds.add(item.id)
                                            },
                                            onSendClick = { sendBookmark(context, item) },
                                            onAddToSpeedDial = {
                                                val added = onAddToSpeedDial(item)
                                                AppNotificationBus.show(
                                                    if (added) "Added '${item.title}' to Speed Dials" else "Already in Speed Dials"
                                                )
                                            },
                                            onEditClick = { onEditBookmark(item) },
                                            onDeleteClick = { onDeleteBookmarks(setOf(item.id)) },
                                            onMoveClick = { bookmarkToMove = item }
                                        )
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = appTheme.cardBorder.copy(alpha = 0.7f),
                                            modifier = Modifier.padding(start = 58.dp)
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

    if (showCreateFolderDialog) {
        val parent = createFolderParent
        CreateFolderDialog(
            parentFolderName = parent?.name,
            onDismiss = {
                showCreateFolderDialog = false
                createFolderParent = null
            },
            onConfirm = { name, colorHex ->
                if (parent != null) {
                    onCreateSubfolder(name, colorHex, parent.id)
                    expandedFolderIds[parent.id] = true
                    AppNotificationBus.show("Subfolder '$name' created inside '${parent.name}'")
                } else {
                    onCreateFolder(name, colorHex)
                    AppNotificationBus.show("Folder '$name' created")
                }
                showCreateFolderDialog = false
                createFolderParent = null
            }
        )
    }

    folderToRename?.let { folder ->
        RenameFolderDialog(
            folder = folder,
            onDismiss = { folderToRename = null },
            onConfirm = { newName, newColorHex ->
                onRenameFolder(folder.id, newName, newColorHex)
                folderToRename = null
                AppNotificationBus.show("Renamed folder to '$newName'")
            }
        )
    }

    folderToMove?.let { folder ->
        MoveFolderDialog(
            folder = folder,
            folders = visibleFolders,
            onDismiss = { folderToMove = null },
            onMove = { newParentId ->
                onMoveFolder(folder.id, newParentId)
                if (newParentId != null) {
                    expandedFolderIds[newParentId] = true
                }
                val destName = newParentId?.let { folderById[it]?.name } ?: "Root"
                folderToMove = null
                AppNotificationBus.show("Moved '${folder.name}' to $destName")
            }
        )
    }

    if (showImportDialog) {
        ImportBookmarksDialog(
            folders = visibleFolders,
            onDismiss = { showImportDialog = false },
            onImport = { content, fId, fName ->
                val count = onImportBookmarks(content, fId, fName)
                showImportDialog = false
                AppNotificationBus.show("Successfully imported $count bookmarks", durationMs = 2800L)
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
                    if (deleteAllInView) "Are you sure you want to clear all bookmarks in this folder?"
                    else "Are you sure you want to delete ${selectedIds.size} selected bookmark${if (selectedIds.size == 1) "" else "s"}?"
                )
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        val idsToDelete = if (deleteAllInView) {
                            visibleBookmarks.map { it.id }.toSet().takeIf { it.isNotEmpty() }
                        } else {
                            selectedIds.toSet()
                        }
                        if (idsToDelete != null) {
                            onDeleteBookmarks(idsToDelete)
                        }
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

    pendingDeleteFolderIds?.let { idsToDelete ->
        val matchingFolders = visibleFolders.filter { it.id in idsToDelete && it.id != MOBILE_FOLDER_ID }
        val namesSummary = when {
            matchingFolders.isEmpty() -> ""
            matchingFolders.size == 1 -> "'${matchingFolders.first().name}'"
            matchingFolders.size <= 5 -> matchingFolders.joinToString(", ") { "'${it.name}'" }
            else -> "${matchingFolders.size} folders"
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteFolderIds = null },
            title = {
                Text(
                    if (matchingFolders.size == 1) "Delete folder?"
                    else stringResource(R.string.bookmark_delete_folders_confirm),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                val hint = stringResource(R.string.bookmark_delete_folders_hint, fallbackFolderName)
                Text(
                    if (namesSummary.isNotBlank()) "Delete $namesSummary? $hint" else hint
                )
            },
            confirmButton = {
                BouncyTextButton(
                    onClick = {
                        val validIds = matchingFolders.map { it.id }.toSet()
                        if (validIds.isNotEmpty()) {
                            onDeleteFolders(validIds)
                            AppNotificationBus.show(
                                if (validIds.size == 1) "Deleted 1 folder"
                                else "Deleted ${validIds.size} folders"
                            )
                            if (currentFolder?.id in validIds) {
                                onSelectFolder(ROOT_FOLDER_ID)
                            }
                        }
                        selectedFolderIds.clear()
                        isFolderSelectionMode = false
                        pendingDeleteFolderIds = null
                    },
                    modifier = Modifier.testTag("confirm_delete_folders")
                ) {
                    Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                BouncyTextButton(onClick = { pendingDeleteFolderIds = null }) { Text(stringResource(R.string.dialog_cancel)) }
            }
        )
    }

    addBookmarkInitialFolderId?.let { initialId ->
        AddBookmarkWithFolderDialog(
            folders = visibleFolders,
            initialFolderId = initialId.takeIf { folderById.containsKey(it) } ?: MOBILE_FOLDER_ID,
            onDismiss = { addBookmarkInitialFolderId = null },
            onConfirm = { title, url, fId, fName ->
                onAddBookmark(title, url, fId, fName)
                addBookmarkInitialFolderId = null
                AppNotificationBus.show("Added bookmark '$title'")
            }
        )
    }

    bookmarkToMove?.let { bm ->
        MoveBookmarkFolderDialog(
            bookmark = bm,
            folders = visibleFolders,
            onDismiss = { bookmarkToMove = null },
            onMove = { newFolderId, newFolderName ->
                onMoveBookmark(bm.id, newFolderId, newFolderName)
                bookmarkToMove = null
                AppNotificationBus.show("Moved to '$newFolderName'")
            }
        )
    }
}

@Composable
private fun FolderBreadcrumbBar(
    breadcrumbs: List<BookmarkFolder>,
    contentMaxWidth: Dp,
    onSelectRoot: () -> Unit,
    onSelectFolder: (String) -> Unit
) {
    val appTheme = LocalAppTheme.current
    Box(
        modifier = Modifier.fillMaxWidth().background(appTheme.topBarBg),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = contentMaxWidth)
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onSelectRoot)
                    .padding(horizontal = 8.dp)
                    .testTag("bookmark_breadcrumb_root"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.bookmark_menu_title),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1
                    )
                }
            }
            breadcrumbs.forEachIndexed { index, folder ->
                val isLast = index == breadcrumbs.lastIndex
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(16.dp)
                )
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clickable(enabled = !isLast) { onSelectFolder(folder.id) }
                        .padding(horizontal = 6.dp)
                        .testTag("bookmark_breadcrumb_${folder.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = folder.name,
                        fontSize = 13.sp,
                        fontWeight = if (isLast) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isLast) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FolderRowItem(
    node: FolderTreeNode,
    subfolderCount: Int,
    bookmarkCount: Int,
    isAnchor: Boolean,
    isSelectionMode: Boolean,
    isSelectedForDelete: Boolean,
    onToggleExpand: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onNewSubfolder: () -> Unit,
    onAddBookmark: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit
) {
    val folder = node.folder
    val appTheme = LocalAppTheme.current
    var showMenu by remember { mutableStateOf(false) }
    val visualDepth = minOf(node.depth, MAX_VISUAL_TREE_DEPTH)
    val indentStep = 20.dp
    val treeLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)
    val chevronRotation by animateFloatAsState(
        targetValue = if (node.isExpanded) 90f else 0f,
        label = "folder_chevron_rotation"
    )

    val countSummary = buildList {
        if (subfolderCount > 0) add("$subfolderCount folder${if (subfolderCount == 1) "" else "s"}")
        if (bookmarkCount > 0) add("$bookmarkCount item${if (bookmarkCount == 1) "" else "s"}")
    }.joinToString(" · ").ifEmpty { "Empty" }

    val rowBg = when {
        isSelectedForDelete -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        node.depth > 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.16f)
        else -> Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .background(rowBg)
            .drawBehind {
                if (visualDepth > 0) {
                    val stepPx = indentStep.toPx()
                    val strokePx = 1.25.dp.toPx()
                    val baseOffsetPx = 22.dp.toPx()
                    for (lvl in 0 until visualDepth - 1) {
                        if (node.ancestorHasMore.getOrNull(lvl) == true) {
                            val x = baseOffsetPx + lvl * stepPx
                            drawLine(
                                color = treeLineColor,
                                start = Offset(x, 0f),
                                end = Offset(x, size.height),
                                strokeWidth = strokePx
                            )
                        }
                    }
                    val branchX = baseOffsetPx + (visualDepth - 1) * stepPx
                    val midY = size.height / 2f
                    drawLine(
                        color = treeLineColor,
                        start = Offset(branchX, 0f),
                        end = Offset(branchX, if (node.isLastChild) midY else size.height),
                        strokeWidth = strokePx
                    )
                    drawLine(
                        color = treeLineColor,
                        start = Offset(branchX, midY),
                        end = Offset(branchX + stepPx * 0.65f, midY),
                        strokeWidth = strokePx
                    )
                }
            }
            .alpha(if (isSelectionMode && isAnchor) 0.5f else 1f)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 6.dp + (indentStep * visualDepth), end = 2.dp)
            .testTag("bookmark_folder_row_${folder.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isAnchor) {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color(folder.colorHex).copy(alpha = 0.6f),
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (isSelectedForDelete) Icons.Filled.CheckCircle else Icons.Filled.Folder,
                        contentDescription = if (isSelectedForDelete) "Selected for deletion" else null,
                        tint = if (isSelectedForDelete) MaterialTheme.colorScheme.error else Color(folder.colorHex),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        } else {
            if (node.hasChildren) {
                IconButton(
                    onClick = onToggleExpand,
                    modifier = Modifier.testTag("bookmark_folder_toggle_${folder.id}")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(
                            if (node.isExpanded) R.string.bookmark_collapse_folder else R.string.bookmark_expand_folder
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp).rotate(chevronRotation)
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(8.dp))
            }

            Surface(
                modifier = Modifier.size(34.dp),
                shape = RoundedCornerShape(9.dp),
                color = Color(folder.colorHex).copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Color(folder.colorHex).copy(alpha = 0.30f))
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (node.isExpanded && node.hasChildren) Icons.Filled.FolderOpen else Icons.Filled.Folder,
                        contentDescription = null,
                        tint = Color(folder.colorHex),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text(
                text = folder.name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = if (isSelectedForDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = countSummary,
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!isSelectionMode) {
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.testTag("bookmark_folder_menu_${folder.id}")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.bookmark_folder_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                BrowsonDropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    BouncyDropdownMenuItem(
                        text = { Text(stringResource(R.string.bookmark_new_subfolder)) },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { showMenu = false; onNewSubfolder() }
                    )
                    BouncyDropdownMenuItem(
                        text = { Text(stringResource(R.string.add_bookmark)) },
                        leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { showMenu = false; onAddBookmark() }
                    )
                    BouncyDropdownMenuItem(
                        text = { Text(stringResource(R.string.bookmark_rename_folder)) },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        onClick = { showMenu = false; onRename() }
                    )
                    if (!isAnchor) {
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.bookmark_move_folder)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { showMenu = false; onMove() }
                        )
                        BouncyDropdownMenuItem(
                            text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = { showMenu = false; onDelete() }
                        )
                    }
                }
            }
        }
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

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) appTheme.primary.copy(alpha = 0.10f) else Color.Transparent)
            .combinedClickable(onClick = onItemClick, onLongClick = onLongClick)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
            .testTag("bookmark_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSelectionMode) {
            Checkbox(
                checked = isSelected,
                onCheckedChange = { onItemClick() },
                colors = CheckboxDefaults.colors(checkedColor = appTheme.primary),
                modifier = Modifier.padding(end = 6.dp)
            )
        } else {
            WebsiteFaviconBadge(item = item, size = 34.dp)
            Spacer(modifier = Modifier.width(12.dp))
        }

        Column(modifier = Modifier.weight(1f).padding(vertical = 2.dp)) {
            Text(
                text = item.title,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = extractDomain(item.url),
                fontSize = 12.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!isSelectionMode) {
            Box {
                IconButton(
                    onClick = { showItemMenu = true },
                    modifier = Modifier.testTag("bookmark_row_menu_${item.id}")
                ) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Bookmark Options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                BrowsonDropdownMenu(
                    expanded = showItemMenu,
                    onDismissRequest = { showItemMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.bookmark_copy_link)) },
                        leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) },
                        onClick = {
                            showItemMenu = false
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Bookmark URL", item.url))
                            AppNotificationBus.show(context.getString(R.string.history_link_copied))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Send") },
                        leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                        onClick = { showItemMenu = false; onSendClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Home") },
                        leadingIcon = { Icon(Icons.Filled.Home, null, Modifier.size(18.dp)) },
                        onClick = { showItemMenu = false; onAddToSpeedDial() }
                    )
                    DropdownMenuItem(
                        text = { Text("Move to Folder") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, null, Modifier.size(18.dp)) },
                        onClick = { showItemMenu = false; onMoveClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        leadingIcon = { Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)) },
                        onClick = { showItemMenu = false; onEditClick() }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                        onClick = { showItemMenu = false; onDeleteClick() }
                    )
                }
            }
        }
    }
}

@Composable
private fun WebsiteFaviconBadge(item: BookmarkItem, size: Dp) {
    val websiteFirstLetter = remember(item.url, item.title, item.initial) {
        val domainChar = extractDomain(item.url)
            .trim()
            .firstOrNull { it.isLetterOrDigit() }
            ?.uppercaseChar()
            ?.toString()
        domainChar
            ?: item.initial.trim().firstOrNull()?.uppercaseChar()?.toString()
            ?: item.title.trim().firstOrNull()?.uppercaseChar()?.toString()
            ?: "W"
    }
    Surface(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(9.dp))
            .testTag("bookmark_icon_${item.id}"),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
    ) {
        Box(contentAlignment = Alignment.Center) {
            FaviconImage(
                url = item.faviconUrl,
                contentDescription = "${item.title} icon",
                fallbackText = websiteFirstLetter,
                fallbackColor = Color(item.colorHex),
                iconSize = size * 0.62f,
                fallbackCornerRadius = 6.dp
            )
        }
    }
}

private val FOLDER_PALETTE = listOf(0xFF10B981, 0xFF3B82F6, 0xFF8B5CF6, 0xFFF59E0B, 0xFFEC4899, 0xFF06B6D4, 0xFFEF4444)

private fun flattenFoldersForPicker(folders: List<BookmarkFolder>): List<Pair<BookmarkFolder, Int>> {
    val valid = folders.filter { it.id != ROOT_FOLDER_ID }.distinctBy { it.id }
    val byId = valid.associateBy { it.id }
    val children = LinkedHashMap<String?, MutableList<BookmarkFolder>>()
    valid.forEach { folder ->
        val rawParent = folder.parentFolderId?.takeIf { it.isNotBlank() && it != ROOT_FOLDER_ID && it != folder.id }
        val resolved = rawParent?.takeIf { byId.containsKey(it) }
        children.getOrPut(resolved) { mutableListOf() }.add(folder)
    }
    val out = ArrayList<Pair<BookmarkFolder, Int>>()
    val visited = HashSet<String>()
    fun dfs(parentId: String?, depth: Int) {
        children[parentId].orEmpty().forEach { child ->
            if (visited.add(child.id)) {
                out.add(child to depth)
                dfs(child.id, depth + 1)
            }
        }
    }
    dfs(null, 0)
    return out
}

@Composable
private fun FolderColorRow(selectedColor: Long, onSelect: (Long) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        FOLDER_PALETTE.forEach { colorHex ->
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .bouncyClickable(pressedScale = 0.88f) { onSelect(colorHex) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(colorHex))
                        .border(if (selectedColor == colorHex) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedColor == colorHex) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateFolderDialog(
    parentFolderName: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (String, Long) -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(FOLDER_PALETTE[0]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (parentFolderName != null) stringResource(R.string.bookmark_new_subfolder)
                else stringResource(R.string.bookmark_create_folder),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (parentFolderName != null) {
                    Text(
                        text = "Inside '$parentFolderName'",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(stringResource(R.string.bookmark_folder_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("folder_name_input")
                )
                Text("Pick Folder Color", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FolderColorRow(selectedColor = selectedColor, onSelect = { selectedColor = it })
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = { if (folderName.isNotBlank()) onConfirm(folderName.trim(), selectedColor) },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("confirm_create_folder")
            ) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
    )
}

@Composable
private fun RenameFolderDialog(
    folder: BookmarkFolder,
    onDismiss: () -> Unit,
    onConfirm: (String, Long) -> Unit
) {
    var folderName by remember(folder.id) { mutableStateOf(folder.name) }
    var selectedColor by remember(folder.id) { mutableStateOf(folder.colorHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmark_rename_folder), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text(stringResource(R.string.bookmark_folder_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("folder_rename_input")
                )
                Text("Pick Folder Color", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                FolderColorRow(selectedColor = selectedColor, onSelect = { selectedColor = it })
            }
        },
        confirmButton = {
            BouncyButton(
                onClick = { if (folderName.isNotBlank()) onConfirm(folderName.trim(), selectedColor) },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("confirm_rename_folder")
            ) { Text(stringResource(R.string.dialog_save)) }
        },
        dismissButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
    )
}

@Composable
private fun MoveFolderDialog(
    folder: BookmarkFolder,
    folders: List<BookmarkFolder>,
    onDismiss: () -> Unit,
    onMove: (String?) -> Unit
) {
    val excludedIds = remember(folder.id, folders) {
        val childrenMap = folders.groupBy { it.parentFolderId }
        val excluded = HashSet<String>()
        val queue = ArrayDeque<String>()
        excluded.add(folder.id)
        queue.add(folder.id)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            childrenMap[cur].orEmpty().forEach { child ->
                if (excluded.add(child.id)) queue.add(child.id)
            }
        }
        excluded
    }
    val validTargets = remember(folders, excludedIds) {
        flattenFoldersForPicker(folders.filterNot { it.id in excludedIds })
    }
    val currentParent = folder.parentFolderId?.takeIf { it.isNotBlank() && it != ROOT_FOLDER_ID }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move '${folder.name}'", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .bouncyClickable { onMove(null) }
                        .testTag("move_folder_target_root"),
                    color = if (currentParent == null) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Home, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.bookmark_root_level), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    }
                }
                validTargets.forEach { (target, depth) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .bouncyClickable { onMove(target.id) }
                            .testTag("move_folder_target_${target.id}"),
                        color = if (currentParent == target.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp + (minOf(depth, 4) * 14).dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(target.colorHex), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(target.name, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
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
    val targetFolderId = defaultFolder?.id ?: MOBILE_FOLDER_ID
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
                            AppNotificationBus.show("Copied bookmarks to clipboard")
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
                                AppNotificationBus.show("No app available to share", isError = true)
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
private fun AddBookmarkWithFolderDialog(
    folders: List<BookmarkFolder>,
    initialFolderId: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedFolderId by remember { mutableStateOf(initialFolderId) }
    val hierarchicalFolders = remember(folders) { flattenFoldersForPicker(folders) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_bookmark), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.dialog_title)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_bookmark_title_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.dialog_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("add_bookmark_url_input")
                )
                Text("Save in Folder:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Column(
                    modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    hierarchicalFolders.forEach { (folder, depth) ->
                        val selected = folder.id == selectedFolderId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .bouncyClickable { selectedFolderId = folder.id },
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 10.dp + (minOf(depth, 4) * 14).dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(folder.colorHex), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = folder.name,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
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
private fun MoveBookmarkFolderDialog(
    bookmark: BookmarkItem,
    folders: List<BookmarkFolder>,
    onDismiss: () -> Unit,
    onMove: (String, String) -> Unit
) {
    val hierarchicalFolders = remember(folders) { flattenFoldersForPicker(folders) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move '${bookmark.title}'", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Select destination folder:", fontSize = 13.sp)
                hierarchicalFolders.forEach { (folder, depth) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .bouncyClickable { onMove(folder.id, folder.name) },
                        color = if (bookmark.folderId == folder.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp + (minOf(depth, 4) * 14).dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Folder, contentDescription = null, tint = Color(folder.colorHex), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(folder.name, fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = { BouncyTextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } }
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
        AppNotificationBus.show("No app available to share", isError = true)
    }
}
