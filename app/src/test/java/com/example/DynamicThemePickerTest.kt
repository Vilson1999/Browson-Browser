package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DynamicThemePickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `settings home hides granular theme picker and opens appearance subpage without ui background or amoled theme chip`() {
        var amoledEnabled = false
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, amoledMode = amoledEnabled, materialDesignUi = false) {
                SettingsScreen(
                    uiState = BrowserUiState(themeMode = ThemeMode.DARK, amoledMode = amoledEnabled),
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
                    onToggleAmoledMode = { amoledEnabled = it },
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
        composeRule.onNodeWithTag("settings_menu_appearance").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_appearance").assertIsDisplayed()
        composeRule.onNodeWithText("UI Background").assertDoesNotExist()
        composeRule.onNodeWithText("AMOLED").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_amoled_mode"))
        composeRule.onNodeWithTag("toggle_amoled_mode").assertIsDisplayed().performClick()
        assertTrue(amoledEnabled)
    }

    @Test
    fun `browson theme and viewModel resolve dark amoled and material ui flags`() {
        val viewModel = BrowserViewModel()
        viewModel.setThemeMode(ThemeMode.DARK)
        viewModel.setAmoledMode(true)
        viewModel.setMaterialDesignUi(true)
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)
        assertTrue(viewModel.uiState.value.amoledMode)
        assertTrue(viewModel.uiState.value.materialDesignUi)

        var resolvedDark = false
        var resolvedAmoled = false
        var resolvedMaterial = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK, amoledMode = true, materialDesignUi = true) {
                resolvedDark = LocalAppTheme.current.isDark
                resolvedAmoled = LocalAppTheme.current.isAmoled
                resolvedMaterial = LocalAppTheme.current.isMaterialDesignUi
            }
        }

        composeRule.waitForIdle()
        assertTrue(resolvedDark)
        assertTrue(resolvedAmoled)
        assertTrue(resolvedMaterial)
    }
}
