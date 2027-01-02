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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import kotlin.math.roundToInt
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
import com.example.downloads.DownloadErrorClassifier
import com.example.downloads.DownloadPhase
import com.example.downloads.DownloadPhaseState
import com.example.model.DownloadKind
import com.example.model.DownloadCategory
import com.example.model.DownloadItem
import com.example.model.DownloadStatus
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.ExtensionPreservingFileNameText
import com.example.ui.components.LiteTopAppBar
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.bouncyClickable
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.frostedSurface

@Composable
fun DownloadScreen(
    downloadItems: List<DownloadItem>,
    onPauseOrResume: (String) -> Unit,
    onDeleteDownload: (String) -> Unit,
    onPauseAll: () -> Unit,
    onResumeAll: () -> Unit,
    onRetryAllFailed: () -> Unit = {},
    onClearCompleted: () -> Unit,
    onClearAllDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onRetryDownload: (String) -> Unit = onPauseOrResume,
    onStartNow: (String) -> Unit = {},
    onMoveToTop: (String) -> Unit = {},
    onDeleteDownloads: (Set<String>) -> Unit = { ids -> ids.forEach(onDeleteDownload) },
    onRemoveDownloads: (Set<String>) -> Unit = { ids -> ids.forEach(onDeleteDownload) },
    onUpdateDownloadUrl: (String, String) -> Unit = { _, _ -> },
    isGlobalTurtleMode: Boolean = false,
    turtleModeDownloadIds: Set<String> = emptySet(),
    turtleExcludedDownloadIds: Set<String> = emptySet(),
    waitForWifiDownloadIds: Set<String> = emptySet(),
    liveRecordingIds: Set<String> = emptySet(),
    onStopAndSaveLive: (String) -> Unit = {},
    downloadSpeedLimitKbps: Int = BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS,
    perFileSpeedLimitsKbps: Map<String, Int> = emptyMap(),
    onToggleDownloadTurtleMode: (String, Boolean) -> Unit = { _, _ -> },
    onToggleGlobalTurtleMode: () -> Unit = {},
    onToggleDownloadWaitForWifi: (String, Boolean) -> Unit = { _, _ -> },
    onWaitForWifiAll: (Boolean) -> Unit = {},
    onDownloadSpeedLimitChange: (Int) -> Unit = {},
    onFileSpeedLimitChange: (String, Int) -> Unit = { _, _ -> },
    swipeGesturesEnabled: Boolean = true,
    downloadPhases: Map<String, DownloadPhaseState> = emptyMap()
) {
    val context = LocalContext.current
    var showOverflowMenu by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf<DownloadCategory?>(null) }
    var selectedKind by remember { mutableStateOf<DownloadKind?>(null) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingUndo by remember { mutableStateOf<PendingDownloadUndo?>(null) }
    var pendingUndoSeq by remember { mutableIntStateOf(0) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var sortOrder by remember { mutableStateOf(DownloadSortOrder.NEWEST) }
    var showSortMenu by remember { mutableStateOf(false) }
    var refreshLinkTarget by remember { mutableStateOf<DownloadItem?>(null) }
    var checksumTarget by remember { mutableStateOf<DownloadItem?>(null) }
    var showGlobalSpeedLimitDialog by remember { mutableStateOf(false) }
    var speedLimitTargetItem by remember { mutableStateOf<DownloadItem?>(null) }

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
    val hasStreamItems = remember(visibleDownloadItems) {
        visibleDownloadItems.any { it.kind == DownloadKind.STREAM }
    }
    val hasNormalItems = remember(visibleDownloadItems) {
        visibleDownloadItems.any { it.kind == DownloadKind.NORMAL }
    }
    val filteredItems = remember(visibleDownloadItems, selectedCategory, selectedKind, searchQuery, sortOrder) {
        val byKind = selectedKind?.let { kind -> visibleDownloadItems.filter { it.kind == kind } } ?: visibleDownloadItems
        val byCategory = selectedCategory?.let { cat -> byKind.filter { matchesCategory(it, cat) } } ?: byKind
        val normalizedQuery = searchQuery.trim().lowercase()
        val bySearch = if (normalizedQuery.isEmpty()) {
            byCategory
        } else {
            byCategory.filter {
                it.fileName.lowercase().contains(normalizedQuery) ||
                    it.url.lowercase().contains(normalizedQuery) ||
                    (it.errorReason?.lowercase()?.contains(normalizedQuery) == true)
            }
        }
        val distinct = bySearch.distinctBy { it.id }
        val baseSorted = when (sortOrder) {
            DownloadSortOrder.NEWEST -> distinct.sortedBy(::downloadActiveRank)
            DownloadSortOrder.NAME -> distinct.sortedBy { it.fileName.lowercase() }
            DownloadSortOrder.SIZE -> distinct.sortedByDescending { maxOf(it.totalBytes, it.downloadedBytes) }
            DownloadSortOrder.ACTIVE_FIRST -> distinct.sortedWith(
                compareBy<DownloadItem>(::downloadActiveRank)
                    .thenByDescending { it.timestamp }
            )
        }
        // Always show added queued files below currently downloading files
        baseSorted.sortedBy {
            when (it.status) {
                DownloadStatus.RUNNING -> 0
                DownloadStatus.QUEUED -> 1
                else -> 2
            }
        }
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
    val failedCount = remember(visibleDownloadItems) {
        visibleDownloadItems.count { !it.isCompleted && it.status == DownloadStatus.FAILED }
    }
    val queueCountText = if (queuedOrPausedCount > 0) {
        "$queuedOrPausedCount"
    } else {
        "$completedCount"
    }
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
                                if (isSearchExpanded) {
                                    isSearchExpanded = false
                                    searchQuery = ""
                                } else {
                                    isSearchExpanded = true
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("download_search_toggle_btn")
                        ) {
                            Icon(
                                imageVector = if (isSearchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                                contentDescription = if (isSearchExpanded) "Close search" else stringResource(R.string.download_search_hint),
                                tint = appTheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Box {
                            BouncyIconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.size(48.dp).testTag("download_sort_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Sort,
                                    contentDescription = stringResource(R.string.download_sort_title),
                                    tint = if (sortOrder != DownloadSortOrder.NEWEST) MaterialTheme.colorScheme.primary else appTheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            BrowsonDropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DownloadSortOrder.values().forEach { order ->
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(
                                                text = order.label,
                                                fontWeight = if (sortOrder == order) FontWeight.Bold else FontWeight.Normal,
                                                color = if (sortOrder == order) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        leadingIcon = {
                                            if (sortOrder == order) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("download_sort_option_${order.name.lowercase()}"),
                                        onClick = {
                                            sortOrder = order
                                            showSortMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        BouncyIconButton(
                            onClick = {
                                val ids = visibleDownloadItems.filter { it.isCompleted }.map { it.id }.toSet()
                                if (ids.isNotEmpty()) {
                                    scheduleUndo(PendingDownloadUndo.ClearCompleted(ids))
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("download_clear_all_top_button")
                        ) {
                            Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear downloaded files", tint = appTheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                    }
                    Box {
                        BouncyIconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(48.dp).testTag("download_overflow_menu_btn")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More download options", tint = appTheme.onSurface, modifier = Modifier.size(22.dp))
                        }
                        BrowsonDropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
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
                            if (failedCount > 0) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_retry_failed_count, failedCount)) },
                                    leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    modifier = Modifier.testTag("download_overflow_retry_failed"),
                                    onClick = { onRetryAllFailed(); showOverflowMenu = false }
                                )
                            }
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
                                text = {
                                    Column {
                                        Text(stringResource(R.string.download_speed_limit_title))
                                        val globalLimitLabel = when (val clean = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(downloadSpeedLimitKbps)) {
                                            BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS,
                                            BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS ->
                                                stringResource(R.string.download_speed_limit_unlimited)
                                            else -> BrowserDownloadManager.formatSpeedLimitLabel(clean)
                                        }
                                        Text(
                                            text = globalLimitLabel,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Speed,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                modifier = Modifier.testTag("download_overflow_speed_limit"),
                                onClick = {
                                    showOverflowMenu = false
                                    showGlobalSpeedLimitDialog = true
                                }
                            )
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isGlobalTurtleMode) {
                                            stringResource(R.string.download_turtle_mode_all_off)
                                        } else {
                                            stringResource(R.string.download_turtle_mode_all_on)
                                        },
                                        color = if (isGlobalTurtleMode) Color(0xFF0D9488) else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_turtle),
                                        contentDescription = null,
                                        tint = if (isGlobalTurtleMode) Color(0xFF0D9488) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (isGlobalTurtleMode) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF0D9488),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.testTag("download_overflow_turtle_mode"),
                                onClick = {
                                    showOverflowMenu = false
                                    onToggleGlobalTurtleMode()
                                }
                            )
                            val incompleteItems = visibleDownloadItems.filter { !it.isCompleted }
                            val allWaitForWifi = incompleteItems.isNotEmpty() && incompleteItems.all {
                                it.id in waitForWifiDownloadIds || it.errorReason == BrowserDownloadManager.WAIT_FOR_WIFI_REASON
                            }
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (allWaitForWifi) {
                                            stringResource(R.string.download_wait_for_wifi_all_off)
                                        } else {
                                            stringResource(R.string.download_wait_for_wifi_all_on)
                                        },
                                        color = if (allWaitForWifi) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Wifi,
                                        contentDescription = null,
                                        tint = if (allWaitForWifi) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                trailingIcon = if (allWaitForWifi) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = Color(0xFF0284C7),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.testTag("download_overflow_wait_for_wifi"),
                                onClick = {
                                    showOverflowMenu = false
                                    onWaitForWifiAll(!allWaitForWifi)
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
                    AnimatedVisibility(
                        visible = isSearchExpanded,
                        enter = appTheme.panelEnterTransition(160),
                        exit = appTheme.panelExitTransition(120)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            placeholder = { Text(stringResource(R.string.download_search_hint), fontSize = 14.sp) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    BouncyIconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(48.dp).testTag("download_search_clear_btn")
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_clear_input), modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 8.dp)
                                .testTag("download_search_input")
                        )
                    }
            val summaryPillBg = appTheme.primary.copy(alpha = if (appTheme.isDark) 0.60f else 0.50f)
            val summaryPillBorder = appTheme.primary.copy(alpha = if (appTheme.isDark) 0.30f else 0.24f)
            val summaryTextColor = if (appTheme.isDark) Color.White else Color.Black
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp)
                    .testTag("downloads_summary_card"),
                color = summaryPillBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, summaryPillBorder),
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
                            color = summaryTextColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Item 2: Remaining download size
                    Box(
                        modifier = Modifier.testTag("download_summary_size"),
                        contentAlignment = Alignment.Center
                    ) {
                        val sizeText = when {
                            activeDownloads.isNotEmpty() && totalRemainingBytes > 0L ->
                                BrowserDownloadManager.formatSummaryBytes(totalRemainingBytes)
                            activeDownloads.isNotEmpty() -> "--"
                            else -> "0 B"
                        }
                        Text(
                            text = sizeText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = summaryTextColor,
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
                            tint = if (activeDownloads.isNotEmpty()) appTheme.primary else summaryTextColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (activeDownloads.isNotEmpty() && remainingSeconds > 0) formatTime(remainingSeconds) else "--",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = summaryTextColor,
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
                            color = summaryTextColor,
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
                    ExtensionPill(
                        text = "all",
                        isSelected = selectedCategory == null && selectedKind == null,
                        onClick = {
                            selectedCategory = null
                            selectedKind = null
                        },
                        testTag = "pill_all",
                        category = DownloadCategory.ALL
                    )
                    if (hasStreamItems && hasNormalItems) {
                        ExtensionPill(
                            text = "streaming",
                            isSelected = selectedKind == DownloadKind.STREAM,
                            onClick = {
                                selectedKind = if (selectedKind == DownloadKind.STREAM) null else DownloadKind.STREAM
                            },
                            testTag = "pill_kind_streaming",
                            category = DownloadCategory.VIDEO
                        )
                        ExtensionPill(
                            text = "files",
                            isSelected = selectedKind == DownloadKind.NORMAL,
                            onClick = {
                                selectedKind = if (selectedKind == DownloadKind.NORMAL) null else DownloadKind.NORMAL
                            },
                            testTag = "pill_kind_files",
                            category = DownloadCategory.ALL
                        )
                    }
                    existingCategories.forEach { category ->
                        val isSelected = selectedCategory == category
                        ExtensionPill(
                            text = category.label,
                            isSelected = isSelected,
                            onClick = { selectedCategory = if (isSelected) null else category },
                            testTag = "pill_${category.label}",
                            category = category
                        )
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
                        val emptySubtext = when {
                            searchQuery.isNotBlank() -> "No downloads match \"${searchQuery.trim()}\"."
                            selectedCategory != null -> "No files match the selected category."
                            else -> "Files you download will appear here."
                        }
                        Text(emptySubtext, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            } else {
                val renderItem: @Composable (DownloadItem) -> Unit = { item ->
                    val isSelected = item.id in activeSelectedIds
                    val isTurtleEnabled = (isGlobalTurtleMode && item.id !in turtleExcludedDownloadIds) ||
                        item.id in turtleModeDownloadIds
                    val itemSpeedLimitKbps = perFileSpeedLimitsKbps[item.id] ?: 0
                    val effectiveSpeedLimitLabel = when {
                        isTurtleEnabled -> stringResource(R.string.download_turtle_mode_label)
                        itemSpeedLimitKbps > 0 -> BrowserDownloadManager.formatSpeedLimitLabel(itemSpeedLimitKbps)
                        downloadSpeedLimitKbps > 0 && downloadSpeedLimitKbps != BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS ->
                            BrowserDownloadManager.formatSpeedLimitLabel(downloadSpeedLimitKbps)
                        else -> stringResource(R.string.download_speed_limit_unlimited)
                    }
                    val isWaitForWifi = item.id in waitForWifiDownloadIds ||
                        item.errorReason == BrowserDownloadManager.WAIT_FOR_WIFI_REASON
                    val cardContent: @Composable () -> Unit = {
                        DownloadItemCard(
                            item = item,
                            isSelected = isSelected,
                            isSelectionMode = isSelectionMode,
                            isTurtleMode = isTurtleEnabled,
                            isWaitForWifi = isWaitForWifi,
                            isLiveRecording = item.id in liveRecordingIds,
                            phaseState = downloadPhases[item.id],
                            onStopAndSaveLive = { onStopAndSaveLive(item.id) },
                            speedLimitLabel = effectiveSpeedLimitLabel,
                            onSelectToggle = {
                                selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                            },
                            onTogglePause = { onPauseOrResume(item.id) },
                            onToggleTurtleMode = { onToggleDownloadTurtleMode(item.id, !isTurtleEnabled) },
                            onToggleWaitForWifi = { onToggleDownloadWaitForWifi(item.id, !isWaitForWifi) },
                            onOpenSpeedLimit = { speedLimitTargetItem = item },
                            onStartNow = { onStartNow(item.id) },
                            onMoveToTop = { onMoveToTop(item.id) },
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
                            onShareFile = {
                                if (!BrowserDownloadManager.shareDownloadedFile(context, item)) {
                                    AppNotificationBus.show("Unable to share ${item.fileName}", isError = true, sizeScale = 1.3f)
                                }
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
                            onRefreshLink = { refreshLinkTarget = item },
                            onVerifyChecksum = { checksumTarget = item },
                            onClear = { scheduleUndo(PendingDownloadUndo.RemoveSelected(setOf(item.id))) },
                            onDelete = { scheduleUndo(PendingDownloadUndo.DeleteOne(item.id)) }
                        )
                    }
                    if (swipeGesturesEnabled && !isSelectionMode) {
                        SwipeableDownloadItemWrapper(
                            itemId = item.id,
                            onSwipeRightToLeftDelete = {
                                scheduleUndo(PendingDownloadUndo.DeleteOne(item.id))
                            },
                            onSwipeLeftToRightClear = {
                                scheduleUndo(PendingDownloadUndo.RemoveSelected(setOf(item.id)))
                            },
                            content = cardContent
                        )
                    } else {
                        cardContent()
                    }
                }

                val useSectionedList = sortOrder == DownloadSortOrder.NEWEST || sortOrder == DownloadSortOrder.ACTIVE_FIRST
                LazyColumn(
                    modifier = Modifier.fillMaxSize().testTag("download_items_list"),
                    contentPadding = PaddingValues(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 4.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (useSectionedList) {
                        val activeOrPendingItems = filteredItems.filter { !it.isCompleted }
                        val completedItems = filteredItems.filter { it.isCompleted }
                        val showDownloadedHeader = activeOrPendingItems.isNotEmpty() && completedItems.isNotEmpty()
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
                    } else {
                        items(filteredItems, key = { it.id }) { item ->
                            renderItem(item)
                        }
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
        refreshLinkTarget?.let { target ->
            RefreshDownloadLinkDialog(
                item = target,
                onDismiss = { refreshLinkTarget = null },
                onConfirm = { newUrl ->
                    onUpdateDownloadUrl(target.id, newUrl)
                    refreshLinkTarget = null
                    AppNotificationBus.show("Download link updated", sizeScale = 1.25f)
                }
            )
        }
        checksumTarget?.let { target ->
            DownloadChecksumDialog(
                item = target,
                onDismiss = { checksumTarget = null }
            )
        }
        if (showGlobalSpeedLimitDialog) {
            val currentGlobalKbps = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(downloadSpeedLimitKbps).let {
                if (it == BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS) 0 else it
            }
            DownloadSpeedLimitDialog(
                title = stringResource(R.string.download_speed_limit_title),
                subtitle = null,
                currentLimitKbps = currentGlobalKbps,
                onDismiss = { showGlobalSpeedLimitDialog = false },
                onApply = { newKbps ->
                    showGlobalSpeedLimitDialog = false
                    onDownloadSpeedLimitChange(newKbps)
                }
            )
        }
        speedLimitTargetItem?.let { target ->
            val currentFileKbps = perFileSpeedLimitsKbps[target.id] ?: 0
            DownloadSpeedLimitDialog(
                title = stringResource(R.string.download_speed_limit_title),
                subtitle = target.fileName,
                currentLimitKbps = currentFileKbps,
                onDismiss = { speedLimitTargetItem = null },
                onApply = { newKbps ->
                    speedLimitTargetItem = null
                    onFileSpeedLimitChange(target.id, newKbps)
                }
            )
        }
        }
    }
    }
}

private enum class DownloadSortOrder(val label: String) {
    NEWEST("Newest first"),
    NAME("Name (A–Z)"),
    SIZE("Largest first"),
    ACTIVE_FIRST("Active first")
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

private fun downloadActiveRank(item: DownloadItem): Int = when (item.status) {
    DownloadStatus.RUNNING -> 0
    DownloadStatus.QUEUED -> 1
    DownloadStatus.PAUSED -> 2
    DownloadStatus.FAILED -> 3
    DownloadStatus.COMPLETED -> 4
}

internal data class CategoryPillPalette(
    val selectedBackground: Color,
    val selectedContent: Color,
    val unselectedBackground: Color,
    val unselectedBorder: Color,
    val unselectedContent: Color
)

internal fun resolveCategoryPillPalette(
    category: DownloadCategory,
    primaryColor: Color,
    onPrimaryColor: Color,
    isDark: Boolean
): CategoryPillPalette {
    val (unselectedBase, lightText, darkText) = when (category) {
        DownloadCategory.ALL -> Triple(Color(0xFF64748B), Color(0xFF334155), Color(0xFFCBD5E1))
        DownloadCategory.VIDEO -> Triple(Color(0xFF2563EB), Color(0xFF1D4ED8), Color(0xFF93C5FD))
        DownloadCategory.IMAGES -> Triple(Color(0xFF06B6D4), Color(0xFF0E7490), Color(0xFF67E8F9))
        DownloadCategory.APK -> Triple(Color(0xFF16A34A), Color(0xFF15803D), Color(0xFF86EFAC))
        DownloadCategory.ZIP -> Triple(Color(0xFFDC2626), Color(0xFFB91C1C), Color(0xFFFCA5A5))
        DownloadCategory.RAR -> Triple(Color(0xFFFBBF24), Color(0xFFB45309), Color(0xFFFCD34D))
        DownloadCategory.TAR -> Triple(Color(0xFFEAB308), Color(0xFFA16207), Color(0xFFFDE047))
        DownloadCategory.AUDIO -> Triple(Color(0xFF9333EA), Color(0xFF7E22CE), Color(0xFFD8B4FE))
        DownloadCategory.PDF -> Triple(Color(0xFFDC2626), Color(0xFFB91C1C), Color(0xFFFCA5A5))
        DownloadCategory.DOCS -> Triple(Color(0xFF4F46E5), Color(0xFF4338CA), Color(0xFFA5B4FC))
        DownloadCategory.TXT -> Triple(Color(0xFF0891B2), Color(0xFF0E7490), Color(0xFF67E8F9))
        DownloadCategory.XML -> Triple(Color(0xFFEA580C), Color(0xFFC2410C), Color(0xFFFDBA74))
        DownloadCategory.PROGRAMS -> Triple(Color(0xFF475569), Color(0xFF334155), Color(0xFFCBD5E1))
        DownloadCategory.FONTS -> Triple(Color(0xFFDB2777), Color(0xFFBE185D), Color(0xFFF9A8D4))
        else -> Triple(Color(0xFF64748B), Color(0xFF475569), Color(0xFFCBD5E1))
    }

    return CategoryPillPalette(
        selectedBackground = primaryColor,
        selectedContent = onPrimaryColor,
        unselectedBackground = unselectedBase.copy(alpha = if (isDark) 0.22f else 0.16f),
        unselectedBorder = unselectedBase.copy(alpha = if (isDark) 0.50f else 0.45f),
        unselectedContent = if (isDark) darkText else lightText
    )
}

@Composable
private fun ExtensionPill(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    category: DownloadCategory = DownloadCategory.ALL
) {
    val appTheme = LocalAppTheme.current
    val palette = resolveCategoryPillPalette(
        category = category,
        primaryColor = appTheme.primary,
        onPrimaryColor = MaterialTheme.colorScheme.onPrimary,
        isDark = appTheme.isDark
    )
    Surface(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .bouncyClickable(onClick = onClick)
            .border(
                width = 1.dp,
                color = if (isSelected) palette.selectedBackground else palette.unselectedBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .testTag(testTag),
        color = if (isSelected) palette.selectedBackground else palette.unselectedBackground,
        shape = RoundedCornerShape(18.dp)
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) palette.selectedContent else palette.unselectedContent
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableDownloadItemWrapper(
    itemId: String,
    onSwipeRightToLeftDelete: () -> Unit,
    onSwipeLeftToRightClear: () -> Unit,
    content: @Composable () -> Unit
) {
    val currentOnDelete by rememberUpdatedState(onSwipeRightToLeftDelete)
    val currentOnClear by rememberUpdatedState(onSwipeLeftToRightClear)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { targetValue ->
            when (targetValue) {
                SwipeToDismissBoxValue.EndToStart -> {
                    currentOnDelete()
                    false
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    currentOnClear()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("download_swipe_box_$itemId"),
        enableDismissFromStartToEnd = true,
        enableDismissFromEndToStart = true,
        backgroundContent = {
            val isDark = LocalAppTheme.current.isDark
            val direction = dismissState.dismissDirection
            val isDelete = direction == SwipeToDismissBoxValue.EndToStart
            val isClear = direction == SwipeToDismissBoxValue.StartToEnd
            val bgColor = when {
                isDelete -> MaterialTheme.colorScheme.errorContainer
                isClear -> if (isDark) Color(0xFF78350F) else Color(0xFFFEF3C7)
                else -> Color.Transparent
            }
            val fgColor = when {
                isDelete -> MaterialTheme.colorScheme.onErrorContainer
                isClear -> if (isDark) Color(0xFFFDE68A) else Color(0xFF92400E)
                else -> Color.Transparent
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (isClear) Arrangement.Start else Arrangement.End
            ) {
                if (isClear) {
                    Icon(
                        imageVector = Icons.Filled.RemoveCircleOutline,
                        contentDescription = "Clear from list",
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Clear",
                        color = fgColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                } else if (isDelete) {
                    Text(
                        text = "Delete file",
                        color = fgColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete download file",
                        tint = fgColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    ) {
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DownloadItemCard(
    item: DownloadItem,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    isTurtleMode: Boolean = false,
    isWaitForWifi: Boolean = false,
    isLiveRecording: Boolean = false,
    phaseState: DownloadPhaseState? = null,
    onStopAndSaveLive: () -> Unit = {},
    speedLimitLabel: String = "Unlimited",
    onSelectToggle: () -> Unit = {},
    onTogglePause: () -> Unit,
    onToggleTurtleMode: () -> Unit = {},
    onToggleWaitForWifi: () -> Unit = {},
    onOpenSpeedLimit: () -> Unit = {},
    onStartNow: () -> Unit,
    onMoveToTop: () -> Unit = {},
    onRetry: () -> Unit,
    onOpenFile: () -> Unit,
    onCopyLink: () -> Unit,
    onShareFile: () -> Unit = {},
    onShareLink: () -> Unit,
    onRefreshLink: () -> Unit = {},
    onVerifyChecksum: () -> Unit = {},
    onClear: () -> Unit = {},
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
                        val isWaitingState = item.errorReason == BrowserDownloadManager.CONNECTION_WAIT_REASON ||
                            item.errorReason == "Waiting for Wi-Fi"
                        val qualityPrefix = if (item.qualityLabel.isNotBlank()) "${item.qualityLabel} • " else ""
                        Text(
                            text = qualityPrefix + when {
                                isComplete -> "Completed • ${BrowserDownloadManager.formatBytes(maxOf(item.totalBytes, item.downloadedBytes))}"
                                isFailed -> "${item.errorReason ?: "Download failed"} • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                                item.status == DownloadStatus.PAUSED && !item.errorReason.isNullOrBlank() ->
                                    if (item.downloadedBytes > 0L) {
                                        "${item.errorReason} • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}" +
                                            if (item.totalBytes > 0L) " / ${BrowserDownloadManager.formatBytes(item.totalBytes)}" else ""
                                    } else {
                                        item.errorReason
                                    }
                                item.status == DownloadStatus.PAUSED -> "Paused • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}" +
                                    if (item.totalBytes > 0L) " / ${BrowserDownloadManager.formatBytes(item.totalBytes)}" else ""
                                item.status == DownloadStatus.QUEUED && item.downloadedBytes == 0L ->
                                    item.errorReason ?: "Waiting in queue..."
                                item.status == DownloadStatus.QUEUED ->
                                    "${item.errorReason ?: "Queued"} • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}" +
                                        if (item.totalBytes > 0L) " / ${BrowserDownloadManager.formatBytes(item.totalBytes)}" else ""
                                item.totalBytes > 0 -> "${BrowserDownloadManager.formatBytes(item.downloadedBytes)} / ${BrowserDownloadManager.formatBytes(item.totalBytes)}"
                                item.estimatedBytes > 0L -> "${BrowserDownloadManager.formatBytes(item.downloadedBytes)} / ${item.displaySize}"
                                else -> "Downloading • ${BrowserDownloadManager.formatBytes(item.downloadedBytes)}"
                            },
                            fontSize = 11.sp,
                            color = if (isFailed || (item.errorReason != null && !isComplete && !isWaitingState)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!isComplete && isTurtleMode) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0xFF0D9488).copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.testTag("download_turtle_badge_${item.id}")
                            ) {
                                Box(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_turtle),
                                        contentDescription = stringResource(R.string.download_turtle_mode_label),
                                        tint = Color(0xFF0D9488),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                        if (isActive && itemRemainingSec > 0L && (phaseState == null || phaseState.phase == DownloadPhase.DOWNLOADING)) {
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
                    if (isActive && phaseState != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val isPostTransfer = phaseState.phase == DownloadPhase.REMUXING ||
                            phaseState.phase == DownloadPhase.SAVING ||
                            phaseState.phase == DownloadPhase.VERIFYING
                        Surface(
                            color = if (isPostTransfer) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.testTag("download_phase_badge_${item.id}")
                        ) {
                            Text(
                                text = phaseState.displayLabel(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isPostTransfer) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (isFailed) {
                        val classifiedError = remember(item.id, item.errorReason) {
                            DownloadErrorClassifier.classifyItem(item)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = classifiedError.recoveryHint,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("download_recovery_hint_${item.id}")
                            )
                            if (classifiedError.canRefreshLink) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(onClick = onRefreshLink)
                                        .testTag("download_refresh_link_btn_${item.id}")
                                ) {
                                    Text(
                                        text = "Refresh Link",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.width(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    if (isLiveRecording) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable(onClick = onStopAndSaveLive)
                                .testTag("download_stop_save_${item.id}")
                        ) {
                            Text(
                                text = "Stop & Save",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    } else if (!isComplete) {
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
                        BrowsonDropdownMenu(
                            expanded = showItemMenu,
                            onDismissRequest = { showItemMenu = false }
                        ) {
                            if (isComplete) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_open_file)) },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(18.dp)) },
                                    onClick = { showItemMenu = false; onOpenFile() }
                                )
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_share_file)) },
                                    leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                                    onClick = { showItemMenu = false; onShareFile() }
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
                                    BouncyDropdownMenuItem(
                                        text = {
                                            Text(text = stringResource(R.string.download_move_to_top))
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Filled.VerticalAlignTop,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        modifier = Modifier.testTag("download_move_to_top_${item.id}"),
                                        onClick = {
                                            showItemMenu = false
                                            onMoveToTop()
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
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.download_turtle_mode_label),
                                            color = if (isTurtleMode) Color(0xFF0D9488) else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_turtle),
                                            contentDescription = null,
                                            tint = if (isTurtleMode) Color(0xFF0D9488) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (isTurtleMode) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF0D9488),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.testTag("download_turtle_mode_${item.id}"),
                                    onClick = { showItemMenu = false; onToggleTurtleMode() }
                                )
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.download_wait_for_wifi),
                                            color = if (isWaitForWifi) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Wifi,
                                            contentDescription = null,
                                            tint = if (isWaitForWifi) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    trailingIcon = if (isWaitForWifi) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF0284C7),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.testTag("download_wait_for_wifi_${item.id}"),
                                    onClick = { showItemMenu = false; onToggleWaitForWifi() }
                                )
                                BouncyDropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(stringResource(R.string.download_speed_limit_title))
                                            Text(
                                                text = speedLimitLabel,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Speed,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("download_speed_limit_${item.id}"),
                                    onClick = { showItemMenu = false; onOpenSpeedLimit() }
                                )
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_refresh_link)) },
                                    leadingIcon = { Icon(Icons.Filled.Link, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.testTag("download_refresh_link_${item.id}"),
                                    onClick = { showItemMenu = false; onRefreshLink() }
                                )
                            }
                            BouncyDropdownMenuItem(
                                text = { Text(stringResource(R.string.download_copy_link)) },
                                leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(18.dp)) },
                                onClick = { showItemMenu = false; onCopyLink() }
                            )
                            if (!isComplete) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.download_share_link)) },
                                    leadingIcon = { Icon(Icons.Filled.Share, null, Modifier.size(18.dp)) },
                                    onClick = { showItemMenu = false; onShareLink() }
                                )
                            }
                            if (isComplete) {
                                BouncyDropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_clear)) },
                                    leadingIcon = { Icon(Icons.Filled.RemoveCircleOutline, null, Modifier.size(18.dp)) },
                                    modifier = Modifier.testTag("download_clear_${item.id}"),
                                    onClick = { showItemMenu = false; onClear() }
                                )
                            }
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
                    val isPhaseIndeterminate = isActive && phaseState != null &&
                        phaseState.phase != DownloadPhase.DOWNLOADING &&
                        phaseState.progressFraction == null
                    val isRemuxDeterminate = isActive &&
                        phaseState?.phase == DownloadPhase.REMUXING &&
                        phaseState.progressFraction != null
                    if (isPhaseIndeterminate) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else if (isRemuxDeterminate) {
                        LinearProgressIndicator(
                            progress = { phaseState!!.progressFraction!!.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(1.5.dp)),
                            color = MaterialTheme.colorScheme.tertiary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    } else if (item.totalBytes > 0L) {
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

@Composable
private fun RefreshDownloadLinkDialog(
    item: DownloadItem,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var urlInput by remember(item.id) { mutableStateOf(item.url) }
    val trimmed = urlInput.trim()
    val isValid = trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.download_refresh_link),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste a fresh URL for ${item.fileName} to resume or retry the download.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    label = { Text(stringResource(R.string.dialog_url)) },
                    singleLine = true,
                    isError = urlInput.isNotBlank() && !isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_refresh_link_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(trimmed) },
                enabled = isValid,
                modifier = Modifier.testTag("download_refresh_link_confirm")
            ) {
                Text(stringResource(R.string.download_retry))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("download_refresh_link_cancel")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}

@Composable
private fun DownloadChecksumDialog(
    item: DownloadItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var isComputing by remember(item.id) { mutableStateOf(true) }
    var sha256 by remember(item.id) { mutableStateOf<String?>(null) }
    var expectedHash by remember(item.id) { mutableStateOf("") }

    LaunchedEffect(item.id, item.localUri) {
        isComputing = true
        sha256 = BrowserDownloadManager.computeFileSha256(context, item)
        isComputing = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.download_verify_sha256),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = item.fileName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isComputing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Calculating SHA-256...", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val computed = sha256
                    if (computed == null) {
                        Text(
                            text = "Unable to read downloaded file for checksum verification.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = computed,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("download_checksum_value")
                                )
                                BouncyIconButton(
                                    onClick = {
                                        clipboardManager.setText(AnnotatedString(computed))
                                        AppNotificationBus.show("SHA-256 copied", sizeScale = 1.25f)
                                    },
                                    modifier = Modifier.size(48.dp).testTag("download_checksum_copy_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Copy SHA-256",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = expectedHash,
                            onValueChange = { expectedHash = it },
                            label = { Text("Expected SHA-256 (optional)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_checksum_expected_input")
                        )
                        val normalizedExpected = expectedHash.trim().lowercase()
                        if (normalizedExpected.isNotEmpty()) {
                            val matches = normalizedExpected == computed.lowercase()
                            Text(
                                text = if (matches) "Matches expected SHA-256" else "Does not match expected SHA-256",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (matches) Color(0xFF2E7D32) else MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("download_checksum_match_status")
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("download_checksum_close_btn")
            ) {
                Text(stringResource(R.string.privacy_warning_close))
            }
        }
    )
}

@Composable
private fun DownloadSpeedLimitDialog(
    title: String,
    subtitle: String?,
    currentLimitKbps: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit
) {
    val appTheme = LocalAppTheme.current
    val minKbps = BrowserDownloadManager.MIN_SLIDER_SPEED_LIMIT_KBPS
    val maxKbps = BrowserDownloadManager.MAX_SLIDER_SPEED_LIMIT_KBPS
    val stepKbps = BrowserDownloadManager.SLIDER_STEP_SPEED_LIMIT_KBPS
    val sliderSteps = ((maxKbps - minKbps) / stepKbps) - 1

    var isUnlimited by remember(currentLimitKbps) {
        mutableStateOf(currentLimitKbps <= 0 || currentLimitKbps == BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS)
    }
    var selectedKbps by remember(currentLimitKbps) {
        mutableIntStateOf(
            if (currentLimitKbps in minKbps..maxKbps) currentLimitKbps else 512
        )
    }
    val displayLabel = if (isUnlimited) {
        stringResource(R.string.download_speed_limit_unlimited)
    } else {
        BrowserDownloadManager.formatSpeedLimitLabel(selectedKbps)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = displayLabel,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isUnlimited) MaterialTheme.colorScheme.onSurface else appTheme.primary,
                        modifier = Modifier.testTag("download_speed_limit_dialog_value")
                    )
                    TextButton(
                        onClick = { isUnlimited = true },
                        modifier = Modifier.testTag("download_speed_limit_unlimited_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.download_speed_limit_unlimited),
                            fontWeight = if (isUnlimited) FontWeight.Bold else FontWeight.Normal,
                            color = if (isUnlimited) appTheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = BrowserDownloadManager.formatSpeedLimitLabel(minKbps),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = BrowserDownloadManager.formatSpeedLimitLabel(maxKbps),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = selectedKbps.toFloat(),
                    onValueChange = { raw ->
                        isUnlimited = false
                        selectedKbps = (((raw - minKbps) / stepKbps).roundToInt() * stepKbps + minKbps)
                            .coerceIn(minKbps, maxKbps)
                    },
                    valueRange = minKbps.toFloat()..maxKbps.toFloat(),
                    steps = sliderSteps,
                    colors = SliderDefaults.colors(
                        thumbColor = if (isUnlimited) MaterialTheme.colorScheme.onSurfaceVariant else appTheme.primary,
                        activeTrackColor = if (isUnlimited) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f) else appTheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_speed_limit_dialog_slider")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onApply(if (isUnlimited) 0 else selectedKbps) },
                modifier = Modifier.testTag("download_speed_limit_apply_btn")
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("download_speed_limit_cancel_btn")
            ) {
                Text("Cancel")
            }
        }
    )
}
