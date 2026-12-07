package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import android.webkit.WebView
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SkeletonZoomAndYouTubeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `browser screen does not render any skeleton loading overlay on initial open`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                BrowserScreen(
                    url = "https://m.youtube.com/watch?v=test",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("webview_loading_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("skeleton_webpage_layout").assertDoesNotExist()
        composeRule.onNodeWithText("Loading...", substring = true).assertDoesNotExist()
    }

    @Test
    fun `viewmodel zoom in out reset and pinch toggle persist cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)
        assertEquals(100, viewModel.uiState.value.webZoomPercent)
        assertTrue(viewModel.uiState.value.pinchToZoomEnabled)

        viewModel.zoomInWebPage()
        assertEquals(110, viewModel.uiState.value.webZoomPercent)

        viewModel.zoomInWebPage()
        assertEquals(120, viewModel.uiState.value.webZoomPercent)

        viewModel.zoomOutWebPage()
        assertEquals(110, viewModel.uiState.value.webZoomPercent)

        viewModel.setPinchToZoomEnabled(false)
        assertFalse(viewModel.uiState.value.pinchToZoomEnabled)

        viewModel.saveAllStateOnExit()
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(110, restored.webZoomPercent)
        assertFalse(restored.pinchToZoomEnabled)

        viewModel.resetWebZoom()
        assertEquals(100, viewModel.uiState.value.webZoomPercent)
    }

    @Test
    fun `settings webpage zoom menu adjusts zoom and pinch to zoom`() {
        var currentZoom by mutableIntStateOf(100)
        var pinchEnabled = true

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        webZoomPercent = currentZoom,
                        pinchToZoomEnabled = pinchEnabled
                    ),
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
                    onWebZoomChange = { currentZoom = it },
                    onTogglePinchToZoom = { pinchEnabled = it },
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_webpage_zoom"))
        composeRule.onNodeWithTag("settings_menu_webpage_zoom").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_webpage_zoom").assertIsDisplayed()

        composeRule.onNodeWithTag("settings_zoom_in_btn").performClick()
        assertEquals(110, currentZoom)

        composeRule.onNodeWithTag("settings_zoom_out_btn").performClick()
        assertEquals(100, currentZoom)

        composeRule.onNodeWithTag("settings_zoom_chip_150").performClick()
        assertEquals(150, currentZoom)

        composeRule.onNodeWithTag("settings_zoom_reset_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(100, currentZoom)

        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_pinch_to_zoom"))
        composeRule.onNodeWithTag("toggle_pinch_to_zoom").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(pinchEnabled)
    }

    @Test
    fun `search query loads directly into webview without skeleton search overlay`() {
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://www.google.com/search?q=sarkari+result",
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("webview_loading_overlay").assertDoesNotExist()
        composeRule.onNodeWithTag("skeleton_search_layout").assertDoesNotExist()
        composeRule.onNodeWithTag("system_webview_engine").assertIsDisplayed()
    }

    @Test
    fun `browser zoom bar opens from menu and updates zoom percentage`() {
        var zoom by mutableIntStateOf(100)
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                BrowserScreen(
                    url = "https://example.com",
                    webZoomPercent = zoom,
                    onWebZoomChange = { zoom = it },
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("browser_more_options_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("menu_option_zoom").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_zoom_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("browser_zoom_in_btn").performClick()
        assertEquals(110, zoom)
        composeRule.onNodeWithTag("browser_zoom_out_btn").performClick()
        assertEquals(100, zoom)
    }

    @Test
    fun `youtube script enforces sound, hides mute button, keeps related layout intact, and renders search results as grid`() {
        assertTrue(SystemWebViewEngine.isYouTubeHost("https://m.youtube.com/watch?v=123"))
        assertTrue(SystemWebViewEngine.isYouTubeHost("https://www.youtube.com/watch?v=123"))
        assertTrue(SystemWebViewEngine.isYouTubeHost("https://youtu.be/abc"))
        assertFalse(SystemWebViewEngine.isYouTubeHost("https://example.com"))

        val cleanUa = SystemWebViewEngine.sanitizeMobileUserAgent(
            "Mozilla/5.0 (Linux; Android 16; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
        )
        assertFalse(cleanUa.contains("; wv"))
        assertFalse(cleanUa.contains("Version/4.0"))
        assertTrue(cleanUa.contains("Chrome/131.0.0.0 Mobile Safari/537.36"))

        val ytJs = SystemWebViewEngine.buildYouTubeLayoutFixJs()
        assertTrue(ytJs.contains("browson-yt-watch"))
        assertTrue(ytJs.contains("aspect-ratio: 16 / 9"))
        assertTrue(ytJs.contains("object-fit: contain"))
        assertTrue(ytJs.contains("related-items"))
        assertTrue(ytJs.contains("ytp-unmute"))
        assertTrue(ytJs.contains("enforceYouTubeSound"))
        assertTrue(ytJs.contains("unMute"))
        assertTrue(ytJs.contains("browson-yt-results"))
        assertTrue(ytJs.contains("display: grid !important"))
        assertTrue(ytJs.contains("grid-template-columns: repeat(2, minmax(0, 1fr)) !important"))
        assertTrue(ytJs.contains("flex-direction: column !important"))
        assertFalse(ytJs.contains("width: 60% !important"))
        assertFalse(ytJs.contains("html.browson-yt-watch ytm-watch-next-secondary-results-renderer .yt-core-image"))

        val zoomJs = SystemWebViewEngine.buildWebZoomJs(130, forceEnablePinchZoom = true)
        assertTrue(zoomJs.contains("130%"))
        assertTrue(zoomJs.contains("user-scalable=yes"))
    }

    @Test
    fun `switching tabs or opening menus keeps tab navId unchanged and WebView pool alive`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        viewModel.navigateToUrl("https://m.youtube.com/watch?v=abc", "YouTube")
        val tab1Id = viewModel.uiState.value.activeTabId
        val tab1NavAfterLoad = viewModel.uiState.value.tabs.first { it.id == tab1Id }.navId
        assertTrue(tab1NavAfterLoad > 0L)
        assertEquals(tab1NavAfterLoad, viewModel.uiState.value.activeTabNavId)

        viewModel.addNewTab(false)
        val tab2Id = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://en.wikipedia.org", "Wikipedia")
        val tab2NavAfterLoad = viewModel.uiState.value.tabs.first { it.id == tab2Id }.navId
        assertTrue(tab2NavAfterLoad > tab1NavAfterLoad)

        // Switching tabs & opening/closing settings/menus must not bump navId
        viewModel.selectTab(tab1Id)
        assertEquals(tab1NavAfterLoad, viewModel.uiState.value.activeTabNavId)

        viewModel.openSettingsScreen()
        viewModel.closeSettingsScreen()
        assertEquals(tab1NavAfterLoad, viewModel.uiState.value.activeTabNavId)

        viewModel.openMenuSheet()
        viewModel.closeMenuSheet()
        assertEquals(tab1NavAfterLoad, viewModel.uiState.value.activeTabNavId)

        viewModel.selectTab(tab2Id)
        assertEquals(tab2NavAfterLoad, viewModel.uiState.value.activeTabNavId)

        // WebViewPool keeps live sessions across switches and destroys only removed tabs
        val pool = TabWebViewPool()
        val s1 = pool.getOrCreate(tab1Id) { WebView(context) }
        val s2 = pool.getOrCreate(tab2Id) { WebView(context) }
        assertSame(s1, pool.get(tab1Id))
        assertSame(s2, pool.get(tab2Id))

        pool.pauseOthers(tab1Id)
        assertNotNull(pool.get(tab1Id))
        assertNotNull(pool.get(tab2Id))

        pool.retainOnlyTabs(setOf(tab1Id))
        assertSame(s1, pool.get(tab1Id))
        assertNull(pool.get(tab2Id))

        pool.destroyAll()
        assertNull(pool.get(tab1Id))
    }
}
