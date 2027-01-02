package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Environment
import com.example.model.AnimationType
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserTab
import com.example.model.BrowserToolCatalog
import com.example.model.ExternalAppLinkMode
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SpeedDialItem
import com.example.model.UiDesignTier
import com.example.ui.BrowserUiState
import com.example.ui.ThemeMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

object BrowserPreferencesStore {
    private const val PREFS_NAME = "browson_app_preferences"

    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_AMOLED_MODE = "amoled_mode"
    private const val KEY_MATERIAL_DESIGN_UI = "material_design_ui"
    private const val KEY_UI_DESIGN_TIER = "ui_design_tier"
    private const val KEY_BLUR_UI_ENABLED = "blur_ui_enabled"
    private const val KEY_FLOATING_TOOLBAR_ENABLED = "floating_toolbar_enabled"
    private const val KEY_PILL_ADDRESS_BAR_ENABLED = "pill_address_bar_enabled"
    private const val KEY_FLOATING_ADDRESS_BAR_ENABLED = "floating_address_bar_enabled"
    private const val KEY_ADDRESS_BAR_POSITION = "address_bar_position"
    private const val KEY_NARROW_BARS_ENABLED = "narrow_bars_enabled"
    private const val KEY_REDUCE_ANIMATIONS = "reduce_animations"
    private const val KEY_ANIMATION_SCALE = "animation_scale"
    private const val KEY_LAST_ACTIVE_ANIMATION_SCALE = "last_active_animation_scale"
    private const val KEY_ANIMATION_TYPE = "animation_type"
    private const val KEY_DEFAULT_SEARCH_ENGINE = "default_search_engine"
    private const val KEY_SEARCH_SUGGESTIONS_ENABLED = "search_suggestions_enabled"
    private const val KEY_UI_GRADIENT_ENABLED = "ui_gradient_enabled"
    private const val KEY_UI_GRADIENT_ID = "ui_gradient_id"
    private const val KEY_CUSTOM_PRIMARY_HEX = "custom_primary_hex"
    private const val KEY_SHOW_SPEED_DIALS = "show_speed_dials_on_home"
    private const val KEY_SHOW_BOOKMARKS = "show_bookmarks_on_home"
    private const val KEY_SHOW_RECENT = "show_recent_on_home"
    private const val KEY_SELECTED_HOME_PILL = "selected_home_pill"
    private const val KEY_HIDE_BARS_ON_SCROLL = "hide_bars_on_scroll"
    private const val KEY_HIDE_ADDRESS_BAR_ON_SCROLL = "hide_address_bar_on_scroll"
    private const val KEY_HIDE_TOOLBAR_ON_SCROLL = "hide_toolbar_on_scroll"
    private const val KEY_RECENT_SEARCHES = "recent_searches_json"
    private const val KEY_DESKTOP_MODE = "desktop_mode"
    private const val KEY_BROWSER_VIEW_MODE = "browser_view_mode"
    private const val KEY_JAVASCRIPT_ENABLED = "javascript_enabled"
    private const val KEY_BLOCK_THIRD_PARTY_COOKIES = "block_third_party_cookies"
    private const val KEY_AD_BLOCK_ENABLED = "ad_block_enabled"
    private const val KEY_SAFE_BROWSING_ENABLED = "safe_browsing_enabled"
    private const val KEY_HTTPS_ONLY_MODE = "https_only_mode"
    private const val KEY_ANTI_TRACKING_STRICT = "anti_tracking_strict_enabled"
    private const val KEY_DATA_SAVING_ENABLED = "data_saving_enabled"
    private const val KEY_FORCE_DARK_WEB = "force_dark_web"
    private const val KEY_TEXT_ZOOM_PERCENT = "text_zoom_percent"
    private const val KEY_WEB_ZOOM_PERCENT = "web_zoom_percent"
    private const val KEY_PINCH_TO_ZOOM_ENABLED = "pinch_to_zoom_enabled"
    private const val KEY_TEXT_WRAP_ENABLED = "text_wrap_enabled"
    private const val KEY_IS_FULLSCREEN = "is_fullscreen"
    private const val KEY_ACTIVE_TOOL_MENU_IDS = "active_tool_menu_ids"
    private const val KEY_AVAILABLE_TOOL_MENU_IDS = "available_tool_menu_ids"
    private const val KEY_ACTIVE_BOTTOM_TOOL_MENU_IDS = "active_bottom_tool_menu_ids"
    private const val KEY_AVAILABLE_BOTTOM_TOOL_MENU_IDS = "available_bottom_tool_menu_ids"
    private const val KEY_ACTIVE_TOOLBAR_TOOL_IDS = "active_toolbar_tool_ids"
    private const val KEY_AVAILABLE_TOOLBAR_TOOL_IDS = "available_toolbar_tool_ids"
    private const val KEY_SPEED_DIALS_JSON = "speed_dials_json"
    private const val KEY_SPEED_DIALS_SEEDED = "speed_dials_seeded"
    private const val KEY_SPEED_DIAL_FOLDERS_JSON = "speed_dial_folders_json"
    private const val KEY_HOME_BOOKMARK_FOLDERS_JSON = "home_bookmark_folders_json"
    private const val KEY_HOME_RECENT_FOLDERS_JSON = "home_recent_folders_json"
    private const val KEY_HOME_BOOKMARK_ORDER = "home_bookmark_order"
    private const val KEY_HOME_RECENT_ORDER = "home_recent_order"
    private const val KEY_BOOKMARKS_CACHE_JSON = "bookmarks_cache_json"
    private const val KEY_BOOKMARK_FOLDERS_CACHE_JSON = "bookmark_folders_cache_json"
    private const val KEY_NORMAL_TABS_JSON = "normal_tabs_json"
    private const val KEY_ACTIVE_NORMAL_TAB_ID = "active_normal_tab_id"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_SHOW_DOWNLOAD_PREVIEW = "show_download_preview"
    private const val KEY_POPUP_DOWNLOAD_MENU_ENABLED = "popup_download_menu_enabled"
    private const val KEY_DOWNLOAD_SWIPE_GESTURES_ENABLED = "download_swipe_gestures_enabled"
    private const val KEY_DOWNLOAD_DIRECTORY_TYPE = "download_directory_type"
    private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
    private const val KEY_DOWNLOAD_LOCATION_LABEL = "download_location_label"
    private const val KEY_MAX_CONCURRENT_DOWNLOADS = "max_concurrent_downloads"
    private const val KEY_MULTI_THREAD_ENABLED = "multi_thread_enabled"
    private const val KEY_MULTI_THREAD_COUNT = "multi_thread_count"
    private const val KEY_DOWNLOAD_SPEED_LIMIT_KBPS = "download_speed_limit_kbps"
    private const val KEY_SAVE_LOGIN_DETAILS_ENABLED = "save_login_details_enabled"
    private const val KEY_KEEP_WEBSITES_LOGGED_IN = "keep_websites_logged_in"
    private const val KEY_SITE_THEME_COLOR_BAR_ENABLED = "site_theme_color_bar_enabled"
    private const val KEY_SHOW_TAB_PREVIEWS = "show_tab_previews"
    private const val KEY_APP_SECURITY_ENABLED = "app_security_enabled"
    private const val KEY_EXTERNAL_APP_LINK_MODE = "external_app_link_mode"
    private const val KEY_PULL_TO_REFRESH_ENABLED = "pull_to_refresh_enabled"
    private const val KEY_SWIPE_TOOLBAR_TABS_ENABLED = "swipe_toolbar_tabs_enabled"
    private const val KEY_SMART_TAB_CONTROL_ENABLED = "smart_tab_control_enabled"
    private const val KEY_RUNNING_TAB_LIMIT_ENABLED = "running_tab_limit_enabled"
    private const val KEY_RUNNING_TAB_LIMIT_COUNT = "running_tab_limit_count"
    private const val KEY_TAB_GROUPING_ENABLED = "tab_grouping_enabled"
    private const val KEY_TAB_ANIMATION_ENABLED = "tab_animation_enabled"
    private const val KEY_TAB_ANIMATION_SCALE = "tab_animation_scale"
    private const val KEY_TAB_FREEZE_ENABLED = "tab_freeze_enabled"
    private const val KEY_TAB_FREEZE_TIMEOUT_MINUTES = "tab_freeze_timeout_minutes"
    private const val KEY_SMART_CACHE_ENABLED = "smart_cache_enabled"
    private const val KEY_CLEAR_UNNECESSARY_CACHE_ON_EXIT = "clear_unnecessary_cache_on_exit"
    private const val KEY_AUTO_CLEAN_CACHE_24H = "auto_clean_cache_24h"
    private const val KEY_AUTO_CLEAN_CACHE_7D = "auto_clean_cache_7d"
    private const val KEY_AUTO_CLEAN_CACHE_14D = "auto_clean_cache_14d"
    private const val KEY_CLEAR_DATA_ON_EXIT_TYPES = "clear_data_on_exit_types"
    private const val KEY_MEDIA_GRABBER_ENABLED = "media_grabber_enabled"
    private const val KEY_PAGE_MEDIA_SNIFFING_ENABLED = "page_media_sniffing_enabled"
    private const val KEY_DETECT_HLS_STREAMS_ENABLED = "detect_hls_streams_enabled"
    private const val KEY_DETECT_AUDIO_MEDIA_ENABLED = "detect_audio_media_enabled"
    private const val KEY_MEDIA_FILTER_ENABLED = "media_filter_enabled"
    private const val KEY_MEDIA_FILTER_MIN_DURATION_SEC = "media_filter_min_duration_sec"
    private const val KEY_MEDIA_FILTER_MIN_SIZE_BYTES = "media_filter_min_size_bytes"
    private const val KEY_MEDIA_FILTER_MAX_QUALITY_P = "media_filter_max_quality_p"
    private const val KEY_BACKGROUND_MEDIA_PLAYBACK_ENABLED = "background_media_playback_enabled"
    private const val KEY_MEDIA_GRABBER_WISHLIST = "media_grabber_wishlist"
    private const val KEY_MEDIA_GRABBER_BLACKLIST = "media_grabber_blacklist"
    private const val KEY_DEVICE_RAM_DEFAULTS_APPLIED = "device_ram_defaults_applied"
    private const val KEY_HOME_BG_WALLPAPER_ENABLED = "home_bg_wallpaper_enabled"
    private const val KEY_HOME_BG_WALLPAPER_SELECTED_ID = "home_bg_wallpaper_selected_id"
    private const val KEY_HOME_BG_WALLPAPERS_JSON = "home_bg_wallpapers_json"

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var boundAppContext: java.lang.ref.WeakReference<Context>? = null

    private val pendingAsyncWrites = AtomicInteger(0)

    private val persistExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "browson-prefs-io").apply { isDaemon = true }
    }

    fun flushPendingWrites() {
        if (pendingAsyncWrites.get() <= 0) return
        runCatching { persistExecutor.submit { }.get() }
    }

    private inline fun persistBatch(
        p: SharedPreferences,
        sync: Boolean,
        crossinline block: SharedPreferences.Editor.() -> Unit
    ) {
        if (sync) {
            flushPendingWrites()
            val editor = p.edit()
            editor.block()
            editor.commit()
        } else {
            pendingAsyncWrites.incrementAndGet()
            persistExecutor.execute {
                try {
                    runCatching {
                        val editor = p.edit()
                        editor.block()
                        editor.commit()
                    }
                } finally {
                    pendingAsyncWrites.decrementAndGet()
                }
            }
        }
    }

    fun init(context: Context) {
        flushPendingWrites()
        val appCtx = context.applicationContext ?: context
        if (prefs == null || boundAppContext?.get() !== appCtx) {
            synchronized(this) {
                if (prefs == null || boundAppContext?.get() !== appCtx) {
                    prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    boundAppContext = java.lang.ref.WeakReference(appCtx)
                }
            }
        }
    }

    fun isInitialized(): Boolean = prefs != null

    fun isWifiOnlyDownloadsEnabled(context: Context): Boolean {
        val p = prefs ?: (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return safeBoolean(p, KEY_WIFI_ONLY_DOWNLOADS, false)
    }

    fun loadDownloadDestination(context: Context): Pair<String, String?> {
        val p = prefs ?: (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dirType = safeString(p, KEY_DOWNLOAD_DIRECTORY_TYPE, Environment.DIRECTORY_DOWNLOADS)
            ?.takeIf { it.isNotBlank() } ?: Environment.DIRECTORY_DOWNLOADS
        val treeUri = safeString(p, KEY_DOWNLOAD_TREE_URI, null)?.takeIf { it.isNotBlank() }
        return dirType to treeUri
    }

    fun getDownloadSpeedLimitKbps(context: Context): Int {
        val p = prefs ?: (context.applicationContext ?: context)
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return com.example.downloads.BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(
            safeInt(
                p,
                KEY_DOWNLOAD_SPEED_LIMIT_KBPS,
                com.example.downloads.BrowserDownloadManager.UNLIMITED_SPEED_LIMIT_KBPS
            )
        )
    }

    fun applyToState(current: BrowserUiState): BrowserUiState {
        val p = prefs ?: return current
        flushPendingWrites()

        val rawTheme = safeString(p, KEY_THEME_MODE, current.themeMode.name)
        val migratedFromAmoled = rawTheme == "AMOLED"
        val themeMode = when {
            migratedFromAmoled -> ThemeMode.DARK
            rawTheme != null -> runCatching { ThemeMode.valueOf(rawTheme) }.getOrNull() ?: current.themeMode
            else -> current.themeMode
        }
        val amoledMode = safeBoolean(
            p,
            KEY_AMOLED_MODE,
            if (migratedFromAmoled) true else current.amoledMode
        )

        val allowedMenuIds = BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS
        val rawLoadedActiveMenu = loadStringList(p, KEY_ACTIVE_TOOL_MENU_IDS)
        val activeToolMenu = when {
            rawLoadedActiveMenu == null -> current.activeToolMenuIds
            else -> rawLoadedActiveMenu.filter { it in allowedMenuIds }
        }
        val loadedAvailableMenu = (loadStringList(p, KEY_AVAILABLE_TOOL_MENU_IDS) ?: current.availableToolMenuIds)
            .filter { it in allowedMenuIds && it !in activeToolMenu }
        val knownMenuTools = (activeToolMenu + loadedAvailableMenu).toSet()
        val availableToolMenu = loadedAvailableMenu + BrowserToolCatalog.ALL_TOOLS
            .map { it.id }
            .filter { it in allowedMenuIds && it !in knownMenuTools }

        val allowedBottomMenuIds = BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_ID_SET
        val rawLoadedBottomMenu = loadStringList(p, KEY_ACTIVE_BOTTOM_TOOL_MENU_IDS)
        val activeBottomToolMenu = when {
            rawLoadedBottomMenu == null -> current.activeBottomToolMenuIds
            else -> rawLoadedBottomMenu.filter { it in allowedBottomMenuIds }.distinct().take(3)
        }
        val loadedAvailableBottomMenu = (loadStringList(p, KEY_AVAILABLE_BOTTOM_TOOL_MENU_IDS) ?: current.availableBottomToolMenuIds)
            .filter { it in allowedBottomMenuIds && it !in activeBottomToolMenu }
            .distinct()
        val knownBottomMenuTools = (activeBottomToolMenu + loadedAvailableBottomMenu).toSet()
        val availableBottomToolMenu = loadedAvailableBottomMenu + BrowserToolCatalog.ALLOWED_BOTTOM_TOOL_MENU_IDS
            .filter { it !in knownBottomMenuTools }

        val allowedToolbarIds = BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS
        val loadedToolbar = loadStringList(p, KEY_ACTIVE_TOOLBAR_TOOL_IDS)
            ?.filter { it in allowedToolbarIds }
        val activeToolbar = when {
            loadedToolbar == null -> current.activeToolbarToolIds
            loadedToolbar.size in 4..6 -> loadedToolbar
            else -> (loadedToolbar + BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS.filter { it !in loadedToolbar }).take(5)
        }
        val loadedAvailableToolbar = (loadStringList(p, KEY_AVAILABLE_TOOLBAR_TOOL_IDS) ?: current.availableToolbarToolIds)
            .filter { it in allowedToolbarIds && it !in activeToolbar }
        val knownToolbarTools = (activeToolbar + loadedAvailableToolbar).toSet()
        val availableToolbar = loadedAvailableToolbar + (BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS + BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS)
            .filter { it !in knownToolbarTools }

        val resolvedSpeedDials = if (safeBoolean(p, KEY_SPEED_DIALS_SEEDED, false) || p.contains(KEY_SPEED_DIALS_JSON)) {
            loadSpeedDials(p) ?: current.speedDials
        } else {
            saveSpeedDialsInternal(p, current.speedDials)
            current.speedDials
        }
        val resolvedSpeedDialFolders = loadHomeFolders(p, KEY_SPEED_DIAL_FOLDERS_JSON, HomeFolderSection.SPEED_DIAL)
            ?: current.speedDialFolders
        val resolvedHomeBookmarkFolders = loadHomeFolders(p, KEY_HOME_BOOKMARK_FOLDERS_JSON, HomeFolderSection.BOOKMARK)
            ?: current.homeBookmarkFolders
        val resolvedHomeRecentFolders = loadHomeFolders(p, KEY_HOME_RECENT_FOLDERS_JSON, HomeFolderSection.RECENT)
            ?: current.homeRecentFolders
        val resolvedHomeBookmarkOrder = loadPlainStringList(p, KEY_HOME_BOOKMARK_ORDER)
            ?: current.homeBookmarkOrder
        val resolvedHomeRecentOrder = loadPlainStringList(p, KEY_HOME_RECENT_ORDER)
            ?: current.homeRecentOrder
        val resolvedBookmarks = loadBookmarksCache(p) ?: current.bookmarks
        val resolvedBookmarkFolders = loadBookmarkFoldersCache(p) ?: current.bookmarkFolders

        val savedTabs = loadTabs(p)
        val resolvedTabs = if (!savedTabs.isNullOrEmpty()) savedTabs else current.tabs
        val savedActiveId = safeString(p, KEY_ACTIVE_NORMAL_TAB_ID, null)
        val activeTab = resolvedTabs.firstOrNull { it.id == savedActiveId } ?: resolvedTabs.firstOrNull()
        val resolvedActiveTabId = activeTab?.id ?: current.activeTabId
        val restoreViewingWeb = !current.isIncognitoMode && activeTab != null && !activeTab.isHome && activeTab.url.isNotBlank()

        val customPrimary = if (p.contains(KEY_CUSTOM_PRIMARY_HEX)) {
            safeLong(p, KEY_CUSTOM_PRIMARY_HEX, current.customPrimaryHex ?: 0L)
        } else {
            current.customPrimaryHex
        }

        val legacyHideBars = safeBoolean(p, KEY_HIDE_BARS_ON_SCROLL, false)
        val hideAddressBar = safeBoolean(p, KEY_HIDE_ADDRESS_BAR_ON_SCROLL, legacyHideBars)
        val hideToolbar = safeBoolean(p, KEY_HIDE_TOOLBAR_ON_SCROLL, legacyHideBars)
        val recentSearches = (loadPlainStringList(p, KEY_RECENT_SEARCHES) ?: current.recentSearches)
            .filterNot { com.example.webview.SystemWebViewEngine.isValidWebsite(it) }

        return current.copy(
            themeMode = themeMode,
            amoledMode = amoledMode,
            materialDesignUi = safeBoolean(p, KEY_MATERIAL_DESIGN_UI, current.materialDesignUi),
            uiDesignTier = safeString(p, KEY_UI_DESIGN_TIER, current.uiDesignTier.name)
                ?.let { raw -> runCatching { UiDesignTier.valueOf(raw) }.getOrNull() }
                ?: current.uiDesignTier,
            blurUiEnabled = safeBoolean(p, KEY_BLUR_UI_ENABLED, current.blurUiEnabled),
            floatingToolbarEnabled = safeBoolean(p, KEY_FLOATING_TOOLBAR_ENABLED, current.floatingToolbarEnabled),
            pillAddressBarEnabled = safeBoolean(p, KEY_PILL_ADDRESS_BAR_ENABLED, current.pillAddressBarEnabled),
            floatingAddressBarEnabled = safeBoolean(p, KEY_FLOATING_ADDRESS_BAR_ENABLED, current.floatingAddressBarEnabled),
            addressBarPosition = com.example.model.AddressBarPosition.fromStorageName(
                safeString(p, KEY_ADDRESS_BAR_POSITION, current.addressBarPosition.name)
            ),
            narrowBarsEnabled = safeBoolean(p, KEY_NARROW_BARS_ENABLED, current.narrowBarsEnabled),
            reduceAnimations = safeBoolean(p, KEY_REDUCE_ANIMATIONS, current.reduceAnimations),
            animationScale = safeFloat(p, KEY_ANIMATION_SCALE, current.animationScale).coerceIn(0f, 1f),
            lastActiveAnimationScale = safeFloat(
                p,
                KEY_LAST_ACTIVE_ANIMATION_SCALE,
                safeFloat(p, KEY_ANIMATION_SCALE, current.animationScale).takeIf { it > 0f } ?: current.lastActiveAnimationScale
            ).takeIf { it > 0f } ?: 1f,
            animationType = safeString(p, KEY_ANIMATION_TYPE, current.animationType.name)
                ?.let { raw -> runCatching { AnimationType.valueOf(raw) }.getOrNull() }
                ?: current.animationType,
            defaultSearchEngine = safeString(p, KEY_DEFAULT_SEARCH_ENGINE, current.defaultSearchEngine)
                ?.takeIf { it.isNotBlank() } ?: current.defaultSearchEngine,
            searchSuggestionsEnabled = safeBoolean(p, KEY_SEARCH_SUGGESTIONS_ENABLED, current.searchSuggestionsEnabled),
            recentSearches = recentSearches,
            bookmarks = resolvedBookmarks,
            bookmarkFolders = resolvedBookmarkFolders,
            uiGradientEnabled = safeBoolean(p, KEY_UI_GRADIENT_ENABLED, current.uiGradientEnabled),
            uiGradientId = safeString(p, KEY_UI_GRADIENT_ID, current.uiGradientId),
            customPrimaryHex = customPrimary,
            showSpeedDialsOnHome = safeBoolean(p, KEY_SHOW_SPEED_DIALS, current.showSpeedDialsOnHome),
            showBookmarksOnHome = safeBoolean(p, KEY_SHOW_BOOKMARKS, current.showBookmarksOnHome),
            showRecentOnHome = safeBoolean(p, KEY_SHOW_RECENT, current.showRecentOnHome),
            hideAddressBarOnScroll = hideAddressBar,
            hideToolbarOnScroll = hideToolbar,
            areWebBarsVisible = if (!hideAddressBar && !hideToolbar) true else current.areWebBarsVisible,
            desktopMode = run {
                val legacyDesktop = safeBoolean(p, KEY_DESKTOP_MODE, current.desktopMode)
                val resolvedMode = com.example.model.BrowserViewMode.fromStorageName(
                    safeString(p, KEY_BROWSER_VIEW_MODE, null),
                    fallbackDesktop = legacyDesktop
                )
                resolvedMode == com.example.model.BrowserViewMode.DESKTOP
            },
            viewMode = com.example.model.BrowserViewMode.fromStorageName(
                safeString(p, KEY_BROWSER_VIEW_MODE, null),
                fallbackDesktop = safeBoolean(p, KEY_DESKTOP_MODE, current.desktopMode)
            ),
            javaScriptEnabled = safeBoolean(p, KEY_JAVASCRIPT_ENABLED, current.javaScriptEnabled),
            blockThirdPartyCookies = safeBoolean(p, KEY_BLOCK_THIRD_PARTY_COOKIES, current.blockThirdPartyCookies),
            adBlockEnabled = safeBoolean(p, KEY_AD_BLOCK_ENABLED, current.adBlockEnabled),
            safeBrowsingEnabled = safeBoolean(p, KEY_SAFE_BROWSING_ENABLED, current.safeBrowsingEnabled),
            httpsOnlyMode = safeBoolean(p, KEY_HTTPS_ONLY_MODE, current.httpsOnlyMode),
            antiTrackingStrictEnabled = safeBoolean(p, KEY_ANTI_TRACKING_STRICT, current.antiTrackingStrictEnabled),
            dataSavingEnabled = safeBoolean(p, KEY_DATA_SAVING_ENABLED, current.dataSavingEnabled),
            forceDarkWeb = safeBoolean(p, KEY_FORCE_DARK_WEB, current.forceDarkWeb),
            textZoomPercent = safeInt(p, KEY_TEXT_ZOOM_PERCENT, current.textZoomPercent).coerceIn(70, 150),
            webZoomPercent = safeInt(p, KEY_WEB_ZOOM_PERCENT, current.webZoomPercent).coerceIn(70, 150),
            pinchToZoomEnabled = safeBoolean(p, KEY_PINCH_TO_ZOOM_ENABLED, current.pinchToZoomEnabled),
            textWrapEnabled = safeBoolean(p, KEY_TEXT_WRAP_ENABLED, current.textWrapEnabled),
            isFullscreen = safeBoolean(p, KEY_IS_FULLSCREEN, current.isFullscreen),
            activeToolMenuIds = activeToolMenu,
            availableToolMenuIds = availableToolMenu,
            activeBottomToolMenuIds = activeBottomToolMenu,
            availableBottomToolMenuIds = availableBottomToolMenu,
            activeToolbarToolIds = activeToolbar,
            availableToolbarToolIds = availableToolbar,
            speedDials = resolvedSpeedDials,
            speedDialFolders = resolvedSpeedDialFolders,
            homeBookmarkFolders = resolvedHomeBookmarkFolders,
            homeRecentFolders = resolvedHomeRecentFolders,
            homeBookmarkOrder = resolvedHomeBookmarkOrder,
            homeRecentOrder = resolvedHomeRecentOrder,
            tabs = resolvedTabs,
            activeTabId = resolvedActiveTabId,
            isViewingWeb = restoreViewingWeb,
            currentUrl = if (restoreViewingWeb) activeTab!!.url else "",
            searchInput = if (restoreViewingWeb) activeTab!!.url else "",
            webPageTitle = if (restoreViewingWeb) activeTab!!.title else "Home",
            wifiOnlyDownloads = safeBoolean(p, KEY_WIFI_ONLY_DOWNLOADS, current.wifiOnlyDownloads),
            showDownloadPreview = safeBoolean(p, KEY_SHOW_DOWNLOAD_PREVIEW, current.showDownloadPreview),
            popupDownloadMenuEnabled = safeBoolean(p, KEY_POPUP_DOWNLOAD_MENU_ENABLED, current.popupDownloadMenuEnabled),
            downloadSwipeGesturesEnabled = safeBoolean(p, KEY_DOWNLOAD_SWIPE_GESTURES_ENABLED, current.downloadSwipeGesturesEnabled),
            downloadDirectoryType = safeString(p, KEY_DOWNLOAD_DIRECTORY_TYPE, current.downloadDirectoryType)
                ?.takeIf { it.isNotBlank() } ?: current.downloadDirectoryType,
            downloadTreeUri = safeString(p, KEY_DOWNLOAD_TREE_URI, current.downloadTreeUri)?.takeIf { it.isNotBlank() },
            downloadLocationLabel = run {
                val savedTree = safeString(p, KEY_DOWNLOAD_TREE_URI, current.downloadTreeUri)?.takeIf { it.isNotBlank() }
                val savedDirType = safeString(p, KEY_DOWNLOAD_DIRECTORY_TYPE, current.downloadDirectoryType)
                    ?.takeIf { it.isNotBlank() } ?: current.downloadDirectoryType
                val rawLabel = safeString(p, KEY_DOWNLOAD_LOCATION_LABEL, current.downloadLocationLabel)
                    ?.takeIf { it.isNotBlank() } ?: current.downloadLocationLabel
                if (savedTree == null && savedDirType == android.os.Environment.DIRECTORY_DOWNLOADS && rawLabel == "Downloads") {
                    "Downloads/Browson"
                } else {
                    rawLabel
                }
            },
            maxConcurrentDownloads = com.example.downloads.BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(
                safeInt(p, KEY_MAX_CONCURRENT_DOWNLOADS, current.maxConcurrentDownloads)
            ),
            multiThreadEnabled = safeBoolean(p, KEY_MULTI_THREAD_ENABLED, current.multiThreadEnabled),
            multiThreadCount = com.example.downloads.BrowserDownloadManager.sanitizeMultiThreadCount(
                safeInt(p, KEY_MULTI_THREAD_COUNT, current.multiThreadCount)
            ),
            downloadSpeedLimitKbps = com.example.downloads.BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(
                safeInt(p, KEY_DOWNLOAD_SPEED_LIMIT_KBPS, current.downloadSpeedLimitKbps)
            ),
            saveLoginDetailsEnabled = safeBoolean(p, KEY_SAVE_LOGIN_DETAILS_ENABLED, current.saveLoginDetailsEnabled),
            keepWebsitesLoggedIn = true,
            siteThemeColorBarEnabled = safeBoolean(p, KEY_SITE_THEME_COLOR_BAR_ENABLED, current.siteThemeColorBarEnabled),
            showTabPreviews = safeBoolean(p, KEY_SHOW_TAB_PREVIEWS, current.showTabPreviews),
            appSecurityEnabled = safeBoolean(p, KEY_APP_SECURITY_ENABLED, current.appSecurityEnabled),
            externalAppLinkMode = safeString(p, KEY_EXTERNAL_APP_LINK_MODE, current.externalAppLinkMode.name)
                ?.let { raw -> runCatching { ExternalAppLinkMode.valueOf(raw) }.getOrNull() }
                ?: current.externalAppLinkMode,
            pullToRefreshEnabled = safeBoolean(p, KEY_PULL_TO_REFRESH_ENABLED, current.pullToRefreshEnabled),
            swipeToolbarToSwitchTabsEnabled = safeBoolean(
                p,
                KEY_SWIPE_TOOLBAR_TABS_ENABLED,
                current.swipeToolbarToSwitchTabsEnabled
            ),
            mediaGrabberEnabled = safeBoolean(
                p,
                KEY_MEDIA_GRABBER_ENABLED,
                current.mediaGrabberEnabled
            ),
            pageMediaSniffingEnabled = safeBoolean(
                p,
                KEY_PAGE_MEDIA_SNIFFING_ENABLED,
                current.pageMediaSniffingEnabled
            ),
            detectHlsStreamsEnabled = safeBoolean(
                p,
                KEY_DETECT_HLS_STREAMS_ENABLED,
                current.detectHlsStreamsEnabled
            ),
            detectAudioMediaEnabled = safeBoolean(
                p,
                KEY_DETECT_AUDIO_MEDIA_ENABLED,
                current.detectAudioMediaEnabled
            ),
            mediaFilterEnabled = safeBoolean(
                p,
                KEY_MEDIA_FILTER_ENABLED,
                current.mediaFilterEnabled
            ),
            mediaFilterMinDurationSec = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(
                safeInt(p, KEY_MEDIA_FILTER_MIN_DURATION_SEC, current.mediaFilterMinDurationSec)
            ),
            mediaFilterMinSizeBytes = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(
                safeLong(p, KEY_MEDIA_FILTER_MIN_SIZE_BYTES, current.mediaFilterMinSizeBytes)
            ),
            mediaFilterMaxQualityP = com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(
                safeInt(p, KEY_MEDIA_FILTER_MAX_QUALITY_P, current.mediaFilterMaxQualityP)
            ),
            backgroundMediaPlaybackEnabled = safeBoolean(
                p,
                KEY_BACKGROUND_MEDIA_PLAYBACK_ENABLED,
                current.backgroundMediaPlaybackEnabled
            ),
            mediaGrabberWishlist = loadPlainStringList(p, KEY_MEDIA_GRABBER_WISHLIST)
                ?.mapNotNull { com.example.webview.PageMediaSniffer.normalizeSiteDomain(it).takeIf(String::isNotBlank) }
                ?.distinct()
                ?: current.mediaGrabberWishlist,
            mediaGrabberBlacklist = loadPlainStringList(p, KEY_MEDIA_GRABBER_BLACKLIST)
                ?.mapNotNull { com.example.webview.PageMediaSniffer.normalizeSiteDomain(it).takeIf(String::isNotBlank) }
                ?.distinct()
                ?: current.mediaGrabberBlacklist,
            smartTabControlEnabled = safeBoolean(
                p,
                KEY_SMART_TAB_CONTROL_ENABLED,
                current.smartTabControlEnabled
            ),
            runningTabLimitEnabled = safeBoolean(
                p,
                KEY_RUNNING_TAB_LIMIT_ENABLED,
                current.runningTabLimitEnabled
            ),
            runningTabLimitCount = safeInt(
                p,
                KEY_RUNNING_TAB_LIMIT_COUNT,
                current.runningTabLimitCount
            ).coerceIn(1, 20),
            tabGroupingEnabled = safeBoolean(
                p,
                KEY_TAB_GROUPING_ENABLED,
                current.tabGroupingEnabled
            ),
            tabAnimationEnabled = safeBoolean(
                p,
                KEY_TAB_ANIMATION_ENABLED,
                current.tabAnimationEnabled
            ),
            tabAnimationScale = safeFloat(
                p,
                KEY_TAB_ANIMATION_SCALE,
                current.tabAnimationScale
            ).coerceIn(0.25f, 1f),
            tabFreezeEnabled = safeBoolean(
                p,
                KEY_TAB_FREEZE_ENABLED,
                current.tabFreezeEnabled
            ),
            tabFreezeTimeoutMinutes = safeInt(
                p,
                KEY_TAB_FREEZE_TIMEOUT_MINUTES,
                current.tabFreezeTimeoutMinutes
            ).coerceIn(
                com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES
            ),
            smartCacheEnabled = safeBoolean(
                p,
                KEY_SMART_CACHE_ENABLED,
                current.smartCacheEnabled
            ),
            clearUnnecessaryCacheOnExit = safeBoolean(
                p,
                KEY_CLEAR_UNNECESSARY_CACHE_ON_EXIT,
                current.clearUnnecessaryCacheOnExit
            ),
            autoCleanCache24hEnabled = safeBoolean(
                p,
                KEY_AUTO_CLEAN_CACHE_24H,
                current.autoCleanCache24hEnabled
            ),
            autoCleanCache7dEnabled = safeBoolean(
                p,
                KEY_AUTO_CLEAN_CACHE_7D,
                current.autoCleanCache7dEnabled
            ),
            autoCleanCache14dEnabled = safeBoolean(
                p,
                KEY_AUTO_CLEAN_CACHE_14D,
                current.autoCleanCache14dEnabled
            ),
            clearDataOnExitSelection = com.example.ui.ClearDataSelection.decodeKeys(
                p.getString(KEY_CLEAR_DATA_ON_EXIT_TYPES, null)
            ),
            homeWallpaperEnabled = safeBoolean(p, KEY_HOME_BG_WALLPAPER_ENABLED, current.homeWallpaperEnabled),
            homeWallpapers = HomeWallpaperStore.decodeWallpapers(
                safeString(p, KEY_HOME_BG_WALLPAPERS_JSON, null)
            ),
            selectedHomeWallpaperId = safeString(p, KEY_HOME_BG_WALLPAPER_SELECTED_ID, current.selectedHomeWallpaperId)
                ?.takeIf { it.isNotBlank() }
        )
    }

    private fun safeBoolean(p: SharedPreferences, key: String, fallback: Boolean): Boolean =
        when (val v = p.all[key]) {
            is Boolean -> v
            is String -> v.toBooleanStrictOrNull() ?: fallback
            else -> fallback
        }

    private fun safeInt(p: SharedPreferences, key: String, fallback: Int): Int =
        when (val v = p.all[key]) {
            is Int -> v
            is Long -> v.toInt()
            is Float -> v.toInt()
            is String -> v.toIntOrNull() ?: fallback
            else -> fallback
        }

    private fun safeLong(p: SharedPreferences, key: String, fallback: Long): Long =
        when (val v = p.all[key]) {
            is Long -> v
            is Int -> v.toLong()
            is String -> v.toLongOrNull() ?: fallback
            else -> fallback
        }

    private fun safeFloat(p: SharedPreferences, key: String, fallback: Float): Float =
        when (val v = p.all[key]) {
            is Float -> v
            is Double -> v.toFloat()
            is Int -> v.toFloat()
            is Long -> v.toFloat()
            is String -> v.toFloatOrNull() ?: fallback
            else -> fallback
        }

    private fun safeString(p: SharedPreferences, key: String, fallback: String?): String? =
        when (val v = p.all[key]) {
            is String -> v
            null -> fallback
            else -> runCatching { p.getString(key, fallback) }.getOrDefault(fallback)
        }

    fun saveSettings(state: BrowserUiState, sync: Boolean = true) {
        val p = prefs ?: return
        val recentSearchesSnapshot = state.recentSearches.toList()
        val activeToolMenuSnapshot = state.activeToolMenuIds.toList()
        val availableToolMenuSnapshot = state.availableToolMenuIds.toList()
        val activeBottomToolMenuSnapshot = state.activeBottomToolMenuIds.toList()
        val availableBottomToolMenuSnapshot = state.availableBottomToolMenuIds.toList()
        val activeToolbarSnapshot = state.activeToolbarToolIds.toList()
        val availableToolbarSnapshot = state.availableToolbarToolIds.toList()
        persistBatch(p, sync) {
            putString(KEY_THEME_MODE, state.themeMode.name)
            putBoolean(KEY_AMOLED_MODE, state.amoledMode)
            putBoolean(KEY_MATERIAL_DESIGN_UI, state.materialDesignUi)
            putString(KEY_UI_DESIGN_TIER, state.uiDesignTier.name)
            putBoolean(KEY_BLUR_UI_ENABLED, state.blurUiEnabled)
            putBoolean(KEY_FLOATING_TOOLBAR_ENABLED, state.floatingToolbarEnabled)
            putBoolean(KEY_PILL_ADDRESS_BAR_ENABLED, state.pillAddressBarEnabled)
            putBoolean(KEY_FLOATING_ADDRESS_BAR_ENABLED, state.floatingAddressBarEnabled)
            putString(KEY_ADDRESS_BAR_POSITION, state.addressBarPosition.name)
            putBoolean(KEY_NARROW_BARS_ENABLED, state.narrowBarsEnabled)
            putBoolean(KEY_REDUCE_ANIMATIONS, state.reduceAnimations)
            putFloat(KEY_ANIMATION_SCALE, state.animationScale)
            putFloat(KEY_LAST_ACTIVE_ANIMATION_SCALE, state.lastActiveAnimationScale)
            putString(KEY_ANIMATION_TYPE, state.animationType.name)
            putString(KEY_DEFAULT_SEARCH_ENGINE, state.defaultSearchEngine)
            putBoolean(KEY_SEARCH_SUGGESTIONS_ENABLED, state.searchSuggestionsEnabled)
            putBoolean(KEY_UI_GRADIENT_ENABLED, state.uiGradientEnabled)
            if (state.uiGradientId == null) remove(KEY_UI_GRADIENT_ID) else putString(KEY_UI_GRADIENT_ID, state.uiGradientId)
            if (state.customPrimaryHex == null) remove(KEY_CUSTOM_PRIMARY_HEX) else putLong(KEY_CUSTOM_PRIMARY_HEX, state.customPrimaryHex)
            putBoolean(KEY_SHOW_SPEED_DIALS, state.showSpeedDialsOnHome)
            putBoolean(KEY_SHOW_BOOKMARKS, state.showBookmarksOnHome)
            putBoolean(KEY_SHOW_RECENT, state.showRecentOnHome)
            putBoolean(KEY_HIDE_ADDRESS_BAR_ON_SCROLL, state.hideAddressBarOnScroll)
            putBoolean(KEY_HIDE_TOOLBAR_ON_SCROLL, state.hideToolbarOnScroll)
            putString(KEY_RECENT_SEARCHES, encodeStringList(recentSearchesSnapshot))
            putBoolean(KEY_DESKTOP_MODE, state.desktopMode)
            putString(KEY_BROWSER_VIEW_MODE, state.viewMode.name)
            putBoolean(KEY_JAVASCRIPT_ENABLED, state.javaScriptEnabled)
            putBoolean(KEY_BLOCK_THIRD_PARTY_COOKIES, state.blockThirdPartyCookies)
            putBoolean(KEY_AD_BLOCK_ENABLED, state.adBlockEnabled)
            putBoolean(KEY_SAFE_BROWSING_ENABLED, state.safeBrowsingEnabled)
            putBoolean(KEY_HTTPS_ONLY_MODE, state.httpsOnlyMode)
            putBoolean(KEY_ANTI_TRACKING_STRICT, state.antiTrackingStrictEnabled)
            putBoolean(KEY_DATA_SAVING_ENABLED, state.dataSavingEnabled)
            putBoolean(KEY_FORCE_DARK_WEB, state.forceDarkWeb)
            putInt(KEY_TEXT_ZOOM_PERCENT, state.textZoomPercent.coerceIn(70, 150))
            putInt(KEY_WEB_ZOOM_PERCENT, state.webZoomPercent.coerceIn(70, 150))
            putBoolean(KEY_PINCH_TO_ZOOM_ENABLED, state.pinchToZoomEnabled)
            putBoolean(KEY_TEXT_WRAP_ENABLED, state.textWrapEnabled)
            putBoolean(KEY_IS_FULLSCREEN, state.isFullscreen)
            putString(KEY_ACTIVE_TOOL_MENU_IDS, encodeStringList(activeToolMenuSnapshot))
            putString(KEY_AVAILABLE_TOOL_MENU_IDS, encodeStringList(availableToolMenuSnapshot))
            putString(KEY_ACTIVE_BOTTOM_TOOL_MENU_IDS, encodeStringList(activeBottomToolMenuSnapshot))
            putString(KEY_AVAILABLE_BOTTOM_TOOL_MENU_IDS, encodeStringList(availableBottomToolMenuSnapshot))
            putString(KEY_ACTIVE_TOOLBAR_TOOL_IDS, encodeStringList(activeToolbarSnapshot))
            putString(KEY_AVAILABLE_TOOLBAR_TOOL_IDS, encodeStringList(availableToolbarSnapshot))
            putBoolean(KEY_WIFI_ONLY_DOWNLOADS, state.wifiOnlyDownloads)
            putBoolean(KEY_SHOW_DOWNLOAD_PREVIEW, state.showDownloadPreview)
            putBoolean(KEY_POPUP_DOWNLOAD_MENU_ENABLED, state.popupDownloadMenuEnabled)
            putBoolean(KEY_DOWNLOAD_SWIPE_GESTURES_ENABLED, state.downloadSwipeGesturesEnabled)
            putString(KEY_DOWNLOAD_DIRECTORY_TYPE, state.downloadDirectoryType)
            if (state.downloadTreeUri.isNullOrBlank()) remove(KEY_DOWNLOAD_TREE_URI) else putString(KEY_DOWNLOAD_TREE_URI, state.downloadTreeUri)
            putString(KEY_DOWNLOAD_LOCATION_LABEL, state.downloadLocationLabel)
            putInt(
                KEY_MAX_CONCURRENT_DOWNLOADS,
                com.example.downloads.BrowserDownloadManager.sanitizeConcurrentDownloadsLimit(state.maxConcurrentDownloads)
            )
            putBoolean(KEY_MULTI_THREAD_ENABLED, state.multiThreadEnabled)
            putInt(
                KEY_MULTI_THREAD_COUNT,
                com.example.downloads.BrowserDownloadManager.sanitizeMultiThreadCount(state.multiThreadCount)
            )
            putInt(
                KEY_DOWNLOAD_SPEED_LIMIT_KBPS,
                com.example.downloads.BrowserDownloadManager.sanitizeDownloadSpeedLimitKbps(state.downloadSpeedLimitKbps)
            )
            putBoolean(KEY_SAVE_LOGIN_DETAILS_ENABLED, state.saveLoginDetailsEnabled)
            putBoolean(KEY_KEEP_WEBSITES_LOGGED_IN, true)
            putBoolean(KEY_SITE_THEME_COLOR_BAR_ENABLED, state.siteThemeColorBarEnabled)
            putBoolean(KEY_SHOW_TAB_PREVIEWS, state.showTabPreviews)
            putBoolean(KEY_APP_SECURITY_ENABLED, state.appSecurityEnabled)
            putString(KEY_EXTERNAL_APP_LINK_MODE, state.externalAppLinkMode.name)
            putBoolean(KEY_PULL_TO_REFRESH_ENABLED, state.pullToRefreshEnabled)
            putBoolean(KEY_SWIPE_TOOLBAR_TABS_ENABLED, state.swipeToolbarToSwitchTabsEnabled)
            putBoolean(KEY_SMART_TAB_CONTROL_ENABLED, state.smartTabControlEnabled)
            putBoolean(KEY_RUNNING_TAB_LIMIT_ENABLED, state.runningTabLimitEnabled)
            putInt(KEY_RUNNING_TAB_LIMIT_COUNT, state.runningTabLimitCount.coerceIn(1, 20))
            putBoolean(KEY_TAB_GROUPING_ENABLED, state.tabGroupingEnabled)
            putBoolean(KEY_TAB_ANIMATION_ENABLED, state.tabAnimationEnabled)
            putFloat(KEY_TAB_ANIMATION_SCALE, state.tabAnimationScale.coerceIn(0.25f, 1f))
            putBoolean(KEY_TAB_FREEZE_ENABLED, state.tabFreezeEnabled)
            putInt(
                KEY_TAB_FREEZE_TIMEOUT_MINUTES,
                state.tabFreezeTimeoutMinutes.coerceIn(
                    com.example.webview.TabWebViewPool.MIN_TAB_FREEZE_MINUTES,
                    com.example.webview.TabWebViewPool.MAX_TAB_FREEZE_MINUTES
                )
            )
            putBoolean(KEY_SMART_CACHE_ENABLED, state.smartCacheEnabled)
            putBoolean(KEY_CLEAR_UNNECESSARY_CACHE_ON_EXIT, state.clearUnnecessaryCacheOnExit)
            putBoolean(KEY_AUTO_CLEAN_CACHE_24H, state.autoCleanCache24hEnabled)
            putBoolean(KEY_AUTO_CLEAN_CACHE_7D, state.autoCleanCache7dEnabled)
            putBoolean(KEY_AUTO_CLEAN_CACHE_14D, state.autoCleanCache14dEnabled)
            putString(KEY_CLEAR_DATA_ON_EXIT_TYPES, state.clearDataOnExitSelection.encodeKeys())
            putBoolean(KEY_MEDIA_GRABBER_ENABLED, state.mediaGrabberEnabled)
            putBoolean(KEY_PAGE_MEDIA_SNIFFING_ENABLED, state.pageMediaSniffingEnabled)
            putBoolean(KEY_DETECT_HLS_STREAMS_ENABLED, state.detectHlsStreamsEnabled)
            putBoolean(KEY_DETECT_AUDIO_MEDIA_ENABLED, state.detectAudioMediaEnabled)
            putBoolean(KEY_MEDIA_FILTER_ENABLED, state.mediaFilterEnabled)
            putInt(
                KEY_MEDIA_FILTER_MIN_DURATION_SEC,
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinDurationSec(state.mediaFilterMinDurationSec)
            )
            putLong(
                KEY_MEDIA_FILTER_MIN_SIZE_BYTES,
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMinSizeBytes(state.mediaFilterMinSizeBytes)
            )
            putInt(
                KEY_MEDIA_FILTER_MAX_QUALITY_P,
                com.example.webview.PageMediaSniffer.sanitizeMediaFilterMaxQualityP(state.mediaFilterMaxQualityP)
            )
            putBoolean(KEY_BACKGROUND_MEDIA_PLAYBACK_ENABLED, state.backgroundMediaPlaybackEnabled)
            putString(KEY_MEDIA_GRABBER_WISHLIST, encodeStringList(state.mediaGrabberWishlist))
            putString(KEY_MEDIA_GRABBER_BLACKLIST, encodeStringList(state.mediaGrabberBlacklist))
            putBoolean(KEY_HOME_BG_WALLPAPER_ENABLED, state.homeWallpaperEnabled)
            if (state.selectedHomeWallpaperId.isNullOrBlank()) {
                remove(KEY_HOME_BG_WALLPAPER_SELECTED_ID)
            } else {
                putString(KEY_HOME_BG_WALLPAPER_SELECTED_ID, state.selectedHomeWallpaperId)
            }
            putString(KEY_HOME_BG_WALLPAPERS_JSON, HomeWallpaperStore.encodeWallpapers(state.homeWallpapers))
        }
    }

    /**
     * Reads device total RAM once on the very first app launch and tunes
     * animation and tab settings accordingly. Never overwrites user choices
     * on subsequent launches.
     */
    fun applyFirstRunRamDefaults(context: Context, current: BrowserUiState): BrowserUiState {
        val p = prefs ?: return current
        if (safeBoolean(p, KEY_DEVICE_RAM_DEFAULTS_APPLIED, false)) {
            return current
        }

        val totalRamBytes = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val memInfo = android.app.ActivityManager.MemoryInfo()
            if (am != null) {
                am.getMemoryInfo(memInfo)
                memInfo.totalMem
            } else {
                0L
            }
        }.getOrDefault(0L)

        // If RAM could not be determined, keep current defaults and mark done so we don't retry unexpectedly.
        if (totalRamBytes <= 0L) {
            p.edit().putBoolean(KEY_DEVICE_RAM_DEFAULTS_APPLIED, true).apply()
            return current
        }

        val totalGib = totalRamBytes.toFloat() / (1024f * 1024f * 1024f)

        val tuned = when {
            totalGib <= 2.35f -> current.copy(
                // 2 GB RAM device
                animationScale = 0.25f,
                lastActiveAnimationScale = 0.25f,
                tabAnimationEnabled = false,
                runningTabLimitEnabled = true,
                runningTabLimitCount = 2,
                smartTabControlEnabled = false,
                tabFreezeEnabled = false
            )
            totalGib <= 3.35f -> current.copy(
                // 3 GB RAM device
                animationScale = 0.25f,
                lastActiveAnimationScale = 0.25f,
                tabAnimationEnabled = true,
                tabAnimationScale = 0.25f,
                runningTabLimitEnabled = true,
                runningTabLimitCount = 5,
                tabFreezeEnabled = true,
                tabFreezeTimeoutMinutes = 2,
                smartTabControlEnabled = false
            )
            totalGib <= 4.35f -> current.copy(
                // 4 GB RAM device
                animationScale = 0.75f,
                lastActiveAnimationScale = 0.75f,
                tabAnimationEnabled = true,
                tabAnimationScale = 0.5f,
                smartTabControlEnabled = true,
                tabFreezeEnabled = false,
                runningTabLimitEnabled = false
            )
            else -> current.copy(
                // Above 4 GB RAM device
                animationScale = 1.0f,
                lastActiveAnimationScale = 1.0f,
                tabAnimationEnabled = true,
                tabAnimationScale = 0.75f,
                tabFreezeEnabled = true,
                tabFreezeTimeoutMinutes = 5,
                runningTabLimitEnabled = true,
                runningTabLimitCount = 10,
                smartTabControlEnabled = false
            )
        }

        p.edit()
            .putBoolean(KEY_DEVICE_RAM_DEFAULTS_APPLIED, true)
            .putFloat(KEY_ANIMATION_SCALE, tuned.animationScale)
            .putFloat(KEY_LAST_ACTIVE_ANIMATION_SCALE, tuned.lastActiveAnimationScale)
            .putBoolean(KEY_TAB_ANIMATION_ENABLED, tuned.tabAnimationEnabled)
            .putFloat(KEY_TAB_ANIMATION_SCALE, tuned.tabAnimationScale)
            .putBoolean(KEY_SMART_TAB_CONTROL_ENABLED, tuned.smartTabControlEnabled)
            .putBoolean(KEY_RUNNING_TAB_LIMIT_ENABLED, tuned.runningTabLimitEnabled)
            .putInt(KEY_RUNNING_TAB_LIMIT_COUNT, tuned.runningTabLimitCount)
            .putBoolean(KEY_TAB_FREEZE_ENABLED, tuned.tabFreezeEnabled)
            .putInt(KEY_TAB_FREEZE_TIMEOUT_MINUTES, tuned.tabFreezeTimeoutMinutes)
            .apply()

        return tuned
    }

    fun saveSpeedDials(speedDials: List<SpeedDialItem>, sync: Boolean = false) {
        val p = prefs ?: return
        saveSpeedDialsInternal(p, speedDials, sync)
    }

    fun saveSpeedDialFolders(folders: List<HomeIconFolder>, sync: Boolean = false) {
        val p = prefs ?: return
        saveHomeFoldersInternal(p, KEY_SPEED_DIAL_FOLDERS_JSON, folders, sync)
    }

    fun saveHomeBookmarkFolders(folders: List<HomeIconFolder>, sync: Boolean = false) {
        val p = prefs ?: return
        saveHomeFoldersInternal(p, KEY_HOME_BOOKMARK_FOLDERS_JSON, folders, sync)
    }

    fun saveHomeRecentFolders(folders: List<HomeIconFolder>, sync: Boolean = false) {
        val p = prefs ?: return
        saveHomeFoldersInternal(p, KEY_HOME_RECENT_FOLDERS_JSON, folders, sync)
    }

    fun saveHomeBookmarkOrder(order: List<String>, sync: Boolean = false) {
        val p = prefs ?: return
        val snapshot = order.toList()
        persistBatch(p, sync) {
            putString(KEY_HOME_BOOKMARK_ORDER, encodeStringList(snapshot))
        }
    }

    fun saveHomeRecentOrder(order: List<String>, sync: Boolean = false) {
        val p = prefs ?: return
        val snapshot = order.toList()
        persistBatch(p, sync) {
            putString(KEY_HOME_RECENT_ORDER, encodeStringList(snapshot))
        }
    }

    fun saveHomeFolders(
        speedDialFolders: List<HomeIconFolder>,
        homeBookmarkFolders: List<HomeIconFolder>,
        homeRecentFolders: List<HomeIconFolder>? = null,
        sync: Boolean = false
    ) {
        val p = prefs ?: return
        val sdFoldersSnapshot = speedDialFolders.toList()
        val bmFoldersSnapshot = homeBookmarkFolders.toList()
        val recentFoldersSnapshot = homeRecentFolders?.toList()
        persistBatch(p, sync) {
            putString(KEY_SPEED_DIAL_FOLDERS_JSON, encodeHomeFolders(sdFoldersSnapshot))
            putString(KEY_HOME_BOOKMARK_FOLDERS_JSON, encodeHomeFolders(bmFoldersSnapshot))
            if (recentFoldersSnapshot != null) {
                putString(KEY_HOME_RECENT_FOLDERS_JSON, encodeHomeFolders(recentFoldersSnapshot))
            }
        }
    }

    fun saveNormalTabs(tabs: List<BrowserTab>, activeTabId: String?, sync: Boolean = false) {
        val p = prefs ?: return
        val normalTabsSnapshot = tabs.filterNot { it.isIncognito }
        persistBatch(p, sync) {
            val arr = JSONArray()
            normalTabsSnapshot.forEach { tab ->
                arr.put(
                    JSONObject()
                        .put("id", tab.id)
                        .put("title", tab.title)
                        .put("url", tab.url)
                        .put("isHome", tab.isHome)
                        .put("isPinned", tab.isPinned)
                        .put("scrollY", tab.scrollY.coerceAtLeast(0))
                        .put("ytBgPlay", tab.youtubeBackgroundPlayEnabled)
                        .apply {
                            if (!tab.groupName.isNullOrBlank()) put("groupName", tab.groupName)
                            if (tab.groupColorHex != null) put("groupColorHex", tab.groupColorHex)
                        }
                )
            }
            putString(KEY_NORMAL_TABS_JSON, arr.toString())
            if (!activeTabId.isNullOrBlank()) {
                putString(KEY_ACTIVE_NORMAL_TAB_ID, activeTabId)
            }
        }
    }

    private fun saveSpeedDialsInternal(
        p: SharedPreferences,
        speedDials: List<SpeedDialItem>,
        sync: Boolean = false
    ) {
        val speedDialsSnapshot = speedDials.toList()
        persistBatch(p, sync) {
            val arr = JSONArray()
            speedDialsSnapshot.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("url", item.url)
                        .put("initial", item.initial)
                        .put("colorHex", item.colorHex)
                        .apply {
                            if (item.customIconUrl != null) put("customIconUrl", item.customIconUrl)
                        }
                )
            }
            putBoolean(KEY_SPEED_DIALS_SEEDED, true)
            putString(KEY_SPEED_DIALS_JSON, arr.toString())
        }
    }

    private fun loadSpeedDials(p: SharedPreferences): List<SpeedDialItem>? {
        val raw = p.getString(KEY_SPEED_DIALS_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val title = obj.optString("title")
                    val url = obj.optString("url")
                    if (id.isBlank() || url.isBlank()) continue
                    add(
                        SpeedDialItem(
                            id = id,
                            title = title.ifBlank { url },
                            url = url,
                            initial = obj.optString("initial"),
                            colorHex = obj.optLong("colorHex", 0xFF4285F4),
                            customIconUrl = if (obj.has("customIconUrl") && !obj.isNull("customIconUrl")) {
                                obj.optString("customIconUrl")
                            } else {
                                null
                            }
                        )
                    )
                }
            }
        }.getOrNull()
    }

    private fun loadTabs(p: SharedPreferences): List<BrowserTab>? {
        val raw = p.getString(KEY_NORMAL_TABS_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    if (id.isBlank()) continue
                    val rawUrl = obj.optString("url", "").trim()
                    val isAboutBlank = rawUrl.equals("about:blank", ignoreCase = true)
                    val isHomeFlag = obj.optBoolean("isHome", true) || rawUrl.isBlank() || isAboutBlank
                    val sanitizedUrl = if (isHomeFlag) "" else rawUrl
                    val rawTitle = obj.optString("title", "Home")
                    val sanitizedTitle = if (isHomeFlag && rawTitle.equals("about:blank", ignoreCase = true)) {
                        "Home"
                    } else {
                        rawTitle.ifBlank { if (isHomeFlag) "Home" else sanitizedUrl }
                    }
                    val groupName = obj.optString("groupName").trim().takeIf { it.isNotBlank() }
                    val groupColorHex = if (obj.has("groupColorHex") && !obj.isNull("groupColorHex")) {
                        obj.optLong("groupColorHex")
                    } else {
                        null
                    }
                    add(
                        BrowserTab(
                            id = id,
                            title = sanitizedTitle,
                            url = sanitizedUrl,
                            isHome = isHomeFlag,
                            isIncognito = false,
                            groupName = groupName,
                            groupColorHex = groupColorHex,
                            isPinned = obj.optBoolean("isPinned", false),
                            scrollY = if (isHomeFlag) 0 else obj.optInt("scrollY", 0).coerceAtLeast(0),
                            youtubeBackgroundPlayEnabled = obj.optBoolean("ytBgPlay", true)
                        )
                    )
                }
            }.distinctBy { it.id }
        }.getOrNull()
    }

    private fun encodeStringList(items: List<String>): String {
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun loadStringList(p: SharedPreferences, key: String): List<String>? {
        val raw = p.getString(key, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty() && BrowserToolCatalog.ALL_TOOLS.any { it.id == v }) {
                        add(v)
                    }
                }
            }
        }.getOrNull()
    }

    private fun loadPlainStringList(p: SharedPreferences, key: String): List<String>? {
        val raw = p.getString(key, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }.getOrNull()
    }

    private fun saveHomeFoldersInternal(
        p: SharedPreferences,
        key: String,
        folders: List<HomeIconFolder>,
        sync: Boolean
    ) {
        val snapshot = folders.toList()
        persistBatch(p, sync) {
            putString(key, encodeHomeFolders(snapshot))
        }
    }

    private fun encodeHomeFolders(folders: List<HomeIconFolder>): String {
        val arr = JSONArray()
        folders.forEach { folder ->
            val idsArr = JSONArray()
            folder.itemIds.distinct().forEach { idsArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", folder.id)
                    .put("name", folder.name)
                    .put("itemIds", idsArr)
            )
        }
        return arr.toString()
    }

    private fun loadHomeFolders(
        p: SharedPreferences,
        key: String,
        section: HomeFolderSection
    ): List<HomeIconFolder>? {
        val raw = p.getString(key, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim().ifBlank { "Folder" }
                    val idsArr = obj.optJSONArray("itemIds") ?: continue
                    val ids = buildList {
                        for (j in 0 until idsArr.length()) {
                            val itemId = idsArr.optString(j).trim()
                            if (itemId.isNotEmpty()) add(itemId)
                        }
                    }.distinct()
                    val minItems = if (com.example.model.isSyncedHomeFolderId(id)) 1 else 2
                    if (id.isNotBlank() && ids.size >= minItems) {
                        add(HomeIconFolder(id = id, name = name, itemIds = ids, section = section))
                    }
                }
            }.distinctBy { it.id }
        }.getOrNull()
    }

    fun loadSelectedHomePill(): Int =
        prefs?.getInt(KEY_SELECTED_HOME_PILL, 0)?.coerceIn(0, 2) ?: 0

    fun saveSelectedHomePill(pageType: Int) {
        prefs?.edit()?.putInt(KEY_SELECTED_HOME_PILL, pageType.coerceIn(0, 2))?.apply()
    }

    fun saveBookmarksCache(bookmarks: List<BookmarkItem>, sync: Boolean = false) {
        val p = prefs ?: return
        val snapshot = bookmarks.toList()
        persistBatch(p, sync) {
            val arr = JSONArray()
            snapshot.forEach { item ->
                arr.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("title", item.title)
                        .put("url", item.url)
                        .put("initial", item.initial)
                        .put("colorHex", item.colorHex)
                        .put("showOnHomeScreen", item.showOnHomeScreen)
                        .put("folderId", item.folderId)
                        .put("folderName", item.folderName)
                        .put("timestamp", item.timestamp)
                        .apply {
                            if (item.customIconUrl != null) put("customIconUrl", item.customIconUrl)
                            if (item.posterUrl != null) put("posterUrl", item.posterUrl)
                        }
                )
            }
            putString(KEY_BOOKMARKS_CACHE_JSON, arr.toString())
        }
    }

    private fun loadBookmarksCache(p: SharedPreferences): List<BookmarkItem>? {
        val raw = p.getString(KEY_BOOKMARKS_CACHE_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val url = obj.optString("url")
                    if (id.isBlank() || url.isBlank()) continue
                    add(
                        BookmarkItem(
                            id = id,
                            title = obj.optString("title").ifBlank { url },
                            url = url,
                            initial = obj.optString("initial"),
                            colorHex = obj.optLong("colorHex", 0xFF10B981),
                            customIconUrl = if (obj.has("customIconUrl") && !obj.isNull("customIconUrl")) {
                                obj.optString("customIconUrl")
                            } else {
                                null
                            },
                            posterUrl = if (obj.has("posterUrl") && !obj.isNull("posterUrl")) {
                                obj.optString("posterUrl")
                            } else {
                                null
                            },
                            showOnHomeScreen = obj.optBoolean("showOnHomeScreen", true),
                            folderId = obj.optString("folderId", "folder-mobile"),
                            folderName = obj.optString("folderName", "Mobile Bookmarks"),
                            timestamp = obj.optLong("timestamp", 0L)
                        )
                    )
                }
            }
        }.getOrNull()
    }

    fun saveBookmarkFoldersCache(folders: List<BookmarkFolder>, sync: Boolean = false) {
        val p = prefs ?: return
        val snapshot = folders.toList()
        persistBatch(p, sync) {
            val arr = JSONArray()
            snapshot.forEach { folder ->
                arr.put(
                    JSONObject()
                        .put("id", folder.id)
                        .put("name", folder.name)
                        .put("colorHex", folder.colorHex)
                        .put("isDefault", folder.isDefault)
                        .apply {
                            if (!folder.parentFolderId.isNullOrBlank()) {
                                put("parentFolderId", folder.parentFolderId)
                            }
                        }
                )
            }
            putString(KEY_BOOKMARK_FOLDERS_CACHE_JSON, arr.toString())
        }
    }

    private fun loadBookmarkFoldersCache(p: SharedPreferences): List<BookmarkFolder>? {
        val raw = p.getString(KEY_BOOKMARK_FOLDERS_CACHE_JSON, null) ?: return null
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id")
                    val name = obj.optString("name")
                    if (id.isBlank() || name.isBlank()) continue
                    add(
                        BookmarkFolder(
                            id = id,
                            name = name,
                            colorHex = obj.optLong("colorHex", 0xFF10B981),
                            isDefault = obj.optBoolean("isDefault", false),
                            parentFolderId = obj.optString("parentFolderId").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrNull()
    }
}
