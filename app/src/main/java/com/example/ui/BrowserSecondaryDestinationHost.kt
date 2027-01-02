package com.example.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.blocker.ContentBlockerEngine
import com.example.downloads.BrowserDownloadManager
import com.example.model.BookmarkItem
import com.example.model.DownloadFolderPreset
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.theme.LocalAppTheme
import com.example.webview.OfflinePageItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun BrowserSecondaryDestinationHost(
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    authenticateOrRun: (requireAuth: Boolean, reason: String, onAuthenticated: () -> Unit) -> Unit,
    onExportMasterBackupWithOptions: ((Set<com.example.data.MasterBackupSection>, String?) -> Unit)? = null,
    onImportMasterBackup: (() -> Unit)? = null,
    onExportHomeBackup: () -> Unit = {},
    onImportHomeBackup: () -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: ((String) -> Unit)? = null,
    onImportEncryptedBackup: ((String) -> Unit)? = null,
    onExportEncryptedLogins: (String) -> Unit,
    onImportEncryptedLogins: (String) -> Unit,
    onChooseCustomDownloadFolder: () -> Unit,
    onChooseAutoBackupFolder: () -> Unit = {},
    onRestoreLatestAutoBackup: () -> Unit = {},
    onExportBookmarks: (String) -> Unit,
    onImportBookmarks: (folderId: String, folderName: String) -> Unit
) {
    val destination = uiState.resolvedDestination
    if (destination == BrowserDestination.NONE) return

    BackHandler(enabled = destination != BrowserDestination.SETTINGS) {
        viewModel.closeSecondaryDestination()
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceSyncState by com.example.sync.DeviceSyncStore.state.collectAsStateWithLifecycle()
    androidx.compose.runtime.DisposableEffect(destination) {
        onDispose {
            if (destination == BrowserDestination.SETTINGS) {
                com.example.sync.DeviceSyncController.stopHostSession()
            }
        }
    }

    when (destination) {
        BrowserDestination.NONE -> Unit
        BrowserDestination.SETTINGS -> SettingsDestinationHost(
            uiState = uiState,
            viewModel = viewModel,
            context = context,
            scope = scope,
            deviceSyncState = deviceSyncState,
            authenticateOrRun = authenticateOrRun,
            onExportMasterBackupWithOptions = onExportMasterBackupWithOptions,
            onImportMasterBackup = onImportMasterBackup,
            onExportHomeBackup = onExportHomeBackup,
            onImportHomeBackup = onImportHomeBackup,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onExportEncryptedBackup = onExportEncryptedBackup,
            onImportEncryptedBackup = onImportEncryptedBackup,
            onExportEncryptedLogins = onExportEncryptedLogins,
            onImportEncryptedLogins = onImportEncryptedLogins,
            onChooseCustomDownloadFolder = onChooseCustomDownloadFolder,
            onChooseAutoBackupFolder = onChooseAutoBackupFolder,
            onRestoreLatestAutoBackup = onRestoreLatestAutoBackup
        )

        BrowserDestination.PRIVACY_DASHBOARD -> {
            val dashboardBlockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
            PrivacyDashboardScreen(
                uiState = uiState,
                blockerState = dashboardBlockerState,
                onToggleAdBlocker = { enabled ->
                    ContentBlockerEngine.setAdBlockerEnabled(enabled)
                    viewModel.setAdBlockEnabled(enabled)
                },
                onSelectAdBlockerMode = { mode ->
                    ContentBlockerEngine.setAdBlockerMode(mode)
                },
                onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
                onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
                onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
                onSyncFiltersNow = { ContentBlockerEngine.syncFilterLists(forceRefresh = true) },
                onResetStats = { viewModel.resetPrivacyStats() },
                onOpenAdBlockerSettings = { viewModel.openSettingsScreen(SettingsMenuPage.ADS_BLOCKER) },
                onOpenDnsSettings = { viewModel.openSettingsScreen(SettingsMenuPage.DNS) },
                onClose = { viewModel.closePrivacyDashboardScreen() }
            )
        }

        BrowserDestination.HISTORY -> HistoryScreen(
            historyItems = uiState.historyItems,
            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title, skipAddressBarTransition = true) },
            onDeleteHistory = { viewModel.deleteHistory(it) },
            onClose = { viewModel.closeHistoryScreen() },
            onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
            onAddToSpeedDial = { title, url ->
                viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
            }
        )

        BrowserDestination.DOWNLOADS -> {
            val downloadPhases by com.example.downloads.DownloadPhaseTracker.phases.collectAsStateWithLifecycle()
            DownloadScreen(
                downloadItems = uiState.downloadItems,
                onPauseOrResume = { viewModel.pauseOrResumeDownload(it) },
                onStartNow = { viewModel.startDownloadNow(it) },
                onMoveToTop = { viewModel.moveQueuedDownloadToTop(it) },
                onRetryDownload = { viewModel.retryDownload(it) },
                onUpdateDownloadUrl = { id, newUrl -> viewModel.updateDownloadUrlAndRetry(id, newUrl) },
                onDeleteDownload = { viewModel.deleteDownload(it) },
                onDeleteDownloads = { viewModel.deleteDownloads(it) },
                onRemoveDownloads = { viewModel.removeDownloadsFromList(it) },
                onPauseAll = { viewModel.pauseAllDownloads() },
                onResumeAll = { viewModel.resumeAllDownloads() },
                onRetryAllFailed = { viewModel.retryAllFailedDownloads() },
                onClearCompleted = { viewModel.clearCompletedDownloads() },
                onClearAllDownloads = { viewModel.clearAllDownloads() },
                isGlobalTurtleMode = uiState.downloadSpeedLimitKbps == com.example.downloads.BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS,
                turtleModeDownloadIds = uiState.turtleModeDownloadIds,
                turtleExcludedDownloadIds = uiState.turtleExcludedDownloadIds,
                waitForWifiDownloadIds = uiState.waitForWifiDownloadIds,
                liveRecordingIds = uiState.liveRecordingIds,
                onStopAndSaveLive = { viewModel.stopAndSaveLiveDownload(it) },
                downloadSpeedLimitKbps = uiState.downloadSpeedLimitKbps,
                perFileSpeedLimitsKbps = uiState.perFileSpeedLimitsKbps,
                onToggleDownloadTurtleMode = { id, enabled -> viewModel.setDownloadTurtleMode(id, enabled) },
                onToggleGlobalTurtleMode = { viewModel.toggleGlobalTurtleMode() },
                onToggleDownloadWaitForWifi = { id, enabled -> viewModel.setDownloadWaitForWifi(id, enabled) },
                onWaitForWifiAll = { enable -> viewModel.waitForWifiAllDownloads(enable) },
                onDownloadSpeedLimitChange = { viewModel.setDownloadSpeedLimitKbps(it) },
                onFileSpeedLimitChange = { id, kbps -> viewModel.setDownloadFileSpeedLimitKbps(id, kbps) },
                onOpenSettings = {
                    viewModel.openSettingsScreen(SettingsMenuPage.DOWNLOAD_MANAGER)
                },
                swipeGesturesEnabled = uiState.downloadSwipeGesturesEnabled,
                downloadPhases = downloadPhases,
                onClose = { viewModel.closeDownloadScreen() }
            )
        }

        BrowserDestination.BOOKMARKS -> BookmarkScreen(
            bookmarks = uiState.bookmarks,
            folders = uiState.bookmarkFolders,
            selectedFolderId = uiState.selectedBookmarkFolderId,
            onSelectFolder = { viewModel.selectBookmarkFolder(it) },
            onCreateFolder = { name, color -> viewModel.createBookmarkFolder(name, color) },
            onCreateSubfolder = { name, color, parentId ->
                viewModel.createBookmarkFolder(name, color, parentFolderId = parentId, selectAfterCreate = false)
            },
            onRenameFolder = { folderId, newName, color -> viewModel.renameBookmarkFolder(folderId, newName, color) },
            onMoveFolder = { folderId, newParentId -> viewModel.moveBookmarkFolder(folderId, newParentId) },
            onDeleteFolder = { viewModel.deleteBookmarkFolder(it) },
            onDeleteFolders = { viewModel.deleteBookmarkFolders(it) },
            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title, skipAddressBarTransition = true) },
            onDeleteBookmarks = { viewModel.deleteBookmarks(it) },
            onAddToSpeedDial = { viewModel.addBookmarkToSpeedDial(it) },
            onAddBookmark = { title, url, fId, fName -> viewModel.addBookmark(title, url, fId, fName) },
            onEditBookmark = { viewModel.openEditBookmarkDialog(it) },
            onMoveBookmark = { bmId, fId, fName -> viewModel.moveBookmarkToFolder(bmId, fId, fName) },
            onImportBookmarks = { data, fId, fName -> viewModel.importBookmarks(data, fId, fName) },
            onExportJson = { viewModel.exportBookmarksAsJson() },
            onExportHtml = { viewModel.exportBookmarksAsHtml() },
            onClose = { viewModel.closeBookmarkScreen() },
            onExportToFile = onExportBookmarks,
            onImportFromFile = onImportBookmarks
        )

        BrowserDestination.OFFLINE_READING -> OfflineReadingScreen(
            pages = uiState.offlinePages,
            canSaveCurrentPage = uiState.isViewingWeb &&
                uiState.currentUrl.isNotBlank() &&
                !uiState.currentUrl.startsWith("file://", ignoreCase = true),
            onSaveCurrentPage = {
                viewModel.requestSaveOfflinePage()
            },
            onOpenPage = { viewModel.openSavedOfflinePage(it) },
            onDeletePage = { viewModel.deleteOfflinePage(it.id) },
            onClose = { viewModel.closeOfflineReadingScreen() }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineReadingScreen(
    pages: List<OfflinePageItem>,
    onOpenPage: (OfflinePageItem) -> Unit,
    onDeletePage: (OfflinePageItem) -> Unit,
    onClose: () -> Unit,
    canSaveCurrentPage: Boolean = false,
    onSaveCurrentPage: (() -> Unit)? = null
) {
    val appTheme = LocalAppTheme.current
    val formatter = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())

    PredictiveBackSurface(
        onBack = onClose,
        modifier = Modifier
            .fillMaxSize()
            .testTag("offline_reading_screen")
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = appTheme.background,
            topBar = {
                TopAppBar(
                    modifier = Modifier.statusBarsPadding(),
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = appTheme.topBarBg,
                        titleContentColor = appTheme.onSurface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("offline_reading_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = appTheme.onSurface
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = "Offline Saved Pages",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (pages.isNotEmpty()) {
                                Text(
                                    text = "${pages.size} saved ${if (pages.size == 1) "page" else "pages"}",
                                    fontSize = 12.sp,
                                    color = appTheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        if (canSaveCurrentPage && onSaveCurrentPage != null) {
                            com.example.ui.components.BouncyTextButton(
                                onClick = onSaveCurrentPage,
                                modifier = Modifier.testTag("offline_save_current_btn")
                            ) {
                                Text(
                                    text = "Save current",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = appTheme.primary
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            if (pages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(appTheme.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OfflinePin,
                                contentDescription = null,
                                tint = appTheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "No offline pages saved yet",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp,
                            color = appTheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Use \"Save Page Offline\" in the browser menu while viewing any webpage, then tap Offline page to read them here.",
                            fontSize = 13.sp,
                            color = appTheme.onSurfaceVariant,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        if (canSaveCurrentPage && onSaveCurrentPage != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            com.example.ui.components.BouncyButton(
                                onClick = onSaveCurrentPage,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("offline_empty_save_btn")
                            ) {
                                Text("Save Current Page", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(pages, key = { it.id }) { item ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                            border = BorderStroke(1.dp, appTheme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPage(item) }
                                .testTag("offline_page_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = appTheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.OfflinePin,
                                            contentDescription = null,
                                            tint = appTheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title.ifBlank { item.url },
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = appTheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.url,
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${BrowserDownloadManager.formatBytes(item.sizeBytes)} • ${formatter.format(Date(item.savedAt))}",
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePage(item) },
                                    modifier = Modifier.testTag("offline_page_delete_${item.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete offline page",
                                        tint = Color(0xFFE53935),
                                        modifier = Modifier.size(20.dp)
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
