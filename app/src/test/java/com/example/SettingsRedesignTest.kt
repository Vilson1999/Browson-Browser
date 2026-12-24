package com.example

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsRedesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `root settings renders all setting cards directly on settings home without intermediate folders`() {
        var bookmarksOpened = false
        var backCalled = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT, materialDesignUi = false) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    onBack = { backCalled = true },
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
                    onOpenBookmarks = { bookmarksOpened = true },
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

        composeRule.waitForIdle()

        // Wrapper folders are completely removed
        composeRule.onNodeWithTag("settings_folder_general").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_folder_toolbars").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_folder_privacy").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_folder_files").assertDoesNotExist()

        // All 15 individual setting cards are directly accessible on Settings home screen
        val allMenuTags = listOf(
            "settings_menu_home_screen",
            "settings_menu_ui_and_design",
            "settings_menu_appearance",
            "settings_menu_search",
            "settings_menu_accessibility",
            "settings_menu_webpage_zoom",
            "settings_menu_tool_menu",
            "settings_menu_toolbar",
            "settings_menu_privacy_dashboard",
            "settings_menu_ads_blocker",
            "settings_menu_dns",
            "settings_menu_security",
            "settings_menu_saved_logins",
            "settings_menu_download_manager",
            "settings_menu_bookmarks",
            "settings_menu_backup_restore",
            "settings_menu_site_storage",
            "settings_menu_about"
        )
        allMenuTags.forEach { tag ->
            composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
        }

        // Direct navigation to Backup & Restore folder and back to Settings root
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_backup_restore"))
        composeRule.onNodeWithTag("settings_menu_backup_restore").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_backup_restore").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        // Direct navigation to Search subpage and back to Settings root
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_search"))
        composeRule.onNodeWithTag("settings_menu_search").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_search").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        // Direct click on Bookmarks card from Settings root
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_bookmarks"))
        composeRule.onNodeWithTag("settings_menu_bookmarks").performClick()
        assertTrue(bookmarksOpened)

        // Back exits Settings
        composeRule.onNodeWithTag("settings_back_button").performClick()
        assertTrue(backCalled)
    }

    @Test
    fun `returning from subpage preserves root scroll position and system back does not close settings`() {
        var backCalled = false
        var dispatcher: androidx.activity.OnBackPressedDispatcher? = null

        composeRule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            BrowsonTheme(themeMode = ThemeMode.LIGHT, materialDesignUi = false) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    onBack = { backCalled = true },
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

        composeRule.waitForIdle()

        // Scroll down to About near the bottom and open it
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_about"))
        composeRule.onNodeWithTag("settings_menu_about").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_developer_about").assertIsDisplayed()

        // System back should return to Settings root without closing Settings
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        assertFalse(backCalled)
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        // Root list must still be scrolled near About (not reset to top)
        composeRule.onNodeWithTag("settings_menu_about").assertIsDisplayed()

        // Re-open About and return via top bar back button
        composeRule.onNodeWithTag("settings_menu_about").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_developer_about").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        assertFalse(backCalled)
        composeRule.onNodeWithTag("settings_menu_about").assertIsDisplayed()

        // System back on Settings root closes Settings
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(backCalled)
    }

    @Test
    fun `submenu opened from tool menu closes directly back to tool menu on back`() {
        val viewModel = BrowserViewModel()
        viewModel.openMenuSheet()
        assertTrue(viewModel.uiState.value.showMenuSheet)

        viewModel.openSettingsScreen(SettingsMenuPage.ADS_BLOCKER, returnToMenuSheet = true)
        assertTrue(viewModel.uiState.value.showSettingsScreen)
        assertFalse(viewModel.uiState.value.showMenuSheet)
        assertTrue(viewModel.uiState.value.returnToMenuSheetOnSettingsClose)

        viewModel.closeSettingsScreen()
        assertFalse(viewModel.uiState.value.showSettingsScreen)
        assertTrue(viewModel.uiState.value.showMenuSheet)
        assertFalse(viewModel.uiState.value.returnToMenuSheetOnSettingsClose)

        // Nested subpage opened from tool menu: Back pops child -> initial subpage -> closes directly
        var backCalled = false
        var dispatcher: androidx.activity.OnBackPressedDispatcher? = null

        composeRule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            BrowsonTheme(themeMode = ThemeMode.LIGHT, materialDesignUi = false) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    initialSubPage = SettingsMenuPage.MEDIA_VIDEOS,
                    closeOnBackFromInitialSubPage = true,
                    onBack = { backCalled = true },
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

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_media_videos").assertIsDisplayed()

        // Navigate into child folder (Wish list)
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("media_grabber_wishlist_folder_card"))
        composeRule.onNodeWithTag("media_grabber_wishlist_folder_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_media_grabber_wishlist").assertIsDisplayed()

        // Back from child returns to MEDIA_VIDEOS without exiting yet
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        assertFalse(backCalled)
        composeRule.onNodeWithTag("settings_subpage_media_videos").assertIsDisplayed()

        // Back from initial subpage closes directly back to caller (Tool Menu)
        composeRule.runOnIdle { dispatcher?.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(backCalled)
    }
}
