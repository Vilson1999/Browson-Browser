package com.example

import com.example.blocker.AdultContentBlocker
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.model.BrowserToolCatalog
import com.example.ui.SettingsMenuPage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AdultBlockerTest {

    @Before
    fun setUp() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @After
    fun tearDown() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun adultBlocker_achievesHighRecallAcrossDomainsMirrorsTldsAndKeywords() {
        val adultUrls = listOf(
            "https://www.pornhub.com/",
            "https://m.xvideos.com/video123",
            "https://www.xnxx.com/",
            "https://xhamster.com/",
            "https://xhamster19.desi/videos/test",
            "https://redtube.com/",
            "https://youporn.com/",
            "https://spankbang.com/",
            "https://eporner.com/",
            "https://hqporner.com/",
            "https://chaturbate.com/",
            "https://stripchat.com/",
            "https://bongacams.com/",
            "https://onlyfans.com/creator",
            "https://fansly.com/",
            "https://nhentai.net/g/12345",
            "https://hanime.tv/",
            "https://rule34.xxx/",
            "https://missav.ws/",
            "https://javhd.com/",
            "https://brazzers.com/",
            "https://bangbros.com/",
            "https://literotica.com/",
            "https://adultfriendfinder.com/",
            "https://fetlife.com/",
            "https://candy.ai/",
            "https://clothoff.io/",
            "https://exoclick.com/banner.js",
            "https://juicyads.com/ad.js",
            "https://trafficjunky.net/promo.js",
            "https://example.xxx/",
            "https://videos.porn/",
            "https://live.sex/",
            "https://hub.adult/",
            "https://pornhub-mirror24.org/watch",
            "https://free-porn-videos.example.net/",
            "https://live-sex-cams.example.org/",
            "https://desisexhub.example.com/",
            "https://hot-nude-girls.example.net/",
            "https://best-escort-service.example.com/",
            "https://www.reddit.com/r/nsfw",
            "https://www.reddit.com/r/porn",
            "https://randomsite.example.com/free-porn-videos/watch",
            "https://randomsite.example.com/live-sex-cams/room"
        )

        val matchedCount = adultUrls.count { url ->
            AdultContentBlocker.matchUrl(url, isMainFrame = true) != null
        }
        val recall = matchedCount.toDouble() / adultUrls.size.toDouble()
        assertTrue(
            "Expected >= 95% adult detection rate, got $matchedCount/${adultUrls.size} ($recall)",
            recall >= 0.95
        )
    }

    @Test
    fun adultBlocker_avoidsFalsePositivesOnSafeAndLookalikeDomains() {
        val safeUrls = listOf(
            "https://www.google.com/search?q=sex+education",
            "https://www.bing.com/search?q=porn+addiction+help",
            "https://duckduckgo.com/?q=adult+learning+courses",
            "https://en.wikipedia.org/wiki/Human_sexuality",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://github.com/Vilson1999/Browson-Browser",
            "https://www.nhs.uk/live-well/sexual-health/",
            "https://www.cdc.gov/std/default.htm",
            "https://www.webmd.com/sex-relationships/default.htm",
            "https://www.bbc.com/news",
            "https://www.sussex.ac.uk/",
            "https://www.essex.gov.uk/",
            "https://middlesex.edu/",
            "https://www.unisex-hair.example.com/",
            "https://sextant.io/docs",
            "https://sextet-music.example.org/",
            "https://charles-dickens.example.com/",
            "https://cocktail-recipes.example.com/",
            "https://titanic-museum.example.com/",
            "https://breastcancer.org/",
            "https://www.reddit.com/r/androiddev/",
            "https://www.nofap.com/",
            "https://analytics.example.com/dashboard",
            "https://developer.android.com/jetpack/compose"
        )

        safeUrls.forEach { url ->
            val match = AdultContentBlocker.matchUrl(url, isMainFrame = true)
            assertNull("Unexpected false positive for $url (matched=$match)", match)
        }
    }

    @Test
    fun adultBlocker_engineBlocksMainFrameMetadataSubresourcesAndSupportsOpenAnyway() {
        // Main frame block
        val mainDecision = ContentBlockerEngine.shouldBlockMainFrameSecurity("https://www.pornhub.com/video")
        assertNotNull(mainDecision)
        assertEquals(BlockerCategory.MALWARE, mainDecision!!.category)
        assertTrue(mainDecision.matchedRule.startsWith("adult:"))
        assertTrue(ContentBlockerEngine.state.value.blockedAdultCount >= 1)

        // Subresource block on non-adult page
        val subDecision = ContentBlockerEngine.shouldBlockResource(
            requestUrl = "https://cdn.exoclick.com/banner.js",
            pageUrl = "https://news.example.com/",
            resourceType = BlockerResourceType.SCRIPT
        )
        assertNotNull(subDecision)
        assertTrue(subDecision!!.matchedRule.startsWith("adult:"))

        // Disguised domain blocked via page metadata / RTA
        val metaJson = """"{\"title\":\"Free HD Porn Videos\",\"rating\":\"RTA-5042-1996-1400-1577-RTA\",\"keywords\":\"\",\"description\":\"\"}" """.trim()
        val metaDecision = ContentBlockerEngine.inspectPageMetadataAndBlockIfAdult(
            targetUrl = "https://cryptic-domain-99.example.com/",
            rawJsResult = metaJson
        )
        assertNotNull(metaDecision)
        assertTrue(metaDecision!!.matchedRule.startsWith("adult:"))

        // Open Anyway bypass allows the host for the session
        ContentBlockerEngine.allowUnsafeHostForSession("https://www.pornhub.com/video")
        assertNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://www.pornhub.com/video"))
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://www.pornhub.com/video", "https://www.google.com/"))

        // Toggling off disables blocking
        ContentBlockerEngine.setAdultBlockerEnabled(false)
        assertFalse(ContentBlockerEngine.state.value.adultBlockerEnabled)
        assertNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://www.xvideos.com/"))
    }

    @Test
    fun adultBlockTool_isRegisteredInToolMenuAndMappedToAdBlockerSettings() {
        val tool = BrowserToolCatalog.getTool("adult_block")
        assertEquals("adult_block", tool.id)
        assertEquals("Block Adult", tool.label)
        assertTrue("adult_block" in BrowserToolCatalog.ALLOWED_TOOL_MENU_IDS)
        assertTrue("adult_block" in BrowserToolCatalog.DEFAULT_ACTIVE_IDS)
        assertEquals(SettingsMenuPage.ADS_BLOCKER, BrowserToolCatalog.settingsPageForTool("adult_block"))
        assertFalse("adult_block" in BrowserToolCatalog.ALLOWED_TOOLBAR_TOOL_IDS)
    }
}
