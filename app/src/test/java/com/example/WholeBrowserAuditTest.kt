package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.ContentBlockerEngine
import com.example.data.BrowserPreferencesStore
import com.example.data.SessionRestoreMode
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.data.SuggestionsPrivacyMode
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.AnimationType
import com.example.model.BrowserToolCatalog
import com.example.model.ExternalAppLinkMode
import com.example.model.SavedLoginEntry
import com.example.network.DnsProvider
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.PerSiteShieldSheet
import com.example.ui.theme.BrowsonTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WholeBrowserAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BrowserPreferencesStore.init(context)
        SiteSettingsStore.init(context)
        SiteSettingsStore.resetInMemoryForTests()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @After
    fun tearDown() {
        SiteSettingsStore.resetInMemoryForTests()
        runBlocking {
            withContext(Dispatchers.IO) {
                runCatching { BrowsonDatabase.getInstance(context).clearAllTables() }
            }
        }
    }

    private fun renderSettingsSubpage(
        page: SettingsMenuPage,
        uiState: BrowserUiState = BrowserUiState(),
        onToggleSearchSuggestions: (Boolean) -> Unit = {},
        onSuggestionsPrivacyModeChange: (SuggestionsPrivacyMode) -> Unit = {},
        onAddCustomSearchEngine: (String, String) -> Result<com.example.data.CustomSearchEngine> = { name, tpl ->
            SiteSettingsStore.addCustomSearchEngine(name, tpl)
        },
        onSessionRestoreModeChange: (SessionRestoreMode) -> Unit = {},
        onToggleSpeedDialsOnHome: (Boolean) -> Unit = {},
        onToggleBookmarksOnHome: (Boolean) -> Unit = {},
        onToggleRecentOnHome: (Boolean) -> Unit = {},
        onToggleHideAddressBarOnScroll: (Boolean) -> Unit = {},
        onToggleHideToolbarOnScroll: (Boolean) -> Unit = {},
        onRemoveTool: (String) -> Unit = {},
        onAddTool: (String) -> Unit = {},
        onResetTools: () -> Unit = {},
        onRemoveToolbarTool: (String) -> Boolean = { true },
        onAddToolbarTool: (String) -> Boolean = { true },
        onResetToolbar: () -> Unit = {},
        onToggleAppSecurity: (Boolean) -> Unit = {},
        onToggleLockIncognito: (Boolean) -> Unit = {},
        onToggleLockSavedLogins: (Boolean) -> Unit = {},
        onClearSiteDataForDomain: (String) -> Unit = {},
        onToggleDesktopMode: (Boolean) -> Unit = {},
        onToggleFullscreen: () -> Unit = {},
        onTogglePullToRefresh: (Boolean) -> Unit = {},
        onToggleSwipeToolbarTabs: (Boolean) -> Unit = {},
        onExternalAppLinkModeChange: (ExternalAppLinkMode) -> Unit = {},
        onWebZoomChange: (Int) -> Unit = {},
        onTogglePinchToZoom: (Boolean) -> Unit = {},
        onTextZoomChange: (Int) -> Unit = {},
        onExportBackup: () -> Unit = {},
        onImportBackup: () -> Unit = {},
        onExportEncryptedBackupWithPassphrase: ((String) -> Unit)? = null,
        onImportEncryptedBackupWithPassphrase: ((String) -> Unit)? = null,
        onExportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
        onImportEncryptedLoginsWithPassphrase: ((String) -> Unit)? = null,
        onResetAllSettings: () -> Unit = {}
    ) {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = uiState,
                    initialSubPage = page,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSearchSuggestions = onToggleSearchSuggestions,
                    onSuggestionsPrivacyModeChange = onSuggestionsPrivacyModeChange,
                    onAddCustomSearchEngine = onAddCustomSearchEngine,
                    onSessionRestoreModeChange = onSessionRestoreModeChange,
                    onToggleSpeedDialsOnHome = onToggleSpeedDialsOnHome,
                    onToggleBookmarksOnHome = onToggleBookmarksOnHome,
                    onToggleRecentOnHome = onToggleRecentOnHome,
                    onToggleHideAddressBarOnScroll = onToggleHideAddressBarOnScroll,
                    onToggleHideToolbarOnScroll = onToggleHideToolbarOnScroll,
                    onRemoveTool = onRemoveTool,
                    onAddTool = onAddTool,
                    onMoveTool = { _, _ -> },
                    onResetTools = onResetTools,
                    onRemoveToolbarTool = onRemoveToolbarTool,
                    onAddToolbarTool = onAddToolbarTool,
                    onMoveToolbarTool = { _, _ -> },
                    onResetToolbar = onResetToolbar,
                    onOpenBookmarks = {},
                    onOpenDownloads = {},
                    onClearCompletedDownloads = {},
                    onClearAllDownloads = {},
                    onSelectNormalColor = {},
                    onResetColor = {},
                    onToggleDesktopMode = onToggleDesktopMode,
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = onTextZoomChange,
                    onWebZoomChange = onWebZoomChange,
                    onTogglePinchToZoom = onTogglePinchToZoom,
                    onToggleFullscreen = onToggleFullscreen,
                    onClearBrowsingData = {},
                    onResetAllSettings = onResetAllSettings,
                    onToggleAppSecurity = onToggleAppSecurity,
                    onToggleLockIncognito = onToggleLockIncognito,
                    onToggleLockSavedLogins = onToggleLockSavedLogins,
                    onClearSiteDataForDomain = onClearSiteDataForDomain,
                    onTogglePullToRefresh = onTogglePullToRefresh,
                    onToggleSwipeToolbarTabs = onToggleSwipeToolbarTabs,
                    onExternalAppLinkModeChange = onExternalAppLinkModeChange,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onExportEncryptedBackupWithPassphrase = onExportEncryptedBackupWithPassphrase,
                    onImportEncryptedBackupWithPassphrase = onImportEncryptedBackupWithPassphrase,
                    onExportEncryptedLoginsWithPassphrase = onExportEncryptedLoginsWithPassphrase,
                    onImportEncryptedLoginsWithPassphrase = onImportEncryptedLoginsWithPassphrase
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun scrollSubpageToTag(tag: String) {
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag(tag))
        composeRule.waitForIdle()
    }

    private fun scrollSubpageToText(text: String) {
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasText(text))
        composeRule.waitForIdle()
    }

    @Test
    fun `all 13 settings subpages render cleanly without crashing`() {
        var currentPage by mutableStateOf(SettingsMenuPage.entries.first())
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    initialSubPage = currentPage,
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onRemoveTool = {},
                    onAddTool = {},
                    onMoveTool = { _, _ -> },
                    onResetTools = {},
                    onRemoveToolbarTool = { true },
                    onAddToolbarTool = { true },
                    onMoveToolbarTool = { _, _ -> },
                    onResetToolbar = {},
                    onOpenBookmarks = {},
                    onOpenDownloads = {},
                    onClearCompletedDownloads = {},
                    onClearAllDownloads = {},
                    onSelectNormalColor = {},
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = {},
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {}
                )
            }
        }

        SettingsMenuPage.entries.forEach { page ->
            composeRule.runOnUiThread { currentPage = page }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("settings_subpage_list").assertIsDisplayed()
        }
    }

    @Test
    fun `search settings subpage toggles suggestions privacy mode and adds custom engine`() {
        var suggestionsEnabled = true
        var privacyMode: SuggestionsPrivacyMode? = null
        var addedEngine: Pair<String, String>? = null

        renderSettingsSubpage(
            page = SettingsMenuPage.SEARCH,
            uiState = BrowserUiState(searchSuggestionsEnabled = true),
            onToggleSearchSuggestions = { suggestionsEnabled = it },
            onSuggestionsPrivacyModeChange = { privacyMode = it },
            onAddCustomSearchEngine = { name, tpl ->
                addedEngine = name to tpl
                SiteSettingsStore.addCustomSearchEngine(name, tpl)
            }
        )

        scrollSubpageToTag("suggestion_privacy_local_only")
        composeRule.onNodeWithTag("suggestion_privacy_local_only").performClick()
        assertEquals(SuggestionsPrivacyMode.LOCAL_ONLY, privacyMode)

        scrollSubpageToTag("custom_engine_name_input")
        composeRule.onNodeWithTag("custom_engine_name_input").performTextInput("Kagi")
        scrollSubpageToTag("custom_engine_url_input")
        composeRule.onNodeWithTag("custom_engine_url_input").performTextInput("https://kagi.com/search?q=%s")
        scrollSubpageToTag("custom_engine_add_btn")
        composeRule.onNodeWithTag("custom_engine_add_btn").performClick()
        assertEquals("Kagi" to "https://kagi.com/search?q=%s", addedEngine)

        scrollSubpageToTag("toggle_search_suggestions")
        composeRule.onNodeWithTag("toggle_search_suggestions").performClick()
        assertFalse(suggestionsEnabled)
    }

    @Test
    fun `home screen settings subpage exercises startup mode and visibility toggles`() {
        var restoreMode: SessionRestoreMode? = null
        var speedDials = true
        var bookmarks = true
        var recent = true
        var hideAddress = true
        var hideToolbar = true

        renderSettingsSubpage(
            page = SettingsMenuPage.HOME_SCREEN,
            onSessionRestoreModeChange = { restoreMode = it },
            onToggleSpeedDialsOnHome = { speedDials = it },
            onToggleBookmarksOnHome = { bookmarks = it },
            onToggleRecentOnHome = { recent = it },
            onToggleHideAddressBarOnScroll = { hideAddress = it },
            onToggleHideToolbarOnScroll = { hideToolbar = it }
        )

        scrollSubpageToTag("session_restore_ask_every_time")
        composeRule.onNodeWithTag("session_restore_ask_every_time").performClick()
        assertEquals(SessionRestoreMode.ASK_EVERY_TIME, restoreMode)

        scrollSubpageToTag("toggle_home_speed_dials")
        composeRule.onNodeWithTag("toggle_home_speed_dials").performClick()
        scrollSubpageToTag("toggle_home_bookmarks")
        composeRule.onNodeWithTag("toggle_home_bookmarks").performClick()
        scrollSubpageToTag("toggle_home_recent")
        composeRule.onNodeWithTag("toggle_home_recent").performClick()
        scrollSubpageToTag("toggle_hide_address_bar_on_scroll")
        composeRule.onNodeWithTag("toggle_hide_address_bar_on_scroll").performClick()
        scrollSubpageToTag("toggle_hide_toolbar_on_scroll")
        composeRule.onNodeWithTag("toggle_hide_toolbar_on_scroll").performClick()

        assertFalse(speedDials)
        assertFalse(bookmarks)
        assertFalse(recent)
        assertFalse(hideAddress)
        assertFalse(hideToolbar)
    }

    @Test
    fun `tool menu settings subpage supports add remove and reset`() {
        var removedTool: String? = null
        var addedTool: String? = null
        var resetTools = false

        renderSettingsSubpage(
            page = SettingsMenuPage.TOOL_MENU,
            onRemoveTool = { removedTool = it },
            onAddTool = { addedTool = it },
            onResetTools = { resetTools = true }
        )

        composeRule.onNodeWithTag("top_box_tool_menu").assertIsDisplayed()

        val firstActive = BrowserToolCatalog.DEFAULT_ACTIVE_IDS.first()
        scrollSubpageToTag("remove_badge_$firstActive")
        composeRule.onNodeWithTag("remove_badge_$firstActive").performClick()
        assertEquals(firstActive, removedTool)

        scrollSubpageToTag("reset_tools_button")
        composeRule.onNodeWithTag("reset_tools_button").performClick()
        assertTrue(resetTools)

        scrollSubpageToTag("below_box_tool_menu")
        composeRule.onNodeWithTag("below_box_tool_menu").assertIsDisplayed()

        val firstAvail = BrowserToolCatalog.DEFAULT_AVAILABLE_IDS.first()
        scrollSubpageToTag("add_badge_$firstAvail")
        composeRule.onNodeWithTag("add_badge_$firstAvail").performClick()
        assertEquals(firstAvail, addedTool)
    }

    @Test
    fun `toolbar settings subpage supports add remove and reset`() {
        var removedToolbar: String? = null
        var addedToolbar: String? = null
        var resetToolbar = false

        renderSettingsSubpage(
            page = SettingsMenuPage.TOOLBAR,
            onRemoveToolbarTool = { removedToolbar = it; true },
            onAddToolbarTool = { addedToolbar = it; true },
            onResetToolbar = { resetToolbar = true }
        )

        composeRule.onNodeWithTag("top_box_toolbar").assertIsDisplayed()
        val firstToolbarActive = BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS.first()
        scrollSubpageToTag("remove_badge_$firstToolbarActive")
        composeRule.onNodeWithTag("remove_badge_$firstToolbarActive").performClick()
        assertEquals(firstToolbarActive, removedToolbar)

        val firstToolbarAvail = BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS.first()
        scrollSubpageToTag("add_badge_$firstToolbarAvail")
        composeRule.onNodeWithTag("add_badge_$firstToolbarAvail").performClick()
        assertEquals(firstToolbarAvail, addedToolbar)

        scrollSubpageToTag("reset_toolbar_button")
        composeRule.onNodeWithTag("reset_toolbar_button").performClick()
        assertTrue(resetToolbar)
    }

    @Test
    fun `privacy security settings subpage toggles locks and clears site storage`() {
        var appSec = true
        var lockIncog = false
        var lockLogins = false
        var clearedDomain: String? = null

        renderSettingsSubpage(
            page = SettingsMenuPage.PRIVACY_SECURITY,
            uiState = BrowserUiState(visitedDomains = listOf("example.com")),
            onToggleAppSecurity = { appSec = it },
            onToggleLockIncognito = { lockIncog = it },
            onToggleLockSavedLogins = { lockLogins = it },
            onClearSiteDataForDomain = { clearedDomain = it }
        )

        scrollSubpageToTag("toggle_app_security")
        composeRule.onNodeWithTag("toggle_app_security").performClick()
        scrollSubpageToTag("toggle_lock_incognito")
        composeRule.onNodeWithTag("toggle_lock_incognito").performClick()
        scrollSubpageToTag("toggle_lock_saved_logins")
        composeRule.onNodeWithTag("toggle_lock_saved_logins").performClick()
        scrollSubpageToTag("clear_site_storage_example.com")
        composeRule.onNodeWithTag("clear_site_storage_example.com").performClick()

        assertFalse(appSec)
        assertTrue(lockIncog)
        assertTrue(lockLogins)
        assertEquals("example.com", clearedDomain)
    }

    @Test
    fun `browser controls settings subpage toggles gestures and external app link mode`() {
        var pullToRefresh = true
        var swipeTabs = true
        var appLinkMode: ExternalAppLinkMode? = null

        renderSettingsSubpage(
            page = SettingsMenuPage.BROWSER_CONTROLS,
            onTogglePullToRefresh = { pullToRefresh = it },
            onToggleSwipeToolbarTabs = { swipeTabs = it },
            onExternalAppLinkModeChange = { appLinkMode = it }
        )

        scrollSubpageToTag("toggle_pull_to_refresh")
        composeRule.onNodeWithTag("toggle_pull_to_refresh").performClick()
        scrollSubpageToTag("toggle_swipe_toolbar_tabs")
        composeRule.onNodeWithTag("toggle_swipe_toolbar_tabs").performClick()
        scrollSubpageToTag("external_app_mode_browser_only")
        composeRule.onNodeWithTag("external_app_mode_browser_only").performClick()

        assertFalse(pullToRefresh)
        assertFalse(swipeTabs)
        assertEquals(ExternalAppLinkMode.BROWSER_ONLY, appLinkMode)
    }

    @Test
    fun `webpage zoom settings subpage resets page and text zoom and toggles pinch`() {
        var webZoomResetTo: Int? = null
        var textZoomResetTo: Int? = null
        var pinch = true

        renderSettingsSubpage(
            page = SettingsMenuPage.WEBPAGE_ZOOM,
            uiState = BrowserUiState(webZoomPercent = 125, textZoomPercent = 130, pinchToZoomEnabled = true),
            onWebZoomChange = { webZoomResetTo = it },
            onTextZoomChange = { textZoomResetTo = it },
            onTogglePinchToZoom = { pinch = it }
        )

        scrollSubpageToTag("settings_zoom_reset_btn")
        composeRule.onNodeWithTag("settings_zoom_reset_btn").performClick()
        scrollSubpageToTag("toggle_pinch_to_zoom")
        composeRule.onNodeWithTag("toggle_pinch_to_zoom").performClick()
        scrollSubpageToTag("settings_text_zoom_reset_btn")
        composeRule.onNodeWithTag("settings_text_zoom_reset_btn").performClick()

        assertEquals(100, webZoomResetTo)
        assertEquals(100, textZoomResetTo)
        assertFalse(pinch)
    }

    @Test
    fun `developer about settings subpage triggers reset without backup controls`() {
        var resetAll = false
        renderSettingsSubpage(
            page = SettingsMenuPage.DEVELOPER_ABOUT,
            onResetAllSettings = { resetAll = true }
        )
        composeRule.onNodeWithTag("settings_export_backup_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_import_backup_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_export_encrypted_backup_btn").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_import_encrypted_backup_btn").assertDoesNotExist()
        scrollSubpageToText("Reset All Settings to Defaults")
        composeRule.onNodeWithText("Reset All Settings to Defaults").performClick()
        assertTrue(resetAll)
    }

    @Test
    fun `backup and restore settings folder houses all browser and encrypted password backups`() {
        var exported = false
        var imported = false
        var exportedEncPassphrase: String? = null
        var importedEncPassphrase: String? = null
        var exportedLoginPassphrase: String? = null
        var importedLoginPassphrase: String? = null

        renderSettingsSubpage(
            page = SettingsMenuPage.BACKUP_RESTORE,
            uiState = BrowserUiState(
                savedLogins = listOf(
                    SavedLoginEntry("1", "example.com", "https://example.com", "user", "secret")
                )
            ),
            onExportBackup = { exported = true },
            onImportBackup = { imported = true },
            onExportEncryptedBackupWithPassphrase = { exportedEncPassphrase = it },
            onImportEncryptedBackupWithPassphrase = { importedEncPassphrase = it },
            onExportEncryptedLoginsWithPassphrase = { exportedLoginPassphrase = it },
            onImportEncryptedLoginsWithPassphrase = { importedLoginPassphrase = it }
        )

        scrollSubpageToTag("settings_export_backup_btn")
        composeRule.onNodeWithTag("settings_export_backup_btn").performClick()
        scrollSubpageToTag("settings_import_backup_btn")
        composeRule.onNodeWithTag("settings_import_backup_btn").performClick()
        scrollSubpageToTag("settings_export_encrypted_backup_btn")
        composeRule.onNodeWithTag("settings_export_encrypted_backup_btn").performClick()
        composeRule.onNodeWithTag("backup_passphrase_input").performTextReplacement("pass1234")
        composeRule.onNodeWithTag("backup_passphrase_confirm_btn").performClick()
        composeRule.waitForIdle()

        scrollSubpageToTag("settings_import_encrypted_backup_btn")
        composeRule.onNodeWithTag("settings_import_encrypted_backup_btn").performClick()
        composeRule.onNodeWithTag("backup_passphrase_input").performTextReplacement("pass5678")
        composeRule.onNodeWithTag("backup_passphrase_confirm_btn").performClick()
        composeRule.waitForIdle()

        scrollSubpageToTag("encrypted_logins_backup_card")
        composeRule.onNodeWithTag("export_encrypted_logins_btn").performClick()
        composeRule.onNodeWithTag("encrypted_logins_passphrase_input").performTextReplacement("pwpass12")
        composeRule.onNodeWithTag("encrypted_logins_confirm_btn").performClick()
        composeRule.waitForIdle()

        scrollSubpageToTag("import_encrypted_logins_btn")
        composeRule.onNodeWithTag("import_encrypted_logins_btn").performClick()
        composeRule.onNodeWithTag("encrypted_logins_passphrase_input").performTextReplacement("pwpass34")
        composeRule.onNodeWithTag("encrypted_logins_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertTrue(exported)
        assertTrue(imported)
        assertEquals("pass1234", exportedEncPassphrase)
        assertEquals("pass5678", importedEncPassphrase)
        assertEquals("pwpass12", exportedLoginPassphrase)
        assertEquals("pwpass34", importedLoginPassphrase)
    }

    @Test
    fun `per site shield sheet triggers adblock reset clear cookies and privacy dashboard`() {
        var globalAd = true
        var resetSite = false
        var clearedCookies = false
        var dashboardOpened = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PerSiteShieldSheet(
                    currentUrl = "https://github.com/android",
                    host = "github.com",
                    isHttps = true,
                    isIncognito = false,
                    siteRule = SiteRule(domain = "github.com", adBlockEnabled = false, zoomPercent = 115),
                    globalAdBlockEnabled = true,
                    globalJavaScriptEnabled = true,
                    globalDesktopMode = false,
                    globalZoomPercent = 100,
                    adsBlockedCount = 12,
                    dnsBlockedCount = 4,
                    blockerAdsCount = 8,
                    blockerTrackersCount = 3,
                    blockerMalwareCount = 1,
                    dnsProvider = DnsProvider.CLOUDFLARE,
                    customDnsServers = emptyList(),
                    activeCustomDns = null,
                    lastResolvedHost = "github.com",
                    lastResolvedIp = "140.82.121.4",
                    lastDnsLatencyMs = 18L,
                    onToggleGlobalAdBlock = { globalAd = it },
                    onUpdateSiteRule = {},
                    onResetSiteRule = { resetSite = true },
                    onClearSiteData = { clearedCookies = true },
                    onDnsProviderChange = {},
                    onSelectCustomDns = {},
                    onOpenPrivacyDashboard = { dashboardOpened = true },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shield_global_adblock_switch").performClick()
        composeRule.onNodeWithTag("site_reset_overrides_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("site_clear_cookies_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("dialog_open_privacy_dashboard").performScrollTo().performClick()

        assertFalse(globalAd)
        assertTrue(resetSite)
        assertTrue(clearedCookies)
        assertTrue(dashboardOpened)
    }

    @Test
    fun `viewmodel end to end covers every browser feature setting backup and reset`() {
        val vm = BrowserViewModel()
        vm.attachPersistence(context)

        // Theme, visual appearance & animations
        vm.setThemeMode(ThemeMode.DARK)
        vm.setAmoledMode(true)
        vm.setMaterialDesignUi(true)
        vm.setAnimationType(AnimationType.LITE)
        vm.setAnimationScale(0.5f)
        vm.setSingleAppColor(0xFF2563EB)
        vm.resetAppColor()

        // Home sections, scroll bars & search settings
        vm.setShowSpeedDialsOnHome(false)
        vm.setShowBookmarksOnHome(false)
        vm.setShowRecentOnHome(false)
        vm.setHideAddressBarOnScroll(false)
        vm.setHideToolbarOnScroll(false)
        vm.setDefaultSearchEngine("DuckDuckGo")
        vm.setSearchSuggestionsEnabled(false)
        vm.setSuggestionsPrivacyMode(SuggestionsPrivacyMode.LOCAL_ONLY)
        vm.setSessionRestoreMode(SessionRestoreMode.START_CLEAN_HOME)

        // Browser viewing & gestures
        vm.setDesktopMode(true)
        vm.setForceDarkWeb(true)
        vm.setSiteThemeColorBarEnabled(false)
        vm.setWebZoomPercent(120)
        vm.zoomInWebPage()
        assertEquals(125, vm.uiState.value.webZoomPercent)
        vm.zoomOutWebPage()
        assertEquals(120, vm.uiState.value.webZoomPercent)
        vm.setTextZoomPercent(115)
        vm.setPinchToZoomEnabled(false)
        vm.toggleFullscreen()
        assertTrue(vm.uiState.value.isFullscreen)
        vm.requestFindInPage(true)
        assertTrue(vm.uiState.value.findInPageRequested)
        vm.setExternalAppLinkMode(ExternalAppLinkMode.BROWSER_ONLY)
        vm.setPullToRefreshEnabled(false)
        vm.setSwipeToolbarToSwitchTabsEnabled(false)

        // Privacy, DNS, AdBlock, Security, Smart Cache & Tab Policy
        vm.setSafeBrowsingEnabled(false)
        vm.setHttpsOnlyMode(true)
        vm.setBlockThirdPartyCookies(true)
        vm.setJavaScriptEnabled(false)
        vm.setAdBlockEnabled(false)
        vm.setAppSecurityEnabled(false)
        vm.setLockIncognito(true)
        vm.setLockSavedLogins(true)
        vm.setDnsProvider(DnsProvider.QUAD9)
        vm.setSmartTabControlEnabled(true)
        vm.setRunningTabLimitEnabled(true)
        vm.setRunningTabLimitCount(5)
        vm.setSmartCacheEnabled(false)
        vm.setClearUnnecessaryCacheOnExit(false)

        // Downloads
        vm.setWifiOnlyDownloads(true)
        vm.setMaxConcurrentDownloads(8)
        vm.setMultiThreadEnabled(false)
        vm.setMultiThreadCount(2)

        // Export & re-import full JSON backup
        val json = vm.exportFullBackupJson()
        vm.resetAllSettings()
        assertEquals(ThemeMode.SYSTEM, vm.uiState.value.themeMode)
        assertEquals("Google", vm.uiState.value.defaultSearchEngine)
        assertEquals(BrowserDownloadManager.DEFAULT_MAX_CONCURRENT_DOWNLOADS, vm.uiState.value.maxConcurrentDownloads)
        assertEquals(BrowserDownloadManager.DEFAULT_MULTI_THREAD_ENABLED, vm.uiState.value.multiThreadEnabled)
        assertEquals(BrowserDownloadManager.DEFAULT_MULTI_THREAD_COUNT, vm.uiState.value.multiThreadCount)

        val summary = vm.importFullBackupJson(json).getOrThrow()
        assertNotNull(summary)
        assertEquals(ThemeMode.DARK, vm.uiState.value.themeMode)
        assertTrue(vm.uiState.value.amoledMode)
        assertTrue(vm.uiState.value.materialDesignUi)
        assertEquals("DuckDuckGo", vm.uiState.value.defaultSearchEngine)
        assertFalse(vm.uiState.value.searchSuggestionsEnabled)
        assertEquals(SuggestionsPrivacyMode.LOCAL_ONLY, vm.uiState.value.suggestionsPrivacyMode)
        assertEquals(SessionRestoreMode.START_CLEAN_HOME, vm.uiState.value.sessionRestoreMode)
        assertTrue(vm.uiState.value.desktopMode)
        assertTrue(vm.uiState.value.httpsOnlyMode)
        assertTrue(vm.uiState.value.blockThirdPartyCookies)
        assertFalse(vm.uiState.value.javaScriptEnabled)
        assertFalse(vm.uiState.value.adBlockEnabled)
        assertEquals(DnsProvider.QUAD9, vm.uiState.value.dnsProvider)
        assertEquals(120, vm.uiState.value.webZoomPercent)
        assertEquals(115, vm.uiState.value.textZoomPercent)
        assertFalse(vm.uiState.value.pinchToZoomEnabled)
        assertEquals(ExternalAppLinkMode.BROWSER_ONLY, vm.uiState.value.externalAppLinkMode)
        assertFalse(vm.uiState.value.pullToRefreshEnabled)
        assertFalse(vm.uiState.value.swipeToolbarToSwitchTabsEnabled)
        assertTrue(vm.uiState.value.runningTabLimitEnabled)
        assertEquals(5, vm.uiState.value.runningTabLimitCount)
        assertFalse(vm.uiState.value.smartCacheEnabled)
        assertFalse(vm.uiState.value.clearUnnecessaryCacheOnExit)
        assertTrue(vm.uiState.value.wifiOnlyDownloads)
        assertEquals(8, vm.uiState.value.maxConcurrentDownloads)
        assertFalse(vm.uiState.value.multiThreadEnabled)
        assertEquals(2, vm.uiState.value.multiThreadCount)
    }
}
