package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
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
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewStream
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.SettingsMenuPage
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.browsonBackdropBlur
import com.example.ui.theme.frostedSurface

internal enum class SettingsSearchTargetType {
    SUB_PAGE,
    BOOKMARKS,
    PRIVACY_DASHBOARD,
    SAVED_LOGINS
}

internal data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val icon: ImageVector,
    val iconTint: Color,
    val targetPage: SettingsMenuPage? = null,
    val targetType: SettingsSearchTargetType = SettingsSearchTargetType.SUB_PAGE,
    val keywords: String = ""
)

private val SETTINGS_SEARCH_INDEX: List<SettingsSearchEntry> = listOf(
    SettingsSearchEntry(
        id = "device_sync",
        title = "Device Sync",
        subtitle = "Sync tabs, bookmarks, logins & auto backup",
        categoryLabel = "Sync",
        icon = Icons.Filled.Sync,
        iconTint = Color(0xFF10B981),
        targetPage = SettingsMenuPage.ACCOUNT_SYNC,
        keywords = "account sync qr code device auto backup folder passphrase"
    ),
    SettingsSearchEntry(
        id = "home_screen",
        title = "Home Screen",
        subtitle = "Startup, sections, scroll hide & web display",
        categoryLabel = "Home",
        icon = Icons.Filled.Home,
        iconTint = Color(0xFF10B981),
        targetPage = SettingsMenuPage.HOME_SCREEN,
        keywords = "startup restore clean home new tab speed dials recent sites hide address bar hide toolbar scroll web display color topbar bottombar force dark web pages show tab preview logo"
    ),
    SettingsSearchEntry(
        id = "wallpaper",
        title = "Wallpaper",
        subtitle = "Home screen background & custom images",
        categoryLabel = "Home",
        icon = Icons.Filled.Wallpaper,
        iconTint = Color(0xFF14B8A6),
        targetPage = SettingsMenuPage.WALLPAPER,
        keywords = "background photo image theme home wallpaper import pin"
    ),
    SettingsSearchEntry(
        id = "ui_and_design",
        title = "UI and Design",
        subtitle = "Material Design UI, tier, blur, gradient & animations",
        categoryLabel = "Design",
        icon = Icons.Filled.Style,
        iconTint = Color(0xFF8B5CF6),
        targetPage = SettingsMenuPage.UI_AND_DESIGN,
        keywords = "material design ui expressive tier smooth lite normal balance high blur ui frosted glass gradient ui color light dark theme tool menu tab menu popup address bar toolbar animation scale tab switching animation type speed"
    ),
    SettingsSearchEntry(
        id = "appearance",
        title = "Appearance",
        subtitle = "Theme mode, AMOLED, colours & bars",
        categoryLabel = "Appearance",
        icon = Icons.Filled.Palette,
        iconTint = Color(0xFF7C3AED),
        targetPage = SettingsMenuPage.APPEARANCE,
        keywords = "light dark auto system theme amoled pure black pure color solid colors pill toolbar/address bar pill toolbar pill address bar floating address bar floating"
    ),
    SettingsSearchEntry(
        id = "show_tab_preview",
        title = "Show Tab Preview",
        subtitle = "Toggle tab screenshots vs website logo or first letter",
        categoryLabel = "Home",
        icon = Icons.Filled.Palette,
        iconTint = Color(0xFF10B981),
        targetPage = SettingsMenuPage.HOME_SCREEN,
        keywords = "tab preview screenshot poster icon logo letter"
    ),
    SettingsSearchEntry(
        id = "search_engine",
        title = "Search Engine",
        subtitle = "Default provider, custom engines & live suggestions",
        categoryLabel = "Search",
        icon = Icons.Filled.Search,
        iconTint = Color(0xFF2563EB),
        targetPage = SettingsMenuPage.SEARCH,
        keywords = "google duckduckgo bing brave yahoo custom search suggestions privacy"
    ),
    SettingsSearchEntry(
        id = "browser_controls",
        title = "Browser Controls",
        subtitle = "View mode (Mobile, Tablet, Desktop), fullscreen & gestures",
        categoryLabel = "Controls",
        icon = Icons.Filled.TouchApp,
        iconTint = Color(0xFF6366F1),
        targetPage = SettingsMenuPage.BROWSER_CONTROLS,
        keywords = "view mode desktop pc tablet mobile mode fullscreen pull to refresh swipe toolbar switch tabs external app links open in app intent"
    ),
    SettingsSearchEntry(
        id = "webpage_zoom",
        title = "Webpage Zoom",
        subtitle = "Page scale, pinch to zoom, text size & text wrap",
        categoryLabel = "Zoom",
        icon = Icons.Filled.ZoomIn,
        iconTint = Color(0xFF0891B2),
        targetPage = SettingsMenuPage.WEBPAGE_ZOOM,
        keywords = "zoom scale font text size pinch wrap readability"
    ),
    SettingsSearchEntry(
        id = "media_videos",
        title = "Video/Media Grabber",
        subtitle = "Media sniffing, HLS streams, audio, media filter & background play",
        categoryLabel = "Media",
        icon = Icons.Filled.VideoLibrary,
        iconTint = Color(0xFF7C3AED),
        targetPage = SettingsMenuPage.MEDIA_VIDEOS,
        keywords = "video audio grabber sniff m3u8 hls youtube background playback media filter duration time size quality limit"
    ),
    SettingsSearchEntry(
        id = "media_wishlist",
        title = "Media Wish List",
        subtitle = "Sites that always auto-scan for media",
        categoryLabel = "Media",
        icon = Icons.Filled.VideoLibrary,
        iconTint = Color(0xFF10B981),
        targetPage = SettingsMenuPage.MEDIA_GRABBER_WISHLIST,
        keywords = "wishlist auto scan video sites"
    ),
    SettingsSearchEntry(
        id = "media_blacklist",
        title = "Media Blocklist",
        subtitle = "Sites where Media Grabber stays disabled",
        categoryLabel = "Media",
        icon = Icons.Filled.Block,
        iconTint = Color(0xFFEF4444),
        targetPage = SettingsMenuPage.MEDIA_GRABBER_BLACKLIST,
        keywords = "blacklist blocklist disable media grabber"
    ),
    SettingsSearchEntry(
        id = "tool_menu",
        title = "Tool Menu",
        subtitle = "Customize 3x3 menu grid",
        categoryLabel = "Toolbars",
        icon = Icons.Filled.Apps,
        iconTint = Color(0xFF0D9488),
        targetPage = SettingsMenuPage.TOOL_MENU,
        keywords = "menu tools customize shortcuts grid rearrange"
    ),
    SettingsSearchEntry(
        id = "toolbar",
        title = "Toolbar",
        subtitle = "Customize bottom toolbar icons",
        categoryLabel = "Toolbars",
        icon = Icons.Filled.ViewStream,
        iconTint = Color(0xFF0284C7),
        targetPage = SettingsMenuPage.TOOLBAR,
        keywords = "bottom bar toolbar icons buttons customize"
    ),
    SettingsSearchEntry(
        id = "tabs",
        title = "Tabs",
        subtitle = "Smart tab control, running limit, freeze & groups",
        categoryLabel = "Tabs",
        icon = Icons.Filled.Tab,
        iconTint = Color(0xFF6366F1),
        targetPage = SettingsMenuPage.TABS,
        keywords = "smart tab control running limit freeze timeout stop tabs tab grouping folders"
    ),
    SettingsSearchEntry(
        id = "smart_features",
        title = "Smart Features",
        subtitle = "Smart page cache & exit cache cleanup",
        categoryLabel = "Smart",
        icon = Icons.Filled.AutoAwesome,
        iconTint = Color(0xFF0D9488),
        targetPage = SettingsMenuPage.SMART_FEATURES,
        keywords = "smart cache back forward clean exit bloat"
    ),
    SettingsSearchEntry(
        id = "privacy_dashboard",
        title = "Privacy Dashboard",
        subtitle = "Live shield & DNS blocked metrics",
        categoryLabel = "Privacy",
        icon = Icons.Filled.PrivacyTip,
        iconTint = Color(0xFF059669),
        targetType = SettingsSearchTargetType.PRIVACY_DASHBOARD,
        keywords = "stats dashboard blocked count ads trackers popups security"
    ),
    SettingsSearchEntry(
        id = "ads_blocker",
        title = "Ad Blocker",
        subtitle = "Ads, pop-ups, trackers & strict protection",
        categoryLabel = "Privacy",
        icon = Icons.Filled.Block,
        iconTint = Color(0xFFE11D48),
        targetPage = SettingsMenuPage.ADS_BLOCKER,
        keywords = "adblock ad blocker popup tracker anti tracking strict shield"
    ),
    SettingsSearchEntry(
        id = "dns",
        title = "DNS Settings",
        subtitle = "Encrypted DoH & custom DNS servers",
        categoryLabel = "Privacy",
        icon = Icons.Filled.Dns,
        iconTint = Color(0xFF0284C7),
        targetPage = SettingsMenuPage.DNS,
        keywords = "dns doh cloudflare adguard quad9 nextdns custom server"
    ),
    SettingsSearchEntry(
        id = "proxy_server",
        title = "Proxy Server",
        subtitle = "HTTP, HTTPS, SOCKS4, SOCKS5 & routing bypass",
        categoryLabel = "Privacy",
        icon = Icons.Filled.VpnKey,
        iconTint = Color(0xFF7C3AED),
        targetPage = SettingsMenuPage.PROXY_SERVER,
        keywords = "proxy server http https socks socks4 socks4a socks5 socks5h bypass auth routing"
    ),
    SettingsSearchEntry(
        id = "privacy_security",
        title = "Privacy & Security",
        subtitle = "App lock, HTTPS-only, JavaScript, cookies & safe browsing",
        categoryLabel = "Security",
        icon = Icons.Filled.Security,
        iconTint = Color(0xFF4F46E5),
        targetPage = SettingsMenuPage.PRIVACY_SECURITY,
        keywords = "security safe browsing https only javascript third party cookies incognito lock biometric"
    ),
    SettingsSearchEntry(
        id = "clear_data",
        title = "Clear Browsing Data",
        subtitle = "History, cache, cookies & clear data on exit",
        categoryLabel = "Privacy",
        icon = Icons.Filled.DeleteSweep,
        iconTint = Color(0xFFDC2626),
        targetPage = SettingsMenuPage.CLEAR_DATA,
        keywords = "clear delete wipe history cache cookies exit"
    ),
    SettingsSearchEntry(
        id = "page_elements",
        title = "Page Elements",
        subtitle = "Hidden elements & CSS zapper rules",
        categoryLabel = "Privacy",
        icon = Icons.Filled.LayersClear,
        iconTint = Color(0xFFE11D48),
        targetPage = SettingsMenuPage.PAGE_ELEMENTS,
        keywords = "zapper hide element css selector"
    ),
    SettingsSearchEntry(
        id = "saved_logins",
        title = "Saved Logins & Sessions",
        subtitle = "Passwords, autofill & never-save sites",
        categoryLabel = "Security",
        icon = Icons.Filled.Key,
        iconTint = Color(0xFFD97706),
        targetType = SettingsSearchTargetType.SAVED_LOGINS,
        keywords = "passwords logins autofill credentials lock"
    ),
    SettingsSearchEntry(
        id = "download_manager",
        title = "Download Manager",
        subtitle = "Wi-Fi only, folder, speed limit, turtle mode & threads",
        categoryLabel = "Downloads",
        icon = Icons.Filled.Download,
        iconTint = Color(0xFFD97706),
        targetPage = SettingsMenuPage.DOWNLOAD_MANAGER,
        keywords = "download wifi folder location speed limit turtle mode threads queue preview popup"
    ),
    SettingsSearchEntry(
        id = "bookmarks",
        title = "Bookmarks",
        subtitle = "Manage folders, import & export",
        categoryLabel = "Library",
        icon = Icons.Filled.Bookmark,
        iconTint = Color(0xFFEA580C),
        targetType = SettingsSearchTargetType.BOOKMARKS,
        keywords = "bookmarks favorites folders import export"
    ),
    SettingsSearchEntry(
        id = "backup_restore",
        title = "Backup & Restore",
        subtitle = "Export, import & encrypted backups",
        categoryLabel = "App",
        icon = Icons.Filled.SettingsBackupRestore,
        iconTint = Color(0xFF2563EB),
        targetPage = SettingsMenuPage.BACKUP_RESTORE,
        keywords = "backup restore export import master encrypted logins"
    ),
    SettingsSearchEntry(
        id = "site_storage",
        title = "Site Settings & Storage",
        subtitle = "Permissions, rules & site cookies",
        categoryLabel = "App",
        icon = Icons.Filled.Storage,
        iconTint = Color(0xFF0891B2),
        targetPage = SettingsMenuPage.SITE_SETTINGS_STORAGE,
        keywords = "site permissions storage camera mic location cookies data"
    ),
    SettingsSearchEntry(
        id = "about",
        title = "About",
        subtitle = "App version, developer info & reset all settings",
        categoryLabel = "App",
        icon = Icons.Filled.Info,
        iconTint = Color(0xFF4F46E5),
        targetPage = SettingsMenuPage.DEVELOPER_ABOUT,
        keywords = "about version developer reset defaults"
    )
)

internal fun filterSettingsSearchEntries(query: String): List<SettingsSearchEntry> {
    val trimmed = query.trim().lowercase()
    if (trimmed.isEmpty()) return SETTINGS_SEARCH_INDEX
    val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
    return SETTINGS_SEARCH_INDEX.filter { entry ->
        val haystack = "${entry.title} ${entry.subtitle} ${entry.categoryLabel} ${entry.keywords}".lowercase()
        tokens.all { token -> haystack.contains(token) }
    }.sortedByDescending { entry ->
        val titleLower = entry.title.lowercase()
        when {
            titleLower == trimmed -> 3
            titleLower.startsWith(trimmed) -> 2
            titleLower.contains(trimmed) -> 1
            else -> 0
        }
    }
}

@Composable
internal fun SettingsSearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val gradientBarBrush = appTheme.uiGradientBarBrush
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .then(
                when {
                    appTheme.allowBlur -> Modifier
                    gradientBarBrush != null -> Modifier.background(gradientBarBrush)
                    else -> Modifier.background(appTheme.topBarBg)
                }
            )
    ) {
    if (appTheme.allowBlur) {
        val frostedBrush = appTheme.uiGradientFrostedBarBrush(enabled = true, alphaFactor = 0.50f)
        Box(
            modifier = Modifier
                .matchParentSize()
                .browsonBackdropBlur(enabled = true, radius = 16.dp)
                .then(
                    if (frostedBrush != null) {
                        Modifier.background(frostedBrush)
                    } else {
                        Modifier.background(appTheme.topBarBg.frostedSurface(enabled = true, alphaFactor = 0.50f))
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
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BouncyIconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_search_close_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.nav_back),
                    tint = appTheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(appTheme.searchBarBg)
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = appTheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search settings...",
                            fontSize = 14.sp,
                            color = appTheme.onSurfaceVariant
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = appTheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        cursorBrush = SolidColor(appTheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {}),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("settings_search_input")
                    )
                }
                if (query.isNotEmpty()) {
                    BouncyIconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_search_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Clear search",
                            tint = appTheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = appTheme.topBarBorder)
    }
    }
}

internal fun LazyListScope.settingsSearchResultItems(
    query: String,
    onSelectResult: (SettingsSearchEntry) -> Unit
) {
    val results = filterSettingsSearchEntries(query)
    if (results.isEmpty()) {
        item(key = "settings_search_empty") {
            val appTheme = LocalAppTheme.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 48.dp)
                    .testTag("settings_search_empty"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = appTheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "No settings found",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = appTheme.onSurface
                )
                Text(
                    text = "Try searching for theme, preview, ads, DNS, tabs, or downloads.",
                    fontSize = 12.sp,
                    color = appTheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    } else {
        items(results, key = { "search_${it.id}" }) { entry ->
            SettingsMenuCard(
                title = entry.title,
                subtitle = entry.subtitle,
                icon = entry.icon,
                iconTint = entry.iconTint,
                trailingValue = entry.categoryLabel,
                onClick = { onSelectResult(entry) },
                testTag = "settings_search_result_${entry.id}"
            )
        }
        item(key = "settings_search_bottom_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
