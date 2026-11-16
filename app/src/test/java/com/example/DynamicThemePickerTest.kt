package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.ui.BrowserScreen
import com.example.ui.BrowserViewModel
import com.example.ui.HomeScreen
import com.example.ui.SettingsMenuPage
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
    fun `theme picker is removed from settings home and works with dynamic icons inside appearance`() {
        var selectedMode by mutableStateOf(ThemeMode.SYSTEM)
        var dynamicColors by mutableStateOf(true)
        var dynamicIcons by mutableStateOf(true)

        composeRule.setContent {
            BrowsonTheme(
                themeMode = selectedMode,
                useDynamicColors = dynamicColors,
                useDynamicIcons = dynamicIcons
            ) {
                SettingsScreen(
                    themeMode = selectedMode,
                    onThemeModeChange = { selectedMode = it },
                    useDynamicColors = dynamicColors,
                    onToggleDynamicColors = { dynamicColors = it },
                    useDynamicIcons = dynamicIcons,
                    onToggleDynamicIcons = { dynamicIcons = it },
                    onBack = {}
                )
            }
        }

        // Theme menu must NOT be duplicated on Settings Home
        composeRule.onNodeWithTag("dynamic_theme_picker_card").assertDoesNotExist()
        composeRule.onNodeWithTag("material_dynamic_icons_card").assertDoesNotExist()

        // Open Appearance settings
        composeRule.onNodeWithTag("settings_menu_appearance").performClick()
        composeRule.waitForIdle()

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

        // Material Dynamic Icons toggle inside Appearance settings
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("material_dynamic_icons_card"))
        composeRule.onNodeWithTag("material_dynamic_icons_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("dynamic_icons_switch"))
        composeRule.onNodeWithTag("dynamic_icons_switch").performClick()
        assertFalse(dynamicIcons)
    }

    @Test
    fun `viewModel persists and restores themeMode, dynamic colors, and dynamic icons preference`() {
        val vm1 = BrowserViewModel()
        vm1.initThemePreferences(context)
        vm1.setThemeMode(ThemeMode.DARK)
        vm1.setUseDynamicColors(false)
        vm1.setUseDynamicIcons(false)

        val vm2 = BrowserViewModel()
        vm2.initThemePreferences(context)
        assertEquals(ThemeMode.DARK, vm2.uiState.value.themeMode)
        assertFalse(vm2.uiState.value.useDynamicColors)
        assertFalse(vm2.uiState.value.useDynamicIcons)

        vm2.setThemeMode(ThemeMode.LIGHT)
        vm2.setUseDynamicColors(true)
        vm2.setUseDynamicIcons(true)

        val vm3 = BrowserViewModel()
        vm3.initThemePreferences(context)
        assertEquals(ThemeMode.LIGHT, vm3.uiState.value.themeMode)
        assertTrue(vm3.uiState.value.useDynamicColors)
        assertTrue(vm3.uiState.value.useDynamicIcons)
    }

    @Test
    fun `browson theme resolves light dark, dynamic colors, and dynamic icons flags properly`() {
        var resolvedIsDark = false
        var resolvedDynamic = false
        var resolvedDynamicIcons = false

        composeRule.setContent {
            BrowsonTheme(
                themeMode = ThemeMode.DARK,
                useDynamicColors = true,
                useDynamicIcons = true
            ) {
                resolvedIsDark = LocalAppTheme.current.isDark
                resolvedDynamic = LocalAppTheme.current.useDynamicColors
                resolvedDynamicIcons = LocalAppTheme.current.useDynamicIcons
            }
        }

        composeRule.waitForIdle()
        assertTrue(resolvedIsDark)
        assertTrue(resolvedDynamic)
        assertTrue(resolvedDynamicIcons)
    }

    @Test
    fun `about screen triggers direct ARMv8 and ARMv7 APK download links`() {
        var downloadedUrl = ""
        var downloadedFile = ""

        composeRule.setContent {
            BrowsonTheme {
                SettingsScreen(
                    themeMode = ThemeMode.SYSTEM,
                    onThemeModeChange = {},
                    onBack = {},
                    initialSubPage = SettingsMenuPage.DEVELOPER_ABOUT,
                    onDownloadDirectApk = { url, file ->
                        downloadedUrl = url
                        downloadedFile = file
                    }
                )
            }
        }

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("apk_download_card"))
        composeRule.onNodeWithTag("apk_download_card").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("apk_download_armv8_button"))
        composeRule.onNodeWithTag("apk_download_armv8_button").performClick()
        assertTrue(downloadedUrl.endsWith("/Browson-armv8-arm64-v8a-release.apk"))
        assertEquals("Browson-armv8-arm64-v8a-release.apk", downloadedFile)

        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("apk_download_armv7_button"))
        composeRule.onNodeWithTag("apk_download_armv7_button").performClick()
        assertTrue(downloadedUrl.endsWith("/Browson-armv7-armeabi-v7a-release.apk"))
        assertEquals("Browson-armv7-armeabi-v7a-release.apk", downloadedFile)
    }

    @Test
    fun `browser address bar has zero extra gap below notification bar inset`() {
        var hostTopPx = -1f

        composeRule.setContent {
            val statusBarPadding = PaddingValues(top = 32.dp)
            hostTopPx = with(LocalDensity.current) { 32.dp.toPx() }
            BrowsonTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(statusBarPadding)
                        .consumeWindowInsets(statusBarPadding)
                ) {
                    BrowserScreen(
                        url = "https://example.com",
                        onUrlChange = {},
                        onClose = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val barBounds = composeRule.onNodeWithTag("classic_top_address_bar").fetchSemanticsNode().boundsInRoot
        val inputBounds = composeRule.onNodeWithTag("browser_address_input").fetchSemanticsNode().boundsInRoot
        assertEquals(hostTopPx, barBounds.top, 1.5f)
        assertEquals(hostTopPx, inputBounds.top, 1.5f)
    }

    @Test
    fun `home address bar has zero extra gap below notification bar inset`() {
        var hostTopPx = -1f

        composeRule.setContent {
            val statusBarPadding = PaddingValues(top = 32.dp)
            hostTopPx = with(LocalDensity.current) { 32.dp.toPx() }
            BrowsonTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(statusBarPadding)
                        .consumeWindowInsets(statusBarPadding)
                ) {
                    HomeScreen(
                        searchQuery = "",
                        speedDials = emptyList(),
                        bookmarks = emptyList(),
                        onSearchQueryChange = {},
                        onSearchSubmit = {},
                        onSpeedDialClick = {},
                        onAddSpeedDialClick = {},
                        onEditSpeedDial = {},
                        onRemoveSpeedDial = {},
                        onBookmarkClick = {},
                        onAddBookmarkClick = {},
                        onEditBookmark = {},
                        onDeleteBookmark = {},
                        onRemoveBookmark = {},
                        applyStatusBarPadding = false
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val homeBarBounds = composeRule.onNodeWithTag("home_top_address_bar").fetchSemanticsNode().boundsInRoot
        assertEquals(hostTopPx, homeBarBounds.top, 1.5f)
    }
}
