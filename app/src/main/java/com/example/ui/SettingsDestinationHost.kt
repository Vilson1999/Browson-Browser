package com.example.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.blocker.ContentBlockerEngine
import com.example.data.AutoBackupFrequency
import com.example.data.CustomSearchEngine
import com.example.data.HomeWallpaperItem
import com.example.data.MasterBackupSection
import com.example.data.SessionRestoreMode
import com.example.data.SiteRule
import com.example.data.SuggestionsPrivacyMode
import com.example.dns.CustomDnsServer
import com.example.model.AddressBarPosition
import com.example.model.AnimationType
import com.example.model.BrowserViewMode
import com.example.model.DownloadFolderPreset
import com.example.model.ExternalAppLinkMode
import com.example.model.UiDesignTier
import com.example.network.DnsProvider
import com.example.proxy.ProxyServer
import com.example.proxy.ProxyType
import com.example.sync.DeviceSyncController
import com.example.sync.DeviceSyncDirection
import com.example.sync.DeviceSyncOptions
import com.example.sync.DeviceSyncState
import com.example.sync.DeviceSyncStore
import com.example.ui.components.AppNotificationBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Holds stable callbacks outside the Composable body so Compose does not emit
 * inline remember/changed slots for all ~160 SettingsScreen arguments inside
 * [SettingsDestinationHost] (which would exceed the JVM 64KB method limit).
 */
private class SettingsHostBindings(
    private val viewModel: BrowserViewModel,
    private val context: Context,
    private val scope: CoroutineScope,
    var authenticateOrRun: (Boolean, String, () -> Unit) -> Unit
) {
    val onBack: () -> Unit = viewModel::closeSettingsScreen
    val onThemeModeChange: (ThemeMode) -> Unit = viewModel::setThemeMode
    val onToggleAmoledMode: (Boolean) -> Unit = viewModel::setAmoledMode
    val onToggleMaterialDesignUi: (Boolean) -> Unit = viewModel::setMaterialDesignUi
    val onUiDesignTierChange: (UiDesignTier) -> Unit = viewModel::setUiDesignTier
    val onToggleBlurUi: (Boolean) -> Unit = viewModel::setBlurUiEnabled
    val onToggleFloatingToolbar: (Boolean) -> Unit = viewModel::setFloatingToolbarEnabled
    val onTogglePillAddressBar: (Boolean) -> Unit = viewModel::setPillAddressBarEnabled
    val onToggleFloatingAddressBar: (Boolean) -> Unit = viewModel::setFloatingAddressBarEnabled
    val onAddressBarPositionChange: (AddressBarPosition) -> Unit = viewModel::setAddressBarPosition
    val onToggleNarrowBars: (Boolean) -> Unit = viewModel::setNarrowBarsEnabled
    val onToggleReduceAnimations: (Boolean) -> Unit = viewModel::setReduceAnimations
    val onAnimationScaleChange: (Float) -> Unit = viewModel::setAnimationScale
    val onToggleAnimationsEnabled: (Boolean) -> Unit = viewModel::setAnimationsEnabled
    val onAnimationTypeChange: (AnimationType) -> Unit = viewModel::setAnimationType
    val onDefaultSearchEngineChange: (String) -> Unit = viewModel::setDefaultSearchEngine
    val onToggleSearchSuggestions: (Boolean) -> Unit = viewModel::setSearchSuggestionsEnabled
    val onToggleSpeedDialsOnHome: (Boolean) -> Unit = viewModel::setShowSpeedDialsOnHome
    val onToggleBookmarksOnHome: (Boolean) -> Unit = viewModel::setShowBookmarksOnHome
    val onToggleRecentOnHome: (Boolean) -> Unit = viewModel::setShowRecentOnHome
    val onToggleHideAddressBarOnScroll: (Boolean) -> Unit = viewModel::setHideAddressBarOnScroll
    val onToggleHideToolbarOnScroll: (Boolean) -> Unit = viewModel::setHideToolbarOnScroll
    val onRemoveTool: (String) -> Unit = viewModel::removeToolFromMenu
    val onAddTool: (String) -> Unit = viewModel::addToolToMenu
    val onMoveTool: (Int, Int) -> Unit = viewModel::moveToolInMenu
    val onResetTools: () -> Unit = viewModel::resetToolMenu
    val onRemoveBottomTool: (String) -> Boolean = viewModel::removeBottomToolFromMenu
    val onAddBottomTool: (String) -> Boolean = viewModel::addBottomToolToMenu
    val onMoveBottomTool: (Int, Int) -> Unit = viewModel::moveBottomToolInMenu
    val onResetBottomTools: () -> Unit = viewModel::resetBottomToolMenu
    val onRemoveToolbarTool: (String) -> Boolean = viewModel::removeToolFromToolbar
    val onAddToolbarTool: (String) -> Boolean = viewModel::addToolToToolbar
    val onMoveToolbarTool: (Int, Int) -> Unit = viewModel::moveToolInToolbar
    val onResetToolbar: () -> Unit = viewModel::resetToolbar
    val onOpenBookmarks: () -> Unit = viewModel::openBookmarkScreen
    val onOpenDownloads: () -> Unit = viewModel::openDownloadScreen
    val onClearCompletedDownloads: () -> Unit = viewModel::clearCompletedDownloads
    val onClearAllDownloads: () -> Unit = viewModel::clearAllDownloads
    val onToggleUiGradient: (Boolean) -> Unit = viewModel::setUiGradientEnabled
    val onSelectUiGradient: (String?) -> Unit = viewModel::setUiGradient
    val onSelectNormalColor: (Long) -> Unit = viewModel::setSingleAppColor
    val onResetColor: () -> Unit = viewModel::resetAppColor
    val onToggleHomeWallpaperEnabled: (Boolean) -> Unit = viewModel::setHomeWallpaperEnabled
    val onSelectHomeWallpaper: (String?) -> Unit = viewModel::selectHomeWallpaper
    val onImportHomeWallpaper: (Uri, (Result<HomeWallpaperItem>) -> Unit) -> Unit = { uri, onComplete ->
        viewModel.importHomeWallpaper(context, uri, onComplete)
    }
    val onTogglePinHomeWallpaper: (String) -> Unit = viewModel::togglePinHomeWallpaper
    val onDeleteHomeWallpaper: (String) -> Unit = { id -> viewModel.deleteHomeWallpaper(context, id) }
    val onToggleDesktopMode: (Boolean) -> Unit = viewModel::setDesktopMode
    val onViewModeChange: (BrowserViewMode) -> Unit = viewModel::setViewMode
    val onToggleJavaScript: (Boolean) -> Unit = viewModel::setJavaScriptEnabled
    val onToggleBlockThirdPartyCookies: (Boolean) -> Unit = viewModel::setBlockThirdPartyCookies
    val onToggleAdBlock: (Boolean) -> Unit = { enabled ->
        ContentBlockerEngine.setAdBlockerEnabled(enabled)
        viewModel.setAdBlockEnabled(enabled)
    }
    val onDnsProviderChange: (DnsProvider) -> Unit = viewModel::setDnsProvider
    val onToggleSafeBrowsing: (Boolean) -> Unit = viewModel::setSafeBrowsingEnabled
    val onToggleAntiTrackingStrict: (Boolean) -> Unit = viewModel::setAntiTrackingStrictEnabled
    val onToggleHttpsOnly: (Boolean) -> Unit = viewModel::setHttpsOnlyMode
    val onToggleForceDarkWeb: (Boolean) -> Unit = viewModel::setForceDarkWeb
    val onToggleSiteThemeColorBar: (Boolean) -> Unit = viewModel::setSiteThemeColorBarEnabled
    val onToggleShowTabPreviews: (Boolean) -> Unit = viewModel::setShowTabPreviews
    val onTextZoomChange: (Int) -> Unit = viewModel::setTextZoomPercent
    val onWebZoomChange: (Int) -> Unit = viewModel::setWebZoomPercent
    val onTogglePinchToZoom: (Boolean) -> Unit = viewModel::setPinchToZoomEnabled
    val onToggleTextWrap: (Boolean) -> Unit = viewModel::setTextWrapEnabled
    val onToggleFullscreen: () -> Unit = viewModel::toggleFullscreen
    val onClearBrowsingData: () -> Unit = viewModel::clearBrowsingData
    val onClearSelectedBrowsingData: (ClearDataSelection) -> Unit = viewModel::clearSelectedBrowsingData
    val onUpdateClearDataOnExitSelection: (ClearDataSelection) -> Unit = viewModel::setClearDataOnExitSelection
    val onResetAllSettings: () -> Unit = {
        ContentBlockerEngine.resetToDefaults()
        viewModel.resetAllSettings()
    }
    val onToggleDnsEnabled: (Boolean) -> Unit = viewModel::setDnsEnabled
    val onAddCustomDns: (String, String, Boolean?) -> Result<CustomDnsServer> = viewModel::addCustomDns
    val onUpdateCustomDns: (String, String, String, Boolean?) -> Result<CustomDnsServer> = viewModel::updateCustomDns
    val onSelectCustomDns: (String) -> Unit = viewModel::selectCustomDns
    val onRemoveCustomDns: (String) -> Unit = viewModel::removeCustomDns
    val onToggleProxyEnabled: (Boolean) -> Unit = viewModel::setProxyEnabled
    val onSelectProxy: (String) -> Unit = viewModel::selectProxy
    val onAddProxy: (String, ProxyType, String, String, String, String, String) -> Result<ProxyServer> =
        viewModel::addProxy
    val onUpdateProxy: (String, String, ProxyType, String, String, String, String, String) -> Result<ProxyServer> =
        viewModel::updateProxy
    val onRemoveProxy: (String) -> Unit = viewModel::removeProxy
    val onProxyBypassRulesChange: (String) -> Unit = viewModel::setProxyBypassRules
    val onToggleProxyRouteDownloads: (Boolean) -> Unit = viewModel::setProxyRouteDownloads
    val onToggleProxyRouteSuggestions: (Boolean) -> Unit = viewModel::setProxyRouteSuggestions
    val onToggleProxyDirectFallback: (Boolean) -> Unit = viewModel::setProxyDirectFallback
    val onToggleProxyIncognitoOnly: (Boolean) -> Unit = viewModel::setProxyIncognitoOnly
    val onOpenPrivacyDashboard: () -> Unit = viewModel::openPrivacyDashboardScreen
    val onResetPrivacyStats: () -> Unit = viewModel::resetPrivacyStats
    val onToggleWifiOnlyDownloads: (Boolean) -> Unit = viewModel::setWifiOnlyDownloads
    val onToggleShowDownloadPreview: (Boolean) -> Unit = viewModel::setShowDownloadPreview
    val onTogglePopupDownloadMenu: (Boolean) -> Unit = viewModel::setPopupDownloadMenuEnabled
    val onToggleDownloadSwipeGestures: (Boolean) -> Unit = viewModel::setDownloadSwipeGesturesEnabled
    val onMaxConcurrentDownloadsChange: (Int) -> Unit = viewModel::setMaxConcurrentDownloads
    val onToggleMultiThreadDownloads: (Boolean) -> Unit = viewModel::setMultiThreadEnabled
    val onMultiThreadCountChange: (Int) -> Unit = viewModel::setMultiThreadCount
    val onDownloadSpeedLimitChange: (Int) -> Unit = viewModel::setDownloadSpeedLimitKbps
    val onToggleSaveLoginDetails: (Boolean) -> Unit = viewModel::setSaveLoginDetailsEnabled
    val onToggleKeepWebsitesLoggedIn: (Boolean) -> Unit = viewModel::setKeepWebsitesLoggedIn
    val onDeleteSavedLogin: (String) -> Unit = viewModel::deleteSavedLogin
    val onClearAllSavedLogins: () -> Unit = viewModel::clearAllSavedLogins
    val onClearNeverSaveDomains: () -> Unit = viewModel::clearNeverSaveDomains
    val onToggleAppSecurity: (Boolean) -> Unit = viewModel::setAppSecurityEnabled
    val onAddCustomSearchEngine: (String, String) -> Result<CustomSearchEngine> = viewModel::addCustomSearchEngine
    val onRemoveCustomSearchEngine: (String) -> Unit = viewModel::removeCustomSearchEngine
    val onSuggestionsPrivacyModeChange: (SuggestionsPrivacyMode) -> Unit = viewModel::setSuggestionsPrivacyMode
    val onSessionRestoreModeChange: (SessionRestoreMode) -> Unit = viewModel::setSessionRestoreMode
    val onToggleLockIncognito: (Boolean) -> Unit = { next ->
        authenticateOrRun(
            !next && viewModel.uiState.value.lockIncognito,
            "Authenticate to disable Incognito lock"
        ) {
            viewModel.setLockIncognito(next)
        }
    }
    val onToggleLockSavedLogins: (Boolean) -> Unit = { next ->
        authenticateOrRun(
            !next && viewModel.uiState.value.lockSavedLogins,
            "Authenticate to disable Saved Logins lock"
        ) {
            viewModel.setLockSavedLogins(next)
        }
    }
    val onRequireSavedLoginAuth: (() -> Unit) -> Unit = { proceed ->
        authenticateOrRun(
            viewModel.uiState.value.lockSavedLogins,
            "Authenticate to view or copy saved password",
            proceed
        )
    }
    val onClearSiteDataForDomain: (String) -> Unit = { viewModel.clearSiteDataForDomain(it) }
    val onClearCookiesForDomain: (String) -> Unit = { viewModel.clearCookiesForDomain(it) }
    val onClearStorageForDomain: (String) -> Unit = { viewModel.clearStorageForDomain(it) }
    val onResetSitePermissionsForDomain: (String) -> Unit = viewModel::resetSitePermissionsForDomain
    val onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit = viewModel::updateSiteRule
    val onResetSiteRule: (String) -> Unit = viewModel::resetSiteRule
    val onClearAllSiteData: () -> Unit = viewModel::clearAllSiteData
    val onToggleMediaGrabberEnabled: (Boolean) -> Unit = viewModel::setMediaGrabberEnabled
    val onTogglePageMediaSniffing: (Boolean) -> Unit = viewModel::setPageMediaSniffingEnabled
    val onToggleDetectHlsStreams: (Boolean) -> Unit = viewModel::setDetectHlsStreamsEnabled
    val onToggleDetectAudioMedia: (Boolean) -> Unit = viewModel::setDetectAudioMediaEnabled
    val onToggleBackgroundMediaPlayback: (Boolean) -> Unit = viewModel::setBackgroundMediaPlaybackEnabled
    val onToggleMediaFilter: (Boolean) -> Unit = viewModel::setMediaFilterEnabled
    val onMediaFilterMinDurationChange: (Int) -> Unit = viewModel::setMediaFilterMinDurationSec
    val onMediaFilterMinSizeChange: (Long) -> Unit = viewModel::setMediaFilterMinSizeBytes
    val onMediaFilterMaxQualityChange: (Int) -> Unit = viewModel::setMediaFilterMaxQualityP
    val onAddMediaGrabberWishlistSite: (String) -> Result<String> = viewModel::addMediaGrabberWishlistSite
    val onRemoveMediaGrabberWishlistSite: (String) -> Unit = viewModel::removeMediaGrabberWishlistSite
    val onClearMediaGrabberWishlist: () -> Unit = viewModel::clearMediaGrabberWishlist
    val onAddMediaGrabberBlacklistSite: (String) -> Result<String> = viewModel::addMediaGrabberBlacklistSite
    val onRemoveMediaGrabberBlacklistSite: (String) -> Unit = viewModel::removeMediaGrabberBlacklistSite
    val onClearMediaGrabberBlacklist: () -> Unit = viewModel::clearMediaGrabberBlacklist
    val onExternalAppLinkModeChange: (ExternalAppLinkMode) -> Unit = viewModel::setExternalAppLinkMode
    val onTogglePullToRefresh: (Boolean) -> Unit = viewModel::setPullToRefreshEnabled
    val onToggleSwipeToolbarTabs: (Boolean) -> Unit = viewModel::setSwipeToolbarToSwitchTabsEnabled
    val onToggleSmartTabControl: (Boolean) -> Unit = viewModel::setSmartTabControlEnabled
    val onToggleRunningTabLimit: (Boolean) -> Unit = viewModel::setRunningTabLimitEnabled
    val onRunningTabLimitCountChange: (Int) -> Unit = viewModel::setRunningTabLimitCount
    val onToggleTabGrouping: (Boolean) -> Unit = viewModel::setTabGroupingEnabled
    val onToggleTabFreeze: (Boolean) -> Unit = viewModel::setTabFreezeEnabled
    val onTabFreezeTimeoutMinutesChange: (Int) -> Unit = viewModel::setTabFreezeTimeoutMinutes
    val onToggleTabAnimation: (Boolean) -> Unit = viewModel::setTabAnimationEnabled
    val onTabAnimationScaleChange: (Float) -> Unit = viewModel::setTabAnimationScale
    val onSelectDownloadPresetLocation: (DownloadFolderPreset) -> Unit = { preset ->
        viewModel.selectDownloadPresetLocation(preset)
        AppNotificationBus.show("Download folder: ${preset.label}", sizeScale = 1.3f)
    }
    val onResetDefaultDownloadFolder: () -> Unit = {
        viewModel.selectDownloadPresetLocation(DownloadFolderPreset.DOWNLOADS)
        AppNotificationBus.show(
            "Reset download folder to ${DownloadFolderPreset.DOWNLOADS.label}",
            sizeScale = 1.3f
        )
    }
    val onToggleSmartCache: (Boolean) -> Unit = viewModel::setSmartCacheEnabled
    val onToggleClearUnnecessaryCacheOnExit: (Boolean) -> Unit = viewModel::setClearUnnecessaryCacheOnExit
    val onToggleAutoClean24h: (Boolean) -> Unit = viewModel::setAutoCleanCache24hEnabled
    val onToggleAutoClean7d: (Boolean) -> Unit = viewModel::setAutoCleanCache7dEnabled
    val onToggleAutoClean14d: (Boolean) -> Unit = viewModel::setAutoCleanCache14dEnabled
    val onCleanUnnecessaryCacheNow: () -> Unit = viewModel::cleanUnnecessaryCacheNow
    val onDeepCleanCacheNow: () -> Unit = viewModel::deepCleanCacheNow
    val onRefreshSmartCacheStats: () -> Unit = viewModel::refreshSmartCacheStats
    val onToggleAutoBackupEnabled: (Boolean) -> Unit = { enabled ->
        viewModel.setAutoBackupEnabled(enabled)
        AppNotificationBus.show(if (enabled) "Auto backup enabled" else "Auto backup turned off")
    }
    val onSelectAutoBackupFrequency: (AutoBackupFrequency) -> Unit = { freq ->
        viewModel.setAutoBackupFrequency(freq)
        AppNotificationBus.show("Auto backup schedule: ${freq.label}")
    }
    val onToggleAutoBackupCategory: (Boolean?, Boolean?, Boolean?, Boolean?) -> Unit =
        { settings, speedDials, bookmarks, passwords ->
            viewModel.setAutoBackupCategories(settings, speedDials, bookmarks, passwords)
        }
    val onToggleAutoBackupHomeBookmarks: (Boolean) -> Unit = { checked ->
        viewModel.setAutoBackupCategories(includeHomeBookmarks = checked)
    }
    val onToggleAutoBackupHistory: (Boolean) -> Unit = { checked ->
        viewModel.setAutoBackupCategories(includeHistory = checked)
    }
    val onResetAutoBackupFolder: () -> Unit = {
        viewModel.resetAutoBackupFolder()
        AppNotificationBus.show("Auto backup folder reset to Browson/backup")
    }
    val onSaveAutoBackupPassphrase: (String) -> Result<Unit> = viewModel::setAutoBackupPassphrase
    val onClearAutoBackupPassphrase: () -> Unit = viewModel::clearAutoBackupPassphrase
    val onRunAutoBackupNow: () -> Unit = {
        viewModel.runAutoBackupNow { result ->
            result.onSuccess { info ->
                val encText = if (info.isEncrypted) "Encrypted backup" else "Backup"
                AppNotificationBus.show("$encText saved to ${info.locationLabel}")
            }.onFailure { err ->
                AppNotificationBus.show(err.message ?: "Auto backup failed", isError = true)
            }
        }
    }
    val onToggleDeviceSyncEnabled: (Boolean) -> Unit = { enabled ->
        DeviceSyncStore.setEnabled(enabled)
        if (!enabled) {
            DeviceSyncController.stopHostSession()
        }
        AppNotificationBus.show(if (enabled) "Device sync enabled" else "Device sync turned off")
    }
    val onStartDeviceSyncHost: (DeviceSyncDirection) -> Unit = { direction ->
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
    }
    val onStopDeviceSyncHost: () -> Unit = {
        DeviceSyncController.stopHostSession()
    }
    val onGenerateOfflineSyncCode: () -> Unit = {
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
    }
    val onSubmitDeviceSyncCode: (String) -> Unit = { code ->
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
    }
    val onSelectDeviceSyncDirection: (DeviceSyncDirection) -> Unit = DeviceSyncStore::updateDirection
    val onUpdateDeviceSyncName: (String) -> Result<String> = DeviceSyncStore::updateDeviceName
    val onUpdateDeviceSyncOptions: ((DeviceSyncOptions) -> DeviceSyncOptions) -> Unit = DeviceSyncStore::updateOption
    val onSaveDeviceSyncPassphrase: (String) -> Result<Unit> = DeviceSyncStore::savePassphrase
    val onClearDeviceSyncPassphrase: () -> Unit = DeviceSyncStore::clearPassphrase
}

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
    val bindings = remember(viewModel, context, scope) {
        SettingsHostBindings(viewModel, context, scope, authenticateOrRun)
    }
    bindings.authenticateOrRun = authenticateOrRun

    SettingsScreen(
        uiState = uiState,
        onBack = bindings.onBack,
        onThemeModeChange = bindings.onThemeModeChange,
        onToggleAmoledMode = bindings.onToggleAmoledMode,
        onToggleMaterialDesignUi = bindings.onToggleMaterialDesignUi,
        onUiDesignTierChange = bindings.onUiDesignTierChange,
        onToggleBlurUi = bindings.onToggleBlurUi,
        onToggleFloatingToolbar = bindings.onToggleFloatingToolbar,
        onTogglePillAddressBar = bindings.onTogglePillAddressBar,
        onToggleFloatingAddressBar = bindings.onToggleFloatingAddressBar,
        onAddressBarPositionChange = bindings.onAddressBarPositionChange,
        onToggleNarrowBars = bindings.onToggleNarrowBars,
        onToggleReduceAnimations = bindings.onToggleReduceAnimations,
        onAnimationScaleChange = bindings.onAnimationScaleChange,
        onToggleAnimationsEnabled = bindings.onToggleAnimationsEnabled,
        onAnimationTypeChange = bindings.onAnimationTypeChange,
        onDefaultSearchEngineChange = bindings.onDefaultSearchEngineChange,
        onToggleSearchSuggestions = bindings.onToggleSearchSuggestions,
        onToggleSpeedDialsOnHome = bindings.onToggleSpeedDialsOnHome,
        onToggleBookmarksOnHome = bindings.onToggleBookmarksOnHome,
        onToggleRecentOnHome = bindings.onToggleRecentOnHome,
        onToggleHideAddressBarOnScroll = bindings.onToggleHideAddressBarOnScroll,
        onToggleHideToolbarOnScroll = bindings.onToggleHideToolbarOnScroll,
        onRemoveTool = bindings.onRemoveTool,
        onAddTool = bindings.onAddTool,
        onMoveTool = bindings.onMoveTool,
        onResetTools = bindings.onResetTools,
        onRemoveBottomTool = bindings.onRemoveBottomTool,
        onAddBottomTool = bindings.onAddBottomTool,
        onMoveBottomTool = bindings.onMoveBottomTool,
        onResetBottomTools = bindings.onResetBottomTools,
        onRemoveToolbarTool = bindings.onRemoveToolbarTool,
        onAddToolbarTool = bindings.onAddToolbarTool,
        onMoveToolbarTool = bindings.onMoveToolbarTool,
        onResetToolbar = bindings.onResetToolbar,
        onOpenBookmarks = bindings.onOpenBookmarks,
        onOpenDownloads = bindings.onOpenDownloads,
        onClearCompletedDownloads = bindings.onClearCompletedDownloads,
        onClearAllDownloads = bindings.onClearAllDownloads,
        onToggleUiGradient = bindings.onToggleUiGradient,
        onSelectUiGradient = bindings.onSelectUiGradient,
        onSelectNormalColor = bindings.onSelectNormalColor,
        onResetColor = bindings.onResetColor,
        onToggleHomeWallpaperEnabled = bindings.onToggleHomeWallpaperEnabled,
        onSelectHomeWallpaper = bindings.onSelectHomeWallpaper,
        onImportHomeWallpaper = bindings.onImportHomeWallpaper,
        onTogglePinHomeWallpaper = bindings.onTogglePinHomeWallpaper,
        onDeleteHomeWallpaper = bindings.onDeleteHomeWallpaper,
        onToggleDesktopMode = bindings.onToggleDesktopMode,
        onViewModeChange = bindings.onViewModeChange,
        onToggleJavaScript = bindings.onToggleJavaScript,
        onToggleBlockThirdPartyCookies = bindings.onToggleBlockThirdPartyCookies,
        onToggleAdBlock = bindings.onToggleAdBlock,
        onDnsProviderChange = bindings.onDnsProviderChange,
        onToggleSafeBrowsing = bindings.onToggleSafeBrowsing,
        onToggleAntiTrackingStrict = bindings.onToggleAntiTrackingStrict,
        onToggleHttpsOnly = bindings.onToggleHttpsOnly,
        onToggleForceDarkWeb = bindings.onToggleForceDarkWeb,
        onToggleSiteThemeColorBar = bindings.onToggleSiteThemeColorBar,
        onToggleShowTabPreviews = bindings.onToggleShowTabPreviews,
        onTextZoomChange = bindings.onTextZoomChange,
        onWebZoomChange = bindings.onWebZoomChange,
        onTogglePinchToZoom = bindings.onTogglePinchToZoom,
        onToggleTextWrap = bindings.onToggleTextWrap,
        onToggleFullscreen = bindings.onToggleFullscreen,
        onClearBrowsingData = bindings.onClearBrowsingData,
        onClearSelectedBrowsingData = bindings.onClearSelectedBrowsingData,
        onUpdateClearDataOnExitSelection = bindings.onUpdateClearDataOnExitSelection,
        onResetAllSettings = bindings.onResetAllSettings,
        onToggleDnsEnabled = bindings.onToggleDnsEnabled,
        onAddCustomDns = bindings.onAddCustomDns,
        onUpdateCustomDns = bindings.onUpdateCustomDns,
        onSelectCustomDns = bindings.onSelectCustomDns,
        onRemoveCustomDns = bindings.onRemoveCustomDns,
        onToggleProxyEnabled = bindings.onToggleProxyEnabled,
        onSelectProxy = bindings.onSelectProxy,
        onAddProxy = bindings.onAddProxy,
        onUpdateProxy = bindings.onUpdateProxy,
        onRemoveProxy = bindings.onRemoveProxy,
        onProxyBypassRulesChange = bindings.onProxyBypassRulesChange,
        onToggleProxyRouteDownloads = bindings.onToggleProxyRouteDownloads,
        onToggleProxyRouteSuggestions = bindings.onToggleProxyRouteSuggestions,
        onToggleProxyDirectFallback = bindings.onToggleProxyDirectFallback,
        onToggleProxyIncognitoOnly = bindings.onToggleProxyIncognitoOnly,
        initialSubPage = uiState.initialSettingsSubPage,
        closeOnBackFromInitialSubPage = uiState.returnToMenuSheetOnSettingsClose,
        onOpenPrivacyDashboard = bindings.onOpenPrivacyDashboard,
        onResetPrivacyStats = bindings.onResetPrivacyStats,
        onToggleWifiOnlyDownloads = bindings.onToggleWifiOnlyDownloads,
        onToggleShowDownloadPreview = bindings.onToggleShowDownloadPreview,
        onTogglePopupDownloadMenu = bindings.onTogglePopupDownloadMenu,
        onToggleDownloadSwipeGestures = bindings.onToggleDownloadSwipeGestures,
        onMaxConcurrentDownloadsChange = bindings.onMaxConcurrentDownloadsChange,
        onToggleMultiThreadDownloads = bindings.onToggleMultiThreadDownloads,
        onMultiThreadCountChange = bindings.onMultiThreadCountChange,
        onDownloadSpeedLimitChange = bindings.onDownloadSpeedLimitChange,
        onToggleSaveLoginDetails = bindings.onToggleSaveLoginDetails,
        onToggleKeepWebsitesLoggedIn = bindings.onToggleKeepWebsitesLoggedIn,
        onDeleteSavedLogin = bindings.onDeleteSavedLogin,
        onClearAllSavedLogins = bindings.onClearAllSavedLogins,
        onClearNeverSaveDomains = bindings.onClearNeverSaveDomains,
        onToggleAppSecurity = bindings.onToggleAppSecurity,
        onAddCustomSearchEngine = bindings.onAddCustomSearchEngine,
        onRemoveCustomSearchEngine = bindings.onRemoveCustomSearchEngine,
        onSuggestionsPrivacyModeChange = bindings.onSuggestionsPrivacyModeChange,
        onSessionRestoreModeChange = bindings.onSessionRestoreModeChange,
        onToggleLockIncognito = bindings.onToggleLockIncognito,
        onToggleLockSavedLogins = bindings.onToggleLockSavedLogins,
        onRequireSavedLoginAuth = bindings.onRequireSavedLoginAuth,
        onExportMasterBackupWithOptions = onExportMasterBackupWithOptions,
        onImportMasterBackup = onImportMasterBackup,
        onExportHomeBackup = onExportHomeBackup,
        onImportHomeBackup = onImportHomeBackup,
        onExportBackup = onExportBackup,
        onImportBackup = onImportBackup,
        onExportEncryptedBackupWithPassphrase = onExportEncryptedBackup,
        onImportEncryptedBackupWithPassphrase = onImportEncryptedBackup,
        onClearSiteDataForDomain = bindings.onClearSiteDataForDomain,
        onClearCookiesForDomain = bindings.onClearCookiesForDomain,
        onClearStorageForDomain = bindings.onClearStorageForDomain,
        onResetSitePermissionsForDomain = bindings.onResetSitePermissionsForDomain,
        onUpdateSiteRule = bindings.onUpdateSiteRule,
        onResetSiteRule = bindings.onResetSiteRule,
        onClearAllSiteData = bindings.onClearAllSiteData,
        onToggleMediaGrabberEnabled = bindings.onToggleMediaGrabberEnabled,
        onTogglePageMediaSniffing = bindings.onTogglePageMediaSniffing,
        onToggleDetectHlsStreams = bindings.onToggleDetectHlsStreams,
        onToggleDetectAudioMedia = bindings.onToggleDetectAudioMedia,
        onToggleBackgroundMediaPlayback = bindings.onToggleBackgroundMediaPlayback,
        onToggleMediaFilter = bindings.onToggleMediaFilter,
        onMediaFilterMinDurationChange = bindings.onMediaFilterMinDurationChange,
        onMediaFilterMinSizeChange = bindings.onMediaFilterMinSizeChange,
        onMediaFilterMaxQualityChange = bindings.onMediaFilterMaxQualityChange,
        onAddMediaGrabberWishlistSite = bindings.onAddMediaGrabberWishlistSite,
        onRemoveMediaGrabberWishlistSite = bindings.onRemoveMediaGrabberWishlistSite,
        onClearMediaGrabberWishlist = bindings.onClearMediaGrabberWishlist,
        onAddMediaGrabberBlacklistSite = bindings.onAddMediaGrabberBlacklistSite,
        onRemoveMediaGrabberBlacklistSite = bindings.onRemoveMediaGrabberBlacklistSite,
        onClearMediaGrabberBlacklist = bindings.onClearMediaGrabberBlacklist,
        onExternalAppLinkModeChange = bindings.onExternalAppLinkModeChange,
        onTogglePullToRefresh = bindings.onTogglePullToRefresh,
        onToggleSwipeToolbarTabs = bindings.onToggleSwipeToolbarTabs,
        onToggleSmartTabControl = bindings.onToggleSmartTabControl,
        onToggleRunningTabLimit = bindings.onToggleRunningTabLimit,
        onRunningTabLimitCountChange = bindings.onRunningTabLimitCountChange,
        onToggleTabGrouping = bindings.onToggleTabGrouping,
        onToggleTabFreeze = bindings.onToggleTabFreeze,
        onTabFreezeTimeoutMinutesChange = bindings.onTabFreezeTimeoutMinutesChange,
        onToggleTabAnimation = bindings.onToggleTabAnimation,
        onTabAnimationScaleChange = bindings.onTabAnimationScaleChange,
        onExportEncryptedLoginsWithPassphrase = onExportEncryptedLogins,
        onImportEncryptedLoginsWithPassphrase = onImportEncryptedLogins,
        onSelectDownloadPresetLocation = bindings.onSelectDownloadPresetLocation,
        onChooseCustomDownloadFolder = onChooseCustomDownloadFolder,
        onResetDefaultDownloadFolder = bindings.onResetDefaultDownloadFolder,
        onToggleSmartCache = bindings.onToggleSmartCache,
        onToggleClearUnnecessaryCacheOnExit = bindings.onToggleClearUnnecessaryCacheOnExit,
        onToggleAutoClean24h = bindings.onToggleAutoClean24h,
        onToggleAutoClean7d = bindings.onToggleAutoClean7d,
        onToggleAutoClean14d = bindings.onToggleAutoClean14d,
        onCleanUnnecessaryCacheNow = bindings.onCleanUnnecessaryCacheNow,
        onDeepCleanCacheNow = bindings.onDeepCleanCacheNow,
        onRefreshSmartCacheStats = bindings.onRefreshSmartCacheStats,
        onToggleAutoBackupEnabled = bindings.onToggleAutoBackupEnabled,
        onSelectAutoBackupFrequency = bindings.onSelectAutoBackupFrequency,
        onToggleAutoBackupCategory = bindings.onToggleAutoBackupCategory,
        onToggleAutoBackupHomeBookmarks = bindings.onToggleAutoBackupHomeBookmarks,
        onToggleAutoBackupHistory = bindings.onToggleAutoBackupHistory,
        onChooseAutoBackupFolder = onChooseAutoBackupFolder,
        onResetAutoBackupFolder = bindings.onResetAutoBackupFolder,
        onSaveAutoBackupPassphrase = bindings.onSaveAutoBackupPassphrase,
        onClearAutoBackupPassphrase = bindings.onClearAutoBackupPassphrase,
        onRunAutoBackupNow = bindings.onRunAutoBackupNow,
        onRestoreLatestAutoBackup = onRestoreLatestAutoBackup,
        syncState = deviceSyncState,
        onToggleDeviceSyncEnabled = bindings.onToggleDeviceSyncEnabled,
        onStartDeviceSyncHost = bindings.onStartDeviceSyncHost,
        onStopDeviceSyncHost = bindings.onStopDeviceSyncHost,
        onGenerateOfflineSyncCode = bindings.onGenerateOfflineSyncCode,
        onSubmitDeviceSyncCode = bindings.onSubmitDeviceSyncCode,
        onSelectDeviceSyncDirection = bindings.onSelectDeviceSyncDirection,
        onUpdateDeviceSyncName = bindings.onUpdateDeviceSyncName,
        onUpdateDeviceSyncOptions = bindings.onUpdateDeviceSyncOptions,
        onSaveDeviceSyncPassphrase = bindings.onSaveDeviceSyncPassphrase,
        onClearDeviceSyncPassphrase = bindings.onClearDeviceSyncPassphrase
    )
}
