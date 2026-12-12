package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.ui.BrowserUiState
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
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
    fun `root settings consolidates small settings into main folders and supports folder backstack navigation`() {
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
                    onSelectDualColor = { _, _ -> },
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

        // Root shows 6 clean main folder/category cards, without scattered small sub-items
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_general"))
        composeRule.onNodeWithTag("settings_folder_general").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_appearance"))
        composeRule.onNodeWithTag("settings_menu_appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_toolbars"))
        composeRule.onNodeWithTag("settings_folder_toolbars").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_privacy"))
        composeRule.onNodeWithTag("settings_folder_privacy").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_files"))
        composeRule.onNodeWithTag("settings_folder_files").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_about"))
        composeRule.onNodeWithTag("settings_menu_about").assertIsDisplayed()

        // Scattered small items are moved inside folders
        composeRule.onNodeWithTag("settings_menu_search").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_menu_dns").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_menu_download_manager").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_menu_tool_menu").assertDoesNotExist()

        // Drill into General & Browsing -> Search -> back to General folder -> back to root
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_general"))
        composeRule.onNodeWithTag("settings_folder_general").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_folder_page_general").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_search").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_search").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_folder_page_general").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_folder_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()

        // Drill into Downloads & Bookmarks folder -> Bookmarks action
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_files"))
        composeRule.onNodeWithTag("settings_folder_files").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_folder_page_files").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_download_manager").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_menu_bookmarks").assertIsDisplayed().performClick()
        assertTrue(bookmarksOpened)

        // Back from folder to root, then back exits Settings
        composeRule.onNodeWithTag("settings_folder_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_back_button").performClick()
        assertTrue(backCalled)
    }
}
