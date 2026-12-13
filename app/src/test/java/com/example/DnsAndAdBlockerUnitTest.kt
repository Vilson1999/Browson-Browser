package com.example

import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerFilterCatalog
import com.example.blocker.BuiltInBaselineFilters
import com.example.dns.CustomDnsServer
import com.example.dns.CustomDnsValidator
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import com.example.ui.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors

class DnsAndAdBlockerUnitTest {

    @Test
    fun `three diamond ad blocker modes map cleanly across bundled webview-compatible lists`() {
        assertEquals(listOf(AdBlockerMode.LITE, AdBlockerMode.NORMAL, AdBlockerMode.HIGH), AdBlockerMode.entries)

        val liteAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.LITE)
        assertEquals(listOf(BlockerFilterCatalog.URL_DIAMOND_ADS_LITE), liteAds.map { it.url })

        val normalAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL)
        assertEquals(listOf(BlockerFilterCatalog.URL_DIAMOND_ADS_NORMAL), normalAds.map { it.url })

        val highAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.HIGH)
        assertEquals(listOf(BlockerFilterCatalog.URL_DIAMOND_ADS_HIGH), highAds.map { it.url })

        // Popups, Trackers, and Privacy use their dedicated Diamond lists across all modes
        assertEquals(
            listOf(BlockerFilterCatalog.URL_DIAMOND_POPUPS),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.LITE).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_DIAMOND_TRACKERS),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.TRACKERS, AdBlockerMode.NORMAL).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_DIAMOND_PRIVACY),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.MALWARE, AdBlockerMode.HIGH).map { it.url }
        )

        // Active sources per mode have zero duplicate assetPaths: 4 active categories -> 4 distinct Diamond lists
        val activeLite = BlockerFilterCatalog.activeSources(true, AdBlockerMode.LITE, true, true, true)
        val activeNormal = BlockerFilterCatalog.activeSources(true, AdBlockerMode.NORMAL, true, true, true)
        val activeHigh = BlockerFilterCatalog.activeSources(true, AdBlockerMode.HIGH, true, true, true)
        assertEquals(4, activeLite.size)
        assertEquals(4, activeNormal.size)
        assertEquals(4, activeHigh.size)
        assertEquals(activeLite.size, activeLite.distinctBy { it.assetPath }.size)
        assertEquals(activeNormal.size, activeNormal.distinctBy { it.assetPath }.size)
        assertEquals(activeHigh.size, activeHigh.distinctBy { it.assetPath }.size)

        // All legacy third-party lists are removed
        val allUrls = BlockerFilterCatalog.ALL_UNIQUE_SOURCES.map { it.url }
        assertTrue(allUrls.none { it.startsWith("http") })
    }

    @Test
    fun `diamond modes differentiate ads tiers and isolate trackers privacy and popups`() {
        val liteAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.LITE)
        val normalAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL)
        val highAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.HIGH)

        // Core major ad network blocked across all 3 Diamond Ads tiers
        assertNotNull(liteAds.matches("pagead2.googlesyndication.com", "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", isThirdParty = true))
        assertNotNull(normalAds.matches("pagead2.googlesyndication.com", "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", isThirdParty = true))
        assertNotNull(highAds.matches("pagead2.googlesyndication.com", "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", isThirdParty = true))

        // Native/SSP networks added in Normal & High (excluded from Lite)
        assertNull(liteAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(normalAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(highAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))

        // Heavy streaming/popunder networks reserved for High tier
        assertNull(liteAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
        assertNull(normalAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
        assertNotNull(highAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))

        // Diamond Trackers baseline works across modes
        val trackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.LITE)
        assertNotNull(trackers.matches("s10.histats.com", "https://s10.histats.com/js15.js", isThirdParty = true))
        assertNotNull(trackers.matches("sb.scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertTrue(trackers.trackingQueryParams.contains("utm_source"))

        // Diamond Privacy baseline blocks link trackers, phishing & miners and strips tracking query params
        val privacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.LITE)
        assertNotNull(privacy.matches("malware-check.disconnect.me", "https://malware-check.disconnect.me/test", isThirdParty = true))
        assertNotNull(privacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNotNull(privacy.matches("jsecoin.com", "https://load.jsecoin.com/load.js", isThirdParty = true))
        assertTrue(privacy.trackingQueryParams.contains("utm_source"))

        // Diamond Popups baseline blocks popup redirects, scripts, and overlay/cookie CSS selectors
        val popups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.LITE)
        assertNotNull(popups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(popups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))
        assertTrue(popups.cosmeticSelectorsForHost("example.org").contains("#onetrust-consent-sdk"))
        assertTrue(popups.cosmeticSelectorsForHost("example.org").contains(".newsletter-popup"))
    }

    @Test
    fun `custom dns validator parses IPv4, IPv4 port, DoH URLs, and rejects invalid inputs`() {
        val ipv4 = CustomDnsValidator.parseAndValidate("AdGuard IP", "94.140.14.14").getOrThrow()
        assertFalse(ipv4.isDoh)
        assertEquals("AdGuard IP", ipv4.name)
        assertEquals("94.140.14.14" to 53, ipv4.hostPort())

        val ipv4Port = CustomDnsValidator.parseAndValidate("", "192.168.1.2:5353").getOrThrow()
        assertFalse(ipv4Port.isDoh)
        assertEquals("192.168.1.2:5353", ipv4Port.name)
        assertEquals("192.168.1.2" to 5353, ipv4Port.hostPort())

        val dohFull = CustomDnsValidator.parseAndValidate("NextDNS", "https://dns.nextdns.io/abc123").getOrThrow()
        assertTrue(dohFull.isDoh)
        assertEquals("https://dns.nextdns.io/abc123", dohFull.address)
        assertEquals("dns.nextdns.io" to 443, dohFull.hostPort())

        val dohBare = CustomDnsValidator.parseAndValidate("My DoH", "dns.quad9.net/dns-query").getOrThrow()
        assertTrue(dohBare.isDoh)
        assertEquals("https://dns.quad9.net/dns-query", dohBare.address)

        assertTrue(CustomDnsValidator.parseAndValidate("Bad", "").isFailure)
        assertTrue(CustomDnsValidator.parseAndValidate("Bad", "http://dns.example.com/dns-query").isFailure)
        assertTrue(CustomDnsValidator.parseAndValidate("Bad", "999.1.1.1").isFailure)
        assertTrue(CustomDnsValidator.parseAndValidate("Bad", "1.1.1.1:70000").isFailure)
    }

    @Test
    fun `viewModel supports adding selecting switching and deleting manual custom dns`() {
        val viewModel = BrowserViewModel()
        assertNull(viewModel.uiState.value.activeCustomDnsId)
        assertEquals(DnsProvider.CLOUDFLARE, viewModel.uiState.value.dnsProvider)

        val added = viewModel.addCustomDns("My PiHole", "192.168.1.10").getOrThrow()
        assertEquals(1, viewModel.uiState.value.customDnsServers.size)
        assertEquals(added.id, viewModel.uiState.value.activeCustomDnsId)
        assertEquals("My PiHole", viewModel.uiState.value.activeDnsLabel)

        val doh = viewModel.addCustomDns("NextDNS", "https://dns.nextdns.io/deadbeef").getOrThrow()
        assertEquals(2, viewModel.uiState.value.customDnsServers.size)
        assertEquals(doh.id, viewModel.uiState.value.activeCustomDnsId)

        // Switch back to a built-in provider -> clears active custom DNS
        viewModel.setDnsProvider(DnsProvider.CLOUDFLARE)
        assertNull(viewModel.uiState.value.activeCustomDnsId)
        assertEquals("Cloudflare", viewModel.uiState.value.activeDnsLabel)

        // Select custom DNS again, then delete it
        viewModel.selectCustomDns(added.id)
        assertEquals(added.id, viewModel.uiState.value.activeCustomDnsId)
        viewModel.removeCustomDns(added.id)
        assertNull(viewModel.uiState.value.activeCustomDnsId)
        assertEquals(1, viewModel.uiState.value.customDnsServers.size)
    }

    @Test
    fun `custom udp dns checkDnsConnection and resolveHost verify live A-record and sinkhole blocking`() {
        WebViewDnsResolver.clearCache()
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { serverSocket ->
            serverSocket.soTimeout = 3000
            val port = serverSocket.localPort
            val executor = Executors.newSingleThreadExecutor()
            val future = executor.submit {
                repeat(2) {
                    val buf = ByteArray(512)
                    val reqPacket = DatagramPacket(buf, buf.size)
                    serverSocket.receive(reqPacket)
                    val qLen = reqPacket.length
                    // Parse QNAME to distinguish example.com vs ads.example.com
                    val qName = String(buf, 12, (qLen - 16).coerceAtLeast(0), Charsets.US_ASCII)
                    val returnIp = if (qName.contains("ads")) {
                        byteArrayOf(0, 0, 0, 0)
                    } else {
                        byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34)
                    }
                    val out = ByteArrayOutputStream()
                    // Copy transaction ID, set QR=1 (0x81 0x80), QDCOUNT=1, ANCOUNT=1
                    out.write(buf, 0, 2)
                    out.write(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
                    // Question section copied verbatim
                    out.write(buf, 12, qLen - 12)
                    // Answer: compression pointer 0xC0 0x0C, TYPE=A, CLASS=IN, TTL=60, RDLENGTH=4, RDATA
                    out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, 0x04))
                    out.write(returnIp)
                    val respBytes = out.toByteArray()
                    serverSocket.send(DatagramPacket(respBytes, respBytes.size, reqPacket.address, reqPacket.port))
                }
            }

            val customServer = CustomDnsServer(
                id = "local_test_udp",
                name = "Local UDP DNS",
                address = "127.0.0.1:$port",
                isDoh = false
            )

            val health = WebViewDnsResolver.checkDnsConnection(
                provider = DnsProvider.CLOUDFLARE,
                customDns = customServer,
                testHost = "example.com"
            )
            assertTrue(health.isWorking)
            assertEquals("Local UDP DNS", health.serverLabel)
            assertEquals("Custom UDP DNS", health.protocol)
            assertEquals(listOf("93.184.216.34"), health.resolvedIps)

            val sinkholeLookup = WebViewDnsResolver.resolveHost(
                host = "ads.example.com",
                provider = DnsProvider.CLOUDFLARE,
                customDns = customServer
            )
            assertTrue(sinkholeLookup.isBlocked)
            assertTrue(sinkholeLookup.ips.isEmpty())

            future.get()
            executor.shutdownNow()
        }
    }

    @Test
    fun `subresource rules do not block main-frame redirects and redirect params are preserved`() {
        val bucket = com.example.blocker.FilterListParser.parseText(
            """
            ||partner-site.example^${'$'}script
            ||cdn-assets.example^${'$'}third-party,image
            ||embed-only.example^${'$'}subdocument
            /tracker/event.js${'$'}script,third-party
            ||popup-ad.example^${'$'}popup
            """.trimIndent()
        )

        // Subresource-only rules must block subresources...
        assertNotNull(
            bucket.matches(
                requestHost = "partner-site.example",
                requestUrlLower = "https://partner-site.example/app.js",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.SCRIPT,
                isPopupContext = false
            )
        )
        assertNotNull(
            bucket.matches(
                requestHost = "cdn-assets.example",
                requestUrlLower = "https://cdn-assets.example/banner.png",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.IMAGE,
                isPopupContext = false
            )
        )

        // ...but must NOT block main-frame link clicks or redirects
        assertNull(
            bucket.matches(
                requestHost = "partner-site.example",
                requestUrlLower = "https://partner-site.example/article",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.OTHER,
                isPopupContext = true
            )
        )
        assertNull(
            bucket.matches(
                requestHost = "cdn-assets.example",
                requestUrlLower = "https://cdn-assets.example/landing",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.OTHER,
                isPopupContext = true
            )
        )
        assertNull(
            bucket.matches(
                requestHost = "embed-only.example",
                requestUrlLower = "https://embed-only.example/page",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.OTHER,
                isPopupContext = true
            )
        )

        // Actual $popup rules still block main-frame popups
        assertNotNull(
            bucket.matches(
                requestHost = "popup-ad.example",
                requestUrlLower = "https://popup-ad.example/go",
                pageHost = "news.example",
                isThirdParty = true,
                resourceType = com.example.blocker.BlockerResourceType.OTHER,
                isPopupContext = true
            )
        )

        // Redirect query params like url, target, next, redirect_uri, eurl must be preserved
        val parsedWithRemoveparam = com.example.blocker.FilterListParser.parseText(
            """
            *${'$'}removeparam=utm_source
            *${'$'}removeparam=url
            *${'$'}removeparam=target
            *${'$'}removeparam=eurl
            """.trimIndent()
        )
        assertTrue(parsedWithRemoveparam.trackingQueryParams.contains("utm_source"))
        assertFalse(parsedWithRemoveparam.trackingQueryParams.contains("url"))
        assertFalse(parsedWithRemoveparam.trackingQueryParams.contains("target"))
        assertFalse(parsedWithRemoveparam.trackingQueryParams.contains("eurl"))
    }

    @Test
    fun `blocked popup pill open bypass allows exact popup url once and normalizes host`() {
        val engine = com.example.blocker.ContentBlockerEngine
        engine.resetToDefaults()

        val httpPopup = "http://offers.popup-example.com/promo?id=42"
        engine.allowPopupNavigationOnce(httpPopup)

        // Exact or HTTPS-upgraded URL succeeds once, then is consumed
        assertTrue(engine.consumeAllowedPopupNavigation("https://offers.popup-example.com/promo?id=42"))
        assertFalse(engine.consumeAllowedPopupNavigation("https://offers.popup-example.com/promo?id=42"))
        assertFalse(engine.consumeAllowedPopupNavigation(httpPopup))

        // Temporary popup host allow normalizes www. prefix
        assertFalse(engine.isPopupHostTemporarilyAllowed("www.popup-host.example"))
        engine.allowPopupHostTemporarily("https://www.popup-host.example/landing")
        assertTrue(engine.isPopupHostTemporarilyAllowed("popup-host.example"))
        assertTrue(engine.isPopupHostTemporarilyAllowed("www.popup-host.example"))

        engine.resetToDefaults()
        assertFalse(engine.isPopupHostTemporarilyAllowed("popup-host.example"))
    }

    @Test
    fun `tool menu includes ad blocker and dns defaults and toggles dns on and off`() {
        val catalog = com.example.model.BrowserToolCatalog
        assertTrue("ad_block" in catalog.ALLOWED_TOOL_MENU_IDS)
        assertTrue("dns" in catalog.ALLOWED_TOOL_MENU_IDS)
        assertTrue("ad_block" in catalog.DEFAULT_ACTIVE_IDS)
        assertTrue("dns" in catalog.DEFAULT_ACTIVE_IDS)
        assertEquals(com.example.ui.SettingsMenuPage.DNS, catalog.settingsPageForTool("dns"))
        assertEquals(com.example.ui.SettingsMenuPage.ADS_BLOCKER, catalog.settingsPageForTool("ad_block"))

        val viewModel = BrowserViewModel()
        assertTrue(viewModel.uiState.value.dnsEnabled)
        assertTrue("ad_block" in viewModel.uiState.value.activeToolMenuIds)
        assertTrue("dns" in viewModel.uiState.value.activeToolMenuIds)

        viewModel.setDnsEnabled(false)
        assertFalse(viewModel.uiState.value.dnsEnabled)

        viewModel.setDnsEnabled(true)
        assertTrue(viewModel.uiState.value.dnsEnabled)
    }
}
