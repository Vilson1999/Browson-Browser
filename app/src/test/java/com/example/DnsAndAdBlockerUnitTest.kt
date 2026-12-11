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
    fun `three ad blocker modes map without duplicates across webview-compatible lists`() {
        assertEquals(listOf(AdBlockerMode.NORMAL, AdBlockerMode.HIGH, AdBlockerMode.EXTREME), AdBlockerMode.entries)

        val normalAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_PETER_LOWE, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            normalAds.map { it.url }
        )

        val highAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.HIGH)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYLIST, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            highAds.map { it.url }
        )

        val extremeAds = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.EXTREME)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_ADGUARD_EXTREME_2, BlockerFilterCatalog.URL_ADGUARD_MOBILE_11),
            extremeAds.map { it.url }
        )

        // Normal relies on WebView popup blocker; High adds uBlock Annoyances; Extreme uses Fanboy's Annoyance
        assertTrue(BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.NORMAL).isEmpty())
        assertEquals(
            listOf(BlockerFilterCatalog.URL_UBLOCK_ANNOYANCES),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.HIGH).map { it.url }
        )
        assertEquals(
            listOf(BlockerFilterCatalog.URL_FANBOY_ANNOYANCE),
            BlockerFilterCatalog.sourcesForCategoryAndMode(BlockerCategory.POPUPS, AdBlockerMode.EXTREME).map { it.url }
        )

        // Active sources per mode have zero duplicate URLs: Normal=3, High=5, Extreme=6
        val activeNormal = BlockerFilterCatalog.activeSources(true, AdBlockerMode.NORMAL, true, true, true)
        val activeHigh = BlockerFilterCatalog.activeSources(true, AdBlockerMode.HIGH, true, true, true)
        val activeExtreme = BlockerFilterCatalog.activeSources(true, AdBlockerMode.EXTREME, true, true, true)
        assertEquals(3, activeNormal.size)
        assertEquals(5, activeHigh.size)
        assertEquals(6, activeExtreme.size)
        assertEquals(activeNormal.size, activeNormal.distinctBy { it.url }.size)
        assertEquals(activeHigh.size, activeHigh.distinctBy { it.url }.size)
        assertEquals(activeExtreme.size, activeExtreme.distinctBy { it.url }.size)
    }

    @Test
    fun `modes use only their own filter lists and never overlap other mode rules`() {
        // Catalog URL isolation per mode (and useAllFilterLists=true must never override selected mode)
        val normalUrls = BlockerFilterCatalog.activeSources(true, AdBlockerMode.NORMAL, true, true, true, useAllFilterLists = true)
            .map { it.url }.toSet()
        assertEquals(
            setOf(
                BlockerFilterCatalog.URL_PETER_LOWE,
                BlockerFilterCatalog.URL_ADGUARD_MOBILE_11,
                BlockerFilterCatalog.URL_DISCONNECT_TRACKING
            ),
            normalUrls
        )

        val highUrls = BlockerFilterCatalog.activeSources(true, AdBlockerMode.HIGH, true, true, true, useAllFilterLists = true)
            .map { it.url }.toSet()
        assertEquals(
            setOf(
                BlockerFilterCatalog.URL_EASYLIST,
                BlockerFilterCatalog.URL_ADGUARD_MOBILE_11,
                BlockerFilterCatalog.URL_UBLOCK_ANNOYANCES,
                BlockerFilterCatalog.URL_EASYPRIVACY,
                BlockerFilterCatalog.URL_ADGUARD_URL_TRACKING_17
            ),
            highUrls
        )

        val extremeUrls = BlockerFilterCatalog.activeSources(true, AdBlockerMode.EXTREME, true, true, true, useAllFilterLists = true)
            .map { it.url }.toSet()
        assertEquals(
            setOf(
                BlockerFilterCatalog.URL_ADGUARD_EXTREME_2,
                BlockerFilterCatalog.URL_ADGUARD_MOBILE_11,
                BlockerFilterCatalog.URL_FANBOY_ANNOYANCE,
                BlockerFilterCatalog.URL_EASYPRIVACY,
                BlockerFilterCatalog.URL_ADGUARD_URL_TRACKING_17,
                BlockerFilterCatalog.URL_ADGUARD_MALWARE_4
            ),
            extremeUrls
        )

        // ADS baseline isolation:
        // - mopub.com (Normal Peter Lowe) only in NORMAL
        // - mgid.com (High EasyList) only in HIGH
        // - effectivegatecpm.com (Extreme AdGuard Base) only in EXTREME
        val normalAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL)
        val highAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.HIGH)
        val extremeAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.EXTREME)
        assertNotNull(normalAds.matches("ads.mopub.com", "https://ads.mopub.com/ad.js", isThirdParty = true))
        assertNull(highAds.matches("ads.mopub.com", "https://ads.mopub.com/ad.js", isThirdParty = true))
        assertNull(extremeAds.matches("ads.mopub.com", "https://ads.mopub.com/ad.js", isThirdParty = true))

        assertNull(normalAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(highAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNull(extremeAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))

        assertNull(normalAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
        assertNull(highAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
        assertNotNull(extremeAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))

        // TRACKERS baseline isolation:
        // - histats.com (Peter Lowe) only in NORMAL
        // - scorecardresearch.com / krxd.net (EasyPrivacy) only in HIGH & EXTREME
        val normalTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.NORMAL)
        val highTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.HIGH)
        val extremeTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.EXTREME)
        assertNotNull(normalTrackers.matches("s10.histats.com", "https://s10.histats.com/js15.js", isThirdParty = true))
        assertNull(highTrackers.matches("s10.histats.com", "https://s10.histats.com/js15.js", isThirdParty = true))
        assertNull(extremeTrackers.matches("s10.histats.com", "https://s10.histats.com/js15.js", isThirdParty = true))

        assertNull(normalTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertNotNull(highTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertNotNull(extremeTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))

        // PRIVACY & SECURITY baseline isolation:
        // - malware-check.disconnect.me only in NORMAL
        // - trackingQueryParams (filters/17.txt) only in HIGH & EXTREME
        // - coinhive.com & jsecoin.com (filters/4.txt) only in EXTREME
        val normalPrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.NORMAL)
        val highPrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.HIGH)
        val extremePrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.EXTREME)
        assertNotNull(normalPrivacy.matches("malware-check.disconnect.me", "https://malware-check.disconnect.me/test", isThirdParty = true))
        assertNull(highPrivacy.matches("malware-check.disconnect.me", "https://malware-check.disconnect.me/test", isThirdParty = true))
        assertNull(extremePrivacy.matches("malware-check.disconnect.me", "https://malware-check.disconnect.me/test", isThirdParty = true))

        assertTrue(normalPrivacy.trackingQueryParams.isEmpty())
        assertTrue(highPrivacy.trackingQueryParams.contains("utm_source"))
        assertTrue(extremePrivacy.trackingQueryParams.contains("utm_source"))

        assertNull(normalPrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNull(highPrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNotNull(extremePrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNotNull(extremePrivacy.matches("jsecoin.com", "https://load.jsecoin.com/load.js", isThirdParty = true))

        // POPUPS & ANNOYANCES baseline isolation:
        // - NORMAL: no cosmetic selectors
        // - HIGH: uBlock Annoyances (juicyads.com, #onetrust-consent-sdk) only
        // - EXTREME: Fanboy's Annoyance (propellerpops.com, .newsletter-popup) only
        val normalPopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.NORMAL)
        val highPopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.HIGH)
        val extremePopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.EXTREME)
        assertTrue(normalPopups.cosmeticGenericSelectors.isEmpty())
        assertNull(normalPopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(highPopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNull(extremePopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))

        assertNull(normalPopups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))
        assertNull(highPopups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(extremePopups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))

        assertTrue(highPopups.cosmeticSelectorsForHost("example.org").contains("#onetrust-consent-sdk"))
        assertFalse(highPopups.cosmeticSelectorsForHost("example.org").contains(".newsletter-popup"))
        assertTrue(extremePopups.cosmeticSelectorsForHost("example.org").contains(".newsletter-popup"))
        assertFalse(extremePopups.cosmeticSelectorsForHost("example.org").contains("#onetrust-consent-sdk"))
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
}
