package com.example

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.ContentBlockerEngine
import com.example.model.BrowserToolCatalog
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.ui.BrowserUiState
import com.example.ui.BrowserViewModel
import com.example.ui.PrivacyDashboardScreen
import com.example.ui.SettingsMenuPage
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BrowserSiteAuditAndDashboardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun setUp() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun `youtube vegamovies and sarkariresult blocking works across all ad blocker modes and shields`() {
        // --- NORMAL MODE (EasyList + Trackers + Malware + Popups) ---
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)

        // YouTube: watch page & video CDN allowed, 1st-party ads.youtube.com & doubleclick blocked
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://rr1---sn-4g5e6nsz.googlevideo.com/videoplayback",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
            )
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://ads.youtube.com/api/v1/ads.js",
                pageUrl = "https://www.youtube.com/watch?v=abc"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/id",
                pageUrl = "https://m.youtube.com/watch?v=abc"
            )?.category
        )

        // Vegamovies: popup scripts blocked as subresources AND main-frame popup navigations
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://vegamovies.rs/wp-content/themes/app.css",
                pageUrl = "https://vegamovies.rs/"
            )
        )
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://c1.popads.net/pop.js",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://propellerads.com/tag.min.js",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockNavigation(
                targetUrl = "https://adsterra.com/direct-link/123",
                currentPageUrl = "https://vegamovies.rs/"
            )?.category
        )

        // SarkariResult: AdSense + trackers blocked
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                pageUrl = "https://www.sarkariresult.com/"
            )?.category
        )
        assertEquals(
            BlockerCategory.TRACKERS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.google-analytics.com/analytics.js",
                pageUrl = "https://www.sarkariresult.com/"
            )?.category
        )

        // --- HIGH MODE (Normal + High across all 4 categories) ---
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)

        // YouTube 1st-party midroll / ptracking / player ad_break / api/stats/ads endpoints blocked
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.youtube.com/api/stats/ads?adformat=1",
                pageUrl = "https://www.youtube.com/watch?v=123"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://m.youtube.com/get_midroll_info?v=123",
                pageUrl = "https://m.youtube.com/watch?v=123"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.youtube.com/ptracking?video_id=123",
                pageUrl = "https://www.youtube.com/watch?v=123"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.youtube.com/youtubei/v1/player/ad_break",
                pageUrl = "https://www.youtube.com/watch?v=123"
            )?.category
        )

        // SarkariResult uBlock ad networks (MGID, FundingChoices)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://jsc.mgid.com/s/a/sarkariresult.js",
                pageUrl = "https://www.sarkariresult.com/"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://fundingchoicesmessages.google.com/i/pub-1",
                pageUrl = "https://www.sarkariresult.com/"
            )?.category
        )

        // --- EXTREME MODE (uBlock + EasyList + AdGuard) ---
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)

        // YouTube ad_data_204 & Vegamovies AdGuard extreme streaming networks
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.youtube.com/ad_data_204?v=1",
                pageUrl = "https://www.youtube.com/watch?v=1"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.effectivegatecpm.com/x9/invoke.js",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.highperformanceformat.com/abc/invoke.js",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://cdn.monetag.com/tag.js",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://onclickmega.com/afu.php",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://wayfarerorthodox.com/afu.php",
                pageUrl = "https://vegamovies.rs/"
            )?.category
        )

        // Security / Malware protection
        assertEquals(
            BlockerCategory.MALWARE,
            ContentBlockerEngine.shouldBlockMainFrameSecurity("https://phishing.example.invalid/login")?.category
        )

        // Fallback WebViewAdBlocker stays aligned for YouTube, SarkariResult & Vegamovies
        assertTrue(WebViewAdBlocker.isBlockedRequest("https://ads.youtube.com/pagead.js", "ads.youtube.com", "www.youtube.com"))
        assertTrue(WebViewAdBlocker.isBlockedRequest("https://www.effectivegatecpm.com/x.js", "www.effectivegatecpm.com", "vegamovies.rs"))
        assertTrue(WebViewAdBlocker.isBlockedRequest("https://jsc.mgid.com/a.js", "jsc.mgid.com", "www.sarkariresult.com"))
    }

    @Test
    fun `live privacy telemetry events track ads trackers malware popups dns and reset together`() {
        val viewModel = BrowserViewModel()
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)

        ContentBlockerEngine.shouldBlockResource("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://www.sarkariresult.com/")
        ContentBlockerEngine.shouldBlockResource("https://connect.facebook.net/en_US/fbevents.js", "https://www.sarkariresult.com/")
        ContentBlockerEngine.shouldBlockMainFrameSecurity("https://phishing.example.invalid/login")
        ContentBlockerEngine.shouldBlockNavigation("https://popads.net/win", "https://vegamovies.rs/")
        ContentBlockerEngine.recordFallbackAdBlocked("wayfarerorthodox.com", "vegamovies.rs", "WebViewAdBlocker")
        ContentBlockerEngine.recordDnsBlockedEvent("doubleclick.net", "m.youtube.com", DnsProvider.ADGUARD.label)
        viewModel.incrementDnsBlocked()

        val state = ContentBlockerEngine.state.value
        assertEquals(2, state.blockedAdsCount)
        assertEquals(1, state.blockedTrackersCount)
        assertEquals(1, state.blockedMalwareCount)
        assertEquals(1, state.blockedPopupsCount)
        assertEquals(5, state.totalBlockedCount)
        assertEquals(6, state.recentBlockedEvents.size)
        assertEquals("DNS", state.recentBlockedEvents.first().categoryLabel)
        assertEquals(1, viewModel.uiState.value.dnsBlockedCount)

        // Clearing browsing data resets both ViewModel DNS/ad counters AND ContentBlockerEngine counters/events
        viewModel.clearBrowsingData()
        assertEquals(0, viewModel.uiState.value.dnsBlockedCount)
        assertEquals(0, viewModel.uiState.value.adsBlockedCount)
        assertEquals(0, ContentBlockerEngine.state.value.totalBlockedCount)
        assertTrue(ContentBlockerEngine.state.value.recentBlockedEvents.isEmpty())
    }

    @Test
    fun `menus tool catalog viewmodel navigation and dns providers operate cleanly`() {
        val viewModel = BrowserViewModel()

        // Privacy dashboard tool exists in catalog and available toolbar tools
        assertTrue(BrowserToolCatalog.ALL_TOOLS.any { it.id == "privacy_dashboard" })
        assertTrue("privacy_dashboard" in BrowserToolCatalog.DEFAULT_AVAILABLE_TOOLBAR_IDS)

        // Navigation helpers open Privacy Dashboard or Settings subpage cleanly
        viewModel.openPrivacyDashboardScreen()
        assertTrue(viewModel.uiState.value.showPrivacyDashboardScreen)
        assertFalse(viewModel.uiState.value.showSettingsScreen)

        viewModel.openSettingsScreen(SettingsMenuPage.DNS)
        assertTrue(viewModel.uiState.value.showSettingsScreen)
        assertFalse(viewModel.uiState.value.showPrivacyDashboardScreen)
        assertEquals(SettingsMenuPage.DNS, viewModel.uiState.value.initialSettingsSubPage)

        viewModel.closeSettingsScreen()
        assertFalse(viewModel.uiState.value.showSettingsScreen)
        assertNull(viewModel.uiState.value.initialSettingsSubPage)

        // Switch across all built-in DNS providers cleanly
        DnsProvider.entries.forEach { provider ->
            viewModel.setDnsProvider(provider)
            assertEquals(provider, viewModel.uiState.value.dnsProvider)
            assertEquals(provider.label, viewModel.uiState.value.activeDnsLabel)
        }
    }

    @Test
    fun `privacy dashboard ui renders real time metrics switches modes and resets cleanly`() {
        val viewModel = BrowserViewModel()
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)

        var adBlockerSettingsOpened = false
        var dnsSettingsOpened = false
        var backClosed = false

        composeTestRule.setContent {
            val uiState by viewModel.uiState.collectAsState()
            val blockerState by ContentBlockerEngine.state.collectAsState()
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                PrivacyDashboardScreen(
                    uiState = uiState,
                    blockerState = blockerState,
                    onToggleAdBlocker = {
                        ContentBlockerEngine.setAdBlockerEnabled(it)
                        viewModel.setAdBlockEnabled(it)
                    },
                    onSelectAdBlockerMode = { ContentBlockerEngine.setAdBlockerMode(it) },
                    onToggleTrackerBlocker = { ContentBlockerEngine.setTrackerBlockerEnabled(it) },
                    onToggleMalwareBlocker = { ContentBlockerEngine.setMalwareBlockerEnabled(it) },
                    onTogglePopupBlocker = { ContentBlockerEngine.setPopupBlockerEnabled(it) },
                    onSyncFiltersNow = {},
                    onResetStats = { viewModel.resetPrivacyStats() },
                    onOpenAdBlockerSettings = { adBlockerSettingsOpened = true },
                    onOpenDnsSettings = { dnsSettingsOpened = true },
                    onClose = { backClosed = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_dashboard_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_hero_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_breakdown_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_total_blocked_value").assertTextEquals("0")

        // Real-time update as blocks occur
        ContentBlockerEngine.shouldBlockResource("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://www.sarkariresult.com/")
        ContentBlockerEngine.shouldBlockResource("https://www.google-analytics.com/analytics.js", "https://www.sarkariresult.com/")
        viewModel.incrementDnsBlocked()
        ContentBlockerEngine.recordDnsBlockedEvent("doubleclick.net", "m.youtube.com", "AdGuard DNS")
        viewModel.recordResolvedDns("www.youtube.com", "142.250.183.46", 24L)

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("privacy_total_blocked_value").assertTextEquals("3")

        // Toggle Tracker switch off via UI
        composeTestRule.onNodeWithTag("privacy_dashboard_list")
            .performScrollToNode(hasTestTag("privacy_card_trackers"))
        composeTestRule.onNodeWithTag("privacy_card_trackers").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("privacy_switch_trackers").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertFalse(ContentBlockerEngine.state.value.trackerBlockerEnabled)

        // Scroll to Filter Strength card and switch Ad Blocker Mode -> Extreme
        composeTestRule.onNodeWithTag("privacy_dashboard_list")
            .performScrollToNode(hasTestTag("privacy_dns_card"))
        composeTestRule.onNodeWithTag("privacy_mode_extreme").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(AdBlockerMode.EXTREME, ContentBlockerEngine.state.value.adBlockerMode)

        // Removed DNS/security submenu and live protection sections must not be rendered
        composeTestRule.onNodeWithTag("privacy_open_adblocker_settings_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("privacy_open_dns_settings_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("privacy_live_events_section").assertDoesNotExist()
        assertFalse(adBlockerSettingsOpened)
        assertFalse(dnsSettingsOpened)
        // Filter/rule counts must not appear in Privacy Dashboard / Settings
        composeTestRule.onNodeWithText("rules", substring = true, ignoreCase = true).assertDoesNotExist()

        // Reset stats returns counter to 0
        composeTestRule.onNodeWithTag("privacy_dashboard_reset_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0, ContentBlockerEngine.state.value.totalBlockedCount)
        assertEquals(0, viewModel.uiState.value.dnsBlockedCount)
        composeTestRule.onNodeWithTag("privacy_dashboard_list")
            .performScrollToNode(hasTestTag("privacy_hero_card"))
        composeTestRule.onNodeWithTag("privacy_total_blocked_value").performScrollTo().assertTextEquals("0")

        // Back button invokes onClose
        composeTestRule.onNodeWithTag("privacy_dashboard_back_button").performClick()
        assertTrue(backClosed)
    }

    @Test
    fun `menu bottom sheet exposes privacy dashboard shortcut`() {
        var menuPrivacyClicked = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                MenuBottomSheet(
                    themeMode = ThemeMode.LIGHT,
                    onThemeModeChange = {},
                    onAddSpeedDial = {},
                    onOpenSettings = {},
                    onOpenBookmarks = {},
                    onToolSelected = {},
                    onOpenPrivacyDashboard = { menuPrivacyClicked = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_privacy_dashboard_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("menu_stat_privacy_blocker").assertIsDisplayed().performClick()
        assertTrue(menuPrivacyClicked)
    }

    @Test
    fun `settings screen exposes privacy dashboard shortcut in main menu and security subpage`() {
        var settingsPrivacyClicked = false

        composeTestRule.setContent {
            BrowsonTheme(themeMode = ThemeMode.LIGHT) {
                SettingsScreen(
                    uiState = BrowserUiState(),
                    onBack = {},
                    onThemeModeChange = {},
                    onToggleMaterialDesignUi = {},
                    onToggleReduceAnimations = {},
                    onAnimationScaleChange = {},
                    onDefaultSearchEngineChange = {},
                    onToggleSearchSuggestions = {},
                    onToggleSpeedDialsOnHome = {},
                    onToggleBookmarksOnHome = {},
                    onToggleRecentOnHome = {},
                    onToggleHideAddressBarOnScroll = {},
                    onToggleHideToolbarOnScroll = {},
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
                    onResetAllSettings = {},
                    onOpenPrivacyDashboard = { settingsPrivacyClicked = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_menu_toolbar"))
        composeTestRule.onNodeWithTag("settings_menu_toolbar").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("toggle_toolbar_hide_on_scroll").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_menu_security"))
        composeTestRule.onNodeWithTag("settings_menu_security").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("security_open_privacy_dashboard_btn").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_menu_accessibility"))
        composeTestRule.onNodeWithTag("settings_menu_accessibility").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("settings_browser_text_zoom_chip_70").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_subpage_back_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasTestTag("settings_menu_privacy_dashboard"))
        composeTestRule.onNodeWithTag("settings_menu_privacy_dashboard").assertIsDisplayed().performClick()
        assertTrue(settingsPrivacyClicked)
    }
}
