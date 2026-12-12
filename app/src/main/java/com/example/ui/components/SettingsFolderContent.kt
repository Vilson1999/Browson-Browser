package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.blocker.BlockerSettingsState
import com.example.network.DnsProvider
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMainFolder
import com.example.ui.SettingsMenuPage
import com.example.ui.ThemeMode

fun LazyListScope.settingsRootItems(
    uiState: BrowserUiState,
    blockerState: BlockerSettingsState,
    onOpenFolder: (SettingsMainFolder) -> Unit,
    onOpenSubPage: (SettingsMenuPage) -> Unit
) {
    val themeLabel = when {
        uiState.amoledMode && uiState.themeMode != ThemeMode.LIGHT -> "AMOLED"
        uiState.themeMode == ThemeMode.DARK -> "Dark"
        uiState.themeMode == ThemeMode.LIGHT -> "Light"
        else -> "Auto"
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_folder_general),
            subtitle = stringResource(R.string.settings_folder_general_desc),
            icon = Icons.Filled.Tune,
            iconTint = Color(0xFF2563EB),
            onClick = { onOpenFolder(SettingsMainFolder.GENERAL) },
            testTag = SettingsMainFolder.GENERAL.testTag
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_appearance),
            subtitle = stringResource(R.string.settings_appearance_desc),
            icon = Icons.Filled.Palette,
            iconTint = Color(0xFF7C3AED),
            trailingValue = themeLabel,
            onClick = { onOpenSubPage(SettingsMenuPage.APPEARANCE) },
            testTag = "settings_menu_appearance"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_folder_toolbars),
            subtitle = stringResource(R.string.settings_folder_toolbars_desc),
            icon = Icons.Filled.Apps,
            iconTint = Color(0xFF0D9488),
            onClick = { onOpenFolder(SettingsMainFolder.TOOLBARS) },
            testTag = SettingsMainFolder.TOOLBARS.testTag
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_folder_privacy),
            subtitle = stringResource(R.string.settings_folder_privacy_desc),
            icon = Icons.Filled.Shield,
            iconTint = Color(0xFF059669),
            trailingValue = if (blockerState.anyBlockerEnabled) "On" else "Off",
            onClick = { onOpenFolder(SettingsMainFolder.PRIVACY) },
            testTag = SettingsMainFolder.PRIVACY.testTag
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_folder_files),
            subtitle = stringResource(R.string.settings_folder_files_desc),
            icon = Icons.Filled.FolderOpen,
            iconTint = Color(0xFFD97706),
            onClick = { onOpenFolder(SettingsMainFolder.FILES) },
            testTag = SettingsMainFolder.FILES.testTag
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_about),
            subtitle = stringResource(R.string.settings_folder_about_desc),
            icon = Icons.Filled.Info,
            iconTint = Color(0xFF4F46E5),
            trailingValue = "v${BuildConfig.VERSION_NAME}",
            onClick = { onOpenSubPage(SettingsMenuPage.DEVELOPER_ABOUT) },
            testTag = "settings_menu_about"
        )
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
}

fun LazyListScope.settingsFolderItems(
    folder: SettingsMainFolder,
    uiState: BrowserUiState,
    blockerState: BlockerSettingsState,
    onOpenSubPage: (SettingsMenuPage) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenPrivacyDashboard: () -> Unit,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)?
) {
    val activeDnsLabel = uiState.customDnsServers
        .firstOrNull { it.id == uiState.activeCustomDnsId }
        ?.name
        ?: if (uiState.dnsProvider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE.label else uiState.dnsProvider.label

    when (folder) {
        SettingsMainFolder.GENERAL -> {
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_home_screen),
                    subtitle = "Startup restore, sections & scroll hide",
                    icon = Icons.Filled.Home,
                    iconTint = Color(0xFF10B981),
                    trailingValue = uiState.sessionRestoreMode.label,
                    onClick = { onOpenSubPage(SettingsMenuPage.HOME_SCREEN) },
                    testTag = "settings_menu_home_screen"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_search_engine),
                    subtitle = stringResource(R.string.settings_search_engine_desc),
                    icon = Icons.Filled.Search,
                    iconTint = Color(0xFF2563EB),
                    trailingValue = uiState.defaultSearchEngine,
                    onClick = { onOpenSubPage(SettingsMenuPage.SEARCH) },
                    testTag = "settings_menu_search"
                )
            }
            item {
                SettingsMenuCard(
                    title = "Browser Controls",
                    subtitle = "Desktop mode, fullscreen, gestures & links",
                    icon = Icons.Filled.TouchApp,
                    iconTint = Color(0xFF6366F1),
                    trailingValue = if (uiState.desktopMode) "Desktop" else "Mobile",
                    onClick = { onOpenSubPage(SettingsMenuPage.BROWSER_CONTROLS) },
                    testTag = "settings_menu_accessibility"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_webpage_zoom),
                    subtitle = stringResource(R.string.settings_webpage_zoom_desc),
                    icon = Icons.Filled.ZoomIn,
                    iconTint = Color(0xFF0891B2),
                    trailingValue = if (uiState.webZoomPercent == 100 && uiState.textZoomPercent == 100) "Default" else "Custom",
                    onClick = { onOpenSubPage(SettingsMenuPage.WEBPAGE_ZOOM) },
                    testTag = "settings_menu_webpage_zoom"
                )
            }
        }

        SettingsMainFolder.TOOLBARS -> {
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_tool_menu),
                    subtitle = stringResource(R.string.settings_tool_menu_desc),
                    icon = Icons.Filled.Apps,
                    iconTint = Color(0xFF0D9488),
                    trailingValue = "${uiState.activeToolMenuIds.size}",
                    onClick = { onOpenSubPage(SettingsMenuPage.TOOL_MENU) },
                    testTag = "settings_menu_tool_menu"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_toolbar),
                    subtitle = stringResource(R.string.settings_toolbar_desc),
                    icon = Icons.Filled.ViewStream,
                    iconTint = Color(0xFF0284C7),
                    trailingValue = "${uiState.activeToolbarToolIds.size}/6",
                    onClick = { onOpenSubPage(SettingsMenuPage.TOOLBAR) },
                    testTag = "settings_menu_toolbar"
                )
            }
        }

        SettingsMainFolder.PRIVACY -> {
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.privacy_dashboard_title),
                    subtitle = stringResource(R.string.privacy_dashboard_subtitle),
                    icon = Icons.Filled.PrivacyTip,
                    iconTint = Color(0xFF059669),
                    trailingValue = "${blockerState.totalBlockedCount}",
                    onClick = onOpenPrivacyDashboard,
                    testTag = "settings_menu_privacy_dashboard"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_ads_blocker),
                    subtitle = stringResource(R.string.settings_ads_blocker_desc),
                    icon = Icons.Filled.Block,
                    iconTint = Color(0xFFE11D48),
                    trailingValue = if (blockerState.adBlockerEnabled) blockerState.adBlockerMode.label else "Off",
                    onClick = { onOpenSubPage(SettingsMenuPage.ADS_BLOCKER) },
                    testTag = "settings_menu_ads_blocker"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_dns),
                    subtitle = stringResource(R.string.settings_dns_desc),
                    icon = Icons.Filled.Dns,
                    iconTint = Color(0xFF0284C7),
                    trailingValue = activeDnsLabel,
                    onClick = { onOpenSubPage(SettingsMenuPage.DNS) },
                    testTag = "settings_menu_dns"
                )
            }
            item {
                SettingsMenuCard(
                    title = "Privacy & Security",
                    subtitle = "App lock, incognito lock, HTTPS & cookies",
                    icon = Icons.Filled.Security,
                    iconTint = Color(0xFF4F46E5),
                    trailingValue = if (uiState.appSecurityEnabled) "On" else "Off",
                    onClick = { onOpenSubPage(SettingsMenuPage.PRIVACY_SECURITY) },
                    testTag = "settings_menu_security"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_saved_logins),
                    subtitle = stringResource(R.string.settings_saved_logins_desc),
                    icon = Icons.Filled.Key,
                    iconTint = Color(0xFFD97706),
                    trailingValue = "${uiState.savedLogins.size}",
                    onClick = {
                        onRequireSavedLoginAuth?.invoke { onOpenSubPage(SettingsMenuPage.SAVED_LOGINS) }
                            ?: onOpenSubPage(SettingsMenuPage.SAVED_LOGINS)
                    },
                    testTag = "settings_menu_saved_logins"
                )
            }
        }

        SettingsMainFolder.FILES -> {
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_download_manager),
                    subtitle = stringResource(R.string.settings_download_manager_desc),
                    icon = Icons.Filled.Download,
                    iconTint = Color(0xFFD97706),
                    trailingValue = "${uiState.downloadItems.size}",
                    onClick = { onOpenSubPage(SettingsMenuPage.DOWNLOAD_MANAGER) },
                    testTag = "settings_menu_download_manager"
                )
            }
            item {
                SettingsMenuCard(
                    title = stringResource(R.string.settings_bookmarks),
                    subtitle = stringResource(R.string.settings_bookmarks_desc),
                    icon = Icons.Filled.Bookmark,
                    iconTint = Color(0xFFEA580C),
                    trailingValue = "${uiState.bookmarks.size}",
                    onClick = onOpenBookmarks,
                    testTag = "settings_menu_bookmarks"
                )
            }
        }
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
}
