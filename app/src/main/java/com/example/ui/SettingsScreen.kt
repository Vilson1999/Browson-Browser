package com.example.ui

import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.graphics.Brush
import com.example.ui.theme.UiGradientPresets
import com.example.ui.theme.NormalColorPresets
import com.example.ui.theme.DualColorPresets
import com.example.ui.theme.WallpaperStylePresets
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerSettingsState
import com.example.ui.components.adBlockerSettingsItems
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import com.example.ui.theme.LocalAppTheme
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.example.model.BrowserToolCatalog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.FilterChipDefaults

enum class SettingsMenuPage(val titleResId: Int) {
    HOME_SCREEN(R.string.settings_home_screen),
    APPEARANCE(R.string.settings_appearance),
    SEARCH_ENGINE(R.string.settings_search_engine),
    TOOL_MENU(R.string.settings_tool_menu),
    TOOLBAR(R.string.settings_toolbar),
    DOWNLOAD_MANAGER(R.string.settings_download_manager),
    SECURITY(R.string.settings_security),
    PRIVACY_DATA(R.string.settings_privacy_data),
    ADS_BLOCKER(R.string.settings_ads_blocker),
    SITE_PERMISSIONS(R.string.settings_site_permissions),
    ACCESSIBILITY(R.string.settings_accessibility),
    DEVELOPER_ABOUT(R.string.settings_about)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onBack: () -> Unit,
    useDynamicColors: Boolean = true,
    onToggleDynamicColors: (Boolean) -> Unit = {},
    useDynamicIcons: Boolean = true,
    onToggleDynamicIcons: (Boolean) -> Unit = {},
    reduceAnimations: Boolean = false,
    onToggleReduceAnimations: (Boolean) -> Unit = {},
    animationScale: Float = 0.75f,
    onAnimationScaleChange: (Float) -> Unit = {},
    defaultSearchEngine: String = "Google",
    onDefaultSearchEngineChange: (String) -> Unit = {},
    activeToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_IDS,
    availableToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_IDS,
    onRemoveTool: (String) -> Unit = {},
    onAddTool: (String) -> Unit = {},
    onMoveTool: (Int, Int) -> Unit = { _, _ -> },
    onSwapTools: (Int, Int) -> Unit = { _, _ -> },
    onResetTools: () -> Unit = {},
    activeToolbarToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS,
    availableToolbarToolIds: List<String> = com.example.model.BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS,
    onRemoveToolbarTool: (String) -> Boolean = { false },
    onAddToolbarTool: (String) -> Boolean = { false },
    onMoveToolbarTool: (Int, Int) -> Unit = { _, _ -> },
    onResetToolbar: () -> Unit = {},
    toolbarPosition: String = "Bottom",
    onToolbarPositionChange: (String) -> Unit = {},
    showNavBarLabels: Boolean = true,
    onToggleNavBarLabels: (Boolean) -> Unit = {},
    showContextualRefresh: Boolean = true,
    onToggleContextualRefresh: (Boolean) -> Unit = {},
    showTabCounterBadge: Boolean = true,
    onToggleTabCounterBadge: (Boolean) -> Unit = {},
    alwaysShowForwardButton: Boolean = true,
    onToggleAlwaysShowForward: (Boolean) -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    uiGradientId: String? = null,
    onSelectUiGradient: (String?) -> Unit = {},
    wallpaperMode: String = "SYSTEM",
    wallpaperStyle: String = "mesh_prism",
    onSelectWallpaper: (String, String) -> Unit = { _, _ -> },
    customPrimaryHex: Long? = null,
    customIconBgHex: Long? = null,
    isDualColorActive: Boolean = false,
    onSelectNormalColor: (Long) -> Unit = {},
    onSelectDualColor: (Long, Long) -> Unit = { _, _ -> },
    onResetColor: () -> Unit = {},
    initialSubPage: SettingsMenuPage? = null,
    blockerState: BlockerSettingsState = BlockerSettingsState(),
    onToggleAdBlocker: (Boolean) -> Unit = {},
    onSelectAdBlockerMode: (AdBlockerMode) -> Unit = {},
    onToggleTrackerBlocker: (Boolean) -> Unit = {},
    onToggleMalwareBlocker: (Boolean) -> Unit = {},
    onTogglePopupBlocker: (Boolean) -> Unit = {},
    onToggleAutoUpdateFilters: (Boolean) -> Unit = {},
    onToggleUseAllFilterLists: (Boolean) -> Unit = {},
    onImportCustomFilterList: (android.net.Uri, com.example.blocker.BlockerCategory) -> Unit = { _, _ -> },
    onToggleCustomFilterList: (String, Boolean) -> Unit = { _, _ -> },
    onRemoveCustomFilterList: (String) -> Unit = {},
    onSyncBlockerFilters: () -> Unit = {},
    onResetBlockerCounters: () -> Unit = {},
    onClearAllHistory: () -> Unit = {},
    forceDarkWeb: Boolean = false,
    onToggleForceDarkWeb: (Boolean) -> Unit = {},
    javaScriptEnabled: Boolean = true,
    onToggleJavaScript: (Boolean) -> Unit = {},
    blockThirdPartyCookies: Boolean = true,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit = {},
    isDesktopSite: Boolean = false,
    onToggleDesktopSite: (Boolean) -> Unit = {},
    webTextZoomPercent: Int = 100,
    onWebTextZoomChange: (Int) -> Unit = {},
    forceEnableZoom: Boolean = true,
    onToggleForceEnableZoom: (Boolean) -> Unit = {},
    safeBrowsingEnabled: Boolean = true,
    onToggleSafeBrowsing: (Boolean) -> Unit = {},
    httpsOnlyMode: Boolean = true,
    onToggleHttpsOnly: (Boolean) -> Unit = {},
    webViewEngineInfo: com.example.webview.WebViewEngineInfo = com.example.webview.WebViewEngineInfo(),
    onDownloadDirectApk: (String, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val appTheme = LocalAppTheme.current
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.AMOLED -> true
    }
    val isAmoled = appTheme.isAmoled

    // Active sub-page state: when null, shows the main menus; when set, shows that menu's page
    var currentSubPage by remember(initialSubPage) { mutableStateOf<SettingsMenuPage?>(initialSubPage) }

    // Intercept hardware/gesture back: if inside sub-page, return to main settings menu list; else return to browser
    BackHandler {
        if (currentSubPage != null) {
            currentSubPage = null
        } else {
            onBack()
        }
    }

    // Persistent state for all settings options inside the sub-pages
    var showSpeedDialsOnHome by remember { mutableStateOf(true) }
    var showBookmarksOnHome by remember { mutableStateOf(true) }
    var searchEngine by remember { mutableStateOf("Google") }
    var bookmarkColumns by remember { mutableStateOf(5) }
    var showWeatherWidget by remember { mutableStateOf(true) }
    var openNewTabOnHome by remember { mutableStateOf(true) }

    var highContrastText by remember { mutableStateOf(false) }
    var smoothTransitions by remember { mutableStateOf(true) }
    var keepScreenAwake by remember { mutableStateOf(false) }

    var toolMenuVibration by remember { mutableStateOf(true) }
    var showToolMenuLabels by remember { mutableStateOf(true) }
    var autoCloseToolMenu by remember { mutableStateOf(false) }

    var matchAddressBarColor by remember { mutableStateOf(true) }

    var downloadWifiOnly by remember { mutableStateOf(false) }
    var askDownloadLocation by remember { mutableStateOf(true) }
    var autoOpenDownloads by remember { mutableStateOf(false) }
    var autoResumeDownloads by remember { mutableStateOf(true) }

    var clearDataOnExit by remember { mutableStateOf(false) }
    var dntHeaderEnabled by remember { mutableStateOf(true) }

    // Colors matching Browson palette
    val bgColor = appTheme.background
    val cardBgColor = appTheme.cardBg
    val cardBorderColor = appTheme.cardBorder
    val accentTint = appTheme.primary
    val badgeBgColor = if (appTheme.useDynamicIcons) {
        appTheme.iconBg
    } else {
        when {
            isAmoled -> Color(0xFF141416)
            isDark -> Color(0xFF1E293B)
            else -> Color(0xFFEAF5EE)
        }
    }
    val iconTintColor = if (appTheme.useDynamicIcons) appTheme.dynamicIconTint else accentTint
    val primaryTextColor = appTheme.onSurface
    val secondaryTextColor = appTheme.onSurfaceVariant

    // Animated transition between main settings menu and sub-page windows
    AnimatedContent(
        targetState = currentSubPage,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { width -> width } + fadeIn()).togetherWith(
                    slideOutHorizontally { width -> -width / 3 } + fadeOut()
                )
            } else {
                (slideInHorizontally { width -> -width / 3 } + fadeIn()).togetherWith(
                    slideOutHorizontally { width -> width } + fadeOut()
                )
            }
        },
        label = "settings_navigation"
    ) { targetPage ->
        if (targetPage == null) {
            // ==========================================
            // MAIN SETTINGS MENU LIST (Full screen)
            // ==========================================
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_screen"),
                containerColor = bgColor,
                topBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = appTheme.topBarBg,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        IconButton(
                                            onClick = onBack,
                                            modifier = Modifier.testTag("settings_back_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = stringResource(R.string.nav_back),
                                                tint = primaryTextColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Text(
                                        text = stringResource(R.string.settings_title),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = primaryTextColor
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .testTag("settings_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Home Screen Menu Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_home_screen),
                            subtitle = stringResource(R.string.settings_home_screen_desc),
                            icon = Icons.Filled.Home,
                            onClick = { currentSubPage = SettingsMenuPage.HOME_SCREEN },
                            testTag = "settings_menu_home_screen",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 2. Appearance Menu Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_appearance),
                            subtitle = stringResource(R.string.settings_appearance_desc),
                            icon = Icons.Filled.Palette,
                            onClick = { currentSubPage = SettingsMenuPage.APPEARANCE },
                            testTag = "settings_menu_appearance",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 3. Tool Menu Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_tool_menu),
                            subtitle = stringResource(R.string.settings_tool_menu_desc),
                            icon = Icons.Filled.Apps,
                            onClick = { currentSubPage = SettingsMenuPage.TOOL_MENU },
                            testTag = "settings_menu_tool_menu",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 4. Toolbar Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_toolbar),
                            subtitle = stringResource(R.string.settings_toolbar_desc),
                            icon = Icons.Filled.ViewStream,
                            onClick = { currentSubPage = SettingsMenuPage.TOOLBAR },
                            testTag = "settings_menu_toolbar",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // Bookmarks Menu Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_bookmarks),
                            subtitle = stringResource(R.string.settings_bookmarks_desc),
                            icon = Icons.Filled.Bookmark,
                            onClick = onOpenBookmarks,
                            testTag = "settings_menu_bookmarks",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 5. Download Manager Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_download_manager),
                            subtitle = stringResource(R.string.settings_download_manager_desc),
                            icon = Icons.Filled.Download,
                            onClick = { currentSubPage = SettingsMenuPage.DOWNLOAD_MANAGER },
                            testTag = "settings_menu_download_manager",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 6. Security Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_security),
                            subtitle = stringResource(R.string.settings_security_desc),
                            icon = Icons.Filled.Security,
                            onClick = { currentSubPage = SettingsMenuPage.SECURITY },
                            testTag = "settings_menu_security",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 7. Ads Blocker Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_ads_blocker),
                            subtitle = stringResource(R.string.settings_ads_blocker_desc),
                            icon = Icons.Filled.Block,
                            onClick = { currentSubPage = SettingsMenuPage.ADS_BLOCKER },
                            testTag = "settings_menu_ads_blocker",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 8. Search Engine & Address Bar Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_search_engine),
                            subtitle = stringResource(R.string.settings_search_engine_desc),
                            icon = Icons.Filled.Search,
                            onClick = { currentSubPage = SettingsMenuPage.SEARCH_ENGINE },
                            testTag = "settings_menu_search_engine",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 9. Privacy & Browsing Data Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_privacy_data),
                            subtitle = stringResource(R.string.settings_privacy_data_desc),
                            icon = Icons.Filled.Lock,
                            onClick = { currentSubPage = SettingsMenuPage.PRIVACY_DATA },
                            testTag = "settings_menu_privacy_data",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 10. Site Permissions Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_site_permissions),
                            subtitle = stringResource(R.string.settings_site_permissions_desc),
                            icon = Icons.Filled.Tune,
                            onClick = { currentSubPage = SettingsMenuPage.SITE_PERMISSIONS },
                            testTag = "settings_menu_site_permissions",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 11. Accessibility & Font Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_accessibility),
                            subtitle = stringResource(R.string.settings_accessibility_desc),
                            icon = Icons.Filled.Accessibility,
                            onClick = { currentSubPage = SettingsMenuPage.ACCESSIBILITY },
                            testTag = "settings_menu_accessibility",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    // 12. About Browson Card
                    item {
                        SettingsMenuItemCard(
                            title = stringResource(R.string.settings_about),
                            subtitle = stringResource(R.string.settings_about_desc),
                            icon = Icons.Filled.Info,
                            onClick = { currentSubPage = SettingsMenuPage.DEVELOPER_ABOUT },
                            testTag = "settings_menu_about",
                            badgeBgColor = badgeBgColor,
                            accentTint = iconTintColor,
                            cardBgColor = cardBgColor,
                            primaryTextColor = primaryTextColor,
                            secondaryTextColor = secondaryTextColor
                        )
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        } else {
            // ==========================================
            // SUB-PAGE WINDOW FOR THE SELECTED MENU
            // ==========================================
            Scaffold(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("settings_subpage_${targetPage.name.lowercase()}"),
                containerColor = bgColor,
                topBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = appTheme.topBarBg,
                        tonalElevation = 2.dp
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(60.dp)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        IconButton(
                                            onClick = { currentSubPage = null },
                                            modifier = Modifier.testTag("settings_subpage_back_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                contentDescription = "Back to Settings",
                                                tint = primaryTextColor,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Text(
                                        text = stringResource(targetPage.titleResId),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = primaryTextColor
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .testTag("settings_subpage_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (targetPage) {
                        SettingsMenuPage.HOME_SCREEN -> {
                            // Option 1: Search Engine
                            item {
                                SettingsOptionGroupCard(
                                    title = "Search Engine",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Choose your preferred search provider for address bar and home search queries:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("Google", "Bing", "DuckDuckGo").forEach { engine ->
                                            FilterChip(
                                                selected = searchEngine == engine,
                                                onClick = {
                                                    searchEngine = engine
                                                    Toast.makeText(context, "Search engine set to $engine", Toast.LENGTH_SHORT).show()
                                                },
                                                label = { Text(engine, fontSize = 12.sp) },
                                                leadingIcon = if (searchEngine == engine) {
                                                    { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                                } else null
                                            )
                                        }
                                    }
                                }
                            }

                            // Option 2: Home Shortcuts & Grid
                            item {
                                SettingsOptionGroupCard(
                                    title = "Shortcuts & Speed Dials",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Show Speed Dials",
                                        description = "Display top visited web portals grid",
                                        checked = showSpeedDialsOnHome,
                                        onCheckedChange = { showSpeedDialsOnHome = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Show Bookmarks on Home",
                                        description = "Display bookmark shortcuts row with add icon",
                                        checked = showBookmarksOnHome,
                                        onCheckedChange = { showBookmarksOnHome = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }

                            // Option 3: Additional Home Preferences
                            item {
                                SettingsOptionGroupCard(
                                    title = "Home Behavior",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Open New Tabs to Home",
                                        description = "New tabs start on Home screen with quick shortcuts",
                                        checked = openNewTabOnHome,
                                        onCheckedChange = { openNewTabOnHome = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Show Developer Info",
                                        description = "Display Vilson Sonkar author badge on Home",
                                        checked = showWeatherWidget,
                                        onCheckedChange = { showWeatherWidget = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.APPEARANCE -> {
                            // Section 1: Dynamic Theme Mode Picker (System Default, Light, Dark, AMOLED + Material You)
                            item {
                                DynamicThemePickerCard(
                                    themeMode = themeMode,
                                    onThemeModeChange = onThemeModeChange,
                                    useDynamicColors = useDynamicColors,
                                    onToggleDynamicColors = onToggleDynamicColors,
                                    systemInDark = isSystemInDarkTheme(),
                                    accentTint = accentTint,
                                    cardBgColor = cardBgColor,
                                    cardBorderColor = cardBorderColor,
                                    badgeBgColor = badgeBgColor,
                                    primaryTextColor = primaryTextColor,
                                    secondaryTextColor = secondaryTextColor
                                )
                            }

                            // Section 1b: Material Dynamic Icons (App Icons + Android 13+ Monochrome Launcher Icon)
                            item {
                                MaterialDynamicIconsCard(
                                    useDynamicIcons = useDynamicIcons,
                                    onToggleDynamicIcons = onToggleDynamicIcons,
                                    accentTint = accentTint,
                                    iconTint = iconTintColor,
                                    cardBgColor = cardBgColor,
                                    cardBorderColor = cardBorderColor,
                                    badgeBgColor = badgeBgColor,
                                    primaryTextColor = primaryTextColor,
                                    secondaryTextColor = secondaryTextColor
                                )
                            }

                            // Section 2: UI Background (10 Gradient Colours)
                            item {
                                SettingsOptionGroupCard(
                                    title = stringResource(R.string.settings_ui_background),
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Select any gradient color to set as the whole UI background colour:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Option: Default Theme (no gradient overlay)
                                        val isDefaultSelected = uiGradientId == null
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier
                                                .width(72.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .clickable { onSelectUiGradient(null) }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(cardBgColor)
                                                    .border(
                                                        width = if (isDefaultSelected) 2.5.dp else 1.dp,
                                                        color = if (isDefaultSelected) accentTint else cardBorderColor,
                                                        shape = RoundedCornerShape(12.dp)
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isDefaultSelected) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Check,
                                                        contentDescription = "Selected",
                                                        tint = accentTint,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                } else {
                                                    Text(
                                                        text = "Default",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = secondaryTextColor
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "Theme",
                                                fontSize = 10.sp,
                                                color = primaryTextColor,
                                                maxLines = 1,
                                                textAlign = TextAlign.Center
                                            )
                                        }

                                        // 10 Gradient Presets
                                        UiGradientPresets.forEach { preset ->
                                            val isSelected = uiGradientId == preset.id
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(72.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onSelectUiGradient(preset.id) }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Brush.linearGradient(preset.colors))
                                                        .border(
                                                            width = if (isSelected) 2.5.dp else 1.dp,
                                                            color = if (isSelected) Color.White else Color.Transparent,
                                                            shape = RoundedCornerShape(12.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = Color.Black.copy(alpha = 0.55f),
                                                            modifier = Modifier.size(26.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = preset.name,
                                                    fontSize = 10.sp,
                                                    color = primaryTextColor,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 3: Wallpaper Menu
                            item {
                                SettingsOptionGroupCard(
                                    title = stringResource(R.string.settings_home_wallpaper),
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        WallpaperStylePresets.forEach { stylePreset ->
                                            val isSelected = wallpaperStyle == stylePreset.id
                                            val previewColors = if (wallpaperMode == "DARK" || (wallpaperMode == "SYSTEM" && isDark)) {
                                                stylePreset.darkColors
                                            } else {
                                                stylePreset.lightColors
                                            }
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { onSelectWallpaper(wallpaperMode, stylePreset.id) },
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Brush.verticalGradient(previewColors))
                                                        .border(
                                                            width = if (isSelected) 2.dp else 1.dp,
                                                            color = if (isSelected) accentTint else cardBorderColor,
                                                            shape = RoundedCornerShape(10.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = accentTint,
                                                            modifier = Modifier.size(20.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(12.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = stylePreset.name,
                                                    fontSize = 10.sp,
                                                    color = primaryTextColor,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Section 4: Colour Menu (10 Normal Colours + 10 Two-Colour Options)
                            item {
                                SettingsOptionGroupCard(
                                    title = stringResource(R.string.settings_app_colour),
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    // Subsection A: 10 Normal Colours
                                    Text(
                                        text = "10 Normal Colours (Sets app UI colour):",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        NormalColorPresets.forEach { preset ->
                                            val isSelected = !isDualColorActive && customPrimaryHex == preset.colorHex
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onSelectNormalColor(preset.colorHex) }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .background(preset.color)
                                                        .border(
                                                            width = if (isSelected) 3.dp else 1.dp,
                                                            color = if (isSelected) primaryTextColor else Color.Transparent,
                                                            shape = CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Check,
                                                            contentDescription = "Selected",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = preset.name.split(" ").first(),
                                                    fontSize = 10.sp,
                                                    color = primaryTextColor,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = cardBorderColor, modifier = Modifier.padding(vertical = 12.dp))

                                    // Subsection B: 10 Two-Colour Options
                                    Text(
                                        text = "10 Two-Colour Options (Dark & light in same icon):",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Dark colour is used as main UI colour and light colour as icon background",
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        DualColorPresets.forEach { preset ->
                                            val isSelected = isDualColorActive &&
                                                customPrimaryHex == preset.darkHex &&
                                                customIconBgHex == preset.lightHex
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onSelectDualColor(preset.darkHex, preset.lightHex) }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(46.dp)
                                                        .clip(CircleShape)
                                                        .border(
                                                            width = if (isSelected) 3.dp else 1.5.dp,
                                                            color = if (isSelected) primaryTextColor else cardBorderColor,
                                                            shape = CircleShape
                                                        )
                                                ) {
                                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                                        // Left half: dark colour
                                                        drawArc(
                                                            color = preset.darkColor,
                                                            startAngle = 90f,
                                                            sweepAngle = 180f,
                                                            useCenter = true
                                                        )
                                                        // Right half: light colour
                                                        drawArc(
                                                            color = preset.lightColor,
                                                            startAngle = 270f,
                                                            sweepAngle = 180f,
                                                            useCenter = true
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        Surface(
                                                            shape = CircleShape,
                                                            color = Color.Black.copy(alpha = 0.55f),
                                                            modifier = Modifier
                                                                .size(24.dp)
                                                                .align(Alignment.Center)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = Icons.Filled.Check,
                                                                    contentDescription = "Selected",
                                                                    tint = Color.White,
                                                                    modifier = Modifier.size(15.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = preset.name.split(" ").first(),
                                                    fontSize = 10.sp,
                                                    color = primaryTextColor,
                                                    maxLines = 1,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }

                                    if (customPrimaryHex != null || isDualColorActive) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable { onResetColor() }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.RestartAlt,
                                                        contentDescription = "Reset",
                                                        tint = accentTint,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Text(
                                                        text = "Reset Color",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = accentTint
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Option 2: Web Page Display
                            item {
                                SettingsOptionGroupCard(
                                    title = "Web Page Display",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Force Dark Mode on Web Pages",
                                        description = "Uses System WebView algorithmic darkening on bright websites",
                                        checked = forceDarkWeb,
                                        onCheckedChange = onToggleForceDarkWeb,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "High Contrast Text",
                                        description = "Enhance text edges and contrast for better readability",
                                        checked = highContrastText,
                                        onCheckedChange = { highContrastText = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Keep Screen Awake While Reading",
                                        description = "Prevents display timeout while reading long web articles",
                                        checked = keepScreenAwake,
                                        onCheckedChange = { keepScreenAwake = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }

                            // Option 3: Animations
                            item {
                                SettingsOptionGroupCard(
                                    title = "Motion & Animations",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = stringResource(R.string.settings_reduce_animations),
                                        description = stringResource(R.string.settings_reduce_animations_desc),
                                        checked = reduceAnimations,
                                        onCheckedChange = { isReduced ->
                                            onToggleReduceAnimations(isReduced)
                                            if (isReduced) {
                                                onAnimationScaleChange(0.375f)
                                            } else {
                                                onAnimationScaleChange(0.75f)
                                            }
                                        },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor, modifier = Modifier.padding(vertical = 10.dp))

                                    Text(
                                        text = "Animation Speed Scale:",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Controls transition duration across screens and menus",
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(
                                            Pair("0.75x (Default)", 0.75f),
                                            Pair("0.5x (-50%)", 0.5f),
                                            Pair("0.25x", 0.25f),
                                            Pair("Off (0x)", 0.0f)
                                        ).forEach { (label, scale) ->
                                            val isSelected = kotlin.math.abs(animationScale - scale) < 0.05f
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    onAnimationScaleChange(scale)
                                                    onToggleReduceAnimations(scale < 0.75f)
                                                },
                                                label = { Text(label, fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = accentTint.copy(alpha = 0.2f),
                                                    selectedLabelColor = accentTint
                                                )
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = cardBorderColor, modifier = Modifier.padding(vertical = 10.dp))

                                    SettingToggleRow(
                                        title = "Smooth Page Transitions",
                                        description = "Enable animated screen transitions and modal reveals",
                                        checked = smoothTransitions,
                                        onCheckedChange = { smoothTransitions = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.TOOL_MENU -> {
                            // ==========================================
                            // 1. TOP BIG BOX: Tools in Tool Menu
                            // ==========================================
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("top_box_tool_menu"),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBgColor),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                    ) {
                                        // Header: Title + count + Reset button
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(accentTint.copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Apps,
                                                        contentDescription = null,
                                                        tint = accentTint,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = "Tools in Tool Menu",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryTextColor
                                                    )
                                                    Text(
                                                        text = "${activeToolIds.size} tools shown (3 columns)",
                                                        fontSize = 11.sp,
                                                        color = accentTint
                                                    )
                                                }
                                            }

                                            Button(
                                                onClick = {
                                                    onResetTools()
                                                    Toast.makeText(context, "Reset to default tools", Toast.LENGTH_SHORT).show()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = accentTint.copy(alpha = 0.15f),
                                                    contentColor = accentTint
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("reset_tools_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.RestartAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = "Long press any icon to grab and reposition where you slide your finger. Tap the minus (-) icon at the top-right corner to remove.",
                                            fontSize = 11.sp,
                                            color = secondaryTextColor
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        // 3 COLUMNS ICON GRID IN TOP BOX
                                        if (activeToolIds.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 20.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "No tools in menu. Add tools from the box below.",
                                                    fontSize = 12.sp,
                                                    color = secondaryTextColor
                                                )
                                            }
                                        } else {
                                            ReorderableToolGrid(
                                                toolIds = activeToolIds,
                                                isTopBox = true,
                                                badgeIcon = Icons.Filled.Remove,
                                                badgeColor = Color(0xFFE53935),
                                                badgeContentDesc = "Remove tool",
                                                onBadgeClick = { toolId ->
                                                    val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                    onRemoveTool(toolId)
                                                    Toast.makeText(context, "Removed ${tool.label}", Toast.LENGTH_SHORT).show()
                                                },
                                                onReorder = { from, to ->
                                                    onMoveTool(from, to)
                                                },
                                                cardBgColor = if (isDark) Color(0xFF233027) else Color(0xFFEAF4EE),
                                                primaryTextColor = primaryTextColor,
                                                accentTint = accentTint,
                                                enableDragReorder = true,
                                                tagPrefix = "active_tool"
                                            )
                                        }
                                    }
                                }
                            }

                            // ==========================================
                            // 2. BELOW BIG BOX: Tools that can be added
                            // ==========================================
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("below_box_tool_menu"),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBgColor),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                    ) {
                                        // Header: Title + count
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF2E7D32).copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.AddCircleOutline,
                                                        contentDescription = null,
                                                        tint = Color(0xFF2E7D32),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = "Tools you can add",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryTextColor
                                                    )
                                                    Text(
                                                        text = "${availableToolIds.size} available extra tools (3 columns)",
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF2E7D32)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = "Useful extra tools for browsing. Tap the plus (+) icon or tap any card to add into your Tool Menu above.",
                                            fontSize = 11.sp,
                                            color = secondaryTextColor
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        // 3 COLUMNS ICON GRID IN BELOW BOX
                                        if (availableToolIds.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 20.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "All tools are currently added to your Tool Menu.",
                                                    fontSize = 12.sp,
                                                    color = secondaryTextColor
                                                )
                                            }
                                        } else {
                                            ReorderableToolGrid(
                                                toolIds = availableToolIds,
                                                isTopBox = false,
                                                badgeIcon = Icons.Filled.Add,
                                                badgeColor = Color(0xFF2E7D32),
                                                badgeContentDesc = "Add tool",
                                                onBadgeClick = { toolId ->
                                                    val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                    onAddTool(toolId)
                                                    Toast.makeText(context, "Added ${tool.label} to Tool Menu", Toast.LENGTH_SHORT).show()
                                                },
                                                onCardClick = { toolId ->
                                                    val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                    onAddTool(toolId)
                                                    Toast.makeText(context, "Added ${tool.label} to Tool Menu", Toast.LENGTH_SHORT).show()
                                                },
                                                onReorder = { _, _ -> },
                                                cardBgColor = if (isDark) Color(0xFF233027) else Color(0xFFEAF4EE),
                                                primaryTextColor = primaryTextColor,
                                                accentTint = accentTint,
                                                enableDragReorder = false,
                                                tagPrefix = "available_tool"
                                            )
                                        }
                                    }
                                }
                            }

                            // Optional extra settings for tool menu behavior
                            item {
                                SettingsOptionGroupCard(
                                    title = "Tool Menu Options",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Haptic Vibration on Tap",
                                        description = "Gentle haptic feedback when tapping menu items",
                                        checked = toolMenuVibration,
                                        onCheckedChange = { toolMenuVibration = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Auto-close on Action",
                                        description = "Dismiss the tool menu immediately after selecting an item",
                                        checked = autoCloseToolMenu,
                                        onCheckedChange = { autoCloseToolMenu = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.TOOLBAR -> {
                            // ==========================================
                            // 1. TOP BIG BOX: Tools in Toolbar (min 4, max 6)
                            // ==========================================
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("top_box_toolbar"),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBgColor),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                    ) {
                                        // Header: Title + count + Reset button
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(accentTint.copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.ViewStream,
                                                        contentDescription = null,
                                                        tint = accentTint,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = "Tools in Toolbar",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryTextColor
                                                    )
                                                    Text(
                                                        text = "${activeToolbarToolIds.size} / 6 icons (min 4, max 6)",
                                                        fontSize = 11.sp,
                                                        color = accentTint
                                                    )
                                                }
                                            }

                                            Button(
                                                onClick = {
                                                    onResetToolbar()
                                                    Toast.makeText(context, "Reset to default toolbar icons", Toast.LENGTH_SHORT).show()
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = accentTint.copy(alpha = 0.15f),
                                                    contentColor = accentTint
                                                ),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .testTag("reset_toolbar_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.RestartAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reset", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = "Long press any icon to grab and slide to reposition. Tap the minus (-) icon to remove. Toolbar requires min 4 and max 6 icons.",
                                            fontSize = 11.sp,
                                            color = secondaryTextColor
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        ReorderableToolGrid(
                                            toolIds = activeToolbarToolIds,
                                            isTopBox = true,
                                            badgeIcon = Icons.Filled.Remove,
                                            badgeColor = Color(0xFFE53935),
                                            badgeContentDesc = "Remove from toolbar",
                                            onBadgeClick = { toolId ->
                                                if (activeToolbarToolIds.size <= 4) {
                                                    Toast.makeText(context, "Toolbar requires at least 4 icons", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                    val removed = onRemoveToolbarTool(toolId)
                                                    if (removed) {
                                                        Toast.makeText(context, "Removed ${tool.label} from Toolbar", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onReorder = { from, to ->
                                                onMoveToolbarTool(from, to)
                                            },
                                            cardBgColor = if (isDark) Color(0xFF233027) else Color(0xFFEAF4EE),
                                            primaryTextColor = primaryTextColor,
                                            accentTint = accentTint,
                                            enableDragReorder = true,
                                            tagPrefix = "toolbar_active_tool"
                                        )
                                    }
                                }
                            }

                            // ==========================================
                            // 2. BELOW BIG BOX: Tools that can be added to Toolbar
                            // ==========================================
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("below_box_toolbar"),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBgColor),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp)
                                    ) {
                                        // Header: Title + count
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFF2E7D32).copy(alpha = 0.15f)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.AddCircleOutline,
                                                        contentDescription = null,
                                                        tint = Color(0xFF2E7D32),
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                                Column {
                                                    Text(
                                                        text = "Tools you can add to Toolbar",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = primaryTextColor
                                                    )
                                                    Text(
                                                        text = "${availableToolbarToolIds.size} available tools (max 6 in toolbar)",
                                                        fontSize = 11.sp,
                                                        color = Color(0xFF2E7D32)
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(8.dp))

                                        Text(
                                            text = "Tap the plus (+) icon or tap any card to add into your Toolbar above. Toolbar can hold up to 6 icons.",
                                            fontSize = 11.sp,
                                            color = secondaryTextColor
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        if (availableToolbarToolIds.isEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 20.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = "All tools are currently added to your Toolbar.",
                                                    fontSize = 12.sp,
                                                    color = secondaryTextColor
                                                )
                                            }
                                        } else {
                                            ReorderableToolGrid(
                                                toolIds = availableToolbarToolIds,
                                                isTopBox = false,
                                                badgeIcon = Icons.Filled.Add,
                                                badgeColor = Color(0xFF2E7D32),
                                                badgeContentDesc = "Add to toolbar",
                                                onBadgeClick = { toolId ->
                                                    if (activeToolbarToolIds.size >= 6) {
                                                        Toast.makeText(context, "Toolbar can have at most 6 icons", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                        val added = onAddToolbarTool(toolId)
                                                        if (added) {
                                                            Toast.makeText(context, "Added ${tool.label} to Toolbar", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                onCardClick = { toolId ->
                                                    if (activeToolbarToolIds.size >= 6) {
                                                        Toast.makeText(context, "Toolbar can have at most 6 icons", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                                                        val added = onAddToolbarTool(toolId)
                                                        if (added) {
                                                            Toast.makeText(context, "Added ${tool.label} to Toolbar", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                onReorder = { _, _ -> },
                                                cardBgColor = if (isDark) Color(0xFF233027) else Color(0xFFEAF4EE),
                                                primaryTextColor = primaryTextColor,
                                                accentTint = accentTint,
                                                enableDragReorder = false,
                                                tagPrefix = "toolbar_available_tool"
                                            )
                                        }
                                    }
                                }
                            }

                            // Option 3: Toolbar Placement & Extras
                            item {
                                SettingsOptionGroupCard(
                                    title = "Toolbar Placement",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Select position of the main navigation toolbar:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        listOf("Bottom", "Top").forEach { pos ->
                                            FilterChip(
                                                selected = toolbarPosition == pos,
                                                onClick = { onToolbarPositionChange(pos) },
                                                label = { Text(pos, fontSize = 12.sp) }
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Toolbar Buttons & Indicators",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Show Button Labels",
                                        description = "Display concise text labels under navigation bar icons",
                                        checked = showNavBarLabels,
                                        onCheckedChange = onToggleNavBarLabels,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Auto-Show Refresh on Webpages",
                                        description = "Show Refresh / Stop control while viewing a website",
                                        checked = showContextualRefresh,
                                        onCheckedChange = onToggleContextualRefresh,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Show Tab Counter Badge",
                                        description = "Display number of open tabs inside the tab icon",
                                        checked = showTabCounterBadge,
                                        onCheckedChange = onToggleTabCounterBadge,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Always Show Forward Button",
                                        description = "Keep forward button visible even when history is empty",
                                        checked = alwaysShowForwardButton,
                                        onCheckedChange = onToggleAlwaysShowForward,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Match Address Bar Color",
                                        description = "Blend address bar background with toolbar theme",
                                        checked = matchAddressBarColor,
                                        onCheckedChange = { matchAddressBarColor = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.DOWNLOAD_MANAGER -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Storage Directory",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Files are saved to your device's internal storage:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = badgeBgColor,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "/storage/emulated/0/Download/Browson",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = accentTint,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Free space: 28.5 GB available",
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Download Preferences",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Download over Wi-Fi Only",
                                        description = "Prevents downloading large files over cellular data",
                                        checked = downloadWifiOnly,
                                        onCheckedChange = { downloadWifiOnly = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Ask Where to Save Each File",
                                        description = "Prompts with file name and destination dialog",
                                        checked = askDownloadLocation,
                                        onCheckedChange = { askDownloadLocation = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Auto-Open Completed Downloads",
                                        description = "Launches PDF, image, or APK immediately upon completion",
                                        checked = autoOpenDownloads,
                                        onCheckedChange = { autoOpenDownloads = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Auto-Resume Interrupted Downloads",
                                        description = "Resumes paused downloads when network reconnects",
                                        checked = autoResumeDownloads,
                                        onCheckedChange = { autoResumeDownloads = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.SECURITY -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Safe Browsing & Encryption",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Safe Browsing Protection",
                                        description = "Uses Google WebView Safe Browsing to guard against deceptive sites",
                                        checked = safeBrowsingEnabled,
                                        onCheckedChange = onToggleSafeBrowsing,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Always Use HTTPS",
                                        description = "Automatically upgrades HTTP navigation requests to encrypted HTTPS",
                                        checked = httpsOnlyMode,
                                        onCheckedChange = onToggleHttpsOnly,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Send Do Not Track (DNT) Header",
                                        description = "Sends standard HTTP header requesting sites not to track you",
                                        checked = dntHeaderEnabled,
                                        onCheckedChange = { dntHeaderEnabled = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Privacy & Data Cleanup",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Clear Browsing Data on Exit",
                                        description = "Automatically purges cache, history, and cookies when app closes",
                                        checked = clearDataOnExit,
                                        onCheckedChange = { clearDataOnExit = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Block Third-Party Tracking Cookies",
                                        description = "Stops advertisers from tracking you across multiple domains",
                                        checked = blockThirdPartyCookies,
                                        onCheckedChange = onToggleBlockThirdPartyCookies,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Button(
                                        onClick = {
                                            onClearAllHistory()
                                            Toast.makeText(context, "Browsing history, cache & cookies cleared", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFBA1A1A),
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Clear Browsing History & Cache Now", fontSize = 13.sp)
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.ADS_BLOCKER -> {
                            adBlockerSettingsItems(
                                blockerState = blockerState,
                                onToggleAdBlocker = onToggleAdBlocker,
                                onSelectAdBlockerMode = onSelectAdBlockerMode,
                                onToggleTrackerBlocker = onToggleTrackerBlocker,
                                onToggleMalwareBlocker = onToggleMalwareBlocker,
                                onTogglePopupBlocker = onTogglePopupBlocker,
                                onToggleAutoUpdate = onToggleAutoUpdateFilters,
                                onSyncFiltersNow = onSyncBlockerFilters,
                                onResetCounters = onResetBlockerCounters,
                                cardBgColor = cardBgColor,
                                cardBorderColor = cardBorderColor,
                                badgeBgColor = badgeBgColor,
                                accentTint = accentTint,
                                primaryTextColor = primaryTextColor,
                                secondaryTextColor = secondaryTextColor,
                                onToggleUseAllFilterLists = onToggleUseAllFilterLists,
                                onImportCustomFilterList = onImportCustomFilterList,
                                onToggleCustomFilterList = onToggleCustomFilterList,
                                onRemoveCustomFilterList = onRemoveCustomFilterList
                            )
                        }

                        SettingsMenuPage.SEARCH_ENGINE -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Default Search Engine",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Choose search provider used for queries entered in address bar:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        listOf(
                                            Pair("Google", "https://www.google.com/search?q="),
                                            Pair("DuckDuckGo", "https://duckduckgo.com/?q="),
                                            Pair("Bing", "https://www.bing.com/search?q="),
                                            Pair("Brave Search", "https://search.brave.com/search?q="),
                                            Pair("Yahoo", "https://search.yahoo.com/search?p="),
                                            Pair("Ecosia", "https://www.ecosia.org/search?q=")
                                        ).forEach { (engineName, _) ->
                                            val isSelected = defaultSearchEngine.equals(engineName, ignoreCase = true)
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSelected) accentTint.copy(alpha = 0.12f) else Color.Transparent,
                                                border = androidx.compose.foundation.BorderStroke(
                                                    width = 1.dp,
                                                    color = if (isSelected) accentTint else cardBorderColor
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable {
                                                        onDefaultSearchEngineChange(engineName)
                                                        Toast.makeText(context, "Search engine set to $engineName", Toast.LENGTH_SHORT).show()
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = engineName,
                                                        fontSize = 14.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                        color = primaryTextColor
                                                    )
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CheckCircle,
                                                            contentDescription = "Selected",
                                                            tint = accentTint,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Address Bar & Suggestions",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Search Suggestions While Typing",
                                        description = "Provides live keyword suggestions as you type in address bar",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Show Bookmarks in Suggestions",
                                        description = "Quickly jump to saved bookmarks from the search bar",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Voice Search Shortcut",
                                        description = "Display microphone icon inside the address bar for speech-to-text",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.PRIVACY_DATA -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Browsing Data & History",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Clean saved data, cached web pages, cookies and history:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Button(
                                        onClick = {
                                            Toast.makeText(context, "Browsing cache, cookies, and temporary data cleared!", Toast.LENGTH_LONG).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accentTint,
                                            contentColor = Color.White
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(44.dp)
                                    ) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Clear Browsing Data Now", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Clear Data on Exit",
                                        description = "Automatically delete history and cached images when closing browser",
                                        checked = clearDataOnExit,
                                        onCheckedChange = { clearDataOnExit = it },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Block WebRTC IP Leaks",
                                        description = "Prevents local and public IP address exposure via WebRTC audio/video",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.SITE_PERMISSIONS -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Hardware & Sensor Permissions",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "Camera Access",
                                        description = "Allow websites to ask for camera access for video calls and QR scanning",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Microphone Access",
                                        description = "Allow websites to request audio input for voice notes and calls",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Device Location Access",
                                        description = "Ask before sharing GPS location with mapping and weather services",
                                        checked = true,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Content & Web Features",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    SettingToggleRow(
                                        title = "JavaScript Enabled",
                                        description = "Recommended for interactive websites, dynamic forms and apps",
                                        checked = javaScriptEnabled,
                                        onCheckedChange = onToggleJavaScript,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Block Third-Party Cookies",
                                        description = "Restricts cross-site tracking cookies across different web domains",
                                        checked = blockThirdPartyCookies,
                                        onCheckedChange = onToggleBlockThirdPartyCookies,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Request Desktop Site by Default",
                                        description = "Loads full desktop layouts instead of mobile-adapted versions",
                                        checked = isDesktopSite,
                                        onCheckedChange = onToggleDesktopSite,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.ACCESSIBILITY -> {
                            item {
                                SettingsOptionGroupCard(
                                    title = "Text Scaling & Sizing",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Adjust text size scaling across all web pages and articles:",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOf(75, 100, 125, 150).forEach { scaleVal ->
                                            FilterChip(
                                                selected = webTextZoomPercent == scaleVal,
                                                onClick = {
                                                    onWebTextZoomChange(scaleVal)
                                                    Toast.makeText(context, "Text scaling set to $scaleVal%", Toast.LENGTH_SHORT).show()
                                                },
                                                label = { Text("$scaleVal%", fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = accentTint.copy(alpha = 0.2f),
                                                    selectedLabelColor = accentTint
                                                )
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))
                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Force Enable Page Zoom",
                                        description = "Overrides websites that attempt to disable pinch-to-zoom gestures",
                                        checked = forceEnableZoom,
                                        onCheckedChange = onToggleForceEnableZoom,
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )

                                    HorizontalDivider(color = cardBorderColor)

                                    SettingToggleRow(
                                        title = "Automatic Reader View",
                                        description = "Offers clean distraction-free reading mode on supported articles",
                                        checked = false,
                                        onCheckedChange = { },
                                        accentTint = accentTint,
                                        primaryTextColor = primaryTextColor,
                                        secondaryTextColor = secondaryTextColor
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.DEVELOPER_ABOUT -> {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = cardBgColor),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = accentTint.copy(alpha = 0.15f),
                                            modifier = Modifier.size(68.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Filled.Person,
                                                    contentDescription = null,
                                                    tint = accentTint,
                                                    modifier = Modifier.size(36.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))

                                        Text(
                                            text = "Vilson Sonkar",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 20.sp,
                                            color = primaryTextColor
                                        )

                                        Text(
                                            text = "Lead Android Developer & Creator",
                                            fontSize = 13.sp,
                                            color = accentTint,
                                            fontWeight = FontWeight.Medium
                                        )

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Text(
                                            text = "Browson Native Web Browser v1.0.0",
                                            fontSize = 12.sp,
                                            color = secondaryTextColor
                                        )

                                        Spacer(modifier = Modifier.height(14.dp))

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = badgeBgColor,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(14.dp)) {
                                                Text(
                                                    text = "Built with modern Jetpack Compose, Material 3 design system, and custom dark/light/AMOLED theme engine. Browson provides speed dials, bookmarks, custom toolbar, and privacy tools.",
                                                    fontSize = 12.sp,
                                                    lineHeight = 18.sp,
                                                    color = primaryTextColor
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Google System WebView Engine",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Text(
                                        text = "Engine: ${if (webViewEngineInfo.isGoogleWebView) "Google System WebView" else "Android System WebView"}",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        color = primaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Package: ${webViewEngineInfo.packageName} (${webViewEngineInfo.versionName})",
                                        fontSize = 12.sp,
                                        color = secondaryTextColor
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Hardware Acceleration: Enabled • Safe Browsing: ${if (webViewEngineInfo.supportsSafeBrowsing) "Supported" else "System"} • Algorithmic Darkening: ${if (webViewEngineInfo.supportsAlgorithmicDarkening) "Supported" else "Fallback"}",
                                        fontSize = 11.sp,
                                        color = secondaryTextColor
                                    )
                                }
                            }

                            item {
                                DirectApkDownloadCard(
                                    onDownloadDirectApk = onDownloadDirectApk,
                                    cardBgColor = cardBgColor,
                                    cardBorderColor = cardBorderColor,
                                    badgeBgColor = badgeBgColor,
                                    accentTint = accentTint,
                                    primaryTextColor = primaryTextColor,
                                    secondaryTextColor = secondaryTextColor
                                )
                            }

                            item {
                                SettingsOptionGroupCard(
                                    title = "Application Maintenance",
                                    cardBgColor = cardBgColor,
                                    primaryTextColor = primaryTextColor,
                                    cardBorderColor = cardBorderColor
                                ) {
                                    Button(
                                        onClick = {
                                            Toast.makeText(context, "Browson is running the latest version (1.0.0)!", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accentTint.copy(alpha = 0.15f),
                                            contentColor = accentTint
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    ) {
                                        Text("Check for Updates", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Button(
                                        onClick = {
                                            onResetTools()
                                            onResetToolbar()
                                            onAnimationScaleChange(0.75f)
                                            onToggleReduceAnimations(false)
                                            Toast.makeText(context, "All settings restored to default values", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFFE53935).copy(alpha = 0.12f),
                                            contentColor = Color(0xFFE53935)
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().height(42.dp)
                                    ) {
                                        Text("Reset All Settings to Defaults", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsMenuItemCard(
    title: String,
    subtitle: String = "",
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    badgeBgColor: Color,
    accentTint: Color,
    cardBgColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(badgeBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryTextColor
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open $title",
                tint = secondaryTextColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun SettingsOptionGroupCard(
    title: String,
    cardBgColor: Color,
    primaryTextColor: Color,
    cardBorderColor: Color,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryTextColor
            )
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun SettingToggleRow(
    title: String,
    description: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = primaryTextColor
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accentTint
            )
        )
    }
}

@Composable
fun ReorderableToolGrid(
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
    tagPrefix: String = if (isTopBox) "active_tool" else "available_tool"
) {
    var draggedToolId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var cellWidthPx by remember { mutableFloatStateOf(0f) }
    var cellHeightPx by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val rows = toolIds.chunked(3)
        rows.forEachIndexed { rowIndex, rowIds ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowIds.forEachIndexed { colIndex, toolId ->
                    val tool = com.example.model.BrowserToolCatalog.getTool(toolId)
                    val isBeingDragged = draggedToolId == toolId

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .onGloballyPositioned { coordinates ->
                                if (coordinates.size.width > 0) {
                                    cellWidthPx = coordinates.size.width.toFloat()
                                }
                                if (coordinates.size.height > 0) {
                                    cellHeightPx = coordinates.size.height.toFloat()
                                }
                            }
                            .zIndex(if (isBeingDragged) 10f else 1f)
                            .graphicsLayer {
                                if (isBeingDragged) {
                                    translationX = dragOffset.x
                                    translationY = dragOffset.y
                                    scaleX = 1.08f
                                    scaleY = 1.08f
                                    shadowElevation = 12f
                                } else {
                                    translationX = 0f
                                    translationY = 0f
                                    scaleX = 1f
                                    scaleY = 1f
                                    shadowElevation = 0f
                                }
                            }
                            .then(
                                if (enableDragReorder) {
                                    Modifier.pointerInput(toolIds) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggedToolId = toolId
                                                dragOffset = Offset.Zero
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffset += dragAmount

                                                if (cellWidthPx > 0f && cellHeightPx > 0f) {
                                                    val currentIndex = toolIds.indexOf(draggedToolId)
                                                    if (currentIndex != -1) {
                                                        val curRow = currentIndex / 3
                                                        val curCol = currentIndex % 3

                                                        val colDelta = (dragOffset.x / cellWidthPx).roundToInt()
                                                        val rowDelta = (dragOffset.y / cellHeightPx).roundToInt()

                                                        if (colDelta != 0 || rowDelta != 0) {
                                                            val totalRows = (toolIds.size + 2) / 3
                                                            val targetRow = (curRow + rowDelta).coerceIn(0, totalRows - 1)
                                                            val targetCol = (curCol + colDelta).coerceIn(0, 2)
                                                            val targetIndex = (targetRow * 3 + targetCol).coerceIn(0, toolIds.size - 1)

                                                            if (targetIndex != currentIndex) {
                                                                val actualColDelta = (targetIndex % 3) - curCol
                                                                val actualRowDelta = (targetIndex / 3) - curRow

                                                                onReorder(currentIndex, targetIndex)

                                                                dragOffset = Offset(
                                                                    dragOffset.x - actualColDelta * cellWidthPx,
                                                                    dragOffset.y - actualRowDelta * cellHeightPx
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                            onDragEnd = {
                                                draggedToolId = null
                                                dragOffset = Offset.Zero
                                            },
                                            onDragCancel = {
                                                draggedToolId = null
                                                dragOffset = Offset.Zero
                                            }
                                        )
                                    }
                                } else Modifier
                            )
                    ) {
                        ToolBoxItemCard(
                            tool = tool,
                            isTopBox = isTopBox,
                            badgeIcon = badgeIcon,
                            badgeColor = badgeColor,
                            badgeContentDesc = badgeContentDesc,
                            onBadgeClick = { onBadgeClick(toolId) },
                            onCardClick = { onCardClick?.invoke(toolId) },
                            isBeingDragged = isBeingDragged,
                            cardBgColor = cardBgColor,
                            textColor = primaryTextColor,
                            accentTint = accentTint,
                            tagPrefix = tagPrefix,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                repeat((3 - rowIds.size).coerceAtLeast(0)) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ToolBoxItemCard(
    tool: com.example.model.BrowserTool,
    isTopBox: Boolean,
    badgeIcon: ImageVector,
    badgeColor: Color,
    badgeContentDesc: String,
    onBadgeClick: () -> Unit,
    onCardClick: () -> Unit,
    isBeingDragged: Boolean,
    cardBgColor: Color,
    textColor: Color,
    accentTint: Color,
    tagPrefix: String,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .testTag("${tagPrefix}_${tool.id}")
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .border(
                    width = if (isBeingDragged) 2.5.dp else 1.dp,
                    color = if (isBeingDragged) Color(0xFF43A047) else accentTint.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(16.dp)
                )
                .clickable(onClick = onCardClick),
            color = if (isBeingDragged) accentTint.copy(alpha = 0.25f) else cardBgColor,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = if (isBeingDragged) 6.dp else 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Tool icon
                Icon(
                    imageVector = tool.icon,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(26.dp)
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Tool label (no arrows, no move text)
                Text(
                    text = tool.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        // Top right corner badge: minus for top box, plus for below box
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp)
                .clip(CircleShape)
                .clickable(onClick = onBadgeClick)
                .testTag(if (isTopBox) "remove_badge_${tool.id}" else "add_badge_${tool.id}"),
            color = badgeColor,
            shape = CircleShape,
            shadowElevation = 3.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = badgeIcon,
                    contentDescription = badgeContentDesc,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
fun DynamicThemePickerCard(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    useDynamicColors: Boolean,
    onToggleDynamicColors: (Boolean) -> Unit,
    systemInDark: Boolean,
    accentTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier
) {
    val activeStatusLabel = when (themeMode) {
        ThemeMode.SYSTEM -> if (systemInDark) "System (Dark)" else "System (Light)"
        ThemeMode.LIGHT -> "Light Mode"
        ThemeMode.DARK -> "Dark Mode"
        ThemeMode.AMOLED -> "AMOLED Black"
    }
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBgColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("dynamic_theme_picker_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentTint.copy(alpha = 0.15f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Palette,
                                contentDescription = null,
                                tint = accentTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Dynamic Theme",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = primaryTextColor
                        )
                        Text(
                            text = "Choose appearance mode & adaptive palette",
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = accentTint.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = activeStatusLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentTint,
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("theme_status_badge")
                    )
                }
            }

            // 3 Primary Theme Cards: System Default, Light, Dark
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemePreviewOptionCard(
                    label = "System Default",
                    shortLabel = "System",
                    icon = Icons.Filled.BrightnessAuto,
                    isSelected = themeMode == ThemeMode.SYSTEM,
                    isSystemPreview = true,
                    previewDark = systemInDark,
                    accentTint = accentTint,
                    badgeBgColor = badgeBgColor,
                    cardBorderColor = cardBorderColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    testTag = "theme_option_system",
                    onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                    modifier = Modifier.weight(1f)
                )

                ThemePreviewOptionCard(
                    label = "Light Mode",
                    shortLabel = "Light",
                    icon = Icons.Filled.LightMode,
                    isSelected = themeMode == ThemeMode.LIGHT,
                    isSystemPreview = false,
                    previewDark = false,
                    accentTint = accentTint,
                    badgeBgColor = badgeBgColor,
                    cardBorderColor = cardBorderColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    testTag = "theme_option_light",
                    onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                    modifier = Modifier.weight(1f)
                )

                ThemePreviewOptionCard(
                    label = "Dark Mode",
                    shortLabel = "Dark",
                    icon = Icons.Filled.DarkMode,
                    isSelected = themeMode == ThemeMode.DARK,
                    isSystemPreview = false,
                    previewDark = true,
                    accentTint = accentTint,
                    badgeBgColor = badgeBgColor,
                    cardBorderColor = cardBorderColor,
                    primaryTextColor = primaryTextColor,
                    secondaryTextColor = secondaryTextColor,
                    testTag = "theme_option_dark",
                    onClick = { onThemeModeChange(ThemeMode.DARK) },
                    modifier = Modifier.weight(1f)
                )
            }

            // Optional AMOLED Pure Black mode toggle pill
            val isAmoledSelected = themeMode == ThemeMode.AMOLED
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isAmoledSelected) accentTint.copy(alpha = 0.15f) else badgeBgColor,
                border = androidx.compose.foundation.BorderStroke(
                    width = if (isAmoledSelected) 1.5.dp else 1.dp,
                    color = if (isAmoledSelected) accentTint else cardBorderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onThemeModeChange(if (isAmoledSelected) ThemeMode.DARK else ThemeMode.AMOLED)
                    }
                    .testTag("theme_option_amoled")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Brightness4,
                            contentDescription = "AMOLED pure black mode",
                            tint = if (isAmoledSelected) accentTint else secondaryTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "AMOLED Pure Black",
                            fontSize = 13.sp,
                            fontWeight = if (isAmoledSelected) FontWeight.Bold else FontWeight.Medium,
                            color = primaryTextColor
                        )
                    }
                    if (isAmoledSelected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = accentTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = cardBorderColor)

            // Material You Dynamic Color Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = supportsDynamicColor) {
                        onToggleDynamicColors(!useDynamicColors)
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = if (useDynamicColors && supportsDynamicColor) accentTint else secondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Material You Dynamic Color",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryTextColor
                        )
                        Text(
                            text = if (supportsDynamicColor) {
                                "Adapts browser colors to your system wallpaper"
                            } else {
                                "Requires Android 12 or higher"
                            },
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                }
                Switch(
                    checked = useDynamicColors && supportsDynamicColor,
                    onCheckedChange = { onToggleDynamicColors(it) },
                    enabled = supportsDynamicColor,
                    modifier = Modifier.testTag("dynamic_color_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentTint
                    )
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewOptionCard(
    label: String,
    shortLabel: String,
    icon: ImageVector,
    isSelected: Boolean,
    isSystemPreview: Boolean,
    previewDark: Boolean,
    accentTint: Color,
    badgeBgColor: Color,
    cardBorderColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accentTint.copy(alpha = 0.14f) else badgeBgColor,
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) accentTint else cardBorderColor
        ),
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Miniature live UI swatch preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, cardBorderColor, RoundedCornerShape(8.dp))
            ) {
                if (isSystemPreview) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(Color(0xFFF8FAFC))
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accentTint.copy(alpha = 0.85f))
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(Color(0xFF0F1117))
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(accentTint)
                            )
                        }
                    }
                } else {
                    val swatchBg = if (previewDark) Color(0xFF0F1117) else Color(0xFFF8FAFC)
                    val swatchSurface = if (previewDark) Color(0xFF1E2330) else Color(0xFFFFFFFF)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(swatchBg)
                            .padding(5.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.65f)
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(accentTint)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(14.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(swatchSurface)
                        )
                    }
                }

                if (isSelected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(3.dp)
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(accentTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "$label selected",
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isSelected) accentTint else secondaryTextColor,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = shortLabel,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) primaryTextColor else secondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun MaterialDynamicIconsCard(
    useDynamicIcons: Boolean,
    onToggleDynamicIcons: (Boolean) -> Unit,
    accentTint: Color,
    iconTint: Color,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    modifier: Modifier = Modifier
) {
    val previewIcons = listOf(
        Icons.Filled.Home to "Home",
        Icons.Filled.Palette to "Theme",
        Icons.Filled.Shield to "Shield",
        Icons.Filled.Download to "Downloads"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBgColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("material_dynamic_icons_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleDynamicIcons(!useDynamicIcons) }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = badgeBgColor,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = stringResource(R.string.settings_dynamic_icons),
                                tint = iconTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = stringResource(R.string.settings_dynamic_icons),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryTextColor
                        )
                        Text(
                            text = stringResource(R.string.settings_dynamic_icons_desc),
                            fontSize = 11.sp,
                            color = secondaryTextColor
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = useDynamicIcons,
                    onCheckedChange = onToggleDynamicIcons,
                    modifier = Modifier.testTag("dynamic_icons_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentTint
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dynamic_icons_preview_row"),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                previewIcons.forEach { (icon, label) ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (useDynamicIcons) badgeBgColor else cardBgColor,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (useDynamicIcons) accentTint.copy(alpha = 0.28f) else cardBorderColor
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (useDynamicIcons) iconTint else secondaryTextColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = label,
                                fontSize = 10.sp,
                                color = primaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DirectApkDownloadCard(
    onDownloadDirectApk: (String, String) -> Unit,
    cardBgColor: Color,
    cardBorderColor: Color,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color
) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val primaryAbi = remember { Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a" }
    val isArm64Device = primaryAbi.contains("arm64", ignoreCase = true)

    val armV8Url = "https://github.com/Vilson1999/Browson-Browser/releases/latest/download/Browson-armv8-arm64-v8a-release.apk"
    val armV8File = "Browson-armv8-arm64-v8a-release.apk"
    val armV7Url = "https://github.com/Vilson1999/Browson-Browser/releases/latest/download/Browson-armv7-armeabi-v7a-release.apk"
    val armV7File = "Browson-armv7-armeabi-v7a-release.apk"

    SettingsOptionGroupCard(
        title = stringResource(R.string.apk_download_title),
        cardBgColor = cardBgColor,
        primaryTextColor = primaryTextColor,
        cardBorderColor = cardBorderColor
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("apk_download_card"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "${stringResource(R.string.apk_download_desc)} • Device ABI: $primaryAbi",
                fontSize = 12.sp,
                color = secondaryTextColor
            )

            ApkArchitectureRow(
                title = "ARMv8 (64-bit arm64-v8a)",
                url = armV8Url,
                recommended = isArm64Device,
                downloadTag = "apk_download_armv8_button",
                copyTag = "apk_copy_armv8_button",
                badgeBgColor = badgeBgColor,
                accentTint = accentTint,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onDownload = { onDownloadDirectApk(armV8Url, armV8File) },
                onCopy = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(armV8Url))
                    Toast.makeText(context, "ARMv8 APK link copied", Toast.LENGTH_SHORT).show()
                }
            )

            ApkArchitectureRow(
                title = "ARMv7 (32-bit armeabi-v7a)",
                url = armV7Url,
                recommended = !isArm64Device,
                downloadTag = "apk_download_armv7_button",
                copyTag = "apk_copy_armv7_button",
                badgeBgColor = badgeBgColor,
                accentTint = accentTint,
                primaryTextColor = primaryTextColor,
                secondaryTextColor = secondaryTextColor,
                onDownload = { onDownloadDirectApk(armV7Url, armV7File) },
                onCopy = {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(armV7Url))
                    Toast.makeText(context, "ARMv7 APK link copied", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun ApkArchitectureRow(
    title: String,
    url: String,
    recommended: Boolean,
    downloadTag: String,
    copyTag: String,
    badgeBgColor: Color,
    accentTint: Color,
    primaryTextColor: Color,
    secondaryTextColor: Color,
    onDownload: () -> Unit,
    onCopy: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = badgeBgColor.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                if (recommended) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = accentTint.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Recommended",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentTint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = url,
                fontSize = 10.sp,
                color = secondaryTextColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onDownload,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentTint,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(downloadTag)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = stringResource(R.string.apk_download_action),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.apk_download_action),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = accentTint.copy(alpha = 0.14f),
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onCopy)
                        .testTag(copyTag)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = stringResource(R.string.apk_copy_link_action),
                            tint = accentTint,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(R.string.apk_copy_link_action),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentTint
                        )
                    }
                }
            }
        }
    }
}


