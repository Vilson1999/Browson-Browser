package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.model.BrowserTab
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.view.Gravity
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.example.media.WebMediaSessionController
import com.example.ui.components.TabsBottomSheet
import com.example.ui.components.WebpageLongPressSheet
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import com.example.webview.WebLongPressTarget
import com.example.webview.WebMediaKind
import com.example.webview.WebViewRuntimeConfig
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
import org.robolectric.Shadows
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
        assertEquals(105, viewModel.uiState.value.webZoomPercent)

        viewModel.zoomInWebPage()
        assertEquals(110, viewModel.uiState.value.webZoomPercent)

        viewModel.zoomOutWebPage()
        assertEquals(105, viewModel.uiState.value.webZoomPercent)

        viewModel.setWebZoomPercent(60)
        assertEquals(70, viewModel.uiState.value.webZoomPercent)
        viewModel.setWebZoomPercent(200)
        assertEquals(150, viewModel.uiState.value.webZoomPercent)
        viewModel.setTextZoomPercent(55)
        assertEquals(70, viewModel.uiState.value.textZoomPercent)
        viewModel.setTextZoomPercent(190)
        assertEquals(150, viewModel.uiState.value.textZoomPercent)

        viewModel.setWebZoomPercent(105)
        viewModel.setPinchToZoomEnabled(false)
        assertFalse(viewModel.uiState.value.pinchToZoomEnabled)

        viewModel.saveAllStateOnExit()
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertEquals(105, restored.webZoomPercent)
        assertEquals(150, restored.textZoomPercent)
        assertFalse(restored.pinchToZoomEnabled)

        viewModel.resetWebZoom()
        assertEquals(100, viewModel.uiState.value.webZoomPercent)
    }

    @Test
    fun `settings webpage zoom menu adjusts zoom via slider without numbers and toggles pinch zoom`() {
        var currentZoom by mutableIntStateOf(100)
        var currentTextZoom by mutableIntStateOf(100)
        var pinchEnabled = true

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(
                        webZoomPercent = currentZoom,
                        textZoomPercent = currentTextZoom,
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
                    onResetColor = {},
                    onToggleDesktopMode = {},
                    onToggleJavaScript = {},
                    onToggleBlockThirdPartyCookies = {},
                    onToggleAdBlock = {},
                    onDnsProviderChange = {},
                    onToggleSafeBrowsing = {},
                    onToggleHttpsOnly = {},
                    onToggleForceDarkWeb = {},
                    onTextZoomChange = { currentTextZoom = it },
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

        // Both bars display 70% on left and 150% on right below the bar, plus active percent above toggle
        composeRule.onNodeWithTag("settings_zoom_min_label").assertIsDisplayed().assertTextEquals("70%")
        composeRule.onNodeWithTag("settings_zoom_max_label").assertIsDisplayed().assertTextEquals("150%")
        composeRule.onNodeWithTag("settings_zoom_percent_label").assertIsDisplayed().assertTextEquals("100%")

        // Webpage zoom slider adjusts zoom and updates percent badge above toggle (90%, 110%, etc.)
        composeRule.onNodeWithTag("settings_zoom_slider")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(90f) }
        composeRule.waitForIdle()
        assertEquals(90, currentZoom)
        composeRule.onNodeWithTag("settings_zoom_percent_label").assertIsDisplayed().assertTextEquals("90%")

        composeRule.onNodeWithTag("settings_zoom_slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(110f) }
        composeRule.waitForIdle()
        assertEquals(110, currentZoom)
        composeRule.onNodeWithTag("settings_zoom_percent_label").assertIsDisplayed().assertTextEquals("110%")

        composeRule.onNodeWithTag("settings_zoom_reset_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(100, currentZoom)
        composeRule.onNodeWithTag("settings_zoom_percent_label").assertIsDisplayed().assertTextEquals("100%")

        // Text-only scaling slider adjusts text zoom cleanly with 70%/150% bounds and active percent above toggle
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("settings_text_zoom_max_label"))
        composeRule.onNodeWithTag("settings_text_zoom_min_label").assertIsDisplayed().assertTextEquals("70%")
        composeRule.onNodeWithTag("settings_text_zoom_max_label").assertIsDisplayed().assertTextEquals("150%")
        composeRule.onNodeWithTag("settings_text_zoom_percent_label").assertIsDisplayed().assertTextEquals("100%")

        composeRule.onNodeWithTag("settings_text_zoom_slider")
            .assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        composeRule.waitForIdle()
        assertEquals(120, currentTextZoom)
        composeRule.onNodeWithTag("settings_text_zoom_percent_label").assertIsDisplayed().assertTextEquals("120%")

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
    fun `browser zoom bar opens from menu and updates zoom using slider without numbers`() {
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
        composeRule.onNodeWithText("100%", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("menu_option_zoom").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("browser_zoom_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("floating_zoom_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("floating_zoom_value").assertTextEquals("100")

        composeRule.onNodeWithTag("floating_zoom_in_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(105, zoom)
        composeRule.onNodeWithTag("floating_zoom_value").assertTextEquals("105")

        composeRule.onNodeWithTag("floating_zoom_out_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(100, zoom)
        composeRule.onNodeWithTag("floating_zoom_value").assertTextEquals("100")

        composeRule.onNodeWithTag("floating_zoom_in_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(105, zoom)

        composeRule.onNodeWithTag("floating_zoom_value").performClick()
        composeRule.waitForIdle()
        assertEquals(100, zoom)
        composeRule.onNodeWithTag("floating_zoom_pill").assertIsDisplayed()

        // Touching anywhere outside the pill hides it from screen
        composeRule.onNodeWithTag("system_webview_engine").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_zoom_pill").assertDoesNotExist()
    }

    @Test
    fun `mobile user agent sanitization and web zoom js work cleanly`() {
        val cleanUa = SystemWebViewEngine.sanitizeMobileUserAgent(
            "Mozilla/5.0 (Linux; Android 16; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/131.0.0.0 Mobile Safari/537.36"
        )
        assertFalse(cleanUa.contains("; wv"))
        assertFalse(cleanUa.contains("Version/4.0"))
        assertTrue(cleanUa.contains("Chrome/131.0.0.0 Mobile Safari/537.36"))

        val zoomJs = SystemWebViewEngine.buildWebZoomJs(130, forceEnablePinchZoom = true)
        assertTrue(zoomJs.contains("130%"))
        assertTrue(zoomJs.contains("user-scalable=yes"))
    }

    @Test
    fun `youtube layout script enforces uncapped edge-to-edge video, horizontal shorts row, and single card posters`() {
        assertTrue(SystemWebViewEngine.isYouTubeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(SystemWebViewEngine.isYouTubeUrl("https://www.youtube.com/results?search_query=music"))
        assertTrue(SystemWebViewEngine.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(SystemWebViewEngine.isYouTubeUrl("https://studio.youtube.com"))
        assertFalse(SystemWebViewEngine.isYouTubeUrl("https://example.com"))
        assertNull(SystemWebViewEngine.buildYouTubeLayoutFixJs("https://example.com"))

        val ytJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        assertNotNull(ytJs)
        val script = ytJs!!

        // Uncapped edge-to-edge dynamic video sizing (left/right or top/bottom touch via contain)
        assertTrue(script.contains("max-height: none !important"))
        assertTrue(script.contains("object-fit: contain !important"))
        assertTrue(script.contains("--browson-player-h"))
        assertTrue(script.contains("video.videoWidth"))
        assertTrue(script.contains("fullWidthH <= maxWithHeader"))

        // Shorts 2-column vertical grid with 9:16 cards and no row count cap
        assertTrue(script.contains("grid-template-columns: repeat(2, minmax(0, 1fr)) !important"))
        assertTrue(script.contains("grid-auto-flow: row !important"))
        assertTrue(script.contains("reel-shelf-items"))
        assertTrue(script.contains("width: 100% !important"))
        assertTrue(script.contains("aspect-ratio: 9 / 16 !important"))

        // YouTube settings bottom-sheets, dialogs, and clickable backdrops stay above player/header and scroll within viewport
        assertTrue(script.contains("bottom-sheet-container"))
        assertTrue(script.contains("ytm-bottom-sheet-renderer"))
        assertTrue(script.contains(".bottom-sheet-backdrop"))
        assertTrue(script.contains("ytw-scrim"))
        assertTrue(script.contains("z-index: 10040 !important"))
        assertTrue(script.contains("z-index: 10050 !important"))
        assertTrue(script.contains("z-index: 10060 !important"))
        assertTrue(script.contains("max-height: calc(100dvh - 24px) !important"))

        // Playlist / Mix panel stays cleanly below the playing video and never expands with scrollY on sticky players
        assertTrue(script.contains("syncBelowPlayerSpacing"))
        assertTrue(script.contains("browson-yt-below-spacer"))
        assertTrue(script.contains("ytm-playlist-panel-renderer"))
        assertTrue(script.contains("findOverlayContainer"))
        assertTrue(script.contains("hasPlaylistOrPanel"))
        assertTrue(script.contains("isOutOfFlowFixed"))
        assertTrue(script.contains("scrollSyncRaf"))
        assertTrue(script.contains("z-index: 25 !important"))

        // Native Shorts & thumbnail styling without heavy DOM rewrites
        assertTrue(script.contains(".shortsLockupViewModelHostThumbnailContainer"))
        assertTrue(script.contains("ytm-playlist-panel-video-renderer .video-thumbnail-container-compact"))
        assertTrue(script.contains("width: 150px !important"))
        assertTrue(script.contains("aspect-ratio: 16 / 10 !important"))
        assertTrue(script.contains("MAX_SHORTS_PER_SHELF = 20"))
        assertTrue(script.contains("background-color: #ffffff !important"))
        assertTrue(script.contains("browson-yt-dark-pivot"))
        assertFalse(script.contains("[darker-dark-theme] ytm-pivot-bar-renderer"))
        assertTrue(script.contains(".yt-lockup-view-model__content-image"))
        assertTrue(script.contains("width: 123px !important"))
        assertTrue(script.contains("-webkit-line-clamp: 2 !important"))
        assertTrue(script.contains("line-clamp: 2 !important"))
        assertTrue(script.contains("rawPlayerBottom + 2"))
        assertTrue(script.contains("docPlayerBottom + 2"))
        assertTrue(script.contains(".ytThumbnailViewModelBlurredImage { display: none !important; }"))
        assertTrue(script.contains(".ytLockupViewModelHost"))
        assertTrue(script.contains("body[engagement-panel-open] ytm-engagement-panel.force-fullscreen"))
        assertTrue(script.contains("html.browson-yt-edge-tall .player-container.sticky-player:not(.header-in-player)"))

        // Simple default poster, thumbnail, and home background
        assertTrue(script.contains("ytp-cued-thumbnail-overlay-image"))
        assertTrue(script.contains("background: transparent !important"))

        // Non-watch routes (e.g. /results) must not keep watch player padding/height or top blank space
        assertTrue(script.contains("html.browson-yt-watch .player-container"))
        assertTrue(script.contains("html:not(.browson-yt-watch):not(.browson-yt-fs):not(.browson-yt-shorts)"))
        assertTrue(script.contains("docEl.classList.remove('browson-yt-watch')"))
        assertTrue(script.contains("docEl.style.removeProperty('--browson-player-pb')"))
        assertTrue(script.contains("yt-navigate-start"))
        assertTrue(script.contains("yt-navigate-finish"))
        assertTrue(script.contains("browson-yt-preconnect"))
        assertTrue(script.contains("redirector.googlevideo.com"))
        assertTrue(script.contains("video.preload = 'auto'"))
        assertTrue(script.contains("lastFitKey"))
        assertTrue(script.contains("__browsonYtSync"))

        // Shorts pages without a populated pivot bar collapse empty pivot shells and fill full viewport height down to toolbar
        val shortsJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/shorts/dQw4w9WgXcQ")
        assertNotNull(shortsJs)
        val shortsScript = shortsJs!!
        assertTrue(shortsScript.contains("syncPivotBarState"))
        assertTrue(shortsScript.contains("syncShortsStretch"))
        assertTrue(shortsScript.contains("isEffectivelyVisible"))
        assertTrue(shortsScript.contains("browson-yt-empty-pivot"))
        assertTrue(shortsScript.contains("browson-yt-shorts-no-pivot"))
        assertTrue(shortsScript.contains("--ytm-pivot-bar-height: 0px !important"))
        assertTrue(shortsScript.contains("--browson-shorts-h"))
        assertTrue(shortsScript.contains("ytm-reel-watch-sequence-renderer"))
        assertTrue(shortsScript.contains("ytm-reel-player-overlay-renderer"))
        assertTrue(shortsScript.contains("html.browson-yt-shorts:not(.browson-yt-shorts-landscape) .html5-video-player video.video-stream"))
        assertFalse(shortsScript.contains("padding: 2px 1px !important"))

        // 2-column vertical Shorts grid at YouTube Home with no row count limit (handling ytm-reel-shelf-renderer, ytm-rich-shelf-renderer, and grid-shelf-view-model)
        val homeJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/")
        assertNotNull(homeJs)
        val homeScript = homeJs!!
        assertTrue(homeScript.contains("html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items"))
        assertTrue(homeScript.contains("grid-template-columns: repeat(2, minmax(0, 1fr)) !important"))
        assertTrue(homeScript.contains("grid-auto-flow: row !important"))
        assertFalse(homeScript.contains("grid-template-rows: repeat(2"))
        assertFalse(homeScript.contains("data-browson-shorts-single-row"))
        assertFalse(homeScript.contains("browsonShortsRows"))
        assertTrue(homeScript.contains("ytm-rich-shelf-renderer"))
        assertTrue(homeScript.contains("[data-browson-shorts-track=\"1\"]"))
        assertTrue(homeScript.contains("[data-browson-shorts-flatten=\"1\"]"))
        assertTrue(homeScript.contains("[data-browson-shorts-card=\"1\"]"))
        assertTrue(homeScript.contains("grid-shelf-view-model"))
        assertTrue(homeScript.contains("ytm-rich-section-renderer"))
        assertTrue(homeScript.contains("applyShortsAndCards()"))
        assertFalse(homeScript.contains("see\\s*more|view\\s*all|more"))
        assertTrue(homeScript.contains("var isShortsPage = path === '/shorts' || path.indexOf('/shorts/') === 0;"))

        // Blocked top ad wrappers collapse cleanly without leaving blank vertical space
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("collapseEmptyAdWrappers"))
        assertFalse(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains(":has(> ins.adsbygoogle:only-child)"))
        val ytAdJs = com.example.blocker.YouTubeAdBlocker.buildYouTubeAdBlockJs("https://m.youtube.com/results?search_query=music").orEmpty()
        assertTrue(ytAdJs.contains("ytm-in-feed-ad-layout-renderer"))
        assertTrue(ytAdJs.contains("ytm-rich-section-renderer:has(> ytm-ad-slot-renderer:only-child)"))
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

    @Test
    fun `applySettings enforces NORMAL layout algorithm and hardware-safe layer type`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val webView = WebView(context)
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(isDesktopSite = false))

        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
        assertEquals(View.LAYER_TYPE_NONE, webView.layerType)
    }

    @Test
    fun `mergeLongPressTarget extracts link, image, video, and returns null for plain text`() {
        val linkAndVideo = SystemWebViewEngine.mergeLongPressTarget(
            hitType = WebView.HitTestResult.SRC_ANCHOR_TYPE,
            hitExtra = "https://example.com/watch",
            jsJson = "\"{\\\"linkUrl\\\":\\\"https://example.com/watch\\\",\\\"mediaUrl\\\":\\\"https://cdn.example.com/video.mp4\\\",\\\"mediaKind\\\":\\\"VIDEO\\\",\\\"linkText\\\":\\\"Sample Video\\\"}\"",
            pageUrl = "https://example.com"
        )
        assertNotNull(linkAndVideo)
        assertEquals("https://example.com/watch", linkAndVideo?.linkUrl)
        assertEquals("https://cdn.example.com/video.mp4", linkAndVideo?.mediaUrl)
        assertEquals(WebMediaKind.VIDEO, linkAndVideo?.mediaKind)
        assertEquals("Sample Video", linkAndVideo?.linkText)

        val imageOnly = SystemWebViewEngine.mergeLongPressTarget(
            hitType = WebView.HitTestResult.IMAGE_TYPE,
            hitExtra = "https://example.com/photo.jpg",
            jsJson = null,
            pageUrl = "https://example.com"
        )
        assertNotNull(imageOnly)
        assertNull(imageOnly?.linkUrl)
        assertEquals("https://example.com/photo.jpg", imageOnly?.mediaUrl)
        assertEquals(WebMediaKind.IMAGE, imageOnly?.mediaKind)

        val plainText = SystemWebViewEngine.mergeLongPressTarget(
            hitType = WebView.HitTestResult.UNKNOWN_TYPE,
            hitExtra = null,
            jsJson = "\"\"",
            pageUrl = "https://example.com"
        )
        assertNull(plainText)
    }

    @Test
    fun `openUrlInNewTab creates normal and private tabs and WebpageLongPressSheet renders actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)
        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        val initialTabsCount = viewModel.uiState.value.tabs.size
        val initialIncognitoCount = viewModel.uiState.value.incognitoTabs.size

        viewModel.openUrlInNewTab("https://example.com/article", isIncognito = false)
        assertFalse(viewModel.uiState.value.isIncognitoMode)
        assertEquals("https://example.com/article", viewModel.uiState.value.currentUrl)
        assertEquals(initialTabsCount + 1, viewModel.uiState.value.tabs.size)

        viewModel.openUrlInNewTab("https://example.com/private", isIncognito = true)
        assertTrue(viewModel.uiState.value.isIncognitoMode)
        assertEquals("https://example.com/private", viewModel.uiState.value.currentUrl)
        assertEquals(initialIncognitoCount + 1, viewModel.uiState.value.incognitoTabs.size)

        var openedNewTab: String? = null
        var openedPrivateTab: String? = null
        var copiedUrl: String? = null
        var sharedUrl: String? = null
        var downloadedUrl: String? = null

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                WebpageLongPressSheet(
                    target = WebLongPressTarget(
                        linkUrl = "https://example.com/post",
                        mediaUrl = "https://cdn.example.com/clip.mp4",
                        mediaKind = WebMediaKind.VIDEO,
                        linkText = "Demo Clip",
                        pageUrl = "https://example.com"
                    ),
                    onDismiss = {},
                    onOpenInNewTab = { openedNewTab = it },
                    onOpenInPrivateTab = { openedPrivateTab = it },
                    onCopyUrl = { _, url -> copiedUrl = url },
                    onShareUrl = { _, url -> sharedUrl = url },
                    onDownloadUrl = { url, _ -> downloadedUrl = url }
                )
            }
        }

        composeRule.onNodeWithTag("webpage_long_press_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("long_press_open_new_tab").assertIsDisplayed().performClick()
        assertEquals("https://example.com/post", openedNewTab)

        composeRule.onNodeWithTag("long_press_open_private_tab").assertIsDisplayed().performClick()
        assertEquals("https://example.com/post", openedPrivateTab)

        composeRule.onNodeWithTag("long_press_copy_link").assertIsDisplayed().performClick()
        assertEquals("https://example.com/post", copiedUrl)

        composeRule.onNodeWithTag("long_press_share_link").assertIsDisplayed().performClick()
        assertEquals("https://example.com/post", sharedUrl)

        composeRule.onNodeWithTag("long_press_download_media").assertIsDisplayed().performClick()
        assertEquals("https://cdn.example.com/clip.mp4", downloadedUrl)
    }

    @Test
    fun `youtube search script defaults to 100 percent with scoped compact mode and background play hooks exclude shorts`() {
        val searchJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/results?search_query=kotlin").orEmpty()
        assertTrue(searchJs.contains("html.browson-yt-search"))
        assertTrue(searchJs.contains("width: 100% !important"))
        assertTrue(searchJs.contains("width: 168px !important"))
        assertTrue(searchJs.contains("width: 360px !important"))
        assertTrue(searchJs.contains("html.browson-yt-search.browson-yt-search-compact"))
        assertTrue(searchJs.contains("width: 65% !important"))
        assertTrue(searchJs.contains("isSearchPage"))

        assertTrue(SystemWebViewEngine.isYouTubeShortsUrl("https://m.youtube.com/shorts/abc123"))
        assertTrue(SystemWebViewEngine.isYouTubeShortsUrl("https://www.youtube.com/shorts/"))
        assertFalse(SystemWebViewEngine.isYouTubeShortsUrl("https://m.youtube.com/watch?v=abc123"))
        assertFalse(SystemWebViewEngine.isYouTubeShortsUrl("https://m.youtube.com/results?search_query=test"))

        val hookJs = SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()
        assertTrue(hookJs.contains("__browsonYtBgPlayAllowed"))
        assertTrue(hookJs.contains("__browsonYtAutoplayNext"))
        assertTrue(hookJs.contains("ad-showing"))
        assertTrue(hookJs.contains("ad-interrupting"))
        assertTrue(hookJs.contains("visibilitychange"))
        assertTrue(hookJs.contains("HTMLMediaElement.prototype.pause"))
        assertTrue(hookJs.contains("/shorts/"))
        assertTrue(hookJs.contains("page-shorts"))
        assertTrue(hookJs.contains("yt-navigate-start"))

        assertTrue(SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(true).contains("true"))
        assertTrue(SystemWebViewEngine.buildYouTubeBackgroundPlaySyncJs(false).contains("false"))

        val prefsFullAutoJs = SystemWebViewEngine.buildYouTubePreferencesSyncJs(
            fullWidthSearchPosters = true,
            autoplayNextEnabled = true
        )
        assertTrue(prefsFullAutoJs.contains("__browsonYtFullSearchPosters=true"))
        assertTrue(prefsFullAutoJs.contains("__browsonYtAutoplayNext=true"))
        assertTrue(prefsFullAutoJs.contains("browson-yt-search-compact',false"))

        val prefsCompactManualJs = SystemWebViewEngine.buildYouTubePreferencesSyncJs(
            fullWidthSearchPosters = false,
            autoplayNextEnabled = false
        )
        assertTrue(prefsCompactManualJs.contains("__browsonYtFullSearchPosters=false"))
        assertTrue(prefsCompactManualJs.contains("__browsonYtAutoplayNext=false"))
        assertTrue(prefsCompactManualJs.contains("browson-yt-search-compact',true"))
    }

    @Test
    fun `youtube background play keeps watch audio alive across tabs and direct close while stopping shorts and toggled-off tabs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        viewModel.navigateToUrl("https://m.youtube.com/watch?v=music1", "Chill Mix")
        val ytTabId = viewModel.uiState.value.activeTabId
        viewModel.onTabMediaPlaybackChanged(
            tabId = ytTabId,
            playing = true,
            pageUrl = "https://m.youtube.com/watch?v=music1",
            pageTitle = "Chill Mix"
        )
        assertTrue(ytTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())

        // Persist & verify BrowserTab.youtubeBackgroundPlayEnabled round-trip
        val savedTabs = viewModel.uiState.value.tabs
        BrowserPreferencesStore.saveNormalTabs(savedTabs, ytTabId, sync = true)
        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(restored.tabs.first { it.id == ytTabId }.youtubeBackgroundPlayEnabled)

        // Switching to another web tab or Home tab keeps YouTube watch tab alive in background
        viewModel.addNewTab(false)
        val homeTabId = viewModel.uiState.value.activeTabId
        assertFalse(viewModel.uiState.value.isViewingWeb)
        assertTrue(ytTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        assertFalse(ytTabId in viewModel.uiState.value.frozenTabIds)

        // WebViewPool keeps eligible tab session active on policy update, background pause, and direct activity detach
        val pool = TabWebViewPool()
        val ytSession = pool.getOrCreate(ytTabId) { WebView(context) }
        val otherSession = pool.getOrCreate("tab-other") { WebView(context) }
        val keepSet = viewModel.computeKeepAliveBackgroundMediaTabIds()
        pool.applyTabControlPolicy(
            allWebTabIds = listOf(ytTabId, "tab-other"),
            activeTabId = homeTabId,
            orderedMruTabIds = listOf(homeTabId, ytTabId, "tab-other"),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = true,
            runningTabLimitCount = 1,
            isViewingWeb = false,
            isSecondaryScreenOpen = false,
            keepAliveTabIds = keepSet
        )
        assertFalse(ytSession.isFrozen)
        assertFalse(ytSession.isDestroyed)

        pool.pauseActiveOnBackground(
            activeTabId = homeTabId,
            allowBackgroundMedia = true,
            keepAliveTabIds = keepSet
        )
        assertFalse(ytSession.isDestroyed)

        pool.detachActivityAndRetainBackgroundAudio(context, keepSet)
        assertNotNull(pool.peek(ytTabId))
        assertNull(pool.peek("tab-other"))
        assertTrue(otherSession.isDestroyed)
        pool.destroyAll()

        // Toggling YouTube Play button OFF while on another tab disables background playback immediately
        viewModel.toggleTabBackgroundPlay(ytTabId)
        assertFalse(viewModel.uiState.value.tabs.first { it.id == ytTabId }.youtubeBackgroundPlayEnabled)
        assertFalse(ytTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        assertFalse(ytTabId in viewModel.uiState.value.playingMediaByTab)

        // YouTube Shorts never play in background even when Play button is ON
        viewModel.addNewTab(false)
        val shortsTabId = viewModel.uiState.value.activeTabId
        viewModel.navigateToUrl("https://m.youtube.com/shorts/short99", "Funny Short")
        assertTrue(viewModel.uiState.value.tabs.first { it.id == shortsTabId }.youtubeBackgroundPlayEnabled)
        viewModel.onTabMediaPlaybackChanged(
            tabId = shortsTabId,
            playing = true,
            pageUrl = "https://m.youtube.com/shorts/short99",
            pageTitle = "Funny Short"
        )
        assertFalse(shortsTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        viewModel.selectTab(homeTabId)
        assertFalse(shortsTabId in viewModel.uiState.value.playingMediaByTab)

        viewModel.shutdownAppCompletely()
    }

    @Test
    fun `background media playback works for non-youtube sites and respects media grabber setting`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        // Setting ON: non-YouTube audio/video tab stays alive across tab switch and direct app detach
        viewModel.setBackgroundMediaPlaybackEnabled(true)
        viewModel.navigateToUrl("https://example.org/podcast", "Example Podcast")
        val mediaTabId = viewModel.uiState.value.activeTabId
        viewModel.onTabMediaPlaybackChanged(
            tabId = mediaTabId,
            playing = true,
            pageUrl = "https://example.org/podcast",
            pageTitle = "Example Podcast"
        )
        assertTrue(mediaTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())

        viewModel.addNewTab(false)
        assertTrue(mediaTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        assertTrue(mediaTabId in viewModel.uiState.value.playingMediaByTab)
        assertFalse(mediaTabId in viewModel.uiState.value.frozenTabIds)

        val pool = TabWebViewPool()
        val mediaSession = pool.getOrCreate(mediaTabId) { WebView(context) }
        val keepSet = viewModel.computeKeepAliveBackgroundMediaTabIds()
        pool.detachActivityAndRetainBackgroundAudio(context, keepSet)
        assertNotNull(pool.peek(mediaTabId))
        assertFalse(mediaSession.isDestroyed)
        pool.destroyAll()

        // Turning off Background Media Playback in Media Grabber settings stops background playback
        viewModel.setBackgroundMediaPlaybackEnabled(false)
        assertFalse(mediaTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        assertFalse(mediaTabId in viewModel.uiState.value.playingMediaByTab)

        // With setting OFF, another non-YouTube site playing in background is rejected
        viewModel.onTabMediaPlaybackChanged(
            tabId = mediaTabId,
            playing = true,
            pageUrl = "https://example.org/podcast",
            pageTitle = "Example Podcast"
        )
        assertFalse(mediaTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())
        assertFalse(mediaTabId in viewModel.uiState.value.playingMediaByTab)

        viewModel.shutdownAppCompletely()
    }

    @Test
    fun `tabs sheet hides youtube auto play icon and shows home icon on home tab`() {
        val ytTab = BrowserTab(
            id = "tab-yt-1",
            title = "YouTube Video",
            url = "https://m.youtube.com/watch?v=abc",
            isHome = false,
            isPinned = true,
            youtubeBackgroundPlayEnabled = true
        )
        val homeTab = BrowserTab(
            id = "tab-home-2",
            title = "New Tab",
            url = "",
            isHome = true,
            isPinned = false
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                TabsBottomSheet(
                    tabs = listOf(ytTab, homeTab),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = ytTab.id,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {},
                    onToggleTabBackgroundPlay = {}
                )
            }
        }

        // Auto-play toggle icon was removed from YouTube tab headers
        composeRule.onNodeWithTag("tab_poster_bg_play_${ytTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNodeWithTag("tab_poster_bg_play_${homeTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Pinned", useUnmergedTree = true)
            .assertIsDisplayed()

        // Home tab renders Home icon instead of Google favicon fallback
        composeRule.onNodeWithTag("tab_poster_home_icon_${homeTab.id}", useUnmergedTree = true)
            .assertIsDisplayed()
    }

    @Test
    fun `youtube layout fix css prevents player overlap and aligns related videos horizontally`() {
        val js = requireNotNull(SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=abc"))
        assertFalse(js.contains("transform: scale(0.7) !important"))
        assertFalse(js.contains("bottom: 18% !important"))
        assertFalse(js.contains("margin-right: -8px !important"))
        assertFalse(js.contains(".player-controls-bottom:has("))
        assertTrue(js.contains("flex-direction: column !important"))
        assertTrue(js.contains(".ytp-progress-bar-container"))
        assertTrue(js.contains("flex-direction: row !important; align-items: flex-start !important; gap: 6px !important"))
        assertTrue(js.contains("flex-direction: row !important; align-items: flex-start !important; gap: 2px !important"))
        assertTrue(js.contains("padding-right: 0 !important; margin-right: 0 !important"))
        assertTrue(js.contains("position: relative !important; top: auto !important; right: auto !important"))
        assertTrue(js.contains("overflow: hidden !important; z-index: 3 !important"))
        assertTrue(js.contains("pointer-events: none !important"))
        assertTrue(js.contains("width: 150px !important"))
        assertTrue(js.contains("aspect-ratio: 16 / 10 !important"))
        assertTrue(js.contains("width: 123px !important"))
        assertTrue(js.contains("left: 50% !important; right: auto !important; top: 50% !important; bottom: auto !important; transform: translate(-50%, -50%) !important;"))
    }

    @Test
    fun `tabs sheet renders center play pause button on youtube tab only when background play is on`() {
        var bgPlayEnabled by mutableStateOf(true)
        var playingIds by mutableStateOf(emptySet<String>())
        var toggledPlayPauseTabId: String? = null

        val ytTab = BrowserTab(
            id = "tab-yt-center-1",
            title = "YouTube Video",
            url = "https://m.youtube.com/watch?v=center1",
            isHome = false,
            youtubeBackgroundPlayEnabled = true
        )
        val wikiTab = BrowserTab(
            id = "tab-wiki-center-2",
            title = "Wikipedia",
            url = "https://en.wikipedia.org",
            isHome = false,
            youtubeBackgroundPlayEnabled = true
        )

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                TabsBottomSheet(
                    tabs = listOf(ytTab.copy(youtubeBackgroundPlayEnabled = bgPlayEnabled), wikiTab),
                    incognitoTabs = emptyList(),
                    isIncognitoMode = false,
                    activeTabId = wikiTab.id,
                    onSelectTab = {},
                    onCloseTab = {},
                    onNewTab = {},
                    onToggleIncognito = {},
                    onUndoCloseTab = {},
                    onDismiss = {},
                    playingMediaTabIds = playingIds,
                    backgroundMediaPlaybackEnabled = true,
                    onToggleTabPlayPause = { toggledPlayPauseTabId = it }
                )
            }
        }

        // When no tab is playing media, play/pause button must not be shown on either tab
        composeRule.onNodeWithTag("tab_poster_center_play_pause_${ytTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        composeRule.onNodeWithTag("tab_poster_center_play_pause_${wikiTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()

        // When YouTube tab plays media, centered Pause button appears and triggers toggle callback
        playingIds = setOf(ytTab.id)
        composeRule.waitForIdle()
        val centerBtn = composeRule.onNodeWithTag("tab_poster_center_play_pause_${ytTab.id}", useUnmergedTree = true)
        centerBtn.assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Pause", useUnmergedTree = true).assertIsDisplayed()

        val cardBounds = composeRule.onNodeWithTag("tab_poster_card_${ytTab.id}", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        val btnBounds = centerBtn.getUnclippedBoundsInRoot()
        val cardCenterX = (cardBounds.left.value + cardBounds.right.value) / 2f
        val btnCenterX = (btnBounds.left.value + btnBounds.right.value) / 2f
        assertTrue(kotlin.math.abs(cardCenterX - btnCenterX) <= 6f)

        centerBtn.performClick()
        assertEquals(ytTab.id, toggledPlayPauseTabId)

        // When a non-YouTube website plays media, its tab also shows the play/pause button
        playingIds = setOf(wikiTab.id)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_poster_center_play_pause_${ytTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()
        val wikiBtn = composeRule.onNodeWithTag("tab_poster_center_play_pause_${wikiTab.id}", useUnmergedTree = true)
        wikiBtn.assertIsDisplayed()
        wikiBtn.performClick()
        assertEquals(wikiTab.id, toggledPlayPauseTabId)

        // When playback stops, the button disappears again
        playingIds = emptySet()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_poster_center_play_pause_${wikiTab.id}", useUnmergedTree = true)
            .assertDoesNotExist()
    }

    @Test
    fun `view model toggleTabDirectPlayPause pauses playing youtube tab without switching tabs`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)

        viewModel.navigateToUrl("https://m.youtube.com/watch?v=direct1", "YT Direct")
        val ytTabId = viewModel.uiState.value.activeTabId
        viewModel.onTabMediaPlaybackChanged(
            tabId = ytTabId,
            playing = true,
            pageUrl = "https://m.youtube.com/watch?v=direct1",
            pageTitle = "YT Direct",
            isShortsHint = false
        )

        // Switch to another tab while YouTube stays playing in background
        viewModel.addNewTab(isIncognito = false)
        val otherTabId = viewModel.uiState.value.activeTabId
        assertTrue(ytTabId in viewModel.uiState.value.playingMediaByTab)

        // Direct pause from YouTube tab pauses it while staying on the other tab
        viewModel.toggleTabDirectPlayPause(ytTabId)
        assertFalse(ytTabId in viewModel.uiState.value.playingMediaByTab)
        assertEquals(otherTabId, viewModel.uiState.value.activeTabId)

        // Direct pause also works for any non-YouTube website playing media
        viewModel.navigateToUrl("https://example.org/video", "Example Video")
        val siteTabId = viewModel.uiState.value.activeTabId
        viewModel.onTabMediaPlaybackChanged(
            tabId = siteTabId,
            playing = true,
            pageUrl = "https://example.org/video",
            pageTitle = "Example Video",
            isShortsHint = false
        )
        assertTrue(siteTabId in viewModel.uiState.value.playingMediaByTab)
        viewModel.toggleTabDirectPlayPause(siteTabId)
        assertFalse(siteTabId in viewModel.uiState.value.playingMediaByTab)

        viewModel.shutdownAppCompletely()
    }

    @Test
    fun `video playback observer script filters gifs silent animations and tracks volumechange`() {
        val script = com.example.webview.WebViewBinderHelpers.VIDEO_PLAYBACK_OBSERVER_JS
        assertTrue(script.contains("isGifOrAnimationElement"))
        assertTrue(script.contains("isRealPlayableMedia"))
        assertTrue(script.contains("hasKnownNoAudio"))
        assertTrue(script.contains("volumechange"))
        assertTrue(script.contains("giphy"))
        assertTrue(script.contains("tenor"))
        assertTrue(script.contains("aria-hidden"))
        assertTrue(script.contains("webkitAudioDecodedByteCount"))
        assertTrue(script.contains("lastReportedPlaying"))
    }

    @Test
    fun `youtube video id thumbnail and media title or domain fallback resolve cleanly`() {
        assertEquals(
            "dQw4w9WgXcQ",
            SystemWebViewEngine.extractYouTubeVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=10s")
        )
        assertEquals(
            "abc123XYZ_-",
            SystemWebViewEngine.extractYouTubeVideoId("https://youtu.be/abc123XYZ_-?si=share")
        )
        assertEquals(
            "shortId99",
            SystemWebViewEngine.extractYouTubeVideoId("https://www.youtube.com/shorts/shortId99")
        )
        assertNull(SystemWebViewEngine.extractYouTubeVideoId("https://vimeo.com/123456"))

        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            SystemWebViewEngine.extractYouTubeVideoThumbnailUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertNull(SystemWebViewEngine.extractYouTubeVideoThumbnailUrl("https://vimeo.com/123456"))

        // Prefers explicit media title, strips " - YouTube" suffix, and falls back to page title or clean domain
        assertEquals(
            "Lofi Beats Radio",
            SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = "Lofi Beats Radio - YouTube",
                pageTitle = "YouTube",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertEquals(
            "Live Concert Stream",
            SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = "",
                pageTitle = "Live Concert Stream - YouTube",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertEquals(
            "m.youtube.com",
            SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = "",
                pageTitle = "YouTube",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertEquals(
            "youtube.com",
            SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = "",
                pageTitle = "YouTube",
                pageUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertEquals(
            "vimeo.com",
            SystemWebViewEngine.resolveMediaTitleOrDomain(
                mediaTitle = "https://vimeo.com/123456",
                pageTitle = "",
                pageUrl = "https://vimeo.com/123456"
            )
        )
    }

    @Test
    fun `media notification displays poster or site icon fallback, title or domain fallback, and always shows youtube logo for youtube`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val controller = WebMediaSessionController(
            context = app,
            onTogglePlayPause = {},
            onDismiss = {}
        )

        val posterBitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val siteIconBitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }

        // 1. YouTube media with poster + title -> shows title, poster bitmap, visible YouTube badge, and YouTube small icon
        controller.updatePlayback(
            isPlayingWebVideo = true,
            title = "Midnight Jazz Mix",
            subtitle = "youtube.com",
            posterBitmap = posterBitmap,
            siteIconBitmap = siteIconBitmap,
            isYouTube = true
        )
        var notification = Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)
        assertNotNull(notification)
        assertEquals(null, notification!!.getLargeIcon())
        assertEquals(R.drawable.ic_youtube_small_icon, notification.smallIcon.resId)
        var inflated = notification.contentView.apply(app, FrameLayout(app))
        assertEquals(
            "Midnight Jazz Mix",
            inflated.findViewById<TextView>(R.id.media_notif_title).text.toString()
        )
        assertEquals(
            View.VISIBLE,
            inflated.findViewById<ImageView>(R.id.media_notif_youtube_logo).visibility
        )
        val posterDrawable1 = inflated.findViewById<ImageView>(R.id.media_notif_poster).drawable as? BitmapDrawable
        assertNotNull(posterDrawable1)
        assertEquals(Color.RED, posterDrawable1!!.bitmap.getPixel(0, 0))
        val controlsRow = inflated.findViewById<LinearLayout>(R.id.media_notif_controls_row)
        assertNotNull(controlsRow)
        assertEquals(Gravity.CENTER, controlsRow.gravity)
        assertEquals(3, controlsRow.childCount)
        assertEquals(R.id.media_notif_prev, controlsRow.getChildAt(0).id)
        assertEquals(R.id.media_notif_play_pause, controlsRow.getChildAt(1).id)
        assertEquals(R.id.media_notif_next, controlsRow.getChildAt(2).id)
        assertNotNull(inflated.findViewById<ImageButton>(R.id.media_notif_close))
        val progressBar = inflated.findViewById<ProgressBar>(R.id.media_notif_progress)
        assertNotNull(progressBar)
        assertEquals(WebMediaSessionController.PROGRESS_MAX, progressBar.max)
        assertEquals(0, progressBar.progress)

        controller.updateProgress(positionMs = 60_000L, durationMs = 120_000L)
        val progressedNotification = Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)!!
        val progressedView = progressedNotification.contentView.apply(app, FrameLayout(app))
        assertEquals(500, progressedView.findViewById<ProgressBar>(R.id.media_notif_progress).progress)

        // 2. Non-YouTube media with blank title and no poster, but site icon available -> falls back to domain and site icon, hides YouTube logo
        controller.updatePlayback(
            isPlayingWebVideo = true,
            title = "",
            subtitle = "vimeo.com",
            posterBitmap = null,
            siteIconBitmap = siteIconBitmap,
            isYouTube = false
        )
        notification = Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)!!
        assertEquals(android.R.drawable.ic_media_play, notification.smallIcon.resId)
        inflated = notification.contentView.apply(app, FrameLayout(app))
        assertEquals(
            "vimeo.com",
            inflated.findViewById<TextView>(R.id.media_notif_title).text.toString()
        )
        assertEquals(
            View.GONE,
            inflated.findViewById<ImageView>(R.id.media_notif_youtube_logo).visibility
        )
        val posterDrawable2 = inflated.findViewById<ImageView>(R.id.media_notif_poster).drawable as? BitmapDrawable
        assertNotNull(posterDrawable2)
        assertEquals(Color.BLUE, posterDrawable2!!.bitmap.getPixel(0, 0))

        // 3. YouTube media with neither poster nor site icon -> still shows YouTube logo in both badge and poster slot
        controller.updatePlayback(
            isPlayingWebVideo = true,
            title = "",
            subtitle = "youtube.com",
            posterBitmap = null,
            siteIconBitmap = null,
            isYouTube = true
        )
        notification = Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)!!
        inflated = notification.contentView.apply(app, FrameLayout(app))
        assertEquals(
            "youtube.com",
            inflated.findViewById<TextView>(R.id.media_notif_title).text.toString()
        )
        assertEquals(
            View.VISIBLE,
            inflated.findViewById<ImageView>(R.id.media_notif_youtube_logo).visibility
        )
        assertEquals(
            R.drawable.ic_youtube_logo,
            Shadows.shadowOf(inflated.findViewById<ImageView>(R.id.media_notif_poster).drawable).createdFromResId
        )

        // 4. Non-YouTube media with neither poster nor site icon -> falls back to generic web media logo
        controller.updatePlayback(
            isPlayingWebVideo = true,
            title = "Podcast Episode",
            subtitle = "example.com",
            posterBitmap = null,
            siteIconBitmap = null,
            isYouTube = false
        )
        notification = Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)!!
        inflated = notification.contentView.apply(app, FrameLayout(app))
        assertEquals(
            View.GONE,
            inflated.findViewById<ImageView>(R.id.media_notif_youtube_logo).visibility
        )
        assertEquals(
            R.drawable.ic_web_media_logo,
            Shadows.shadowOf(inflated.findViewById<ImageView>(R.id.media_notif_poster).drawable).createdFromResId
        )

        controller.release()
    }

    @Test
    fun `background media playback hook blocks blur spoofs hasFocus and survives fast tab switch`() {
        val hookJs = SystemWebViewEngine.buildYouTubeBackgroundPlayHookJs()
        assertTrue(hookJs.contains("__browsonKeepMediaPlaying"))
        assertTrue(hookJs.contains("document, 'hasFocus'"))
        assertTrue(hookJs.contains("addEventListener('blur'"))
        assertTrue(hookJs.contains("!readNativeHasFocus()"))

        val syncTrue = SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(true)
        val syncFalse = SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(false)
        assertTrue(syncTrue.contains("__browsonKeepMediaPlaying=true"))
        assertTrue(syncFalse.contains("__browsonKeepMediaPlaying=false"))

        val observerJs = com.example.webview.WebViewBinderHelpers.VIDEO_PLAYBACK_OBSERVER_JS
        assertTrue(observerJs.contains("__browsonPlayTrackHooked"))
        assertTrue(observerJs.contains("trackedDetachedMedia"))

        val ytLayoutJs = requireNotNull(SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/watch?v=abc"))
        assertTrue(ytLayoutJs.contains("if (vw < 120 || vh < 120) return;"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val serviceInfo = context.packageManager.getServiceInfo(
            android.content.ComponentName(context, com.example.media.MediaPlaybackForegroundService::class.java),
            0
        )
        assertEquals(
            0,
            serviceInfo.flags and android.content.pm.ServiceInfo.FLAG_STOP_WITH_TASK
        )

        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)
        viewModel.setBackgroundMediaPlaybackEnabled(true)
        viewModel.navigateToUrl("https://m.youtube.com/watch?v=keep1", "Keep Alive Video")
        val ytTabId = viewModel.uiState.value.activeTabId
        // Simulate fast playback start before playingMediaByTab observer entry arrives
        viewModel.setPlayingWebVideo(true)
        viewModel.addNewTab(false)
        assertTrue(ytTabId in viewModel.uiState.value.playingMediaByTab)
        assertTrue(ytTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())

        // Also test fast selectTab back to another tab while non-YouTube media is playing
        viewModel.selectTab(ytTabId)
        viewModel.navigateToUrl("https://example.org/radio", "Live Radio")
        val radioTabId = viewModel.uiState.value.activeTabId
        viewModel.addNewTab(false)
        val tabB = viewModel.uiState.value.activeTabId
        viewModel.selectTab(radioTabId)
        viewModel.setPlayingWebVideo(true)
        viewModel.selectTab(tabB)
        assertTrue(radioTabId in viewModel.uiState.value.playingMediaByTab)
        assertTrue(radioTabId in viewModel.computeKeepAliveBackgroundMediaTabIds())

        viewModel.shutdownAppCompletely()
    }

    @Test
    fun `youtube audio mode script places button after subscribe pill and renders safe poster overlay`() {
        assertNull(com.example.webview.YouTubeAudioModeScript.buildAudioModeJs("https://example.org/video"))
        val js = requireNotNull(
            com.example.webview.YouTubeAudioModeScript.buildAudioModeJs("https://m.youtube.com/watch?v=dQw4w9WgXcQ")
        )
        assertTrue(js.contains("browson-audio-mode-btn"))
        assertTrue(js.contains("browson-audio-mode-overlay"))
        assertTrue(js.contains("data-theme=\"dark\""))
        assertTrue(js.contains("parseOpaqueLuminance"))
        assertTrue(js.contains("color: #0f0f0f"))
        assertTrue(js.contains("insertBefore(btn, anchor.nextSibling)"))
        assertTrue(js.contains("ytm-subscribe-button-renderer"))
        assertTrue(js.contains("browson-am-poster"))
        assertTrue(js.contains("browson-am-backdrop"))
        assertTrue(js.contains("browson-am-side-controls"))
        assertTrue(js.contains("browson-am-prev-btn"))
        assertTrue(js.contains("browson-am-play-btn"))
        assertTrue(js.contains("browson-am-next-btn"))
        assertTrue(js.contains("browson-am-range"))
        assertFalse(js.contains("AUDIO ONLY"))
        assertFalse(js.contains("browson-am-exit"))
        assertFalse(js.contains("browson-am-badge"))
        assertFalse(js.contains("-10"))
        assertFalse(js.contains("+10"))
        assertTrue(js.contains("audio/webm; codecs=\"opus\""))
        assertTrue(js.contains("audio/mp4; codecs=\"mp4a.40.2\""))
        assertTrue(js.contains("audio/ogg; codecs=\"opus\""))
        assertTrue(js.contains("audio/webm"))
        assertTrue(js.contains("audio/mp4"))
        assertTrue(js.contains("addSourceBuffer"))
        assertTrue(js.contains("adaptiveFormats"))
        assertTrue(js.contains("OPUS"))
        assertTrue(js.contains("M4A"))
        assertTrue(js.contains("WEBM"))
        assertTrue(js.contains("__browsonAutoBgAudioMode"))
        assertTrue(js.contains("__browsonSetAutoBgAudioMode"))
        assertTrue(js.contains("isEffectiveAudioMode()"))
        assertTrue(js.contains("browson-yt-hybrid-bg"))
        assertTrue(js.contains("isHybridBgOnly()"))
        assertTrue(js.contains("removeAttribute('src')"))
        assertFalse(js.contains("innerHTML"))

        val hybridOn = SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(true)
        val hybridOff = SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(false)
        val pipKeep = SystemWebViewEngine.buildBackgroundMediaKeepPlayingSyncJs(keepPlaying = true, autoHybridAudio = false)
        assertTrue(hybridOn.contains("__browsonSetAutoBgAudioMode(true)"))
        assertTrue(hybridOff.contains("__browsonSetAutoBgAudioMode(false)"))
        assertTrue(pipKeep.contains("__browsonKeepMediaPlaying=true"))
        assertTrue(pipKeep.contains("__browsonSetAutoBgAudioMode(false)"))
    }

    @Test
    fun `gemini web compatibility updates client hints and skips streaming response cloning`() {
        val mobileUa = SystemWebViewEngine.sanitizeMobileUserAgent(
            "Mozilla/5.0 (Linux; Android 14; Pixel 8; wv) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/134.0.6998.135 Mobile Safari/537.36"
        )
        assertFalse(mobileUa.contains("; wv"))
        assertFalse(mobileUa.contains("Version/4.0"))
        val mobileMeta = SystemWebViewEngine.buildCompatibleUserAgentMetadata(mobileUa, isDesktopSite = false)
        assertTrue(mobileMeta.isMobile)
        assertEquals("Android", mobileMeta.platform)
        assertTrue(mobileMeta.brandVersionList.any { it.brand == "Google Chrome" && it.majorVersion == "134" })
        assertFalse(mobileMeta.brandVersionList.any { it.brand.contains("WebView", ignoreCase = true) })

        val desktopMeta = SystemWebViewEngine.buildCompatibleUserAgentMetadata(
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36",
            isDesktopSite = true
        )
        assertFalse(desktopMeta.isMobile)
        assertEquals("Linux", desktopMeta.platform)
        assertTrue(desktopMeta.brandVersionList.any { it.brand == "Google Chrome" && it.majorVersion == "136" })

        val snifferJs = com.example.webview.PageMediaSniffer.buildDocumentStartMediaHookJs()
        assertTrue(snifferJs.contains("shouldSkipTextPayloadScan"))
        assertTrue(snifferJs.contains("streamgenerate"))
        assertTrue(snifferJs.contains("batchexecute"))
        assertTrue(snifferJs.contains("bardchatui"))
        assertTrue(snifferJs.contains("gemini|bard|accounts|aistudio"))
        assertTrue(snifferJs.contains("event-stream"))
    }

    @Test
    fun `text wrap setting persists backs up switches layout algorithm and builds safe css js`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        BrowserPreferencesStore.init(context)

        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)
        assertFalse(viewModel.uiState.value.textWrapEnabled)

        viewModel.setTextWrapEnabled(true)
        assertTrue(viewModel.uiState.value.textWrapEnabled)
        viewModel.saveAllStateOnExit()

        val restored = BrowserPreferencesStore.applyToState(BrowserUiState())
        assertTrue(restored.textWrapEnabled)

        val exportedJson = com.example.data.BackupRestoreManager.exportBackupJson(viewModel.uiState.value)
        val parsed = com.example.data.BackupRestoreManager.parseBackupJson(exportedJson).getOrThrow()
        assertTrue(parsed.textWrapEnabled)

        val enableJs = SystemWebViewEngine.buildTextWrapJs(true)
        assertTrue(enableJs.contains("browson-text-wrap-style"))
        assertTrue(enableJs.contains("browson-text-wrap"))
        assertTrue(enableJs.contains("overflow-wrap: anywhere !important"))
        assertTrue(enableJs.contains("word-break: break-word !important"))
        assertTrue(enableJs.contains("white-space: normal !important"))
        assertTrue(enableJs.contains("white-space: pre-wrap !important"))
        assertTrue(enableJs.contains("white-space: revert !important"))
        assertFalse(enableJs.contains("overflow-x: hidden"))
        assertFalse(enableJs.contains("html.browson-text-wrap div"))
        assertFalse(enableJs.contains("html.browson-text-wrap img"))
        assertFalse(enableJs.contains("html.browson-text-wrap video"))
        assertFalse(enableJs.contains("html.browson-text-wrap canvas"))
        assertFalse(enableJs.contains("html.browson-text-wrap td"))
        assertFalse(enableJs.contains("innerHTML"))

        val disableJs = SystemWebViewEngine.buildTextWrapJs(false)
        assertTrue(disableJs.contains("classList.remove(CLASS_NAME)"))
        assertTrue(disableJs.contains("removeChild(oldStyle)"))
        assertFalse(disableJs.contains("innerHTML"))

        val webView = WebView(context)
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(textWrapEnabled = true))
        assertEquals(WebSettings.LayoutAlgorithm.TEXT_AUTOSIZING, webView.settings.layoutAlgorithm)
        SystemWebViewEngine.applySettings(webView, WebViewRuntimeConfig(textWrapEnabled = false))
        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
        webView.destroy()

        var toggledValue: Boolean? = null
        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(textWrapEnabled = false),
                    initialSubPage = SettingsMenuPage.WEBPAGE_ZOOM,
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
                    onToggleTextWrap = { toggledValue = it },
                    onToggleFullscreen = {},
                    onClearBrowsingData = {},
                    onResetAllSettings = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("toggle_text_wrap"))
        composeRule.onNodeWithTag("toggle_text_wrap").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(true, toggledValue)
    }

    @Test
    fun `non playing new tab never gets pause badge or hijacks youtube notification`() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val host = com.example.media.BackgroundYouTubeMediaHost
        val viewModel = BrowserViewModel()
        viewModel.attachPersistence(context)
        viewModel.setBackgroundMediaPlaybackEnabled(true)

        try {
            viewModel.navigateToUrl("https://m.youtube.com/watch?v=iceage123", "Ice Age: Boiling Point")
            val ytTabId = viewModel.uiState.value.activeTabId
            val ytSession = host.webViewPool.getOrCreate(ytTabId, context) { WebView(context) }
            ytSession.lastKnownMediaPlaying = true
            ytSession.loadedUrl = "https://m.youtube.com/watch?v=iceage123"
            ytSession.currentDisplayUrl = ytSession.loadedUrl
            ytSession.pageTitle = "Ice Age: Boiling Point"

            host.onSessionMediaStateReported(
                context = context,
                tabId = ytTabId,
                playing = true,
                pageUrl = "https://m.youtube.com/watch?v=iceage123",
                pageTitle = "Ice Age: Boiling Point",
                mediaTitle = "Ice Age: Boiling Point"
            )
            assertTrue(ytTabId in viewModel.uiState.value.playingMediaByTab)

            // Open a second tab with a non-playing website
            viewModel.openUrlInNewTab("https://vegamoviez.im/", isIncognito = false, openInBackground = false)
            val otherTabId = viewModel.uiState.value.activeTabId
            val otherSession = host.webViewPool.getOrCreate(otherTabId, context) { WebView(context) }
            otherSession.lastKnownMediaPlaying = false
            otherSession.loadedUrl = "https://vegamoviez.im/"
            otherSession.currentDisplayUrl = otherSession.loadedUrl
            otherSession.pageTitle = "Vegamoviez"

            // Stale playback callback from background YouTube tab must be ignored while Tab 2 is active
            viewModel.setPlayingWebVideo(true, sourceTabId = ytTabId)
            assertFalse(viewModel.uiState.value.isPlayingWebVideo)
            assertTrue(ytTabId in viewModel.uiState.value.playingMediaByTab)
            assertFalse(otherTabId in viewModel.uiState.value.playingMediaByTab)

            // Even if foreground flag were accidentally true, switching back must trust Tab 2's session state
            viewModel.setPlayingWebVideo(true)
            viewModel.selectTab(ytTabId)
            assertTrue(ytTabId in viewModel.uiState.value.playingMediaByTab)
            assertFalse(otherTabId in viewModel.uiState.value.playingMediaByTab)

            // Notification must stay locked to YouTube, not Vegamoviez
            val ytMedia = viewModel.uiState.value.playingMediaByTab[ytTabId]!!
            host.syncFromViewModel(
                appContext = context,
                activeTabId = otherTabId,
                isViewingWeb = true,
                isPlayingWebVideo = true,
                currentUrl = "https://vegamoviez.im/",
                webPageTitle = "Vegamoviez",
                backgroundMediaPlaybackEnabled = true,
                playingMediaByTab = mapOf(ytTabId to ytMedia),
                eligibleBackgroundTabIds = setOf(ytTabId),
                tabPreviews = emptyMap()
            )

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notification = requireNotNull(
                Shadows.shadowOf(nm).getNotification(WebMediaSessionController.NOTIFICATION_ID)
            )
            val inflated = notification.contentView.apply(context, FrameLayout(context))
            val titleView = inflated.findViewById<android.widget.TextView>(R.id.media_notif_title)
            val ytBadge = inflated.findViewById<ImageView>(R.id.media_notif_youtube_logo)
            assertEquals("Ice Age: Boiling Point", titleView.text.toString())
            assertEquals(View.VISIBLE, ytBadge.visibility)
        } finally {
            viewModel.shutdownAppCompletely()
            host.shutdownEverything(context)
        }
    }
}
