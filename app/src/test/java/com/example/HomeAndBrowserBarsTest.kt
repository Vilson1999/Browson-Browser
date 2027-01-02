package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.example.model.SpeedDialItem
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import kotlin.math.abs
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
                    speedDials = listOf(SpeedDialItem("sd1", "Google", "https://google.com")),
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
        composeRule.onAllNodes(androidx.compose.ui.test.hasText("Speed Dials")).assertCountEquals(0)
        composeRule.onAllNodes(androidx.compose.ui.test.hasText("Bookmarks")).assertCountEquals(0)
        composeRule.onAllNodes(androidx.compose.ui.test.hasText("Recent Visited")).assertCountEquals(0)
    }

    @Test
    fun `viewmodel manages separate scroll bar hiding flags and resets visibility cleanly`() {
        val viewModel = BrowserViewModel()
        assertFalse(viewModel.uiState.value.hideAddressBarOnScroll)
        assertFalse(viewModel.uiState.value.hideToolbarOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Enable scroll-hide toggles to verify hide and restore behavior
        viewModel.setHideAddressBarOnScroll(true)
        viewModel.setHideToolbarOnScroll(true)
        assertTrue(viewModel.uiState.value.hideAddressBarOnScroll)
        assertTrue(viewModel.uiState.value.hideToolbarOnScroll)

        viewModel.navigateToUrl("https://example.com", "Example")
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)

        // Navigating to a new page restores bars
        viewModel.navigateToUrl("https://kotlinlang.org", "Kotlin")
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Disabling both scroll-hide toggles restores hidden bars immediately and prevents hiding
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)
        viewModel.setHideAddressBarOnScroll(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible) // toolbar still allowed to hide
        viewModel.setHideToolbarOnScroll(false)
        assertFalse(viewModel.uiState.value.hideAddressBarOnScroll)
        assertFalse(viewModel.uiState.value.hideToolbarOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Attempting to hide while both disabled keeps bars visible
        viewModel.setWebBarsVisible(false)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Reset restores defaults (both off)
        viewModel.setHideAddressBarOnScroll(true)
        viewModel.setHideToolbarOnScroll(true)
        viewModel.resetAllSettings()
        assertFalse(viewModel.uiState.value.hideAddressBarOnScroll)
        assertFalse(viewModel.uiState.value.hideToolbarOnScroll)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)
    }

    @Test
    fun `home screen settings includes separate hide address bar and hide toolbar toggles`() {
        var toggledAddressBar: Boolean? = null
        var toggledToolbar: Boolean? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.SYSTEM) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        hideAddressBarOnScroll = true,
                        hideToolbarOnScroll = true
                    ),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onToggleHideAddressBarOnScroll = { toggledAddressBar = it },
                    onToggleHideToolbarOnScroll = { toggledToolbar = it },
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_home_screen"))
        composeRule.onNodeWithTag("settings_menu_home_screen").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_hide_address_bar_on_scroll"))
        composeRule.onNodeWithTag("toggle_hide_address_bar_on_scroll").assertIsDisplayed().performClick()
        assertEquals(false, toggledAddressBar)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_hide_toolbar_on_scroll"))
        composeRule.onNodeWithTag("toggle_hide_toolbar_on_scroll").assertIsDisplayed().performClick()
        assertEquals(false, toggledToolbar)
    }

    @Test
    fun `browser screen displays webview directly without loading screen overlay`() {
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
        composeRule.onNodeWithTag("webview_loading_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("system_webview_engine").assertIsDisplayed()
    }

    @Test
    fun `hiding and showing address bar animates smoothly without hiding webpage below bar`() {
        var barsVisible by mutableStateOf(true)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    BrowserScreen(
                        url = "https://developer.android.com",
                        hideAddressBarOnScroll = true,
                        areBarsVisible = barsVisible,
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val initialWebViewBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val initialBarBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        val initialHeight = initialWebViewBounds.bottom.value - initialWebViewBounds.top.value
        assertTrue(
            "Expected WebView top (${initialWebViewBounds.top.value}) below visible address bar bottom (${initialBarBounds.bottom.value})",
            initialWebViewBounds.top.value >= initialBarBounds.bottom.value - 1.5f
        )
        assertTrue("Expected WebView bottom (${initialWebViewBounds.bottom.value}) inside viewport", initialWebViewBounds.bottom.value <= 640.5f)
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()

        barsVisible = false
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        val hiddenWebViewBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val hiddenHeight = hiddenWebViewBounds.bottom.value - hiddenWebViewBounds.top.value
        assertTrue(
            "Expected WebView to expand to top edge when address bar hides (top=${hiddenWebViewBounds.top.value}, height $initialHeight -> $hiddenHeight)",
            hiddenWebViewBounds.top.value <= 1f && hiddenHeight > initialHeight + 10f
        )
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()

        barsVisible = true
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        val restoredWebViewBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val restoredBarBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        val restoredHeight = restoredWebViewBounds.bottom.value - restoredWebViewBounds.top.value
        assertTrue(
            "Expected WebView height and top below bar to restore cleanly ($initialHeight vs $restoredHeight)",
            abs(initialHeight - restoredHeight) < 1f && restoredWebViewBounds.top.value >= restoredBarBounds.bottom.value - 1.5f
        )
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
    }

    @Test
    fun `address bar show animation moves webpage in lockstep without shaking or overlapping bottom toolbar`() {
        var barsVisible by mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    BrowserScreen(
                        url = "https://developer.android.com",
                        hideAddressBarOnScroll = true,
                        hideToolbarOnScroll = true,
                        bottomOverlayHeightPx = 150,
                        areBarsVisible = barsVisible,
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val hiddenBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        assertTrue("Expected hidden WebView top <= 1f", hiddenBounds.top.value <= 1f)
        assertTrue("Expected hidden WebView bottom (${hiddenBounds.bottom.value}) above bottom overlay", hiddenBounds.bottom.value <= 640.5f)

        composeRule.mainClock.autoAdvance = false
        barsVisible = true
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(80L)
        composeRule.waitForIdle()

        val midBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val barBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected address bar to slide down mid-animation (barBottom=${barBounds.bottom.value})",
            barBounds.bottom.value > 2f && barBounds.bottom.value < 51f
        )
        assertTrue(
            "Expected WebView top (${midBounds.top.value}) locked to sliding address bar bottom (${barBounds.bottom.value})",
            abs(midBounds.top.value - barBounds.bottom.value) <= 1.5f
        )

        composeRule.mainClock.autoAdvance = true
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        val settledBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val settledBarBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected settled WebView top (${settledBounds.top.value}) right below bar bottom (${settledBarBounds.bottom.value})",
            abs(settledBounds.top.value - settledBarBounds.bottom.value) <= 1.5f
        )
        assertTrue("Expected settled WebView bottom <= 640.5f", settledBounds.bottom.value <= 640.5f)
    }

    @Test
    fun `fast scroll address bar hide scrolls webpage up in lockstep with bar`() {
        var barsVisible by mutableStateOf(true)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    BrowserScreen(
                        url = "https://www.amazon.in",
                        hideAddressBarOnScroll = true,
                        hideToolbarOnScroll = false,
                        areBarsVisible = barsVisible,
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val initialBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val initialBarBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        val expectedFullHeight = initialBounds.bottom.value
        assertTrue(
            "Expected initial WebView top (${initialBounds.top.value}) below address bar bottom (${initialBarBounds.bottom.value})",
            initialBounds.top.value >= initialBarBounds.bottom.value - 1.5f
        )

        composeRule.mainClock.autoAdvance = false
        barsVisible = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(48L)
        composeRule.waitForIdle()

        val midBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val midBarBounds = composeRule.onNodeWithTag("classic_top_address_bar").getUnclippedBoundsInRoot()
        val midHeight = midBounds.bottom.value - midBounds.top.value
        assertTrue(
            "Expected WebView to expand immediately to full height without per-frame resize ($midHeight vs $expectedFullHeight)",
            abs(midHeight - expectedFullHeight) <= 1.5f
        )
        assertTrue(
            "Expected WebView top (${midBounds.top.value}) locked to retracting address bar bottom (${midBarBounds.bottom.value})",
            abs(midBounds.top.value - midBarBounds.bottom.value) <= 1.5f
        )
        assertTrue(
            "Expected address bar to still be sliding up mid-animation (barBottom=${midBarBounds.bottom.value})",
            midBarBounds.bottom.value > 2f && midBarBounds.bottom.value < initialBarBounds.bottom.value
        )
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()

        composeRule.mainClock.autoAdvance = true
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        val hiddenBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        val hiddenHeight = hiddenBounds.bottom.value - hiddenBounds.top.value
        assertTrue("Expected hidden WebView top <= 1f", hiddenBounds.top.value <= 1f)
        assertTrue("Expected hidden WebView bottom flush at viewport bottom (${hiddenBounds.bottom.value} vs $expectedFullHeight)", abs(hiddenBounds.bottom.value - expectedFullHeight) <= 1.5f)
        assertTrue("Expected zero height change after slide finishes ($midHeight vs $hiddenHeight)", abs(midHeight - hiddenHeight) <= 1f)
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_ads_blocker"))
        composeRule.onNodeWithTag("settings_menu_ads_blocker").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_ads_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_toggle_ads"))
        composeRule.onNodeWithTag("blocker_toggle_ads").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_toggle_popup"))
        composeRule.onNodeWithTag("blocker_toggle_popup").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_toggle_malware"))
        composeRule.onNodeWithTag("blocker_toggle_malware").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_toggle_tracker"))
        composeRule.onNodeWithTag("blocker_toggle_tracker").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_ad_mode_row"))
        composeRule.onNodeWithTag("blocker_ad_mode_row").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_pill_row").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_option_lite").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_option_normal").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_option_high").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_menu_button").assertDoesNotExist()
        composeRule.onNodeWithTag("blocker_uploaded_lists_card").assertDoesNotExist()

        composeRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_dns"))
        composeRule.onNodeWithTag("settings_menu_dns").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_dns").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_builtin_providers_card").assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_dns_enabled").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_health_status").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("dns_provider_cloudflare"))
        composeRule.onNodeWithTag("dns_provider_cloudflare").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("dns_provider_google"))
        composeRule.onNodeWithTag("dns_provider_google").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("dns_provider_quad9"))
        composeRule.onNodeWithTag("dns_provider_quad9").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_provider_adguard").assertExists()
        composeRule.onNodeWithTag("dns_provider_opendns").assertExists()
        composeRule.onNodeWithTag("dns_provider_controld").assertExists()
        composeRule.onNodeWithTag("dns_provider_system").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("dns_custom_section_card"))
        composeRule.onNodeWithTag("dns_custom_section_card").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_add_custom_button").assertIsDisplayed()
    }

    @Test
    fun `browser overflow menu omits protection and dns and privacy dashboard options`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://example.com",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_more_options_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_options_dropdown").assertIsDisplayed()
        composeRule.onNodeWithText("Protection & DNS").assertDoesNotExist()
        composeRule.onNodeWithText("Privacy Dashboard").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_option_privacy_dashboard").assertDoesNotExist()
        composeRule.onNodeWithTag("menu_option_share").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_option_zoom").assertIsDisplayed()
    }

    @Test
    fun `opening tab menu when toolbar was hidden on scroll restores bars visibility cleanly`() {
        val viewModel = BrowserViewModel()
        viewModel.setHideToolbarOnScroll(true)
        viewModel.navigateToUrl("https://example.com", "Example")
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)

        // Toggling tab menu open forces bars visible so bottom toolbar is fixed and visible
        viewModel.toggleTabsSheet()
        assertTrue(viewModel.uiState.value.showTabsSheet)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)

        // Closing via toggle keeps bars visible; hiding again + openTabsSheet also restores them
        viewModel.toggleTabsSheet()
        assertFalse(viewModel.uiState.value.showTabsSheet)
        viewModel.setWebBarsVisible(false)
        assertFalse(viewModel.uiState.value.areWebBarsVisible)
        viewModel.openTabsSheet()
        assertTrue(viewModel.uiState.value.showTabsSheet)
        assertTrue(viewModel.uiState.value.areWebBarsVisible)
    }

    @Test
    fun `fullscreen webpage retains status bar spacer and bottom navigation bar padding`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(640.dp)) {
                    BrowserScreen(
                        url = "https://example.com",
                        isFullscreen = true,
                        bottomOverlayHeightPx = 48,
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_status_bar_spacer").assertExists()
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()
        val webViewBounds = composeRule.onNodeWithTag("system_webview_engine").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected fullscreen WebView bottom (${webViewBounds.bottom.value}) above bottom inset (< 640dp)",
            webViewBounds.bottom.value < 639f
        )
    }

    @Test
    fun `fullscreen mode shows bottom right floating exit toggle and hides when exited or in PiP`() {
        var isFs by mutableStateOf(true)
        var inPip by mutableStateOf(false)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize().testTag("fullscreen_test_container")) {
                    BrowserScreen(
                        url = "https://example.com",
                        isFullscreen = isFs,
                        isInPipMode = inPip,
                        onExitFullscreen = { isFs = false },
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_fullscreen_floating_toggle").assertIsDisplayed()

        val containerBounds = composeRule.onNodeWithTag("fullscreen_test_container").getUnclippedBoundsInRoot()
        val bounds = composeRule.onNodeWithTag("exit_fullscreen_floating_toggle").getUnclippedBoundsInRoot()
        assertTrue("Expected toggle near right edge", bounds.right.value >= containerBounds.right.value - 24f)
        assertTrue("Expected toggle near bottom edge", bounds.bottom.value >= containerBounds.bottom.value - 24f)

        composeRule.runOnUiThread { inPip = true }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_fullscreen_floating_toggle").assertDoesNotExist()

        composeRule.runOnUiThread { inPip = false }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("exit_fullscreen_floating_toggle").performClick()
        composeRule.waitForIdle()
        assertFalse(isFs)
        composeRule.onNodeWithTag("exit_fullscreen_floating_toggle").assertDoesNotExist()
    }

    @Test
    fun `tabs menu sits above fixed bottom toolbar without covering it`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    com.example.ui.components.TabsBottomSheet(
                        tabs = listOf(
                            com.example.model.BrowserTab("t1", "Example", "https://example.com", isHome = false)
                        ),
                        incognitoTabs = emptyList(),
                        isIncognitoMode = false,
                        activeTabId = "t1",
                        onSelectTab = {},
                        onCloseTab = {},
                        onNewTab = {},
                        onToggleIncognito = {},
                        onUndoCloseTab = {},
                        onDismiss = {},
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 49.dp)
                    )
                    com.example.ui.components.BottomToolbar(
                        canGoBack = true,
                        canGoForward = false,
                        tabsCount = 1,
                        onBackClick = {},
                        onForwardClick = {},
                        onHomeClick = {},
                        onTabsClick = {},
                        onMenuClick = {},
                        includeNavigationBarsPadding = false,
                        modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val panelBounds = composeRule.onNodeWithTag("tabs_menu_panel").getUnclippedBoundsInRoot()
        val toolbarBounds = composeRule.onNodeWithTag("bottom_toolbar").getUnclippedBoundsInRoot()
        assertTrue(
            "Expected tabs_menu_panel bottom (${panelBounds.bottom.value}) <= bottom_toolbar top (${toolbarBounds.top.value})",
            panelBounds.bottom.value <= toolbarBounds.top.value + 0.5f
        )
        composeRule.onNodeWithTag("toolbar_btn_tabs").assertIsDisplayed()
    }

    @Test
    fun `opening new home tab and switching tabs never populates about_blank`() {
        val viewModel = BrowserViewModel()
        viewModel.navigateToUrl("https://m.youtube.com/shorts/abc", "YouTube Shorts")
        val webTabId = viewModel.uiState.value.activeTabId
        assertTrue(viewModel.uiState.value.isViewingWeb)

        // Open a new Home tab while a web tab was active
        viewModel.addNewTab(isIncognito = false)
        val homeTabId = viewModel.uiState.value.activeTabId
        assertFalse(viewModel.uiState.value.isViewingWeb)
        assertEquals("", viewModel.uiState.value.currentUrl)
        assertEquals("", viewModel.uiState.value.searchInput)

        // Stale about:blank or departing web tab callbacks must not corrupt the active Home tab
        viewModel.onWebPageNavigated("about:blank", "about:blank", canGoBack = false, canGoForward = false, recordHistory = false)
        viewModel.onWebPageNavigated("about:blank", "about:blank", canGoBack = false, canGoForward = false, recordHistory = false, sourceTabId = homeTabId)
        viewModel.onWebPageNavigated("https://m.youtube.com/watch?v=123", "YouTube", canGoBack = true, canGoForward = false, recordHistory = false, sourceTabId = webTabId)

        val stateAfterStale = viewModel.uiState.value
        assertFalse(stateAfterStale.isViewingWeb)
        assertEquals("", stateAfterStale.currentUrl)
        assertEquals("", stateAfterStale.searchInput)
        val homeTab = stateAfterStale.tabs.first { it.id == homeTabId }
        assertTrue(homeTab.isHome)
        assertEquals("", homeTab.url)
        assertEquals("New Tab", homeTab.title)

        // Switching back and forth between web tab and home tab keeps Home tab clean
        viewModel.selectTab(webTabId)
        assertTrue(viewModel.uiState.value.isViewingWeb)
        assertEquals("https://m.youtube.com/watch?v=123", viewModel.uiState.value.currentUrl)

        viewModel.selectTab(homeTabId)
        assertFalse(viewModel.uiState.value.isViewingWeb)
        assertEquals("", viewModel.uiState.value.currentUrl)
        assertEquals("", viewModel.uiState.value.searchInput)
    }

    @Test
    fun `browser screen ignores blank and about_blank urls without reporting navigation`() {
        val reportedUrls = mutableListOf<String>()
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "",
                    activeTabId = "tab-home",
                    onNavigationUpdate = { url, _, _, _, _ -> reportedUrls.add(url) },
                    onTabNavigationUpdate = { _, url, _, _, _, _ -> reportedUrls.add(url) },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        assertTrue("Expected no about:blank navigation callbacks, got $reportedUrls", reportedUrls.isEmpty())
    }

    @Test
    fun `computeHomeGridRowMetrics fits exactly 8 full rows without clipping or 9th row peeking`() {
        val sampleCases = listOf(
            Triple(640.dp, 2.dp, 332.dp),   // 720x1600 gradient/wallpaper, single section
            Triple(640.dp, 12.dp, 312.dp),  // 720x1600 Material card, single section
            Triple(598.dp, 2.dp, 332.dp),   // 720x1600 with 3-pill menu bar
            Triple(720.dp, 2.dp, 364.dp)    // taller 20:9 phone
        )
        for ((viewportHeight, topPadding, containerWidth) in sampleCases) {
            val metrics = com.example.ui.components.computeHomeGridRowMetrics(
                viewportHeight = viewportHeight,
                topPadding = topPadding,
                columns = 5,
                containerWidth = containerWidth,
                fontScale = 1f
            )
            val rowHeight = metrics.tileSize + metrics.labelGap + metrics.labelHeight
            val eightRowsBottom = topPadding + (rowHeight * 8f) + (metrics.rowSpacing * 7f)
            val ninthRowTop = eightRowsBottom + metrics.rowSpacing
            assertTrue(
                "Expected row 8 bottom ($eightRowsBottom) <= viewportHeight ($viewportHeight)",
                eightRowsBottom <= viewportHeight + 0.1.dp
            )
            assertTrue(
                "Expected row 9 top ($ninthRowTop) to align with viewportHeight ($viewportHeight)",
                abs(ninthRowTop.value - viewportHeight.value) <= 0.2f
            )
            assertTrue("Expected tileSize >= 44dp, got ${metrics.tileSize}", metrics.tileSize >= 44.dp)
        }
    }

    @Test
    fun `home screen displays exactly 8 speed dial rows cleanly in portrait viewport`() {
        val fiftyDials = (1..50).map { idx ->
            SpeedDialItem(id = "sd$idx", title = "Site $idx", url = "https://site$idx.example")
        }
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.width(360.dp).height(706.dp)) {
                    HomeScreen(
                        searchQuery = "",
                        speedDials = fiftyDials,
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
                        showRecent = false,
                        showStatusBarSpacer = false
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val row1Bounds = composeRule.onNodeWithTag("speed_dial_site 1").getUnclippedBoundsInRoot()
        val row8Bounds = composeRule.onNodeWithTag("speed_dial_site 36").getUnclippedBoundsInRoot()
        val row9Bounds = composeRule.onNodeWithTag("speed_dial_site 41").getUnclippedBoundsInRoot()
        assertTrue("Expected row 1 tile top near top of screen, got ${row1Bounds.top}", row1Bounds.top >= 60.dp)
        assertTrue(
            "Expected row 8 tile bottom (${row8Bounds.bottom}) comfortably inside 706dp viewport",
            row8Bounds.bottom <= 695.dp
        )
        assertTrue(
            "Expected row 9 tile top (${row9Bounds.top}) at or below 706dp viewport bottom",
            row9Bounds.top >= 705.dp
        )
    }
}

