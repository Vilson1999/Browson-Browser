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
import com.example.data.BackupRestoreManager
import com.example.data.BrowserPreferencesStore
import com.example.data.MasterBackupManager
import com.example.data.MasterBackupPayload
import com.example.data.MasterBackupSection
import com.example.data.SavedLoginStore
import com.example.data.SessionRestoreMode
import com.example.data.SiteRule
import com.example.data.SiteSettingsStore
import com.example.data.SuggestionsPrivacyMode
import com.example.data.history.BrowsonDatabase
import com.example.downloads.BrowserDownloadManager
import com.example.model.AnimationType
import com.example.model.BookmarkFolder
import com.example.model.BookmarkItem
import com.example.model.BrowserToolCatalog
import com.example.model.ExternalAppLinkMode
import com.example.model.HistoryItem
import com.example.model.HomeFolderSection
import com.example.model.HomeIconFolder
import com.example.model.SavedLoginEntry
import com.example.model.SpeedDialItem
import com.example.network.DnsProvider
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.MasterBackupRestoreDialog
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
        onExportMasterBackupWithOptions: ((Set<MasterBackupSection>, String?) -> Unit)? = null,
        onImportMasterBackup: (() -> Unit)? = null,
        onExportHomeBackup: () -> Unit = {},
        onImportHomeBackup: () -> Unit = {},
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
                    onExportMasterBackupWithOptions = onExportMasterBackupWithOptions,
                    onImportMasterBackup = onImportMasterBackup,
                    onExportHomeBackup = onExportHomeBackup,
                    onImportHomeBackup = onImportHomeBackup,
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

        scrollSubpageToTag("session_restore_always_open_new_tab")
        composeRule.onNodeWithTag("session_restore_always_open_new_tab").performClick()
        assertEquals(SessionRestoreMode.ALWAYS_OPEN_NEW_TAB, restoreMode)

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
        composeRule.onNodeWithTag("clear_site_storage_example.com").assertDoesNotExist()

        assertFalse(appSec)
        assertTrue(lockIncog)
        assertTrue(lockLogins)

        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_site_storage"))
        composeRule.onNodeWithTag("settings_menu_site_storage").performClick()
        composeRule.waitForIdle()
        scrollSubpageToTag("clear_site_storage_example.com")
        composeRule.onNodeWithTag("clear_site_storage_example.com").performClick()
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
        var exportedMasterSections: Set<MasterBackupSection>? = null
        var exportedMasterPassphrase: String? = null
        var importedMaster = false
        var exportedHome = false
        var importedHome = false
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
            onExportMasterBackupWithOptions = { sections, passphrase ->
                exportedMasterSections = sections
                exportedMasterPassphrase = passphrase
            },
            onImportMasterBackup = { importedMaster = true },
            onExportHomeBackup = { exportedHome = true },
            onImportHomeBackup = { importedHome = true },
            onExportBackup = { exported = true },
            onImportBackup = { imported = true },
            onExportEncryptedBackupWithPassphrase = { exportedEncPassphrase = it },
            onImportEncryptedBackupWithPassphrase = { importedEncPassphrase = it },
            onExportEncryptedLoginsWithPassphrase = { exportedLoginPassphrase = it },
            onImportEncryptedLoginsWithPassphrase = { importedLoginPassphrase = it }
        )

        // Master Backup & Restore sits at the very top of Backup & Restore settings
        composeRule.onNodeWithTag("master_backup_restore_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_import_master_backup_btn").performClick()
        composeRule.onNodeWithTag("settings_export_master_backup_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("master_backup_export_dialog").assertIsDisplayed()
        // Untick History so only {Browser, Speed Dials, Bookmarks, Home Bookmarks, Passwords} remain ticked
        composeRule.onNodeWithTag("master_backup_option_history").performScrollTo().performClick()
        composeRule.onNodeWithTag("master_backup_encrypt_switch").performScrollTo().performClick()
        composeRule.onNodeWithTag("master_backup_passphrase_input").performScrollTo().performTextReplacement("master123")
        composeRule.onNodeWithTag("master_backup_export_confirm_btn").performClick()
        composeRule.waitForIdle()

        scrollSubpageToTag("home_backup_restore_card")
        composeRule.onNodeWithTag("home_backup_restore_card").assertIsDisplayed()
        scrollSubpageToTag("settings_export_home_backup_btn")
        composeRule.onNodeWithTag("settings_export_home_backup_btn").performClick()
        scrollSubpageToTag("settings_import_home_backup_btn")
        composeRule.onNodeWithTag("settings_import_home_backup_btn").performClick()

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

        assertTrue(importedMaster)
        assertEquals(
            setOf(
                MasterBackupSection.BROWSER,
                MasterBackupSection.SPEED_DIALS,
                MasterBackupSection.BOOKMARKS,
                MasterBackupSection.HOME_BOOKMARKS,
                MasterBackupSection.PASSWORDS
            ),
            exportedMasterSections
        )
        assertEquals("master123", exportedMasterPassphrase)
        assertTrue(exportedHome)
        assertTrue(importedHome)
        assertTrue(exported)
        assertTrue(imported)
        assertEquals("pass1234", exportedEncPassphrase)
        assertEquals("pass5678", importedEncPassphrase)
        assertEquals("pwpass12", exportedLoginPassphrase)
        assertEquals("pwpass34", importedLoginPassphrase)
    }

    @Test
    fun `master backup exports and selectively restores only ticked categories`() {
        SavedLoginStore.init(context)
        SavedLoginStore.clearAllLogins(sync = true)
        SavedLoginStore.saveLogin(
            originUrl = "https://accounts.example.com/login",
            username = "alice",
            password = "alice-secret-password",
            sync = true
        )

        val customDial = SpeedDialItem(
            id = "dial_master_1",
            title = "GitHub",
            url = "https://github.com",
            initial = "G",
            colorHex = 0xFF1F2937
        )
        val customBookmark = BookmarkItem(
            id = "bm_master_1",
            title = "Master Bookmark",
            url = "https://developer.android.com/jetpack/compose",
            initial = "M",
            colorHex = 0xFF10B981,
            showOnHomeScreen = true
        )
        val customHistory = HistoryItem(
            id = "hist_master_1",
            title = "Kotlin Reference",
            url = "https://kotlinlang.org/docs/home.html",
            timestamp = 1700000000000L
        )
        val sourceState = BrowserUiState(
            themeMode = ThemeMode.DARK,
            defaultSearchEngine = "DuckDuckGo",
            adBlockEnabled = false,
            dnsProvider = DnsProvider.QUAD9,
            speedDials = listOf(customDial),
            bookmarks = listOf(customBookmark),
            historyItems = listOf(customHistory),
            recentSearches = listOf("jetpack compose master backup"),
            savedLogins = SavedLoginStore.getAllLogins()
        )

        // 1. Plain export works cleanly when PASSWORDS is NOT included
        val plainSections = setOf(
            MasterBackupSection.BROWSER,
            MasterBackupSection.BOOKMARKS,
            MasterBackupSection.HISTORY
        )
        val (plainJson, plainEncryptedFlag) = MasterBackupManager.exportMasterBackupJson(
            uiState = sourceState,
            sections = plainSections,
            passphrase = null
        ).getOrThrow()
        assertFalse(plainEncryptedFlag)
        assertTrue(MasterBackupManager.isMasterBackupPayload(plainJson))
        assertFalse(plainJson.contains("\"speedDials\""))
        assertFalse(plainJson.contains("\"passwords\""))
        assertTrue(BackupRestoreManager.parseBackupJson(plainJson).isFailure)
        assertTrue(BackupRestoreManager.parseHomeBackupJson(plainJson).isFailure)

        // 2. Selecting PASSWORDS allows optional password; blank password exports plain JSON, provided password encrypts
        val (unencAllJson, unencAllFlag) = MasterBackupManager.exportMasterBackupJson(
            uiState = sourceState,
            sections = MasterBackupSection.entries.toSet(),
            passphrase = null
        ).getOrThrow()
        assertFalse(unencAllFlag)
        assertTrue(MasterBackupManager.isMasterBackupPayload(unencAllJson))
        val (encJson, encFlag) = MasterBackupManager.exportMasterBackupJson(
            uiState = sourceState,
            sections = MasterBackupSection.entries.toSet(),
            passphrase = "MasterSecret99"
        ).getOrThrow()
        assertTrue(encFlag)
        assertTrue(MasterBackupManager.isEncryptedMasterBackupPayload(encJson))
        assertTrue(MasterBackupManager.importEncryptedMasterBackupJson(encJson, "WrongPass").isFailure)

        val decodedPayload = MasterBackupManager.importEncryptedMasterBackupJson(encJson, "MasterSecret99").getOrThrow()
        assertEquals(MasterBackupSection.entries.toSet(), decodedPayload.includedSections)

        // 3. Clear logins & set distinct target ViewModel state, then restore ONLY Bookmarks + Passwords
        SavedLoginStore.clearAllLogins(sync = true)
        val targetVm = BrowserViewModel()
        targetVm.attachPersistence(context)
        targetVm.setThemeMode(ThemeMode.LIGHT)
        targetVm.setDefaultSearchEngine("Bing")
        val keptDial = SpeedDialItem(
            id = "dial_target_keep",
            title = "KeepMe",
            url = "https://keep.example.org",
            initial = "K",
            colorHex = 0xFF2563EB
        )
        targetVm.importHomeBackupJson(
            BackupRestoreManager.exportHomeBackupJson(
                targetVm.uiState.value.copy(speedDials = listOf(keptDial), bookmarks = emptyList())
            )
        ).getOrThrow()

        val summary = targetVm.applyMasterBackup(
            payload = decodedPayload,
            selectedSections = setOf(MasterBackupSection.BOOKMARKS, MasterBackupSection.PASSWORDS)
        )
        assertEquals(
            setOf(MasterBackupSection.BOOKMARKS, MasterBackupSection.PASSWORDS),
            summary.restoredSections
        )
        assertFalse(summary.browserRestored)
        assertEquals(1, summary.bookmarksCount)
        assertEquals(1, summary.passwordsCount)
        // Bookmarks and Passwords restored
        assertEquals(listOf(customBookmark.id), targetVm.uiState.value.bookmarks.map { it.id })
        assertEquals(listOf("alice"), SavedLoginStore.getAllLogins().map { it.username })
        // Browser settings & Speed Dials untouched!
        assertEquals(ThemeMode.LIGHT, targetVm.uiState.value.themeMode)
        assertEquals("Bing", targetVm.uiState.value.defaultSearchEngine)
        assertEquals(listOf(keptDial.id), targetVm.uiState.value.speedDials.map { it.id })
    }

    @Test
    fun `master backup restore dialog allows unticking categories before restoring`() {
        val payload = MasterBackupPayload(
            version = 1,
            exportedAtMillis = 1700000000000L,
            includedSections = setOf(
                MasterBackupSection.BROWSER,
                MasterBackupSection.SPEED_DIALS,
                MasterBackupSection.BOOKMARKS
            )
        )
        var restoredSections: Set<MasterBackupSection>? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MasterBackupRestoreDialog(
                    payload = payload,
                    onConfirmRestore = { restoredSections = it },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("master_backup_restore_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("master_restore_option_browser").performClick()
        composeRule.onNodeWithTag("master_backup_restore_confirm_btn").performClick()
        composeRule.waitForIdle()

        assertEquals(
            setOf(MasterBackupSection.SPEED_DIALS, MasterBackupSection.BOOKMARKS),
            restoredSections
        )
    }

    @Test
    fun `separate home backup exports and restores speed dials and bookmarks without overwriting browser settings`() {
        val sourceVm = BrowserViewModel()
        sourceVm.attachPersistence(context)
        sourceVm.setThemeMode(ThemeMode.LIGHT)
        sourceVm.setDefaultSearchEngine("Bing")
        sourceVm.setAdBlockEnabled(true)

        val customDial = SpeedDialItem(
            id = "dial_custom_home",
            title = "ISRO",
            url = "https://www.isro.gov.in",
            initial = "I",
            colorHex = 0xFFEA580C
        )
        val secondDial = SpeedDialItem(
            id = "dial_custom_home_2",
            title = "Wikipedia",
            url = "https://www.wikipedia.org",
            initial = "W",
            colorHex = 0xFF334155
        )
        val dialFolder = HomeIconFolder(
            id = "sdf_custom",
            name = "Science",
            section = HomeFolderSection.SPEED_DIAL,
            itemIds = listOf(customDial.id, secondDial.id)
        )
        val customBookmarkFolder = BookmarkFolder(
            id = "bf_research",
            name = "Research",
            colorHex = 0xFF0EA5E9,
            isDefault = false
        )
        val customBookmark = BookmarkItem(
            id = "bm_home_custom",
            title = "Android Developers",
            url = "https://developer.android.com",
            initial = "A",
            colorHex = 0xFF16A34A,
            showOnHomeScreen = true,
            folderId = customBookmarkFolder.id,
            folderName = customBookmarkFolder.name
        )
        val secondBookmark = BookmarkItem(
            id = "bm_home_custom_2",
            title = "Kotlin Docs",
            url = "https://kotlinlang.org",
            initial = "K",
            colorHex = 0xFF7C3AED,
            showOnHomeScreen = true,
            folderId = customBookmarkFolder.id,
            folderName = customBookmarkFolder.name
        )
        val homeBookmarkFolder = HomeIconFolder(
            id = "hbf_custom",
            name = "Dev Docs",
            section = HomeFolderSection.BOOKMARK,
            itemIds = listOf(customBookmark.id, secondBookmark.id)
        )

        sourceVm.importFullBackupJson(
            BackupRestoreManager.exportBackupJson(
                sourceVm.uiState.value.copy(
                    speedDials = listOf(customDial, secondDial),
                    speedDialFolders = listOf(dialFolder),
                    homeBookmarkFolders = listOf(homeBookmarkFolder),
                    homeBookmarkOrder = listOf("folder:${homeBookmarkFolder.id}"),
                    bookmarks = listOf(customBookmark, secondBookmark),
                    bookmarkFolders = sourceVm.uiState.value.bookmarkFolders + customBookmarkFolder
                )
            )
        ).getOrThrow()

        val homeJson = sourceVm.exportHomeBackupJson()
        assertTrue(BackupRestoreManager.isHomeBackupPayload(homeJson))
        assertFalse(homeJson.contains("\"settings\""))
        assertFalse(homeJson.contains("\"customDnsServers\""))
        assertFalse(homeJson.contains("\"siteRules\""))

        // Target ViewModel has distinct browser settings that MUST remain intact
        val targetVm = BrowserViewModel()
        targetVm.attachPersistence(context)
        targetVm.setThemeMode(ThemeMode.DARK)
        targetVm.setDefaultSearchEngine("DuckDuckGo")
        targetVm.setAdBlockEnabled(false)
        targetVm.setDnsProvider(DnsProvider.QUAD9)

        val homeSummary = targetVm.importHomeBackupJson(homeJson).getOrThrow()
        assertEquals(2, homeSummary.speedDialsCount)
        assertEquals(2, homeSummary.bookmarksCount)
        assertEquals(2, homeSummary.homeFoldersCount)

        // Home content restored
        assertEquals(listOf(customDial.id, secondDial.id), targetVm.uiState.value.speedDials.map { it.id })
        assertEquals(listOf(dialFolder.id), targetVm.uiState.value.speedDialFolders.map { it.id })
        assertEquals(listOf(homeBookmarkFolder.id), targetVm.uiState.value.homeBookmarkFolders.map { it.id })
        assertEquals(listOf("folder:${homeBookmarkFolder.id}"), targetVm.uiState.value.homeBookmarkOrder)
        assertEquals(listOf(customBookmark.id, secondBookmark.id), targetVm.uiState.value.bookmarks.map { it.id })
        assertTrue(targetVm.uiState.value.bookmarkFolders.any { it.id == customBookmarkFolder.id })

        // Other browser settings preserved
        assertEquals(ThemeMode.DARK, targetVm.uiState.value.themeMode)
        assertEquals("DuckDuckGo", targetVm.uiState.value.defaultSearchEngine)
        assertFalse(targetVm.uiState.value.adBlockEnabled)
        assertEquals(DnsProvider.QUAD9, targetVm.uiState.value.dnsProvider)

        // Cross-format isolation guards
        val fullJson = sourceVm.exportFullBackupJson()
        assertTrue(BackupRestoreManager.parseHomeBackupJson(fullJson).isFailure)
        assertTrue(BackupRestoreManager.parseBackupJson(homeJson).isFailure)
    }

    @Test
    fun `per site shield sheet triggers adblock reset clear cookies and omits removed menus`() {
        var globalAd = true
        var resetSite = false
        var clearedCookies = false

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
                    onOpenPrivacyDashboard = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("shield_global_adblock_switch").performClick()
        composeRule.onNodeWithTag("site_reset_overrides_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("site_clear_cookies_btn").performScrollTo().performClick()

        composeRule.onNodeWithTag("site_desktop_switch").assertDoesNotExist()
        composeRule.onNodeWithTag("site_theme_auto").assertDoesNotExist()
        composeRule.onNodeWithTag("site_theme_dark").assertDoesNotExist()
        composeRule.onNodeWithTag("site_theme_light").assertDoesNotExist()
        composeRule.onNodeWithTag("dialog_open_privacy_dashboard").assertDoesNotExist()
        composeRule.onNodeWithText("Site zoom", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Page Theme").assertDoesNotExist()
        composeRule.onNodeWithText("DNS Protection", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Last lookup:", substring = true).assertDoesNotExist()

        assertFalse(globalAd)
        assertTrue(resetSite)
        assertTrue(clearedCookies)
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
