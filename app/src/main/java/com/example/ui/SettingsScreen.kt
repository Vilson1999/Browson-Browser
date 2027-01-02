package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.blocker.ContentBlockerEngine
import com.example.data.CustomSearchEngine
import com.example.data.SessionRestoreMode
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.data.SuggestionsPrivacyMode
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsValidator
import com.example.model.AnimationType
import com.example.model.DownloadFolderPreset
import com.example.model.ExternalAppLinkMode
import com.example.model.UiDesignTier
import com.example.network.DnsProvider
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.BrowserWindowWidthClass
import com.example.ui.components.LiteTopAppBar
import com.example.ui.components.MediaGrabberAddSiteDialog
import com.example.ui.components.PredictiveBackSurface
import com.example.ui.components.SettingsSearchEntry
import com.example.ui.components.SettingsSearchTargetType
import com.example.ui.components.SettingsSearchTopBar
import com.example.ui.components.adaptiveMaxContentWidth
import com.example.ui.components.computeWindowWidthClass
import com.example.ui.components.settingsAutoBackupSection
import com.example.ui.components.settingsRootItems
import com.example.ui.components.settingsSearchResultItems
import com.example.ui.theme.LocalAppTheme

enum class SettingsMenuPage(val titleResId: Int) {
    ACCOUNT_SYNC(R.string.settings_account_sync),
    HOME_SCREEN(R.string.settings_home_screen),
    UI_AND_DESIGN(R.string.settings_ui_and_design),
    APPEARANCE(R.string.settings_appearance),
    SEARCH(R.string.settings_search_engine),
    WALLPAPER(R.string.settings_wallpaper),
    TOOL_MENU(R.string.settings_tool_menu),
    TOOLBAR(R.string.settings_toolbar),
    TABS(R.string.settings_tabs),
    SMART_FEATURES(R.string.settings_smart_features),
    DOWNLOAD_MANAGER(R.string.settings_download_manager),
    ADS_BLOCKER(R.string.settings_ads_blocker),
    DNS(R.string.settings_dns),
    PROXY_SERVER(R.string.settings_proxy_server),
    SAVED_LOGINS(R.string.settings_saved_logins),
    PRIVACY_SECURITY(R.string.settings_security),
    CLEAR_DATA(R.string.settings_clear_data),
    BROWSER_CONTROLS(R.string.settings_accessibility),
    WEBPAGE_ZOOM(R.string.settings_webpage_zoom),
    PAGE_ELEMENTS(R.string.settings_page_elements),
    MEDIA_VIDEOS(R.string.settings_media_videos),
    MEDIA_GRABBER_WISHLIST(R.string.settings_media_wishlist),
    MEDIA_GRABBER_BLACKLIST(R.string.settings_media_blacklist),
    BACKUP_RESTORE(R.string.settings_backup_restore),
    SITE_SETTINGS_STORAGE(R.string.settings_site_storage),
    DEVELOPER_ABOUT(R.string.settings_about)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: BrowserUiState,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleMaterialDesignUi: (Boolean) -> Unit,
    onUiDesignTierChange: (UiDesignTier) -> Unit = {},
    onToggleBlurUi: (Boolean) -> Unit = {},
    onToggleFloatingToolbar: (Boolean) -> Unit = {},
    onTogglePillAddressBar: (Boolean) -> Unit = {},
    onToggleFloatingAddressBar: (Boolean) -> Unit = {},
    onAddressBarPositionChange: (com.example.model.AddressBarPosition) -> Unit = {},
    onToggleNarrowBars: (Boolean) -> Unit = {},
    onToggleReduceAnimations: (Boolean) -> Unit = {},
    onAnimationScaleChange: (Float) -> Unit,
    onToggleAnimationsEnabled: (Boolean) -> Unit = {},
    onAnimationTypeChange: (AnimationType) -> Unit = {},
    onDefaultSearchEngineChange: (String) -> Unit,
    onToggleSearchSuggestions: (Boolean) -> Unit = {},
    onToggleSpeedDialsOnHome: (Boolean) -> Unit,
    onToggleBookmarksOnHome: (Boolean) -> Unit,
    onToggleRecentOnHome: (Boolean) -> Unit,
    onToggleHideAddressBarOnScroll: (Boolean) -> Unit = {},
    onToggleHideToolbarOnScroll: (Boolean) -> Unit = {},
    onRemoveTool: (String) -> Unit,
    onAddTool: (String) -> Unit,
    onMoveTool: (Int, Int) -> Unit,
    onResetTools: () -> Unit,
    onRemoveBottomTool: (String) -> Boolean = { false },
    onAddBottomTool: (String) -> Boolean = { false },
    onMoveBottomTool: (Int, Int) -> Unit = { _, _ -> },
    onResetBottomTools: () -> Unit = {},
    onRemoveToolbarTool: (String) -> Boolean,
    onAddToolbarTool: (String) -> Boolean,
    onMoveToolbarTool: (Int, Int) -> Unit,
    onResetToolbar: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onClearCompletedDownloads: () -> Unit,
    onClearAllDownloads: () -> Unit,
    onToggleUiGradient: (Boolean) -> Unit = {},
    onSelectUiGradient: (String?) -> Unit = {},
    onToggleAmoledMode: (Boolean) -> Unit = {},
    onSelectNormalColor: (Long) -> Unit,
    onResetColor: () -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onViewModeChange: (com.example.model.BrowserViewMode) -> Unit = { mode ->
        onToggleDesktopMode(mode == com.example.model.BrowserViewMode.DESKTOP)
    },
    onToggleJavaScript: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onDnsProviderChange: (DnsProvider) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onToggleAntiTrackingStrict: (Boolean) -> Unit = {},
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onToggleSiteThemeColorBar: (Boolean) -> Unit = {},
    onToggleShowTabPreviews: (Boolean) -> Unit = {},
    onTextZoomChange: (Int) -> Unit,
    onWebZoomChange: (Int) -> Unit = {},
    onTogglePinchToZoom: (Boolean) -> Unit = {},
    onToggleTextWrap: (Boolean) -> Unit = {},
    onToggleFullscreen: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onResetAllSettings: () -> Unit,
    onToggleDnsEnabled: (Boolean) -> Unit = {},
    onAddCustomDns: (name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer> = { name, address, forceDoh ->
        CustomDnsValidator.parseAndValidate(name, address, forceDoh)
    },
    onUpdateCustomDns: (id: String, name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer> = { _, name, address, forceDoh ->
        CustomDnsValidator.parseAndValidate(name, address, forceDoh)
    },
    onSelectCustomDns: (String) -> Unit = {},
    onRemoveCustomDns: (String) -> Unit = {},
    onToggleProxyEnabled: (Boolean) -> Unit = {},
    onSelectProxy: (String) -> Unit = {},
    onAddProxy: (
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<com.example.proxy.ProxyServer> = { name, type, host, portText, username, password, bypassRules ->
        com.example.proxy.ProxyValidator.parseAndValidate(name, type, host, portText, username, password, bypassRules)
    },
    onUpdateProxy: (
        id: String,
        name: String,
        type: com.example.proxy.ProxyType,
        host: String,
        portText: String,
        username: String,
        password: String,
        bypassRules: String
    ) -> Result<com.example.proxy.ProxyServer> = { _, name, type, host, portText, username, password, bypassRules ->
        com.example.proxy.ProxyValidator.parseAndValidate(name, type, host, portText, username, password, bypassRules)
    },
    onRemoveProxy: (String) -> Unit = {},
    onProxyBypassRulesChange: (String) -> Unit = {},
    onToggleProxyRouteDownloads: (Boolean) -> Unit = {},
    onToggleProxyRouteSuggestions: (Boolean) -> Unit = {},
    onToggleProxyDirectFallback: (Boolean) -> Unit = {},
    onToggleProxyIncognitoOnly: (Boolean) -> Unit = {},
    initialSubPage: SettingsMenuPage? = null,
    closeOnBackFromInitialSubPage: Boolean = false,
    onOpenPrivacyDashboard: () -> Unit = {},
    onResetPrivacyStats: () -> Unit = { ContentBlockerEngine.resetBlockedCounters() },
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
    onToggleShowDownloadPreview: (Boolean) -> Unit = {},
    onTogglePopupDownloadMenu: (Boolean) -> Unit = {},
    onToggleDownloadSwipeGestures: (Boolean) -> Unit = {},
    onMaxConcurrentDownloadsChange: (Int) -> Unit = {},
    onToggleMultiThreadDownloads: (Boolean) -> Unit = {},
    onMultiThreadCountChange: (Int) -> Unit = {},
    onDownloadSpeedLimitChange: (Int) -> Unit = {},
    onToggleSaveLoginDetails: (Boolean) -> Unit = {},
    onToggleKeepWebsitesLoggedIn: (Boolean) -> Unit = {},
    onDeleteSavedLogin: (String) -> Unit = {},
    onClearAllSavedLogins: () -> Unit = {},
    onClearNeverSaveDomains: () -> Unit = {},
    onToggleAppSecurity: (Boolean) -> Unit = {},
    onAddCustomSearchEngine: (String, String) -> Result<CustomSearchEngine> = { name, tpl ->
        com.example.data.SiteSettingsStore.addCustomSearchEngine(name, tpl)
    },
    onRemoveCustomSearchEngine: (String) -> Unit = {
        com.example.data.SiteSettingsStore.removeCustomSearchEngine(it)
    },
    onSuggestionsPrivacyModeChange: (SuggestionsPrivacyMode) -> Unit = {},
    onSessionRestoreModeChange: (SessionRestoreMode) -> Unit = {},
    onToggleLockIncognito: (Boolean) -> Unit = {},
    onToggleLockSavedLogins: (Boolean) -> Unit = {},
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)? = null,
    onExportMasterBackupWithOptions: ((Set<com.example.data.MasterBackupSection>, String?) -> Unit)? = null,
    onImportMasterBackup: (() -> Unit)? = null,
    onExportHomeBackup: () -> Unit = {},
    onImportHomeBackup: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onExportEncryptedBackupWithPassphrase: ((String) -> Unit)? = null,
    onImportEncryptedBackupWithPassphrase: ((String) -> Unit)? = null,
    onClearSiteDataForDomain: (String) -> Unit = {},
    onClearCookiesForDomain: (String) -> Unit = {},
    onClearStorageForDomain: (String) -> Unit = {},
    onResetSitePermissionsForDomain: (String) -> Unit = {},
    onExternalAppLinkModeChange: (ExternalAppLinkMode) -> Unit = {},
    onTogglePullToRefresh: (Boolean) -> Unit = {},
    onToggleSwipeToolbarTabs: (Boolean) -> Unit = {},
    onExportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
    onImportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
    onSelectDownloadPresetLocation: (DownloadFolderPreset) -> Unit = {},
    onChooseCustomDownloadFolder: () -> Unit = {},
    onResetDefaultDownloadFolder: () -> Unit = {},
    onToggleSmartCache: (Boolean) -> Unit = {},
    onToggleClearUnnecessaryCacheOnExit: (Boolean) -> Unit = {},
    onToggleAutoClean24h: (Boolean) -> Unit = {},
    onToggleAutoClean7d: (Boolean) -> Unit = {},
    onToggleAutoClean14d: (Boolean) -> Unit = {},
    onCleanUnnecessaryCacheNow: () -> Unit = {},
    onDeepCleanCacheNow: () -> Unit = {},
    onRefreshSmartCacheStats: () -> Unit = {},
    onToggleSmartTabControl: (Boolean) -> Unit = {},
    onToggleRunningTabLimit: (Boolean) -> Unit = {},
    onRunningTabLimitCountChange: (Int) -> Unit = {},
    onToggleTabGrouping: (Boolean) -> Unit = {},
    onToggleTabFreeze: (Boolean) -> Unit = {},
    onTabFreezeTimeoutMinutesChange: (Int) -> Unit = {},
    onToggleTabAnimation: (Boolean) -> Unit = {},
    onTabAnimationScaleChange: (Float) -> Unit = {},
    onUpdateSiteRule: (String, (SiteRule) -> SiteRule) -> Unit = { domain, transform ->
        SiteSettingsStore.updateRule(domain, transform)
    },
    onResetSiteRule: (String) -> Unit = { domain ->
        SiteSettingsStore.clearRule(domain)
    },
    onClearAllSiteData: () -> Unit = {
        uiState.visitedDomains.forEach { onClearSiteDataForDomain(it) }
        SiteSettingsStore.clearVisitedDomains()
    },
    onToggleMediaGrabberEnabled: (Boolean) -> Unit = {},
    onTogglePageMediaSniffing: (Boolean) -> Unit = {},
    onToggleDetectHlsStreams: (Boolean) -> Unit = {},
    onToggleDetectAudioMedia: (Boolean) -> Unit = {},
    onToggleBackgroundMediaPlayback: (Boolean) -> Unit = {},
    onToggleMediaFilter: (Boolean) -> Unit = {},
    onMediaFilterMinDurationChange: (Int) -> Unit = {},
    onMediaFilterMinSizeChange: (Long) -> Unit = {},
    onMediaFilterMaxQualityChange: (Int) -> Unit = {},
    onAddMediaGrabberWishlistSite: (String) -> Result<String> = { Result.failure(IllegalStateException()) },
    onRemoveMediaGrabberWishlistSite: (String) -> Unit = {},
    onClearMediaGrabberWishlist: () -> Unit = {},
    onAddMediaGrabberBlacklistSite: (String) -> Result<String> = { Result.failure(IllegalStateException()) },
    onRemoveMediaGrabberBlacklistSite: (String) -> Unit = {},
    onClearMediaGrabberBlacklist: () -> Unit = {},
    onToggleAutoBackupEnabled: (Boolean) -> Unit = {},
    onSelectAutoBackupFrequency: (com.example.data.AutoBackupFrequency) -> Unit = {},
    onToggleAutoBackupCategory: (settings: Boolean?, speedDials: Boolean?, bookmarks: Boolean?, passwords: Boolean?) -> Unit = { _, _, _, _ -> },
    onToggleAutoBackupHomeBookmarks: (Boolean) -> Unit = {},
    onToggleAutoBackupHistory: (Boolean) -> Unit = {},
    onChooseAutoBackupFolder: () -> Unit = {},
    onResetAutoBackupFolder: () -> Unit = {},
    onSaveAutoBackupPassphrase: (String) -> Result<Unit> = { Result.success(Unit) },
    onClearAutoBackupPassphrase: () -> Unit = {},
    onRunAutoBackupNow: () -> Unit = {},
    onRestoreLatestAutoBackup: () -> Unit = {},
    syncState: com.example.sync.DeviceSyncState = com.example.sync.DeviceSyncState(),
    onToggleDeviceSyncEnabled: (Boolean) -> Unit = {},
    onStartDeviceSyncHost: (com.example.sync.DeviceSyncDirection) -> Unit = {},
    onStopDeviceSyncHost: () -> Unit = {},
    onGenerateOfflineSyncCode: () -> Unit = {},
    onSubmitDeviceSyncCode: (String) -> Unit = {},
    onSelectDeviceSyncDirection: (com.example.sync.DeviceSyncDirection) -> Unit = {},
    onUpdateDeviceSyncName: (String) -> Result<String> = { Result.success(it) },
    onUpdateDeviceSyncOptions: ((com.example.sync.DeviceSyncOptions) -> com.example.sync.DeviceSyncOptions) -> Unit = {},
    onSaveDeviceSyncPassphrase: (String) -> Result<Unit> = { Result.success(Unit) },
    onClearDeviceSyncPassphrase: () -> Unit = {},
    onClearSelectedBrowsingData: (ClearDataSelection) -> Unit = {},
    onUpdateClearDataOnExitSelection: (ClearDataSelection) -> Unit = {},
    onToggleHomeWallpaperEnabled: (Boolean) -> Unit = {},
    onSelectHomeWallpaper: (String?) -> Unit = {},
    onImportHomeWallpaper: (android.net.Uri, (Result<com.example.data.HomeWallpaperItem>) -> Unit) -> Unit = { _, _ -> },
    onTogglePinHomeWallpaper: (String) -> Unit = {},
    onDeleteHomeWallpaper: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
    val appTheme = LocalAppTheme.current
    val isDark = appTheme.isDark || (uiState.themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
    var currentSubPage by rememberSaveable(initialSubPage) { mutableStateOf<SettingsMenuPage?>(initialSubPage) }
    val rootListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val subPageListStates = remember { mutableMapOf<SettingsMenuPage, LazyListState>() }
    fun listStateFor(page: SettingsMenuPage): LazyListState =
        subPageListStates.getOrPut(page) { LazyListState() }
    var showEncryptedLoginDialogMode by remember { mutableStateOf<String?>(null) }
    var encryptedLoginPassphrase by remember { mutableStateOf("") }
    var showEncryptedBackupDialogMode by remember { mutableStateOf<String?>(null) }
    var encryptedBackupPassphrase by remember { mutableStateOf("") }
    var showMasterBackupExportDialog by remember { mutableStateOf(false) }
    var showAutoBackupPassphraseDialog by remember { mutableStateOf(false) }
    var autoBackupPassphraseInput by remember { mutableStateOf("") }
    var autoBackupEnableAfterPassphrase by remember { mutableStateOf(false) }
    var showDeviceSyncPassphraseDialog by remember { mutableStateOf(false) }
    var deviceSyncPassphraseInput by remember { mutableStateOf("") }
    var showDeviceSyncNameDialog by remember { mutableStateOf(false) }
    var deviceSyncNameInput by remember { mutableStateOf("") }
    var showDeviceSyncQrScanner by remember { mutableStateOf(false) }
    var showMediaFolderAddDialogFor by remember { mutableStateOf<SettingsMenuPage?>(null) }
    var isSearchingSettings by rememberSaveable { mutableStateOf(false) }
    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }

    fun handleSearchResultSelected(entry: SettingsSearchEntry) {
        isSearchingSettings = false
        settingsSearchQuery = ""
        when (entry.targetType) {
            SettingsSearchTargetType.BOOKMARKS -> onOpenBookmarks()
            SettingsSearchTargetType.PRIVACY_DASHBOARD -> onOpenPrivacyDashboard()
            SettingsSearchTargetType.SAVED_LOGINS -> {
                onRequireSavedLoginAuth?.invoke { currentSubPage = SettingsMenuPage.SAVED_LOGINS }
                    ?: run { currentSubPage = SettingsMenuPage.SAVED_LOGINS }
            }
            SettingsSearchTargetType.SUB_PAGE -> entry.targetPage?.let { currentSubPage = it }
        }
    }

    fun parentSubPageFor(page: SettingsMenuPage?): SettingsMenuPage? = when (page) {
        SettingsMenuPage.WALLPAPER -> SettingsMenuPage.HOME_SCREEN
        SettingsMenuPage.MEDIA_GRABBER_WISHLIST,
        SettingsMenuPage.MEDIA_GRABBER_BLACKLIST -> SettingsMenuPage.MEDIA_VIDEOS
        else -> null
    }

    fun handleSubPageBack(page: SettingsMenuPage?) {
        if (page == null) {
            onBack()
            return
        }
        if (closeOnBackFromInitialSubPage && initialSubPage != null && page == initialSubPage) {
            onBack()
        } else {
            currentSubPage = parentSubPageFor(page)
        }
    }

    fun navigateBack() {
        when {
            showMediaFolderAddDialogFor != null -> showMediaFolderAddDialogFor = null
            showDeviceSyncQrScanner -> showDeviceSyncQrScanner = false
            showDeviceSyncNameDialog -> {
                showDeviceSyncNameDialog = false
                deviceSyncNameInput = ""
            }
            showDeviceSyncPassphraseDialog -> {
                showDeviceSyncPassphraseDialog = false
                deviceSyncPassphraseInput = ""
            }
            showMasterBackupExportDialog -> showMasterBackupExportDialog = false
            showAutoBackupPassphraseDialog -> {
                showAutoBackupPassphraseDialog = false
                autoBackupPassphraseInput = ""
            }
            showEncryptedBackupDialogMode != null -> {
                showEncryptedBackupDialogMode = null
                encryptedBackupPassphrase = ""
            }
            showEncryptedLoginDialogMode != null -> {
                showEncryptedLoginDialogMode = null
                encryptedLoginPassphrase = ""
            }
            currentSubPage != null -> handleSubPageBack(currentSubPage)
            isSearchingSettings -> {
                isSearchingSettings = false
                settingsSearchQuery = ""
            }
            else -> onBack()
        }
    }

    @Composable
    fun MediaFolderFloatingAddButton(
        page: SettingsMenuPage?,
        modifier: Modifier = Modifier
    ) {
        if (page != SettingsMenuPage.MEDIA_GRABBER_WISHLIST && page != SettingsMenuPage.MEDIA_GRABBER_BLACKLIST) {
            return
        }
        val isWishlist = page == SettingsMenuPage.MEDIA_GRABBER_WISHLIST
        val accent = if (isWishlist) Color(0xFF10B981) else Color(0xFFEF4444)
        val fabTag = if (isWishlist) "media_grabber_wishlist_fab_add" else "media_grabber_blacklist_fab_add"
        val fabDesc = if (isWishlist) "Add website to Wish list" else "Add website to Blocklist"
        FloatingActionButton(
            onClick = { showMediaFolderAddDialogFor = page },
            containerColor = accent,
            contentColor = Color.White,
            modifier = modifier.testTag(fabTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = fabDesc
            )
        }
    }

    val badgeBgColor = when {
        appTheme.isAmoled -> Color(0xFF141416)
        isDark -> Color(0xFF1E293B)
        else -> Color(0xFFEAF5EE)
    }

    val coroutineScope = rememberCoroutineScope()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun LazyListScope.renderSubPageContent(page: SettingsMenuPage) {
        when (page) {
            SettingsMenuPage.ACCOUNT_SYNC -> {
                settingsDeviceSyncSubPage(
                    syncState = syncState,
                    onToggleEnabled = onToggleDeviceSyncEnabled,
                    onStartHostSession = onStartDeviceSyncHost,
                    onStopHostSession = onStopDeviceSyncHost,
                    onGenerateOfflineCode = onGenerateOfflineSyncCode,
                    onOpenQrScanner = { showDeviceSyncQrScanner = true },
                    onSubmitSyncCode = onSubmitDeviceSyncCode,
                    onSelectDirection = onSelectDeviceSyncDirection,
                    onOpenEditDeviceName = {
                        deviceSyncNameInput = syncState.deviceName
                        showDeviceSyncNameDialog = true
                    },
                    onUpdateOptions = onUpdateDeviceSyncOptions,
                    onOpenPassphraseDialog = {
                        deviceSyncPassphraseInput = ""
                        showDeviceSyncPassphraseDialog = true
                    },
                    onClearPassphrase = {
                        onClearDeviceSyncPassphrase()
                        AppNotificationBus.show("Sync password removed")
                    }
                )
                settingsAutoBackupSection(
                    config = uiState.autoBackupConfig,
                    isRunningBackup = uiState.isRunningAutoBackup,
                    onToggleEnabled = onToggleAutoBackupEnabled,
                    onSelectFrequency = onSelectAutoBackupFrequency,
                    onToggleSettings = { onToggleAutoBackupCategory(it, null, null, null) },
                    onToggleSpeedDials = { onToggleAutoBackupCategory(null, it, null, null) },
                    onToggleBookmarks = { onToggleAutoBackupCategory(null, null, it, null) },
                    onToggleHomeBookmarks = onToggleAutoBackupHomeBookmarks,
                    onToggleHistory = onToggleAutoBackupHistory,
                    onTogglePasswords = { onToggleAutoBackupCategory(null, null, null, it) },
                    onChooseFolder = onChooseAutoBackupFolder,
                    onResetDefaultFolder = onResetAutoBackupFolder,
                    onSetPassphrase = {
                        autoBackupEnableAfterPassphrase = false
                        autoBackupPassphraseInput = ""
                        showAutoBackupPassphraseDialog = true
                    },
                    onClearPassphrase = {
                        onClearAutoBackupPassphrase()
                        AppNotificationBus.show("Auto backup password removed")
                    },
                    onBackupNow = onRunAutoBackupNow,
                    onRestoreLatest = onRestoreLatestAutoBackup,
                    downloadDirectoryType = uiState.downloadDirectoryType,
                    downloadTreeUri = uiState.downloadTreeUri,
                    downloadLocationLabel = uiState.downloadLocationLabel
                )
            }
            SettingsMenuPage.SEARCH -> settingsSearchSubPage(
                uiState = uiState,
                onToggleSearchSuggestions = onToggleSearchSuggestions,
                onSuggestionsPrivacyModeChange = onSuggestionsPrivacyModeChange,
                onDefaultSearchEngineChange = onDefaultSearchEngineChange,
                onAddCustomSearchEngine = onAddCustomSearchEngine,
                onRemoveCustomSearchEngine = onRemoveCustomSearchEngine
            )
            SettingsMenuPage.HOME_SCREEN -> settingsHomeScreenSubPage(
                uiState = uiState,
                onSessionRestoreModeChange = onSessionRestoreModeChange,
                onToggleSpeedDialsOnHome = onToggleSpeedDialsOnHome,
                onToggleBookmarksOnHome = onToggleBookmarksOnHome,
                onToggleRecentOnHome = onToggleRecentOnHome,
                onToggleHideAddressBarOnScroll = onToggleHideAddressBarOnScroll,
                onToggleHideToolbarOnScroll = onToggleHideToolbarOnScroll,
                onToggleSiteThemeColorBar = onToggleSiteThemeColorBar,
                onToggleForceDarkWeb = onToggleForceDarkWeb,
                onToggleShowTabPreviews = onToggleShowTabPreviews,
                onOpenWallpaperFolder = { currentSubPage = SettingsMenuPage.WALLPAPER }
            )
            SettingsMenuPage.UI_AND_DESIGN -> settingsUiAndDesignSubPage(
                uiState = uiState,
                badgeBgColor = badgeBgColor,
                onToggleMaterialDesignUi = onToggleMaterialDesignUi,
                onUiDesignTierChange = onUiDesignTierChange,
                onToggleBlurUi = onToggleBlurUi,
                onToggleUiGradient = onToggleUiGradient,
                onSelectUiGradient = onSelectUiGradient,
                onToggleAnimationsEnabled = onToggleAnimationsEnabled,
                onToggleReduceAnimations = onToggleReduceAnimations,
                onAnimationScaleChange = onAnimationScaleChange,
                onToggleTabAnimation = onToggleTabAnimation,
                onTabAnimationScaleChange = onTabAnimationScaleChange,
                onAnimationTypeChange = onAnimationTypeChange
            )
            SettingsMenuPage.APPEARANCE -> settingsAppearanceSubPage(
                uiState = uiState,
                badgeBgColor = badgeBgColor,
                onToggleFloatingToolbar = onToggleFloatingToolbar,
                onTogglePillAddressBar = onTogglePillAddressBar,
                onToggleFloatingAddressBar = onToggleFloatingAddressBar,
                onAddressBarPositionChange = onAddressBarPositionChange,
                onToggleNarrowBars = onToggleNarrowBars,
                onThemeModeChange = onThemeModeChange,
                onToggleAmoledMode = onToggleAmoledMode,
                onSelectNormalColor = onSelectNormalColor,
                onResetColor = onResetColor
            )
            SettingsMenuPage.WALLPAPER -> settingsWallpaperSubPage(
                uiState = uiState,
                onToggleWallpaperEnabled = onToggleHomeWallpaperEnabled,
                onSelectWallpaper = onSelectHomeWallpaper,
                onImportWallpaper = onImportHomeWallpaper,
                onTogglePinWallpaper = onTogglePinHomeWallpaper,
                onDeleteWallpaper = onDeleteHomeWallpaper
            )
            SettingsMenuPage.TOOL_MENU -> settingsToolMenuSubPage(
                uiState = uiState,
                onResetTools = onResetTools,
                onRemoveTool = onRemoveTool,
                onAddTool = onAddTool,
                onMoveTool = onMoveTool,
                onResetBottomTools = onResetBottomTools,
                onRemoveBottomTool = onRemoveBottomTool,
                onAddBottomTool = onAddBottomTool,
                onMoveBottomTool = onMoveBottomTool
            )
            SettingsMenuPage.TOOLBAR -> settingsToolbarSubPage(
                uiState = uiState,
                onResetToolbar = onResetToolbar,
                onRemoveToolbarTool = onRemoveToolbarTool,
                onAddToolbarTool = onAddToolbarTool,
                onMoveToolbarTool = onMoveToolbarTool
            )
            SettingsMenuPage.TABS -> settingsTabsSubPage(
                uiState = uiState,
                onToggleSmartTabControl = onToggleSmartTabControl,
                onToggleRunningTabLimit = onToggleRunningTabLimit,
                onRunningTabLimitCountChange = onRunningTabLimitCountChange,
                onToggleTabGrouping = onToggleTabGrouping,
                onToggleTabFreeze = onToggleTabFreeze,
                onTabFreezeTimeoutMinutesChange = onTabFreezeTimeoutMinutesChange
            )
            SettingsMenuPage.DOWNLOAD_MANAGER -> settingsDownloadManagerSubPage(
                context = context,
                uiState = uiState,
                onToggleWifiOnlyDownloads = onToggleWifiOnlyDownloads,
                onToggleShowDownloadPreview = onToggleShowDownloadPreview,
                onMaxConcurrentDownloadsChange = onMaxConcurrentDownloadsChange,
                onChooseCustomDownloadFolder = onChooseCustomDownloadFolder,
                onResetDefaultDownloadFolder = onResetDefaultDownloadFolder,
                onToggleMultiThreadDownloads = onToggleMultiThreadDownloads,
                onMultiThreadCountChange = onMultiThreadCountChange,
                onDownloadSpeedLimitChange = onDownloadSpeedLimitChange,
                onTogglePopupDownloadMenu = onTogglePopupDownloadMenu,
                onToggleDownloadSwipeGestures = onToggleDownloadSwipeGestures
            )
            SettingsMenuPage.ADS_BLOCKER -> settingsAdsBlockerSubPage(
                blockerState = blockerState,
                badgeBgColor = badgeBgColor,
                accentTint = appTheme.primary,
                cardBgColor = appTheme.cardBg,
                cardBorderColor = appTheme.cardBorder,
                primaryTextColor = appTheme.onSurface,
                secondaryTextColor = appTheme.onSurfaceVariant,
                onToggleAdBlock = onToggleAdBlock,
                onResetPrivacyStats = onResetPrivacyStats,
                antiTrackingStrictEnabled = uiState.antiTrackingStrictEnabled,
                onToggleAntiTrackingStrict = onToggleAntiTrackingStrict
            )
            SettingsMenuPage.DNS -> settingsDnsSubPage(
                uiState = uiState,
                badgeBgColor = badgeBgColor,
                cardBgColor = appTheme.cardBg,
                cardBorderColor = appTheme.cardBorder,
                accentTint = appTheme.primary,
                primaryTextColor = appTheme.onSurface,
                secondaryTextColor = appTheme.onSurfaceVariant,
                onToggleDnsEnabled = onToggleDnsEnabled,
                onDnsProviderChange = onDnsProviderChange,
                onSelectCustomDns = onSelectCustomDns,
                onAddCustomDns = onAddCustomDns,
                onUpdateCustomDns = onUpdateCustomDns,
                onRemoveCustomDns = onRemoveCustomDns
            )
            SettingsMenuPage.PROXY_SERVER -> settingsProxySubPage(
                uiState = uiState,
                badgeBgColor = badgeBgColor,
                cardBgColor = appTheme.cardBg,
                cardBorderColor = appTheme.cardBorder,
                accentTint = appTheme.primary,
                primaryTextColor = appTheme.onSurface,
                secondaryTextColor = appTheme.onSurfaceVariant,
                onToggleProxyEnabled = onToggleProxyEnabled,
                onSelectProxy = onSelectProxy,
                onAddProxy = onAddProxy,
                onUpdateProxy = onUpdateProxy,
                onRemoveProxy = onRemoveProxy,
                onGlobalBypassRulesChange = onProxyBypassRulesChange,
                onToggleRouteDownloads = onToggleProxyRouteDownloads,
                onToggleRouteSuggestions = onToggleProxyRouteSuggestions,
                onToggleDirectFallback = onToggleProxyDirectFallback,
                onToggleIncognitoOnly = onToggleProxyIncognitoOnly
            )
            SettingsMenuPage.SMART_FEATURES -> settingsSmartFeaturesSubPage(
                uiState = uiState,
                onRefreshSmartCacheStats = onRefreshSmartCacheStats,
                onToggleSmartCache = onToggleSmartCache,
                onToggleClearUnnecessaryCacheOnExit = onToggleClearUnnecessaryCacheOnExit,
                onCleanUnnecessaryCacheNow = onCleanUnnecessaryCacheNow,
                onDeepCleanCacheNow = onDeepCleanCacheNow,
                onToggleAutoClean24h = onToggleAutoClean24h,
                onToggleAutoClean7d = onToggleAutoClean7d,
                onToggleAutoClean14d = onToggleAutoClean14d
            )
            SettingsMenuPage.SAVED_LOGINS -> settingsSavedLoginsSubPage(
                uiState = uiState,
                badgeBgColor = badgeBgColor,
                cardBgColor = appTheme.cardBg,
                cardBorderColor = appTheme.cardBorder,
                accentTint = appTheme.primary,
                primaryTextColor = appTheme.onSurface,
                secondaryTextColor = appTheme.onSurfaceVariant,
                onToggleSaveLoginDetails = onToggleSaveLoginDetails,
                onDeleteSavedLogin = onDeleteSavedLogin,
                onClearAllSavedLogins = onClearAllSavedLogins,
                onClearNeverSaveDomains = onClearNeverSaveDomains,
                onRequireSavedLoginAuth = onRequireSavedLoginAuth
            )
            SettingsMenuPage.PRIVACY_SECURITY -> settingsPrivacySecuritySubPage(
                uiState = uiState,
                onToggleAppSecurity = onToggleAppSecurity,
                onToggleLockIncognito = onToggleLockIncognito,
                onToggleLockSavedLogins = onToggleLockSavedLogins,
                onToggleSafeBrowsing = onToggleSafeBrowsing,
                onToggleAntiTrackingStrict = onToggleAntiTrackingStrict,
                onToggleHttpsOnly = onToggleHttpsOnly,
                onToggleBlockThirdPartyCookies = onToggleBlockThirdPartyCookies,
                onToggleJavaScript = onToggleJavaScript,
                onClearBrowsingData = onClearBrowsingData
            )
            SettingsMenuPage.CLEAR_DATA -> settingsClearDataSubPage(
                uiState = uiState,
                onClearSelectedBrowsingData = onClearSelectedBrowsingData,
                onUpdateClearDataOnExitSelection = onUpdateClearDataOnExitSelection
            )
            SettingsMenuPage.BROWSER_CONTROLS -> settingsBrowserControlsSubPage(
                uiState = uiState,
                onToggleDesktopMode = onToggleDesktopMode,
                onViewModeChange = onViewModeChange,
                onToggleFullscreen = onToggleFullscreen,
                onTogglePullToRefresh = onTogglePullToRefresh,
                onToggleSwipeToolbarTabs = onToggleSwipeToolbarTabs,
                onExternalAppLinkModeChange = onExternalAppLinkModeChange
            )
            SettingsMenuPage.WEBPAGE_ZOOM -> settingsWebpageZoomSubPage(
                uiState = uiState,
                onWebZoomChange = onWebZoomChange,
                onTogglePinchToZoom = onTogglePinchToZoom,
                onTextZoomChange = onTextZoomChange,
                onToggleTextWrap = onToggleTextWrap
            )
            SettingsMenuPage.PAGE_ELEMENTS -> settingsPageElementsSubPage(
                uiState = uiState,
                onUpdateSiteRule = onUpdateSiteRule
            )
            SettingsMenuPage.MEDIA_VIDEOS -> settingsMediaVideosSubPage(
                uiState = uiState,
                onToggleMediaGrabberEnabled = onToggleMediaGrabberEnabled,
                onTogglePageMediaSniffing = onTogglePageMediaSniffing,
                onToggleDetectHlsStreams = onToggleDetectHlsStreams,
                onToggleDetectAudioMedia = onToggleDetectAudioMedia,
                onToggleBackgroundMediaPlayback = onToggleBackgroundMediaPlayback,
                onToggleMediaFilter = onToggleMediaFilter,
                onMediaFilterMinDurationChange = onMediaFilterMinDurationChange,
                onMediaFilterMinSizeChange = onMediaFilterMinSizeChange,
                onMediaFilterMaxQualityChange = onMediaFilterMaxQualityChange,
                onOpenFolderPage = { folderPage -> currentSubPage = folderPage }
            )
            SettingsMenuPage.MEDIA_GRABBER_WISHLIST -> settingsMediaGrabberSiteListSubPage(
                uiState = uiState,
                folderTitle = "Wish list",
                folderSubtitle = "Auto-scan website media when opening Wish-list sites",
                emptyTitle = "No Wish-list websites added yet",
                emptyHint = "Tap the + button below to add a website manually.",
                clearButtonLabel = "Clear Wish list",
                sites = uiState.mediaGrabberWishlist,
                accentColor = Color(0xFF10B981),
                badgeIcon = Icons.Filled.Star,
                testTagPrefix = "media_grabber_wishlist",
                onAddSite = { site ->
                    onAddMediaGrabberWishlistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Wish list")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Enter a valid website", isError = true)
                    }
                },
                onRemoveSite = { domain ->
                    onRemoveMediaGrabberWishlistSite(domain)
                    AppNotificationBus.show("Removed $domain from Wish list")
                },
                onClearAll = {
                    onClearMediaGrabberWishlist()
                    AppNotificationBus.show("Cleared Wish list folder")
                }
            )
            SettingsMenuPage.MEDIA_GRABBER_BLACKLIST -> settingsMediaGrabberSiteListSubPage(
                uiState = uiState,
                folderTitle = "Blocklist",
                folderSubtitle = "Media Grabber stays disabled on Blocklist sites",
                emptyTitle = "No Blocklist websites added yet",
                emptyHint = "Tap the + button below to add a website manually.",
                clearButtonLabel = "Clear Blocklist",
                sites = uiState.mediaGrabberBlacklist,
                accentColor = Color(0xFFEF4444),
                badgeIcon = Icons.Filled.Block,
                testTagPrefix = "media_grabber_blacklist",
                onAddSite = { site ->
                    onAddMediaGrabberBlacklistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Blocklist")
                    }.onFailure { err ->
                        AppNotificationBus.show(err.message ?: "Enter a valid website", isError = true)
                    }
                },
                onRemoveSite = { domain ->
                    onRemoveMediaGrabberBlacklistSite(domain)
                    AppNotificationBus.show("Removed $domain from Blocklist")
                },
                onClearAll = {
                    onClearMediaGrabberBlacklist()
                    AppNotificationBus.show("Cleared Blocklist folder")
                }
            )
            SettingsMenuPage.BACKUP_RESTORE -> settingsBackupRestoreSubPage(
                speedDialsCount = uiState.speedDials.size,
                bookmarksCount = uiState.bookmarks.size,
                savedLoginsCount = uiState.savedLogins.size,
                historyCount = uiState.historyItems.size,
                accentTint = appTheme.primary,
                cardBgColor = appTheme.cardBg,
                cardBorderColor = appTheme.cardBorder,
                primaryTextColor = appTheme.onSurface,
                secondaryTextColor = appTheme.onSurfaceVariant,
                onOpenMasterBackupExport = { showMasterBackupExportDialog = true },
                onImportMasterBackup = { onImportMasterBackup?.invoke() },
                onExportHomeBackup = onExportHomeBackup,
                onImportHomeBackup = onImportHomeBackup,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup,
                onExportEncryptedBackup = onExportEncryptedBackupWithPassphrase?.let {
                    {
                        encryptedBackupPassphrase = ""
                        showEncryptedBackupDialogMode = "export"
                    }
                },
                onImportEncryptedBackup = onImportEncryptedBackupWithPassphrase?.let {
                    {
                        encryptedBackupPassphrase = ""
                        showEncryptedBackupDialogMode = "import"
                    }
                },
                onRequireSavedLoginAuth = onRequireSavedLoginAuth,
                onExportEncryptedLogins = onExportEncryptedLoginsWithPassphrase?.let {
                    {
                        encryptedLoginPassphrase = ""
                        showEncryptedLoginDialogMode = "export"
                    }
                },
                onImportEncryptedLogins = onImportEncryptedLoginsWithPassphrase?.let {
                    {
                        encryptedLoginPassphrase = ""
                        showEncryptedLoginDialogMode = "import"
                    }
                }
            )
            SettingsMenuPage.SITE_SETTINGS_STORAGE -> settingsSiteSettingsStorageSubPage(
                uiState = uiState,
                onClearSiteDataForDomain = onClearSiteDataForDomain,
                onClearCookiesForDomain = onClearCookiesForDomain,
                onClearStorageForDomain = onClearStorageForDomain,
                onResetSitePermissionsForDomain = onResetSitePermissionsForDomain,
                onUpdateSiteRule = onUpdateSiteRule,
                onResetSiteRule = onResetSiteRule,
                onClearAllSiteData = onClearAllSiteData
            )
            SettingsMenuPage.DEVELOPER_ABOUT -> settingsDeveloperAboutSubPage(
                onResetAllSettings = onResetAllSettings
            )
        }
    }

    PredictiveBackSurface(
        enabled = true,
        onBack = ::navigateBack,
        modifier = Modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthClass = computeWindowWidthClass(maxWidth)
            if (widthClass == BrowserWindowWidthClass.EXPANDED) {
                val detailPage = currentSubPage ?: SettingsMenuPage.HOME_SCREEN
                val detailParent = parentSubPageFor(detailPage)
                val detailContentMaxWidth = adaptiveMaxContentWidth(widthClass, compactFallback = 860.dp)
                val settingsBgBrush = appTheme.uiGradientBrush
                val settingsFrostedBgBrush = appTheme.uiGradientFrostedVerticalBrush(enabled = true, alphaFactor = 0.90f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds()
                        .then(
                            if (settingsBgBrush != null) Modifier.background(settingsBgBrush) else Modifier.background(appTheme.background)
                        )
                ) {
                if (appTheme.allowBlur) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .browsonBackdropBlur(enabled = true, radius = 24.dp)
                            .background(
                                settingsFrostedBgBrush ?: Brush.verticalGradient(
                                    colors = listOf(
                                        appTheme.primary.copy(alpha = if (appTheme.isDark) 0.14f else 0.10f),
                                        appTheme.surfaceVariant.copy(alpha = if (appTheme.isDark) 0.18f else 0.22f),
                                        appTheme.background.frostedSurface(enabled = true, alphaFactor = 0.90f)
                                    )
                                )
                            )
                    )
                }
                val useTransparentSettingsPane = appTheme.allowBlur || settingsBgBrush != null
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (useTransparentSettingsPane) Color.Transparent else appTheme.background)
                        .testTag("settings_screen")
                ) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight()
                            .background(if (useTransparentSettingsPane) Color.Transparent else appTheme.background)
                    ) {
                        if (isSearchingSettings) {
                            SettingsSearchTopBar(
                                query = settingsSearchQuery,
                                onQueryChange = { settingsSearchQuery = it },
                                onClose = {
                                    isSearchingSettings = false
                                    settingsSearchQuery = ""
                                }
                            )
                        } else {
                            LiteTopAppBar(
                                title = stringResource(R.string.settings_title),
                                onBack = onBack,
                                backContentDescription = stringResource(R.string.nav_back),
                                backButtonTestTag = "settings_back_button",
                                actions = {
                                    BouncyIconButton(
                                        onClick = { isSearchingSettings = true },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("settings_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Search,
                                            contentDescription = "Search settings",
                                            tint = appTheme.onSurface,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            )
                        }
                        LazyColumn(
                            state = rootListState,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("settings_list"),
                            contentPadding = PaddingValues(start = 14.dp, top = 12.dp, end = 14.dp, bottom = 12.dp + navBottomPadding),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (isSearchingSettings) {
                                settingsSearchResultItems(
                                    query = settingsSearchQuery,
                                    onSelectResult = ::handleSearchResultSelected
                                )
                            } else {
                                settingsRootItems(
                                    uiState = uiState,
                                    blockerState = blockerState,
                                    onOpenSubPage = { page -> currentSubPage = page },
                                    onOpenBookmarks = onOpenBookmarks,
                                    onOpenPrivacyDashboard = onOpenPrivacyDashboard,
                                    onRequireSavedLoginAuth = onRequireSavedLoginAuth,
                                    syncState = syncState
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(1.dp)
                            .background(appTheme.topBarBorder)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(if (useTransparentSettingsPane) Color.Transparent else appTheme.background)
                            .testTag("settings_subpage_${detailPage.name.lowercase()}")
                    ) {
                        val detailTopBarBrush = appTheme.uiGradientBarBrush
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clipToBounds()
                                .then(
                                    when {
                                        appTheme.allowBlur -> Modifier
                                        detailTopBarBrush != null -> Modifier.background(detailTopBarBrush)
                                        else -> Modifier.background(appTheme.topBarBg)
                                    }
                                )
                        ) {
                            if (appTheme.allowBlur) {
                                val frostedDetailBar = appTheme.uiGradientFrostedBarBrush(enabled = true, alphaFactor = 0.90f)
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .browsonBackdropBlur(enabled = true, radius = 16.dp)
                                        .then(
                                            if (frostedDetailBar != null) {
                                                Modifier.background(frostedDetailBar)
                                            } else {
                                                Modifier.background(appTheme.topBarBg.frostedSurface(enabled = true, alphaFactor = 0.90f))
                                            }
                                        )
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                            ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(56.dp)
                                    .padding(horizontal = if (detailParent != null) 8.dp else 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val showDetailBack = detailParent != null ||
                                    (closeOnBackFromInitialSubPage && initialSubPage != null && detailPage == initialSubPage)
                                if (showDetailBack) {
                                    BouncyIconButton(
                                        onClick = { handleSubPageBack(detailPage) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("settings_subpage_back_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = appTheme.onSurface
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = stringResource(detailPage.titleResId),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = appTheme.onSurface
                                )
                            }
                            HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            LazyColumn(
                                state = listStateFor(detailPage),
                                modifier = Modifier
                                    .widthIn(max = detailContentMaxWidth)
                                    .fillMaxSize()
                                    .testTag("settings_subpage_list"),
                                contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 16.dp + navBottomPadding),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                renderSubPageContent(detailPage)
                                item { Spacer(modifier = Modifier.height(24.dp)) }
                            }
                            MediaFolderFloatingAddButton(
                                page = detailPage,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 20.dp, bottom = 20.dp + navBottomPadding)
                            )
                        }
                    }
                }
                }
            } else {
                val contentMaxWidth = adaptiveMaxContentWidth(widthClass, compactFallback = maxWidth)
                AnimatedContent(
                    targetState = currentSubPage,
                    transitionSpec = {
                        if (!appTheme.isAnimationEnabled) {
                            EnterTransition.None togetherWith ExitTransition.None
                        } else if (appTheme.animationType == AnimationType.LITE) {
                            val liteMs = appTheme.scaledDuration(130)
                            fadeIn(tween(liteMs)) togetherWith fadeOut(tween(liteMs))
                        } else {
                            val fadeMs = appTheme.scaledDuration(160)
                            val slideSpec = appTheme.motionSpec<IntOffset>(
                                baseMs = 200,
                                dampingRatio = 0.74f,
                                baseStiffness = 460f
                            )
                            if (targetState != null) {
                                (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(tween(fadeMs)))
                                    .togetherWith(slideOutHorizontally(tween(fadeMs)) { -it / 4 } + fadeOut(tween(fadeMs)))
                            } else {
                                (slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(tween(fadeMs)))
                                    .togetherWith(slideOutHorizontally(tween(fadeMs)) { it / 3 } + fadeOut(tween(fadeMs)))
                            }
                        }
                    },
                    label = "settings_navigation"
                ) { targetPage ->
                    val screenTag = if (targetPage != null) "settings_subpage_${targetPage.name.lowercase()}" else "settings_screen"
                    val topBarTitle = if (targetPage != null) stringResource(targetPage.titleResId) else stringResource(R.string.settings_title)
                    val backDesc = if (targetPage != null) "Back" else stringResource(R.string.nav_back)
                    val backTag = if (targetPage != null) "settings_subpage_back_button" else "settings_back_button"

                    val compactSettingsBgBrush = appTheme.uiGradientBrush
                    val compactFrostedBgBrush = appTheme.uiGradientFrostedVerticalBrush(enabled = true, alphaFactor = 0.90f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .then(
                                if (compactSettingsBgBrush != null) Modifier.background(compactSettingsBgBrush) else Modifier.background(appTheme.background)
                            )
                    ) {
                    if (appTheme.allowBlur) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .browsonBackdropBlur(enabled = true, radius = 24.dp)
                                .background(
                                    compactFrostedBgBrush ?: Brush.verticalGradient(
                                        colors = listOf(
                                            appTheme.primary.copy(alpha = if (appTheme.isDark) 0.14f else 0.10f),
                                            appTheme.surfaceVariant.copy(alpha = if (appTheme.isDark) 0.18f else 0.22f),
                                            appTheme.background.frostedSurface(enabled = true, alphaFactor = 0.90f)
                                        )
                                    )
                                )
                        )
                    }
                    Scaffold(
                        modifier = Modifier.fillMaxSize().testTag(screenTag),
                        containerColor = if (appTheme.allowBlur || compactSettingsBgBrush != null) Color.Transparent else appTheme.background,
                        contentWindowInsets = WindowInsets(0),
                        topBar = {
                            if (targetPage == null && isSearchingSettings) {
                                SettingsSearchTopBar(
                                    query = settingsSearchQuery,
                                    onQueryChange = { settingsSearchQuery = it },
                                    onClose = {
                                        isSearchingSettings = false
                                        settingsSearchQuery = ""
                                    }
                                )
                            } else {
                                LiteTopAppBar(
                                    title = topBarTitle,
                                    onBack = {
                                        if (targetPage != null) {
                                            if (currentSubPage == targetPage) {
                                                handleSubPageBack(targetPage)
                                            }
                                        } else if (currentSubPage == null) {
                                            onBack()
                                        }
                                    },
                                    backContentDescription = backDesc,
                                    backButtonTestTag = backTag,
                                    actions = {
                                        if (targetPage == null) {
                                            BouncyIconButton(
                                                onClick = { isSearchingSettings = true },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("settings_search_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Search,
                                                    contentDescription = "Search settings",
                                                    tint = appTheme.onSurface,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                        }
                                    }
                                )
                            }
                        },
                        floatingActionButton = {
                            MediaFolderFloatingAddButton(
                                page = targetPage,
                                modifier = Modifier.padding(bottom = navBottomPadding)
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = innerPadding.calculateTopPadding()),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            if (targetPage == null) {
                                LazyColumn(
                                    state = rootListState,
                                    modifier = Modifier
                                        .widthIn(max = contentMaxWidth)
                                        .fillMaxSize()
                                        .testTag("settings_list"),
                                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + navBottomPadding),
                                    verticalArrangement = Arrangement.spacedBy(11.dp)
                                ) {
                                    if (isSearchingSettings) {
                                        settingsSearchResultItems(
                                            query = settingsSearchQuery,
                                            onSelectResult = ::handleSearchResultSelected
                                        )
                                    } else {
                                        settingsRootItems(
                                            uiState = uiState,
                                            blockerState = blockerState,
                                            onOpenSubPage = { page -> currentSubPage = page },
                                            onOpenBookmarks = onOpenBookmarks,
                                            onOpenPrivacyDashboard = onOpenPrivacyDashboard,
                                            onRequireSavedLoginAuth = onRequireSavedLoginAuth,
                                            syncState = syncState
                                        )
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listStateFor(targetPage),
                                    modifier = Modifier
                                        .widthIn(max = contentMaxWidth)
                                        .fillMaxSize()
                                        .testTag("settings_subpage_list"),
                                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + navBottomPadding),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    renderSubPageContent(targetPage)
                                    item { Spacer(modifier = Modifier.height(24.dp)) }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }
    }

    showEncryptedLoginDialogMode?.let { mode ->
        val isExport = mode == "export"
        AlertDialog(
            onDismissRequest = {
                showEncryptedLoginDialogMode = null
                encryptedLoginPassphrase = ""
            },
            modifier = Modifier.testTag("encrypted_logins_passphrase_dialog"),
            title = { Text(if (isExport) "Encrypt Saved Logins" else "Unlock Encrypted Logins") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isExport) {
                            "Enter a password (minimum 4 characters) to AES-GCM encrypt your exported passwords."
                        } else {
                            "Enter the password used when exporting your encrypted logins file."
                        },
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = encryptedLoginPassphrase,
                        onValueChange = { encryptedLoginPassphrase = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("encrypted_logins_passphrase_input")
                    )
                }
            },
            confirmButton = {
                BouncyTextButton(
                    enabled = encryptedLoginPassphrase.trim().length >= 4,
                    modifier = Modifier.testTag("encrypted_logins_confirm_btn"),
                    onClick = {
                        val passphrase = encryptedLoginPassphrase
                        showEncryptedLoginDialogMode = null
                        encryptedLoginPassphrase = ""
                        if (isExport) {
                            onExportEncryptedLoginsWithPassphrase?.invoke(passphrase)
                        } else {
                            onImportEncryptedLoginsWithPassphrase?.invoke(passphrase)
                        }
                    }
                ) {
                    Text(if (isExport) "Choose Save Location" else "Choose File")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        showEncryptedLoginDialogMode = null
                        encryptedLoginPassphrase = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    showEncryptedBackupDialogMode?.let { mode ->
        val isExport = mode == "export"
        AlertDialog(
            onDismissRequest = {
                showEncryptedBackupDialogMode = null
                encryptedBackupPassphrase = ""
            },
            modifier = Modifier.testTag("backup_passphrase_dialog"),
            title = { Text(if (isExport) "Encrypt Full Backup" else "Decrypt Full Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isExport) {
                            "Enter a password (minimum 4 characters) to AES-256-GCM encrypt your full browser backup."
                        } else {
                            "Enter the password used when exporting your encrypted backup file."
                        },
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = encryptedBackupPassphrase,
                        onValueChange = { encryptedBackupPassphrase = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("backup_passphrase_input")
                    )
                }
            },
            confirmButton = {
                BouncyTextButton(
                    enabled = encryptedBackupPassphrase.trim().length >= 4,
                    modifier = Modifier.testTag("backup_passphrase_confirm_btn"),
                    onClick = {
                        val passphrase = encryptedBackupPassphrase
                        showEncryptedBackupDialogMode = null
                        encryptedBackupPassphrase = ""
                        if (isExport) {
                            onExportEncryptedBackupWithPassphrase?.invoke(passphrase)
                        } else {
                            onImportEncryptedBackupWithPassphrase?.invoke(passphrase)
                        }
                    }
                ) {
                    Text(if (isExport) "Choose Save Location" else "Choose File")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        showEncryptedBackupDialogMode = null
                        encryptedBackupPassphrase = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAutoBackupPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showAutoBackupPassphraseDialog = false
                autoBackupPassphraseInput = ""
            },
            title = { Text("Auto Backup Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optionally set a password (at least 4 characters) to encrypt automatic backups with AES-GCM. Keep it safe—you will need it when restoring.",
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = autoBackupPassphraseInput,
                        onValueChange = { autoBackupPassphraseInput = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auto_backup_passphrase_input")
                    )
                }
            },
            confirmButton = {
                BouncyTextButton(
                    enabled = autoBackupPassphraseInput.trim().length >= 4,
                    modifier = Modifier.testTag("auto_backup_passphrase_confirm_btn"),
                    onClick = {
                        val pass = autoBackupPassphraseInput
                        val shouldEnable = autoBackupEnableAfterPassphrase
                        showAutoBackupPassphraseDialog = false
                        autoBackupPassphraseInput = ""
                        onSaveAutoBackupPassphrase(pass).onSuccess {
                            if (shouldEnable) onToggleAutoBackupEnabled(true)
                            AppNotificationBus.show(
                                if (shouldEnable) "Auto backup enabled with encryption" else "Auto backup password saved"
                            )
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Could not save password", isError = true)
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        showAutoBackupPassphraseDialog = false
                        autoBackupPassphraseInput = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMasterBackupExportDialog) {
        com.example.ui.components.MasterBackupExportDialog(
            uiState = uiState,
            onConfirmExport = { selectedSections, passphrase ->
                showMasterBackupExportDialog = false
                val triggerExport = {
                    onExportMasterBackupWithOptions?.invoke(selectedSections, passphrase)
                }
                if (com.example.data.MasterBackupSection.PASSWORDS in selectedSections &&
                    uiState.savedLogins.isNotEmpty() &&
                    onRequireSavedLoginAuth != null
                ) {
                    onRequireSavedLoginAuth { triggerExport() }
                } else {
                    triggerExport()
                }
            },
            onDismiss = { showMasterBackupExportDialog = false }
        )
    }

    showMediaFolderAddDialogFor?.let { folderPage ->
        val isWishlist = folderPage == SettingsMenuPage.MEDIA_GRABBER_WISHLIST
        MediaGrabberAddSiteDialog(
            folderTitle = if (isWishlist) "Wish list" else "Blocklist",
            inputPlaceholder = if (isWishlist) "Website (e.g. youtube.com)" else "Website (e.g. example.com)",
            accentColor = if (isWishlist) Color(0xFF10B981) else Color(0xFFEF4444),
            testTagPrefix = if (isWishlist) "media_grabber_wishlist" else "media_grabber_blacklist",
            onAddSite = { site ->
                if (isWishlist) {
                    onAddMediaGrabberWishlistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Wish list")
                    }
                } else {
                    onAddMediaGrabberBlacklistSite(site).onSuccess { added ->
                        AppNotificationBus.show("Added $added to Blocklist")
                    }
                }
            },
            onDismiss = { showMediaFolderAddDialogFor = null }
        )
    }

    if (showDeviceSyncQrScanner) {
        com.example.ui.components.QrScannerDialog(
            titleText = "Scan Sync QR Code",
            hintText = "Point at the QR code on the other Browson device",
            onScannedText = { scanned ->
                showDeviceSyncQrScanner = false
                onSubmitDeviceSyncCode(scanned)
            },
            onDismiss = { showDeviceSyncQrScanner = false }
        )
    }

    if (showDeviceSyncPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeviceSyncPassphraseDialog = false
                deviceSyncPassphraseInput = ""
            },
            modifier = Modifier.testTag("device_sync_passphrase_dialog"),
            title = { Text("Offline Sync Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter a password (minimum 6 characters) to encrypt copied offline sync codes with AES-256-GCM. Direct Wi-Fi sync is already encrypted automatically.",
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = deviceSyncPassphraseInput,
                        onValueChange = { deviceSyncPassphraseInput = it },
                        label = { Text("Sync Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_sync_passphrase_input")
                    )
                }
            },
            confirmButton = {
                BouncyTextButton(
                    enabled = deviceSyncPassphraseInput.trim().length >= 6,
                    modifier = Modifier.testTag("device_sync_passphrase_confirm_btn"),
                    onClick = {
                        val pass = deviceSyncPassphraseInput
                        showDeviceSyncPassphraseDialog = false
                        deviceSyncPassphraseInput = ""
                        onSaveDeviceSyncPassphrase(pass).onSuccess {
                            AppNotificationBus.show("Offline sync password saved")
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Could not save password", isError = true)
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        showDeviceSyncPassphraseDialog = false
                        deviceSyncPassphraseInput = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDeviceSyncNameDialog) {
        AlertDialog(
            onDismissRequest = {
                showDeviceSyncNameDialog = false
                deviceSyncNameInput = ""
            },
            modifier = Modifier.testTag("device_sync_name_dialog"),
            title = { Text("Device Name", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose how this device appears during QR and code syncing.",
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = deviceSyncNameInput,
                        onValueChange = { deviceSyncNameInput = it.take(32) },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_sync_name_input")
                    )
                }
            },
            confirmButton = {
                BouncyTextButton(
                    enabled = deviceSyncNameInput.trim().isNotEmpty(),
                    modifier = Modifier.testTag("device_sync_name_confirm_btn"),
                    onClick = {
                        val name = deviceSyncNameInput
                        showDeviceSyncNameDialog = false
                        deviceSyncNameInput = ""
                        onUpdateDeviceSyncName(name).onSuccess { updated ->
                            AppNotificationBus.show("Renamed to $updated")
                        }.onFailure { err ->
                            AppNotificationBus.show(err.message ?: "Could not update device name", isError = true)
                        }
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                BouncyTextButton(
                    onClick = {
                        showDeviceSyncNameDialog = false
                        deviceSyncNameInput = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
