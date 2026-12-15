package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.downloads.BrowserDownloadManager
import com.example.model.DownloadCategory
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.ExtensionPreservingFileNameText
import com.example.ui.components.LiteTopAppBar
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(
    downloadItems: List<DownloadItem>,
    onPauseOrResume: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onClearCompleted: () -> Unit,
    onClearAllDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryDownload: (String) -> Unit = onPauseOrResume,
    onStartNow: (String) -> Unit = {},
    onDeleteDownloads: (Set<String>) -> Unit = { ids -> ids.forEach(onDeleteDownload) },
    onRemoveDownloads: (Set<String>) -> Unit = { ids -> ids.forEach(onDeleteDownload) }
) {
    val context = LocalContext.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<DownloadCategory?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingUndo by remember { mutableStateOf<PendingDownloadUndo?>(null) }
    var pendingUndoSeq by remember { mutableIntStateOf(0) }

    val currentOnDeleteDownload by rememberUpdatedState(onDeleteDownload)
    val currentOnDeleteDownloads by rememberUpdatedState(onDeleteDownloads)
    val currentOnRemoveDownloads by rememberUpdatedState(onRemoveDownloads)
    val currentOnClearCompleted by rememberUpdatedState(onClearCompleted)
    val currentOnClearAllDownloads by rememberUpdatedState(onClearAllDownloads)

    fun commitUndo(action: PendingDownloadUndo) {
        when (action) {
            is PendingDownloadUndo.DeleteOne -> currentOnDeleteDownload(action.id)
            is PendingDownloadUndo.DeleteSelected -> currentOnDeleteDownloads(action.ids)
            is PendingDownloadUndo.RemoveSelected -> currentOnRemoveDownloads(action.ids)
            is PendingDownloadUndo.ClearCompleted -> currentOnClearCompleted()
            is PendingDownloadUndo.ClearAll -> currentOnClearAllDownloads()
        }
    }

    fun scheduleUndo(action: PendingDownloadUndo) {
        pendingUndo?.let { previous -> commitUndo(previous) }
        pendingUndo = action
        pendingUndoSeq++
    }

    LaunchedEffect(pendingUndoSeq) {
        val action = pendingUndo ?: return@LaunchedEffect
        delay(3000L)
        if (pendingUndo === action) {
            pendingUndo = null
            commitUndo(action)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingUndo?.let { action ->
                pendingUndo = null
                commitUndo(action)
            }
        }
    }

    val visibleDownloadItems = remember(downloadItems, pendingUndo) {
        val hiddenIds = pendingUndo?.ids.orEmpty()
        if (hiddenIds.isEmpty()) downloadItems else downloadItems.filterNot { it.id in hiddenIds }
    }
    val existingCategories = remember(visibleDownloadItems) {
        DownloadCategory.values().filter { it != DownloadCategory.ALL && visibleDownloadItems.any { item -> matchesCategory(item, it) } }
    }
    val filteredItems = remember(visibleDownloadItems, selectedCategory) {
        val list = selectedCategory?.let { cat -> visibleDownloadItems.filter { matchesCategory(it, cat) } } ?: visibleDownloadItems
        list.distinctBy { it.id }
    }
    val activeDownloads = remember(visibleDownloadItems) {
        visibleDownloadItems.filter {
            it.status == DownloadStatus.RUNNING ||
                it.status == DownloadStatus.QUEUED ||
                it.isDownloading
        }
    }
    val queuedOrPausedCount = remember(visibleDownloadItems) {
        visibleDownloadItems.count {
            it.status == DownloadStatus.RUNNING ||
                it.status == DownloadStatus.QUEUED ||
                it.status == DownloadStatus.PAUSED ||
                it.isDownloading
        }
    }
    val completedCount = remember(visibleDownloadItems) {
        visibleDownloadItems.count { it.isCompleted }
    }
    val queueCountText = if (queuedOrPausedCount > 0) {
        "$queuedOrPausedCount/${visibleDownloadItems.size}"
    } else {
        "$completedCount"
    }
    val totalActiveDownloaded = activeDownloads.sumOf { it.downloadedBytes.coerceAtLeast(0L) }
    val totalDownloadingSize = activeDownloads.sumOf { maxOf(it.totalBytes, it.downloadedBytes).coerceAtLeast(0L) }
    val totalSpeedBytes = activeDownloads.sumOf { it.speedBytesPerSec }
    val totalRemainingBytes = activeDownloads.sumOf { (it.totalBytes - it.downloadedBytes).coerceAtLeast(0L) }
    val remainingSeconds = if (totalSpeedBytes > 0) totalRemainingBytes / totalSpeedBytes else 0L

    val appTheme = LocalAppTheme.current
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val activeSelectedIds = remember(selectedIds, visibleDownloadItems) {
        val valid = visibleDownloadItems.mapTo(HashSet()) { it.id }
        selectedIds.filterTo(LinkedHashSet()) { it in valid }
    }
    val isSelectionMode = activeSelectedIds.isNotEmpty()

    PredictiveBackSurface(
        enabled = true,
        onBack = {
            if (isSelectionMode) {
                selectedIds = emptySet()
            } else {
                onClose()
            }
        },
        modifier = modifier.fillMaxSize()
    ) {
    Surface(modifier = Modifier.fillMaxSize(), color = appTheme.background, tonalElevation = 0.dp) {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            LiteTopAppBar(
                title = if (isSelectionMode) "${activeSelectedIds.size} selected" else stringResource(R.string.downloads_title),
                onBack = {
                    if (isSelectionMode) {
                        selectedIds = emptySet()
                    } else {
                        onClose()
                    }
                },
                backContentDescription = if (isSelectionMode) "Cancel selection" else "Back",
                backButtonTestTag = "download_back_button",
                actions = {
                    if (isSelectionMode) {
                        BouncyIconButton(
                            onClick = {
                                val ids = activeSelectedIds.toSet()
                                selectedIds = emptySet()
                                if (ids.isNotEmpty()) {
                                    scheduleUndo(PendingDownloadUndo.DeleteSelected(ids))
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("download_selected_delete_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete selected files",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        BouncyIconButton(
                            onClick = {
                                val ids = activeSelectedIds.toSet()
                                selectedIds = emptySet()
                                if (ids.isNotEmpty()) {
                                    scheduleUndo(PendingDownloadUndo.RemoveSelected(ids))
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("download_selected_remove_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RemoveCircleOutline,
                                contentDescription = "Remove selected from list",
                                tint = appTheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        BouncyIconButton(
                            onClick = {
                                val ids = visibleDownloadItems.map { it.id }.toSet()
                                if (ids.isNotEmpty()) {
                                    scheduleUndo(PendingDownloadUndo.ClearAll(ids))
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("download_clear_all_top_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear all downloads", tint = appTheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box {
                        BouncyIconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(48.dp).testTag("download_overflow_menu_btn")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More download options", tint = appTheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                            BouncyDropdownMenuItem(
                                text = { Text("Pause all") },
                                leadingIcon = { Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { onPauseAll(); showOverflowMenu = false }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Resume all") },
                                leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { onResumeAll(); showOverflowMenu = false }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Clear completed") },
                                leadingIcon = { Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showOverflowMenu = false
                                    val ids = visibleDownloadItems.filter { it.isCompleted }.map { it.id }.toSet()
                                    if (ids.isNotEmpty()) {
                                        scheduleUndo(PendingDownloadUndo.ClearCompleted(ids))
                                    }
                                }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Clear all downloads", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                onClick = {
                                    showOverflowMenu = false
                                    val ids = visibleDownloadItems.map { it.id }.toSet()
                                    if (ids.isNotEmpty()) {
                                        scheduleUndo(PendingDownloadUndo.ClearAll(ids))
                                    }
                                }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text("Download settings") },
                                leadingIcon = { Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                onClick = { showOverflowMenu = false; onOpenSettings() }
                            )
                        }
                    }
                }
            )

            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                val contentMaxWidth = adaptiveMaxContentWidth(computeWindowWidthClass(maxWidth), compactFallback = maxWidth)
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxSize()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
                    .testTag("downloads_summary_card"),
                color = appTheme.cardBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, appTheme.cardBorder),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Item 1: Queue / downloaded count
                    Box(
                        modifier = Modifier.testTag("download_summary_count"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = queueCountText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (queuedOrPausedCount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Item 2: Downloaded / total size
                    Box(
                        modifier = Modifier.testTag("download_summary_size"),
                        contentAlignment = Alignment.Center
                    ) {
                        val sizeText = if (activeDownloads.isNotEmpty()) {
                            "${BrowserDownloadManager.formatBytes(totalActiveDownloaded)}/${BrowserDownloadManager.formatBytes(totalDownloadingSize)}"
                        } else {
                            "0 B/0 B"
                        }
                        Text(
                            text = sizeText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Item 3: Remaining time
                    Row(
                        modifier = Modifier.testTag("download_summary_remaining_time"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Timer,
                            contentDescription = "Remaining time",
                            tint = if (activeDownloads.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (activeDownloads.isNotEmpty() && remainingSeconds > 0) formatTime(remainingSeconds) else "--",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Item 4: Downloading speed
                    Row(
                        modifier = Modifier.testTag("download_summary_speed"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Speed,
                            contentDescription = "Download speed",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (activeDownloads.isNotEmpty() && totalSpeedBytes > 0) {
                                BrowserDownloadManager.formatSpeed(totalSpeedBytes)
                            } else {
                                "0 KB/s"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (existingCategories.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 8.dp)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp)
                        .testTag("downloads_category_filters"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExtensionPill("all", selectedCategory == null, { selectedCategory = null }, "pill_all")
                    existingCategories.forEach { category ->
                        val isSelected = selectedCategory == category
                        ExtensionPill(category.label, isSelected, { selectedCategory = if (isSelected) null else category }, "pill_${category.label}")
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            if (filteredItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().padding(start = 24.dp, top = 24.dp, end = 24.dp, bottom = 24.dp + navBottomPadding), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(modifier = Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                        }
                        Text(stringResource(R.string.download_empty), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("No files match the selected category.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val activeOrPendingItems = filteredItems.filter { !it.isCompleted }
                val completedItems = filteredItems.filter { it.isCompleted }
                val showDownloadedHeader = activeOrPendingItems.isNotEmpty() && completedItems.isNotEmpty()
                val renderItem: @Composable (DownloadItem) -> Unit = { item ->
                    val isSelected = item.id in activeSelectedIds
                    DownloadItemCard(
                        item = item,
                        isSelected = isSelected,
                        isSelectionMode = isSelectionMode,
                        onSelectToggle = {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                        },
                        onTogglePause = { onPauseOrResume(item.id) },
                        onStartNow = { onStartNow(item.id) },
                        onRetry = { onRetryDownload(item.id) },
                        onOpenFile = {
                            if (!BrowserDownloadManager.openDownloadedFile(context, item)) {
                                AppNotificationBus.show("Unable to open ${item.fileName}", isError = true, sizeScale = 1.3f)
                            }
                        },
                        onCopyLink = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Download URL", item.url))
                            AppNotificationBus.show(context.getString(R.string.history_link_copied), sizeScale = 1.3f)
                        },
                        onShareLink = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_SUBJECT, item.fileName)
                                putExtra(Intent.EXTRA_TEXT, item.url)
                                type = "text/plain"
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(sendIntent, "Share download link"))
                            }.onFailure {
                                AppNotificationBus.show("Unable to share link", isError = true, sizeScale = 1.3f)
                            }
                        },
                        onDelete = { scheduleUndo(PendingDownloadUndo.DeleteOne(item.id)) }
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("download_items_list"),
                    contentPadding = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 4.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(activeOrPendingItems, key = { it.id }) { item ->
                        renderItem(item)
                    }
                    if (showDownloadedHeader) {
                        item(key = "header_downloaded") {
                            Text(
                                text = stringResource(R.string.download_section_completed),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp, top = 4.dp, bottom = 0.dp)
                                    .testTag("downloads_completed_header")
                            )
                        }
                    }
                    items(completedItems, key = { it.id }) { item ->
                        renderItem(item)
                    }
                }
            }
                }
            }
        }

        AnimatedVisibility(
            visible = pendingUndo != null,
            enter = appTheme.popupEnterTransition(140),
            exit = appTheme.popupExitTransition(110),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = navBottomPadding + 4.dp, start = 16.dp, end = 16.dp)
                .zIndex(30f)
        ) {
            pendingUndo?.let { action ->
                Surface(
                    color = appTheme.surfaceVariant.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, appTheme.cardBorder),
                    tonalElevation = 2.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .wrapContentWidth()
                        .heightIn(min = 40.dp)
                        .testTag("download_undo_pill")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                    ) {
                        Text(
                            text = action.label,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface,
                            maxLines = 1
                        )
                        TextButton(
                            onClick = { pendingUndo = null },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("download_undo_pill_btn")
                        ) {
                            Text(
                                text = "Undo",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = appTheme.primary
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

private sealed class PendingDownloadUndo {
    abstract val ids: Set<String>
    abstract val label: String

    data class DeleteOne(val id: String) : PendingDownloadUndo() {
        override val ids: Set<String> = setOf(id)
        override val label: String = "Deleted"
    }

    data class DeleteSelected(override val ids: Set<String>) : PendingDownloadUndo() {
        override val label: String = "Deleted"
    }

    data class RemoveSelected(override val ids: Set<String>) : PendingDownloadUndo() {
        override val label: String = "Removed"
    }

    data class ClearCompleted(override val ids: Set<String>) : PendingDownloadUndo() {
        override val label: String = "Cleared"
    }

    data class ClearAll(override val ids: Set<String>) : PendingDownloadUndo() {
        override val label: String = "Cleared"
    }
}

@Composable
private fun ExtensionPill(text: String, isSelected: Boolean, onClick: () -> Unit, testTag: String) {
    Surface(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .bouncyClickable(onClick = onClick)
            .border(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .testTag(testTag),
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadItemCard(
    item: DownloadItem,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onSelectToggle: () -> Unit = {},
    onTogglePause: () -> Unit,
    onStartNow: () -> Unit,
    onRetry: () -> Unit,
    onOpenFile: () -> Unit,
    onCopyLink: () -> Unit,
    onShareLink: () -> Unit,
    onDelete: () -> Unit
) {
    val appTheme = LocalAppTheme.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val isComplete = item.isCompleted
    val isFailed = item.status == DownloadStatus.FAILED
    val isActive = item.status == DownloadStatus.RUNNING || item.status == DownloadStatus.QUEUED || item.isDownloading
    var showItemMenu by remember { mutableStateOf(false) }
    val progress = if (item.totalBytes > 0) (item.downloadedBytes.toFloat() / item.totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    val resolvedExt = item.extension.lowercase().ifBlank { BrowserDownloadManager.extractDownloadExtension(item.fileName) }
    val (fileIcon, iconTint) = when {
        resolvedExt in DownloadCategory.IMAGES.extensions -> Icons.Filled.Image to Color(0xFF00897B)
        resolvedExt in DownloadCategory.VIDEO.extensions -> Icons.Filled.VideoFile to Color(0xFFE53935)
        resolvedExt in DownloadCategory.AUDIO.extensions -> Icons.Filled.AudioFile to Color(0xFF8E24AA)
        resolvedExt in DownloadCategory.PDF.extensions -> Icons.Filled.PictureAsPdf to Color(0xFFD32F2F)
        resolvedExt in DownloadCategory.APK.extensions -> Icons.Filled.Android to Color(0xFF2E7D32)
        resolvedExt in DownloadCategory.ZIP.extensions ||
            resolvedExt in DownloadCategory.RAR.extensions ||
            resolvedExt in DownloadCategory.TAR.extensions -> Icons.Filled.FolderZip to Color(0xFFF57C00)
        resolvedExt in DownloadCategory.PROGRAMS.extensions -> Icons.Filled.Terminal to Color(0xFF546E7A)
        resolvedExt in DownloadCategory.FONTS.extensions -> Icons.Filled.FontDownload to Color(0xFF5E35B1)
        resolvedExt in DownloadCategory.XML.extensions -> Icons.Filled.Code to Color(0xFF0288D1)
        resolvedExt in DownloadCategory.DOCS.extensions ||
            resolvedExt in DownloadCategory.TXT.extensions -> Icons.Filled.Description to Color(0xFF1976D2)
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to appTheme.primary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) {
                        onSelectToggle()
                    } else if (isComplete) {
                        onOpenFile()
                    }
                },
                onLongClick = { onSelectToggle() }
            )
            .testTag("download_card_${item.id}"),
        color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else appTheme.cardBg,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else appTheme.cardBorder
        ),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) MaterialTheme.colorScheme.primary else iconTint.copy(alpha = 0.15f))
                        .testTag("download_file_icon_${item.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            Icons.Filled.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Icon(fileIcon, contentDescription = item.extension, tint = iconTint, modifier = Modifier.size(24.dp))
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    ExtensionPreservingFileNameText(
                        fileName = item.fileName,
                        maxLines = 2,
                        style = TextStyle(
                            fontSize = 14.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        textModifier = Modifier.fillMaxWidth()
                    )
                    val itemRemainingSec = if (item.speedBytesPerSec > 0 && item.totalBytes > 0L) {
                        (item.totalBytes - item.downloadedBytes).coerceAtLeast(0L) / item.speedBytesPerSec
                    } else 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isComplete -> "Completed • ${BrowserDownloadManager.formatBytes(maxOf(item.totalBytes, item.downloadedBytes))}"
                                isFailed -> "${item.errorReason ?: "Download failed"} • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                                item.status == DownloadStatus.PAUSED -> "Paused • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}" +
                                    if (item.totalBytes > 0L) " / ${BrowserDownloadManager.formatBytes(item.totalBytes)}" else ""
                                item.status == DownloadStatus.QUEUED && item.downloadedBytes == 0L ->
                                    item.errorReason ?: "Waiting in queue..."
                                item.totalBytes > 0 -> "${BrowserDownloadManager.formatBytes(item.downloadedBytes)} / ${BrowserDownloadManager.formatBytes(item.totalBytes)}"
                                else -> "Downloading • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                            },
                            fontSize = 11.sp,
                            color = if (isFailed || (item.errorReason != null && !isComplete)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isActive && itemRemainingSec > 0L) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatTime(itemRemainingSec),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.testTag("download_remaining_time_${item.id}")
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (!isComplete) {
                        CompactBouncyActionIcon(
                            onClick = if (isFailed) onRetry else onTogglePause,
                            modifier = Modifier.width(34.dp).height(34.dp).testTag("download_pause_resume_${item.id}")
                        ) {
                            Icon(
                                imageVector = when {
                                    isFailed -> Icons.Filled.Refresh
                                    isActive -> Icons.Filled.Pause
                                    else -> Icons.Filled.PlayArrow
                                },
                                contentDescription = when {
                                    isFailed -> stringResource(R.string.download_retry)
                                    isActive -> "Pause"
                                    else -> "Resume"
                                },
                                tint = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    } else {
                        CompactBouncyActionIcon(
                            onClick = onOpenFile,
                            modifier = Modifier.width(34.dp).height(34.dp).testTag("download_open_${item.id}")
                        ) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = stringResource(R.string.download_open_file), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box {
                        CompactBouncyActionIcon(
                            onClick = { showItemMenu = true },
                            modifier = Modifier.width(32.dp).height(34.dp).testTag("download_item_menu_${item.id}")
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Download options", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                        DropdownMenu(expanded = showItemMenu, onDismissRequest = { showItemMenu = false }) {
                            if (isComplete) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_open_file)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) },
                                    onClick = { showItemMenu = false; onOpenFile() }
                                )
                            } else {
                                val isQueued = item.status == DownloadStatus.QUEUED
                                val isPaused = item.status == DownloadStatus.PAUSED
                                if (isQueued) {
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = stringResource(R.string.download_start_now),
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.Bolt,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("download_start_now_${item.id}"),
                                        onClick = {
                                            showItemMenu = false
                                            onStartNow()
                                        }
                                    )
                                }
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            when {
                                                isActive -> "Pause"
                                                isPaused -> "Resume"
                                                else -> stringResource(R.string.download_retry)
                                            }
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            when {
                                                isActive -> Icons.Filled.Pause
                                                isPaused -> Icons.Filled.PlayArrow
                                                else -> Icons.Filled.Refresh
                                            },
                                            null,
                                            Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        showItemMenu = false
                                        if (isActive || isPaused) onTogglePause() else onRetry()
                                    }
                                )
                            }
                            BouncyDropdownMenuItem(
                                text = { Text(stringResource(R.string.download_copy_link)) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) },
                                onClick = { showItemMenu = false; onCopyLink() }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text(stringResource(R.string.download_share_link)) },
                                leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                                onClick = { showItemMenu = false; onShareLink() }
                            )
                            BouncyDropdownMenuItem(
                                text = { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) },
                                onClick = { showItemMenu = false; onDelete() }
                            )
                        }
                    }
                }
            }

            if (!isComplete) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)
                ) {
                    if (item.totalBytes > 0L) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                            color = if (isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else if (isActive) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBouncyActionIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .bouncyClickable(role = Role.Button, pressedScale = 0.84f, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

internal fun matchesCategory(item: DownloadItem, category: DownloadCategory): Boolean {
    val ext = item.extension.lowercase()
    val fileExt = BrowserDownloadManager.extractDownloadExtension(item.fileName)
    return when (category) {
        DownloadCategory.ALL -> true
        DownloadCategory.OTHER -> {
            val allStd = DownloadCategory.values()
                .filter { it != DownloadCategory.ALL && it != DownloadCategory.OTHER }
                .flatMap { it.extensions }
                .toSet()
            ext !in allStd && fileExt !in allStd
        }
        else -> ext in category.extensions || fileExt in category.extensions
    }
}

private fun formatTime(seconds: Long): String {
    if (seconds <= 0) return "--"
    val mins = seconds / 60
    val hours = mins / 60
    return when {
        hours > 0 -> "${hours}h ${mins % 60}m"
        mins > 0 -> "${mins}m ${seconds % 60}s"
        else -> "${seconds}s"
    }
}
