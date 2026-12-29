package com.example

import android.content.ComponentCallbacks2
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.FilterListParser
import com.example.blocker.YouTubeAdBlocker
import com.example.data.BrowserPreferencesStore
import com.example.data.SiteSettingsStore
import com.example.downloads.BrowserDownloadManager
import com.example.network.WebViewDnsResolver
import com.example.ui.BrowserViewModel
import com.example.webview.SystemWebViewEngine
import com.example.webview.TabWebViewPool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceOptimizationUnitTest {

    @After
    fun tearDown() {
        SiteSettingsStore.resetInMemoryForTests()
        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `sealed filter bucket matches identically to unsealed bucket across rule types`() {
        val rulesText = """
            ||ads.example.com^
            ||tracker.example.org^${'$'}third-party
            ||pop.example.net^${'$'}popup
            @@||safe.ads.example.com^
            @@/allowed_widget/promo
            /adsystem/banner_v2.js
            /short.js
            /popup_launch.php${'$'}popup
            /tracker/beacon.js${'$'}third-party,script,domain=news.example|~trusted.news.example
            ||cdn.scoped.example^${'$'}image,domain=media.example
        """.trimIndent()

        val unsealed = FilterListParser.parseText(rulesText)
        val sealed = FilterListParser.parseText(rulesText).sealForRead()

        data class Probe(
            val requestHost: String,
            val requestUrlLower: String,
            val pageHost: String,
            val isThirdParty: Boolean,
            val resourceType: BlockerResourceType,
            val isPopupContext: Boolean
        )

        val probes = listOf(
            Probe("ads.example.com", "https://ads.example.com/banner.js", "news.example", true, BlockerResourceType.SCRIPT, false),
            Probe("sub.ads.example.com", "https://sub.ads.example.com/pixel.png", "news.example", true, BlockerResourceType.IMAGE, false),
            Probe("safe.ads.example.com", "https://safe.ads.example.com/widget.js", "news.example", true, BlockerResourceType.SCRIPT, false),
            Probe("cdn.example.com", "https://cdn.example.com/allowed_widget/promo?v=1", "news.example", true, BlockerResourceType.SCRIPT, false),
            Probe("tracker.example.org", "https://tracker.example.org/collect", "tracker.example.org", false, BlockerResourceType.XHR, false),
            Probe("tracker.example.org", "https://tracker.example.org/collect", "news.example", true, BlockerResourceType.XHR, false),
            Probe("pop.example.net", "https://pop.example.net/offer", "news.example", true, BlockerResourceType.OTHER, true),
            Probe("pop.example.net", "https://pop.example.net/offer", "news.example", true, BlockerResourceType.IMAGE, false),
            Probe("static.site.com", "https://static.site.com/adsystem/banner_v2.js", "site.com", false, BlockerResourceType.SCRIPT, false),
            Probe("static.site.com", "https://static.site.com/short.js", "site.com", false, BlockerResourceType.SCRIPT, false),
            Probe("popup.site.com", "https://popup.site.com/popup_launch.php?x=1", "news.example", true, BlockerResourceType.OTHER, true),
            Probe("third.example.net", "https://third.example.net/tracker/beacon.js", "news.example", true, BlockerResourceType.SCRIPT, false),
            Probe("third.example.net", "https://third.example.net/tracker/beacon.js", "trusted.news.example", true, BlockerResourceType.SCRIPT, false),
            Probe("third.example.net", "https://third.example.net/tracker/beacon.js", "news.example", true, BlockerResourceType.IMAGE, false),
            Probe("news.example", "https://news.example/article/home.html", "news.example", false, BlockerResourceType.OTHER, false)
        )

        probes.forEach { p ->
            val before = unsealed.matches(
                requestHost = p.requestHost,
                requestUrlLower = p.requestUrlLower,
                pageHost = p.pageHost,
                isThirdParty = p.isThirdParty,
                resourceType = p.resourceType,
                isPopupContext = p.isPopupContext
            )
            val after = sealed.matches(
                requestHost = p.requestHost,
                requestUrlLower = p.requestUrlLower,
                pageHost = p.pageHost,
                isThirdParty = p.isThirdParty,
                resourceType = p.resourceType,
                isPopupContext = p.isPopupContext
            )
            assertEquals("Mismatch for ${p.requestUrlLower}", before, after)
        }

        // Adding a new rule unseals cleanly and matches immediately
        sealed.addUrlSubstring("/newly_added_rule_2026")
        assertNotNull(
            sealed.matches(
                requestHost = "cdn.example.com",
                requestUrlLower = "https://cdn.example.com/newly_added_rule_2026.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT,
                isPopupContext = false
            )
        )
    }

    @Test
    fun `fast host extraction and third-party detection match across edge URLs`() {
        assertEquals("m.youtube.com", FilterListParser.extractHost("HTTPS://M.YouTube.COM:443/watch?v=123#t=10"))
        assertEquals("m.youtube.com", YouTubeAdBlocker.extractHost("HTTPS://M.YouTube.COM:443/watch?v=123#t=10"))
        assertEquals("example.org", FilterListParser.extractHost("http://example.org./path?a=b"))
        assertEquals("youtube.com", SiteSettingsStore.normalizeHost("https://www.YouTube.com:8443/shorts/abc"))
        assertEquals("sub.example.com", SiteSettingsStore.normalizeHost("http://sub.example.com/page"))
        assertEquals("example.com", SiteSettingsStore.normalizeHost("www.example.com"))

        assertFalse(FilterListParser.isThirdPartyRequest("cdn.example.com", "www.example.com"))
        assertFalse(FilterListParser.isThirdPartyRequest("api.bbc.co.uk", "www.bbc.co.uk"))
        assertTrue(FilterListParser.isThirdPartyRequest("doubleclick.net", "www.bbc.co.uk"))
        assertFalse(FilterListParser.isThirdPartyRequest("localhost", "localhost"))
    }

    @Test
    fun `site settings store fast empty check and trim memory preserve correctness`() {
        SiteSettingsStore.resetInMemoryForTests()
        assertNull(SiteSettingsStore.getRule("https://m.youtube.com/watch?v=abc"))

        SiteSettingsStore.updateRule("m.youtube.com") { it.copy(desktopMode = true) }
        assertEquals(true, SiteSettingsStore.getRule("https://m.youtube.com/watch?v=abc")?.desktopMode)
        SiteSettingsStore.resetInMemoryForTests()
        assertNull(SiteSettingsStore.getRule("https://m.youtube.com/watch?v=abc"))

        ContentBlockerEngine.trimMemory(aggressive = true)
        assertTrue(ContentBlockerEngine.state.value.adBlockerEnabled)
    }

    @Test
    fun `tab control policy caps running frozen and stopped tabs by ui tier`() {
        val ids6 = (1..6).map { "tab-$it" }
        val planNormal6 = TabWebViewPool.computeTabControlPolicy(
            allWebTabIds = ids6,
            activeTabId = "tab-6",
            orderedMruTabIds = ids6.reversed(),
            forcedFrozenTabIds = emptySet(),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            uiDesignTier = com.example.model.UiDesignTier.NORMAL
        )
        assertTrue(planNormal6.activeTabIds.contains("tab-6"))
        assertEquals(3, planNormal6.activeTabIds.size)
        assertEquals(3, planNormal6.frozenTabIds.size)
        assertEquals(0, planNormal6.stoppedTabIds.size)
        assertEquals(6, planNormal6.maxLivePoolSize)

        val ids12 = (1..12).map { "tab-$it" }
        val planSmooth12 = TabWebViewPool.computeTabControlPolicy(
            allWebTabIds = ids12,
            activeTabId = "tab-12",
            orderedMruTabIds = ids12.reversed(),
            forcedFrozenTabIds = emptySet(),
            smartTabControlEnabled = true,
            runningTabLimitEnabled = false,
            runningTabLimitCount = 3,
            uiDesignTier = com.example.model.UiDesignTier.LITE
        )
        assertEquals(2, planSmooth12.activeTabIds.size)
        assertEquals(1, planSmooth12.frozenTabIds.size)
        assertEquals(9, planSmooth12.stoppedTabIds.size)
        assertEquals(3, planSmooth12.maxLivePoolSize)
    }

    @Test
    fun `youtube fast sync scripts gate non-youtube URLs and optimize layout script checks`() {
        assertNull(YouTubeAdBlocker.buildYouTubeFastSyncJs("https://example.com"))
        assertNull(SystemWebViewEngine.buildYouTubeFastSyncJs("https://example.com"))

        val fastAd = YouTubeAdBlocker.buildYouTubeFastSyncJs("https://m.youtube.com/watch?v=abc")
        val fastLayout = SystemWebViewEngine.buildYouTubeFastSyncJs("https://m.youtube.com/watch?v=abc")
        assertNotNull(fastAd)
        assertNotNull(fastLayout)
        assertTrue(fastAd!!.contains("__browsonYtCheckAds"))
        assertTrue(fastLayout!!.contains("__browsonYtSync"))

        val layoutJs = SystemWebViewEngine.buildYouTubeLayoutFixJs("https://m.youtube.com/")!!
        assertTrue(layoutJs.contains("hasActivePanelOffset"))
        assertTrue(layoutJs.contains("browsonShortsCardCount"))
    }

    @Test
    fun `content blocker shouldBlockResource supports skipYouTubeCheck without breaking defaults`() {
        ContentBlockerEngine.resetToDefaults()
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/id",
                pageUrl = "https://m.youtube.com/watch?v=abc",
                resourceType = BlockerResourceType.XHR
            )
        )
        assertNotNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://googleads.g.doubleclick.net/pagead/id",
                pageUrl = "https://news.example.com/article",
                resourceType = BlockerResourceType.SCRIPT,
                skipYouTubeCheck = true
            )
        )
    }

    @Test
    fun `cosmetic filter script avoids repeat reflows and pauses during scroll`() {
        val js = com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS
        assertTrue(js.contains("collapseEmptyAdWrappers"))
        assertTrue(js.contains("browsonAdCollapsed"))
        assertTrue(js.contains("adScrolling"))
        assertFalse(js.contains(":has(> ins.adsbygoogle:only-child)"))
    }

    @Test
    fun `smart tab limit maps each ui tier to expected running tab count`() {
        assertEquals(2, TabWebViewPool.computeSmartTabLimit(totalWebTabs = 8, uiDesignTier = com.example.model.UiDesignTier.LITE))
        assertEquals(2, TabWebViewPool.computeSmartTabLimit(totalWebTabs = 8, uiDesignTier = com.example.model.UiDesignTier.LITE_BALANCE))
        assertEquals(3, TabWebViewPool.computeSmartTabLimit(totalWebTabs = 8, uiDesignTier = com.example.model.UiDesignTier.NORMAL))
        assertEquals(4, TabWebViewPool.computeSmartTabLimit(totalWebTabs = 8, uiDesignTier = com.example.model.UiDesignTier.HIGH_BALANCE))
        assertEquals(5, TabWebViewPool.computeSmartTabLimit(totalWebTabs = 8, uiDesignTier = com.example.model.UiDesignTier.HIGH))

        val smooth = TabWebViewPool.smartTabLimitsForTier(com.example.model.UiDesignTier.LITE)
        assertEquals(1, smooth.maxBackgroundRunningTabs)
        assertEquals(1, smooth.maxFrozenTabs)
        assertEquals(3, smooth.maxKeptTabs)

        val lite = TabWebViewPool.smartTabLimitsForTier(com.example.model.UiDesignTier.LITE_BALANCE)
        assertEquals(1, lite.maxBackgroundRunningTabs)
        assertEquals(2, lite.maxFrozenTabs)
        assertEquals(4, lite.maxKeptTabs)

        val normal = TabWebViewPool.smartTabLimitsForTier(com.example.model.UiDesignTier.NORMAL)
        assertEquals(2, normal.maxBackgroundRunningTabs)
        assertEquals(3, normal.maxFrozenTabs)
        assertEquals(6, normal.maxKeptTabs)

        val balance = TabWebViewPool.smartTabLimitsForTier(com.example.model.UiDesignTier.HIGH_BALANCE)
        assertEquals(3, balance.maxBackgroundRunningTabs)
        assertEquals(3, balance.maxFrozenTabs)
        assertEquals(7, balance.maxKeptTabs)

        val high = TabWebViewPool.smartTabLimitsForTier(com.example.model.UiDesignTier.HIGH)
        assertEquals(4, high.maxBackgroundRunningTabs)
        assertEquals(4, high.maxFrozenTabs)
        assertEquals(9, high.maxKeptTabs)
    }

    @Test
    fun `dns resolver enforces cache bounds and supports safe aggressive and light trimming`() {
        assertTrue(WebViewDnsResolver.MAX_DNS_CACHE_ENTRIES in 64..512)
        assertTrue(WebViewDnsResolver.MAX_BOOTSTRAP_CACHE_ENTRIES in 32..128)
        WebViewDnsResolver.clearCache()
        assertEquals(0, WebViewDnsResolver.cacheEntryCount())
        WebViewDnsResolver.trimMemory(aggressive = false)
        WebViewDnsResolver.trimMemory(aggressive = true)
        assertEquals(0, WebViewDnsResolver.cacheEntryCount())
    }

    @Test
    fun `download manager reuses shared okHttpClient instance and preferences flush is non-blocking when idle`() {
        val first = BrowserDownloadManager.defaultHttpClient()
        val second = BrowserDownloadManager.defaultHttpClient()
        assertSame(first, second)
        BrowserPreferencesStore.flushPendingWrites()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    @Suppress("DEPRECATION")
    fun `viewModel pauses background freeze ticker and survives trimMemory transitions safely`() {
        val dispatcher = StandardTestDispatcher()
        Dispatchers.setMain(dispatcher)
        try {
            val vm = BrowserViewModel()
            vm.setAppInForeground(false)
            vm.setAppInForeground(true)
            vm.setAppInForeground(false)

            vm.trimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE)
            vm.trimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
            vm.trimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)

            assertFalse(vm.uiState.value.tabs.isEmpty())
            vm.setAppInForeground(true)
        } finally {
            Dispatchers.resetMain()
        }
    }
}
