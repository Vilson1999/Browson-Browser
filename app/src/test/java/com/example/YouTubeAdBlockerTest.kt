package com.example

import android.content.Context
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.network.WebViewDnsResolver
import com.example.ui.BrowserScreen
import com.example.ui.BrowserUiState
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.components.MenuBottomSheet
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouTubeAdBlockerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    private fun fakeRequest(
        url: String,
        isMainFrame: Boolean = false,
        headers: Map<String, String> = mapOf("Sec-Fetch-Dest" to "script")
    ): WebResourceRequest = object : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)
        override fun isForMainFrame(): Boolean = isMainFrame
        override fun isRedirect(): Boolean = false
        override fun hasGesture(): Boolean = false
        override fun getMethod(): String = "GET"
        override fun getRequestHeaders(): Map<String, String> = headers
    }

    private fun findWebView(root: View?): WebView? {
        if (root is WebView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    @Test
    fun `youtube ad blocker blocks youtube ads without breaking streaming or login`() {
        val ytWatch = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"

        // Blocks YouTube ad endpoints & external ad domains when inside YouTube
        val blockedUrls = listOf(
            "https://googleads.g.doubleclick.net/pagead/viewthroughconversion/123",
            "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            "https://www.googleadservices.com/pagead/aclk?sa=L",
            "https://m.youtube.com/pagead/interaction/?ai=1",
            "https://www.youtube.com/api/stats/ads?ns=yt",
            "https://www.youtube.com/api/stats/atr?ns=yt",
            "https://www.youtube.com/ptracking?ptk=123",
            "https://www.youtube.com/get_midroll_info?v=abc",
            "https://m.youtube.com/youtubei/v1/player/ad_break?key=AIzaTest",
            "https://www.youtube.com/get_video_info?video_id=abc&adformat=1_2_1"
        )
        blockedUrls.forEach { adUrl ->
            val resp = YouTubeAdBlocker.shouldInterceptRequest(fakeRequest(adUrl), ytWatch)
            assertNotNull("Expected YouTube ad request to be blocked: $adUrl", resp)
            assertEquals(200, resp!!.statusCode)
        }

        // Never breaks video streaming segments, player API, thumbnails, or Google sign-in
        val safeStreamingAndAuthUrls = listOf(
            "https://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1700000&itag=18",
            "https://m.youtube.com/youtubei/v1/player?key=AIzaTest",
            "https://m.youtube.com/youtubei/v1/next?key=AIzaTest",
            "https://m.youtube.com/youtubei/v1/browse?key=AIzaTest",
            "https://www.youtube.com/s/player/abc123/player_ias.vflset/en_US/base.js",
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg",
            "https://accounts.google.com/ServiceLogin?service=youtube"
        )
        safeStreamingAndAuthUrls.forEach { safeUrl ->
            assertNull(
                "Must NEVER block essential YouTube video/player/auth request: $safeUrl",
                YouTubeAdBlocker.shouldInterceptRequest(fakeRequest(safeUrl), ytWatch)
            )
        }
    }

    @Test
    fun `youtube ad blocker activates strictly on youtube and stays inactive elsewhere`() {
        val nonYouTubePages = listOf(
            "https://www.bbc.com/news",
            "https://www.google.com/search?q=news",
            "https://example.com/",
            "https://accounts.youtube.com/accounts/SetSID"
        )

        nonYouTubePages.forEach { page ->
            assertFalse(YouTubeAdBlocker.isAdRequest("https://googleads.g.doubleclick.net/pagead/id", page))
            assertNull(YouTubeAdBlocker.shouldInterceptRequest(fakeRequest("https://m.youtube.com/pagead/interaction"), page))
            assertNull(YouTubeAdBlocker.buildYouTubeAdBlockJs(page))
        }

        val ytJs = YouTubeAdBlocker.buildYouTubeAdBlockJs("https://m.youtube.com/")
        assertNotNull(ytJs)
        val script = ytJs!!
        assertTrue(script.contains("adPlacements"))
        assertTrue(script.contains("ytp-ad-skip-button"))
        assertTrue(script.contains("ytInitialPlayerResponse"))
        assertTrue(script.contains("XMLHttpRequest"))
        assertTrue(script.contains("JSON.parse"))
        assertTrue(script.contains("#movie_player.ad-showing video"))
        assertTrue(script.contains("playbackRate = 16"))
        assertTrue(script.contains("cleanedNodes"))
        assertTrue(script.contains("SKIP_SUBTREE_KEYS"))
        assertTrue(script.contains("attachPlayerObserver"))
        assertFalse(script.contains("setInterval(handlePlayerAds"))
        assertFalse(script.contains("'timeupdate'"))
    }

    @Test
    fun `other browser and system blockers are bypassed completely on youtube`() {
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        val ytPage = "https://m.youtube.com/watch?v=test123"
        val initialAdsCount = ContentBlockerEngine.state.value.blockedAdsCount

        // Generic ContentBlockerEngine methods must stand down for YouTube
        assertNull(
            ContentBlockerEngine.shouldInterceptWebResource(
                fakeRequest("https://googleads.g.doubleclick.net/pagead/id", headers = mapOf("Referer" to ytPage)),
                ytPage
            )
        )
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://www.googleadservices.com/pagead/aclk", ytPage))
        assertNull(ContentBlockerEngine.buildCosmeticFilterJs(ytPage))
        assertEquals(initialAdsCount, ContentBlockerEngine.state.value.blockedAdsCount)

        // Meanwhile non-YouTube sites still use ContentBlockerEngine as expected
        assertNotNull(
            ContentBlockerEngine.shouldInterceptWebResource(
                fakeRequest("https://googleads.g.doubleclick.net/pagead/id"),
                "https://www.bbc.com/news"
            )
        )

        // Verify live WebViewClient inside BrowserScreen on YouTube runs ONLY YouTubeAdBlocker and not browser/DNS blockers
        var rootView: View? = null
        var browserAdsCounter = 0
        var browserDnsCounter = 0
        composeRule.setContent {
            rootView = androidx.compose.ui.platform.LocalView.current
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                BrowserScreen(
                    url = ytPage,
                    navigationTriggerId = 1L,
                    adBlockEnabled = true,
                    dnsProvider = DnsProvider.CLOUDFLARE,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onAdBlocked = { browserAdsCounter++ },
                    onDnsBlocked = { browserDnsCounter++ },
                    onClose = {}
                )
            }
        }
        composeRule.waitForIdle()
        val webView = findWebView(rootView)
        assertNotNull(webView)
        val client = Shadows.shadowOf(webView!!).webViewClient

        // 1. Third-party non-YT host like analytics / scorecard is NOT blocked by browser blocker inside YouTube
        val analyticsResp = client.shouldInterceptRequest(
            webView,
            fakeRequest("https://sb.scorecardresearch.com/beacon.js", headers = mapOf("Referer" to ytPage, "Sec-Fetch-Dest" to "script"))
        )
        assertNull("Browser tracker blocker must not run inside YouTube", analyticsResp)

        // 2. YouTube ad IS blocked silently by YouTubeAdBlocker without incrementing browser blocker stats
        val ytAdResp = client.shouldInterceptRequest(
            webView,
            fakeRequest("https://googleads.g.doubleclick.net/pagead/id", headers = mapOf("Referer" to ytPage, "Sec-Fetch-Dest" to "script"))
        )
        assertNotNull(ytAdResp)
        assertEquals(200, ytAdResp!!.statusCode)
        assertEquals(0, browserAdsCounter)
        assertEquals(0, browserDnsCounter)
    }

    @Test
    fun `no youtube ad blocker menu or text appears anywhere in browser settings or menu`() {
        val stringsXml = context.assets // verify string resources do not expose any youtube ads blocker copy
        val resIds = listOf(
            R.string.settings_ads_blocker,
            R.string.settings_ads_blocker_desc,
            R.string.settings_saved_logins
        )
        resIds.forEach { id ->
            val txt = context.getString(id).lowercase()
            assertFalse("Unexpected YouTube ad blocker text in string resource: $txt", txt.contains("youtube"))
        }

        composeRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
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
        assertTrue(composeRule.onAllNodesWithText("YouTube", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun `document start script origins googlevideo ad params and referer resolution work cleanly`() {
        val docStart = YouTubeAdBlocker.buildDocumentStartScript()
        assertTrue(docStart.contains("/youtubei/v1/get_watch"))
        assertTrue(docStart.contains("/youtubei/v1/reel/"))
        assertTrue(docStart.contains("bootstrapPlayerResponse"))
        assertTrue(docStart.contains("Response.prototype.json"))
        assertTrue(docStart.contains("sendBeacon"))
        assertTrue(docStart.contains("skipActiveShortsAdIfAny"))
        assertTrue(docStart.contains("ensureAdStyleInjected"))
        assertTrue(docStart.contains("cleanedNodes"))
        assertTrue(docStart.contains("SKIP_SUBTREE_KEYS"))
        assertTrue(docStart.contains("attachPlayerObserver"))
        assertFalse(docStart.contains("setInterval(handlePlayerAds"))
        assertFalse(docStart.contains("'timeupdate'"))

        assertTrue(YouTubeAdBlocker.DOCUMENT_START_ORIGINS.contains("https://*.youtube.com"))
        assertTrue(YouTubeAdBlocker.DOCUMENT_START_ORIGINS.contains("https://youtube.com"))

        val ytWatch = "https://m.youtube.com/watch?v=abc123"
        assertNotNull(
            YouTubeAdBlocker.shouldInterceptRequest(
                fakeRequest("https://rr3---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1700000&adformat=1_2_1"),
                ytWatch
            )
        )
        assertNotNull(
            YouTubeAdBlocker.shouldInterceptRequest(
                fakeRequest("https://rr3---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1700000&oad=1"),
                ytWatch
            )
        )
        assertNull(
            YouTubeAdBlocker.shouldInterceptRequest(
                fakeRequest("https://rr3---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=1700000&itag=18"),
                ytWatch
            )
        )

        val resolved = ContentBlockerEngine.resolveEffectivePageUrl(
            "https://www.google.com/",
            mapOf("Referer" to "https://m.youtube.com/watch?v=abc")
        )
        assertEquals("https://m.youtube.com/watch?v=abc", resolved)
    }
}
