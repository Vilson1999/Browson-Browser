package com.example.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.blocker.ContentBlockerEngine
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsValidator
import com.example.model.BrowserToolCatalog
import com.example.network.DnsProvider
import com.example.ui.components.adBlockerSettingsItems
import com.example.ui.components.dnsSettingsItems
import com.example.ui.theme.DualColorPresets
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.NormalColorPresets
import com.example.ui.theme.UiGradientPresets
import com.example.ui.theme.WallpaperStylePresets
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SettingsMenuPage(val titleResId: Int) {
    HOME_SCREEN(R.string.settings_home_screen),
    SEARCH(R.string.settings_search_engine),
    APPEARANCE(R.string.settings_appearance),
    TOOL_MENU(R.string.settings_tool_menu),
    TOOLBAR(R.string.settings_toolbar),
    DOWNLOAD_MANAGER(R.string.settings_download_manager),
    ADS_BLOCKER(R.string.settings_ads_blocker),
    DNS(R.string.settings_dns),
    PRIVACY_SECURITY(R.string.settings_security),
    BROWSER_CONTROLS(R.string.settings_accessibility),
    DEVELOPER_ABOUT(R.string.settings_about)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: BrowserUiState,
    onBack: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleMaterialDesignUi: (Boolean) -> Unit,
    onToggleReduceAnimations: (Boolean) -> Unit,
    onAnimationScaleChange: (Float) -> Unit,
    onDefaultSearchEngineChange: (String) -> Unit,
    onToggleSearchSuggestions: (Boolean) -> Unit = {},
    onToggleSpeedDialsOnHome: (Boolean) -> Unit,
    onToggleBookmarksOnHome: (Boolean) -> Unit,
    onToggleRecentOnHome: (Boolean) -> Unit,
    onToggleHideBarsOnScroll: (Boolean) -> Unit = {},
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
    onSelectUiGradient: (String?) -> Unit,
    onSelectWallpaper: (String, String) -> Unit,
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
    onTextZoomChange: (Int) -> Unit,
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
    onToggleTabBarOverlay: (Boolean) -> Unit = {},
    onSelectWebViewProfile: (com.example.webview.WebViewOptimizationProfile) -> Unit = {}
) {
    val context = LocalContext.current
    val blockerState by ContentBlockerEngine.state.collectAsStateWithLifecycle()
    val appTheme = LocalAppTheme.current
    val isDark = appTheme.isDark || (uiState.themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
    var currentSubPage by remember(initialSubPage) { mutableStateOf<SettingsMenuPage?>(initialSubPage) }

    BackHandler {
        if (currentSubPage != null) currentSubPage = null else onBack()
    }

    val badgeBgColor = when {
        appTheme.isAmoled -> Color(0xFF141416)
        isDark -> Color(0xFF1E293B)
        else -> Color(0xFFEAF5EE)
    }

    AnimatedContent(
        targetState = currentSubPage,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally { it } + fadeIn()).togetherWith(slideOutHorizontally { -it / 3 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 3 } + fadeIn()).togetherWith(slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "settings_navigation"
    ) { targetPage ->
        Scaffold(
            modifier = Modifier.fillMaxSize().testTag(
                if (targetPage == null) "settings_screen" else "settings_subpage_${targetPage.name.lowercase()}"
            ),
            containerColor = appTheme.background,
            topBar = {
                Surface(modifier = Modifier.fillMaxWidth(), color = appTheme.topBarBg, tonalElevation = 2.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.size(40.dp)) {
                            IconButton(
                                onClick = { if (targetPage == null) onBack() else currentSubPage = null },
                                modifier = Modifier.testTag(if (targetPage == null) "settings_back_button" else "settings_subpage_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = if (targetPage == null) stringResource(R.string.nav_back) else "Back to Settings",
                                    tint = appTheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(targetPage?.titleResId ?: R.string.settings_title),
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = appTheme.onSurface
                        )
                    }
                }
            }
        ) { innerPadding ->
            if (targetPage == null) {
                // Major Settings Menu List only — all granular controls live inside their major menu sub-pages
                val themeLabel = when (uiState.themeMode) {
                    ThemeMode.LIGHT -> "Light"
                    ThemeMode.DARK -> "Dark"
                    ThemeMode.AMOLED -> "AMOLED"
                    ThemeMode.SYSTEM -> "System"
                }
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("settings_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item { SettingsMenuItemCard(stringResource(R.string.settings_home_screen), Icons.Filled.Home, { currentSubPage = SettingsMenuPage.HOME_SCREEN }, "settings_menu_home_screen", badgeBgColor, "Speed dials, bookmarks & scroll bars") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_search_engine), Icons.Filled.Search, { currentSubPage = SettingsMenuPage.SEARCH }, "settings_menu_search", badgeBgColor, "${uiState.defaultSearchEngine} • Suggestions ${if (uiState.searchSuggestionsEnabled) "On" else "Off"}") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_appearance), Icons.Filled.Palette, { currentSubPage = SettingsMenuPage.APPEARANCE }, "settings_menu_appearance", badgeBgColor, "Theme: $themeLabel • Colors • Wallpaper") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_tool_menu), Icons.Filled.Apps, { currentSubPage = SettingsMenuPage.TOOL_MENU }, "settings_menu_tool_menu", badgeBgColor, "${uiState.activeToolMenuIds.size} tools active") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_toolbar), Icons.Filled.ViewStream, { currentSubPage = SettingsMenuPage.TOOLBAR }, "settings_menu_toolbar", badgeBgColor, "${uiState.activeToolbarToolIds.size} toolbar actions • Tab bar") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_bookmarks), Icons.Filled.Bookmark, onOpenBookmarks, "settings_menu_bookmarks", badgeBgColor, "${uiState.bookmarks.size} saved bookmarks") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_download_manager), Icons.Filled.Download, { currentSubPage = SettingsMenuPage.DOWNLOAD_MANAGER }, "settings_menu_download_manager", badgeBgColor, "${uiState.downloadItems.size} downloads") }
                    item { SettingsMenuItemCard(stringResource(R.string.privacy_dashboard_title), Icons.Filled.Security, onOpenPrivacyDashboard, "settings_menu_privacy_dashboard", badgeBgColor, "${blockerState.totalBlockedCount + uiState.dnsBlockedCount} blocked threats") }
                    item {
                        SettingsMenuItemCard(
                            stringResource(R.string.settings_ads_blocker),
                            Icons.Filled.Shield,
                            { currentSubPage = SettingsMenuPage.ADS_BLOCKER },
                            "settings_menu_ads_blocker",
                            badgeBgColor,
                            if (blockerState.adBlockerEnabled) "${blockerState.adBlockerMode.label} • ${blockerState.totalRulesLoaded} rules" else "Paused"
                        )
                    }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_dns), Icons.Filled.Dns, { currentSubPage = SettingsMenuPage.DNS }, "settings_menu_dns", badgeBgColor, uiState.activeDnsLabel) }
                    item {
                        SettingsMenuItemCard(
                            "Privacy & Security",
                            Icons.Filled.Security,
                            { currentSubPage = SettingsMenuPage.PRIVACY_SECURITY },
                            "settings_menu_security",
                            badgeBgColor,
                            "JavaScript ${if (uiState.javaScriptEnabled) "On" else "Off"} • HTTPS-Only • Cookies"
                        )
                    }
                    item { SettingsMenuItemCard("Browser Controls", Icons.Filled.Tune, { currentSubPage = SettingsMenuPage.BROWSER_CONTROLS }, "settings_menu_accessibility", badgeBgColor, "${uiState.webViewProfile.label} • Zoom ${uiState.textZoomPercent}%") }
                    item { SettingsMenuItemCard(stringResource(R.string.settings_about), Icons.Filled.Info, { currentSubPage = SettingsMenuPage.DEVELOPER_ABOUT }, "settings_menu_about", badgeBgColor, "Browson v1.0.0 • Reset defaults") }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("settings_subpage_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (targetPage) {
                        SettingsMenuPage.SEARCH -> {
                            item {
                                SettingsOptionGroupCard(stringResource(R.string.search_suggestions_title)) {
                                    SettingToggleRow(
                                        title = stringResource(R.string.search_suggestions_title),
                                        checked = uiState.searchSuggestionsEnabled,
                                        onCheckedChange = onToggleSearchSuggestions,
                                        modifier = Modifier.testTag("toggle_search_suggestions")
                                    )
                                    Text(
                                        text = stringResource(R.string.search_suggestions_desc),
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }
                            item {
                                SettingsOptionGroupCard("Default Search Engine") {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("Google", "DuckDuckGo", "Bing", "Brave Search", "Yahoo", "Ecosia").forEach { engine ->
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
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.HOME_SCREEN -> {
                            item {
                                SettingsOptionGroupCard("Home Screen Sections") {
                                    SettingToggleRow("Show Speed Dials", uiState.showSpeedDialsOnHome, onToggleSpeedDialsOnHome, modifier = Modifier.testTag("toggle_home_speed_dials"))
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow("Show Bookmarks on Home", uiState.showBookmarksOnHome, onToggleBookmarksOnHome, modifier = Modifier.testTag("toggle_home_bookmarks"))
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow("Show Recent Visited", uiState.showRecentOnHome, onToggleRecentOnHome, modifier = Modifier.testTag("toggle_home_recent"))
                                }
                            }
                            item {
                                SettingsOptionGroupCard("Address Bar & Toolbar") {
                                    SettingToggleRow(
                                        title = "Hide Address Bar & Toolbar",
                                        checked = uiState.hideBarsOnScroll,
                                        onCheckedChange = onToggleHideBarsOnScroll,
                                        modifier = Modifier.testTag("toggle_hide_bars_on_scroll")
                                    )
                                    Text(
                                        text = "Hide top address bar and bottom toolbar when scrolling down on websites",
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        SettingsMenuPage.APPEARANCE -> {
                            item {
                                SettingsOptionGroupCard("UI Style") {
                                    SettingToggleRow(
                                        title = "Material Design UI",
                                        checked = uiState.materialDesignUi,
                                        onCheckedChange = onToggleMaterialDesignUi,
                                        modifier = Modifier.testTag("switch_material_design_ui")
                                    )
                                    Text(
                                        text = if (uiState.materialDesignUi) "Card layout background & Material Design icons enabled"
                                        else "Simple background UI & normal icons active",
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }
                            item {
                                SettingsOptionGroupCard("Theme Mode") {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(
                                            Triple(ThemeMode.LIGHT, "Light", Icons.Filled.LightMode),
                                            Triple(ThemeMode.DARK, "Dark", Icons.Filled.DarkMode),
                                            Triple(ThemeMode.AMOLED, "AMOLED", Icons.Filled.Brightness4),
                                            Triple(ThemeMode.SYSTEM, "System", Icons.Filled.BrightnessAuto)
                                        ).forEach { (mode, label, icon) ->
                                            val selected = uiState.themeMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.18f) else badgeBgColor,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onThemeModeChange(mode) }
                                                    .testTag("settings_theme_${mode.name.lowercase()}")
                                            ) {
                                                Row(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                                    Icon(icon, contentDescription = label, tint = if (selected) appTheme.primary else appTheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium, color = if (selected) appTheme.onSurface else appTheme.onSurfaceVariant, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = when (uiState.themeMode) {
                                            ThemeMode.LIGHT -> "Light browser interface active"
                                            ThemeMode.DARK -> "Dark browser interface active"
                                            ThemeMode.AMOLED -> "Pure black AMOLED dark interface active"
                                            ThemeMode.SYSTEM -> "Following device system theme"
                                        },
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }

                            item {
                                SettingsOptionGroupCard(stringResource(R.string.settings_ui_background)) {
                                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        val isDefault = uiState.uiGradientId == null
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(72.dp).clip(RoundedCornerShape(12.dp)).clickable { onSelectUiGradient(null) }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(appTheme.cardBg)
                                                    .border(if (isDefault) 2.5.dp else 1.dp, if (isDefault) appTheme.primary else appTheme.cardBorder, RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (isDefault) Icon(Icons.Filled.Check, contentDescription = "Selected", tint = appTheme.primary, modifier = Modifier.size(22.dp))
                                                else Text("Default", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurfaceVariant)
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text("Theme", fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                                        }

                                        UiGradientPresets.forEach { preset ->
                                            val selected = uiState.uiGradientId == preset.id
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier.width(72.dp).clip(RoundedCornerShape(12.dp)).clickable { onSelectUiGradient(preset.id) }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(Brush.linearGradient(preset.colors))
                                                        .border(if (selected) 2.5.dp else 1.dp, if (selected) Color.White else Color.Transparent, RoundedCornerShape(12.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.55f), modifier = Modifier.size(26.dp)) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(16.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(preset.name, fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionGroupCard(stringResource(R.string.settings_home_wallpaper)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        WallpaperStylePresets.forEach { preset ->
                                            val selected = uiState.wallpaperStyle == preset.id
                                            val colors = if (uiState.wallpaperMode == "DARK" || (uiState.wallpaperMode == "SYSTEM" && isDark)) preset.darkColors else preset.lightColors
                                            Column(
                                                modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onSelectWallpaper(uiState.wallpaperMode, preset.id) },
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(Brush.verticalGradient(colors))
                                                        .border(if (selected) 2.dp else 1.dp, if (selected) appTheme.primary else appTheme.cardBorder, RoundedCornerShape(10.dp)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (selected) {
                                                        Surface(shape = CircleShape, color = appTheme.primary, modifier = Modifier.size(20.dp)) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = Color.White, modifier = Modifier.size(12.dp))
                                                            }
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(preset.name, fontSize = 10.sp, color = appTheme.onSurface, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                SettingsOptionGroupCard(stringResource(R.string.settings_app_colour)) {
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
                                SettingsOptionGroupCard("Web Display & Motion") {
                                    SettingToggleRow("Force Dark Mode on Web Pages", uiState.forceDarkWeb, onToggleForceDarkWeb)
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow(
                                        title = stringResource(R.string.settings_reduce_animations),
                                        checked = uiState.reduceAnimations,
                                        onCheckedChange = {
                                            onToggleReduceAnimations(it)
                                            onAnimationScaleChange(if (it) 0.375f else 0.75f)
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("0.75x" to 0.75f, "0.5x" to 0.5f, "0.25x" to 0.25f, "Off" to 0f).forEach { (label, scale) ->
                                            FilterChip(
                                                selected = abs(uiState.animationScale - scale) < 0.05f,
                                                onClick = {
                                                    onAnimationScaleChange(scale)
                                                    onToggleReduceAnimations(scale < 0.75f)
                                                },
                                                label = { Text(label, fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = appTheme.primary.copy(alpha = 0.2f),
                                                    selectedLabelColor = appTheme.primary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.TOOL_MENU -> {
                            item {
                                ToolCustomizationBox(
                                    title = "Tools in Tool Menu",
                                    subtitle = "${uiState.activeToolMenuIds.size} tools shown (long press to reorder)",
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
                                    subtitle = "${uiState.availableToolMenuIds.size} tools can be added",
                                    toolIds = uiState.availableToolMenuIds,
                                    isTopBox = false,
                                    onAction = { id ->
                                        onAddTool(id)
                                        Toast.makeText(context, "Added ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                    },
                                    tagPrefix = "available_tool",
                                    boxTag = "below_box_tool_menu",
                                    emptyMessage = "All available tools are in your Tool Menu."
                                )
                            }
                        }

                        SettingsMenuPage.TOOLBAR -> {
                            item {
                                SettingsOptionGroupCard(stringResource(R.string.tabs_sheet_title)) {
                                    SettingToggleRow(
                                        title = stringResource(R.string.settings_show_tab_bar),
                                        checked = uiState.showTabBarOverlay,
                                        onCheckedChange = onToggleTabBarOverlay,
                                        modifier = Modifier.testTag("toggle_tab_bar_overlay")
                                    )
                                    Text(
                                        text = "Display a quick multi-tab bar directly above the bottom toolbar",
                                        fontSize = 11.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                            }
                            item {
                                ToolCustomizationBox(
                                    title = "Tools in Toolbar",
                                    subtitle = "${uiState.activeToolbarToolIds.size} / 6 icons (min 4, max 6)",
                                    toolIds = uiState.activeToolbarToolIds,
                                    isTopBox = true,
                                    onReset = {
                                        onResetToolbar()
                                        Toast.makeText(context, "Reset to default toolbar icons", Toast.LENGTH_SHORT).show()
                                    },
                                    onAction = { id ->
                                        if (uiState.activeToolbarToolIds.size <= 4) {
                                            Toast.makeText(context, "Toolbar requires at least 4 icons", Toast.LENGTH_SHORT).show()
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
                                    title = "Tools you can add to Toolbar",
                                    subtitle = "${uiState.availableToolbarToolIds.size} available (max 6 in toolbar)",
                                    toolIds = uiState.availableToolbarToolIds,
                                    isTopBox = false,
                                    onAction = { id ->
                                        if (uiState.activeToolbarToolIds.size >= 6) {
                                            Toast.makeText(context, "Toolbar can have at most 6 icons", Toast.LENGTH_SHORT).show()
                                        } else if (onAddToolbarTool(id)) {
                                            Toast.makeText(context, "Added ${BrowserToolCatalog.getTool(id).label}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    tagPrefix = "toolbar_available_tool",
                                    boxTag = "below_box_toolbar",
                                    emptyMessage = "All tools are currently added to your Toolbar."
                                )
                            }
                        }

                        SettingsMenuPage.DOWNLOAD_MANAGER -> {
                            item {
                                SettingsOptionGroupCard("Downloads") {
                                    Text("Saved Downloads: ${uiState.downloadItems.size}", fontSize = 13.sp, color = appTheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = onOpenDownloads,
                                        colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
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
                                    ContentBlockerEngine.importCustomFilterList(context, uri, category)
                                        .onSuccess { added ->
                                            Toast.makeText(
                                                context,
                                                "Imported ${added.name} (${added.ruleCount} rules)",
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
                                },
                                onToggleCustomFilterList = { id, enabled ->
                                    ContentBlockerEngine.setCustomFilterListEnabled(id, enabled)
                                },
                                onRemoveCustomFilterList = { id ->
                                    ContentBlockerEngine.removeCustomFilterList(id)
                                },
                                onAddCustomFilterRules = { listName, rulesText, category ->
                                    val added = ContentBlockerEngine.importCustomFilterListText(
                                        name = listName,
                                        content = rulesText,
                                        category = category
                                    )
                                    Toast.makeText(
                                        context,
                                        "Added ${added.name} (${added.ruleCount} rules)",
                                        Toast.LENGTH_SHORT
                                    ).show()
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
                        }

                        SettingsMenuPage.PRIVACY_SECURITY -> {
                            item {
                                SettingsOptionGroupCard("Real-Time Privacy Metrics") {
                                    Text(
                                        text = "Blocked ${blockerState.totalBlockedCount + uiState.dnsBlockedCount} threats across ads, trackers, security & DNS",
                                        fontSize = 12.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Button(
                                        onClick = onOpenPrivacyDashboard,
                                        colors = ButtonDefaults.buttonColors(containerColor = appTheme.primary, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("security_open_privacy_dashboard_btn")
                                    ) {
                                        Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Open Privacy Dashboard", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            item {
                                SettingsOptionGroupCard("Web Protection & Cookies") {
                                    SettingToggleRow(
                                        title = "JavaScript Enabled",
                                        checked = uiState.javaScriptEnabled,
                                        onCheckedChange = onToggleJavaScript,
                                        subtitle = "Allow websites to run scripts and interactive web features",
                                        modifier = Modifier.testTag("toggle_javascript_enabled")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow(
                                        title = "Safe Browsing Protection",
                                        checked = uiState.safeBrowsingEnabled,
                                        onCheckedChange = onToggleSafeBrowsing,
                                        modifier = Modifier.testTag("toggle_safe_browsing")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow(
                                        title = "HTTPS-Only Mode",
                                        checked = uiState.httpsOnlyMode,
                                        onCheckedChange = onToggleHttpsOnly,
                                        modifier = Modifier.testTag("toggle_https_only")
                                    )
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow(
                                        title = "Block Third-Party Cookies",
                                        checked = uiState.blockThirdPartyCookies,
                                        onCheckedChange = onToggleBlockThirdPartyCookies,
                                        modifier = Modifier.testTag("toggle_third_party_cookies")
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
                        }

                        SettingsMenuPage.BROWSER_CONTROLS -> {
                            item {
                                SettingsOptionGroupCard(stringResource(R.string.webview_profile_title)) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        com.example.webview.WebViewOptimizationProfile.entries.forEach { profile ->
                                            val selected = uiState.webViewProfile == profile
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (selected) appTheme.primary.copy(alpha = 0.14f) else Color.Transparent,
                                                border = BorderStroke(1.dp, if (selected) appTheme.primary else appTheme.cardBorder),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { onSelectWebViewProfile(profile) }
                                                    .testTag("webview_profile_${profile.id}")
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(profile.label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                                                        Text(profile.description, fontSize = 11.sp, color = appTheme.onSurfaceVariant)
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
                                SettingsOptionGroupCard("Page & Viewing Controls") {
                                    SettingToggleRow("Desktop Site Mode", uiState.desktopMode, onToggleDesktopMode)
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    SettingToggleRow("Fullscreen Web View", uiState.isFullscreen, onCheckedChange = { onToggleFullscreen() })
                                    HorizontalDivider(color = appTheme.cardBorder)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Text Scaling", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(75, 100, 125, 150).forEach { zoom ->
                                            FilterChip(
                                                selected = uiState.textZoomPercent == zoom,
                                                onClick = { onTextZoomChange(zoom) },
                                                label = { Text("$zoom%", fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = appTheme.primary.copy(alpha = 0.2f),
                                                    selectedLabelColor = appTheme.primary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        SettingsMenuPage.DEVELOPER_ABOUT -> {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(20.dp),
                                    colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
                                    border = BorderStroke(1.dp, appTheme.cardBorder)
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Surface(shape = CircleShape, color = appTheme.primary.copy(alpha = 0.15f), modifier = Modifier.size(64.dp)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Filled.Person, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(34.dp))
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text("Vilson Sonkar", fontWeight = FontWeight.Bold, fontSize = 20.sp, color = appTheme.onSurface)
                                        Text("Lead Android Developer & Creator", fontSize = 13.sp, color = appTheme.primary, fontWeight = FontWeight.Medium)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Browson Native Web Browser v1.0.0", fontSize = 12.sp, color = appTheme.onSurfaceVariant)
                                    }
                                }
                            }
                            item {
                                SettingsOptionGroupCard("Maintenance") {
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
}

@Composable
private fun SettingsMenuItemCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    badgeBgColor: Color,
    subtitle: String? = null
) {
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(if (isMaterialUi) 18.dp else 10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(if (isMaterialUi) 18.dp else 10.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isMaterialUi) appTheme.cardBg else Color.Transparent
        ),
        border = if (isMaterialUi) BorderStroke(1.dp, appTheme.cardBorder) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isMaterialUi) 2.dp else 0.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = if (isMaterialUi) 16.dp else 8.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (isMaterialUi) {
                Box(modifier = Modifier.size(42.dp).clip(CircleShape).background(badgeBgColor), contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = appTheme.primary, modifier = Modifier.size(22.dp))
                }
            } else {
                Icon(icon, contentDescription = null, tint = appTheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = appTheme.onSurface)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Open $title", tint = appTheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun SettingsOptionGroupCard(title: String, content: @Composable () -> Unit) {
    val appTheme = LocalAppTheme.current
    val isMaterialUi = appTheme.isMaterialDesignUi
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isMaterialUi) 20.dp else 12.dp),
        colors = CardDefaults.cardColors(containerColor = if (isMaterialUi) appTheme.cardBg else appTheme.surfaceVariant.copy(alpha = 0.25f)),
        border = if (isMaterialUi) BorderStroke(1.dp, appTheme.cardBorder) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isMaterialUi) 2.dp else 0.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = appTheme.onSurface)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val appTheme = LocalAppTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = appTheme.onSurface)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, fontSize = 11.sp, color = appTheme.onSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = appTheme.primary)
        )
    }
}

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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
        border = BorderStroke(1.dp, appTheme.cardBorder)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = appTheme.onSurface)
                    Text(subtitle, fontSize = 11.sp, color = if (isTopBox) appTheme.primary else Color(0xFF2E7D32))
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
                                .clip(RoundedCornerShape(16.dp))
                                .border(if (isBeingDragged) 2.5.dp else 1.dp, if (isBeingDragged) Color(0xFF43A047) else accentTint.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                .let { if (onCardClick != null) it.clickable { onCardClick(toolId) } else it },
                            color = if (isBeingDragged) accentTint.copy(alpha = 0.25f) else cardBgColor,
                            shape = RoundedCornerShape(16.dp),
                            tonalElevation = if (isBeingDragged) 6.dp else 1.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(tool.icon, contentDescription = null, tint = accentTint, modifier = Modifier.size(26.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(tool.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = primaryTextColor, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { onBadgeClick(toolId) }
                                .testTag(if (isTopBox) "remove_badge_${tool.id}" else "add_badge_${tool.id}"),
                            color = badgeColor,
                            shape = CircleShape,
                            shadowElevation = 3.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(badgeIcon, contentDescription = badgeContentDesc, tint = Color.White, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
                repeat((3 - rowIds.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
