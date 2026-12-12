package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.ContentBlockerEngine
import com.example.data.AppUpgradeManager
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserToolCatalog
import com.example.ui.BrowserUiState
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
class AppUpgradeAndBlockerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `versionCode and applicationId support in-place upgrade over v1`() {
        assertEquals("com.aistudio.browson.vskxyz", BuildConfig.APPLICATION_ID)
        assertTrue(BuildConfig.VERSION_CODE >= 2)
        assertTrue(BuildConfig.VERSION_NAME.isNotBlank())
    }

    @Test
    fun `upgrade from legacy v1 preserves user data, cleans obsolete keys, and prevents ClassCastException`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Clear upgrade tracking to simulate updating over an old v1.0 install
        context.getSharedPreferences("browson_upgrade_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()

        val legacyPrefs = context.getSharedPreferences("browson_app_preferences", Context.MODE_PRIVATE)
        legacyPrefs.edit()
            .clear()
            .putBoolean("hide_bars_on_scroll", false)
            .putString("wallpaper_mode", "CUSTOM")
            .putInt("custom_primary_hex", 0x123456)
            .putString("active_tool_menu_ids", "[\"history\",\"bookmarks\"]")
            .putString("available_tool_menu_ids", "[\"downloads\"]")
            .putString(
                "speed_dials_json",
                "[{\"id\":\"custom-1\",\"title\":\"My Site\",\"url\":\"https://mysite.example\",\"initial\":\"MS\",\"colorHex\":4282550004}]"
            )
            .commit()

        context.getSharedPreferences("browson_blocker_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .putString("ad_blocker_mode", "BALANCED")
            .commit()

        val report = AppUpgradeManager.runIfNeeded(
            context = context,
            overrideVersionCode = 2L,
            overrideVersionName = "1.1.0"
        )
        assertTrue(report.upgraded)
        assertEquals(1L, report.previousVersionCode)
        assertEquals(2L, report.currentVersionCode)

        // Legacy wallpaper key removed & hide bars migrated
        assertFalse(legacyPrefs.contains("wallpaper_mode"))
        assertTrue(legacyPrefs.getBoolean("speed_dials_seeded", false))
        assertFalse(legacyPrefs.getBoolean("hide_address_bar_on_scroll", true))
        assertFalse(legacyPrefs.getBoolean("hide_toolbar_on_scroll", true))

        // Legacy BALANCED blocker mode upgraded safely to NORMAL (Diamond Normal)
        assertEquals(
            "NORMAL",
            context.getSharedPreferences("browson_blocker_prefs", Context.MODE_PRIVATE)
                .getString("ad_blocker_mode", null)
        )

        // BrowserPreferencesStore loads state safely with coerced Long & preserved speed dials
        BrowserPreferencesStore.init(context)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(1, restored.speedDials.size)
        assertEquals("My Site", restored.speedDials.first().title)
        assertFalse(restored.hideAddressBarOnScroll)
        assertFalse(restored.hideToolbarOnScroll)
        assertEquals(0x123456L, restored.customPrimaryHex)
        assertTrue(restored.availableToolMenuIds.containsAll(
            BrowserToolCatalog.ALL_TOOLS.map { it.id }
                .filter { it in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS && it !in restored.activeToolMenuIds }
        ))
        listOf("share", "dark_mode", "incognito", "view_source", "new_tab", "home", "nav_back", "nav_forward", "nav_home", "nav_tabs", "nav_menu", "privacy_dashboard")
            .forEach { removedId ->
                assertFalse("Removed tool $removedId must not remain in activeToolMenuIds", removedId in restored.activeToolMenuIds)
                assertFalse("Removed tool $removedId must not remain in availableToolMenuIds", removedId in restored.availableToolMenuIds)
            }

        // Subsequent launch on same version is idempotent
        val secondRun = AppUpgradeManager.runIfNeeded(
            context = context,
            overrideVersionCode = 2L,
            overrideVersionName = "1.1.0"
        )
        assertFalse(secondRun.upgraded)
    }

    @Test
    fun `ad blocker settings place mode menu in second row under ad blocker and omit filter list counts`() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)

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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_folder_privacy"))
        composeRule.onNodeWithTag("settings_folder_privacy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_folder_list").performScrollToNode(hasTestTag("settings_menu_ads_blocker"))
        composeRule.onNodeWithTag("settings_menu_ads_blocker").performClick()
        composeRule.waitForIdle()

        // Core cards + Ad Blocker 2nd row one-row pill (Lite, Normal, High) exist
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_card_ads"))
        composeRule.onNodeWithText("Ad Blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("blocker_ad_mode_row").assertIsDisplayed()
        composeRule.onNodeWithText("Ad Blocker Mode").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_pill_row").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_menu_button").assertDoesNotExist()
        composeRule.onNodeWithTag("ad_blocker_mode_dropdown").assertDoesNotExist()

        // One-row pill shows Lite, Normal, High side-by-side and switches mode directly
        composeRule.onNodeWithTag("ad_blocker_mode_option_lite").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_option_normal").assertIsDisplayed()
        composeRule.onNodeWithTag("ad_blocker_mode_option_high").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AdBlockerMode.HIGH, ContentBlockerEngine.state.value.adBlockerMode)

        composeRule.onNodeWithTag("ad_blocker_mode_option_lite").performClick()
        composeRule.waitForIdle()
        assertEquals(AdBlockerMode.LITE, ContentBlockerEngine.state.value.adBlockerMode)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_card_popup"))
        composeRule.onNodeWithText("Pop-up Blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_card_privacy"))
        composeRule.onNodeWithText("Privacy Protection").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_card_tracker"))
        composeRule.onNodeWithText("Tracker Blocker").assertIsDisplayed()

        // Filter list text/cards remain removed
        composeRule.onNodeWithTag("blocker_sync_now_button").assertDoesNotExist()
        composeRule.onNodeWithTag("blocker_toggle_use_all_lists").assertDoesNotExist()
        composeRule.onNodeWithTag("blocker_uploaded_lists_card").assertDoesNotExist()
        composeRule.onNodeWithText("Update Filter Lists").assertDoesNotExist()
        composeRule.onNodeWithText("EasyList", substring = true).assertDoesNotExist()

        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }
}
