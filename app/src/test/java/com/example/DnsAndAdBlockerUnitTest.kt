package com.example

import com.example.blocker.AdBlockerMode
import com.example.blocker.BlockerCategory
import com.example.blocker.BlockerFilterCatalog
import com.example.blocker.BuiltInBaselineFilters
import com.example.dns.CustomDnsValidator
import com.example.network.DnsProvider
import com.example.ui.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsAndAdBlockerUnitTest {

    @Test
    fun `three ad blocker modes map cumulatively across all four categories`() {
        assertEquals(listOf(AdBlockerMode.NORMAL, AdBlockerMode.HIGH, AdBlockerMode.EXTREME), AdBlockerMode.entries)

        val normal = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL)
        assertEquals(listOf(BlockerFilterCatalog.URL_EASYLIST), normal.map { it.url })

        val high = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.HIGH)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYLIST, BlockerFilterCatalog.URL_ADGUARD_EXTREME_2),
            high.map { it.url }
        )

        val extreme = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.EXTREME)
        assertEquals(
            listOf(
                BlockerFilterCatalog.URL_EASYLIST,
                BlockerFilterCatalog.URL_ADGUARD_EXTREME_2,
                BlockerFilterCatalog.URL_ADGUARD_MOBILE_11
            ),
            extreme.map { it.url }
        )

        // Cumulative active sources across all 4 categories: 4 -> 8 -> 12
        val activeNormal = BlockerFilterCatalog.activeSources(true, AdBlockerMode.NORMAL, true, true, true)
        val activeHigh = BlockerFilterCatalog.activeSources(true, AdBlockerMode.HIGH, true, true, true)
        val activeExtreme = BlockerFilterCatalog.activeSources(true, AdBlockerMode.EXTREME, true, true, true)
        assertEquals(4, activeNormal.size)
        assertEquals(8, activeHigh.size)
        assertEquals(12, activeExtreme.size)
        assertTrue(activeHigh.containsAll(activeNormal))
        assertTrue(activeExtreme.containsAll(activeHigh))
    }

    @Test
    fun `baseline rules scale cumulatively from normal to high to extreme across all categories`() {
        BlockerCategory.entries.forEach { category ->
            val normalBucket = BuiltInBaselineFilters.buildBaseline(category, AdBlockerMode.NORMAL)
            val highBucket = BuiltInBaselineFilters.buildBaseline(category, AdBlockerMode.HIGH)
            val extremeBucket = BuiltInBaselineFilters.buildBaseline(category, AdBlockerMode.EXTREME)

            assertTrue("Expected High > Normal for $category", highBucket.totalRuleCount > normalBucket.totalRuleCount)
            assertTrue("Expected Extreme > High for $category", extremeBucket.totalRuleCount > highBucket.totalRuleCount)
        }

        // ADS tier progression
        val normalAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL)
        val highAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.HIGH)
        val extremeAds = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.EXTREME)
        assertNotNull(normalAds.matches("pagead2.googlesyndication.com", "https://pagead2.googlesyndication.com/ad.js", isThirdParty = true))
        assertNull(normalAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(highAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNull(highAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
        assertNotNull(extremeAds.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(extremeAds.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))

        // TRACKERS tier progression
        val normalTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.NORMAL)
        val highTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.HIGH)
        val extremeTrackers = BuiltInBaselineFilters.buildBaseline(BlockerCategory.TRACKERS, AdBlockerMode.EXTREME)
        assertNotNull(normalTrackers.matches("google-analytics.com", "https://www.google-analytics.com/analytics.js", isThirdParty = true))
        assertNull(normalTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertNotNull(highTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertNull(highTrackers.matches("beacon.krxd.net", "https://beacon.krxd.net/optout_check", isThirdParty = true))
        assertNotNull(extremeTrackers.matches("scorecardresearch.com", "https://sb.scorecardresearch.com/beacon.js", isThirdParty = true))
        assertNotNull(extremeTrackers.matches("beacon.krxd.net", "https://beacon.krxd.net/optout_check", isThirdParty = true))

        // PRIVACY PROTECTION (MALWARE) tier progression
        val normalPrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.NORMAL)
        val highPrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.HIGH)
        val extremePrivacy = BuiltInBaselineFilters.buildBaseline(BlockerCategory.MALWARE, AdBlockerMode.EXTREME)
        assertNotNull(normalPrivacy.matches("awstrack.me", "https://r.awstrack.me/L0/https://example.com", isThirdParty = true))
        assertNull(normalPrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNotNull(highPrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNull(highPrivacy.matches("jsecoin.com", "https://load.jsecoin.com/load.js", isThirdParty = true))
        assertNotNull(extremePrivacy.matches("coinhive.com", "https://coinhive.com/lib/miner.js", isThirdParty = true))
        assertNotNull(extremePrivacy.matches("jsecoin.com", "https://load.jsecoin.com/load.js", isThirdParty = true))

        // POPUPS tier progression
        val normalPopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.NORMAL)
        val highPopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.HIGH)
        val extremePopups = BuiltInBaselineFilters.buildBaseline(BlockerCategory.POPUPS, AdBlockerMode.EXTREME)
        assertNotNull(normalPopups.matches("popads.net", "https://popads.net/win", isThirdParty = true, isPopupContext = true))
        assertNull(normalPopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(highPopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNull(highPopups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(extremePopups.matches("juicyads.com", "https://juicyads.com/win", isThirdParty = true, isPopupContext = true))
        assertNotNull(extremePopups.matches("propellerpops.com", "https://propellerpops.com/win", isThirdParty = true, isPopupContext = true))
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
        assertEquals(DnsProvider.ADGUARD, viewModel.uiState.value.dnsProvider)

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
        assertEquals("Cloudflare (1.1.1.1)", viewModel.uiState.value.activeDnsLabel)

        // Select custom DNS again, then delete it
        viewModel.selectCustomDns(added.id)
        assertEquals(added.id, viewModel.uiState.value.activeCustomDnsId)
        viewModel.removeCustomDns(added.id)
        assertNull(viewModel.uiState.value.activeCustomDnsId)
        assertEquals(1, viewModel.uiState.value.customDnsServers.size)
    }
}
