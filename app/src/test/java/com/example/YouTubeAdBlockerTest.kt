package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.ui.BrowserUiState
import com.example.ui.SettingsScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YouTubeAdBlockerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun setUp() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun `youtube ad blocker always runs even when all general blockers are disabled`() {
        // Turn off every general blocker category
        ContentBlockerEngine.setAdBlockerEnabled(false)
        ContentBlockerEngine.setTrackerBlockerEnabled(false)
        ContentBlockerEngine.setMalwareBlockerEnabled(false)
        ContentBlockerEngine.setPopupBlockerEnabled(false)

        val ytPage = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"

        // First-party YouTube ad endpoints must still be blocked
        val adEndpoints = listOf(
            "https://ads.youtube.com/api/v1/ads.js",
            "https://m.youtube.com/api/stats/ads?adformat=1",
            "https://m.youtube.com/get_midroll_info?ei=abc",
            "https://www.youtube.com/ptracking?video_id=123",
            "https://www.youtube.com/ad_data_204?v=1",
            "https://www.youtube.com/youtubei/v1/player/ad_break",
            "https://www.youtube.com/pagead/adview?ai=123"
        )
        adEndpoints.forEach { endpoint ->
            val decision = ContentBlockerEngine.shouldBlockResource(endpoint, ytPage)
            assertNotNull("Expected YouTube ad endpoint to be blocked even with blockers OFF: $endpoint", decision)
            assertEquals(BlockerCategory.ADS, decision?.category)
        }

        // Third-party YouTube video ad endpoints & googlevideo ad streams must still be blocked on YouTube
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                "https://googleads.g.doubleclick.net/pagead/id",
                ytPage
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                "https://rr2---sn-4g5e6nzz.googlevideo.com/videoplayback?expire=999&oad=1",
                ytPage
            )?.category
        )

        // YouTube ad-click redirects blocked while description links remain allowed
        assertNotNull(
            ContentBlockerEngine.shouldBlockNavigation(
                "https://www.googleadservices.com/pagead/aclk?sa=L",
                ytPage
            )
        )
        assertNull(
            ContentBlockerEngine.shouldBlockNavigation(
                "https://github.com/trending",
                ytPage
            )
        )

        // Non-YouTube pages still respect general Ad Blocker = OFF
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                "https://googleads.g.doubleclick.net/pagead/id",
                "https://news.example.com/article"
            )
        )
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                "https://news.example.com/article"
            )
        )

        assertTrue(ContentBlockerEngine.state.value.blockedYouTubeAdsCount >= 9)
    }

    @Test
    fun `youtube ad blocker preserves real youtube video streams thumbnails scripts and core apis`() {
        val ytPage = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
        val legitimateUrls = listOf(
            "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback?expire=999&itag=18",
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            "https://s.ytimg.com/yts/jsbin/player-ias.vflset/en_US/base.js",
            "https://yt3.ggpht.com/ytc/avatar=s88",
            "https://m.youtube.com/youtubei/v1/player?prettyPrint=false",
            "https://m.youtube.com/youtubei/v1/next?prettyPrint=false",
            "https://m.youtube.com/youtubei/v1/browse?prettyPrint=false",
            "https://m.youtube.com/api/timedtext?v=dQw4w9WgXcQ&lang=en",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/abc123"
        )

        legitimateUrls.forEach { safeUrl ->
            assertNull("Must NOT block legitimate YouTube asset/API: $safeUrl", ContentBlockerEngine.shouldBlockResource(safeUrl, ytPage))
            assertNull("YouTubeAdBlocker must NOT flag legitimate URL: $safeUrl", YouTubeAdBlocker.shouldBlockRequest(safeUrl, ytPage))
        }

        // Script stays scoped to YouTube hosts and strips ad payloads via fetch, XHR, JSON.parse & global guards
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("adPlacements"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("playerAds"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("adSlots"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("ytd-ad-slot-renderer"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("ytm-ad-slot-renderer"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("XMLHttpRequest"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("JSON.parse"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("ytInitialPlayerResponse"))
        assertTrue(YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS.contains("webkit-media-controls-start-playback-button"))

        assertNotNull(
            YouTubeAdBlocker.shouldBlockRequest("https://imasdk.googleapis.com/js/sdkloader/ima3.js", ytPage)
        )
        assertNotNull(
            YouTubeAdBlocker.shouldBlockRequest("https://rr1---sn-4g5e.googlevideo.com/videoplayback?expire=999&ad_cpn=xyz", ytPage)
        )
        assertTrue(
            YouTubeAdBlocker.isEssentialNonAdYouTubeRequest("https://jnn-pa.googleapis.com/\$rpc/google.internal.waa.v1.Waa/Create", ytPage)
        )
        assertTrue(
            YouTubeAdBlocker.isEssentialNonAdYouTubeRequest("https://rr1---sn-4g5e.googlevideo.com/videoplayback?expire=999&itag=18", ytPage)
        )
    }

    @Test
    fun `ads blocker settings screen shows always-active youtube ad blocker card`() {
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
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_menu_ads_blocker"))
        composeRule.onNodeWithTag("settings_menu_ads_blocker").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_subpage_ads_blocker").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_list").performScrollToNode(hasTestTag("blocker_youtube_always_on_card"))
        composeRule.onNodeWithTag("blocker_youtube_always_on_card").assertIsDisplayed()
    }
}
