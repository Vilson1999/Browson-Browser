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
    fun `three ad blocker modes map to exact requested filter lists`() {
        assertEquals(listOf(AdBlockerMode.BALANCED, AdBlockerMode.NORMAL, AdBlockerMode.EXTREME), AdBlockerMode.entries)

        val normal = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.NORMAL)
        assertEquals(listOf(BlockerFilterCatalog.URL_EASYLIST), normal.map { it.url })

        val balanced = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.BALANCED)
        assertEquals(
            listOf(BlockerFilterCatalog.URL_EASYLIST, BlockerFilterCatalog.URL_UBLOCK_FILTERS),
            balanced.map { it.url }
        )

        val extreme = BlockerFilterCatalog.sourcesForAdMode(AdBlockerMode.EXTREME)
        assertEquals(
            listOf(
                BlockerFilterCatalog.URL_UBLOCK_FILTERS,
                BlockerFilterCatalog.URL_EASYLIST,
                BlockerFilterCatalog.URL_ADGUARD_EXTREME_2,
                BlockerFilterCatalog.URL_ADGUARD_MOBILE_11
            ),
            extreme.map { it.url }
        )
    }

    @Test
    fun `baseline rules scale from normal to balanced to extreme`() {
        val normalBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.NORMAL)
        val balancedBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.BALANCED)
        val extremeBucket = BuiltInBaselineFilters.buildBaseline(BlockerCategory.ADS, AdBlockerMode.EXTREME)

        assertTrue(balancedBucket.totalRuleCount > normalBucket.totalRuleCount)
        assertTrue(extremeBucket.totalRuleCount > balancedBucket.totalRuleCount)

        // Normal blocks EasyList baseline ad host, leaves AdGuard-extreme network untouched
        assertNotNull(normalBucket.matches("pagead2.googlesyndication.com", "https://pagead2.googlesyndication.com/ad.js", isThirdParty = true))
        assertNull(normalBucket.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))

        // Balanced adds uBlock rules
        assertNotNull(balancedBucket.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNull(balancedBucket.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))

        // Extreme adds AdGuard aggressive rules on top of uBlock + EasyList
        assertNotNull(extremeBucket.matches("cdn.mgid.com", "https://cdn.mgid.com/widget.js", isThirdParty = true))
        assertNotNull(extremeBucket.matches("www.effectivegatecpm.com", "https://www.effectivegatecpm.com/invoke.js", isThirdParty = true))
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
