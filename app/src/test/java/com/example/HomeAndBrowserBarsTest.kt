package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeAndBrowserBarsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `home screen hides pill bar when only one section is active and shows it for multiple`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    showSpeedDials = true,
                    showBookmarks = false,
                    showRecent = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_three_pill_menu_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("speed_dial_container").assertIsDisplayed()
    }

    @Test
    fun `home screen shows pill bar when two or more sections are active`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                HomeScreen(
                    searchQuery = "",
                    speedDials = emptyList(),
                    bookmarks = emptyList(),
                    onSearchQueryChange = {},
                    onSearchSubmit = {},
                    onSpeedDialClick = {},
                    onEditSpeedDial = {},
                    onRemoveSpeedDial = {},
                    onBookmarkClick = {},
                    onEditBookmark = {},
                    onDeleteBookmark = {},
                    onRemoveBookmark = {},
                    showSpeedDials = true,
                    showBookmarks = true,
                    showRecent = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_three_pill_menu_bar").assertIsDisplayed()
    }

    @Test
    fun `viewmodel manages scroll bar hiding and resets visibility on navigation and home`() {
        val viewModel = BrowserViewModel()
        assertTrue(viewModel.uiState.value.hideBarsOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        viewModel.navigateToUrl("https://example.com", "Example")
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)

        // Navigating to a new page restores bars
        viewModel.navigateToUrl("https://kotlinlang.org", "Kotlin")
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Disabling hideBarsOnScroll restores hidden bars immediately
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)
        viewModel.setHideBarsOnScroll(false)
        assertFalse(viewModel.uiState.value.hideBarsOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Attempting to hide while disabled keeps bars visible
        viewModel.setWebBarsVisible(false)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Reset restores defaults
        viewModel.resetAllSettings()
        assertTrue(viewModel.uiState.value.hideBarsOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)
    }

    @Test
    fun `home screen settings includes hide address bar and toolbar toggle`() {
        var toggledValue: Boolean? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.SYSTEM) {
                SettingsScreen(
                    uiState = BrowserUiState(hideBarsOnScroll = true),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onToggleHideBarsOnScroll = { toggledValue = it },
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
                    onSelectUiGradient = {},
                    onSelectWallpaper = { _, _ -> },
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
        composeRule.onNodeWithTag("settings_menu_home_screen").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_hide_bars_on_scroll"))
        composeRule.onNodeWithTag("toggle_hide_bars_on_scroll").assertIsDisplayed().performClick()
        assertEquals(false, toggledValue)
    }

    @Test
    fun `browser screen shows themed loading overlay on initial open instead of black screen`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://developer.android.com",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("webview_loading_overlay").assertIsDisplayed()
    }

    @Test
    fun `settings screen shows separate Ads Blocker and DNS folders and hides them from privacy`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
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
                    onSelectUiGradient = {},
                    onSelectWallpaper = { _, _ -> },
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_ads_blocker"))
        composeRule.onNodeWithTag("settings_menu_ads_blocker").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_ads_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("ad_blocker_pill_normal"))
        composeRule.onNodeWithTag("ad_blocker_pill_normal").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("ad_blocker_pill_high"))
        composeRule.onNodeWithTag("ad_blocker_pill_high").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("ad_blocker_pill_extreme"))
        composeRule.onNodeWithTag("ad_blocker_pill_extreme").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_dns"))
        composeRule.onNodeWithTag("settings_menu_dns").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_dns").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("dns_add_custom_button"))
        composeRule.onNodeWithTag("dns_add_custom_button").assertIsDisplayed()
    }

    @Test
    fun `settings screen supports theme selection javascript toggle and custom adblocker rules`() {
        var selectedTheme: ThemeMode? = null
        var jsEnabled: Boolean? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.SYSTEM) {
                SettingsScreen(
                    uiState = BrowserUiState(themeMode = ThemeMode.SYSTEM, javaScriptEnabled = true),
                    onBack = {},
                    onThemeModeChange = { selectedTheme = it },
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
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
                    onSelectUiGradient = {},
                    onSelectWallpaper = { _, _ -> },
                    onSelectNormalColor = {},
                    onSelectDualColor = { _, _ -> },
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = { jsEnabled = it },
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

        // Appearance -> Light / Dark / System theme selection
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_appearance"))
        composeRule.onNodeWithTag("settings_menu_appearance").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_theme_light").assertIsDisplayed().performClick()
        assertEquals(ThemeMode.LIGHT, selectedTheme)
        composeRule.onNodeWithTag("settings_theme_dark").assertIsDisplayed().performClick()
        assertEquals(ThemeMode.DARK, selectedTheme)
        composeRule.onNodeWithTag("settings_theme_system").assertIsDisplayed().performClick()
        assertEquals(ThemeMode.SYSTEM, selectedTheme)

        // Back to folders -> Privacy & Security -> JavaScript Enabled toggle
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_security"))
        composeRule.onNodeWithTag("settings_menu_security").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_privacy_security").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_javascript_enabled"))
        composeRule.onNodeWithTag("toggle_javascript_enabled").assertIsDisplayed().performClick()
        assertEquals(false, jsEnabled)

        // Back to folders -> Ads Blocker -> custom filter rules entry point
        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_ads_blocker"))
        composeRule.onNodeWithTag("settings_menu_ads_blocker").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_add_rules_button"))
        composeRule.onNodeWithTag("blocker_add_rules_button").assertIsDisplayed()
    }
}
