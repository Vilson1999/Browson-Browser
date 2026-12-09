package com.example

import android.net.Uri
import android.webkit.WebResourceRequest
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerFilterCatalog
import com.example.blocker.BlockerResourceType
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

    private fun fakeWebResourceRequest(
        url: String,
        isMainFrame: Boolean = false,
        headers: Map<String, String> = emptyMap()
    ): WebResourceRequest {
        return object : WebResourceRequest {
            override fun getUrl(): Uri = Uri.parse(url)
            override fun isForMainFrame(): Boolean = isMainFrame
            override fun isRedirect(): Boolean = false
            override fun hasGesture(): Boolean = false
            override fun getMethod(): String = "GET"
            override fun getRequestHeaders(): Map<String, String> = headers
        }
    }

    @Test
    fun `verify exact filter list URLs match requirements`() {
        // Normal (Lite): Peter Lowe + AdGuard Mobile Ads + Disconnect.me Privacy (no duplicate Peter Lowe; Popups use WebView)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_PETER_LOWE, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL).map { it.url }
        )
        assertEquals(
            emptyList<String>(),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.NORMAL).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_DISCONNECT_TRACKING),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.MALWARE, AdBlockerMode.NORMAL).map { it.url }
        )

        // High (Balanced): EasyList + AdGuard Mobile Ads + uBlock Annoyances + EasyPrivacy + AdGuard URL Tracking
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYLIST, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.HIGH).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_UBLOCK_ANNOYANCES),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.HIGH).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYPRIVACY),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.TRACKERS, AdBlockerMode.HIGH).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_ADGUARD_URL_TRACKING_17),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.MALWARE, AdBlockerMode.HIGH).map { it.url }
        )

        // Extreme (Heavy-Lite): AdGuard Base + AdGuard Mobile Ads + Fanboy's Annoyance + EasyPrivacy + URL Tracking + AdGuard Malware
        assertEquals(
            listOf(BlockerFilterCatalog.URL_ADGUARD_EXTREME_2, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.EXTREME).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_FANBOY_ANNOYANCE),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.EXTREME).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYPRIVACY),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.TRACKERS, AdBlockerMode.EXTREME).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_ADGUARD_URL_TRACKING_17, BlockerFilterCatalog.URL_ADGUARD_MALWARE_4),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.MALWARE, AdBlockerMode.EXTREME).map { it.url }
        )

        // Non-duplicative active source counts per mode: Normal=3, High=5, Extreme=6
        val normalActive = BlockerFilterCatalog.activeSources(true, AdBlockerMode.NORMAL, true, true, true)
        assertEquals(3, normalActive.size)
        assertEquals(normalActive.size, normalActive.distinctBy { it.url }.size)

        val highActive = BlockerFilterCatalog.activeSources(true, AdBlockerMode.HIGH, true, true, true)
        assertEquals(5, highActive.size)
        assertEquals(highActive.size, highActive.distinctBy { it.url }.size)

        val extremeActive = BlockerFilterCatalog.activeSources(true, AdBlockerMode.EXTREME, true, true, true)
        assertEquals(6, extremeActive.size)
        assertEquals(extremeActive.size, extremeActive.distinctBy { it.url }.size)

        // Desktop-only heavy/redundant lists removed for Android WebView
        val allUrls = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map { it.url }
        assertTrue(allUrls.none { it.contains("StevenBlack") || it.endsWith("/filters/filters.txt") })
    }

    @Test
    fun `verify parser handles hosts, adblock rules, plain domains, popups, script options, domain scope, and exceptions`() {
        val sampleRules = """
            ! Title: Sample Combined Filter List
            # Hosts entries
            0.0.0.0 localhost
            0.0.0.0 malware.badhost.org
            127.0.0.1 phishing.scam.net

            ! Plain-domain phishing feed entries (like Phishing Army)
            bad.ru
            evil-phishing-login.xyz

            ! Adblock rules
            ||ads.example.com^
            ||badware.host.invalid^${'$'}all
            ||tracker.thirdparty.io^${'$'}third-party,script
            ||popup.spammer.biz^${'$'}popup
            /ads/prebid-loader.js${'$'}script
            ||scoped.tracker.com^${'$'}domain=news.example.com
            @@||safe.ads.example.com^
            @@||ads.example.com^${'$'}elemhide
            @@||tracker.thirdparty.io^${'$'}domain=news.example.com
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

        // Plain-domain entries (including short <8 char domains)
        assertNotNull(
            bucket.matches("bad.ru", "https://bad.ru/payload", isThirdParty = false)
        )
        assertNotNull(
            bucket.matches("evil-phishing-login.xyz", "https://evil-phishing-login.xyz/auth", isThirdParty = false)
        )

        // $all rule
        assertNotNull(
            bucket.matches("badware.host.invalid", "https://badware.host.invalid/index.html", isThirdParty = false)
        )

        // Adblock domain rule + subdomain matching ($elemhide exception must NOT disable network blocking)
        assertNotNull(
            bucket.matches("cdn.ads.example.com", "https://cdn.ads.example.com/banner.png", isThirdParty = true)
        )

        // Pure network exception rule overrides block
        assertNull(
            bucket.matches("safe.ads.example.com", "https://safe.ads.example.com/ok.js", isThirdParty = true)
        )

        // Third-party + script rule blocks third-party scripts, allows images & first-party
        assertNotNull(
            bucket.matches(
                requestHost = "tracker.thirdparty.io",
                requestUrlLower = "https://tracker.thirdparty.io/t.js",
                pageHost = "news.example.com",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNull(
            bucket.matches(
                requestHost = "tracker.thirdparty.io",
                requestUrlLower = "https://tracker.thirdparty.io/pixel.png",
                pageHost = "news.example.com",
                isThirdParty = true,
                resourceType = BlockerResourceType.IMAGE
            )
        )
        assertNull(
            bucket.matches("tracker.thirdparty.io", "https://tracker.thirdparty.io/t.js", isThirdParty = false)
        )

        // Path-anchored rule and domain= scoping
        assertNotNull(
            bucket.matches(
                requestHost = "cdn.other.com",
                requestUrlLower = "https://cdn.other.com/ads/prebid-loader.js",
                pageHost = "news.example.com",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            bucket.matches(
                requestHost = "scoped.tracker.com",
                requestUrlLower = "https://scoped.tracker.com/collect",
                pageHost = "news.example.com",
                isThirdParty = true,
                resourceType = BlockerResourceType.XHR
            )
        )
        assertNull(
            bucket.matches(
                requestHost = "scoped.tracker.com",
                requestUrlLower = "https://scoped.tracker.com/collect",
                pageHost = "other-site.org",
                isThirdParty = true,
                resourceType = BlockerResourceType.XHR
            )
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
    fun `verify blocker engine categories, toggles, main-frame security blocking, and normal vs extreme mode`() {
        ContentBlockerEngine.resetToDefaults()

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

        // 3. Privacy & Security main-frame / link-tracker blocking in Normal mode
        val linkTrackerHit = ContentBlockerEngine.shouldBlockNavigation(
            targetUrl = "https://r.awstrack.me/L0/https://example.com",
            currentPageUrl = "https://news.example.com"
        )
        assertEquals(BlockerCategory.MALWARE, linkTrackerHit?.category)

        val directPhishingHit = ContentBlockerEngine.shouldBlockMainFrameSecurity("https://phishing.example.invalid/login")
        assertEquals(BlockerCategory.MALWARE, directPhishingHit?.category)
        assertEquals("text/html", ContentBlockerEngine.buildSecurityBlockedHtmlResponse(directPhishingHit!!).mimeType)

        // Session allowlist bypass works when user explicitly ignores warning
        ContentBlockerEngine.allowUnsafeHostForSession("https://phishing.example.invalid/login")
        assertNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://phishing.example.invalid/login"))
        ContentBlockerEngine.clearSessionUnsafeHosts()
        assertNotNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://phishing.example.invalid/login"))

        // 4. Popup navigation blocked
        val popupHit = ContentBlockerEngine.shouldBlockNavigation(
            targetUrl = "https://popads.net/go/123",
            currentPageUrl = "https://news.example.com"
        )
        assertEquals(BlockerCategory.POPUPS, popupHit?.category)

        // 5. High mode uses ONLY High mode lists; Extreme mode uses ONLY Extreme mode lists (no cross-mode overlap)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://ads.mopub.com/ad.js", "https://news.example.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com"))
        assertEquals(
            BlockerCategory.TRACKERS,
            ContentBlockerEngine.shouldBlockResource("https://sb.scorecardresearch.com/beacon.js", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.MALWARE,
            ContentBlockerEngine.shouldBlockNavigation("https://click.linksynergy.com/fs-bin/click", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://coinhive.com/lib/miner.js", "https://news.example.com"))
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockNavigation("https://juicyads.com/go/1", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://propellerpops.com/go/1", "https://news.example.com"))

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://ads.mopub.com/ad.js", "https://news.example.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com"))
        assertEquals(
            BlockerCategory.TRACKERS,
            ContentBlockerEngine.shouldBlockResource("https://beacon.krxd.net/optout_check", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.MALWARE,
            ContentBlockerEngine.shouldBlockNavigation("https://load.jsecoin.com/load.js", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockNavigation("https://propellerpops.com/go/1", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://juicyads.com/go/1", "https://news.example.com"))

        // 6. Disabling ad blocker stops ad blocking while keeping trackers active
        ContentBlockerEngine.setAdBlockerEnabled(false)
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                pageUrl = "https://news.example.com/article"
            )
        )
        assertTrue(ContentBlockerEngine.state.value.trackerBlockerEnabled)

        // 7. Disabling tracker blocker stops tracker blocking while keeping ads/malware controllable
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setTrackerBlockerEnabled(false)
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://www.google-analytics.com/analytics.js",
                pageUrl = "https://news.example.com/article"
            )
        )

        // Restore defaults
        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `verify WebResourceRequest interception returns MIME-matched responses and respects main frame`() {
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setTrackerBlockerEnabled(true)

        // Main frame request is not blocked by subresource interceptor
        val mainFrameReq = fakeWebResourceRequest(
            url = "https://news.example.com/article",
            isMainFrame = true
        )
        assertNull(ContentBlockerEngine.shouldInterceptWebResource(mainFrameReq, "https://news.example.com"))

        // Tracking script returns application/javascript with CORS header
        val scriptReq = fakeWebResourceRequest(
            url = "https://connect.facebook.net/en_US/fbevents.js",
            headers = mapOf("Sec-Fetch-Dest" to "script", "Referer" to "https://shop.example.com/")
        )
        val scriptResp = ContentBlockerEngine.shouldInterceptWebResource(scriptReq, "")
        assertNotNull(scriptResp)
        assertEquals("application/javascript", scriptResp?.mimeType)
        assertEquals(200, scriptResp?.statusCode)
        assertEquals("*", scriptResp?.responseHeaders?.get("Access-Control-Allow-Origin"))

        // Ad tracking pixel image returns 1x1 transparent GIF
        val imgReq = fakeWebResourceRequest(
            url = "https://pixel.facebook.com/tr?id=12345",
            headers = mapOf("Sec-Fetch-Dest" to "image")
        )
        val imgResp = ContentBlockerEngine.shouldInterceptWebResource(imgReq, "https://shop.example.com/")
        assertNotNull(imgResp)
        assertEquals("image/gif", imgResp?.mimeType)

        // Legitimate first-party script is allowed through
        val cleanReq = fakeWebResourceRequest(
            url = "https://shop.example.com/assets/app.js",
            headers = mapOf("Sec-Fetch-Dest" to "script")
        )
        assertNull(ContentBlockerEngine.shouldInterceptWebResource(cleanReq, "https://shop.example.com/"))
    }

    @Test
    fun `verify uploaded custom filter lists can be imported, toggled, and removed`() {
        ContentBlockerEngine.setAdBlockerEnabled(true)
        val custom = ContentBlockerEngine.importCustomFilterListText(
            name = "my_custom_ads.txt",
            content = """
                ! Custom Uploaded List
                ||uploaded-ad-network.example^
                0.0.0.0 custom-tracker-host.invalid
            """.trimIndent(),
            category = BlockerCategory.ADS
        )

        assertTrue(custom.ruleCount >= 2)
        assertNotNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://cdn.uploaded-ad-network.example/banner.js",
                pageUrl = "https://example.org"
            )
        )

        // Disabling custom list stops blocking its rules
        ContentBlockerEngine.setCustomFilterListEnabled(custom.id, false)
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://cdn.uploaded-ad-network.example/banner.js",
                pageUrl = "https://example.org"
            )
        )

        // Re-enabling and then removing
        ContentBlockerEngine.setCustomFilterListEnabled(custom.id, true)
        assertNotNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://custom-tracker-host.invalid/hit",
                pageUrl = "https://example.org"
            )
        )
        ContentBlockerEngine.removeCustomFilterList(custom.id)
        assertNull(
            ContentBlockerEngine.shouldBlockResource(
                requestUrl = "https://custom-tracker-host.invalid/hit",
                pageUrl = "https://example.org"
            )
        )
    }

    @Test
    fun `toggling blocker settings with initialized context updates state immediately without blocking`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ContentBlockerEngine.init(context)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        ContentBlockerEngine.setTrackerBlockerEnabled(false)
        ContentBlockerEngine.setPopupBlockerEnabled(false)

        val state = ContentBlockerEngine.state.value
        assertEquals(AdBlockerMode.HIGH, state.adBlockerMode)
        assertEquals(false, state.trackerBlockerEnabled)
        assertEquals(false, state.popupBlockerEnabled)
        assertTrue(!state.syncStatusMessage.contains("rules"))

        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `webview parser supports css cosmetic rules, removeparam stripping, and drops scriptlets`() {
        val rules = """
            ! Annoyance CSS rules
            ##.cookie-banner
            example.org##.popup-modal
            ! Unsupported desktop scriptlets & extended selectors must be ignored
            example.org##+js(set-constant.js, foo, false)
            example.org##div:has(.promo)
            example.org#$#.ad { display: none; }
            ! AdGuard URL Tracking removeparam rules
            *${'$'}removeparam=utm_source
            *${'$'}removeparam=fbclid
            *${'$'}removeparam=/^_ga_.*/
        """.trimIndent()

        val parsed = FilterListParser.parseText(rules)
        val selectorsForExample = parsed.cosmeticSelectorsForHost("news.example.org")
        assertTrue(selectorsForExample.contains(".cookie-banner"))
        assertTrue(selectorsForExample.contains(".popup-modal"))
        assertTrue(selectorsForExample.none { it.contains("+js") || it.contains(":has(") })

        assertTrue(parsed.trackingQueryParams.contains("utm_source"))
        assertTrue(parsed.trackingQueryParams.contains("fbclid"))
        assertTrue(parsed.trackingQueryParams.none { it.startsWith("/") })

        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        assertNull(ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/"))
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share",
            ContentBlockerEngine.stripTrackingQueryParams("https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share")
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        val highCosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/")
        assertNotNull(highCosmeticJs)
        assertTrue(highCosmeticJs!!.contains("#onetrust-consent-sdk"))
        assertTrue(!highCosmeticJs.contains(".newsletter-popup"))

        val cleaned = ContentBlockerEngine.stripTrackingQueryParams(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share&fbclid=12345"
        )
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", cleaned)

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        val extremeCosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/")
        assertNotNull(extremeCosmeticJs)
        assertTrue(extremeCosmeticJs!!.contains(".newsletter-popup"))
        assertTrue(!extremeCosmeticJs.contains("#onetrust-consent-sdk"))

        ContentBlockerEngine.resetToDefaults()
    }
}
