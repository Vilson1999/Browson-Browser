package com.example.ui

import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pinch
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.blocker.ContentBlockerEngine
import com.example.data.CustomSearchEngine
import com.example.data.SessionRestoreMode
import com.example.data.SuggestionsPrivacyMode
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsValidator
import com.example.downloads.BrowserDownloadManager
import com.example.model.AnimationType
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadFolderPreset
import com.example.model.ExternalAppLinkMode
import com.example.network.DnsProvider
import com.example.ui.components.LiteTopAppBar
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.adBlockerSettingsItems
import com.example.ui.components.dnsSettingsItems
import com.example.ui.components.savedLoginsSettingsItems
import com.example.ui.components.settingsFolderItems
import com.example.ui.components.settingsRootItems
import com.example.ui.theme.DualColorPresets
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.NormalColorPresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SettingsMainFolder(
    val titleResId: Int,
    val descResId: Int,
    val testTag: String
) {
    GENERAL(
        titleResId = R.string.settings_folder_general,
        descResId = R.string.settings_folder_general_desc,
        testTag = "settings_folder_general"
    ),
    TOOLBARS(
        titleResId = R.string.settings_folder_toolbars,
        descResId = R.string.settings_folder_toolbars_desc,
        testTag = "settings_folder_toolbars"
    ),
    PRIVACY(
        titleResId = R.string.settings_folder_privacy,
        descResId = R.string.settings_folder_privacy_desc,
        testTag = "settings_folder_privacy"
    ),
    FILES(
        titleResId = R.string.settings_folder_files,
        descResId = R.string.settings_folder_files_desc,
        testTag = "settings_folder_files"
    )
}

private data class SettingsRouteState(
    val folder: SettingsMainFolder? = null,
    val subPage: SettingsMenuPage? = null
) {
    val depth: Int
        get() = when {
            subPage != null -> 2
            folder != null -> 1
            else -> 0
        }
}

enum class SettingsMenuPage(val titleResId: Int) {
    HOME_SCREEN(R.string.settings_home_screen),
    SEARCH(R.string.settings_search_engine),
    APPEARANCE(R.string.settings_appearance),
    TOOL_MENU(R.string.settings_tool_menu),
    TOOLBAR(R.string.settings_toolbar),
    DOWNLOAD_MANAGER(R.string.settings_download_manager),
    ADS_BLOCKER(R.string.settings_ads_blocker),
    DNS(R.string.settings_dns),
    SAVED_LOGINS(R.string.settings_saved_logins),
    PRIVACY_SECURITY(R.string.settings_security),
    BROWSER_CONTROLS(R.string.settings_accessibility),
    WEBPAGE_ZOOM(R.string.settings_webpage_zoom),
    DEVELOPER_ABOUT(R.string.settings_about)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    uiState: BrowserUiState,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleMaterialDesignUi: (Boolean) -> Unit,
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
    onRemoveToolbarTool: (String) -> Boolean,
    onAddToolbarTool: (String) -> Boolean,
    onMoveToolbarTool: (Int, Int) -> Unit,
    onResetToolbar: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenDownloads: () -> Unit,
    onClearCompletedDownloads: () -> Unit,
    onClearAllDownloads: () -> Unit,
    onSelectUiGradient: (String?) -> Unit = {},
    onToggleAmoledMode: (Boolean) -> Unit = {},
    onSelectNormalColor: (Long) -> Unit,
    onSelectDualColor: (Long, Long) -> Unit,
    onResetColor: () -> Unit,
    onToggleDesktopMode: (Boolean) -> Unit,
    onToggleJavaScript: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleAdBlock: (Boolean) -> Unit,
    onDnsProviderChange: (DnsProvider) -> Unit,
    onToggleSafeBrowsing: (Boolean) -> Unit,
    onToggleHttpsOnly: (Boolean) -> Unit,
    onToggleForceDarkWeb: (Boolean) -> Unit,
    onToggleSiteThemeColorBar: (Boolean) -> Unit = {},
    onTextZoomChange: (Int) -> Unit,
    onWebZoomChange: (Int) -> Unit = {},
    onTogglePinchToZoom: (Boolean) -> Unit = {},
    onToggleFullscreen: () -> Unit,
    onClearBrowsingData: () -> Unit,
    onResetAllSettings: () -> Unit,
    onAddCustomDns: (name: String, address: String, forceDoh: Boolean?) -> Result<CustomDnsServer> = { name, address, forceDoh ->
        CustomDnsValidator.parseAndValidate(name, address, forceDoh)
    },
    onSelectCustomDns: (String) -> Unit = {},
    onRemoveCustomDns: (String) -> Unit = {},
    initialSubPage: SettingsMenuPage? = null,
    onOpenPrivacyDashboard: () -> Unit = {},
    onResetPrivacyStats: () -> Unit = { ContentBlockerEngine.resetBlockedCounters() },
    onToggleWifiOnlyDownloads: (Boolean) -> Unit = {},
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
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onClearSiteDataForDomain: (String) -> Unit = {},
    onExternalAppLinkModeChange: (ExternalAppLinkMode) -> Unit = {},
    onTogglePullToRefresh: (Boolean) -> Unit = {},
    onToggleSwipeToolbarTabs: (Boolean) -> Unit = {},
    onExportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
    onImportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
    onSelectDownloadPresetLocation: (DownloadFolderPreset) -> Unit = {},
    onChooseCustomDownloadFolder: () -> Unit = {},
    onResetDefaultDownloadFolder: () -> Unit = {}
) {
    val context = LocalContext.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
    val appTheme = LocalAppTheme.current
    val isDark = appTheme.isDark || (uiState.themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
    var currentFolder by remember(initialSubPage) { mutableStateOf<SettingsMainFolder?>(null) }
    var currentSubPage by remember(initialSubPage) { mutableStateOf<SettingsMenuPage?>(initialSubPage) }
    var showEncryptedLoginDialogMode by remember { mutableStateOf<String?>(null) }
    var encryptedLoginPassphrase by remember { mutableStateOf("") }

    BackHandler {
        when {
            currentSubPage != null -> currentSubPage = null
            currentFolder != null -> currentFolder = null
            else -> onBack()
        }
    }

    val badgeBgColor = when {
        appTheme.isAmoled -> Color(0xFF141416)
        isDark -> Color(0xFF1E293B)
        else -> Color(0xFFEAF5EE)
    }

    val coroutineScope = rememberCoroutineScope()
    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val routeState = SettingsRouteState(folder = currentFolder, subPage = currentSubPage)

    AnimatedContent(
        targetState = routeState,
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
                if (targetState.depth >= initialState.depth) {
                    (slideInHorizontally(slideSpec) { it / 3 } + fadeIn(tween(fadeMs)))
                        .togetherWith(slideOutHorizontally(tween(fadeMs)) { -it / 4 } + fadeOut(tween(fadeMs)))
                } else {
                    (slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(tween(fadeMs)))
                        .togetherWith(slideOutHorizontally(tween(fadeMs)) { it / 3 } + fadeOut(tween(fadeMs)))
                }
            }
        },
        label = "settings_navigation"
    ) { targetRoute ->
        val targetFolder = targetRoute.folder
        val targetPage = targetRoute.subPage
        val screenTag = when {
            targetPage != null -> "settings_subpage_${targetPage.name.lowercase()}"
            targetFolder != null -> "settings_folder_page_${targetFolder.name.lowercase()}"
            else -> "settings_screen"
        }
        val topBarTitle = when {
            targetPage != null -> stringResource(targetPage.titleResId)
            targetFolder != null -> stringResource(targetFolder.titleResId)
            else -> stringResource(R.string.settings_title)
        }
        val backDesc = when {
            targetPage != null && targetFolder != null -> "Back to ${stringResource(targetFolder.titleResId)}"
            targetPage != null || targetFolder != null -> "Back to Settings"
            else -> stringResource(R.string.nav_back)
        }
        val backTag = when {
            targetPage != null -> "settings_subpage_back_button"
            targetFolder != null -> "settings_folder_back_button"
            else -> "settings_back_button"
        }

        Scaffold(
            modifier = Modifier.fillMaxSize().testTag(screenTag),
            containerColor = appTheme.background,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                LiteTopAppBar(
                    title = topBarTitle,
                    onBack = {
                        when {
                            targetPage != null -> currentSubPage = null
                            targetFolder != null -> currentFolder = null
                            else -> onBack()
                        }
                    },
                    backContentDescription = backDesc,
                    backButtonTestTag = backTag
                )
            }
        ) { innerPadding ->
            if (targetPage == null && targetFolder == null) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .testTag("settings_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    settingsRootItems(
                        uiState = uiState,
                        blockerState = blockerState,
                        onOpenFolder = { folder -> currentFolder = folder },
                        onOpenSubPage = { page -> currentSubPage = page }
                    )
                }
            } else if (targetPage == null && targetFolder != null) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding())
                        .testTag("settings_folder_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    settingsFolderItems(
                        folder = targetFolder,
                        uiState = uiState,
                        blockerState = blockerState,
                        onOpenSubPage = { page -> currentSubPage = page },
                        onOpenBookmarks = onOpenBookmarks,
                        onOpenPrivacyDashboard = onOpenPrivacyDashboard,
                        onRequireSavedLoginAuth = onRequireSavedLoginAuth
                    )
                }
            } else if (targetPage != null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()).testTag("settings_subpage_list"),
                    contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + navBottomPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (targetPage) {
                        SettingsMenuPage.SEARCH -> {
                            item {
                                SettingsOptionCard(
                                    title = stringResource(R.string.search_suggestions_title)
                                ) {
                                    SettingsIconToggleRow(
                                        title = stringResource(R.string.search_suggestions_title),
                                        checked = uiState.searchSuggestionsEnabled,
                                        onCheckedChange = onToggleSearchSuggestions,
                                        icon = Icons.Filled.Search,
                                        iconTint = Color(0xFF2563EB),
                                        modifier = Modifier.testTag("toggle_search_suggestions")
                                    )
                                    if (uiState.searchSuggestionsEnabled) {
                                        HorizontalDivider(color = appTheme.cardBorder, modifier = Modifier.padding(vertical = 8.dp))
                                        Text(
                                            text = "Suggestions Privacy",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appTheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            SuggestionsPrivacyMode.entries.forEach { mode ->
                                                val selected = uiState.suggestionsPrivacyMode == mode
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                    border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable { onSuggestionsPrivacyModeChange(mode) }
                                                        .testTag("suggestion_privacy_${mode.name.lowercase()}")
                                                ) {
                                                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                                                        Text(
                                                            text = mode.label,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            color = appTheme.onSurface
                                                        )
                                                        Text(
                                                            text = mode.summary,
                                                            fontSize = 11.sp,
                                                            color = appTheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                val builtIns = listOf("Google", "DuckDuckGo", "Bing", "Brave Search", "Yahoo", "Ecosia")
                                SettingsOptionCard(
                                    title = "Default Search Engine",
                                    icon = Icons.Filled.Public,
                                    iconTint = Color(0xFF0D9488)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        builtIns.forEach { engine ->
                                            val selected = uiState.defaultSearchEngine.equals(engine, ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                                    onDefaultSearchEngineChange(engine)
                                                    Toast.makeText(context, "Search engine set to $engine", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(engine, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = appTheme.onSurface)
                                                    if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = appTheme.primary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                        uiState.customSearchEngines.forEach { custom ->
                                            val selected = uiState.defaultSearchEngine.equals(custom.name, ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        onDefaultSearchEngineChange(custom.name)
                                                        Toast.makeText(context, "Search engine set to ${custom.name}", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .testTag("custom_search_engine_${custom.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(custom.name, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = appTheme.onSurface)
                                                        Text(custom.urlTemplate, fontSize = 11.sp, color = appTheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        if (selected) Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = appTheme.primary, modifier = Modifier.size(18.dp))
                                                        IconButton(onClick = { onRemoveCustomSearchEngine(custom.id) }) {
                                                            Icon(Icons.Filled.Delete, contentDescription = "Remove ${custom.name}", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                var newEngineName by remember { mutableStateOf("") }
                                var newEngineTemplate by remember { mutableStateOf("") }
                                SettingsOptionCard(
                                    title = "Add Custom Search Engine",
                                    icon = Icons.Filled.Add,
                                    iconTint = Color(0xFF7C3AED)
                                ) {
                                    OutlinedTextField(
                                        value = newEngineName,
                                        onValueChange = { newEngineName = it },
                                        label = { Text("Engine Name (e.g. Startpage)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("custom_engine_name_input")
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = newEngineTemplate,
                                        onValueChange = { newEngineTemplate = it },
                                        label = { Text("URL Template with %s") },
                                        placeholder = { Text("https://www.startpage.com/do/search?q=%s") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("custom_engine_url_input")
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            onAddCustomSearchEngine(newEngineName, newEngineTemplate)
                                                .onSuccess { added ->
                                                    newEngineName = ""
                                                    newEngineTemplate = ""
                                                    Toast.makeText(context, "Added & selected ${added.name}", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { err ->
                                                    Toast.makeText(context, err.message ?: "Invalid search template", Toast.LENGTH_SHORT).show()
                                                }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("custom_engine_add_btn")
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Search Engine", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.HOME_SCREEN -> {
                            item {
                                SettingsOptionCard(
                                    title = "Startup & Session Restore",
                                    icon = Icons.Filled.RestartAlt,
                                    iconTint = Color(0xFF10B981)
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        SessionRestoreMode.entries.forEach { mode ->
                                            val selected = uiState.sessionRestoreMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onSessionRestoreModeChange(mode) }
                                                    .testTag("session_restore_${mode.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(mode.label, fontSize = 13.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = appTheme.onSurface)
                                                        Text(mode.summary, fontSize = 11.sp, color = appTheme.onSurfaceVariant)
                                                    }
                                                    if (selected) {
                                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Selected", tint = appTheme.primary, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Home Screen Sections") {
                                    SettingsIconToggleRow(
                                        title = "Show Speed Dials",
                                        checked = uiState.showSpeedDialsOnHome,
                                        onCheckedChange = onToggleSpeedDialsOnHome,
                                        icon = Icons.Filled.Bolt,
                                        iconTint = Color(0xFFF59E0B),
                                        modifier = Modifier.testTag("toggle_home_speed_dials")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Show Bookmarks on Home",
                                        checked = uiState.showBookmarksOnHome,
                                        onCheckedChange = onToggleBookmarksOnHome,
                                        icon = Icons.Filled.Bookmark,
                                        iconTint = Color(0xFFEA580C),
                                        modifier = Modifier.testTag("toggle_home_bookmarks")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Show Recent Visited",
                                        checked = uiState.showRecentOnHome,
                                        onCheckedChange = onToggleRecentOnHome,
                                        icon = Icons.Filled.History,
                                        iconTint = Color(0xFF6366F1),
                                        modifier = Modifier.testTag("toggle_home_recent")
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Address Bar & Toolbar on Scroll") {
                                    SettingsIconToggleRow(
                                        title = "Hide Address Bar",
                                        checked = uiState.hideAddressBarOnScroll,
                                        onCheckedChange = onToggleHideAddressBarOnScroll,
                                        icon = Icons.Filled.Search,
                                        iconTint = Color(0xFF2563EB),
                                        modifier = Modifier.testTag("toggle_hide_address_bar_on_scroll")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Hide Toolbar",
                                        checked = uiState.hideToolbarOnScroll,
                                        onCheckedChange = onToggleHideToolbarOnScroll,
                                        icon = Icons.Filled.ViewStream,
                                        iconTint = Color(0xFF0D9488),
                                        modifier = Modifier.testTag("toggle_hide_toolbar_on_scroll")
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.APPEARANCE -> {
                            item {
                                SettingsOptionCard(title = "UI Style") {
                                    SettingsIconToggleRow(
                                        title = "Material Design UI",
                                        checked = uiState.materialDesignUi,
                                        onCheckedChange = onToggleMaterialDesignUi,
                                        icon = Icons.Filled.Palette,
                                        iconTint = Color(0xFF7C3AED),
                                        modifier = Modifier.testTag("switch_material_design_ui")
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Theme Mode",
                                    icon = Icons.Filled.DarkMode,
                                    iconTint = Color(0xFF6366F1)
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                                            Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                                            Triple(ThemeMode.SYSTEM, "Auto", Icons.Filled.BrightnessAuto)
                                        ).forEach { (mode, label, icon) ->
                                            val selected = uiState.themeMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.18f) else badgeBgColor,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp)).clickable { onThemeModeChange(mode) }
                                            ) {
                                                Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                                    Icon(icon, contentDescription = label, tint = if (selected) appTheme.primary else appTheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) appTheme.onSurface else appTheme.onSurfaceVariant)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(title = "AMOLED Mode") {
                                    SettingsIconToggleRow(
                                        title = "AMOLED Pure Black Mode",
                                        checked = uiState.amoledMode,
                                        onCheckedChange = { enabled ->
                                            onToggleAmoledMode(enabled)
                                            if (enabled && uiState.themeMode == ThemeMode.LIGHT) {
                                                onThemeModeChange(ThemeMode.DARK)
                                            }
                                        },
                                        icon = Icons.Filled.NightlightRound,
                                        iconTint = Color(0xFF8B5CF6),
                                        modifier = Modifier.testTag("toggle_amoled_mode")
                                    )
                                }
                            }

                            item {
                                SettingsOptionCard(
                                    title = stringResource(R.string.settings_app_colour),
                                    icon = Icons.Filled.Palette,
                                    iconTint = Color(0xFFEC4899)
                                ) {
                                    Text("Solid Colors", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        NormalColorPresets.forEach { preset ->
                                            val selected = !uiState.isDualColorActive && uiState.customPrimaryHex == preset.colorHex
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelectNormalColor(preset.colorHex) }) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(preset.color)
                                                        .border(if (selected) 3.dp else 1.dp, if (selected) appTheme.onSurface else Color.Transparent, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(20.dp))
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(preset.name.split(" ").first(), fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = appTheme.cardBorder, modifier = Modifier.padding(vertical = 12.dp))
                                    Text("Dual-Tone Colors", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        DualColorPresets.forEach { preset ->
                                            val selected = uiState.isDualColorActive && uiState.customPrimaryHex == preset.darkHex && uiState.customIconBgHex == preset.lightHex
                                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onSelectDualColor(preset.darkHex, preset.lightHex) }) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(46.dp)
                                                        .clip(CircleShape)
                                                        .border(if (selected) 3.dp else 1.5.dp, if (selected) appTheme.onSurface else appTheme.cardBorder, CircleShape)
                                                ) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        drawArc(preset.darkColor, 90f, 180f, true)
                                                        drawArc(preset.lightColor, 270f, 180f, true)
                                                    }
                                                    if (selected) {
                                                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.size(24.dp).align(Alignment.Center)) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(15.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(preset.name.split(" ").first(), fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                                            }
                                        }
                                    }

                                    if (uiState.customPrimaryHex != null || uiState.isDualColorActive) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onResetColor)) {
                                                Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Icon(Icons.Filled.RestartAlt, contentDescription = "Reset", tint = appTheme.primary, modifier = Modifier.size(14.dp))
                                                    Text("Reset Color", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionCard(title = "Web Display") {
                                    SettingsIconToggleRow(
                                        title = "Website Color Address & Status Bar",
                                        checked = uiState.siteThemeColorBarEnabled,
                                        onCheckedChange = onToggleSiteThemeColorBar,
                                        icon = Icons.Filled.FormatColorFill,
                                        iconTint = Color(0xFF0EA5E9),
                                        modifier = Modifier.testTag("toggle_site_theme_color_bar")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Force Dark Mode on Web Pages",
                                        checked = uiState.forceDarkWeb,
                                        onCheckedChange = onToggleForceDarkWeb,
                                        icon = Icons.Filled.DarkMode,
                                        iconTint = Color(0xFF6366F1)
                                    )
                                }
                            }

                            item {
                                SettingsOptionCard(title = "Animation") {
                                    val animationsEnabled = uiState.animationScale > 0f
                                    SettingsIconToggleRow(
                                        title = stringResource(R.string.settings_animation_scale),
                                        checked = animationsEnabled,
                                        onCheckedChange = { enabled ->
                                            onToggleAnimationsEnabled(enabled)
                                            onToggleReduceAnimations(!enabled)
                                        },
                                        icon = Icons.Filled.Speed,
                                        iconTint = Color(0xFF10B981),
                                        modifier = Modifier.testTag("toggle_animation_scale")
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (animationsEnabled) 1f else 0.45f)
                                            .testTag("animation_scale_pills_row"),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("1x" to 1f, "0.75x" to 0.75f, "0.5x" to 0.5f, "0.25x" to 0.25f).forEach { (label, scale) ->
                                            val selected = animationsEnabled && abs(uiState.animationScale - scale) < 0.05f
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.18f) else badgeBgColor,
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) appTheme.primary else appTheme.cardBorder
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(40.dp)
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable {
                                                        onAnimationScaleChange(scale)
                                                        onToggleReduceAnimations(scale < 0.75f)
                                                    }
                                                    .testTag("animation_scale_pill_$label")
                                            ) {
                                                Box(
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = label,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (selected) appTheme.primary else appTheme.onSurface,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = appTheme.cardBorder, modifier = Modifier.padding(vertical = 12.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("animation_type_menu_header"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        SettingsIconBadge(
                                            icon = Icons.Filled.Tune,
                                            tint = Color(0xFF0D9488),
                                            size = 34.dp,
                                            iconSize = 18.dp,
                                            cornerRadius = 10.dp
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(R.string.settings_animation_type),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (animationsEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = if (animationsEnabled) {
                                                    uiState.animationType.summary
                                                } else {
                                                    "Turned off when Animation Scale is off"
                                                },
                                                fontSize = 11.sp,
                                                color = appTheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (animationsEnabled) appTheme.primary.copy(alpha = 0.14f) else appTheme.surfaceVariant,
                                            border = BorderStroke(
                                                1.dp,
                                                if (animationsEnabled) appTheme.primary.copy(alpha = 0.4f) else appTheme.cardBorder
                                            ),
                                            modifier = Modifier
                                                .semantics(mergeDescendants = true) {}
                                                .testTag("animation_type_status")
                                        ) {
                                            Text(
                                                text = if (animationsEnabled) uiState.animationType.label else "Off",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (animationsEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (animationsEnabled) 1f else 0.45f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        AnimationType.entries.forEach { type ->
                                            val selected = animationsEnabled && uiState.animationType == type
                                            val modeIcon = if (type == AnimationType.LITE) Icons.Filled.Bolt else Icons.Filled.AutoAwesome
                                            val modeTint = if (type == AnimationType.LITE) Color(0xFFF59E0B) else Color(0xFF7C3AED)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 1.dp,
                                                    color = if (selected) appTheme.primary else appTheme.cardBorder
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable(enabled = animationsEnabled) {
                                                        onAnimationTypeChange(type)
                                                    }
                                                    .testTag("animation_type_${type.name.lowercase()}")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    SettingsIconBadge(
                                                        icon = modeIcon,
                                                        tint = if (selected) appTheme.primary else modeTint,
                                                        size = 32.dp,
                                                        iconSize = 17.dp,
                                                        cornerRadius = 9.dp
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = type.label,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            color = appTheme.onSurface
                                                        )
                                                        Text(
                                                            text = type.summary,
                                                            fontSize = 11.sp,
                                                            color = appTheme.onSurfaceVariant
                                                        )
                                                    }
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CheckCircle,
                                                            contentDescription = "Selected",
                                                            tint = appTheme.primary,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.TOOL_MENU -> {
                            item {
                                ToolCustomizationBox(
                                    title = "Tools in Toolbar",
                                    subtitle = "${uiState.activeToolMenuIds.size} tools",
                                    toolIds = uiState.activeToolMenuIds,
                                    isTopBox = true,
                                    onReset = {
                                        onResetTools()
                                        Toast.makeText(context, "Reset to default tools", Toast.LENGTH_SHORT).show()
                                    },
                                    onAction = { id ->
                                        onRemoveTool(id)
                                        Toast.makeText(context, "Removed ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                    },
                                    onReorder = onMoveTool,
                                    tagPrefix = "active_tool",
                                    boxTag = "top_box_tool_menu",
                                    resetTag = "reset_tools_button"
                                )
                            }
                            item {
                                ToolCustomizationBox(
                                    title = "Available Tools",
                                    subtitle = "${uiState.availableToolMenuIds.size} available",
                                    toolIds = uiState.availableToolMenuIds,
                                    isTopBox = false,
                                    onAction = { id ->
                                        onAddTool(id)
                                        Toast.makeText(context, "Added ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                    },
                                    tagPrefix = "available_tool",
                                    boxTag = "below_box_tool_menu",
                                    emptyMessage = "All available tools are in your Toolbar."
                                )
                            }
                        }

                        SettingsMenuPage.TOOLBAR -> {
                            item {
                                ToolCustomizationBox(
                                    title = "Tools in Tool Menu",
                                    subtitle = "${uiState.activeToolbarToolIds.size} / 6",
                                    toolIds = uiState.activeToolbarToolIds,
                                    isTopBox = true,
                                    onReset = {
                                        onResetToolbar()
                                        Toast.makeText(context, "Reset to default tool menu icons", Toast.LENGTH_SHORT).show()
                                    },
                                    onAction = { id ->
                                        if (uiState.activeToolbarToolIds.size <= 4) {
                                            Toast.makeText(context, "Tool Menu requires at least 4 icons", Toast.LENGTH_SHORT).show()
                                        } else if (onRemoveToolbarTool(id)) {
                                            Toast.makeText(context, "Removed ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onReorder = onMoveToolbarTool,
                                    tagPrefix = "toolbar_active_tool",
                                    boxTag = "top_box_toolbar",
                                    resetTag = "reset_toolbar_button"
                                )
                            }
                            item {
                                ToolCustomizationBox(
                                    title = "Tools you can add to Tool Menu",
                                    subtitle = "${uiState.availableToolbarToolIds.size} available",
                                    toolIds = uiState.availableToolbarToolIds,
                                    isTopBox = false,
                                    onAction = { id ->
                                        if (uiState.activeToolbarToolIds.size >= 6) {
                                            Toast.makeText(context, "Tool Menu can have at most 6 icons", Toast.LENGTH_SHORT).show()
                                        } else if (onAddToolbarTool(id)) {
                                            Toast.makeText(context, "Added ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    tagPrefix = "toolbar_available_tool",
                                    boxTag = "below_box_toolbar",
                                    emptyMessage = "All tools are currently added to your Tool Menu."
                                )
                            }
                        }

                        SettingsMenuPage.DOWNLOAD_MANAGER -> {
                            item {
                                val resolvedLocationDisplay by produceState(
                                    initialValue = uiState.downloadLocationLabel,
                                    context,
                                    uiState.downloadDirectoryType,
                                    uiState.downloadTreeUri,
                                    uiState.downloadLocationLabel
                                ) {
                                    value = withContext(Dispatchers.IO) {
                                        BrowserDownloadManager.formatStorageLocationDisplay(
                                            context = context,
                                            directoryType = uiState.downloadDirectoryType,
                                            treeUri = uiState.downloadTreeUri,
                                            locationLabel = uiState.downloadLocationLabel
                                        )
                                    }
                                }
                                val isCustomFolder = !uiState.downloadTreeUri.isNullOrBlank()
                                val isDefaultBrowson = !isCustomFolder &&
                                    uiState.downloadDirectoryType == DownloadFolderPreset.DOWNLOADS.directoryType

                                SettingsOptionCard(
                                    title = "Download Preferences",
                                    icon = Icons.Filled.Folder,
                                    iconTint = Color(0xFFD97706)
                                ) {
                                    SettingsIconToggleRow(
                                        title = stringResource(R.string.download_wifi_only),
                                        checked = uiState.wifiOnlyDownloads,
                                        onCheckedChange = onToggleWifiOnlyDownloads,
                                        icon = Icons.Filled.Wifi,
                                        iconTint = Color(0xFF0284C7),
                                        modifier = Modifier.testTag("toggle_wifi_only_downloads")
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = "Download Storage Location",
                                            tint = appTheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Download Folder",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = appTheme.onSurface
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = uiState.downloadLocationLabel,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = appTheme.primary,
                                        modifier = Modifier.testTag("settings_download_location_text")
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = resolvedLocationDisplay,
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        DownloadFolderPreset.entries.forEach { preset ->
                                            val selected = !isCustomFolder && uiState.downloadDirectoryType == preset.directoryType
                                            FilterChip(
                                                selected = selected,
                                                onClick = { onSelectDownloadPresetLocation(preset) },
                                                label = {
                                                    Text(
                                                        text = preset.label,
                                                        fontSize = 12.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (selected) Icons.Filled.Check else Icons.Filled.FolderOpen,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = appTheme.primary.copy(alpha = 0.14f),
                                                    selectedLabelColor = appTheme.primary,
                                                    selectedLeadingIconColor = appTheme.primary
                                                ),
                                                modifier = Modifier.testTag("settings_download_preset_${preset.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onChooseCustomDownloadFolder,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("settings_choose_download_folder_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.CreateNewFolder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Choose Folder", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        if (!isDefaultBrowson) {
                                            OutlinedButton(
                                                onClick = onResetDefaultDownloadFolder,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.testTag("settings_reset_download_folder_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.RestartAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Default", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Downloads",
                                    icon = Icons.Filled.Download,
                                    iconTint = Color(0xFF2563EB)
                                ) {
                                    Text("Saved Downloads: ${uiState.downloadItems.size}", fontSize = 13.sp, color = appTheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = onOpenDownloads,
                                        colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("settings_open_downloads_btn")
                                    ) {
                                        Text("Open Download Manager", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                onClearCompletedDownloads()
                                                Toast.makeText(context, "Completed downloads cleared", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = badgeBgColor, contentColor = appTheme.primary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Clear Completed", fontSize = 12.sp) }
                                        Button(
                                            onClick = {
                                                onClearAllDownloads()
                                                Toast.makeText(context, "All downloads cleared", Toast.LENGTH_SHORT).show()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBA1A1A), contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Clear All", fontSize = 12.sp) }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.ADS_BLOCKER -> {
                            adBlockerSettingsItems(
                                blockerState = blockerState,
                                onToggleAdBlocker = { enabled ->
                                    ContentBlockerEngine.setAdBlockerEnabled(enabled)
                                    onToggleAdBlock(enabled)
                                },
                                onSelectAdBlockerMode = { mode ->
                                    ContentBlockerEngine.setAdBlockerMode(mode)
                                    Toast.makeText(
                                        context,
                                        "Ads Blocker mode: ${mode.label} (${mode.subtitle})",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
                                onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
                                onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
                                onToggleAutoUpdate = { ContentBlockerEngine.setAutoUpdateFilters(it) },
                                onSyncFiltersNow = { ContentBlockerEngine.syncFilterLists(forceRefresh = true) },
                                onResetCounters = onResetPrivacyStats,
                                cardBgColor = appTheme.cardBg,
                                cardBorderColor = appTheme.cardBorder,
                                badgeBgColor = badgeBgColor,
                                accentTint = appTheme.primary,
                                primaryTextColor = appTheme.onSurface,
                                secondaryTextColor = appTheme.onSurfaceVariant,
                                onToggleUseAllFilterLists = { ContentBlockerEngine.setUseAllFilterLists(it) },
                                onImportCustomFilterList = { uri, category ->
                                    coroutineScope.launch {
                                        val result = withContext(Dispatchers.IO) {
                                            ContentBlockerEngine.importCustomFilterList(context, uri, category)
                                        }
                                        result
                                            .onSuccess { added ->
                                                Toast.makeText(
                                                    context,
                                                    "Imported ${added.name}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    err.message ?: "Failed to import filter list",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                    }
                                },
                                onToggleCustomFilterList = { id, enabled ->
                                    ContentBlockerEngine.setCustomFilterListEnabled(id, enabled)
                                },
                                onRemoveCustomFilterList = { id ->
                                    ContentBlockerEngine.removeCustomFilterList(id)
                                }
                            )
                        }

                        SettingsMenuPage.DNS -> {
                            dnsSettingsItems(
                                selectedProvider = uiState.dnsProvider,
                                customDnsServers = uiState.customDnsServers,
                                activeCustomDnsId = uiState.activeCustomDnsId,
                                dnsBlockedCount = uiState.dnsBlockedCount,
                                lastResolvedHost = uiState.lastResolvedHost,
                                lastResolvedIp = uiState.lastResolvedIp,
                                lastDnsLatencyMs = uiState.lastDnsLatencyMs,
                                onSelectProvider = onDnsProviderChange,
                                onSelectCustomDns = onSelectCustomDns,
                                onAddCustomDns = onAddCustomDns,
                                onRemoveCustomDns = onRemoveCustomDns,
                                cardBgColor = appTheme.cardBg,
                                cardBorderColor = appTheme.cardBorder,
                                badgeBgColor = badgeBgColor,
                                accentTint = appTheme.primary,
                                primaryTextColor = appTheme.onSurface,
                                secondaryTextColor = appTheme.onSurfaceVariant
                            )
                            item {
                                SettingsOptionCard(
                                    title = "Android System Private DNS",
                                    icon = Icons.Filled.Dns,
                                    iconTint = Color(0xFF0284C7)
                                ) {
                                    Text(
                                        text = "For full DoT system-wide DNS encryption across all WebView connections, you can also configure Private DNS in Android network settings.",
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_WIRELESS_SETTINGS)
                                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                )
                                            }.onFailure {
                                                Toast.makeText(context, "Open Settings > Network > Private DNS", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("settings_open_private_dns_btn")
                                    ) {
                                        Icon(Icons.Filled.Dns, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Android Private DNS Settings", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.PRIVACY_SECURITY -> {
                            item {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_app_security_card"),
                                    shape = RoundedCornerShape(16.dp),
                                    color = appTheme.cardBg,
                                    border = BorderStroke(1.dp, appTheme.cardBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SettingsIconBadge(
                                                icon = Icons.Filled.Security,
                                                tint = Color(0xFF4F46E5),
                                                size = 40.dp,
                                                iconSize = 21.dp,
                                                cornerRadius = 12.dp,
                                                contentDescription = "App Security"
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = "App Security (Lite)",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = appTheme.onSurface,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Switch(
                                                checked = uiState.appSecurityEnabled,
                                                onCheckedChange = onToggleAppSecurity,
                                                modifier = Modifier.testTag("toggle_app_security"),
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.White,
                                                    checkedTrackColor = appTheme.primary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Biometric & Device Locks") {
                                    SettingsIconToggleRow(
                                        title = "Lock Incognito Mode",
                                        checked = uiState.lockIncognito,
                                        onCheckedChange = onToggleLockIncognito,
                                        icon = Icons.Filled.VisibilityOff,
                                        iconTint = Color(0xFF7C3AED),
                                        modifier = Modifier.testTag("toggle_lock_incognito")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Lock Saved Login Passwords",
                                        checked = uiState.lockSavedLogins,
                                        onCheckedChange = onToggleLockSavedLogins,
                                        icon = Icons.Filled.Key,
                                        iconTint = Color(0xFFD97706),
                                        modifier = Modifier.testTag("toggle_lock_saved_logins")
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Web Protection & Cookies") {
                                    SettingsIconToggleRow(
                                        title = "Safe Browsing Protection",
                                        checked = uiState.safeBrowsingEnabled,
                                        onCheckedChange = onToggleSafeBrowsing,
                                        icon = Icons.Filled.GppGood,
                                        iconTint = Color(0xFF059669)
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "HTTPS-Only Mode",
                                        checked = uiState.httpsOnlyMode,
                                        onCheckedChange = onToggleHttpsOnly,
                                        icon = Icons.Filled.Lock,
                                        iconTint = Color(0xFF0284C7)
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Block Third-Party Cookies",
                                        checked = uiState.blockThirdPartyCookies,
                                        onCheckedChange = onToggleBlockThirdPartyCookies,
                                        icon = Icons.Filled.Block,
                                        iconTint = Color(0xFFE11D48)
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "JavaScript Enabled",
                                        checked = uiState.javaScriptEnabled,
                                        onCheckedChange = onToggleJavaScript,
                                        icon = Icons.Filled.Code,
                                        iconTint = Color(0xFF6366F1)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = {
                                            onClearBrowsingData()
                                            Toast.makeText(context, "History, cache, DNS cache & cookies cleared", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFBA1A1A), contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Clear Browsing Data & Cache Now", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Site Cookies & Storage",
                                    icon = Icons.Filled.Storage,
                                    iconTint = Color(0xFFF59E0B)
                                ) {
                                    Text(
                                        text = "Manage per-site cookies and local web storage saved while browsing.",
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (uiState.visitedDomains.isEmpty()) {
                                        Text(
                                            text = "No site storage recorded yet.",
                                            fontSize = 12.sp,
                                            color = appTheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("site_storage_empty_text")
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            uiState.visitedDomains.forEachIndexed { idx, domain ->
                                                if (idx > 0) HorizontalDivider(color = appTheme.cardBorder)
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = domain,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = appTheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    TextButton(
                                                        onClick = {
                                                            onClearSiteDataForDomain(domain)
                                                            Toast.makeText(context, "Cleared storage for $domain", Toast.LENGTH_SHORT).show()
                                                        },
                                                        modifier = Modifier.testTag("clear_site_storage_$domain")
                                                    ) {
                                                        Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.SAVED_LOGINS -> {
                            savedLoginsSettingsItems(
                                saveLoginDetailsEnabled = uiState.saveLoginDetailsEnabled,
                                keepWebsitesLoggedIn = uiState.keepWebsitesLoggedIn,
                                savedLogins = uiState.savedLogins,
                                neverSaveDomains = uiState.neverSaveDomains,
                                onToggleSaveLoginDetails = onToggleSaveLoginDetails,
                                onToggleKeepWebsitesLoggedIn = onToggleKeepWebsitesLoggedIn,
                                onDeleteLogin = onDeleteSavedLogin,
                                onClearAllLogins = onClearAllSavedLogins,
                                onClearNeverSaveDomains = onClearNeverSaveDomains,
                                cardBgColor = appTheme.cardBg,
                                cardBorderColor = appTheme.cardBorder,
                                badgeBgColor = badgeBgColor,
                                accentTint = appTheme.primary,
                                primaryTextColor = appTheme.onSurface,
                                secondaryTextColor = appTheme.onSurfaceVariant,
                                onRequireAuth = onRequireSavedLoginAuth,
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
                        }

                        SettingsMenuPage.BROWSER_CONTROLS -> {
                            item {
                                SettingsOptionCard(title = "Page & Viewing Controls") {
                                    SettingsIconToggleRow(
                                        title = "Desktop Site Mode",
                                        checked = uiState.desktopMode,
                                        onCheckedChange = onToggleDesktopMode,
                                        icon = Icons.Filled.Computer,
                                        iconTint = Color(0xFF2563EB)
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Fullscreen Web View",
                                        checked = uiState.isFullscreen,
                                        onCheckedChange = { onToggleFullscreen() },
                                        icon = Icons.Filled.Fullscreen,
                                        iconTint = Color(0xFF7C3AED)
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Gestures & Navigation") {
                                    SettingsIconToggleRow(
                                        title = "Pull-to-Refresh Webpages",
                                        checked = uiState.pullToRefreshEnabled,
                                        onCheckedChange = onTogglePullToRefresh,
                                        icon = Icons.Filled.Refresh,
                                        iconTint = Color(0xFF0D9488),
                                        modifier = Modifier.testTag("toggle_pull_to_refresh")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingsIconToggleRow(
                                        title = "Swipe Toolbar to Switch Tabs",
                                        checked = uiState.swipeToolbarToSwitchTabsEnabled,
                                        onCheckedChange = onToggleSwipeToolbarTabs,
                                        icon = Icons.Filled.SwapHoriz,
                                        iconTint = Color(0xFF0284C7),
                                        modifier = Modifier.testTag("toggle_swipe_toolbar_tabs")
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "External App Links",
                                    icon = Icons.Filled.Public,
                                    iconTint = Color(0xFF6366F1)
                                ) {
                                    Text(
                                        text = "Choose how links that open another installed Android app should behave.",
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ExternalAppLinkMode.entries.forEach { mode ->
                                            val selected = uiState.externalAppLinkMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.12f) else Color.Transparent,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onExternalAppLinkModeChange(mode) }
                                                    .testTag("external_app_mode_${mode.name.lowercase()}")
                                            ) {
                                                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp)) {
                                                    Text(
                                                        text = mode.label,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        color = appTheme.onSurface
                                                    )
                                                    Text(
                                                        text = mode.summary,
                                                        fontSize = 11.sp,
                                                        color = appTheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.WEBPAGE_ZOOM -> {
                            item {
                                SettingsOptionCard(
                                    title = "Webpage Zoom In / Out",
                                    icon = Icons.Filled.ZoomIn,
                                    iconTint = Color(0xFF0891B2)
                                ) {
                                    Text("Default Page Zoom", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Slider(
                                        value = uiState.webZoomPercent.coerceIn(70, 150).toFloat(),
                                        onValueChange = { raw ->
                                            onWebZoomChange(raw.roundToInt().coerceIn(70, 150))
                                        },
                                        valueRange = 70f..150f,
                                        modifier = Modifier.fillMaxWidth().testTag("settings_zoom_slider"),
                                        colors = SliderDefaults.colors(
                                            thumbColor = appTheme.primary,
                                            activeTrackColor = appTheme.primary,
                                            inactiveTrackColor = appTheme.primary.copy(alpha = 0.2f)
                                        )
                                    )
                                    if (uiState.webZoomPercent != 100) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Surface(
                                                onClick = { onWebZoomChange(100) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.testTag("settings_zoom_reset_btn")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.zoom_reset), tint = appTheme.primary, modifier = Modifier.size(16.dp))
                                                    Text(stringResource(R.string.zoom_reset), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Live Preview",
                                    icon = Icons.Filled.Visibility,
                                    iconTint = Color(0xFF7C3AED)
                                ) {
                                    val previewScale = (uiState.webZoomPercent.coerceIn(70, 150) / 100f).coerceIn(0.70f, 1.50f)
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = appTheme.background,
                                        border = BorderStroke(1.dp, appTheme.cardBorder),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Article Headline",
                                                fontSize = (14f * previewScale).coerceIn(9f, 24f).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = appTheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "Webpage content, cards, and media scale smoothly.",
                                                fontSize = (11.5f * previewScale).coerceIn(8f, 20f).sp,
                                                color = appTheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(title = "Pinch & Gesture Zoom") {
                                    SettingsIconToggleRow(
                                        title = stringResource(R.string.zoom_pinch_title),
                                        checked = uiState.pinchToZoomEnabled,
                                        onCheckedChange = onTogglePinchToZoom,
                                        icon = Icons.Filled.ZoomIn,
                                        iconTint = Color(0xFF10B981),
                                        modifier = Modifier.testTag("toggle_pinch_to_zoom")
                                    )
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Text-Only Scaling",
                                    icon = Icons.Filled.TextFields,
                                    iconTint = Color(0xFFF59E0B)
                                ) {
                                    Text("Text Font Size", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = appTheme.onSurface)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Slider(
                                        value = uiState.textZoomPercent.coerceIn(70, 150).toFloat(),
                                        onValueChange = { raw ->
                                            onTextZoomChange(raw.roundToInt().coerceIn(70, 150))
                                        },
                                        valueRange = 70f..150f,
                                        modifier = Modifier.fillMaxWidth().testTag("settings_text_zoom_slider"),
                                        colors = SliderDefaults.colors(
                                            thumbColor = appTheme.primary,
                                            activeTrackColor = appTheme.primary,
                                            inactiveTrackColor = appTheme.primary.copy(alpha = 0.2f)
                                        )
                                    )
                                    if (uiState.textZoomPercent != 100) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            Surface(
                                                onClick = { onTextZoomChange(100) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier.testTag("settings_text_zoom_reset_btn")
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Icon(Icons.Filled.RestartAlt, contentDescription = stringResource(R.string.zoom_reset), tint = appTheme.primary, modifier = Modifier.size(16.dp))
                                                    Text(stringResource(R.string.zoom_reset), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.DEVELOPER_ABOUT -> {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                                    elevation = CardDefaults.cardElevation(defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.dp),
                                    border = BorderStroke(1.dp, appTheme.cardBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        SettingsIconBadge(
                                            icon = Icons.Filled.Person,
                                            tint = appTheme.primary,
                                            size = 64.dp,
                                            iconSize = 34.dp,
                                            cornerRadius = 20.dp
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text("Vilson Sonkar", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = appTheme.onSurface)
                                        Text("Lead Android Developer & Creator", fontSize = 13.sp, color = appTheme.primary, fontWeight = FontWeight.Medium)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Browson Native Web Browser v${BuildConfig.VERSION_NAME}",
                                            fontSize = 12.sp,
                                            color = appTheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Backup & Restore",
                                    icon = Icons.Filled.Upload,
                                    iconTint = Color(0xFF2563EB)
                                ) {
                                    Text(
                                        text = "Export or import your bookmarks, speed dials, custom DNS, custom search engines, site shields, and settings as JSON. Saved passwords stay excluded for security.",
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = onExportBackup,
                                            colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).testTag("settings_export_backup_btn")
                                        ) {
                                            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Export JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = onImportBackup,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).testTag("settings_import_backup_btn")
                                        ) {
                                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Import JSON", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                            item {
                                SettingsOptionCard(
                                    title = "Maintenance",
                                    icon = Icons.Filled.RestartAlt,
                                    iconTint = Color(0xFFE53935)
                                ) {
                                    Button(
                                        onClick = {
                                            onResetAllSettings()
                                            Toast.makeText(context, "All settings restored to defaults", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935).copy(alpha = 0.12f), contentColor = Color(0xFFE53935)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Reset All Settings to Defaults", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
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
                            "Enter a passphrase (minimum 4 characters) to AES-GCM encrypt your exported passwords."
                        } else {
                            "Enter the passphrase used when exporting your encrypted logins file."
                        },
                        fontSize = 13.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = encryptedLoginPassphrase,
                        onValueChange = { encryptedLoginPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth().testTag("encrypted_logins_passphrase_input")
                    )
                }
            },
            confirmButton = {
                TextButton(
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
                TextButton(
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
}

// Helper composables live in SettingsDesignComponents.kt

@Composable
private fun ToolCustomizationBox(
    title: String,
    subtitle: String,
    toolIds: List<String>,
    isTopBox: Boolean,
    onAction: (String) -> Unit,
    tagPrefix: String,
    boxTag: String,
    onReset: (() -> Unit)? = null,
    resetTag: String = "",
    onReorder: ((Int, Int) -> Unit)? = null,
    emptyMessage: String = "No tools configured."
) {
    val appTheme = LocalAppTheme.current
    val itemCardBg = if (appTheme.isDark || appTheme.isAmoled) Color(0xFF233027) else Color(0xFFEAF4EE)
    Card(
        modifier = Modifier.fillMaxWidth().testTag(boxTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        elevation = CardDefaults.cardElevation(defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.dp),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    SettingsIconBadge(
                        icon = if (isTopBox) Icons.Filled.Apps else Icons.Filled.Add,
                        tint = if (isTopBox) appTheme.primary else Color(0xFF0D9488),
                        size = 36.dp,
                        iconSize = 19.dp,
                        cornerRadius = 11.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = appTheme.onSurface)
                        Text(subtitle, fontSize = 11.sp, color = if (isTopBox) appTheme.primary else Color(0xFF2E7D32))
                    }
                }
                if (onReset != null) {
                    Button(
                        onClick = onReset,
                        colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary.copy(alpha = 0.15f), contentColor = appTheme.primary),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(30.dp).testTag(resetTag)
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (toolIds.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                    Text(emptyMessage, fontSize = 12.sp, color = appTheme.onSurfaceVariant)
                }
            } else {
                ReorderableToolGrid(
                    toolIds = toolIds,
                    isTopBox = isTopBox,
                    badgeIcon = if (isTopBox) Icons.Filled.Remove else Icons.Filled.Add,
                    badgeColor = if (isTopBox) Color(0xFFE53935) else Color(0xFF2E7D32),
                    badgeContentDesc = if (isTopBox) "Remove tool" else "Add tool",
                    onBadgeClick = onAction,
                    onReorder = { from, to -> onReorder?.invoke(from, to) },
                    cardBgColor = itemCardBg,
                    primaryTextColor = appTheme.onSurface,
                    accentTint = appTheme.primary,
                    onCardClick = if (isTopBox) null else onAction,
                    enableDragReorder = isTopBox && onReorder != null,
                    tagPrefix = tagPrefix
                )
            }
        }
    }
}

@Composable
private fun ReorderableToolGrid(
    toolIds: List<String>,
    isTopBox: Boolean,
    badgeIcon: ImageVector,
    badgeColor: Color,
    badgeContentDesc: String,
    onBadgeClick: (String) -> Unit,
    onReorder: (fromIndex: Int, toIndex: Int) -> Unit,
    cardBgColor: Color,
    primaryTextColor: Color,
    accentTint: Color,
    onCardClick: ((String) -> Unit)? = null,
    enableDragReorder: Boolean = true,
    tagPrefix: String
) {
    var draggedToolId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var cellWidthPx by remember { mutableFloatStateOf(0f) }
    var cellHeightPx by remember { mutableFloatStateOf(0f) }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        toolIds.chunked(3).forEach { rowIds ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowIds.forEach { toolId ->
                    val tool = BrowserToolCatalog.getTool(toolId)
                    val isBeingDragged = draggedToolId == toolId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned {
                                if (it.size.width > 0) cellWidthPx = it.size.width.toFloat()
                                if (it.size.height > 0) cellHeightPx = it.size.height.toFloat()
                            }
                            .zIndex(if (isBeingDragged) 10f else 1f)
                            .graphicsLayer {
                                translationX = if (isBeingDragged) dragOffset.x else 0f
                                translationY = if (isBeingDragged) dragOffset.y else 0f
                                scaleX = if (isBeingDragged) 1.08f else 1f
                                scaleY = if (isBeingDragged) 1.08f else 1f
                                shadowElevation = if (isBeingDragged) 12f else 0f
                            }
                            .then(
                                if (enableDragReorder) {
                                    Modifier.pointerInput(toolIds) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { draggedToolId = toolId; dragOffset = Offset.Zero },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffset += dragAmount
                                                if (cellWidthPx > 0f && cellHeightPx > 0f) {
                                                    val cur = toolIds.indexOf(draggedToolId)
                                                    if (cur != -1) {
                                                        val curRow = cur / 3
                                                        val curCol = cur % 3
                                                        val colDelta = (dragOffset.x / cellWidthPx).roundToInt()
                                                        val rowDelta = (dragOffset.y / cellHeightPx).roundToInt()
                                                        if (colDelta != 0 || rowDelta != 0) {
                                                            val totalRows = (toolIds.size + 2) / 3
                                                            val targetIdx = ((curRow + rowDelta).coerceIn(0, totalRows - 1) * 3 + (curCol + colDelta).coerceIn(0, 2)).coerceIn(0, toolIds.size - 1)
                                                            if (targetIdx != cur) {
                                                                onReorder(cur, targetIdx)
                                                                dragOffset = Offset(dragOffset.x - ((targetIdx % 3) - curCol) * cellWidthPx, dragOffset.y - ((targetIdx / 3) - curRow) * cellHeightPx)
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onDragEnd = { draggedToolId = null; dragOffset = Offset.Zero },
                                            onDragCancel = { draggedToolId = null; dragOffset = Offset.Zero }
                                        )
                                    }
                                } else Modifier
                            )
                            .testTag("${tagPrefix}_${tool.id}")
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .border(if (isBeingDragged) 2.dp else 1.dp, if (isBeingDragged) Color(0xFF43A047) else accentTint.copy(alpha = 0.28f), RoundedCornerShape(14.dp))
                                .let { if (onCardClick != null) it.clickable { onCardClick(toolId) } else it },
                            color = if (isBeingDragged) accentTint.copy(alpha = 0.22f) else cardBgColor,
                            shape = RoundedCornerShape(14.dp),
                            tonalElevation = 0.dp,
                            shadowElevation = 0.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                SettingsIconBadge(
                                    icon = tool.icon,
                                    tint = accentTint,
                                    size = 38.dp,
                                    iconSize = 20.dp,
                                    cornerRadius = 11.dp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(tool.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = primaryTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                                .clickable { onBadgeClick(toolId) }
                                .testTag(if (isTopBox) "remove_badge_${tool.id}" else "add_badge_${tool.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(badgeIcon, contentDescription = badgeContentDesc, tint = Color.White, modifier = Modifier.size(15.dp))
                        }
                    }
                }
                repeat((3 - rowIds.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
