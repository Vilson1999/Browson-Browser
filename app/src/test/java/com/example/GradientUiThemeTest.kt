package com.example

import android.app.Application
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.core.graphics.ColorUtils
import com.example.data.BrowserPreferencesStore
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.UiGradientPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class GradientUiThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `all 20 gradient presets provide distinct readable light and dark variants`() {
        assertEquals(20, UiGradientPresets.size)
        assertEquals(20, UiGradientPresets.map { it.id }.toSet().size)
        assertEquals(20, UiGradientPresets.map { it.name }.toSet().size)
        assertEquals(20, UiGradientPresets.map { it.colors }.toSet().size)
        UiGradientPresets.forEach { preset ->
            assertTrue("${preset.id} must have >=2 light stops", preset.lightColors.size >= 2)
            assertTrue("${preset.id} must have >=2 dark stops", preset.darkColors.size >= 2)
            preset.lightColors.forEach { color ->
                val lum = ColorUtils.calculateLuminance(color.toArgb())
                assertTrue("${preset.id} light stop must be bright enough for dark text (lum=$lum)", lum > 0.65)
            }
            preset.darkColors.forEach { color ->
                val lum = ColorUtils.calculateLuminance(color.toArgb())
                assertTrue("${preset.id} dark stop must be dark enough for light text (lum=$lum)", lum < 0.08)
            }
        }
    }

    @Test
    fun `selecting wallpaper automatically matches closest gradient and solid color`() {
        val context = RuntimeEnvironment.getApplication()
        BrowserPreferencesStore.init(context)
        val vm = BrowserViewModel()

        val aurora = com.example.data.HomeWallpaperStore.findBuiltIn("builtin_gradient_aurora")!!
        vm.selectHomeWallpaper(aurora.id)
        assertTrue(vm.uiState.value.uiGradientEnabled)
        assertEquals(
            com.example.ui.theme.findClosestGradientPreset(aurora.dominantColorHex).id,
            vm.uiState.value.uiGradientId
        )
        assertEquals(
            com.example.ui.theme.findClosestNormalColorPreset(aurora.dominantColorHex).colorHex,
            vm.uiState.value.customPrimaryHex
        )

        val crimson = com.example.data.HomeWallpaperStore.findBuiltIn("builtin_gradient_crimson")!!
        vm.selectHomeWallpaper(crimson.id)
        assertEquals(
            com.example.ui.theme.findClosestGradientPreset(crimson.dominantColorHex).id,
            vm.uiState.value.uiGradientId
        )
        assertEquals(
            com.example.ui.theme.findClosestNormalColorPreset(crimson.dominantColorHex).colorHex,
            vm.uiState.value.customPrimaryHex
        )
    }

    @Test
    fun `gradient theme switches between light and dark stops for same preset id and respects incognito`() {
        val preset = UiGradientPresets[1] // ocean_breeze
        var lightResolved = emptyList<androidx.compose.ui.graphics.Color>()
        var darkResolved = emptyList<androidx.compose.ui.graphics.Color>()
        var incognitoHasGradient = true

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT, uiGradientId = preset.id) {
                lightResolved = LocalAppTheme.current.explicitUiGradientColors.orEmpty()
            }
            BrowsonTheme(themeMode = ThemeMode.DARK, uiGradientId = preset.id) {
                darkResolved = LocalAppTheme.current.explicitUiGradientColors.orEmpty()
            }
            BrowsonTheme(themeMode = ThemeMode.DARK, uiGradientId = preset.id, isIncognito = true) {
                incognitoHasGradient = LocalAppTheme.current.hasExplicitUiGradient
            }
        }
        composeRule.waitForIdle()

        assertEquals(preset.lightColors, lightResolved)
        assertEquals(preset.darkColors, darkResolved)
        assertFalse(incognitoHasGradient)
    }

    @Test
    fun `viewmodel toggle and selection persist via preferences store`() {
        val context = RuntimeEnvironment.getApplication()
        BrowserPreferencesStore.init(context)
        val vm = BrowserViewModel()

        assertFalse(vm.uiState.value.uiGradientEnabled)
        vm.setUiGradientEnabled(true)
        assertTrue(vm.uiState.value.uiGradientEnabled)
        assertNotNull(vm.uiState.value.uiGradientId)

        vm.setUiGradient("cosmic_violet")
        assertTrue(vm.uiState.value.uiGradientEnabled)
        assertEquals("cosmic_violet", vm.uiState.value.uiGradientId)

        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(restored.uiGradientEnabled)
        assertEquals("cosmic_violet", restored.uiGradientId)

        vm.setUiGradientEnabled(false)
        assertFalse(vm.uiState.value.uiGradientEnabled)
        assertEquals("cosmic_violet", vm.uiState.value.uiGradientId)

        vm.resetAllSettings()
        assertFalse(vm.uiState.value.uiGradientEnabled)
        assertNull(vm.uiState.value.uiGradientId)
    }

    @Test
    fun `ui and design settings displays gradient toggle and all 20 presets`() {
        var toggled: Boolean? = null
        var selectedId: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(uiGradientEnabled = false, uiGradientId = null),
                    initialSubPage = SettingsMenuPage.UI_AND_DESIGN,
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
                    onToggleUiGradient = { toggled = it },
                    onSelectUiGradient = { selectedId = it },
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

        val listNode = composeRule.onNodeWithTag("settings_subpage_list")
        listNode.performScrollToNode(hasTestTag("toggle_gradient_ui"))
        composeRule.onNodeWithTag("toggle_gradient_ui").assertIsDisplayed().performClick()
        assertEquals(true, toggled)

        listNode.performScrollToNode(hasTestTag("gradient_ui_grid"))
        UiGradientPresets.forEach { preset ->
            composeRule.onNodeWithTag("gradient_preset_${preset.id}").assertExists()
        }
        listNode.performScrollToNode(hasTestTag("gradient_preset_aurora_sky"))
        composeRule.onNodeWithTag("gradient_preset_aurora_sky").performClick()
        assertEquals("aurora_sky", selectedId)
    }
}
