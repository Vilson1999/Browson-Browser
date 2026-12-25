package com.example.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.blocker.BlockerSettingsState
import com.example.data.SessionRestoreMode
import com.example.network.DnsProvider
import com.example.ui.BrowserUiState
import com.example.ui.SettingsMenuPage
import com.example.ui.ThemeMode
import com.example.ui.theme.LocalAppTheme

fun LazyListScope.settingsRootItems(
    uiState: BrowserUiState,
    blockerState: BlockerSettingsState,
    onOpenSubPage: (SettingsMenuPage) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenPrivacyDashboard: () -> Unit,
    onRequireSavedLoginAuth: ((() -> Unit) -> Unit)?,
    syncState: com.example.sync.DeviceSyncState = com.example.sync.DeviceSyncState()
) {
    val activeDnsLabel = uiState.customDnsServers
        .firstOrNull { it.id == uiState.activeCustomDnsId }
        ?.name
        ?: if (uiState.dnsProvider == DnsProvider.SYSTEM) DnsProvider.CLOUDFLARE.label else uiState.dnsProvider.label

    val themeLabel = when {
        uiState.amoledMode && uiState.themeMode != ThemeMode.LIGHT -> "AMOLED"
        uiState.themeMode == ThemeMode.DARK -> "Dark"
        uiState.themeMode == ThemeMode.LIGHT -> "Light"
        else -> "Auto"
    }

    val startupLabel = when (uiState.sessionRestoreMode) {
        SessionRestoreMode.RESTORE_LAST -> "Restore"
        SessionRestoreMode.START_CLEAN_HOME -> "Home"
        SessionRestoreMode.ALWAYS_OPEN_NEW_TAB -> "New Tab"
    }

    item {
        com.example.ui.SettingsDeviceSyncRootCard(
            syncState = syncState,
            onClick = { onOpenSubPage(SettingsMenuPage.ACCOUNT_SYNC) }
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_home_screen),
            subtitle = "Startup, sections & scroll hide",
            icon = Icons.Filled.Home,
            iconTint = Color(0xFF10B981),
            trailingValue = startupLabel,
            onClick = { onOpenSubPage(SettingsMenuPage.HOME_SCREEN) },
            testTag = "settings_menu_home_screen"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_ui_and_design),
            subtitle = "Design tier, Material UI & motion",
            icon = Icons.Filled.Style,
            iconTint = Color(0xFF8B5CF6),
            trailingValue = uiState.uiDesignTier.label,
            onClick = { onOpenSubPage(SettingsMenuPage.UI_AND_DESIGN) },
            testTag = "settings_menu_ui_and_design"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_appearance),
            subtitle = "Theme, AMOLED, colours & bars",
            icon = Icons.Filled.Palette,
            iconTint = Color(0xFF7C3AED),
            trailingValue = themeLabel,
            onClick = { onOpenSubPage(SettingsMenuPage.APPEARANCE) },
            testTag = "settings_menu_appearance"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_search_engine),
            subtitle = "Provider & live suggestions",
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
            subtitle = "Desktop, fullscreen & gestures",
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
            subtitle = "Page scale, pinch, text size & wrap",
            icon = Icons.Filled.ZoomIn,
            iconTint = Color(0xFF0891B2),
            trailingValue = if (uiState.webZoomPercent == 100 && uiState.textZoomPercent == 100) "Default" else "Custom",
            onClick = { onOpenSubPage(SettingsMenuPage.WEBPAGE_ZOOM) },
            testTag = "settings_menu_webpage_zoom"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_media_videos),
            subtitle = "Grabber, wish list, blocklist & play",
            icon = Icons.Filled.VideoLibrary,
            iconTint = Color(0xFF7C3AED),
            trailingValue = if (uiState.pageMediaSniffingEnabled) "On" else "Off",
            onClick = { onOpenSubPage(SettingsMenuPage.MEDIA_VIDEOS) },
            testTag = "settings_menu_media_videos"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_tool_menu),
            subtitle = "Customize 3x3 menu grid",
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
            subtitle = "Customize bottom bar icons",
            icon = Icons.Filled.ViewStream,
            iconTint = Color(0xFF0284C7),
            trailingValue = "${uiState.activeToolbarToolIds.size}/6",
            onClick = { onOpenSubPage(SettingsMenuPage.TOOLBAR) },
            testTag = "settings_menu_toolbar"
        )
    }

    item {
        val tabsSummary = when {
            uiState.runningTabLimitEnabled -> "${uiState.runningTabLimitCount} max"
            uiState.tabFreezeEnabled -> "${uiState.tabFreezeTimeoutMinutes}m freeze"
            uiState.smartTabControlEnabled -> "Smart"
            else -> "Off"
        }
        SettingsMenuCard(
            title = stringResource(R.string.settings_tabs),
            subtitle = "Smart control, freeze & groups",
            icon = Icons.Filled.Tab,
            iconTint = Color(0xFF6366F1),
            trailingValue = tabsSummary,
            onClick = { onOpenSubPage(SettingsMenuPage.TABS) },
            testTag = "settings_menu_tabs"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_smart_features),
            subtitle = stringResource(R.string.settings_smart_features_desc),
            icon = Icons.Filled.AutoAwesome,
            iconTint = Color(0xFF0D9488),
            trailingValue = if (uiState.smartCacheEnabled) "On" else "Off",
            onClick = { onOpenSubPage(SettingsMenuPage.SMART_FEATURES) },
            testTag = "settings_menu_smart_features"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.privacy_dashboard_title),
            subtitle = "Live shield & DNS metrics",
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
            subtitle = "Ads, pop-ups & tracker shield",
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
            subtitle = "Encrypted DoH & custom DNS",
            icon = Icons.Filled.Dns,
            iconTint = Color(0xFF0284C7),
            trailingValue = if (uiState.dnsEnabled) activeDnsLabel else "Off",
            onClick = { onOpenSubPage(SettingsMenuPage.DNS) },
            testTag = "settings_menu_dns"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_proxy_server),
            subtitle = "HTTP, HTTPS, SOCKS4 & SOCKS5 proxies",
            icon = Icons.Filled.VpnKey,
            iconTint = Color(0xFF7C3AED),
            trailingValue = when {
                !uiState.proxyEnabled -> "Off"
                uiState.proxyIncognitoOnly -> "${uiState.activeProxyLabel} (Incog)"
                else -> uiState.activeProxyLabel
            },
            onClick = { onOpenSubPage(SettingsMenuPage.PROXY_SERVER) },
            testTag = "settings_menu_proxy_server"
        )
    }

    item {
        SettingsMenuCard(
            title = "Privacy & Security",
            subtitle = "App lock, HTTPS & browsing data",
            icon = Icons.Filled.Security,
            iconTint = Color(0xFF4F46E5),
            trailingValue = if (uiState.appSecurityEnabled) "On" else "Off",
            onClick = { onOpenSubPage(SettingsMenuPage.PRIVACY_SECURITY) },
            testTag = "settings_menu_security"
        )
    }

    item {
        val exitCount = uiState.clearDataOnExitSelection.selectedCount
        SettingsMenuCard(
            title = stringResource(R.string.settings_clear_data),
            subtitle = stringResource(R.string.settings_clear_data_desc),
            icon = Icons.Filled.DeleteSweep,
            iconTint = Color(0xFFDC2626),
            trailingValue = if (exitCount > 0) "$exitCount on exit" else "Manual",
            onClick = { onOpenSubPage(SettingsMenuPage.CLEAR_DATA) },
            testTag = "settings_menu_clear_data"
        )
    }

    item {
        val hiddenElementsCount = androidx.compose.runtime.remember(uiState.siteRulesVersion) {
            com.example.data.SiteSettingsStore.getAllRules().sumOf { it.hiddenSelectors.size }
        }
        SettingsMenuCard(
            title = stringResource(R.string.settings_page_elements),
            subtitle = "Hide page elements & CSS rules",
            icon = Icons.Filled.LayersClear,
            iconTint = Color(0xFFE11D48),
            trailingValue = "$hiddenElementsCount",
            onClick = { onOpenSubPage(SettingsMenuPage.PAGE_ELEMENTS) },
            testTag = "settings_menu_page_elements"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_saved_logins),
            subtitle = "Passwords & autofill",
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

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_download_manager),
            subtitle = "Wi-Fi, queue & threads",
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
            subtitle = "Folders, import & export",
            icon = Icons.Filled.Bookmark,
            iconTint = Color(0xFFEA580C),
            trailingValue = "${uiState.bookmarks.size}",
            onClick = onOpenBookmarks,
            testTag = "settings_menu_bookmarks"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_backup_restore),
            subtitle = "Export & restore data",
            icon = Icons.Filled.SettingsBackupRestore,
            iconTint = Color(0xFF2563EB),
            onClick = { onOpenSubPage(SettingsMenuPage.BACKUP_RESTORE) },
            testTag = "settings_menu_backup_restore"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_site_storage),
            subtitle = "Site permissions, rules & cookies",
            icon = Icons.Filled.Storage,
            iconTint = Color(0xFF0891B2),
            trailingValue = "${uiState.visitedDomains.size}",
            onClick = { onOpenSubPage(SettingsMenuPage.SITE_SETTINGS_STORAGE) },
            testTag = "settings_menu_site_storage"
        )
    }

    item {
        SettingsMenuCard(
            title = stringResource(R.string.settings_about),
            subtitle = "Developer info & reset defaults",
            icon = Icons.Filled.Info,
            iconTint = Color(0xFF4F46E5),
            trailingValue = "v${BuildConfig.VERSION_NAME}",
            onClick = { onOpenSubPage(SettingsMenuPage.DEVELOPER_ABOUT) },
            testTag = "settings_menu_about"
        )
    }

    item { Spacer(modifier = Modifier.height(16.dp)) }
}

@Composable
internal fun SettingsSectionHeader(
    title: String,
    subtitle: String? = null,
    topPadding: Int = 6
) {
    val appTheme = LocalAppTheme.current
    androidx.compose.foundation.layout.Column(
        modifier = Modifier.padding(start = 4.dp, top = topPadding.dp, bottom = 2.dp)
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = appTheme.onSurfaceVariant
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = appTheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1
            )
        }
    }
}
