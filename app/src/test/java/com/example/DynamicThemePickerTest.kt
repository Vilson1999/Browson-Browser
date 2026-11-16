package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.ui.theme.LocalAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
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

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("browson_theme_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `settings menu dynamic theme picker toggles between system default light and dark`() {
        var selectedMode by mutableStateOf(ThemeMode.SYSTEM)
        var dynamicColors by mutableStateOf(true)

        composeRule.setContent {
            BrowsonTheme(
                themeMode = selectedMode,
                useDynamicColors = dynamicColors
            ) {
                SettingsScreen(
                    themeMode = selectedMode,
                    onThemeModeChange = { selectedMode = it },
                    useDynamicColors = dynamicColors,
                    onToggleDynamicColors = { dynamicColors = it },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("dynamic_theme_picker_card").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_option_system").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_option_light").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_option_dark").assertIsDisplayed()
        composeRule.onNodeWithTag("dynamic_color_switch").assertIsDisplayed()

        composeRule.onNodeWithTag("theme_option_light").performClick()
        assertEquals(ThemeMode.LIGHT, selectedMode)
        composeRule.onNodeWithTag("theme_status_badge").assertTextEquals("Light Mode")

        composeRule.onNodeWithTag("theme_option_dark").performClick()
        assertEquals(ThemeMode.DARK, selectedMode)
        composeRule.onNodeWithTag("theme_status_badge").assertTextEquals("Dark Mode")

        composeRule.onNodeWithTag("theme_option_system").performClick()
        assertEquals(ThemeMode.SYSTEM, selectedMode)

        composeRule.onNodeWithTag("dynamic_color_switch").performClick()
        assertFalse(dynamicColors)
    }

    @Test
    fun `viewModel persists and restores themeMode and dynamic color preference`() {
        val vm1 = BrowserViewModel()
        vm1.initThemePreferences(context)
        vm1.setThemeMode(ThemeMode.DARK)
        vm1.setUseDynamicColors(false)

        val vm2 = BrowserViewModel()
        vm2.initThemePreferences(context)
        assertEquals(ThemeMode.DARK, vm2.uiState.value.themeMode)
        assertFalse(vm2.uiState.value.useDynamicColors)

        vm2.setThemeMode(ThemeMode.LIGHT)
        vm2.setUseDynamicColors(true)

        val vm3 = BrowserViewModel()
        vm3.initThemePreferences(context)
        assertEquals(ThemeMode.LIGHT, vm3.uiState.value.themeMode)
        assertTrue(vm3.uiState.value.useDynamicColors)
    }

    @Test
    fun `browson theme resolves light dark and dynamic flags properly`() {
        var resolvedIsDark = false
        var resolvedDynamic = false

        composeRule.setContent {
            BrowsonTheme(
                themeMode = ThemeMode.DARK,
                useDynamicColors = true
            ) {
                resolvedIsDark = LocalAppTheme.current.isDark
                resolvedDynamic = LocalAppTheme.current.useDynamicColors
            }
        }

        composeRule.waitForIdle()
        assertTrue(resolvedIsDark)
        assertTrue(resolvedDynamic)
    }
}
