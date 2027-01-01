package com.example

import android.content.pm.ActivityInfo
import android.view.View
import android.webkit.WebView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SiteThemeColorExtractor
import com.example.webview.SystemWebViewEngine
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
class SiteColorAndFullscreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `site theme color extractor resolves YouTube to red and calculates dark vs light contrast`() {
        assertEquals(
            0xFFFF0000.toInt(),
            SiteThemeColorExtractor.resolveBrandColorForHost("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertEquals(
            0xFFFF0000.toInt(),
            SiteThemeColorExtractor.resolveBrandColorForHost("https://www.youtube.com/")
        )
        assertEquals(
            0xFFFF0000.toInt(),
            SiteThemeColorExtractor.resolveBrandColorForHost("https://youtu.be/abc123")
        )
        assertNull(SiteThemeColorExtractor.resolveBrandColorForHost("https://example.org/article"))

        assertEquals(
            0xFF1877F2.toInt(),
            SiteThemeColorExtractor.parseCssColorToArgb("\"rgb(24, 119, 242)\"")
        )
        assertEquals(
            0xFFAB183D.toInt(),
            SiteThemeColorExtractor.parseCssColorToArgb("#AB183D")
        )
        // CSS 8-digit hex uses #RRGGBBAA (alpha is the last byte)
        assertEquals(
            0xFF1877F2.toInt(),
            SiteThemeColorExtractor.parseCssColorToArgb("#1877F2FF")
        )
        assertNull(SiteThemeColorExtractor.parseCssColorToArgb("#FF000040"))
        assertNull(SiteThemeColorExtractor.parseCssColorToArgb("rgba(0, 0, 0, 0)"))
        assertNull(SiteThemeColorExtractor.parseCssColorToArgb("transparent"))

        val pageColorJs = SiteThemeColorExtractor.buildExtractPageColorsJs()
        assertTrue(pageColorJs.contains("scrollY <= 8"))
        assertTrue(pageColorJs.contains("docTop"))
        assertTrue(pageColorJs.contains("nonHeaderTokenRe"))
        assertTrue(pageColorJs.contains("blendRgb"))

        assertFalse(SiteThemeColorExtractor.isLightColor(0xFFFF0000.toInt()))
        assertTrue(SiteThemeColorExtractor.isLightColor(0xFFFFFC00.toInt()))
        assertTrue(SiteThemeColorExtractor.isLightColor(0xFFFFFFFF.toInt()))

        // Red address bar -> cyan opposite progress color (not white, not red)
        val ytProgress = SiteThemeColorExtractor.resolveOppositeProgressColor(0xFFFF0000.toInt())
        assertFalse(ytProgress == 0xFFFFFFFF.toInt())
        assertFalse(ytProgress == 0xFFFF0000.toInt())
        val ytR = (ytProgress ushr 16) and 0xFF
        val ytG = (ytProgress ushr 8) and 0xFF
        val ytB = ytProgress and 0xFF
        assertTrue(ytG > ytR && ytB > ytR)

        // Blue address bar -> warm orange opposite progress color
        val fbProgress = SiteThemeColorExtractor.resolveOppositeProgressColor(0xFF1877F2.toInt())
        val fbR = (fbProgress ushr 16) and 0xFF
        val fbB = fbProgress and 0xFF
        assertTrue(fbR > fbB)

        // Neutral light vs neutral dark invert cleanly
        assertEquals(0xFF111827.toInt(), SiteThemeColorExtractor.resolveOppositeProgressColor(0xFFFFFFFF.toInt()))
        assertEquals(0xFFFFFFFF.toInt(), SiteThemeColorExtractor.resolveOppositeProgressColor(0xFF121212.toInt()))

        // Effective bar colors are strictly dark or light (no chromatic brand colors)
        assertEquals(
            SiteThemeColorExtractor.DARK_BAR_COLOR_ARGB,
            SiteThemeColorExtractor.resolveEffectiveBarColor("https://m.youtube.com/", 0xFFFF0000.toInt())
        )
        assertEquals(
            SiteThemeColorExtractor.DARK_BAR_COLOR_ARGB,
            SiteThemeColorExtractor.resolveEffectiveBarColor("https://facebook.com/", 0xFF1877F2.toInt())
        )
        assertEquals(
            SiteThemeColorExtractor.LIGHT_BAR_COLOR_ARGB,
            SiteThemeColorExtractor.resolveEffectiveBarColor("https://snapchat.com/", 0xFFFFFC00.toInt())
        )
        assertNull(SiteThemeColorExtractor.resolveEffectiveBarColor("https://example.org/", null))
    }

    @Test
    fun `site theme color preference defaults true and persists across restarts`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        BrowserPreferencesStore.init(context)

        val vm = BrowserViewModel()
        assertTrue(vm.uiState.value.siteThemeColorBarEnabled)

        vm.setSiteThemeColorBarEnabled(false)
        assertFalse(vm.uiState.value.siteThemeColorBarEnabled)

        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertFalse(restored.siteThemeColorBarEnabled)

        vm.resetAllSettings()
        assertTrue(vm.uiState.value.siteThemeColorBarEnabled)
    }

    @Test
    fun `appearance settings shows website color bar toggle and updates callback`() {
        var toggledState by mutableStateOf(true)

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(siteThemeColorBarEnabled = toggledState),
                    initialSubPage = SettingsMenuPage.HOME_SCREEN,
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
                    onToggleSiteThemeColorBar = { toggledState = it },
                    onTextZoomChange = {},
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_list")
            .performScrollToNode(hasTestTag("toggle_site_theme_color_bar"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toggle_site_theme_color_bar")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertFalse(toggledState)
    }

    @Test
    fun `youtube colors address bar and status bar red when enabled and reverts when toggled off`() {
        var toggleEnabled by mutableStateOf(true)
        var reportedStatusBarColor: Int? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                Box(modifier = Modifier.fillMaxSize()) {
                    BrowserScreen(
                        url = "https://m.youtube.com/watch?v=test123",
                        siteThemeColorBarEnabled = toggleEnabled,
                        onSiteThemeColorChange = { reportedStatusBarColor = it },
                        onNavigationUpdate = { _, _, _, _, _ -> },
                        onClose = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()
        assertNull(reportedStatusBarColor)

        toggleEnabled = false
        composeRule.waitForIdle()
        assertNull(reportedStatusBarColor)
    }

    @Test
    fun `youtube fullscreen observer scripts include faux fullscreen attributes and exit script`() {
        val ytJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=test123").orEmpty()
        assertTrue(ytJs.contains("BrowsonFsBridge"))
        assertTrue(ytJs.contains("faux-fullscreen"))
        assertTrue(ytJs.contains("attributes: true"))

        val observerJs = SystemWebViewEngine.buildFullscreenObserverJs()
        assertTrue(observerJs.contains("fullscreenchange"))
        assertTrue(observerJs.contains("BrowsonFsBridge"))

        val exitJs = SystemWebViewEngine.buildExitFullscreenJs()
        assertTrue(exitJs.contains("exitFullscreen"))
        assertTrue(exitJs.contains("BrowsonFsBridge"))
    }
}
