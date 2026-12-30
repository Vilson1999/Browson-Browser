package com.example

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import com.example.model.BrowserToolCatalog
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.example.ui.components.MenuBottomSheet
import com.example.ui.components.TOOL_MENU_PILL_SELECTED_ALPHA
import com.example.ui.components.TOOL_MENU_PILL_UNSELECTED_ALPHA
import com.example.ui.components.resolveToolMenuPillColors
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MenuLongPressAndUiCleanupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `tool catalog maps configurable tools to related settings pages and leaves action-only tools null`() {
        assertEquals(SettingsMenuPage.ADS_BLOCKER, BrowserToolCatalog.settingsPageForTool("ad_block"))
        assertEquals(SettingsMenuPage.PRIVACY_SECURITY, BrowserToolCatalog.settingsPageForTool("privacy_dashboard"))
        assertEquals(SettingsMenuPage.PRIVACY_SECURITY, BrowserToolCatalog.settingsPageForTool("cookie"))
        assertEquals(SettingsMenuPage.PRIVACY_SECURITY, BrowserToolCatalog.settingsPageForTool("incognito"))
        assertEquals(SettingsMenuPage.DOWNLOAD_MANAGER, BrowserToolCatalog.settingsPageForTool("downloads"))
        assertEquals(SettingsMenuPage.WEBPAGE_ZOOM, BrowserToolCatalog.settingsPageForTool("zoom"))
        assertEquals(SettingsMenuPage.APPEARANCE, BrowserToolCatalog.settingsPageForTool("dark_mode"))
        assertEquals(SettingsMenuPage.BROWSER_CONTROLS, BrowserToolCatalog.settingsPageForTool("desktop"))
        assertEquals(SettingsMenuPage.HOME_SCREEN, BrowserToolCatalog.settingsPageForTool("home"))

        assertNull(BrowserToolCatalog.settingsPageForTool("share"))
        assertNull(BrowserToolCatalog.settingsPageForTool("history"))
        assertNull(BrowserToolCatalog.settingsPageForTool("bookmarks"))
        assertNull(BrowserToolCatalog.settingsPageForTool("find"))
    }

    @Test
    fun `long pressing applicable tool in MenuBottomSheet triggers settings callback while action-only tool does not`() {
        val longPressedTools = mutableListOf<String>()

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddSpeedDial = {},
                    onOpenSettings = {},
                    onOpenBookmarks = {},
                    onToolSelected = {},
                    onToolLongPress = { longPressedTools.add(it) },
                    activeToolIds = listOf("downloads", "ad_block", "history"),
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_ad_block").assertIsDisplayed().performTouchInput { longClick() }
        composeRule.onNodeWithTag("tool_downloads").assertIsDisplayed().performTouchInput { longClick() }
        composeRule.onNodeWithTag("tool_history").assertIsDisplayed().performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals(listOf("ad_block", "downloads"), longPressedTools)
    }

    @Test
    fun `removed items are excluded from tool menu catalog, MenuBottomSheet, and persisted preferences`() {
        val removedFromToolMenu = listOf(
            "dark_mode", "incognito", "view_source",
            "new_tab", "home", "nav_back", "nav_forward",
            "nav_home", "nav_tabs", "nav_menu", "privacy_dashboard",
            "desktop", "reader"
        )

        val addedToolMenuIds = listOf(
            "popup_block", "tracker_block", "share", "copy_link",
            "media_play", "pill_ui", "amoled_mode", "color_topbar", "https_only",
            "save_page_offline", "find"
        )
        addedToolMenuIds.forEach { id ->
            assertTrue("Expected in ALLOWED_TOOL_MENU_IDS: $id", id in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
        }

        removedFromToolMenu.forEach { id ->
            assertFalse("Unexpected in ALLOWED_TOOL_MENU_IDS: $id", id in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
            assertFalse("Unexpected in DEFAULT_ACTIVE_IDS: $id", id in BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
            assertFalse("Unexpected in DEFAULT_AVAILABLE_IDS: $id", id in BrowserToolCatalog.DEFAULT_AVAILABLE_IDS)
        }

        // Bottom toolbar still keeps its navigation items
        assertEquals(
            listOf("nav_back", "nav_forward", "nav_home", "nav_tabs", "nav_menu"),
            BrowserToolCatalog.DEFAULT_ACTIVE_TOOLBAR_IDS
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddSpeedDial = {},
                    onOpenSettings = {},
                    onOpenBookmarks = {},
                    onToolSelected = {},
                    activeToolIds = removedFromToolMenu + listOf("history", "bookmarks"),
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tool_history").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_bookmarks").assertIsDisplayed()
        removedFromToolMenu.forEach { id ->
            composeRule.onNodeWithTag("tool_$id").assertDoesNotExist()
        }
    }

    @Test
    fun `appearance settings no longer displays wallpaper option`() {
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_appearance"))
        composeRule.onNodeWithTag("settings_menu_appearance").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_appearance").assertIsDisplayed()
        composeRule.onNodeWithText("Home Wallpaper").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_home_wallpaper").assertDoesNotExist()
    }

    @Test
    fun `menu bottom sheet shows single-row blocker stats, app close button, and direct add actions`() {
        var closeAppClicked = false
        var dismissed = false
        var bookmarkAdded = false
        var speedDialAdded = false
        var bookmarksOpened = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddSpeedDial = { speedDialAdded = true },
                    onOpenSettings = {},
                    onOpenBookmarks = { bookmarksOpened = true },
                    onAddBookmark = { bookmarkAdded = true },
                    onToolSelected = {},
                    activeToolIds = listOf("history", "bookmarks", "privacy_dashboard"),
                    blockedAdsCount = 42,
                    blockedTrackersCount = 17,
                    blockedPopupsCount = 5,
                    blockedPrivacyCount = 9,
                    onCloseApp = { closeAppClicked = true },
                    onDismiss = { dismissed = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Browser Tools").assertCountEquals(0)
        composeRule.onNodeWithTag("menu_blocker_stats_row").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_stat_ad_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_stat_tracker_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_stat_popup_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_stat_privacy_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("menu_privacy_dashboard_button").assertDoesNotExist()
        composeRule.onNodeWithTag("tool_privacy_dashboard").assertDoesNotExist()
        composeRule.onNodeWithText("42").assertIsDisplayed()
        composeRule.onNodeWithText("17").assertIsDisplayed()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithText("9").assertIsDisplayed()
        composeRule.onAllNodesWithText("Ads").assertCountEquals(0)
        composeRule.onAllNodesWithText("Tracker").assertCountEquals(0)
        composeRule.onAllNodesWithText("Popups").assertCountEquals(0)
        composeRule.onAllNodesWithText("Privacy").assertCountEquals(0)

        val rowBounds = composeRule.onNodeWithTag("menu_blocker_stats_row").getUnclippedBoundsInRoot()
        val adsBounds = composeRule.onNodeWithTag("menu_stat_ad_blocker").getUnclippedBoundsInRoot()
        val trackerBounds = composeRule.onNodeWithTag("menu_stat_tracker_blocker").getUnclippedBoundsInRoot()
        val popupBounds = composeRule.onNodeWithTag("menu_stat_popup_blocker").getUnclippedBoundsInRoot()
        val privacyBounds = composeRule.onNodeWithTag("menu_stat_privacy_blocker").getUnclippedBoundsInRoot()
        val adsWidth = adsBounds.right.value - adsBounds.left.value
        val trackerWidth = trackerBounds.right.value - trackerBounds.left.value
        val popupWidth = popupBounds.right.value - popupBounds.left.value
        val privacyWidth = privacyBounds.right.value - privacyBounds.left.value
        val rowWidth = rowBounds.right.value - rowBounds.left.value
        assertTrue(kotlin.math.abs(adsWidth - trackerWidth) < 2f)
        assertTrue(kotlin.math.abs(trackerWidth - popupWidth) < 2f)
        assertTrue(kotlin.math.abs(popupWidth - privacyWidth) < 2f)
        assertTrue(popupBounds.left >= trackerBounds.right)
        assertTrue(privacyBounds.left >= popupBounds.right)
        assertTrue(adsWidth + trackerWidth + popupWidth + privacyWidth > rowWidth * 0.8f)

        val settingsBounds = composeRule.onNodeWithTag("tool_menu_bottom_settings").getUnclippedBoundsInRoot()
        val closeBounds = composeRule.onNodeWithTag("tool_menu_close_button").getUnclippedBoundsInRoot()
        assertTrue(closeBounds.left >= settingsBounds.right)
        composeRule.onNodeWithTag("tool_menu_bottom_clear_data").assertDoesNotExist()

        composeRule.onNodeWithTag("tool_menu_bottom_bookmark").performClick()
        composeRule.onNodeWithTag("tool_menu_bottom_speed_dial").performClick()
        composeRule.onNodeWithTag("tool_menu_close_button").performClick()
        composeRule.waitForIdle()

        assertTrue(bookmarkAdded)
        assertTrue(speedDialAdded)
        assertFalse(bookmarksOpened)
        assertTrue(closeAppClicked)
        assertFalse(dismissed)
    }

    @Test
    fun `viewmodel direct current page bookmark and speed dial helpers add without opening bookmarks`() {
        val viewModel = BrowserViewModel()
        val url = "https://developer.android.com/compose"

        assertTrue(viewModel.addCurrentPageToBookmarks("Compose Docs", url))
        assertFalse(viewModel.addCurrentPageToBookmarks("Compose Docs", url))
        assertTrue(viewModel.uiState.value.bookmarks.any { it.url == url })
        assertFalse(viewModel.uiState.value.showBookmarkScreen)

        assertTrue(viewModel.addCurrentPageToSpeedDial("Compose Docs", url))
        assertFalse(viewModel.addCurrentPageToSpeedDial("Compose Docs", url))
        assertTrue(viewModel.uiState.value.speedDials.any { it.url == url })
        assertFalse(viewModel.uiState.value.showBookmarkScreen)
    }

    @Test
    fun `tool menu pill uses 10 percent unselected and 80 percent selected borderless accent with matching contrast`() {
        val yellow = Color(0xFFFACC15)
        val lightSurface = Color(0xFFFFFCFC)
        val lightOnSurface = Color(0xFF261010)

        val unselectedLight = resolveToolMenuPillColors(
            accentColor = yellow,
            sheetSurface = lightSurface,
            isSelected = false,
            onSurface = lightOnSurface
        )
        val selectedLight = resolveToolMenuPillColors(
            accentColor = yellow,
            sheetSurface = lightSurface,
            isSelected = true,
            onSurface = lightOnSurface
        )

        assertEquals(TOOL_MENU_PILL_UNSELECTED_ALPHA, unselectedLight.background.alpha, 0.005f)
        assertEquals(TOOL_MENU_PILL_SELECTED_ALPHA, selectedLight.background.alpha, 0.005f)
        assertEquals(Color.Transparent, selectedLight.border)
        assertEquals(Color.Transparent, unselectedLight.border)
        assertEquals(0.10f, unselectedLight.background.alpha, 0.005f)
        assertEquals(0.80f, selectedLight.background.alpha, 0.005f)
        assertEquals(selectedLight.textColor, selectedLight.iconTint)

        val cases = listOf(
            Triple(Color(0xFFFACC15), Color(0xFFFFFCFC), Color(0xFF261010)),
            Triple(Color(0xFF2563EB), Color(0xFFFFFFFF), Color(0xFF0F172A)),
            Triple(Color(0xFF60A5FA), Color(0xFF141B29), Color(0xFFF1F5F9)),
            Triple(Color(0xFFDC2626), Color(0xFF000000), Color(0xFFFFFFFF))
        )
        cases.forEach { (accent, surface, onSurface) ->
            listOf(false, true).forEach { selected ->
                val colors = resolveToolMenuPillColors(
                    accentColor = accent,
                    sheetSurface = surface,
                    isSelected = selected,
                    onSurface = onSurface
                )
                val bg = colors.background.compositeOver(surface).toArgb()
                val textContrast = ColorUtils.calculateContrast(colors.textColor.toArgb(), bg)
                val iconContrast = ColorUtils.calculateContrast(colors.iconTint.toArgb(), bg)
                assertTrue("Expected readable text contrast >= 4.5 for $accent selected=$selected, got $textContrast", textContrast >= 4.5)
                assertTrue("Expected readable icon contrast >= 3.0 for $accent selected=$selected, got $iconContrast", iconContrast >= 3.0)
            }
        }

        val opaqueSelected = resolveToolMenuPillColors(
            accentColor = yellow,
            sheetSurface = lightSurface,
            isSelected = true,
            onSurface = lightOnSurface,
            allowTransparency = false
        )
        assertEquals(1f, opaqueSelected.background.alpha, 0.001f)
        assertEquals(yellow.copy(alpha = TOOL_MENU_PILL_SELECTED_ALPHA).compositeOver(lightSurface), opaqueSelected.background)
    }

    @Test
    fun `tool menu top stat pills use 100 percent opaque lite red blue yellow green backgrounds with normal icons and white or black text`() {
        assertEquals(1f, com.example.ui.components.MENU_STAT_PILL_ALPHA, 0.001f)

        val lightSurface = Color(0xFFFFFCFC)
        val lightBgs = com.example.ui.components.resolveMenuStatPillBackgrounds(isDark = false)
        assertEquals(Color(0xFFFEE2E2), lightBgs.adBlocker)
        assertEquals(Color(0xFFDBEAFE), lightBgs.trackerBlocker)
        assertEquals(Color(0xFFFEF9C3), lightBgs.popupBlocker)
        assertEquals(Color(0xFFDCFCE7), lightBgs.security)
        listOf(lightBgs.adBlocker, lightBgs.trackerBlocker, lightBgs.popupBlocker, lightBgs.security).forEach { bg ->
            val resolved = com.example.ui.components.resolveMenuStatPillColors(
                baseColor = bg,
                sheetSurface = lightSurface
            )
            assertEquals(1f, resolved.background.alpha, 0.001f)
            assertEquals(Color.Transparent, resolved.border)
            assertEquals(Color.Black, resolved.foreground)
            val contrast = ColorUtils.calculateContrast(resolved.foreground.toArgb(), resolved.background.toArgb())
            assertTrue("Expected readable contrast >= 4.5 for $bg, got $contrast", contrast >= 4.5)
        }

        val darkSurface = Color(0xFF141B29)
        val darkBgs = com.example.ui.components.resolveMenuStatPillBackgrounds(isDark = true)
        listOf(darkBgs.adBlocker, darkBgs.trackerBlocker, darkBgs.popupBlocker, darkBgs.security).forEach { bg ->
            val resolved = com.example.ui.components.resolveMenuStatPillColors(
                baseColor = bg,
                sheetSurface = darkSurface
            )
            assertEquals(1f, resolved.background.alpha, 0.001f)
            assertEquals(Color.Transparent, resolved.border)
            assertEquals(Color.White, resolved.foreground)
            val contrast = ColorUtils.calculateContrast(resolved.foreground.toArgb(), resolved.background.toArgb())
            assertTrue("Expected readable contrast >= 4.5 for $bg, got $contrast", contrast >= 4.5)
        }

        val lightIcons = com.example.ui.components.resolveMenuStatIconColors(isDark = false)
        assertEquals(Color(0xFFDC2626), lightIcons.adBlocker)
        assertEquals(Color(0xFF2563EB), lightIcons.trackerBlocker)
        assertEquals(Color(0xFFEAB308), lightIcons.popupBlocker)
        assertEquals(Color(0xFF16A34A), lightIcons.security)

        val darkIcons = com.example.ui.components.resolveMenuStatIconColors(isDark = true)
        assertEquals(Color(0xFFEF4444), darkIcons.adBlocker)
        assertEquals(Color(0xFF3B82F6), darkIcons.trackerBlocker)
        assertEquals(Color(0xFFFACC15), darkIcons.popupBlocker)
        assertEquals(Color(0xFF22C55E), darkIcons.security)
    }
}
