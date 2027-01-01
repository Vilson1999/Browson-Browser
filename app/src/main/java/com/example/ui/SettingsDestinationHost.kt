package com.example.ui

import android.content.Context
import androidx.compose.runtime.Composable
import com.example.blocker.ContentBlockerEngine
import com.example.data.MasterBackupSection
import com.example.model.DownloadFolderPreset
import com.example.sync.DeviceSyncController
import com.example.sync.DeviceSyncState
import com.example.sync.DeviceSyncStore
import com.example.ui.components.AppNotificationBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun SettingsDestinationHost(
    uiState: BrowserUiState,
    viewModel: BrowserViewModel,
    context: Context,
    scope: CoroutineScope,
    deviceSyncState: DeviceSyncState,
    authenticateOrRun: (requireAuth: Boolean, reason: String, onAuthenticated: () -> Unit) -> Unit,
    onExportMasterBackupWithOptions: ((Set<MasterBackupSection>, String?) -> Unit)?,
    onImportMasterBackup: (() -> Unit)?,
    onExportHomeBackup: () -> Unit,
    onImportHomeBackup: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportEncryptedBackup: ((String) -> Unit)?,
    onImportEncryptedBackup: ((String) -> Unit)?,
    onExportEncryptedLogins: (String) -> Unit,
    onImportEncryptedLogins: (String) -> Unit,
    onChooseCustomDownloadFolder: () -> Unit,
    onChooseAutoBackupFolder: () -> Unit,
    onRestoreLatestAutoBackup: () -> Unit
) {
    SettingsScreen(
        uiState = uiState,
        onBack = viewModel::closeSettingsScreen,
        onThemeModeChange = viewModel::setThemeMode,
        onToggleAmoledMode = viewModel::setAmoledMode,
        onToggleMaterialDesignUi = viewModel::setMaterialDesignUi,
        onUiDesignTierChange = viewModel::setUiDesignTier,
        onToggleBlurUi = viewModel::setBlurUiEnabled,
        onToggleFloatingToolbar = viewModel::setFloatingToolbarEnabled,
        onTogglePillAddressBar = viewModel::setPillAddressBarEnabled,
        onToggleFloatingAddressBar = viewModel::setFloatingAddressBarEnabled,
        onAddressBarPositionChange = viewModel::setAddressBarPosition,
        onToggleNarrowBars = viewModel::setNarrowBarsEnabled,
        onToggleReduceAnimations = viewModel::setReduceAnimations,
        onAnimationScaleChange = viewModel::setAnimationScale,
        onToggleAnimationsEnabled = viewModel::setAnimationsEnabled,
        onAnimationTypeChange = viewModel::setAnimationType,
        onDefaultSearchEngineChange = viewModel::setDefaultSearchEngine,
        onToggleSearchSuggestions = viewModel::setSearchSuggestionsEnabled,
        onToggleSpeedDialsOnHome = viewModel::setShowSpeedDialsOnHome,
        onToggleBookmarksOnHome = viewModel::setShowBookmarksOnHome,
        onToggleRecentOnHome = viewModel::setShowRecentOnHome,
        onToggleHideAddressBarOnScroll = viewModel::setHideAddressBarOnScroll,
        onToggleHideToolbarOnScroll = viewModel::setHideToolbarOnScroll,
        onRemoveTool = viewModel::removeToolFromMenu,
        onAddTool = viewModel::addToolToMenu,
        onMoveTool = viewModel::moveToolInMenu,
        onResetTools = viewModel::resetToolMenu,
        onRemoveBottomTool = viewModel::removeBottomToolFromMenu,
        onAddBottomTool = viewModel::addBottomToolToMenu,
        onMoveBottomTool = viewModel::moveBottomToolInMenu,
        onResetBottomTools = viewModel::resetBottomToolMenu,
        onRemoveToolbarTool = viewModel::removeToolFromToolbar,
        onAddToolbarTool = viewModel::addToolToToolbar,
        onMoveToolbarTool = viewModel::moveToolInToolbar,
        onResetToolbar = viewModel::resetToolbar,
        onOpenBookmarks = viewModel::openBookmarkScreen,
        onOpenDownloads = viewModel::openDownloadScreen,
        onClearCompletedDownloads = viewModel::clearCompletedDownloads,
        onClearAllDownloads = viewModel::clearAllDownloads,
        onToggleUiGradient = viewModel::setUiGradientEnabled,
        onSelectUiGradient = viewModel::setUiGradient,
        onSelectNormalColor = viewModel::setSingleAppColor,
        onResetColor = viewModel::resetAppColor,
        onToggleHomeWallpaperEnabled = viewModel::setHomeWallpaperEnabled,
        onSelectHomeWallpaper = viewModel::selectHomeWallpaper,
        onImportHomeWallpaper = { uri, onComplete -> viewModel.importHomeWallpaper(context, uri, onComplete) },
        onTogglePinHomeWallpaper = viewModel::togglePinHomeWallpaper,
        onDeleteHomeWallpaper = { id -> viewModel.deleteHomeWallpaper(context, id) },
        onToggleDesktopMode = viewModel::setDesktopMode,
        onViewModeChange = viewModel::setViewMode,
        onToggleJavaScript = viewModel::setJavaScriptEnabled,
        onToggleBlockThirdPartyCookies = viewModel::setBlockThirdPartyCookies,
        onToggleAdBlock = { enabled ->
            ContentBlockerEngine.setAdBlockerEnabled(enabled)
            viewModel.setAdBlockEnabled(enabled)
        },
        onDnsProviderChange = viewModel::setDnsProvider,
        onToggleSafeBrowsing = viewModel::setSafeBrowsingEnabled,
        onToggleAntiTrackingStrict = viewModel::setAntiTrackingStrictEnabled,
        onToggleHttpsOnly = viewModel::setHttpsOnlyMode,
        onToggleForceDarkWeb = viewModel::setForceDarkWeb,
        onToggleSiteThemeColorBar = viewModel::setSiteThemeColorBarEnabled,
        onToggleShowTabPreviews = viewModel::setShowTabPreviews,
        onTextZoomChange = viewModel::setTextZoomPercent,
        onWebZoomChange = viewModel::setWebZoomPercent,
        onTogglePinchToZoom = viewModel::setPinchToZoomEnabled,
        onToggleTextWrap = viewModel::setTextWrapEnabled,
        onToggleFullscreen = viewModel::toggleFullscreen,
        onClearBrowsingData = viewModel::clearBrowsingData,
        onClearSelectedBrowsingData = viewModel::clearSelectedBrowsingData,
        onUpdateClearDataOnExitSelection = viewModel::setClearDataOnExitSelection,
        onResetAllSettings = {
            ContentBlockerEngine.resetToDefaults()
            viewModel.resetAllSettings()
        },
        onToggleDnsEnabled = { viewModel.setDnsEnabled(it) },
        onAddCustomDns = { name, address, forceDoh -> viewModel.addCustomDns(name, address, forceDoh) },
        onUpdateCustomDns = { id, name, address, forceDoh -> viewModel.updateCustomDns(id, name, address, forceDoh) },
        onSelectCustomDns = { viewModel.selectCustomDns(it) },
        onRemoveCustomDns = { viewModel.removeCustomDns(it) },
        onToggleProxyEnabled = { viewModel.setProxyEnabled(it) },
        onSelectProxy = { viewModel.selectProxy(it) },
        onAddProxy = { name, type, host, portText, username, password, bypassRules ->
            viewModel.addProxy(name, type, host, portText, username, password, bypassRules)
        },
        onUpdateProxy = { id, name, type, host, portText, username, password, bypassRules ->
            viewModel.updateProxy(id, name, type, host, portText, username, password, bypassRules)
        },
        onRemoveProxy = { viewModel.removeProxy(it) },
        onProxyBypassRulesChange = { viewModel.setProxyBypassRules(it) },
        onToggleProxyRouteDownloads = { viewModel.setProxyRouteDownloads(it) },
        onToggleProxyRouteSuggestions = { viewModel.setProxyRouteSuggestions(it) },
        onToggleProxyDirectFallback = { viewModel.setProxyDirectFallback(it) },
        onToggleProxyIncognitoOnly = { viewModel.setProxyIncognitoOnly(it) },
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
        onToggleMediaFilter = { viewModel.setMediaFilterEnabled(it) },
        onMediaFilterMinDurationChange = { viewModel.setMediaFilterMinDurationSec(it) },
        onMediaFilterMinSizeChange = { viewModel.setMediaFilterMinSizeBytes(it) },
        onMediaFilterMaxQualityChange = { viewModel.setMediaFilterMaxQualityP(it) },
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
        onToggleAutoClean24h = { viewModel.setAutoCleanCache24hEnabled(it) },
        onToggleAutoClean7d = { viewModel.setAutoCleanCache7dEnabled(it) },
        onToggleAutoClean14d = { viewModel.setAutoCleanCache14dEnabled(it) },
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
            DeviceSyncStore.setEnabled(enabled)
            if (!enabled) {
                DeviceSyncController.stopHostSession()
            }
            AppNotificationBus.show(if (enabled) "Device sync enabled" else "Device sync turned off")
        },
        onStartDeviceSyncHost = { direction ->
            DeviceSyncController.startHostSession(
                context = context,
                direction = direction,
                uiStateProvider = { viewModel.uiState.value },
                onApplyMergedPayload = { payload, sections ->
                    viewModel.applyMasterBackup(payload, sections)
                },
                onApplyTabMenu = { tabs, groupingEnabled ->
                    viewModel.applySyncedTabMenu(tabs, groupingEnabled)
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
            DeviceSyncController.stopHostSession()
        },
        onGenerateOfflineSyncCode = {
            scope.launch {
                DeviceSyncController.generateOfflineSyncCode(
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
                DeviceSyncController.syncFromInput(
                    context = context,
                    rawInput = code,
                    localState = viewModel.uiState.value,
                    onApplyMergedPayload = { payload, sections ->
                        viewModel.applyMasterBackup(payload, sections)
                    },
                    onApplyTabMenu = { tabs, groupingEnabled ->
                        viewModel.applySyncedTabMenu(tabs, groupingEnabled)
                    }
                )
            }
        },
        onSelectDeviceSyncDirection = { dir ->
            DeviceSyncStore.updateDirection(dir)
        },
        onUpdateDeviceSyncName = { name ->
            DeviceSyncStore.updateDeviceName(name)
        },
        onUpdateDeviceSyncOptions = { transform ->
            DeviceSyncStore.updateOption(transform)
        },
        onSaveDeviceSyncPassphrase = { passphrase ->
            DeviceSyncStore.savePassphrase(passphrase)
        },
        onClearDeviceSyncPassphrase = {
            DeviceSyncStore.clearPassphrase()
        }
    )
}
