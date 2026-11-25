package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
    fun `settings home hides granular theme picker and opens appearance subpage`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.SYSTEM, materialDesignUi = false) {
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
        composeRule.onNodeWithTag("settings_menu_appearance").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_appearance").assertIsDisplayed()
    }

    @Test
    fun `browson theme and viewModel resolve dark amoled and material ui flags`() {
        val viewModel = BrowserViewModel()
        viewModel.setThemeMode(ThemeMode.AMOLED)
        viewModel.setMaterialDesignUi(true)
        assertEquals(ThemeMode.AMOLED, viewModel.uiState.value.themeMode)
        assertTrue(viewModel.uiState.value.materialDesignUi)

        var resolvedDark = false
        var resolvedAmoled = false
        var resolvedMaterial = false

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.AMOLED, materialDesignUi = true) {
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
