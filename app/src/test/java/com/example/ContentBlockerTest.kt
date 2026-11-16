package com.example

import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerFilterCatalog
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.FilterListParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContentBlockerTest {

    @Test
    fun `verify exact filter list URLs match requirements`() {
        val normalUrls = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL).map { it.url }
        assertEquals(
            listOf(
                "https://easylist.to/easylist/easylist.txt",
                "https://filters.adtidy.org/extension/ublock/filters/11.txt"
            ),
            normalUrls
        )

        val extremeUrls = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.EXTREME).map { it.url }
        assertEquals(
            listOf(
                "https://filters.adtidy.org/extension/chromium/filters/2.txt",
                "https://filters.adtidy.org/extension/ublock/filters/11.txt"
            ),
            extremeUrls
        )

        val trackerUrls = BlockerFilterCatalog.TRACKER_SOURCES.map { it.url }
        assertEquals(
            listOf(
                "https://easylist.to/easylist/easyprivacy.txt",
                "https://filters.adtidy.org/extension/ublock/filters/17.txt"
            ),
            trackerUrls
        )

        val malwareUrls = BlockerFilterCatalog.MALWARE_SOURCES.map { it.url }
        assertEquals(
            listOf(
                "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
                "https://filters.adtidy.org/extension/ublock/filters/4.txt"
            ),
            malwareUrls
        )

        val popupUrls = BlockerFilterCatalog.POPUP_SOURCES.map { it.url }
        assertEquals(
            listOf("https://filters.adtidy.org/extension/ublock/filters/3.txt"),
            popupUrls
        )
    }

    @Test
    fun `verify parser handles hosts, adblock rules, popups, and exceptions`() {
        val sampleRules = """
            ! Title: Sample Combined Filter List
            # Hosts entries
            0.0.0.0 localhost
            0.0.0.0 malware.badhost.org
            127.0.0.1 phishing.scam.net

            ! Adblock rules
            ||ads.example.com^
            ||tracker.thirdparty.io^${'$'}third-party
            ||popup.spammer.biz^${'$'}popup
            @@||safe.ads.example.com^
            example.org##.ad-banner
        """.trimIndent()

        val bucket = FilterListParser.parseText(sampleRules)

        // Hosts entries
        assertNotNull(
            bucket.matches("malware.badhost.org", "https://malware.badhost.org/payload.js", isThirdParty = true)
        )
        assertNotNull(
            bucket.matches("phishing.scam.net", "https://phishing.scam.net/login", isThirdParty = false)
        )

        // Adblock domain rule + subdomain matching
        assertNotNull(
            bucket.matches("cdn.ads.example.com", "https://cdn.ads.example.com/banner.png", isThirdParty = true)
        )

        // Exception rule overrides block
        assertNull(
            bucket.matches("safe.ads.example.com", "https://safe.ads.example.com/ok.js", isThirdParty = true)
        )

        // Third-party only rule blocks third-party but allows first-party
        assertNotNull(
            bucket.matches("tracker.thirdparty.io", "https://tracker.thirdparty.io/t.js", isThirdParty = true)
        )
        assertNull(
            bucket.matches("tracker.thirdparty.io", "https://tracker.thirdparty.io/t.js", isThirdParty = false)
        )

        // Popup rule matches in popup context
        assertNotNull(
            bucket.matches("popup.spammer.biz", "https://popup.spammer.biz/win", isThirdParty = true, isPopupContext = true)
        )
        assertNull(
            bucket.matches("popup.spammer.biz", "https://popup.spammer.biz/img.png", isThirdParty = true, isPopupContext = false)
        )
    }

    @Test
    fun `verify blocker engine categories, toggles, and normal vs extreme mode`() {
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        ContentBlockerEngine.setTrackerBlockerEnabled(true)
        ContentBlockerEngine.setMalwareBlockerEnabled(true)
        ContentBlockerEngine.setPopupBlockerEnabled(true)

        // 1. Ad resource blocked
        val adHit = ContentBlockerEngine.shouldBlockResource(
            requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
            pageUrl = "https://news.example.com/article"
        )
        assertEquals(BlockerCategory.ADS, adHit?.category)

        // 2. Tracker resource blocked
        val trackerHit = ContentBlockerEngine.shouldBlockResource(
            requestUrl = "https://www.google-analytics.com/analytics.js",
            pageUrl = "https://news.example.com/article"
        )
        assertEquals(BlockerCategory.TRACKERS, trackerHit?.category)

        // 3. Malware navigation blocked
        val malwareHit = ContentBlockerEngine.shouldBlockNavigation(
            targetUrl = "https://coinhive.com/lib/miner.js",
            currentPageUrl = "https://news.example.com"
        )
        assertEquals(BlockerCategory.MALWARE, malwareHit?.category)

        // 4. Popup navigation blocked
        val popupHit = ContentBlockerEngine.shouldBlockNavigation(
            targetUrl = "https://popads.net/go/123",
            currentPageUrl = "https://news.example.com"
        )
        assertEquals(BlockerCategory.POPUPS, popupHit?.category)

        // 5. Extreme mode blocks additional aggressive ad networks
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        val extremeHit = ContentBlockerEngine.shouldBlockResource(
            requestUrl = "https://cdn.mgid.com/widget.js",
            pageUrl = "https://news.example.com"
        )
        assertEquals(BlockerCategory.ADS, extremeHit?.category)

        // 6. Disabling ad blocker stops ad blocking while keeping trackers active
        ContentBlockerEngine.setAdBlockerEnabled(false)
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                pageUrl = "https://news.example.com/article"
            )
        )
        assertTrue(ContentBlockerEngine.state.value.trackerBlockerEnabled)

        // Restore defaults
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
    }
}
