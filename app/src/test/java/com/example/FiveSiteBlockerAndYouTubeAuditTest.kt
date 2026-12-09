package com.example

import android.content.Context
import android.net.Uri
import android.os.Message
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerResourceType
import com.example.blocker.ContentBlockerEngine
import com.example.blocker.YouTubeAdBlocker
import com.example.network.DnsProvider
import com.example.network.WebViewAdBlocker
import com.example.ui.BrowserScreen
import com.example.ui.ThemeMode
import com.example.ui.theme.BrowsonTheme
import com.example.webview.SystemWebViewEngine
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
class FiveSiteBlockerAndYouTubeAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    private data class SimRequest(
        val url: String,
        val headers: Map<String, String> = mapOf("Sec-Fetch-Dest" to "script"),
        val isNavigation: Boolean = false
    )

    private data class SiteProfile(
        val name: String,
        val pageUrl: String,
        val safeAssets: List<SimRequest>,
        val adRequests: List<SimRequest>,
        val trackerRequests: List<SimRequest>,
        val popupVectors: List<SimRequest>,
        val privacyBreakerRequests: List<SimRequest>,
        val trackedOutboundUrl: String,
        val expectedCleanOutboundUrl: String
    )

    private data class ModeBenchmark(
        val siteName: String,
        val mode: AdBlockerMode,
        val totalThreats: Int,
        val blockedAds: Int,
        val blockedTrackers: Int,
        val blockedPopups: Int,
        val blockedPrivacy: Int,
        val strippedTrackedUrl: Boolean,
        val cosmeticCssActive: Boolean,
        val safeFalsePositives: Int
    ) {
        val totalBlocked: Int
            get() = blockedAds + blockedTrackers + blockedPopups + blockedPrivacy
        val blockRatePercent: Int
            get() = if (totalThreats == 0) 100 else ((totalBlocked * 100.0) / totalThreats).toInt()
    }

    private fun fakeRequest(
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

    private fun findWebView(root: View?): WebView? {
        if (root is WebView) return root
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                findWebView(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun scriptReq(url: String) = SimRequest(url, mapOf("Sec-Fetch-Dest" to "script"))
    private fun xhrReq(url: String) = SimRequest(url, mapOf("Sec-Fetch-Dest" to "empty"))
    private fun imgReq(url: String) = SimRequest(url, mapOf("Sec-Fetch-Dest" to "image"))
    private fun frameReq(url: String) = SimRequest(url, mapOf("Sec-Fetch-Dest" to "iframe"))
    private fun navPopup(url: String) = SimRequest(url, emptyMap(), isNavigation = true)

    private fun buildFiveWebsiteProfiles(): List<SiteProfile> = listOf(
        SiteProfile(
            name = "YouTube",
            pageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            safeAssets = listOf(
                xhrReq("https://rr3---sn-4g5ednsd.googlevideo.com/videoplayback?expire=999999&itag=248&mime=video/webm"),
                xhrReq("https://rr3---sn-4g5ednsd.googlevideo.com/videoplayback?expire=999999&itag=251&mime=audio/webm"),
                imgReq("https://i.ytimg.com/vi/dQw4w9WgXcQ/hq720.jpg"),
                scriptReq("https://www.youtube.com/s/player/abc123/player_ias.vflset/en_US/base.js"),
                xhrReq("https://m.youtube.com/youtubei/v1/player?prettyPrint=false"),
                xhrReq("https://m.youtube.com/youtubei/v1/next?prettyPrint=false"),
                xhrReq("https://m.youtube.com/api/timedtext?v=dQw4w9WgXcQ&lang=en"),
                xhrReq("https://jnn-pa.googleapis.com/${'$'}rpc/google.internal.waa.v1.Waa/Create")
            ),
            adRequests = listOf(
                scriptReq("https://ads.youtube.com/api/v1/ads.js"),
                xhrReq("https://www.youtube.com/api/stats/ads?ns=yt&adformat=1"),
                xhrReq("https://m.youtube.com/get_midroll_info?ei=xyz"),
                xhrReq("https://www.youtube.com/youtubei/v1/player/ad_break"),
                xhrReq("https://googleads.g.doubleclick.net/pagead/id"),
                scriptReq("https://static.doubleclick.net/instream/ad_status.js"),
                xhrReq("https://rr1---sn-4g5e6n.googlevideo.com/videoplayback?expire=999&ctier=L&oad=1")
            ),
            trackerRequests = listOf(
                scriptReq("https://www.google-analytics.com/analytics.js"),
                xhrReq("https://www.youtube.com/ptracking?video_id=dQw4w9WgXcQ"),
                imgReq("https://www.youtube.com/ad_data_204?v=1")
            ),
            popupVectors = listOf(
                navPopup("https://www.googleadservices.com/pagead/aclk?sa=L&ai=123")
            ),
            privacyBreakerRequests = listOf(
                navPopup("https://l.facebook.com/l.php?u=https://m.youtube.com/watch?v=dQw4w9WgXcQ"),
                scriptReq("https://fundingchoicesmessages.google.com/i/pub-yt")
            ),
            trackedOutboundUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ&utm_source=share&fbclid=IwAR999",
            expectedCleanOutboundUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
        ),
        SiteProfile(
            name = "SarkariResult",
            pageUrl = "https://www.sarkariresult.com/",
            safeAssets = listOf(
                SimRequest("https://www.sarkariresult.com/style.css", mapOf("Sec-Fetch-Dest" to "style")),
                scriptReq("https://www.sarkariresult.com/js/main.js"),
                imgReq("https://www.sarkariresult.com/images/logo.png")
            ),
            adRequests = listOf(
                scriptReq("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"),
                frameReq("https://googleads.g.doubleclick.net/pagead/ads?client=ca-pub-1"),
                scriptReq("https://cdn.taboola.com/libtrc/sarkariresult/loader.js"),
                scriptReq("https://widgets.outbrain.com/outbrain.js"),
                scriptReq("https://jsc.mgid.com/s/a/sarkariresult.js"),
                scriptReq("https://cdn.adskeeper.com/widget.js"),
                scriptReq("https://fundingchoicesmessages.google.com/i/pub-123456")
            ),
            trackerRequests = listOf(
                scriptReq("https://www.google-analytics.com/analytics.js"),
                scriptReq("https://www.googletagmanager.com/gtag/js?id=G-TEST123"),
                scriptReq("https://connect.facebook.net/en_US/fbevents.js"),
                imgReq("https://pixel.facebook.com/tr?id=12345"),
                scriptReq("https://sb.scorecardresearch.com/beacon.js")
            ),
            popupVectors = listOf(
                scriptReq("https://c1.popads.net/pop.js"),
                scriptReq("https://cdn.onesignal.com/sdks/OneSignalSDK.js"),
                navPopup("https://adsterra.com/direct-link/987")
            ),
            privacyBreakerRequests = listOf(
                navPopup("https://r.awstrack.me/L0/https://www.sarkariresult.com"),
                navPopup("https://go.redirectingat.com/?id=123&url=https://www.sarkariresult.com")
            ),
            trackedOutboundUrl = "https://www.sarkariresult.com/latest-jobs/?utm_source=portal&fbclid=fb123&gclid=g123",
            expectedCleanOutboundUrl = "https://www.sarkariresult.com/latest-jobs/"
        ),
        SiteProfile(
            name = "Vegamovies",
            pageUrl = "https://vegamovies.rs/",
            safeAssets = listOf(
                SimRequest("https://vegamovies.rs/wp-content/themes/vega/style.css", mapOf("Sec-Fetch-Dest" to "style")),
                imgReq("https://vegamovies.rs/wp-content/uploads/poster.webp"),
                scriptReq("https://vegamovies.rs/wp-includes/js/jquery.min.js")
            ),
            adRequests = listOf(
                scriptReq("https://www.effectivegatecpm.com/x9/invoke.js"),
                scriptReq("https://www.highperformanceformat.com/abc/invoke.js"),
                scriptReq("https://cdn.monetag.com/tag.js"),
                scriptReq("https://onclickmega.com/afu.php"),
                scriptReq("https://wayfarerorthodox.com/afu.php"),
                scriptReq("https://profitableratecpm.com/tag.js"),
                scriptReq("https://acscdn.com/script/aclib.js")
            ),
            trackerRequests = listOf(
                scriptReq("https://s10.histats.com/js15_as.js"),
                scriptReq("https://www.googletagmanager.com/gtag/js?id=G-VEGA"),
                xhrReq("https://mc.yandex.ru/watch/123456")
            ),
            popupVectors = listOf(
                scriptReq("https://c1.popads.net/pop.js"),
                scriptReq("https://cdn.popcash.net/pop.js"),
                scriptReq("https://propellerads.com/tag.min.js"),
                scriptReq("https://ads.exoclick.com/ads.js"),
                navPopup("https://propellerpops.com/go/1"),
                navPopup("https://juicyads.com/go/99"),
                navPopup("https://in-page-push.com/push.js")
            ),
            privacyBreakerRequests = listOf(
                scriptReq("https://coinhive.com/lib/coinhive.min.js"),
                scriptReq("https://load.jsecoin.com/load.js"),
                navPopup("https://ouo.io/qs/abc123?s=https://vegamovies.rs")
            ),
            trackedOutboundUrl = "https://vegamovies.rs/download-movie/?utm_medium=banner&utm_campaign=vega&igshid=ig9",
            expectedCleanOutboundUrl = "https://vegamovies.rs/download-movie/"
        ),
        SiteProfile(
            name = "Forbes",
            pageUrl = "https://www.forbes.com/sites/technology/",
            safeAssets = listOf(
                SimRequest("https://www.forbes.com/styles/article.css", mapOf("Sec-Fetch-Dest" to "style")),
                scriptReq("https://www.forbes.com/assets/app.js"),
                imgReq("https://imageio.forbes.com/specials-images/imageserve/hero.jpg")
            ),
            adRequests = listOf(
                scriptReq("https://securepubads.g.doubleclick.net/tag/js/gpt.js"),
                scriptReq("https://c.amazon-adsystem.com/aax2/apstag.js"),
                scriptReq("https://static.criteo.net/js/ld/publishertag.js"),
                scriptReq("https://ads.pubmatic.com/AdServer/js/pwt.js"),
                scriptReq("https://fastlane.rubiconproject.com/a/api/fastlane.json"),
                scriptReq("https://a.teads.tv/page/123/tag"),
                scriptReq("https://js-sec.indexww.com/ht/p/184323.js")
            ),
            trackerRequests = listOf(
                scriptReq("https://static.chartbeat.com/js/chartbeat.js"),
                scriptReq("https://sb.scorecardresearch.com/beacon.js"),
                scriptReq("https://static.hotjar.com/c/hotjar-123.js"),
                scriptReq("https://edge.fullstory.com/s/fs.js"),
                scriptReq("https://cdn.permutive.com/sdk.js"),
                scriptReq("https://openfpcdn.io/fingerprintjs/v4")
            ),
            popupVectors = listOf(
                scriptReq("https://cdn.onesignal.com/sdks/OneSignalSDK.js"),
                navPopup("https://pushame.com/subscribe")
            ),
            privacyBreakerRequests = listOf(
                navPopup("https://go.skimresources.com/?id=99&url=https://example.com"),
                navPopup("https://click.linksynergy.com/fs-bin/click?id=1"),
                scriptReq("https://beacon.krxd.net/optout_check")
            ),
            trackedOutboundUrl = "https://www.forbes.com/sites/technology/article/?utm_source=x&gclid=EAI123&mkt_tok=tok99",
            expectedCleanOutboundUrl = "https://www.forbes.com/sites/technology/article/"
        ),
        SiteProfile(
            name = "Speedtest",
            pageUrl = "https://www.speedtest.net/",
            safeAssets = listOf(
                SimRequest("https://www.speedtest.net/assets/app.css", mapOf("Sec-Fetch-Dest" to "style")),
                scriptReq("https://www.speedtest.net/assets/engine.js"),
                xhrReq("https://www.speedtest.net/api/js/servers")
            ),
            adRequests = listOf(
                scriptReq("https://ib.adnxs.com/ut/v3/prebid"),
                scriptReq("https://u.openx.net/w/1.0/jstag"),
                scriptReq("https://native.sharethrough.com/assets/sfp.js"),
                scriptReq("https://tlx.3lift.com/header/auction"),
                scriptReq("https://rtb.spotxchange.com/v1/ads"),
                scriptReq("https://as-sec.casalemedia.com/cygnus")
            ),
            trackerRequests = listOf(
                scriptReq("https://www.clarity.ms/tag/speedtest"),
                xhrReq("https://api-js.mixpanel.com/track/"),
                xhrReq("https://api.segment.io/v1/t"),
                scriptReq("https://cdn.doubleverify.com/dvtp_src.js"),
                scriptReq("https://pixel.quantserve.com/quant.js"),
                scriptReq("https://fpjs.io/v3/agent.js")
            ),
            popupVectors = listOf(
                scriptReq("https://pushengage.com/core/sdk.js"),
                navPopup("https://popads.net/go/speedtest"),
                navPopup("https://clickadu.com/go/redirect")
            ),
            privacyBreakerRequests = listOf(
                scriptReq("https://crypto-loot.com/lib/miner.min.js"),
                scriptReq("https://malware-check.disconnect.me/test.js"),
                navPopup("https://clickserve.dartsearch.net/link/click?lid=1")
            ),
            trackedOutboundUrl = "https://www.speedtest.net/result/12345?utm_campaign=share&_hsenc=enc1&wickedid=w9",
            expectedCleanOutboundUrl = "https://www.speedtest.net/result/12345"
        )
    )

    private fun runModeBenchmarkForSite(site: SiteProfile, mode: AdBlockerMode): ModeBenchmark {
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
        ContentBlockerEngine.setAdBlockerMode(mode)

        var safeFalsePositives = 0
        site.safeAssets.forEach { safe ->
            val intercepted = ContentBlockerEngine.shouldInterceptWebResource(
                fakeRequest(safe.url, isMainFrame = false, headers = safe.headers),
                site.pageUrl
            )
            if (intercepted != null) safeFalsePositives++
            val pageHost = Uri.parse(site.pageUrl).host?.lowercase()
            val reqHost = Uri.parse(safe.url).host?.lowercase()
            if (!YouTubeAdBlocker.isEssentialNonAdYouTubeRequest(safe.url, site.pageUrl) &&
                WebViewAdBlocker.isBlockedRequest(safe.url, reqHost, pageHost)
            ) {
                safeFalsePositives++
            }
        }

        fun evaluateThreat(req: SimRequest): Boolean {
            if (req.isNavigation) {
                val navBlock = ContentBlockerEngine.shouldBlockNavigation(req.url, site.pageUrl) != null
                if (navBlock) return true
                val pageHost = Uri.parse(site.pageUrl).host?.lowercase()
                val reqHost = Uri.parse(req.url).host?.lowercase()
                return !YouTubeAdBlocker.isEssentialNonAdYouTubeRequest(req.url, site.pageUrl) &&
                    WebViewAdBlocker.isBlockedRequest(req.url, reqHost, pageHost)
            }
            val resp = ContentBlockerEngine.shouldInterceptWebResource(
                fakeRequest(req.url, isMainFrame = false, headers = req.headers),
                site.pageUrl
            )
            if (resp != null) {
                // Verify HTTP 200 MIME-matched safe response (never broken HTTP 204)
                assertEquals("Expected HTTP 200 for ${req.url}", 200, resp.statusCode)
                assertEquals("*", resp.responseHeaders["Access-Control-Allow-Origin"])
                return true
            }
            val pageHost = Uri.parse(site.pageUrl).host?.lowercase()
            val reqHost = Uri.parse(req.url).host?.lowercase()
            if (!YouTubeAdBlocker.isEssentialNonAdYouTubeRequest(req.url, site.pageUrl) &&
                WebViewAdBlocker.isBlockedRequest(req.url, reqHost, pageHost)
            ) {
                val inferred = ContentBlockerEngine.inferResourceType(req.url, req.headers)
                val fallbackResp = WebViewAdBlocker.blockedResponse(req.url, inferred)
                assertEquals(200, fallbackResp.statusCode)
                return true
            }
            return false
        }

        val blockedAds = site.adRequests.count { evaluateThreat(it) }
        val blockedTrackers = site.trackerRequests.count { evaluateThreat(it) }
        val blockedPopups = site.popupVectors.count { evaluateThreat(it) }
        val blockedPrivacy = site.privacyBreakerRequests.count { evaluateThreat(it) }

        val cleanedOutbound = ContentBlockerEngine.stripTrackingQueryParams(site.trackedOutboundUrl)
        val strippedTrackedUrl = cleanedOutbound == site.expectedCleanOutboundUrl
        val cosmeticJs = ContentBlockerEngine.buildCosmeticFilterJs(site.pageUrl)

        return ModeBenchmark(
            siteName = site.name,
            mode = mode,
            totalThreats = site.adRequests.size + site.trackerRequests.size + site.popupVectors.size + site.privacyBreakerRequests.size,
            blockedAds = blockedAds,
            blockedTrackers = blockedTrackers,
            blockedPopups = blockedPopups,
            blockedPrivacy = blockedPrivacy,
            strippedTrackedUrl = strippedTrackedUrl,
            cosmeticCssActive = !cosmeticJs.isNullOrBlank(),
            safeFalsePositives = safeFalsePositives
        )
    }

    @Test
    fun `5 websites across Normal High Extreme ad blocker modes report verified performance with zero false positives`() {
        val sites = buildFiveWebsiteProfiles()
        val modes = listOf(AdBlockerMode.NORMAL, AdBlockerMode.HIGH, AdBlockerMode.EXTREME)
        val results = sites.flatMap { site ->
            modes.map { mode -> runModeBenchmarkForSite(site, mode) }
        }

        // Print deterministic performance report for test logs
        results.forEach { r ->
            println(
                "BENCHMARK_ROW|site=${r.siteName}|mode=${r.mode.name}|blocked=${r.totalBlocked}/${r.totalThreats}|rate=${r.blockRatePercent}%|" +
                    "ads=${r.blockedAds}|trackers=${r.blockedTrackers}|popups=${r.blockedPopups}|privacy=${r.blockedPrivacy}|" +
                    "urlClean=${r.strippedTrackedUrl}|cosmetics=${r.cosmeticCssActive}|falsePos=${r.safeFalsePositives}"
            )
        }

        sites.forEachIndexed { idx, site ->
            val normalBm = results[idx * 3]
            val highBm = results[idx * 3 + 1]
            val extremeBm = results[idx * 3 + 2]

            listOf(normalBm, highBm, extremeBm).forEach { bm ->
                assertEquals("Zero false positives required for ${bm.siteName} in ${bm.mode}", 0, bm.safeFalsePositives)
                assertTrue("Expected positive ad/tracker blocking on ${bm.siteName} in ${bm.mode}", bm.totalBlocked >= 5)
            }

            assertFalse("Normal mode keeps cosmetic JS off", normalBm.cosmeticCssActive)
            assertTrue("High mode enables cosmetic JS", highBm.cosmeticCssActive)
            assertTrue("Extreme mode enables cosmetic JS", extremeBm.cosmeticCssActive)

            assertFalse("Normal mode skips query tracking stripping", normalBm.strippedTrackedUrl)
            assertTrue("High mode strips tracking params on ${site.name}", highBm.strippedTrackedUrl)
            assertTrue("Extreme mode strips tracking params on ${site.name}", extremeBm.strippedTrackedUrl)

            // High covers standard ads/trackers/popups/CMPs; Extreme adds cryptomining, hijackers, and aggressive annoyances
            assertTrue("High block rate too low on ${site.name}: ${highBm.blockRatePercent}%", highBm.blockRatePercent >= 75)
            assertTrue("Extreme block rate too low on ${site.name}: ${extremeBm.blockRatePercent}%", extremeBm.blockRatePercent >= 90)
            assertTrue("Extreme must block at least as much as High on ${site.name}", extremeBm.totalBlocked >= highBm.totalBlocked)
            assertTrue("Extreme must block at least as much as Normal on ${site.name}", extremeBm.totalBlocked >= normalBm.totalBlocked)
        }
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }

    @Test
    fun `youtube player ui video playback popup guard and fullscreen chrome hiding work cleanly`() {
        var rootView: View? = null
        var fullscreenStateChanges = mutableListOf<Boolean>()
        var openedNewTabUrls = mutableListOf<String>()

        ContentBlockerEngine.setAdBlockerMode(AdBlockerMode.EXTREME)
        ContentBlockerEngine.resetBlockedCounters()

        composeRule.setContent {
            rootView = androidx.compose.ui.platform.LocalView.current
            BrowsonTheme(themeMode = ThemeMode.DARK) {
                BrowserScreen(
                    url = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
                    navigationTriggerId = 1L,
                    dnsProvider = DnsProvider.SYSTEM,
                    adBlockEnabled = true,
                    forceDarkWeb = true,
                    onNavigationUpdate = { _, _, _, _, _ -> },
                    onClose = {},
                    onOpenUrlInNewTab = { targetUrl, _ -> openedNewTabUrls.add(targetUrl) },
                    onVideoFullscreenChange = { fullscreenStateChanges.add(it) }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("system_webview_engine").assertIsDisplayed()
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()

        val webView = findWebView(rootView)
        assertNotNull("Real WebView must be mounted for YouTube playback", webView)
        webView!!

        // 1. Verify WebView playback settings for YouTube
        assertTrue(webView.settings.javaScriptEnabled)
        assertTrue(webView.settings.domStorageEnabled)
        assertFalse("YouTube autoplay/skip recovery requires mediaPlaybackRequiresUserGesture=false", webView.settings.mediaPlaybackRequiresUserGesture)
        assertTrue(webView.settings.useWideViewPort)
        assertTrue(webView.settings.loadWithOverviewMode)
        assertEquals(WebSettings.LayoutAlgorithm.NORMAL, webView.settings.layoutAlgorithm)
        assertEquals(View.LAYER_TYPE_NONE, webView.layerType)
        assertFalse("UA must strip WebView ; wv token for full YouTube player UI", webView.settings.userAgentString.contains("; wv"))

        val shadowWebView = Shadows.shadowOf(webView)
        val client = shadowWebView.webViewClient
        val chromeClient = shadowWebView.webChromeClient
        assertNotNull(client)
        assertNotNull(chromeClient)

        // 2. Verify live WebViewClient YouTube ad interception vs playback stream preservation
        val watchPage = "https://m.youtube.com/watch?v=dQw4w9WgXcQ"
        assertNull(client.shouldInterceptRequest(webView, fakeRequest("https://rr2---sn-4g5edns7.googlevideo.com/videoplayback?itag=18&mime=video/mp4", headers = mapOf("Referer" to watchPage))))
        assertNull(client.shouldInterceptRequest(webView, fakeRequest("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg", headers = mapOf("Sec-Fetch-Dest" to "image", "Referer" to watchPage))))
        assertNull(client.shouldInterceptRequest(webView, fakeRequest("https://m.youtube.com/youtubei/v1/player?prettyPrint=false", headers = mapOf("Sec-Fetch-Dest" to "empty", "Referer" to watchPage))))
        assertNull(client.shouldInterceptRequest(webView, fakeRequest("https://m.youtube.com/api/timedtext?v=dQw4w9WgXcQ&lang=en", headers = mapOf("Sec-Fetch-Dest" to "empty", "Referer" to watchPage))))

        val ytAdBreakResp = client.shouldInterceptRequest(webView, fakeRequest("https://m.youtube.com/youtubei/v1/player/ad_break", headers = mapOf("Sec-Fetch-Dest" to "empty", "Referer" to watchPage)))
        assertNotNull(ytAdBreakResp)
        assertEquals(200, ytAdBreakResp!!.statusCode)
        assertEquals("application/json", ytAdBreakResp.mimeType)

        val ytVideoAdStream = client.shouldInterceptRequest(webView, fakeRequest("https://rr1---sn-4g5e6n.googlevideo.com/videoplayback?expire=999&oad=1", headers = mapOf("Referer" to watchPage)))
        assertNotNull(ytVideoAdStream)
        assertEquals(200, ytVideoAdStream!!.statusCode)

        val ytAdDoubleClick = client.shouldInterceptRequest(webView, fakeRequest("https://googleads.g.doubleclick.net/pagead/viewthroughconversion/1", headers = mapOf("Sec-Fetch-Dest" to "script", "Referer" to watchPage)))
        assertNotNull(ytAdDoubleClick)
        assertEquals(200, ytAdDoubleClick!!.statusCode)

        // 3. Verify YouTubeAdBlocker JS + SystemWebViewEngine Layout JS compatibility fixes
        val ytAdJs = YouTubeAdBlocker.YOUTUBE_ADBLOCK_JS
        assertTrue(ytAdJs.contains("mpMutedDuringAd"))
        assertTrue(ytAdJs.contains("try { delete node[adKey]; } catch (e) {}"))
        assertTrue(ytAdJs.contains("ytm-in-feed-ad-layout-renderer"))

        val ytLayoutJs = SystemWebViewEngine.buildYouTubeLayoutFixJs()
        assertTrue("Shorts must not receive home-grid browse class", ytLayoutJs.contains("browson-yt-shorts"))
        assertTrue("Sound recovery must wait until ad is not showing", ytLayoutJs.contains("!isAdShowing"))

        // 4. Verify non-gesture popup blocking inside WebChromeClient.onCreateWindow
        val beforePopups = ContentBlockerEngine.state.value.blockedPopupsCount
        val created = chromeClient.onCreateWindow(webView, false, false, Message())
        assertFalse("Unprompted window.open popup must be blocked", created)
        assertEquals(beforePopups + 1, ContentBlockerEngine.state.value.blockedPopupsCount)

        // 5. Verify YouTube HTML5 fullscreen video hides top address bar and notifies MainActivity chrome
        val fsContainer = FrameLayout(context)
        var callbackHidden = false
        val fakeCallback = WebChromeClient.CustomViewCallback { callbackHidden = true }
        composeRule.runOnUiThread {
            chromeClient.onShowCustomView(fsContainer, fakeCallback)
        }
        composeRule.waitForIdle()
        assertTrue(fullscreenStateChanges.lastOrNull() == true)
        composeRule.onNodeWithTag("classic_top_address_bar").assertDoesNotExist()

        composeRule.runOnUiThread {
            chromeClient.onHideCustomView()
        }
        composeRule.waitForIdle()
        assertFalse(callbackHidden)
        assertTrue(fullscreenStateChanges.lastOrNull() == false)
        composeRule.onNodeWithTag("classic_top_address_bar").assertIsDisplayed()

        assertTrue(openedNewTabUrls.isEmpty())
        ContentBlockerEngine.resetToDefaults()
        ContentBlockerEngine.resetBlockedCounters()
    }
}
