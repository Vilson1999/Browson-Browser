package com.example.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.NoAdultContent
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.RoundedCorner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WebAssetOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.ui.graphics.vector.ImageVector

data class BrowserTool(
    val id: String,
    val icon: ImageVector,
    val label: String
)

object BrowserToolCatalog {
    val ALL_TOOLS: List<BrowserTool> = listOf(
        BrowserTool("history", Icons.Filled.History, "History"),
        BrowserTool("downloads", Icons.Filled.Download, "Downloads"),
        BrowserTool("bookmarks", Icons.Filled.BookmarkBorder, "Bookmarks"),
        BrowserTool("desktop", Icons.Filled.DesktopWindows, "PC Mode"),
        BrowserTool("save_offline", Icons.Filled.OfflinePin, "Offline page"),
        BrowserTool("save_page_offline", Icons.Filled.DownloadForOffline, "Save offline"),
        BrowserTool("find", Icons.Filled.Search, "Find in page"),
        BrowserTool("share", Icons.Filled.Share, "Share"),
        BrowserTool("copy_link", Icons.Filled.ContentCopy, "Copy link"),
        BrowserTool("dark_mode", Icons.Filled.DarkMode, "Dark mode"),
        BrowserTool("translate", Icons.Filled.Translate, "Translate"),
        BrowserTool("incognito", Icons.Filled.VisibilityOff, "Incognito"),
        BrowserTool("print", Icons.Filled.Print, "Print"),
        BrowserTool("clear_data", Icons.Filled.DeleteSweep, "Clear data"),
        BrowserTool("zoom", Icons.Filled.ZoomIn, "Page zoom"),
        BrowserTool("ad_block", Icons.Filled.Shield, "Ad Blocker"),
        BrowserTool("popup_block", Icons.Filled.WebAssetOff, "Pop block"),
        BrowserTool("tracker_block", Icons.Filled.TrackChanges, "Tracker block"),
        BrowserTool("adult_block", Icons.Filled.NoAdultContent, "Block Adult"),
        BrowserTool("data_saving", Icons.Filled.DataSaverOn, "Data saving"),
        BrowserTool("dns", Icons.Filled.Dns, "DNS"),
        BrowserTool("proxy", Icons.Filled.VpnKey, "Proxy"),
        BrowserTool("https_only", Icons.Filled.Https, "HTTPS only"),
        BrowserTool("privacy_dashboard", Icons.Filled.Security, "Privacy Stats"),
        BrowserTool("full_screen", Icons.Filled.Fullscreen, "Full screen"),
        BrowserTool("cookie", Icons.Filled.Cookie, "Block 3rd-party cookies"),
        BrowserTool("view_source", Icons.Filled.Code, "View source"),
        BrowserTool("night_light", Icons.Filled.Bedtime, "Force dark/light"),
        BrowserTool("amoled_mode", Icons.Filled.Contrast, "AMOLED mode"),
        BrowserTool("pill_ui", Icons.Filled.RoundedCorner, "Pill UI"),
        BrowserTool("color_topbar", Icons.Filled.Palette, "Color T/B"),
        BrowserTool("media_play", Icons.Filled.PlayCircle, "Media play"),
        BrowserTool("media_grab", Icons.Filled.VideoLibrary, "Scan Media"),
        BrowserTool("page_element", Icons.Filled.LayersClear, "Page Element"),
        BrowserTool("new_tab", Icons.Filled.AddBox, "New tab"),
        BrowserTool("home", Icons.Filled.Home, "Home page"),
        BrowserTool("nav_back", Icons.AutoMirrored.Filled.ArrowBack, "Back"),
        BrowserTool("nav_forward", Icons.AutoMirrored.Filled.ArrowForward, "Forward"),
        BrowserTool("nav_home", Icons.Filled.Home, "Home"),
        BrowserTool("nav_tabs", Icons.Filled.AddBox, "Tabs"),
        BrowserTool("nav_menu", Icons.Filled.Person, "Me / Menu"),
        BrowserTool("close_app", Icons.Filled.PowerSettingsNew, "Close App"),
        BrowserTool("theme_switch", Icons.Filled.BrightnessAuto, "Theme"),
        BrowserTool("add_bookmark", Icons.Filled.BookmarkAdd, "Add Bookmark"),
        BrowserTool("add_speed_dial", Icons.Filled.AddCircleOutline, "Speed Dial")
    )

    val ALLOWED_TOOL_MENU_IDS: Set<String> = setOf(
        "history", "downloads", "bookmarks", "save_offline", "save_page_offline",
        "find", "translate", "print", "clear_data",
        "share", "copy_link",
        "zoom", "ad_block", "popup_block", "tracker_block", "adult_block", "data_saving", "dns", "proxy",
        "https_only", "full_screen", "cookie", "night_light",
        "amoled_mode", "pill_ui", "color_topbar", "media_play",
        "media_grab", "page_element"
    )

    val DEFAULT_ACTIVE_IDS: List<String> = listOf(
        "history", "downloads", "bookmarks",
        "ad_block", "adult_block", "data_saving", "dns", "proxy",
        "find", "save_offline", "save_page_offline",
        "pill_ui", "color_topbar"
    )

    val DEFAULT_AVAILABLE_IDS: List<String> = ALL_TOOLS
        .map { it.id }
        .filter { it in ALLOWED_TOOL_MENU_IDS && it !in DEFAULT_ACTIVE_IDS }

    val DEFAULT_ACTIVE_TOOLBAR_IDS: List<String> = listOf(
        "nav_back", "nav_forward", "nav_home", "nav_tabs", "nav_menu"
    )

    val DEFAULT_AVAILABLE_TOOLBAR_IDS: List<String> = listOf(
        "history", "downloads", "bookmarks", "media_grab", "full_screen", "close_app"
    )

    val ALLOWED_TOOLBAR_TOOL_IDS: Set<String> =
        (DEFAULT_ACTIVE_TOOLBAR_IDS + DEFAULT_AVAILABLE_TOOLBAR_IDS).toSet()

    val DEFAULT_BOTTOM_TOOL_MENU_IDS: List<String> = listOf(
        "theme_switch", "add_bookmark", "add_speed_dial"
    )

    val ALLOWED_BOTTOM_TOOL_MENU_IDS: List<String> = listOf(
        "theme_switch",
        "add_bookmark",
        "add_speed_dial",
        "proxy",
        "dns",
        "downloads",
        "bookmarks",
        "history",
        "media_grab",
        "clear_data",
        "full_screen",
        "data_saving",
        "share",
        "copy_link"
    )

    val ALLOWED_BOTTOM_TOOL_MENU_ID_SET: Set<String> = ALLOWED_BOTTOM_TOOL_MENU_IDS.toSet()

    val LOCKED_BOTTOM_TOOL_MENU_IDS: List<String> = listOf("settings", "close_app")

    val DEFAULT_AVAILABLE_BOTTOM_TOOL_MENU_IDS: List<String> =
        ALLOWED_BOTTOM_TOOL_MENU_IDS.filter { it !in DEFAULT_BOTTOM_TOOL_MENU_IDS }

    fun getTool(id: String): BrowserTool {
        return ALL_TOOLS.firstOrNull { it.id == id }
            ?: BrowserTool(id, Icons.Filled.Search, id.replace("_", " ").replaceFirstChar { it.uppercase() })
    }

    fun settingsPageForTool(id: String): com.example.ui.SettingsMenuPage? = when (id) {
        "ad_block", "popup_block", "tracker_block", "adult_block" -> com.example.ui.SettingsMenuPage.ADS_BLOCKER
        "dns" -> com.example.ui.SettingsMenuPage.DNS
        "proxy" -> com.example.ui.SettingsMenuPage.PROXY_SERVER
        "privacy_dashboard", "cookie", "incognito", "https_only" -> com.example.ui.SettingsMenuPage.PRIVACY_SECURITY
        "clear_data" -> com.example.ui.SettingsMenuPage.CLEAR_DATA
        "downloads" -> com.example.ui.SettingsMenuPage.DOWNLOAD_MANAGER
        "zoom" -> com.example.ui.SettingsMenuPage.WEBPAGE_ZOOM
        "dark_mode", "night_light", "amoled_mode", "pill_ui", "color_topbar" -> com.example.ui.SettingsMenuPage.APPEARANCE
        "desktop", "full_screen" -> com.example.ui.SettingsMenuPage.BROWSER_CONTROLS
        "media_grab", "media_play" -> com.example.ui.SettingsMenuPage.MEDIA_VIDEOS
        "page_element" -> com.example.ui.SettingsMenuPage.PAGE_ELEMENTS
        "home" -> com.example.ui.SettingsMenuPage.HOME_SCREEN
        else -> null
    }
}
