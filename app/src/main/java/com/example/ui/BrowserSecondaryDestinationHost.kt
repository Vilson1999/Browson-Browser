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
        BrowserDestination.SETTINGS -> SettingsScreen(
            uiState = uiState,
            onBack = { viewModel.closeSettingsScreen() },
            onThemeModeChange = { viewModel.setThemeMode(it) },
            onToggleAmoledMode = { viewModel.setAmoledMode(it) },
            onToggleMaterialDesignUi = { viewModel.setMaterialDesignUi(it) },
            onUiDesignTierChange = { viewModel.setUiDesignTier(it) },
            onToggleFloatingToolbar = { viewModel.setFloatingToolbarEnabled(it) },
            onToggleFloatingAddressBar = { viewModel.setFloatingAddressBarEnabled(it) },
            onToggleNarrowBars = { viewModel.setNarrowBarsEnabled(it) },
            onToggleReduceAnimations = { viewModel.setReduceAnimations(it) },
            onAnimationScaleChange = { viewModel.setAnimationScale(it) },
            onToggleAnimationsEnabled = { viewModel.setAnimationsEnabled(it) },
            onAnimationTypeChange = { viewModel.setAnimationType(it) },
            onDefaultSearchEngineChange = { viewModel.setDefaultSearchEngine(it) },
            onToggleSearchSuggestions = { viewModel.setSearchSuggestionsEnabled(it) },
            onToggleSpeedDialsOnHome = { viewModel.setShowSpeedDialsOnHome(it) },
            onToggleBookmarksOnHome = { viewModel.setShowBookmarksOnHome(it) },
            onToggleRecentOnHome = { viewModel.setShowRecentOnHome(it) },
            onToggleHideAddressBarOnScroll = { viewModel.setHideAddressBarOnScroll(it) },
            onToggleHideToolbarOnScroll = { viewModel.setHideToolbarOnScroll(it) },
            onRemoveTool = { viewModel.removeToolFromMenu(it) },
            onAddTool = { viewModel.addToolToMenu(it) },
            onMoveTool = { from, to -> viewModel.moveToolInMenu(from, to) },
            onResetTools = { viewModel.resetToolMenu() },
            onRemoveToolbarTool = { viewModel.removeToolFromToolbar(it) },
            onAddToolbarTool = { viewModel.addToolToToolbar(it) },
            onMoveToolbarTool = { from, to -> viewModel.moveToolInToolbar(from, to) },
            onResetToolbar = { viewModel.resetToolbar() },
            onOpenBookmarks = { viewModel.openBookmarkScreen() },
            onOpenDownloads = { viewModel.openDownloadScreen() },
            onClearCompletedDownloads = { viewModel.clearCompletedDownloads() },
            onClearAllDownloads = { viewModel.clearAllDownloads() },
            onSelectUiGradient = { viewModel.setUiGradient(it) },
            onSelectNormalColor = { viewModel.setSingleAppColor(it) },
            onResetColor = { viewModel.resetAppColor() },
            onToggleHomeWallpaperEnabled = { viewModel.setHomeWallpaperEnabled(it) },
            onSelectHomeWallpaper = { viewModel.selectHomeWallpaper(it) },
            onImportHomeWallpaper = { uri, onComplete -> viewModel.importHomeWallpaper(context, uri, onComplete) },
            onTogglePinHomeWallpaper = { id -> viewModel.togglePinHomeWallpaper(id) },
            onDeleteHomeWallpaper = { id -> viewModel.deleteHomeWallpaper(context, id) },
            onToggleDesktopMode = { viewModel.setDesktopMode(it) },
            onToggleJavaScript = { viewModel.setJavaScriptEnabled(it) },
            onToggleBlockThirdPartyCookies = { viewModel.setBlockThirdPartyCookies(it) },
            onToggleAdBlock = { enabled ->
                ContentBlockerEngine.setAdBlockerEnabled(enabled)
                viewModel.setAdBlockEnabled(enabled)
            },
            onDnsProviderChange = { viewModel.setDnsProvider(it) },
            onToggleSafeBrowsing = { viewModel.setSafeBrowsingEnabled(it) },
            onToggleAntiTrackingStrict = { viewModel.setAntiTrackingStrictEnabled(it) },
            onToggleHttpsOnly = { viewModel.setHttpsOnlyMode(it) },
            onToggleForceDarkWeb = { viewModel.setForceDarkWeb(it) },
            onToggleSiteThemeColorBar = { viewModel.setSiteThemeColorBarEnabled(it) },
            onToggleShowTabPreviews = { viewModel.setShowTabPreviews(it) },
            onTextZoomChange = { viewModel.setTextZoomPercent(it) },
            onWebZoomChange = { viewModel.setWebZoomPercent(it) },
            onTogglePinchToZoom = { viewModel.setPinchToZoomEnabled(it) },
            onToggleTextWrap = { viewModel.setTextWrapEnabled(it) },
            onToggleFullscreen = { viewModel.toggleFullscreen() },
            onClearBrowsingData = { viewModel.clearBrowsingData() },
            onClearSelectedBrowsingData = { viewModel.clearSelectedBrowsingData(it) },
            onUpdateClearDataOnExitSelection = { viewModel.setClearDataOnExitSelection(it) },
            onResetAllSettings = {
                ContentBlockerEngine.resetToDefaults()
                viewModel.resetAllSettings()
            },
            onToggleDnsEnabled = { viewModel.setDnsEnabled(it) },
            onAddCustomDns = { name, address, forceDoh -> viewModel.addCustomDns(name, address, forceDoh) },
            onUpdateCustomDns = { id, name, address, forceDoh -> viewModel.updateCustomDns(id, name, address, forceDoh) },
            onSelectCustomDns = { viewModel.selectCustomDns(it) },
            onRemoveCustomDns = { viewModel.removeCustomDns(it) },
            initialSubPage = uiState.initialSettingsSubPage,
            closeOnBackFromInitialSubPage = uiState.returnToMenuSheetOnSettingsClose,
            onOpenPrivacyDashboard = { viewModel.openPrivacyDashboardScreen() },
            onResetPrivacyStats = { viewModel.resetPrivacyStats() },
            onToggleWifiOnlyDownloads = { viewModel.setWifiOnlyDownloads(it) },
            onToggleShowDownloadPreview = { viewModel.setShowDownloadPreview(it) },
            onTogglePopupDownloadMenu = { viewModel.setPopupDownloadMenuEnabled(it) },
            onMaxConcurrentDownloadsChange = { viewModel.setMaxConcurrentDownloads(it) },
            onToggleMultiThreadDownloads = { viewModel.setMultiThreadEnabled(it) },
            onMultiThreadCountChange = { viewModel.setMultiThreadCount(it) },
            onDownloadSpeedLimitChange = { viewModel.setDownloadSpeedLimitKbps(it) },
            onToggleSaveLoginDetails = { viewModel.setSaveLoginDetailsEnabled(it) },
            onToggleKeepWebsitesLoggedIn = { viewModel.setKeepWebsitesLoggedIn(it) },
            onDeleteSavedLogin = { viewModel.deleteSavedLogin(it) },
            onClearAllSavedLogins = { viewModel.clearAllSavedLogins() },
            onClearNeverSaveDomains = { viewModel.clearNeverSaveDomains() },
            onToggleAppSecurity = { viewModel.setAppSecurityEnabled(it) },
            onAddCustomSearchEngine = { name, tpl -> viewModel.addCustomSearchEngine(name, tpl) },
            onRemoveCustomSearchEngine = { id -> viewModel.removeCustomSearchEngine(id) },
            onSuggestionsPrivacyModeChange = { viewModel.setSuggestionsPrivacyMode(it) },
            onSessionRestoreModeChange = { viewModel.setSessionRestoreMode(it) },
            onToggleLockIncognito = { next ->
                authenticateOrRun(!next && uiState.lockIncognito, "Authenticate to disable Incognito lock") {
                    viewModel.setLockIncognito(next)
                }
            },
            onToggleLockSavedLogins = { next ->
                authenticateOrRun(!next && uiState.lockSavedLogins, "Authenticate to disable Saved Logins lock") {
                    viewModel.setLockSavedLogins(next)
                }
            },
            onRequireSavedLoginAuth = { proceed ->
                authenticateOrRun(uiState.lockSavedLogins, "Authenticate to view or copy saved password", proceed)
            },
            onExportMasterBackupWithOptions = onExportMasterBackupWithOptions,
            onImportMasterBackup = onImportMasterBackup,
            onExportHomeBackup = onExportHomeBackup,
            onImportHomeBackup = onImportHomeBackup,
            onExportBackup = onExportBackup,
            onImportBackup = onImportBackup,
            onExportEncryptedBackupWithPassphrase = onExportEncryptedBackup,
            onImportEncryptedBackupWithPassphrase = onImportEncryptedBackup,
            onClearSiteDataForDomain = { viewModel.clearSiteDataForDomain(it) },
            onUpdateSiteRule = { domain, transform -> viewModel.updateSiteRule(domain, transform) },
            onResetSiteRule = { viewModel.resetSiteRule(it) },
            onClearAllSiteData = { viewModel.clearAllSiteData() },
            onTogglePageMediaSniffing = { viewModel.setPageMediaSniffingEnabled(it) },
            onToggleDetectHlsStreams = { viewModel.setDetectHlsStreamsEnabled(it) },
            onToggleDetectAudioMedia = { viewModel.setDetectAudioMediaEnabled(it) },
            onToggleBackgroundMediaPlayback = { viewModel.setBackgroundMediaPlaybackEnabled(it) },
            onAddMediaGrabberWishlistSite = { viewModel.addMediaGrabberWishlistSite(it) },
            onRemoveMediaGrabberWishlistSite = { viewModel.removeMediaGrabberWishlistSite(it) },
            onClearMediaGrabberWishlist = { viewModel.clearMediaGrabberWishlist() },
            onAddMediaGrabberBlacklistSite = { viewModel.addMediaGrabberBlacklistSite(it) },
            onRemoveMediaGrabberBlacklistSite = { viewModel.removeMediaGrabberBlacklistSite(it) },
            onClearMediaGrabberBlacklist = { viewModel.clearMediaGrabberBlacklist() },
            onExternalAppLinkModeChange = { viewModel.setExternalAppLinkMode(it) },
            onTogglePullToRefresh = { viewModel.setPullToRefreshEnabled(it) },
            onToggleSwipeToolbarTabs = { viewModel.setSwipeToolbarToSwitchTabsEnabled(it) },
            onToggleSmartTabControl = { viewModel.setSmartTabControlEnabled(it) },
            onToggleRunningTabLimit = { viewModel.setRunningTabLimitEnabled(it) },
            onRunningTabLimitCountChange = { viewModel.setRunningTabLimitCount(it) },
            onToggleTabGrouping = { viewModel.setTabGroupingEnabled(it) },
            onToggleTabFreeze = { viewModel.setTabFreezeEnabled(it) },
            onTabFreezeTimeoutMinutesChange = { viewModel.setTabFreezeTimeoutMinutes(it) },
            onToggleTabAnimation = { viewModel.setTabAnimationEnabled(it) },
            onTabAnimationScaleChange = { viewModel.setTabAnimationScale(it) },
            onExportEncryptedLoginsWithPassphrase = onExportEncryptedLogins,
            onImportEncryptedLoginsWithPassphrase = onImportEncryptedLogins,
            onSelectDownloadPresetLocation = { preset ->
                viewModel.selectDownloadPresetLocation(preset)
                AppNotificationBus.show("Download folder: ${preset.label}", sizeScale = 1.3f)
            },
            onChooseCustomDownloadFolder = onChooseCustomDownloadFolder,
            onResetDefaultDownloadFolder = {
                viewModel.selectDownloadPresetLocation(DownloadFolderPreset.DOWNLOADS)
                AppNotificationBus.show(
                    "Reset download folder to ${DownloadFolderPreset.DOWNLOADS.label}",
                    sizeScale = 1.3f
                )
            },
            onToggleSmartCache = { viewModel.setSmartCacheEnabled(it) },
            onToggleClearUnnecessaryCacheOnExit = { viewModel.setClearUnnecessaryCacheOnExit(it) },
            onCleanUnnecessaryCacheNow = { viewModel.cleanUnnecessaryCacheNow() },
            onDeepCleanCacheNow = { viewModel.deepCleanCacheNow() },
            onRefreshSmartCacheStats = { viewModel.refreshSmartCacheStats() },
            onToggleAutoBackupEnabled = { enabled ->
                viewModel.setAutoBackupEnabled(enabled)
                AppNotificationBus.show(if (enabled) "Auto backup enabled" else "Auto backup turned off")
            },
            onSelectAutoBackupFrequency = { freq ->
                viewModel.setAutoBackupFrequency(freq)
                AppNotificationBus.show("Auto backup schedule: ${freq.label}")
            },
            onToggleAutoBackupCategory = { settings, speedDials, bookmarks, passwords ->
                viewModel.setAutoBackupCategories(settings, speedDials, bookmarks, passwords)
            },
            onToggleAutoBackupHomeBookmarks = { checked ->
                viewModel.setAutoBackupCategories(includeHomeBookmarks = checked)
            },
            onToggleAutoBackupHistory = { checked ->
                viewModel.setAutoBackupCategories(includeHistory = checked)
            },
            onChooseAutoBackupFolder = onChooseAutoBackupFolder,
            onResetAutoBackupFolder = {
                viewModel.resetAutoBackupFolder()
                AppNotificationBus.show("Auto backup folder reset to Browson/backup")
            },
            onSaveAutoBackupPassphrase = { passphrase -> viewModel.setAutoBackupPassphrase(passphrase) },
            onClearAutoBackupPassphrase = { viewModel.clearAutoBackupPassphrase() },
            onRunAutoBackupNow = {
                viewModel.runAutoBackupNow { result ->
                    result.onSuccess { info ->
                        val encText = if (info.isEncrypted) "Encrypted backup" else "Backup"
                        AppNotificationBus.show("$encText saved to ${info.locationLabel}")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Auto backup failed", isError = true)
                    }
                }
            },
            onRestoreLatestAutoBackup = onRestoreLatestAutoBackup,
            syncState = deviceSyncState,
            onToggleDeviceSyncEnabled = { enabled ->
                com.example.sync.DeviceSyncStore.setEnabled(enabled)
                if (!enabled) {
                    com.example.sync.DeviceSyncController.stopHostSession()
                }
                AppNotificationBus.show(if (enabled) "Device sync enabled" else "Device sync turned off")
            },
            onStartDeviceSyncHost = { direction ->
                com.example.sync.DeviceSyncController.startHostSession(
                    context = context,
                    direction = direction,
                    uiStateProvider = { viewModel.uiState.value },
                    onApplyMergedPayload = { payload, sections ->
                        viewModel.applyMasterBackup(payload, sections)
                    }
                ).onSuccess { session ->
                    if (session.isOfflineFallback) {
                        AppNotificationBus.show("No Wi-Fi found — created offline sync code")
                    } else {
                        AppNotificationBus.show("Ready to sync on ${session.ipAddress}")
                    }
                }.onFailure { err ->
                    AppNotificationBus.show(err.message ?: "Could not start sync session", isError = true)
                }
            },
            onStopDeviceSyncHost = {
                com.example.sync.DeviceSyncController.stopHostSession()
            },
            onGenerateOfflineSyncCode = {
                scope.launch {
                    com.example.sync.DeviceSyncController.generateOfflineSyncCode(
                        context = context,
                        localState = viewModel.uiState.value
                    ).onSuccess {
                        AppNotificationBus.show("Offline sync code ready")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Could not create offline code", isError = true)
                    }
                }
            },
            onSubmitDeviceSyncCode = { code ->
                scope.launch {
                    com.example.sync.DeviceSyncController.syncFromInput(
                        context = context,
                        rawInput = code,
                        localState = viewModel.uiState.value,
                        onApplyMergedPayload = { payload, sections ->
                            viewModel.applyMasterBackup(payload, sections)
                        }
                    )
                }
            },
            onSelectDeviceSyncDirection = { dir ->
                com.example.sync.DeviceSyncStore.updateDirection(dir)
            },
            onUpdateDeviceSyncName = { name ->
                com.example.sync.DeviceSyncStore.updateDeviceName(name)
            },
            onUpdateDeviceSyncOptions = { transform ->
                com.example.sync.DeviceSyncStore.updateOption(transform)
            },
            onSaveDeviceSyncPassphrase = { passphrase ->
                com.example.sync.DeviceSyncStore.savePassphrase(passphrase)
            },
            onClearDeviceSyncPassphrase = {
                com.example.sync.DeviceSyncStore.clearPassphrase()
            }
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
            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
            onDeleteHistory = { viewModel.deleteHistory(it) },
            onClose = { viewModel.closeHistoryScreen() },
            onAddToBookmarks = { title, url -> viewModel.addBookmark(title, url) },
            onAddToSpeedDial = { title, url ->
                viewModel.addBookmarkToSpeedDial(BookmarkItem(UUID.randomUUID().toString(), title, url))
            }
        )

        BrowserDestination.DOWNLOADS -> DownloadScreen(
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
            onClearCompleted = { viewModel.clearCompletedDownloads() },
            onClearAllDownloads = { viewModel.clearAllDownloads() },
            isGlobalTurtleMode = uiState.downloadSpeedLimitKbps == com.example.downloads.BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS,
            turtleModeDownloadIds = uiState.turtleModeDownloadIds,
            turtleExcludedDownloadIds = uiState.turtleExcludedDownloadIds,
            waitForWifiDownloadIds = uiState.waitForWifiDownloadIds,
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
            onClose = { viewModel.closeDownloadScreen() }
        )

        BrowserDestination.BOOKMARKS -> BookmarkScreen(
            bookmarks = uiState.bookmarks,
            folders = uiState.bookmarkFolders,
            selectedFolderId = uiState.selectedBookmarkFolderId,
            onSelectFolder = { viewModel.selectBookmarkFolder(it) },
            onCreateFolder = { name, color -> viewModel.createBookmarkFolder(name, color) },
            onDeleteFolder = { viewModel.deleteBookmarkFolder(it) },
            onNavigateToUrl = { url, title -> viewModel.navigateToUrl(url, title) },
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
