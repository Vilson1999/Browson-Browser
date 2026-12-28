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
    fun `verify exact diamond filter list assets match requirements`() {
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_ADS_LITE),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.LITE).map { it.assetPath }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_ADS_NORMAL),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL).map { it.assetPath }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_ADS_HIGH),
            BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.HIGH).map { it.assetPath }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_POPUPS),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.NORMAL).map { it.assetPath }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_TRACKERS),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.TRACKERS, AdBlockerMode.NORMAL).map { it.assetPath }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.ASSET_DIAMOND_PRIVACY),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.MALWARE, AdBlockerMode.NORMAL).map { it.assetPath }
        )

        listOf(AdBlockerMode.LITE, AdBlockerMode.NORMAL, AdBlockerMode.HIGH).forEach { mode ->
            val active = BlockerFilterCatalog.activeSources(true, mode, true, true, true)
            assertEquals(4, active.size)
            assertEquals(active.size, active.distinctBy { it.assetPath }.size)
        }

        // Verify all 6 Diamond asset files exist inside app assets and parse cleanly
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        BlockerFilterCatalog.ALL_UNIQUE_SOURCES.forEach { src ->
            val parsed = com.example.blocker.ParsedFilterBucket()
            BlockerFilterCatalog.openAssetChunks(context, src.assetPath).forEach { reader ->
                reader.use { r -> parsed.mergeFrom(FilterListParser.parse(r)) }
            }
            assertTrue("Expected non-empty Diamond asset ${src.assetPath}", parsed.totalRuleCount >= 2_500)
        }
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

        // 5. Diamond Lite -> Normal -> High progression
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.LITE)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://ads.mopub.com/ad.js", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com"))
        assertEquals(
            BlockerCategory.TRACKERS,
            ContentBlockerEngine.shouldBlockResource("https://sb.scorecardresearch.com/beacon.js", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.MALWARE,
            ContentBlockerEngine.shouldBlockNavigation("https://click.linksynergy.com/fs-bin/click", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.POPUPS,
            ContentBlockerEngine.shouldBlockNavigation("https://juicyads.com/go/1", "https://news.example.com")?.category
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com"))

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com")?.category
        )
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
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.LITE)
        val liteCosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/")
        assertNotNull(liteCosmeticJs)
        assertTrue(liteCosmeticJs!!.contains("adsbygoogle"))

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        val normalCosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/")
        assertNotNull(normalCosmeticJs)
        assertTrue(normalCosmeticJs!!.contains("#onetrust-consent-sdk"))

        val cleaned = ContentBlockerEngine.stripTrackingQueryParams(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share&fbclid=12345"
        )
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", cleaned)

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        val highCosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://example.org/")
        assertNotNull(highCosmeticJs)
        assertTrue(highCosmeticJs!!.contains(".newsletter-popup"))
        assertTrue(highCosmeticJs.contains("#onetrust-consent-sdk"))

        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `diamond filters never false-block major websites and parser drops malformed html fragments`() {
        val malformed = FilterListParser.parseText(
            """
            href^="https://facebook.com/sharer?u=
            <script>alert(1)</script>
            ||safe-ad.example^
            """.trimIndent()
        )
        assertTrue(malformed.urlSubstrings.isEmpty())
        assertTrue(malformed.substringRules.isEmpty())
        assertNotNull(malformed.matches("safe-ad.example", "https://safe-ad.example/ad.js", isThirdParty = true))

        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ContentBlockerEngine.init(context)
        val safeSites = listOf(
            "https://www.bing.com/search?q=android",
            "https://www.google.com/search?q=compose",
            "https://duckduckgo.com/?q=test",
            "https://t.co/abc123",
            "https://soundcloud.com/discover",
            "https://github.com/trending",
            "https://en.wikipedia.org/wiki/Android",
            "https://www.reddit.com/r/androiddev/",
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        )
        AdBlockerMode.entries.forEach { mode ->
            ContentBlockerEngine.setAdBlockerMode(mode)
            safeSites.forEach { site ->
                assertNull("Main-frame security false positive on $site in $mode", ContentBlockerEngine.shouldBlockMainFrameSecurity(site))
                assertNull("Navigation false positive on $site in $mode", ContentBlockerEngine.shouldBlockNavigation(site, "https://example.org/"))
                assertNull("Resource false positive on $site in $mode", ContentBlockerEngine.shouldBlockResource(site, site))
            }
        }
        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `pinterest compatibility excludes risky cosmetic rules and protects matchMedia and fetch hooks`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        ContentBlockerEngine.init(context)
        ContentBlockerEngine.setAdBlockerEnabled(true)
        ContentBlockerEngine.setPopupBlockerEnabled(true)
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)

        assertNull(ContentBlockerEngine.shouldBlockMainFrameSecurity("https://in.pinterest.com/"))
        assertNull(ContentBlockerEngine.shouldBlockNavigation("https://in.pinterest.com/", "https://example.org/"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://in.pinterest.com/", "https://in.pinterest.com/"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://s.pinimg.com/webapp/runtime.js", "https://in.pinterest.com/"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://i.pinimg.com/736x/ab/cd/ef.jpg", "https://in.pinterest.com/"))

        val custom = ContentBlockerEngine.importCustomFilterListText(
            name = "pinterest_shell_test.txt",
            content = """
                in.pinterest.com##div[data-test-id="giftWrap"]
                in.pinterest.com##div[class*="interstitial"]
                in.pinterest.com###credential_picker_container
            """.trimIndent(),
            category = BlockerCategory.ADS
        )
        val cosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://in.pinterest.com/").orEmpty()
        assertTrue(!cosmeticJs.contains("giftWrap", ignoreCase = true))
        assertTrue(!cosmeticJs.contains("interstitial", ignoreCase = true))
        ContentBlockerEngine.removeCustomFilterList(custom.id)

        val colorSchemeJs = com.example.webview.SystemWebViewEngine.buildColorSchemeHookJs()
        assertTrue(colorSchemeJs.contains("Object.defineProperty(wrapped, 'media'"))
        assertTrue(colorSchemeJs.contains("wrapped.dispatchEvent = function(ev)"))

        val mediaHookJs = com.example.webview.PageMediaSniffer.buildDocumentStartMediaHookJs()
        assertTrue(mediaHookJs.contains("window.__browsonMediaSniffingEnabled === true"))
        assertTrue(
            Regex("""if\s*\(!isSniffingEnabled\(\)\)\s*\{\s*return origFetch\.apply\(this,\s*arguments\);""")
                .containsMatchIn(mediaHookJs)
        )

        val flagsOffJs = com.example.webview.SystemWebViewEngine.buildRuntimeFlagsSyncJs(
            antiTrackingStrict = false,
            loginCaptureEnabled = false,
            dataSavingEnabled = false,
            mediaSniffingEnabled = false
        )
        assertTrue(flagsOffJs.contains("window.__browsonMediaSniffingEnabled = false;"))
        val flagsOnJs = com.example.webview.SystemWebViewEngine.buildRuntimeFlagsSyncJs(
            antiTrackingStrict = false,
            loginCaptureEnabled = false,
            dataSavingEnabled = false,
            mediaSniffingEnabled = true
        )
        assertTrue(flagsOnJs.contains("window.__browsonMediaSniffingEnabled = true;"))

        val dataSavingJs = com.example.network.DataSavingOptimizer.buildDataSavingJs()
        assertTrue(dataSavingJs.contains("Object.defineProperty(wrapped, 'media'"))
        assertTrue(dataSavingJs.contains("Object.defineProperty(wrapped, 'onchange'"))
        assertTrue(dataSavingJs.contains("wrapped.addEventListener = function"))
        assertTrue(dataSavingJs.contains("wrapped.removeEventListener = function"))
        assertTrue(dataSavingJs.contains("wrapped.addListener = function"))
        assertTrue(dataSavingJs.contains("wrapped.removeListener = function"))
        assertTrue(dataSavingJs.contains("wrapped.dispatchEvent = function"))
        assertTrue(dataSavingJs.contains("function isSignedUrl("))
        assertTrue(dataSavingJs.contains("function parseSrcsetCandidates("))
        assertTrue(dataSavingJs.contains("function attachImageFallback("))
        assertTrue(dataSavingJs.contains("data-browson-skip-rewrite"))
        assertTrue(dataSavingJs.contains("function isGifLikeVideo("))
        assertTrue(!dataSavingJs.contains("animation-duration: 0.01ms"))
        assertTrue(!dataSavingJs.contains("transition-duration: 0.01ms"))

        val cosmeticGuardJs = com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS
        assertTrue(cosmeticGuardJs.contains("__pws_root__"))
        assertTrue(cosmeticGuardJs.contains("role === 'feed'"))
        assertTrue(cosmeticGuardJs.contains("querySelectorAll('*').length > 25"))
        assertTrue(cosmeticGuardJs.contains("rect.height >= window.innerHeight * 0.55"))

        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `updated popup blocker catches rotating popunder smartlink directlink and zoneid popups without blocking normal or oauth links`() {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.setPopupBlockerEnabled(true)

        val blockedPopups = listOf(
            "https://highperformancecpmgate.com/abc123/invoke.js",
            "https://profitableratecpmnetwork.com/xyz/go",
            "https://al5sm.com/tag.min.js",
            "https://groleegni.net/401/8921234",
            "https://random-rotator.example/afu.php?zoneid=987654",
            "https://cdn.other-rotator.example/jump/next.php?r=123",
            "https://track.rotator.example/smartlink/offer",
            "https://track.rotator.example/directlink?id=42",
            "https://edge.rotator.example/in-page-push/loader",
            "https://sub.rotator.example/click?zone=123456"
        )
        blockedPopups.forEach { popupUrl ->
            val hit = ContentBlockerEngine.shouldBlockNavigation(
                targetUrl = popupUrl,
                currentPageUrl = "https://streaming-site.example/watch/ep-1"
            )
            assertEquals("Expected POPUPS block for $popupUrl", BlockerCategory.POPUPS, hit?.category)
        }

        // First-party links and OAuth sign-in URLs must remain allowed
        val allowedLinks = listOf(
            "https://streaming-site.example/smartlink/internal",
            "https://accounts.google.com/o/oauth2/v2/auth?client_id=abc",
            "https://github.com/login/oauth/authorize?client_id=xyz",
            "https://en.wikipedia.org/wiki/Pop-up_ad"
        )
        allowedLinks.forEach { safeUrl ->
            assertNull(
                "Unexpected block for $safeUrl",
                ContentBlockerEngine.shouldBlockNavigation(
                    targetUrl = safeUrl,
                    currentPageUrl = "https://streaming-site.example/watch/ep-1"
                )
            )
        }

        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `updated ad blocker parses uBlock from and single-pipe rules, fixes first-party and public-suffix bypasses across all modes`() {
        // 1. Parser supports uBlock $from= alias, ~third-party, $ping, and single-pipe |https:// rules
        val parsed = FilterListParser.parseText(
            """
            ||ad-from-test.example^${'$'}script,from=news.example
            ||ping-test.example^${'$'}ping
            |https://scheme-anchor.example/ad/banner.js
            /pagead/custom-slot.js${'$'}script
            /local-ad-unit.js${'$'}script,~third-party
            """.trimIndent()
        )
        assertNotNull(
            parsed.matches(
                requestHost = "ad-from-test.example",
                requestUrlLower = "https://ad-from-test.example/tag.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNull(
            parsed.matches(
                requestHost = "ad-from-test.example",
                requestUrlLower = "https://ad-from-test.example/tag.js",
                pageHost = "other.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "ping-test.example",
                requestUrlLower = "https://ping-test.example/event",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.XHR
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "scheme-anchor.example",
                requestUrlLower = "https://scheme-anchor.example/ad/banner.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "publisher.example",
                requestUrlLower = "https://publisher.example/pagead/custom-slot.js",
                pageHost = "publisher.example",
                isThirdParty = false,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "publisher.example",
                requestUrlLower = "https://publisher.example/local-ad-unit.js",
                pageHost = "publisher.example",
                isThirdParty = false,
                resourceType = BlockerResourceType.SCRIPT
            )
        )

        // 2. Public second-level suffix third-party detection (prevents .co.in / .co.uk / .pages.dev bypasses)
        assertTrue(FilterListParser.isThirdPartyRequest("ads-network.co.in", "times-site.co.in"))
        assertTrue(FilterListParser.isThirdPartyRequest("tracker.co.uk", "news.co.uk"))
        assertTrue(FilterListParser.isThirdPartyRequest("other.pages.dev", "app.pages.dev"))
        assertTrue(!FilterListParser.isThirdPartyRequest("cdn.news.co.in", "www.news.co.in"))

        // 3. First-party ad scripts and modern EasyList/AdGuard/uBlock domains blocked across LITE, NORMAL, and HIGH
        listOf(AdBlockerMode.LITE, AdBlockerMode.NORMAL, AdBlockerMode.HIGH).forEach { mode ->
            ContentBlockerEngine.setAdBlockerMode(mode)
            assertEquals(
                "Expected ADS block for first-party adsbygoogle in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://publisher.example/pagead/js/adsbygoogle.js",
                    pageUrl = "https://publisher.example/article",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            assertEquals(
                "Expected ADS block for first-party pubads_impl in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://publisher.example/gpt/pubads_impl.js",
                    pageUrl = "https://publisher.example/article",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            assertEquals(
                "Expected ADS block for equativ.com in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://prg.equativ.com/tag.js",
                    pageUrl = "https://news.co.in/story",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            val cosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://publisher.example/article").orEmpty()
            assertTrue("Expected aswift selector in $mode", cosmeticJs.contains("aswift_"))
            assertTrue("Expected data-google-query-id in $mode", cosmeticJs.contains("data-google-query-id"))
            assertTrue("Expected amp-ad selector in $mode", cosmeticJs.contains("amp-ad"))
        }

        // 4. Mode-specific additions stay tiered and safe sites remain unblocked
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.LITE)
        assertNull(ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com"))

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.adsterra.com/banner.js", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://jioads.akamaized.net/sdk.js", "https://news.co.in")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.blockthrough.com/bt.js", "https://news.example.com")?.category
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://a.pemsrv.com/ad-provider.js", "https://stream.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://highcpmgate.com/abc/invoke.js", "https://stream.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://gizokraijaw.net/tag.min.js", "https://stream.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://github.com/assets/app.js", "https://github.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://en.wikipedia.org/w/load.php", "https://en.wikipedia.org/wiki/Ad_blocking"))

        // 5. Fallback WebViewAdBlocker stays aligned
        assertTrue(com.example.network.WebViewAdBlocker.isBlockedRequest("https://site.example/gpt/pubads_impl.js", "site.example", "site.example"))
        assertTrue(com.example.network.WebViewAdBlocker.isBlockedRequest("https://a.pemsrv.com/ad.js", "a.pemsrv.com", "site.example"))
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("iframe[id^=\"aswift_\"]"))
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("amp-ad"))

        ContentBlockerEngine.resetToDefaults()
    }

    @Test
    fun `updated ad blocker parses uBlock from and single-pipe rules, fixes first-party and public-suffix bypasses across all modes`() {
        // 1. Parser supports uBlock $from= alias, ~third-party, $ping, and single-pipe |https:// rules
        val parsed = FilterListParser.parseText(
            """
            ||ad-from-test.example^${'$'}script,from=news.example
            ||ping-test.example^${'$'}ping
            |https://scheme-anchor.example/ad/banner.js
            /pagead/custom-slot.js${'$'}script
            /local-ad-unit.js${'$'}script,~third-party
            """.trimIndent()
        )
        assertNotNull(
            parsed.matches(
                requestHost = "ad-from-test.example",
                requestUrlLower = "https://ad-from-test.example/tag.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNull(
            parsed.matches(
                requestHost = "ad-from-test.example",
                requestUrlLower = "https://ad-from-test.example/tag.js",
                pageHost = "other.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "ping-test.example",
                requestUrlLower = "https://ping-test.example/event",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.XHR
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "scheme-anchor.example",
                requestUrlLower = "https://scheme-anchor.example/ad/banner.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "publisher.example",
                requestUrlLower = "https://publisher.example/pagead/custom-slot.js",
                pageHost = "publisher.example",
                isThirdParty = false,
                resourceType = BlockerResourceType.SCRIPT
            )
        )
        assertNotNull(
            parsed.matches(
                requestHost = "publisher.example",
                requestUrlLower = "https://publisher.example/local-ad-unit.js",
                pageHost = "publisher.example",
                isThirdParty = false,
                resourceType = BlockerResourceType.SCRIPT
            )
        )

        // 2. Public second-level suffix third-party detection (prevents .co.in / .co.uk / .pages.dev bypasses)
        assertTrue(FilterListParser.isThirdPartyRequest("ads-network.co.in", "times-site.co.in"))
        assertTrue(FilterListParser.isThirdPartyRequest("tracker.co.uk", "news.co.uk"))
        assertTrue(FilterListParser.isThirdPartyRequest("other.pages.dev", "app.pages.dev"))
        assertTrue(!FilterListParser.isThirdPartyRequest("cdn.news.co.in", "www.news.co.in"))

        // 3. First-party ad scripts and modern EasyList/AdGuard/uBlock domains blocked across LITE, NORMAL, and HIGH
        listOf(AdBlockerMode.LITE, AdBlockerMode.NORMAL, AdBlockerMode.HIGH).forEach { mode ->
            ContentBlockerEngine.setAdBlockerMode(mode)
            assertEquals(
                "Expected ADS block for first-party adsbygoogle in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://publisher.example/pagead/js/adsbygoogle.js",
                    pageUrl = "https://publisher.example/article",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            assertEquals(
                "Expected ADS block for first-party pubads_impl in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://publisher.example/gpt/pubads_impl.js",
                    pageUrl = "https://publisher.example/article",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            assertEquals(
                "Expected ADS block for equativ.com in $mode",
                BlockerCategory.ADS,
                ContentBlockerEngine.shouldBlockResource(
                    requestUrl = "https://prg.equativ.com/tag.js",
                    pageUrl = "https://news.co.in/story",
                    resourceType = BlockerResourceType.SCRIPT
                )?.category
            )
            val cosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs("https://publisher.example/article").orEmpty()
            assertTrue("Expected aswift selector in $mode", cosmeticJs.contains("aswift_"))
            assertTrue("Expected data-google-query-id in $mode", cosmeticJs.contains("data-google-query-id"))
            assertTrue("Expected amp-ad selector in $mode", cosmeticJs.contains("amp-ad"))
        }

        // 4. Mode-specific additions stay tiered and safe sites remain unblocked
        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.LITE)
        assertNull(ContentBlockerEngine.shouldBlockResource("https://cdn.mgid.com/widget.js", "https://news.example.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://www.effectivegatecpm.com/x9/invoke.js", "https://news.example.com"))

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.NORMAL)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.adsterra.com/banner.js", "https://news.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://jioads.akamaized.net/sdk.js", "https://news.co.in")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://cdn.blockthrough.com/bt.js", "https://news.example.com")?.category
        )

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.HIGH)
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://a.pemsrv.com/ad-provider.js", "https://stream.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://highcpmgate.com/abc/invoke.js", "https://stream.example.com")?.category
        )
        assertEquals(
            BlockerCategory.ADS,
            ContentBlockerEngine.shouldBlockResource("https://gizokraijaw.net/tag.min.js", "https://stream.example.com")?.category
        )
        assertNull(ContentBlockerEngine.shouldBlockResource("https://github.com/assets/app.js", "https://github.com"))
        assertNull(ContentBlockerEngine.shouldBlockResource("https://en.wikipedia.org/w/load.php", "https://en.wikipedia.org/wiki/Ad_blocking"))

        // 5. Fallback WebViewAdBlocker stays aligned
        assertTrue(com.example.network.WebViewAdBlocker.isBlockedRequest("https://site.example/gpt/pubads_impl.js", "site.example", "site.example"))
        assertTrue(com.example.network.WebViewAdBlocker.isBlockedRequest("https://a.pemsrv.com/ad.js", "a.pemsrv.com", "site.example"))
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("iframe[id^=\"aswift_\"]"))
        assertTrue(com.example.network.WebViewAdBlocker.COSMETIC_FILTER_JS.contains("amp-ad"))

        ContentBlockerEngine.resetToDefaults()
    }
}

