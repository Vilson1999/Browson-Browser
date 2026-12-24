package com.example

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.UiDesignTier
import com.example.ui.BrowserUiState
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.IncognitoPurpleDark
import com.example.ui.theme.IncognitoPurpleLight
import com.example.ui.theme.LocalAppTheme
import com.example.ui.theme.NormalColorPresets
import com.example.ui.theme.paletteForUiDesignTier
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
class MaterialExpressiveThemeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `materialDesignUi true uses expressive geometry elevation typography while false uses compose only`() {
        var expressiveCardRadius = 0.dp
        var expressiveSearchRadius = 0.dp
        var expressiveBorder = 0.dp
        var expressiveElevation = 0.dp
        var expressiveTiles = false
        var expressiveTitleWeight: FontWeight? = null

        var composeCardRadius = 0.dp
        var composeSearchRadius = 0.dp
        var composeBorder = 0.dp
        var composeElevation = 0.dp
        var composeTiles = true
        var composePrimary = Color.Unspecified
        var composeTitleWeight: FontWeight? = null

        composeRule.setContent {
            BrowsonTheme(
                themeMode = ThemeMode.LIGHT,
                materialDesignUi = true,
                uiDesignTier = UiDesignTier.NORMAL
            ) {
                val t = LocalAppTheme.current
                expressiveCardRadius = t.cardCornerRadius
                expressiveSearchRadius = t.searchBarCornerRadius
                expressiveBorder = t.cardBorderWidthDp
                expressiveElevation = t.cardElevationDp
                expressiveTiles = t.usesExpressiveTiles
                expressiveTitleWeight = MaterialTheme.typography.titleMedium.fontWeight
            }
            BrowsonTheme(
                themeMode = ThemeMode.LIGHT,
                materialDesignUi = false,
                uiDesignTier = UiDesignTier.NORMAL
            ) {
                val t = LocalAppTheme.current
                composeCardRadius = t.cardCornerRadius
                composeSearchRadius = t.searchBarCornerRadius
                composeBorder = t.cardBorderWidthDp
                composeElevation = t.cardElevationDp
                composeTiles = t.usesExpressiveTiles
                composePrimary = t.primary
                composeTitleWeight = MaterialTheme.typography.titleMedium.fontWeight
            }
        }
        composeRule.waitForIdle()

        assertTrue(expressiveTiles)
        assertFalse(composeTiles)
        assertTrue(expressiveCardRadius > composeCardRadius)
        assertTrue(expressiveSearchRadius > composeSearchRadius)
        assertEquals(0.5.dp, expressiveBorder)
        assertEquals(1.dp, composeBorder)
        assertTrue(expressiveElevation > composeElevation)
        assertEquals(0.dp, composeElevation)
        assertEquals(FontWeight.Bold, expressiveTitleWeight)
        assertTrue(composeTitleWeight != FontWeight.Bold)
        assertEquals(paletteForUiDesignTier(UiDesignTier.NORMAL, isDark = false).primary, composePrimary)
    }

    @Test
    fun `materialDesignUi true preserves amoled background and custom primary override`() {
        val customAccent = 0xFFE91E63L
        var resolvedBg = Color.Unspecified
        var resolvedPrimary = Color.Unspecified

        composeRule.setContent {
            BrowsonTheme(
                themeMode = ThemeMode.DARK,
                amoledMode = true,
                materialDesignUi = true,
                customPrimaryHex = customAccent
            ) {
                resolvedBg = LocalAppTheme.current.background
                resolvedPrimary = LocalAppTheme.current.primary
            }
        }
        composeRule.waitForIdle()

        assertEquals(AmoledBackground, resolvedBg)
        assertEquals(Color(customAccent), resolvedPrimary)
    }

    @Test
    fun `appearance settings shows correct subtitle for expressive vs compose only mode`() {
        val materialEnabledState = androidx.compose.runtime.mutableStateOf(false)
        composeRule.setContent {
            val materialEnabled = materialEnabledState.value
            BrowsonTheme(themeMode = ThemeMode.LIGHT, materialDesignUi = materialEnabled) {
                SettingsScreen(
                    uiState = BrowserUiState(materialDesignUi = materialEnabled),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = { materialEnabledState.value = it },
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
                    onToggleAmoledMode = {},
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_ui_and_design"))
        composeRule.onNodeWithTag("settings_menu_ui_and_design").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("switch_material_design_ui"))
        composeRule.onNodeWithText("Jetpack Compose UI, theme & colors only").assertIsDisplayed()
        composeRule.onNodeWithTag("switch_material_design_ui").performClick()
        composeRule.waitForIdle()
        assertTrue(materialEnabledState.value)
        composeRule.onNodeWithText("Material 3 Expressive UI, theme & colors").assertIsDisplayed()
    }

    @Test
    fun `incognito mode switches theme primary to purple and restores normal color when exiting incognito`() {
        val isIncognitoState = androidx.compose.runtime.mutableStateOf(false)
        val normalAccentHex = 0xFFDC2626L
        var observedPrimary = Color.Unspecified
        var observedDarkIncognitoPrimary = Color.Unspecified
        var observedExpressiveIncognitoPrimary = Color.Unspecified

        composeRule.setContent {
            BrowsonTheme(
                themeMode = ThemeMode.LIGHT,
                materialDesignUi = false,
                customPrimaryHex = normalAccentHex,
                isIncognito = isIncognitoState.value
            ) {
                observedPrimary = LocalAppTheme.current.primary
            }
            BrowsonTheme(
                themeMode = ThemeMode.DARK,
                materialDesignUi = false,
                customPrimaryHex = normalAccentHex,
                isIncognito = true
            ) {
                observedDarkIncognitoPrimary = LocalAppTheme.current.primary
            }
            BrowsonTheme(
                themeMode = ThemeMode.LIGHT,
                materialDesignUi = true,
                customPrimaryHex = normalAccentHex,
                isIncognito = true
            ) {
                observedExpressiveIncognitoPrimary = LocalAppTheme.current.primary
            }
        }

        composeRule.waitForIdle()
        assertEquals(Color(normalAccentHex), observedPrimary)
        assertEquals(IncognitoPurpleDark, observedDarkIncognitoPrimary)
        assertEquals(IncognitoPurpleLight, observedExpressiveIncognitoPrimary)

        isIncognitoState.value = true
        composeRule.waitForIdle()
        assertEquals(IncognitoPurpleLight, observedPrimary)

        isIncognitoState.value = false
        composeRule.waitForIdle()
        assertEquals(Color(normalAccentHex), observedPrimary)
    }

    @Test
    fun `appearance solid colors and ui design tiers are all distinct`() {
        assertEquals(NormalColorPresets.size, NormalColorPresets.map { it.colorHex }.toSet().size)
        assertEquals(NormalColorPresets.size, NormalColorPresets.map { it.id }.toSet().size)
        assertEquals(NormalColorPresets.size, NormalColorPresets.map { it.name.split(" ").first() }.toSet().size)

        val tierPrimaries = UiDesignTier.entries.map { paletteForUiDesignTier(it, isDark = false).primary }
        assertEquals(UiDesignTier.entries.size, tierPrimaries.toSet().size)
        assertFalse(IncognitoPurpleLight in tierPrimaries)
    }
}
