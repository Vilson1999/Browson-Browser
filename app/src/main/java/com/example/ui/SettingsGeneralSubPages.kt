package com.example.ui

import android.content.Intent
import android.net.Uri
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.TabletAndroid
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WebAsset
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.BuildConfig
import com.example.R
import com.example.data.CustomSearchEngine
import com.example.data.SessionRestoreMode
import com.example.data.SuggestionsPrivacyMode
import com.example.downloads.BrowserDownloadManager
import com.example.model.BrowserToolCatalog
import com.example.model.DownloadFolderPreset
import com.example.model.ExternalAppLinkMode
import com.example.ui.components.AppNotificationBus
import com.example.ui.components.BouncyButton
import com.example.ui.components.BouncyDropdownMenuItem
import com.example.ui.components.BouncyIconButton
import com.example.ui.components.BouncyOutlinedButton
import com.example.ui.components.BouncyTextButton
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.BrowsonDropdownMenu
import com.example.ui.components.SettingsIconBadge
import com.example.ui.components.SettingsIconToggleRow
import com.example.ui.components.SettingsOptionCard
import com.example.ui.components.bouncyClickable
import com.example.ui.theme.ClearDataBgAmoled
import com.example.ui.theme.ClearDataBgDark
import com.example.ui.theme.ClearDataBgLight
import com.example.ui.theme.ClearDataRedDark
import com.example.ui.theme.ClearDataRedLight
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun LazyListScope.settingsSearchSubPage(
    uiState: BrowserUiState,
    onToggleSearchSuggestions: (Boolean) -> Unit,
    onSuggestionsPrivacyModeChange: (SuggestionsPrivacyMode) -> Unit,
    onDefaultSearchEngineChange: (String) -> Unit,
    onAddCustomSearchEngine: (String, String) -> Result<CustomSearchEngine>,
    onRemoveCustomSearchEngine: (String) -> Unit
) {
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard {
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
        val appTheme = LocalAppTheme.current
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
                            AppNotificationBus.show("Search engine set to $engine")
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
                                AppNotificationBus.show("Search engine set to ${custom.name}")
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
                                BouncyIconButton(onClick = { onRemoveCustomSearchEngine(custom.id) }) {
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
        val appTheme = LocalAppTheme.current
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
            BouncyButton(
                onClick = {
                    onAddCustomSearchEngine(newEngineName, newEngineTemplate)
                        .onSuccess { added ->
                            newEngineName = ""
                            newEngineTemplate = ""
                            AppNotificationBus.show("Added & selected ${added.name}")
                        }
                        .onFailure { err ->
                            AppNotificationBus.show(
                                err.message ?: "Invalid search template",
                                isError = true
                            )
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

internal fun LazyListScope.settingsHomeScreenSubPage(
    uiState: BrowserUiState,
    onSessionRestoreModeChange: (SessionRestoreMode) -> Unit,
    onToggleSpeedDialsOnHome: (Boolean) -> Unit,
    onToggleBookmarksOnHome: (Boolean) -> Unit,
    onToggleRecentOnHome: (Boolean) -> Unit,
    onToggleHideAddressBarOnScroll: (Boolean) -> Unit,
    onToggleHideToolbarOnScroll: (Boolean) -> Unit,
    onToggleSiteThemeColorBar: (Boolean) -> Unit = {},
    onToggleForceDarkWeb: (Boolean) -> Unit = {},
    onToggleShowTabPreviews: (Boolean) -> Unit = {},
    onOpenWallpaperFolder: () -> Unit = {}
) {
    item(key = "home_wallpaper_folder") {
        WallpaperSettingsFolderRow(
            uiState = uiState,
            onClick = onOpenWallpaperFolder
        )
    }
    item {
        val appTheme = LocalAppTheme.current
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
                            .bouncyClickable(pressedScale = 0.96f) { onSessionRestoreModeChange(mode) }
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
        val appTheme = LocalAppTheme.current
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
        val appTheme = LocalAppTheme.current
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
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(title = "Web Display") {
            SettingsIconToggleRow(
                title = "Color Topbar and Bottombar",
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
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = stringResource(R.string.settings_show_tab_preview),
                subtitle = stringResource(R.string.settings_show_tab_preview_desc),
                checked = uiState.showTabPreviews,
                onCheckedChange = onToggleShowTabPreviews,
                icon = Icons.Filled.Visibility,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_show_tab_previews")
            )
        }
    }
}

internal fun LazyListScope.settingsToolMenuSubPage(
    uiState: BrowserUiState,
    onResetTools: () -> Unit,
    onRemoveTool: (String) -> Unit,
    onAddTool: (String) -> Unit,
    onMoveTool: (Int, Int) -> Unit,
    onResetBottomTools: () -> Unit = {},
    onRemoveBottomTool: (String) -> Boolean = { false },
    onAddBottomTool: (String) -> Boolean = { false },
    onMoveBottomTool: (Int, Int) -> Unit = { _, _ -> }
) {
    item {
        ToolCustomizationBox(
            title = "Tools in Tool Menu",
            subtitle = "${uiState.activeToolMenuIds.size} tools",
            toolIds = uiState.activeToolMenuIds,
            isTopBox = true,
            onReset = {
                onResetTools()
                AppNotificationBus.show("Reset to default tools")
            },
            onAction = { id ->
                onRemoveTool(id)
                AppNotificationBus.show("Removed ${BrowserToolCatalog.getTool(id).label}")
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
                AppNotificationBus.show("Added ${BrowserToolCatalog.getTool(id).label}")
            },
            tagPrefix = "available_tool",
            boxTag = "below_box_tool_menu",
            emptyMessage = "All available tools are in your Tool Menu."
        )
    }
    item {
        ToolCustomizationBox(
            title = "Bottom Tool Menu",
            subtitle = "${uiState.activeBottomToolMenuIds.size} / 3 customizable",
            toolIds = uiState.activeBottomToolMenuIds,
            isTopBox = true,
            onReset = {
                onResetBottomTools()
                AppNotificationBus.show("Reset bottom tool menu")
            },
            onAction = { id ->
                if (onRemoveBottomTool(id)) {
                    AppNotificationBus.show("Removed ${BrowserToolCatalog.getTool(id).label}")
                }
            },
            onReorder = onMoveBottomTool,
            tagPrefix = "bottom_active_tool",
            boxTag = "top_box_bottom_tool_menu",
            resetTag = "reset_bottom_tools_button",
            emptyMessage = "Tap a tool below to fill the 3 changeable slots."
        )
    }
    item {
        val appTheme = LocalAppTheme.current
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("locked_bottom_tool_menu_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.dp),
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Lock,
                    tint = appTheme.onSurfaceVariant,
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Locked Bottom Buttons",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = "Settings and Close App are always kept in the bottom row.",
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
            }
        }
    }
    item {
        ToolCustomizationBox(
            title = "Available Bottom Tools",
            subtitle = "${uiState.availableBottomToolMenuIds.size} available",
            toolIds = uiState.availableBottomToolMenuIds,
            isTopBox = false,
            onAction = { id ->
                if (uiState.activeBottomToolMenuIds.size >= 3) {
                    AppNotificationBus.show("Bottom Tool Menu has 3 changeable slots", isError = true)
                } else if (onAddBottomTool(id)) {
                    AppNotificationBus.show("Added ${BrowserToolCatalog.getTool(id).label}")
                }
            },
            tagPrefix = "bottom_available_tool",
            boxTag = "below_box_bottom_tool_menu",
            emptyMessage = "All bottom tools are active."
        )
    }
}

internal fun LazyListScope.settingsToolbarSubPage(
    uiState: BrowserUiState,
    onResetToolbar: () -> Unit,
    onRemoveToolbarTool: (String) -> Boolean,
    onAddToolbarTool: (String) -> Boolean,
    onMoveToolbarTool: (Int, Int) -> Unit
) {
    item {
        ToolCustomizationBox(
            title = "Tools in Toolbar",
            subtitle = "${uiState.activeToolbarToolIds.size} / 6",
            toolIds = uiState.activeToolbarToolIds,
            isTopBox = true,
            onReset = {
                onResetToolbar()
                AppNotificationBus.show("Reset to default toolbar icons")
            },
            onAction = { id ->
                if (uiState.activeToolbarToolIds.size <= 4) {
                    AppNotificationBus.show("Toolbar requires at least 4 icons", isError = true)
                } else if (onRemoveToolbarTool(id)) {
                    AppNotificationBus.show("Removed ${BrowserToolCatalog.getTool(id).label}")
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
            subtitle = "${uiState.availableToolbarToolIds.size} available",
            toolIds = uiState.availableToolbarToolIds,
            isTopBox = false,
            onAction = { id ->
                if (uiState.activeToolbarToolIds.size >= 6) {
                    AppNotificationBus.show("Toolbar can have at most 6 icons", isError = true)
                } else if (onAddToolbarTool(id)) {
                    AppNotificationBus.show("Added ${BrowserToolCatalog.getTool(id).label}")
                }
            },
            tagPrefix = "toolbar_available_tool",
            boxTag = "below_box_toolbar",
            emptyMessage = "All tools are currently added to your Toolbar."
        )
    }
}

internal fun LazyListScope.settingsTabsSubPage(
    uiState: BrowserUiState,
    onToggleSmartTabControl: (Boolean) -> Unit,
    onToggleRunningTabLimit: (Boolean) -> Unit,
    onRunningTabLimitCountChange: (Int) -> Unit,
    onToggleTabGrouping: (Boolean) -> Unit,
    onToggleTabFreeze: (Boolean) -> Unit = {},
    onTabFreezeTimeoutMinutesChange: (Int) -> Unit = {}
) {
    item {
        val appTheme = LocalAppTheme.current
        var showRunningTabsDropdown by remember { mutableStateOf(false) }
        val selectedLimit = uiState.runningTabLimitCount.coerceIn(1, 10)
        val freezeMinutes = uiState.tabFreezeTimeoutMinutes.coerceIn(
            com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
            com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES
        )

        SettingsOptionCard {
            SettingsIconToggleRow(
                title = "Smart tab control",
                checked = uiState.smartTabControlEnabled,
                onCheckedChange = onToggleSmartTabControl,
                icon = Icons.Filled.AutoAwesome,
                iconTint = Color(0xFF10B981),
                modifier = Modifier.testTag("toggle_smart_tab_control")
            )
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsIconToggleRow(
                title = stringResource(R.string.tab_freeze_title),
                checked = uiState.tabFreezeEnabled,
                onCheckedChange = onToggleTabFreeze,
                icon = Icons.Filled.AcUnit,
                iconTint = Color(0xFF38BDF8),
                modifier = Modifier.testTag("toggle_tab_freeze")
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 46.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.tab_freeze_timeout_label),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (uiState.tabFreezeEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (uiState.tabFreezeEnabled) {
                            appTheme.primary.copy(alpha = 0.14f)
                        } else {
                            appTheme.onSurfaceVariant.copy(alpha = 0.12f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (uiState.tabFreezeEnabled) {
                                appTheme.primary.copy(alpha = 0.35f)
                            } else {
                                appTheme.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .semantics(mergeDescendants = true) {}
                            .testTag("tab_freeze_timeout_badge")
                    ) {
                        Text(
                            text = if (uiState.tabFreezeEnabled) "$freezeMinutes min" else "Off ($freezeMinutes min)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.tabFreezeEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Slider(
                    value = freezeMinutes.toFloat(),
                    onValueChange = { raw ->
                        onTabFreezeTimeoutMinutesChange(
                            raw.roundToInt().coerceIn(
                                com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                                com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES
                            )
                        )
                    },
                    valueRange = com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES.toFloat()..
                        com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES.toFloat(),
                    steps = com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES -
                        com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES - 1,
                    enabled = uiState.tabFreezeEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("slider_tab_freeze_timeout"),
                    colors = SliderDefaults.colors(
                        thumbColor = appTheme.primary,
                        activeTrackColor = appTheme.primary,
                        inactiveTrackColor = appTheme.primary.copy(alpha = 0.22f),
                        activeTickColor = Color.White.copy(alpha = 0.9f),
                        inactiveTickColor = appTheme.primary.copy(alpha = 0.7f),
                        disabledThumbColor = appTheme.onSurfaceVariant.copy(alpha = 0.55f),
                        disabledActiveTrackColor = appTheme.onSurfaceVariant.copy(alpha = 0.28f),
                        disabledInactiveTrackColor = appTheme.onSurfaceVariant.copy(alpha = 0.14f)
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES} min",
                        fontSize = 10.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    Text(
                        text = "5 min",
                        fontSize = 10.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    Text(
                        text = "${com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES} min",
                        fontSize = 10.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.tab_freeze_desc),
                    fontSize = 11.sp,
                    color = appTheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsIconToggleRow(
                title = "Background running tabs",
                checked = uiState.runningTabLimitEnabled,
                onCheckedChange = onToggleRunningTabLimit,
                icon = Icons.Filled.Bolt,
                iconTint = Color(0xFFF59E0B),
                modifier = Modifier.testTag("toggle_running_tab_limit")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(start = 46.dp, top = 2.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Custom running tab limit",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (uiState.runningTabLimitEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                    )
                    Text(
                        text = "Max tabs kept active in background",
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box {
                    BouncyOutlinedButton(
                        onClick = { showRunningTabsDropdown = true },
                        enabled = uiState.runningTabLimitEnabled,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_running_tab_limit_btn")
                    ) {
                        Text(
                            text = selectedLimit.toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (uiState.runningTabLimitEnabled) appTheme.onSurface else appTheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Select background running tabs limit",
                            tint = if (uiState.runningTabLimitEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    BrowsonDropdownMenu(
                        expanded = showRunningTabsDropdown,
                        onDismissRequest = { showRunningTabsDropdown = false }
                    ) {
                        (1..10).forEach { count ->
                            val isSelected = selectedLimit == count
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        text = "$count ${if (count == 1) "tab" else "tabs"}",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) appTheme.primary else appTheme.onSurface
                                    )
                                },
                                onClick = {
                                    showRunningTabsDropdown = false
                                    onRunningTabLimitCountChange(count)
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = appTheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(6.dp))
            SettingsIconToggleRow(
                title = "Group tabs",
                checked = uiState.tabGroupingEnabled,
                onCheckedChange = onToggleTabGrouping,
                icon = Icons.Filled.FolderOpen,
                iconTint = Color(0xFF0284C7),
                modifier = Modifier.testTag("toggle_tab_grouping")
            )
            Text(
                text = "When off, dragging tabs only moves and repositions them without creating groups.",
                fontSize = 11.sp,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 46.dp, bottom = 4.dp)
            )
        }
    }
}

internal fun LazyListScope.settingsDownloadManagerSubPage(
    context: Context,
    uiState: BrowserUiState,
    onToggleWifiOnlyDownloads: (Boolean) -> Unit,
    onToggleShowDownloadPreview: (Boolean) -> Unit,
    onMaxConcurrentDownloadsChange: (Int) -> Unit,
    onChooseCustomDownloadFolder: () -> Unit,
    onResetDefaultDownloadFolder: () -> Unit,
    onToggleMultiThreadDownloads: (Boolean) -> Unit,
    onMultiThreadCountChange: (Int) -> Unit,
    onDownloadSpeedLimitChange: (Int) -> Unit = {},
    onTogglePopupDownloadMenu: (Boolean) -> Unit = {}
) {
    item {
        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_wifi")
        ) {
            SettingsIconToggleRow(
                title = stringResource(R.string.download_wifi_only),
                subtitle = stringResource(R.string.download_wifi_only_desc),
                checked = uiState.wifiOnlyDownloads,
                onCheckedChange = onToggleWifiOnlyDownloads,
                icon = Icons.Filled.Wifi,
                iconTint = Color(0xFF0284C7),
                modifier = Modifier.testTag("toggle_wifi_only_downloads")
            )
        }
    }
    item {
        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_preview")
        ) {
            SettingsIconToggleRow(
                title = stringResource(R.string.download_show_preview),
                subtitle = stringResource(R.string.download_show_preview_desc),
                checked = uiState.showDownloadPreview,
                onCheckedChange = onToggleShowDownloadPreview,
                icon = Icons.Filled.Download,
                iconTint = Color(0xFF059669),
                modifier = Modifier.testTag("toggle_show_download_preview")
            )
        }
    }
    item {
        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_popup")
        ) {
            SettingsIconToggleRow(
                title = stringResource(R.string.download_popup_menu),
                subtitle = stringResource(R.string.download_popup_menu_desc),
                checked = uiState.popupDownloadMenuEnabled,
                onCheckedChange = onTogglePopupDownloadMenu,
                icon = Icons.Filled.WebAsset,
                iconTint = Color(0xFF7C3AED),
                modifier = Modifier.testTag("toggle_popup_download_menu")
            )
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val concurrentLimit = BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(uiState.maxConcurrentDownloads)
        val concurrentLabel = if (concurrentLimit == BrowserDownloadManager.UNLIMITED_CONCURRENT_DOWNLOADS) {
            stringResource(R.string.download_concurrent_unlimited)
        } else {
            concurrentLimit.toString()
        }
        var showConcurrentDropdown by remember { mutableStateOf(false) }

        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_concurrent")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Speed,
                    tint = Color(0xFF10B981),
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.download_concurrent_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.download_concurrent_desc),
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Box {
                    BouncyOutlinedButton(
                        onClick = { showConcurrentDropdown = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_concurrent_downloads_btn")
                    ) {
                        Text(
                            text = concurrentLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.download_concurrent_title),
                            tint = appTheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    BrowsonDropdownMenu(
                        expanded = showConcurrentDropdown,
                        onDismissRequest = { showConcurrentDropdown = false }
                    ) {
                        BrowserDownloadManager.CONCURRENT_DOWNLOAD_OPTIONS.forEach { option ->
                            val optionLabel = if (option == BrowserDownloadManager.UNLIMITED_CONCURRENT_DOWNLOADS) {
                                stringResource(R.string.download_concurrent_unlimited)
                            } else {
                                option.toString()
                            }
                            val isSelected = concurrentLimit == option
                            BouncyDropdownMenuItem(
                                text = {
                                    Text(
                                        text = optionLabel,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) appTheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (isSelected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = appTheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    showConcurrentDropdown = false
                                    onMaxConcurrentDownloadsChange(option)
                                },
                                modifier = Modifier.testTag(
                                    "concurrent_download_option_${optionLabel.lowercase()}"
                                )
                            )
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val rawSpeedLimitKbps = BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(uiState.downloadSpeedLimitKbps)
        // Turtle Mode is managed from the Downloads screen, not in Download Settings.
        val speedLimitKbps = if (rawSpeedLimitKbps == BrowserDownloadManager.TURTLE_MODE_SPEED_LIMIT_KBPS) {
            BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS
        } else {
            rawSpeedLimitKbps
        }
        val minSliderKbps = BrowserDownloadManager.MIN_SLIDER_SPEED_LIMIT_KBPS
        val maxSliderKbps = BrowserDownloadManager.MAX_SLIDER_SPEED_LIMIT_KBPS
        val stepKbps = BrowserDownloadManager.SLIDER_STEP_SPEED_LIMIT_KBPS
        val sliderSteps = ((maxSliderKbps - minSliderKbps) / stepKbps) - 1
        var sliderPreviewKbps by remember(speedLimitKbps) {
            mutableStateOf(
                if (speedLimitKbps in minSliderKbps..maxSliderKbps) speedLimitKbps else maxSliderKbps
            )
        }
        var isDraggingSlider by remember { mutableStateOf(false) }
        val activeDisplayKbps = if (isDraggingSlider) sliderPreviewKbps else speedLimitKbps
        val speedLimitLabel = when (activeDisplayKbps) {
            BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS ->
                stringResource(R.string.download_speed_limit_unlimited)
            else -> BrowserDownloadManager.formatSpeedLimitLabel(activeDisplayKbps)
        }
        var showSpeedLimitDropdown by remember { mutableStateOf(false) }

        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_speed_limit")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SettingsIconBadge(
                        icon = Icons.Filled.Speed,
                        tint = Color(0xFFF59E0B),
                        size = 34.dp,
                        iconSize = 18.dp,
                        cornerRadius = 10.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.download_speed_limit_title),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.download_speed_limit_desc),
                            fontSize = 11.sp,
                            color = appTheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box {
                        BouncyOutlinedButton(
                            onClick = { showSpeedLimitDropdown = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_download_speed_limit_btn")
                        ) {
                            Text(
                                text = speedLimitLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = appTheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.download_speed_limit_title),
                                tint = appTheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        BrowsonDropdownMenu(
                            expanded = showSpeedLimitDropdown,
                            onDismissRequest = { showSpeedLimitDropdown = false }
                        ) {
                            BrowserDownloadManager.SETTINGS_SPEED_LIMIT_OPTIONS_KBPS.forEach { optionKbps ->
                                val optionLabel = when (optionKbps) {
                                    BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS ->
                                        stringResource(R.string.download_speed_limit_unlimited)
                                    else -> BrowserDownloadManager.formatSpeedLimitLabel(optionKbps)
                                }
                                val isSelected = speedLimitKbps == optionKbps
                                BouncyDropdownMenuItem(
                                    text = {
                                        Text(
                                            text = optionLabel,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) appTheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = appTheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        showSpeedLimitDropdown = false
                                        onDownloadSpeedLimitChange(optionKbps)
                                    },
                                    modifier = Modifier.testTag("speed_limit_option_${optionKbps}")
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(
                    modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
                    color = appTheme.cardBorder
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = BrowserDownloadManager.formatSpeedLimitLabel(minSliderKbps),
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                    Text(
                        text = speedLimitLabel,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeDisplayKbps == BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS) {
                            appTheme.onSurfaceVariant
                        } else {
                            appTheme.primary
                        },
                        modifier = Modifier.testTag("settings_download_speed_limit_slider_value")
                    )
                    Text(
                        text = BrowserDownloadManager.formatSpeedLimitLabel(maxSliderKbps),
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = sliderPreviewKbps.toFloat(),
                    onValueChange = { rawValue ->
                        isDraggingSlider = true
                        val snapped = (((rawValue - minSliderKbps) / stepKbps).roundToInt() * stepKbps + minSliderKbps)
                            .coerceIn(minSliderKbps, maxSliderKbps)
                        sliderPreviewKbps = snapped
                    },
                    onValueChangeFinished = {
                        isDraggingSlider = false
                        onDownloadSpeedLimitChange(sliderPreviewKbps)
                    },
                    valueRange = minSliderKbps.toFloat()..maxSliderKbps.toFloat(),
                    steps = sliderSteps,
                    colors = SliderDefaults.colors(
                        thumbColor = if (isDraggingSlider || speedLimitKbps in minSliderKbps..maxSliderKbps) {
                            appTheme.primary
                        } else {
                            appTheme.onSurfaceVariant
                        },
                        activeTrackColor = if (isDraggingSlider || speedLimitKbps in minSliderKbps..maxSliderKbps) {
                            appTheme.primary
                        } else {
                            appTheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                        inactiveTrackColor = appTheme.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_download_speed_limit_slider")
                )
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val resolvedLocationDisplay by produceState(
            initialValue = BrowserDownloadManager.formatStorageLocationPreview(
                directoryType = uiState.downloadDirectoryType,
                treeUri = uiState.downloadTreeUri,
                locationLabel = uiState.downloadLocationLabel
            ),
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
            title = "Download Folder",
            subtitle = "Save location",
            icon = Icons.Filled.Folder,
            iconTint = Color(0xFFD97706),
            modifier = Modifier.testTag("download_menu_location")
        ) {
            Text(
                text = resolvedLocationDisplay,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("settings_download_location_text")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BouncyOutlinedButton(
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
                    BouncyOutlinedButton(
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
        val appTheme = LocalAppTheme.current
        val threadCount = BrowserDownloadManager.sanitizeMultiThreadCount(uiState.multiThreadCount)
        val multiEnabled = uiState.multiThreadEnabled
        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_multi_thread")
        ) {
            SettingsIconToggleRow(
                title = stringResource(R.string.download_multi_thread_title),
                checked = multiEnabled,
                onCheckedChange = onToggleMultiThreadDownloads,
                icon = Icons.Filled.Bolt,
                iconTint = Color(0xFF8B5CF6),
                modifier = Modifier.testTag("toggle_multi_thread_downloads")
            )
            Text(
                text = stringResource(R.string.download_multi_thread_desc),
                fontSize = 11.sp,
                color = appTheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 46.dp, bottom = 6.dp)
            )
            HorizontalDivider(color = appTheme.cardBorder)
            Spacer(modifier = Modifier.height(10.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (multiEnabled) 1f else 0.5f)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.download_multi_thread_threads_label),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = appTheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (multiEnabled) {
                            appTheme.primary.copy(alpha = 0.14f)
                        } else {
                            appTheme.onSurfaceVariant.copy(alpha = 0.12f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (multiEnabled) {
                                appTheme.primary.copy(alpha = 0.35f)
                            } else {
                                appTheme.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .semantics(mergeDescendants = true) {}
                            .testTag("multi_thread_count_badge")
                    ) {
                        Text(
                            text = if (multiEnabled) {
                                if (threadCount == 1) "1 thread" else "$threadCount threads"
                            } else {
                                stringResource(R.string.download_multi_thread_off)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (multiEnabled) appTheme.primary else appTheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Slider(
                    value = threadCount.toFloat(),
                    onValueChange = { raw ->
                        onMultiThreadCountChange(
                            BrowserDownloadManager.sanitizeMultiThreadCount(raw.roundToInt())
                        )
                    },
                    valueRange = BrowserDownloadManager.MIN_MULTI_THREAD_COUNT.toFloat()..
                        BrowserDownloadManager.MAX_MULTI_THREAD_COUNT.toFloat(),
                    steps = BrowserDownloadManager.MAX_MULTI_THREAD_COUNT -
                        BrowserDownloadManager.MIN_MULTI_THREAD_COUNT - 1,
                    enabled = multiEnabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multi_thread_slider"),
                    colors = SliderDefaults.colors(
                        thumbColor = appTheme.primary,
                        activeTrackColor = appTheme.primary,
                        inactiveTrackColor = appTheme.primary.copy(alpha = 0.22f),
                        activeTickColor = Color.White.copy(alpha = 0.9f),
                        inactiveTickColor = appTheme.primary.copy(alpha = 0.7f),
                        disabledThumbColor = appTheme.onSurfaceVariant.copy(alpha = 0.55f),
                        disabledActiveTrackColor = appTheme.onSurfaceVariant.copy(alpha = 0.28f),
                        disabledInactiveTrackColor = appTheme.onSurfaceVariant.copy(alpha = 0.14f)
                    )
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    (BrowserDownloadManager.MIN_MULTI_THREAD_COUNT..BrowserDownloadManager.MAX_MULTI_THREAD_COUNT).forEach { step ->
                        val isActiveDot = multiEnabled && step <= threadCount
                        val isSelectedDot = multiEnabled && step == threadCount
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .widthIn(min = 48.dp)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable(enabled = multiEnabled, pressedScale = 0.86f) {
                                    onMultiThreadCountChange(step)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("multi_thread_dot_$step")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isSelectedDot) 10.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isActiveDot) appTheme.primary
                                        else appTheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    )
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = step.toString(),
                                fontSize = 12.sp,
                                fontWeight = if (isSelectedDot) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelectedDot) appTheme.primary else appTheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
    item {
        val appTheme = LocalAppTheme.current
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        var isUnrestricted by remember {
            mutableStateOf(
                runCatching {
                    val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                    pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                }.getOrDefault(false)
            )
        }
        DisposableEffect(lifecycleOwner, context) {
            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    isUnrestricted = runCatching {
                        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
                    }.getOrDefault(false)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val statusText = if (isUnrestricted) {
            stringResource(R.string.download_background_desc_unrestricted)
        } else {
            stringResource(R.string.download_background_desc_optimized)
        }
        SettingsOptionCard(
            modifier = Modifier.testTag("download_menu_background_protection")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SettingsIconBadge(
                    icon = Icons.Filled.Shield,
                    tint = if (isUnrestricted) Color(0xFF10B981) else Color(0xFFF59E0B),
                    size = 34.dp,
                    iconSize = 18.dp,
                    cornerRadius = 10.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.download_background_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = appTheme.onSurface
                    )
                    Text(
                        text = statusText,
                        fontSize = 11.sp,
                        color = appTheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (isUnrestricted) {
                    Surface(
                        color = Color(0xFF10B981).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.download_background_status_active),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF10B981),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    BouncyOutlinedButton(
                        onClick = {
                            val opened = runCatching {
                                val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                context.startActivity(intent)
                                true
                            }.getOrDefault(false)
                            if (!opened) {
                                runCatching {
                                    val fallback = Intent(
                                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    ).apply {
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(fallback)
                                }
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_battery_optimization_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.download_background_action_open),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = appTheme.primary
                        )
                    }
                }
            }
        }
    }
}

internal fun LazyListScope.settingsSmartFeaturesSubPage(
    uiState: BrowserUiState,
    onRefreshSmartCacheStats: () -> Unit,
    onToggleSmartCache: (Boolean) -> Unit,
    onToggleClearUnnecessaryCacheOnExit: (Boolean) -> Unit,
    onCleanUnnecessaryCacheNow: () -> Unit,
    onDeepCleanCacheNow: () -> Unit = {}
) {
    item {
        val appTheme = LocalAppTheme.current
        LaunchedEffect(Unit) {
            onRefreshSmartCacheStats()
        }
        val stats = uiState.smartCacheStats
        fun formatCacheSize(bytes: Long): String {
            val b = bytes.coerceAtLeast(0L)
            return when {
                b >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", b / (1024.0 * 1024.0))
                b >= 1024L -> "${b / 1024L} KB"
                else -> "$b B"
            }
        }
        var pendingCleanIsDeep by remember { mutableStateOf<Boolean?>(null) }
        SettingsOptionCard {
            SettingsIconToggleRow(
                title = stringResource(R.string.smart_cache_enabled_title),
                subtitle = stringResource(R.string.smart_cache_enabled_desc),
                checked = uiState.smartCacheEnabled,
                onCheckedChange = onToggleSmartCache,
                icon = Icons.Filled.Speed,
                iconTint = Color(0xFF0D9488),
                modifier = Modifier.testTag("toggle_smart_cache")
            )
            HorizontalDivider(color = appTheme.cardBorder)
            SettingsIconToggleRow(
                title = stringResource(R.string.smart_cache_exit_clean_title),
                subtitle = stringResource(R.string.smart_cache_exit_clean_desc),
                checked = uiState.clearUnnecessaryCacheOnExit,
                onCheckedChange = onToggleClearUnnecessaryCacheOnExit,
                icon = Icons.Filled.DeleteSweep,
                iconTint = Color(0xFF2563EB),
                modifier = Modifier.testTag("toggle_clear_cache_on_exit")
            )
            if (stats.cleanList.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Smart Cache Clean List",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface,
                    modifier = Modifier.testTag("smart_cache_clean_list_header")
                )
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(0.8.dp, appTheme.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_cache_clean_list")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        stats.cleanList.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .testTag("smart_cache_clean_item_${item.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.isDeepCleanOnly) Icons.Filled.CleaningServices else Icons.Filled.DeleteSweep,
                                    contentDescription = null,
                                    tint = if (item.isDeepCleanOnly) appTheme.onSurfaceVariant else appTheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = appTheme.onSurface
                                    )
                                    Text(
                                        text = item.detail,
                                        fontSize = 10.5.sp,
                                        lineHeight = 13.sp,
                                        color = appTheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatCacheSize(item.sizeBytes),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (item.sizeBytes > 0L) appTheme.onSurface else appTheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (item.isDeepCleanOnly) "Deep only" else "On exit",
                                        fontSize = 9.5.sp,
                                        color = if (item.isDeepCleanOnly) appTheme.onSurfaceVariant else appTheme.primary
                                    )
                                }
                            }
                            if (index < stats.cleanList.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = appTheme.cardBorder.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(horizontal = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BouncyOutlinedButton(
                    onClick = { pendingCleanIsDeep = false },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("clean_unnecessary_cache_now_btn")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.smart_cache_clean_now),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                BouncyOutlinedButton(
                    onClick = { pendingCleanIsDeep = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("deep_clean_cache_btn")
                ) {
                    Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.smart_cache_deep_clean),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }

        pendingCleanIsDeep?.let { isDeep ->
            val itemsToClear = remember(stats.cleanList, isDeep) {
                val filtered = if (isDeep) {
                    stats.cleanList
                } else {
                    stats.cleanList.filter { !it.isDeepCleanOnly }
                }
                filtered.ifEmpty {
                    val base = listOf(
                        com.example.webview.SmartCleanCategoryItem(
                            id = "orphan_smart_cache",
                            title = "Closed-tab & expired page snapshots",
                            detail = "Smart cache for closed tabs, >7-day old or over-cap pages"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "orphan_previews",
                            title = "Closed-tab preview thumbnails",
                            detail = "Saved tab images for tabs that are no longer open"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "share_screenshots",
                            title = "Temp share screenshots",
                            detail = "One-time PNG files created for sharing"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "blob_temp",
                            title = "Temp blob data & old blob files",
                            detail = "Session-only blob storage and blob downloads older than 24h"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "crash_metrics",
                            title = "Crash logs, metrics & Chromium temp",
                            detail = "Crashpad dumps, BrowserMetrics, and empty variations seeds"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "http_temp",
                            title = "WebView HTTP temp cache",
                            detail = "Incomplete or temporary HTTP cache staging files"
                        ),
                        com.example.webview.SmartCleanCategoryItem(
                            id = "old_root_temp",
                            title = "Old temp cache files (24h+)",
                            detail = "Loose temporary files older than 24 hours"
                        )
                    )
                    if (isDeep) {
                        base + listOf(
                            com.example.webview.SmartCleanCategoryItem(
                                id = "shader_code_cache",
                                title = "GPU, Shader & Code cache",
                                detail = "Compiled graphics shaders and JS/WASM code cache",
                                sizeBytes = stats.deepCleanableBytes,
                                isDeepCleanOnly = true
                            ),
                            com.example.webview.SmartCleanCategoryItem(
                                id = "sw_shared_dict",
                                title = "Service Worker cache & Shared Dictionary",
                                detail = "Cached web app assets and shared compression dictionaries",
                                isDeepCleanOnly = true
                            )
                        )
                    } else {
                        base
                    }
                }
            }
            val totalClearBytes = if (isDeep) {
                stats.unnecessaryCacheBytes + stats.deepCleanableBytes
            } else {
                stats.unnecessaryCacheBytes
            }
            AlertDialog(
                onDismissRequest = { pendingCleanIsDeep = null },
                containerColor = appTheme.surface,
                titleContentColor = appTheme.onSurface,
                textContentColor = appTheme.onSurfaceVariant,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.testTag(if (isDeep) "deep_clean_confirm_dialog" else "smart_clean_confirm_dialog"),
                icon = {
                    Icon(
                        imageVector = if (isDeep) Icons.Filled.CleaningServices else Icons.Filled.DeleteSweep,
                        contentDescription = null,
                        tint = appTheme.primary,
                        modifier = Modifier.size(26.dp)
                    )
                },
                title = {
                    Text(
                        text = stringResource(
                            if (isDeep) R.string.smart_cache_deep_clean else R.string.smart_cache_clean_now
                        ),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(
                                if (isDeep) {
                                    R.string.smart_cache_deep_clean_dialog_desc
                                } else {
                                    R.string.smart_cache_smart_clean_dialog_desc
                                }
                            ) + " (${formatCacheSize(totalClearBytes)})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = appTheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = appTheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(0.8.dp, appTheme.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cache_clean_dialog_items_list")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                itemsToClear.forEachIndexed { index, item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CheckCircle,
                                            contentDescription = null,
                                            tint = if (item.isDeepCleanOnly) appTheme.onSurfaceVariant else appTheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = appTheme.onSurface
                                            )
                                            Text(
                                                text = item.detail,
                                                fontSize = 10.5.sp,
                                                lineHeight = 13.sp,
                                                color = appTheme.onSurfaceVariant
                                            )
                                        }
                                        if (stats.cleanList.isNotEmpty()) {
                                            Text(
                                                text = formatCacheSize(item.sizeBytes),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (item.sizeBytes > 0L) appTheme.onSurface else appTheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (index < itemsToClear.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = appTheme.cardBorder.copy(alpha = 0.7f),
                                            modifier = Modifier.padding(horizontal = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = stringResource(R.string.smart_cache_keeps_safe_note),
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val deep = isDeep
                            pendingCleanIsDeep = null
                            if (deep) {
                                onDeepCleanCacheNow()
                            } else {
                                onCleanUnnecessaryCacheNow()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = appTheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag(if (isDeep) "deep_clean_confirm_btn" else "smart_clean_confirm_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.smart_cache_confirm_clean_btn),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                dismissButton = {
                    BouncyTextButton(
                        onClick = { pendingCleanIsDeep = null },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("cache_clean_cancel_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.smart_cache_confirm_cancel_btn),
                            color = appTheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    }
}

internal fun LazyListScope.settingsBrowserControlsSubPage(
    uiState: BrowserUiState,
    onToggleDesktopMode: (Boolean) -> Unit,
    onViewModeChange: (com.example.model.BrowserViewMode) -> Unit = { mode ->
        onToggleDesktopMode(mode == com.example.model.BrowserViewMode.DESKTOP)
    },
    onToggleFullscreen: () -> Unit,
    onTogglePullToRefresh: (Boolean) -> Unit,
    onToggleSwipeToolbarTabs: (Boolean) -> Unit,
    onExternalAppLinkModeChange: (ExternalAppLinkMode) -> Unit
) {
    item {
        val appTheme = LocalAppTheme.current
        SettingsOptionCard(
            title = "Page & Viewing Controls",
            icon = Icons.Filled.Devices,
            iconTint = Color(0xFF2563EB)
        ) {
            Text(
                text = "View Mode",
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = appTheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Choose browser and webpage layout.",
                fontSize = 12.sp,
                color = appTheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("view_mode_pill_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val options = listOf(
                    Triple(com.example.model.BrowserViewMode.MOBILE, "Mobile", Icons.Filled.PhoneAndroid),
                    Triple(com.example.model.BrowserViewMode.TABLET, "Tablet", Icons.Filled.TabletAndroid),
                    Triple(com.example.model.BrowserViewMode.DESKTOP, "Desktop", Icons.Filled.DesktopWindows)
                )
                options.forEach { (mode, label, icon) ->
                    val selected = uiState.viewMode == mode
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) appTheme.primary.copy(alpha = 0.16f) else appTheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) appTheme.primary else appTheme.cardBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(
                                role = androidx.compose.ui.semantics.Role.Tab,
                                onClickLabel = "$label view mode"
                            ) { onViewModeChange(mode) }
                            .testTag("view_mode_${mode.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = label,
                                tint = if (selected) appTheme.primary else appTheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = label,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) appTheme.primary else appTheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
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
        val appTheme = LocalAppTheme.current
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
        val appTheme = LocalAppTheme.current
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
                            .bouncyClickable(pressedScale = 0.96f) { onExternalAppLinkModeChange(mode) }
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

internal fun LazyListScope.settingsDeveloperAboutSubPage(
    onResetAllSettings: () -> Unit
) {
    item {
        val appTheme = LocalAppTheme.current
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = appTheme.cardBg),
            elevation = CardDefaults.cardElevation(defaultElevation = if (appTheme.isDark || appTheme.isAmoled) 0.dp else 1.dp),
            border = BorderStroke(1.dp, appTheme.cardBorder)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painter = painterResource(id = R.drawable.img_developer_profile),
                    contentDescription = "Vilson Sonkar profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(2.dp, appTheme.primary.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                        .testTag("developer_profile_photo")
                )
                Spacer(modifier = Modifier.height(12.dp))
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
            title = "Maintenance",
            icon = Icons.Filled.RestartAlt,
            iconTint = Color(0xFFE53935)
        ) {
            BouncyButton(
                onClick = {
                    onResetAllSettings()
                    AppNotificationBus.show("All settings restored to defaults")
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935).copy(alpha = 0.12f), contentColor = Color(0xFFE53935)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset All Settings to Defaults", fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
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
    val itemCardBg = when {
        appTheme.isAmoled -> Color(0xFF141418)
        appTheme.isDark -> appTheme.surfaceVariant
        else -> appTheme.surfaceVariant
    }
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
                    BouncyButton(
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

internal enum class ToolDragSide {
    LEFT,
    RIGHT
}

internal fun resolveToolDragHoverSide(relativePos: Float): ToolDragSide =
    if (relativePos.coerceIn(0f, 1f) < 0.5f) ToolDragSide.LEFT else ToolDragSide.RIGHT

internal fun computeToolReorderTargetIndex(
    fromIndex: Int,
    targetIndex: Int,
    side: ToolDragSide,
    itemCount: Int
): Int? {
    if (itemCount <= 1 || fromIndex !in 0 until itemCount || targetIndex !in 0 until itemCount || fromIndex == targetIndex) {
        return null
    }
    val remainingTargetIdx = if (fromIndex < targetIndex) targetIndex - 1 else targetIndex
    val insertIdx = (if (side == ToolDragSide.RIGHT) remainingTargetIdx + 1 else remainingTargetIdx)
        .coerceIn(0, itemCount - 1)
    return insertIdx.takeIf { it != fromIndex }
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
    val appTheme = LocalAppTheme.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val currentToolIds by rememberUpdatedState(toolIds)
    val currentOnReorder by rememberUpdatedState(onReorder)

    val tileBoundsMap = remember { mutableMapOf<String, Rect>() }
    var draggedToolId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredTargetId by remember { mutableStateOf<String?>(null) }
    var hoverSide by remember { mutableStateOf<ToolDragSide?>(null) }

    val expandMarginPx = with(density) { 6.dp.toPx() }
    val slotCenters = toolIds.map { id -> tileBoundsMap[id]?.center }
    val hasAllCenters = slotCenters.all { it != null }
    val previewInsertIdx = run {
        val src = draggedToolId ?: return@run null
        val tgt = hoveredTargetId ?: return@run null
        val side = hoverSide ?: return@run null
        val fromIdx = currentToolIds.indexOf(src)
        val tgtIdx = currentToolIds.indexOf(tgt)
        computeToolReorderTargetIndex(
            fromIndex = fromIdx,
            targetIndex = tgtIdx,
            side = side,
            itemCount = currentToolIds.size
        )
    }

    fun clearDragState() {
        draggedToolId = null
        dragOffset = Offset.Zero
        hoveredTargetId = null
        hoverSide = null
    }

    fun updateHoverTarget(sourceId: String, rootPos: Offset) {
        val ids = currentToolIds
        val fromIdx = ids.indexOf(sourceId)
        if (fromIdx == -1) {
            hoveredTargetId = null
            hoverSide = null
            return
        }

        var bestTargetId: String? = null
        var bestRect: Rect? = null
        var bestDistSq = Float.MAX_VALUE
        for ((targetId, rect) in tileBoundsMap) {
            if (targetId == sourceId || targetId !in ids) continue
            val expanded = Rect(
                left = rect.left - expandMarginPx,
                top = rect.top - expandMarginPx,
                right = rect.right + expandMarginPx,
                bottom = rect.bottom + expandMarginPx
            )
            if (expanded.contains(rootPos)) {
                val dx = rootPos.x - rect.center.x
                val dy = rootPos.y - rect.center.y
                val distSq = dx * dx + dy * dy
                if (distSq < bestDistSq) {
                    bestDistSq = distSq
                    bestTargetId = targetId
                    bestRect = rect
                }
            }
        }

        if (bestTargetId != null && bestRect != null && bestRect.width > 0f) {
            val relativePos = ((rootPos.x - bestRect.left) / bestRect.width).coerceIn(0f, 1f)
            val candidateSide = resolveToolDragHoverSide(relativePos)
            val tgtIdx = ids.indexOf(bestTargetId)
            val resolvedToIdx = computeToolReorderTargetIndex(
                fromIndex = fromIdx,
                targetIndex = tgtIdx,
                side = candidateSide,
                itemCount = ids.size
            )
            if (resolvedToIdx != null) {
                hoveredTargetId = bestTargetId
                hoverSide = candidateSide
            } else {
                hoveredTargetId = null
                hoverSide = null
            }
            return
        }

        val rowCandidates = tileBoundsMap.entries.filter { (targetId, rect) ->
            targetId != sourceId &&
                targetId in ids &&
                rootPos.y >= rect.top - expandMarginPx &&
                rootPos.y <= rect.bottom + expandMarginPx
        }
        val firstOnRow = rowCandidates.minByOrNull { it.value.left }
        val lastOnRow = rowCandidates.maxByOrNull { it.value.right }
        when {
            firstOnRow != null && rootPos.x < firstOnRow.value.left -> {
                val tgtIdx = ids.indexOf(firstOnRow.key)
                if (computeToolReorderTargetIndex(fromIdx, tgtIdx, ToolDragSide.LEFT, ids.size) != null) {
                    hoveredTargetId = firstOnRow.key
                    hoverSide = ToolDragSide.LEFT
                } else {
                    hoveredTargetId = null
                    hoverSide = null
                }
            }
            lastOnRow != null && rootPos.x > lastOnRow.value.right -> {
                val tgtIdx = ids.indexOf(lastOnRow.key)
                if (computeToolReorderTargetIndex(fromIdx, tgtIdx, ToolDragSide.RIGHT, ids.size) != null) {
                    hoveredTargetId = lastOnRow.key
                    hoverSide = ToolDragSide.RIGHT
                } else {
                    hoveredTargetId = null
                    hoverSide = null
                }
            }
            else -> {
                hoveredTargetId = null
                hoverSide = null
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        toolIds.chunked(3).forEach { rowIds ->
            val rowHasDragged = draggedToolId != null && draggedToolId in rowIds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (rowHasDragged) 10f else 1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rowIds.forEach { toolId ->
                    val tool = BrowserToolCatalog.getTool(toolId)
                    val isBeingDragged = draggedToolId == toolId
                    val fromIdx = if (draggedToolId != null) toolIds.indexOf(draggedToolId) else -1
                    val myIdx = toolIds.indexOf(toolId)
                    val isDropSpaceSlot = previewInsertIdx != null && myIdx == previewInsertIdx
                    val targetShift = if (!isBeingDragged && previewInsertIdx != null && fromIdx != -1 && hasAllCenters) {
                        com.example.ui.components.computeDisplacedSlotOffset(
                            itemIndex = myIdx,
                            fromIndex = fromIdx,
                            toIndex = previewInsertIdx,
                            slotCenters = slotCenters.map { it!! }
                        )
                    } else {
                        Offset.Zero
                    }
                    val animatedShift by androidx.compose.animation.core.animateOffsetAsState(
                        targetValue = targetShift,
                        animationSpec = appTheme.motionSpec(
                            baseMs = 180,
                            dampingRatio = 0.80f,
                            baseStiffness = 460f
                        ),
                        label = "tool_grid_slot_shift"
                    )
                    var slotRootOrigin by remember(toolId) { mutableStateOf(Offset.Zero) }

                    DisposableEffect(toolId) {
                        onDispose {
                            tileBoundsMap.remove(toolId)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .zIndex(if (isBeingDragged) 20f else 1f)
                            .onGloballyPositioned { coords ->
                                slotRootOrigin = coords.positionInRoot()
                                tileBoundsMap[toolId] = coords.boundsInRoot()
                            }
                            .then(
                                if (enableDragReorder) {
                                    Modifier.pointerInput(toolId, enableDragReorder) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                draggedToolId = toolId
                                                dragOffset = Offset.Zero
                                                hoveredTargetId = null
                                                hoverSide = null
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffset += dragAmount
                                                val currentId = draggedToolId ?: return@detectDragGesturesAfterLongPress
                                                updateHoverTarget(
                                                    sourceId = currentId,
                                                    rootPos = slotRootOrigin + change.position
                                                )
                                            },
                                            onDragEnd = {
                                                val sourceId = draggedToolId
                                                val targetId = hoveredTargetId
                                                val side = hoverSide
                                                val ids = currentToolIds
                                                clearDragState()
                                                if (sourceId != null && targetId != null && side != null) {
                                                    val fromIdx = ids.indexOf(sourceId)
                                                    val tgtIdx = ids.indexOf(targetId)
                                                    val toIdx = computeToolReorderTargetIndex(
                                                        fromIndex = fromIdx,
                                                        targetIndex = tgtIdx,
                                                        side = side,
                                                        itemCount = ids.size
                                                    )
                                                    if (toIdx != null && toIdx != fromIdx) {
                                                        currentOnReorder(fromIdx, toIdx)
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                clearDragState()
                                            }
                                        )
                                    }
                                } else Modifier
                            )
                            .testTag("${tagPrefix}_${tool.id}")
                    ) {
                        if (isDropSpaceSlot) {
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accentTint.copy(alpha = 0.08f))
                                    .border(1.5.dp, accentTint.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .zIndex(0f)
                                    .testTag("tool_drop_space_${tool.id}")
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    translationX = if (isBeingDragged) dragOffset.x else animatedShift.x
                                    translationY = if (isBeingDragged) dragOffset.y else animatedShift.y
                                    scaleX = if (isBeingDragged) 1.08f else 1f
                                    scaleY = if (isBeingDragged) 1.08f else 1f
                                    shadowElevation = if (isBeingDragged) 12f else 0f
                                }
                        ) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(3f / 2f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        if (isBeingDragged) 2.dp else 1.dp,
                                        if (isBeingDragged) accentTint else appTheme.cardBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .let { if (onCardClick != null) it.bouncyClickable { onCardClick(toolId) } else it },
                                color = if (isBeingDragged) accentTint.copy(alpha = 0.22f) else cardBgColor,
                                shape = RoundedCornerShape(14.dp),
                                tonalElevation = 0.dp,
                                shadowElevation = 0.dp
                            ) {
                                val isClearDataTool = tool.id == "clear_data"
                                val iconBadgeBg = when {
                                    isClearDataTool && appTheme.isAmoled -> ClearDataBgAmoled
                                    isClearDataTool && appTheme.isDark -> ClearDataBgDark
                                    isClearDataTool -> ClearDataBgLight
                                    appTheme.isAmoled -> Color(0xFF202026)
                                    appTheme.isDark -> appTheme.surface
                                    else -> appTheme.surface
                                }
                                val iconTint = if (isClearDataTool) {
                                    if (appTheme.isDark) ClearDataRedDark else ClearDataRedLight
                                } else {
                                    primaryTextColor
                                }
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(iconBadgeBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = tool.icon,
                                            contentDescription = null,
                                            tint = iconTint,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        tool.label,
                                        fontSize = 10.5.sp,
                                        lineHeight = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(48.dp)
                                    .bouncyClickable(pressedScale = 0.88f) { onBadgeClick(toolId) }
                                    .testTag(if (isTopBox) "remove_badge_${tool.id}" else "add_badge_${tool.id}"),
                                contentAlignment = Alignment.TopEnd
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(3.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        badgeIcon,
                                        contentDescription = "$badgeContentDesc ${tool.label}",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                repeat((3 - rowIds.size).coerceAtLeast(0)) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
