package com.example

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.example.data.BrowserPreferencesStore
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.SettingsMenuPage
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import android.view.View
import android.webkit.WebSettings
import android.webkit.WebView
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

        // Shorts horizontal row on watch pages with medium-sized 9:16 cards while preserving native Home Shorts grid
        assertTrue(script.contains("flex-wrap: nowrap !important"))
        assertTrue(script.contains("overflow-x: auto !important"))
        assertTrue(script.contains("reel-shelf-items"))
        assertTrue(script.contains("flex: 0 0 136px !important"))
        assertTrue(script.contains("width: 136px !important"))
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
        assertTrue(script.contains("width: 138px !important"))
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

        // Single-row horizontal Shorts shelf at YouTube Home (handling both ytm-reel-shelf-renderer and grid-shelf-view-model)
        val homeJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/")
        assertNotNull(homeJs)
        val homeScript = homeJs!!
        assertTrue(homeScript.contains("html:not(.browson-yt-shorts) ytm-reel-shelf-renderer .reel-shelf-items"))
        assertTrue(homeScript.contains("[data-browson-shorts-track=\"1\"]"))
        assertTrue(homeScript.contains("[data-browson-shorts-flatten=\"1\"]"))
        assertTrue(homeScript.contains("[data-browson-shorts-card=\"1\"]"))
        assertTrue(homeScript.contains("grid-shelf-view-model"))
        assertTrue(homeScript.contains("ytm-rich-section-renderer"))
        assertTrue(homeScript.contains("applyShortsAndCards()"))

        // Blocked top ad wrappers collapse cleanly without leaving blank vertical space
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("collapseEmptyAdWrappers"))
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains(":has(> ins.adsbygoogle:only-child)"))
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
}
