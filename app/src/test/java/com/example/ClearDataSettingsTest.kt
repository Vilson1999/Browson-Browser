package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserToolCatalog
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.ClearDataSelection
import com.example.ui.SettingsMenuPage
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
class ClearDataSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `clear data folder opens from settings and exposes manual clear and on exit checklists`() {
        var clearedManual: ClearDataSelection? = null
        var updatedOnExit: ClearDataSelection? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(),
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
                    onResetAllSettings = {},
                    onClearSelectedBrowsingData = { clearedManual = it },
                    onUpdateClearDataOnExitSelection = { updatedOnExit = it }
                )
            }
        }

        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_clear_data"))
        composeRule.onNodeWithTag("settings_menu_clear_data").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_clear_data_card").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_cache").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_dns_cache").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_history").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_local_storage").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_http_auth").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("clear_data_page_confirm_btn").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(ClearDataSelection(), clearedManual)
        assertTrue(clearedManual?.cache == true)
        assertTrue(clearedManual?.recentSearches == true)
        assertTrue(clearedManual?.dnsCache == true)
        assertFalse(clearedManual?.cookies == true)
        assertFalse(clearedManual?.history == true)
        assertFalse(clearedManual?.localStorage == true)
        assertFalse(clearedManual?.httpAuth == true)
        assertFalse(clearedManual?.downloads == true)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("settings_clear_on_exit_card"))
        composeRule.onNodeWithTag("settings_clear_on_exit_card").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_on_exit_history").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertTrue(updatedOnExit?.history == true)
        assertFalse(updatedOnExit?.cache == true)
    }

    @Test
    fun `clear data tool maps to clear data settings folder and on exit selection persists and clears on shutdown`() {
        assertEquals(SettingsMenuPage.CLEAR_DATA, BrowserToolCatalog.settingsPageForTool("clear_data"))
        assertEquals(10, ClearDataSelection.ALL.selectedCount)

        val sample = ClearDataSelection(
            history = true,
            cache = false,
            downloads = false,
            cookies = true,
            recentSearches = true,
            formData = false,
            siteData = false,
            dnsCache = true,
            localStorage = true,
            httpAuth = true
        )
        assertEquals(sample, ClearDataSelection.decodeKeys(sample.encodeKeys()))
        assertEquals(ClearDataSelection.NONE, ClearDataSelection.decodeKeys(""))

        val context = ApplicationProvider.getApplicationContext<Application>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        viewModel.navigateToUrl("https://example.com", "Example")
        viewModel.submitSearch("kotlin compose")
        viewModel.setClearDataOnExitSelection(
            ClearDataSelection(
                history = true,
                cache = false,
                downloads = false,
                cookies = false,
                recentSearches = false,
                formData = false,
                siteData = false,
                dnsCache = false,
                localStorage = true,
                httpAuth = false
            )
        )

        val reloadedState = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(reloadedState.clearDataOnExitSelection.history)
        assertTrue(reloadedState.clearDataOnExitSelection.localStorage)
        assertFalse(reloadedState.clearDataOnExitSelection.recentSearches)
        assertFalse(reloadedState.clearDataOnExitSelection.httpAuth)

        viewModel.shutdownAppCompletely()

        assertTrue(viewModel.uiState.value.historyItems.isEmpty())
        assertTrue(viewModel.uiState.value.recentSearches.contains("kotlin compose"))
    }
}
