package com.example

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.dns.BrowserDnsEngine
import com.example.dns.CustomDnsProtocol
import com.example.dns.DnsProviderType
import com.example.dns.DnsSettingsState
import com.example.dns.DnsWireCodec
import com.example.ui.components.DnsSettingsCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DnsEngineTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `dns wire codec builds query and parses A record and sinkhole responses`() {
        val query = DnsWireCodec.buildQuery("example.com", DnsWireCodec.TYPE_A, queryId = 0x1234)
        assertEquals(0x12.toByte(), query[0])
        assertEquals(0x34.toByte(), query[1])
        assertEquals(0x01.toByte(), query[2]) // RD=1
        assertEquals(0x01.toByte(), query[5]) // QDCOUNT=1

        // Build a synthetic DNS response:
        // Header (12 bytes): ID=0x1234, Flags=0x8180 (NOERROR), QD=1, AN=1
        // Question: 7example3com0 + QTYPE(1) + QCLASS(1)
        // Answer: pointer 0xC00C, TYPE=1, CLASS=1, TTL=120, RDLEN=4, RDATA=93.184.215.14
        val questionSection = query.copyOfRange(12, query.size)
        val header = byteArrayOf(
            0x12, 0x34, 0x81.toByte(), 0x80.toByte(),
            0x00, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00
        )
        val answer = byteArrayOf(
            0xC0.toByte(), 0x0C,
            0x00, 0x01, 0x00, 0x01,
            0x00, 0x00, 0x00, 0x78,
            0x00, 0x04,
            93.toByte(), 184.toByte(), 215.toByte(), 14.toByte()
        )
        val parsed = DnsWireCodec.parseResponse(header + questionSection + answer)
        assertEquals(0, parsed.rcode)
        assertFalse(parsed.isBlockedSinkhole)
        assertEquals(1, parsed.addresses.size)
        assertEquals("93.184.215.14", parsed.addresses.first().hostAddress)
        assertEquals(120, parsed.minTtlSeconds)

        // Sinkhole 0.0.0.0 response
        val sinkholeAnswer = byteArrayOf(
            0xC0.toByte(), 0x0C,
            0x00, 0x01, 0x00, 0x01,
            0x00, 0x00, 0x00, 0x3C,
            0x00, 0x04,
            0x00, 0x00, 0x00, 0x00
        )
        val sinkholeParsed = DnsWireCodec.parseResponse(header + questionSection + sinkholeAnswer)
        assertTrue(sinkholeParsed.isBlockedSinkhole)
        assertTrue(sinkholeParsed.addresses.isEmpty())

        // NXDOMAIN response (rcode = 3)
        val nxHeader = byteArrayOf(
            0x12, 0x34, 0x81.toByte(), 0x83.toByte(),
            0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        )
        val nxParsed = DnsWireCodec.parseResponse(nxHeader + questionSection)
        assertTrue(nxParsed.isNxDomain)
        assertTrue(nxParsed.isBlockedSinkhole)
    }

    @Test
    fun `custom dns endpoint parser validates DoH URLs, IPs, and rejects invalid inputs`() {
        val dohRes = BrowserDnsEngine.parseCustomDnsEndpoint("https://dns.adguard-dns.com/dns-query")
        assertTrue(dohRes.isSuccess)
        assertEquals(CustomDnsProtocol.DOH, dohRes.getOrThrow().second)

        val hostOnlyRes = BrowserDnsEngine.parseCustomDnsEndpoint("dns.quad9.net")
        assertTrue(hostOnlyRes.isSuccess)
        assertEquals("https://dns.quad9.net/dns-query", hostOnlyRes.getOrThrow().first)
        assertEquals(CustomDnsProtocol.DOH, hostOnlyRes.getOrThrow().second)

        val ipRes = BrowserDnsEngine.parseCustomDnsEndpoint("94.140.14.14")
        assertTrue(ipRes.isSuccess)
        assertEquals("94.140.14.14", ipRes.getOrThrow().first)
        assertEquals(CustomDnsProtocol.PLAIN_IP, ipRes.getOrThrow().second)

        val httpReject = BrowserDnsEngine.parseCustomDnsEndpoint("http://insecure.dns/dns-query")
        assertTrue(httpReject.isFailure)

        val emptyReject = BrowserDnsEngine.parseCustomDnsEndpoint("   ")
        assertTrue(emptyReject.isFailure)
    }

    @Test
    fun `dns engine switches built-in Google, Cloudflare, and Custom DNS providers`() {
        val ctx = RuntimeEnvironment.getApplication()
        BrowserDnsEngine.init(ctx)

        BrowserDnsEngine.selectProvider(DnsProviderType.GOOGLE)
        assertEquals(DnsProviderType.GOOGLE, BrowserDnsEngine.state.value.selectedProvider)
        assertTrue(BrowserDnsEngine.state.value.isCustomDnsActiveInWebView)

        BrowserDnsEngine.selectProvider(DnsProviderType.CLOUDFLARE)
        assertEquals(DnsProviderType.CLOUDFLARE, BrowserDnsEngine.state.value.selectedProvider)
        assertTrue(BrowserDnsEngine.state.value.isCustomDnsActiveInWebView)

        val added = BrowserDnsEngine.addCustomDnsServer("Quad9", "9.9.9.9").getOrThrow()
        assertEquals(DnsProviderType.CUSTOM, BrowserDnsEngine.state.value.selectedProvider)
        assertEquals(added.id, BrowserDnsEngine.state.value.activeCustomServer?.id)
        assertEquals("9.9.9.9", BrowserDnsEngine.state.value.activeCustomServer?.endpoint)

        BrowserDnsEngine.removeCustomDnsServer(added.id)
        assertEquals(DnsProviderType.SYSTEM, BrowserDnsEngine.state.value.selectedProvider)
        assertFalse(BrowserDnsEngine.state.value.isCustomDnsActiveInWebView)
    }

    @Test
    fun `dns settings card renders built-in options and allows adding custom DNS`() {
        var selectedProvider = DnsProviderType.SYSTEM
        var addedEndpoint: String? = null

        composeRule.setContent {
            DnsSettingsCard(
                dnsState = DnsSettingsState(selectedProvider = selectedProvider),
                onSelectDnsProvider = { selectedProvider = it },
                onSelectCustomDns = {},
                onAddCustomDns = { name, endpoint ->
                    addedEndpoint = endpoint
                    BrowserDnsEngine.parseCustomDnsEndpoint(endpoint).map { (norm, proto) ->
                        com.example.dns.CustomDnsServer("1", name.ifBlank { "Custom" }, norm, proto)
                    }
                },
                onRemoveCustomDns = {},
                onTestDns = {},
                cardBgColor = Color.White,
                cardBorderColor = Color.LightGray,
                badgeBgColor = Color(0xFFF1F5F9),
                accentTint = Color(0xFF2563EB),
                primaryTextColor = Color.Black,
                secondaryTextColor = Color.Gray
            )
        }

        composeRule.onNodeWithTag("dns_option_system").assertIsDisplayed()
        composeRule.onNodeWithTag("dns_option_google").assertIsDisplayed().performClick()
        assertEquals(DnsProviderType.GOOGLE, selectedProvider)

        composeRule.onNodeWithTag("dns_option_cloudflare").assertIsDisplayed().performClick()
        assertEquals(DnsProviderType.CLOUDFLARE, selectedProvider)

        composeRule.onNodeWithTag("dns_add_custom_button").performClick()
        composeRule.onNodeWithTag("dns_custom_name_input").performTextInput("AdGuard")
        composeRule.onNodeWithTag("dns_custom_endpoint_input").performTextInput("94.140.14.14")
        composeRule.onNodeWithTag("dns_custom_save_button").performClick()

        assertEquals("94.140.14.14", addedEndpoint)
        composeRule.onNodeWithText("Add Custom DNS").assertIsDisplayed()
    }
}
