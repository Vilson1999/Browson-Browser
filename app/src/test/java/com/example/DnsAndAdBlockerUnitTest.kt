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
            assertEquals("Custom UDP/TCP DNS", health.protocol)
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
        assertTrue("proxy" in catalog.ALLOWED_TOOL_MENU_IDS)
        assertTrue("ad_block" in catalog.DEFAULT_ACTIVE_IDS)
        assertTrue("dns" in catalog.DEFAULT_ACTIVE_IDS)
        assertTrue("proxy" in catalog.DEFAULT_ACTIVE_IDS)
        assertEquals(com.example.ui.SettingsMenuPage.DNS, catalog.settingsPageForTool("dns"))
        assertEquals(com.example.ui.SettingsMenuPage.PROXY_SERVER, catalog.settingsPageForTool("proxy"))
        assertEquals(com.example.ui.SettingsMenuPage.ADS_BLOCKER, catalog.settingsPageForTool("ad_block"))

        val viewModel = BrowserViewModel()
        assertTrue(viewModel.uiState.value.dnsEnabled)
        assertTrue("ad_block" in viewModel.uiState.value.activeToolMenuIds)
        assertTrue("dns" in viewModel.uiState.value.activeToolMenuIds)
        assertTrue("proxy" in viewModel.uiState.value.activeToolMenuIds)

        viewModel.setDnsEnabled(false)
        assertFalse(viewModel.uiState.value.dnsEnabled)

        viewModel.setDnsEnabled(true)
        assertTrue(viewModel.uiState.value.dnsEnabled)
    }

    @Test
    fun `six built-in free doh providers are configured and selectable with correct nxdomain policy`() {
        val visibleProviders = listOf(
            DnsProvider.CLOUDFLARE,
            DnsProvider.GOOGLE,
            DnsProvider.QUAD9,
            DnsProvider.ADGUARD,
            DnsProvider.OPENDNS,
            DnsProvider.CONTROLD
        )
        assertEquals(6, visibleProviders.size)
        val vm = BrowserViewModel()
        visibleProviders.forEach { provider ->
            assertNotNull(provider.dohEndpoint)
            assertTrue(provider.dohEndpoint!!.startsWith("https://"))
            vm.setDnsProvider(provider)
            assertEquals(provider, vm.uiState.value.dnsProvider)
            assertEquals(provider.label, vm.uiState.value.activeDnsLabel)
        }
        assertTrue(DnsProvider.QUAD9.blocksWithNxDomain)
        assertFalse(DnsProvider.ADGUARD.blocksWithNxDomain)
        assertFalse(DnsProvider.OPENDNS.blocksWithNxDomain)
        assertFalse(DnsProvider.CONTROLD.blocksWithNxDomain)
        assertFalse(DnsProvider.CLOUDFLARE.blocksWithNxDomain)
        assertFalse(DnsProvider.GOOGLE.blocksWithNxDomain)
    }

    @Test
    fun `custom dns validator normalizes root slash query strings and custom doh ports`() {
        val withSlash = CustomDnsValidator.parseAndValidate("Root Slash", "https://dns.example.com/").getOrThrow()
        assertEquals("https://dns.example.com/dns-query", withSlash.address)
        assertEquals("dns.example.com" to 443, withSlash.hostPort())

        val withQuery = CustomDnsValidator.parseAndValidate("Query", "https://dns.example.com?token=abc").getOrThrow()
        assertEquals("https://dns.example.com/dns-query?token=abc", withQuery.address)
        assertEquals("dns.example.com" to 443, withQuery.hostPort())

        val withPort = CustomDnsValidator.parseAndValidate("Local DoH", "https://dns.home.local:8443/dns-query").getOrThrow()
        assertEquals("dns.home.local" to 8443, withPort.hostPort())
    }

    @Test
    fun `wire dns parser rejects non-response qr bit detects cname sinkhole and respects nxdomain flag`() {
        // Non-response packet (QR=0) must be rejected so HTML/echo responses aren't treated as valid DNS
        val queryOnly = WebViewDnsResolver.buildDnsAQuery("example.com", txId = 0x1234, includeEdns0 = false)
        assertNull(
            WebViewDnsResolver.parseDnsAResponse(
                host = "example.com",
                data = queryOnly,
                expectedTxId = 0x1234,
                provider = DnsProvider.CLOUDFLARE,
                startMs = System.currentTimeMillis()
            )
        )

        // Build CNAME sinkhole response pointing to blockpage.opendns.com
        val cnameOut = ByteArrayOutputStream()
        // ID=0, QR=1 RD=1 RA=1 (0x81 0x80), QD=1, AN=1, NS=0, AR=0
        cnameOut.write(byteArrayOf(0x00, 0x00, 0x81.toByte(), 0x80.toByte(), 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
        // Question: bad.example. A IN
        cnameOut.write(byteArrayOf(3, 'b'.code.toByte(), 'a'.code.toByte(), 'd'.code.toByte(), 7, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(), 0, 0, 1, 0, 1))
        val targetLabels = listOf("blockpage", "opendns", "com")
        val rdata = ByteArrayOutputStream()
        targetLabels.forEach { lbl ->
            rdata.write(lbl.length)
            rdata.write(lbl.toByteArray(Charsets.US_ASCII))
        }
        rdata.write(0)
        val rdataBytes = rdata.toByteArray()
        // Answer: ptr 0xC00C, TYPE=CNAME (5), CLASS=IN, TTL=60, RDLENGTH, RDATA
        cnameOut.write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x05, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, rdataBytes.size.toByte()))
        cnameOut.write(rdataBytes)

        val cnameResult = WebViewDnsResolver.parseDnsAResponse(
            host = "bad.example",
            data = cnameOut.toByteArray(),
            provider = DnsProvider.OPENDNS,
            startMs = System.currentTimeMillis()
        )
        assertNotNull(cnameResult)
        assertTrue(cnameResult!!.isBlocked)

        // NXDOMAIN packet (RCODE=3, AN=0)
        val nxOut = ByteArrayOutputStream()
        nxOut.write(byteArrayOf(0x00, 0x00, 0x81.toByte(), 0x83.toByte(), 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        nxOut.write(byteArrayOf(4, 'n'.code.toByte(), 'o'.code.toByte(), 'p'.code.toByte(), 'e'.code.toByte(), 7, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(), 'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(), 0, 0, 1, 0, 1))
        val nxBytes = nxOut.toByteArray()

        val adguardNx = WebViewDnsResolver.parseDnsAResponse(
            host = "nope.example",
            data = nxBytes,
            provider = DnsProvider.ADGUARD,
            startMs = System.currentTimeMillis()
        )
        assertNotNull(adguardNx)
        assertFalse(adguardNx!!.isBlocked)
        assertEquals(3, adguardNx.rcode)

        val quad9Nx = WebViewDnsResolver.parseDnsAResponse(
            host = "nope.example",
            data = nxBytes,
            provider = DnsProvider.QUAD9,
            startMs = System.currentTimeMillis()
        )
        assertNotNull(quad9Nx)
        assertTrue(quad9Nx!!.isBlocked)
    }

    @Test
    fun `custom dns nxdomain cross-check detects blocks without flagging real nonexistent domains`() {
        val nxResult = com.example.network.DnsLookupResult(
            host = "ads.example.com",
            ips = emptyList(),
            isBlocked = false,
            provider = DnsProvider.CLOUDFLARE,
            latencyMs = 12L,
            viaDoh = true,
            customDnsName = "NextDNS",
            rcode = 3
        )
        val blocked = WebViewDnsResolver.reconcileCustomNxDomainBlock("ads.example.com", nxResult) { host ->
            com.example.network.DnsLookupResult(
                host = host,
                ips = listOf("93.184.216.34"),
                isBlocked = false,
                provider = DnsProvider.CLOUDFLARE,
                latencyMs = 18L,
                viaDoh = true,
                rcode = 0
            )
        }
        assertTrue(blocked.isBlocked)
        assertTrue(blocked.ips.isEmpty())

        val trulyMissing = WebViewDnsResolver.reconcileCustomNxDomainBlock("nonexistent.invalid", nxResult) { host ->
            com.example.network.DnsLookupResult(
                host = host,
                ips = emptyList(),
                isBlocked = false,
                provider = DnsProvider.CLOUDFLARE,
                latencyMs = 18L,
                viaDoh = true,
                rcode = 3
            )
        }
        assertFalse(trulyMissing.isBlocked)
    }

    @Test
    fun `json doh ede comment matcher detects RFC 8914 block codes and proxy routes doh client`() {
        assertTrue(WebViewDnsResolver.hasEdeBlockComment("EDE(15): Blocked by policy"))
        assertTrue(WebViewDnsResolver.hasEdeBlockComment("ede(16): Censored"))
        assertTrue(WebViewDnsResolver.hasEdeBlockComment("EDE(17): Filtered"))
        assertFalse(WebViewDnsResolver.hasEdeBlockComment("EDE(1): Unsupported DNSKEY"))
        assertFalse(WebViewDnsResolver.hasEdeBlockComment(""))

        val base = okhttp3.OkHttpClient()
        val originalSettings = com.example.proxy.ProxyManager.currentSettings()
        try {
            com.example.proxy.ProxyManager.updateActiveSettings(com.example.proxy.ProxySettings(enabled = false))
            assertTrue(com.example.proxy.ProxyManager.getOkHttpClientForDoh(base) === base)

            val proxyServer = com.example.proxy.ProxyServer(
                id = "test_doh_proxy",
                name = "Test Proxy",
                type = com.example.proxy.ProxyType.HTTP,
                host = "127.0.0.1",
                port = 8080
            )
            com.example.proxy.ProxyManager.updateActiveSettings(
                com.example.proxy.ProxySettings(
                    enabled = true,
                    servers = listOf(proxyServer),
                    activeProxyId = proxyServer.id,
                    routeDownloads = false,
                    routeSuggestions = false
                )
            )
            val proxiedClient = com.example.proxy.ProxyManager.getOkHttpClientForDoh(base)
            assertTrue(proxiedClient !== base)
        } finally {
            com.example.proxy.ProxyManager.updateActiveSettings(originalSettings)
        }
    }

    @Test
    fun `dns upgrades support truncated udp tcp fallback aaaa queries ede 18 and ipv6 mapped sinkholes`() {
        val aaaaQuery = WebViewDnsResolver.buildDnsQuery("ipv6.example", qType = 28, txId = 0x4242, includeEdns0 = false)
        // Confirm QTYPE=28 (0x00, 0x1C) precedes QCLASS=1 (0x00, 0x01)
        assertEquals(0x00.toByte(), aaaaQuery[aaaaQuery.size - 4])
        assertEquals(0x1C.toByte(), aaaaQuery[aaaaQuery.size - 3])

        assertTrue(WebViewDnsResolver.hasEdeBlockComment("EDE(18): Prohibited"))
        assertTrue(WebViewDnsResolver.isIpv6MappedSinkhole("::ffff:0.0.0.0"))
        assertTrue(WebViewDnsResolver.isIpv6MappedSinkhole("::ffff:127.0.0.1"))
        assertFalse(WebViewDnsResolver.isIpv6MappedSinkhole("::ffff:93.184.216.34"))

        // Verify UDP TC=1 triggers TCP fallback over the same local port
        WebViewDnsResolver.clearCache()
        val udpSocket = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        val port = udpSocket.localPort
        val tcpServer = java.net.ServerSocket(port, 2, InetAddress.getByName("127.0.0.1"))
        udpSocket.soTimeout = 3000
        tcpServer.soTimeout = 3000
        val executor = Executors.newFixedThreadPool(2)
        try {
            val udpFuture = executor.submit {
                val buf = ByteArray(512)
                val req = DatagramPacket(buf, buf.size)
                udpSocket.receive(req)
                val tcResp = ByteArrayOutputStream().apply {
                    write(buf, 0, 2)
                    // QR=1, TC=1, RD=1, RA=1 (0x83, 0x80)
                    write(byteArrayOf(0x83.toByte(), 0x80.toByte(), 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
                    write(buf, 12, req.length - 12)
                }.toByteArray()
                assertTrue(WebViewDnsResolver.isTruncatedDnsPacket(tcResp))
                udpSocket.send(DatagramPacket(tcResp, tcResp.size, req.address, req.port))
            }
            val tcpFuture = executor.submit {
                tcpServer.accept().use { client ->
                    client.soTimeout = 3000
                    val input = client.getInputStream()
                    val lenBuf = ByteArray(2)
                    assertEquals(2, input.read(lenBuf))
                    val qLen = ((lenBuf[0].toInt() and 0xFF) shl 8) or (lenBuf[1].toInt() and 0xFF)
                    val qBuf = ByteArray(qLen)
                    var read = 0
                    while (read < qLen) {
                        val n = input.read(qBuf, read, qLen - read)
                        if (n <= 0) break
                        read += n
                    }
                    // Build response skipping EDNS0 OPT additional bytes from question echo
                    var qEnd = 12
                    while (qEnd < qLen && qBuf[qEnd].toInt() != 0) {
                        qEnd += (qBuf[qEnd].toInt() and 0xFF) + 1
                    }
                    val questionBytes = qBuf.copyOfRange(12, qEnd + 5)
                    val resp = ByteArrayOutputStream().apply {
                        write(qBuf, 0, 2)
                        write(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00))
                        write(questionBytes)
                        write(byteArrayOf(0xC0.toByte(), 0x0C, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x3C, 0x00, 0x04))
                        write(byteArrayOf(93.toByte(), 184.toByte(), 216.toByte(), 34))
                    }.toByteArray()
                    val out = client.getOutputStream()
                    out.write((resp.size ushr 8) and 0xFF)
                    out.write(resp.size and 0xFF)
                    out.write(resp)
                    out.flush()
                }
            }
            val server = CustomDnsServer(id = "tcp_fallback_test", name = "Local TCP Fallback", address = "127.0.0.1:$port", isDoh = false)
            val result = WebViewDnsResolver.resolveHost("fallback.example", DnsProvider.CLOUDFLARE, server)
            assertEquals(listOf("93.184.216.34"), result.ips)
            assertFalse(result.isBlocked)
            udpFuture.get()
            tcpFuture.get()
        } finally {
            runCatching { udpSocket.close() }
            runCatching { tcpServer.close() }
            executor.shutdownNow()
        }
    }

    @Test
    fun `proxy manager supports cidr bypass auth normalization retry limit uri decoding and http get fallback probe`() {
        val parsed = com.example.proxy.ProxyValidator.tryParseUri("socks5h://user%40mail:p%2Bass%21@proxy.example.com:1080")
        assertNotNull(parsed)
        assertEquals(com.example.proxy.ProxyType.SOCKS5H, parsed!!.type)
        assertEquals("user@mail", parsed.username)
        assertEquals("p+ass!", parsed.password)
        assertTrue(parsed.requiresSocksAuthWarning)

        val rules = listOf("10.0.0.0/8", "192.168.*", "*.internal.test", "example.org:8443", "<local>")
        assertTrue(com.example.proxy.ProxyManager.shouldBypassHost("10.42.1.7", rules))
        assertFalse(com.example.proxy.ProxyManager.shouldBypassHost("11.0.0.1", rules))
        assertTrue(com.example.proxy.ProxyManager.shouldBypassHost("192.168.5.10", rules))
        assertTrue(com.example.proxy.ProxyManager.shouldBypassHost("api.internal.test", rules))
        assertTrue(com.example.proxy.ProxyManager.shouldBypassHost("example.org", rules, port = 8443))
        assertFalse(com.example.proxy.ProxyManager.shouldBypassHost("example.org", rules, port = 443))
        assertTrue(com.example.proxy.ProxyManager.shouldBypassHost("intranet", rules))

        assertEquals("proxy.example.com", com.example.proxy.ProxyManager.normalizeChallengeHost("http://proxy.example.com:8080/"))
        assertEquals("2001:db8::1", com.example.proxy.ProxyManager.normalizeChallengeHost("[2001:db8::1]:3128"))

        val authServer = com.example.proxy.ProxyServer(
            id = "retry_guard_srv",
            name = "Auth Proxy",
            type = com.example.proxy.ProxyType.HTTP,
            host = "proxy.example.com",
            port = 8080,
            username = "u",
            password = "p"
        )
        com.example.proxy.ProxyManager.resetProxyAuthRetries()
        assertTrue(com.example.proxy.ProxyManager.shouldAutoProceedProxyAuth(authServer))
        assertTrue(com.example.proxy.ProxyManager.shouldAutoProceedProxyAuth(authServer))
        assertFalse(com.example.proxy.ProxyManager.shouldAutoProceedProxyAuth(authServer))

        // Verify HTTP proxy probe falls back to GET when CONNECT returns 403
        java.net.ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).use { ss ->
            ss.soTimeout = 3000
            val executor = Executors.newSingleThreadExecutor()
            val future = executor.submit {
                repeat(2) {
                    ss.accept().use { sock ->
                        val reader = sock.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val reqLine = reader.readLine().orEmpty()
                        while (reader.readLine()?.isNotEmpty() == true) { /* drain headers */ }
                        val resp = if (reqLine.startsWith("CONNECT ")) {
                            "HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n"
                        } else {
                            "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK"
                        }
                        sock.getOutputStream().apply {
                            write(resp.toByteArray(Charsets.US_ASCII))
                            flush()
                        }
                    }
                }
            }
            val srv = com.example.proxy.ProxyServer(
                id = "http_get_fallback",
                name = "HTTP Only Proxy",
                type = com.example.proxy.ProxyType.HTTP,
                host = "127.0.0.1",
                port = ss.localPort
            )
            val probe = com.example.proxy.ProxyManager.checkProxyConnection(srv, timeoutMs = 2000)
            assertTrue(probe.isConnected)
            future.get()
            executor.shutdownNow()
        }
    }
}
