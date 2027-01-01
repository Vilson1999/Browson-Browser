package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.dns.CustomDnsStore
import com.example.dns.CustomDnsValidator
import com.example.network.DnsProvider
import com.example.network.WebViewDnsResolver
import com.example.proxy.ProxyManager
import com.example.proxy.ProxyServer
import com.example.proxy.ProxySettings
import com.example.proxy.ProxyType
import com.example.proxy.WebViewLocalTunnelProxy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebViewTunnelDnsProxyTest {

    private val executor = Executors.newCachedThreadPool()

    @Before
    fun setUp() {
        WebViewDnsResolver.clearCache()
        WebViewDnsResolver.updateActiveConfig(enabled = false, provider = DnsProvider.CLOUDFLARE, customDns = null)
        ProxyManager.updateActiveSettings(ProxySettings(enabled = false))
    }

    @After
    fun tearDown() {
        WebViewLocalTunnelProxy.stop()
        ProxyManager.updateActiveSettings(ProxySettings(enabled = false))
        WebViewDnsResolver.updateActiveConfig(enabled = false, provider = DnsProvider.CLOUDFLARE, customDns = null)
        WebViewDnsResolver.clearCache()
        executor.shutdownNow()
    }

    @Test
    fun `custom DNS validator parses DoT URLs and implicit port 853 and persists round-trip`() {
        val quad9 = CustomDnsValidator.parseAndValidate("Quad9 DoT", "tls://dns.quad9.net").getOrThrow()
        assertTrue(quad9.isDot)
        assertFalse(quad9.isDoh)
        assertEquals("tls://dns.quad9.net", quad9.address)
        assertEquals("dns.quad9.net" to 853, quad9.hostPort())
        assertTrue(quad9.summary.startsWith("Custom DoT"))

        val adguardCustomPort = CustomDnsValidator
            .parseAndValidate("AdGuard 8853", "tls://dns.adguard-dns.com:8853")
            .getOrThrow()
        assertTrue(adguardCustomPort.isDot)
        assertFalse(adguardCustomPort.isDoh)
        assertEquals("dns.adguard-dns.com" to 8853, adguardCustomPort.hostPort())

        val implicit = CustomDnsValidator.parseAndValidate("", "1.1.1.1:853").getOrThrow()
        assertTrue(implicit.isDot)
        assertFalse(implicit.isDoh)
        assertEquals("tls://1.1.1.1", implicit.address)
        assertEquals("1.1.1.1" to 853, implicit.hostPort())

        val context = ApplicationProvider.getApplicationContext<Context>()
        CustomDnsStore.init(context)
        CustomDnsStore.saveCustomServers(listOf(quad9, adguardCustomPort, implicit), sync = true)
        val loaded = CustomDnsStore.loadCustomServers()
        assertEquals(3, loaded.size)
        assertTrue(loaded.all { it.isDot && !it.isDoh })
        assertEquals("tls://dns.quad9.net", loaded[0].address)
        assertEquals("tls://dns.adguard-dns.com:8853", loaded[1].address)
        assertEquals("tls://1.1.1.1", loaded[2].address)
    }

    @Test
    fun `tunnel CONNECT negotiates RFC 1929 auth and ATYP domain over SOCKS5h`() {
        val capturedUser = AtomicReference<String>()
        val capturedPass = AtomicReference<String>()
        val capturedHost = AtomicReference<String>()
        val capturedPort = AtomicReference<Int>()

        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { mockSocks ->
            val socksTask = executor.submit {
                mockSocks.accept().use { s ->
                    s.soTimeout = 5000
                    val inp = s.getInputStream()
                    val out = s.getOutputStream()

                    // Greeting
                    val ver = inp.read()
                    val nMethods = inp.read()
                    val methods = readExact(inp, nMethods)
                    assertEquals(0x05, ver)
                    assertTrue(methods.contains(0x02.toByte()))
                    // Select RFC 1929 username/password auth
                    out.write(byteArrayOf(0x05, 0x02))
                    out.flush()

                    // Auth sub-negotiation
                    assertEquals(0x01, inp.read())
                    val uLen = inp.read()
                    capturedUser.set(String(readExact(inp, uLen), Charsets.UTF_8))
                    val pLen = inp.read()
                    capturedPass.set(String(readExact(inp, pLen), Charsets.UTF_8))
                    out.write(byteArrayOf(0x01, 0x00))
                    out.flush()

                    // CONNECT request expecting ATYP=0x03 (domain)
                    val head = readExact(inp, 4)
                    assertEquals(0x05.toByte(), head[0])
                    assertEquals(0x01.toByte(), head[1])
                    assertEquals(0x03.toByte(), head[3])
                    val hostLen = inp.read()
                    capturedHost.set(String(readExact(inp, hostLen), Charsets.US_ASCII))
                    val portBytes = readExact(inp, 2)
                    capturedPort.set(((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF))

                    // Reply success
                    out.write(byteArrayOf(0x05, 0x00, 0x00, 0x01, 127, 0, 0, 1, 0, 0))
                    out.flush()

                    // Echo payload
                    val ping = readExact(inp, 4)
                    out.write("OK:".toByteArray(Charsets.US_ASCII) + ping)
                    out.flush()
                }
            }

            val proxy = ProxyServer(
                id = "s5h",
                name = "Test SOCKS5h",
                type = ProxyType.SOCKS5H,
                host = "127.0.0.1",
                port = mockSocks.localPort,
                username = "alice",
                password = "secret",
                bypassRules = ""
            )
            ProxyManager.updateActiveSettings(
                ProxySettings(
                    enabled = true,
                    servers = listOf(proxy),
                    activeProxyId = proxy.id,
                    globalBypassRules = ""
                )
            )
            val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
            assertTrue(tunnelPort > 0)
            assertEquals("WebView Tunnel • SOCKS5h + Auth", ProxyManager.activeWebViewRoutingLabel())

            Socket("127.0.0.1", tunnelPort).use { client ->
                client.soTimeout = 5000
                val out = client.getOutputStream()
                val inp = client.getInputStream()
                out.write("CONNECT example.org:443 HTTP/1.1\r\nHost: example.org:443\r\n\r\n".toByteArray())
                out.flush()
                val resp = readHeaders(inp)
                assertTrue("Expected 200 but got: $resp", resp.startsWith("HTTP/1.1 200"))

                out.write("PING".toByteArray(Charsets.US_ASCII))
                out.flush()
                assertEquals("OK:PING", String(readExact(inp, 7), Charsets.US_ASCII))
            }

            socksTask.get(5, TimeUnit.SECONDS)
            assertEquals("alice", capturedUser.get())
            assertEquals("secret", capturedPass.get())
            assertEquals("example.org", capturedHost.get())
            assertEquals(443, capturedPort.get())
        }
    }

    @Test
    fun `tunnel CONNECT forwards hostname over SOCKS4a`() {
        val capturedHost = AtomicReference<String>()
        val capturedPort = AtomicReference<Int>()

        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { mockSocks4a ->
            val serverTask = executor.submit {
                mockSocks4a.accept().use { s ->
                    s.soTimeout = 5000
                    val inp = s.getInputStream()
                    val out = s.getOutputStream()

                    val ver = inp.read()
                    val cmd = inp.read()
                    val portBytes = readExact(inp, 2)
                    val ipBytes = readExact(inp, 4)
                    assertEquals(0x04, ver)
                    assertEquals(0x01, cmd)
                    assertTrue(ipBytes.contentEquals(byteArrayOf(0, 0, 0, 1)))
                    capturedPort.set(((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF))

                    readNullTerminated(inp) // user id
                    capturedHost.set(readNullTerminated(inp))

                    out.write(byteArrayOf(0x00, 0x5A, 0, 0, 127, 0, 0, 1))
                    out.flush()

                    val data = readExact(inp, 2)
                    out.write(data)
                    out.flush()
                }
            }

            val proxy = ProxyServer(
                id = "s4a",
                name = "Test SOCKS4a",
                type = ProxyType.SOCKS4A,
                host = "127.0.0.1",
                port = mockSocks4a.localPort,
                username = "bob",
                bypassRules = ""
            )
            ProxyManager.updateActiveSettings(
                ProxySettings(
                    enabled = true,
                    servers = listOf(proxy),
                    activeProxyId = proxy.id,
                    globalBypassRules = ""
                )
            )
            val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
            assertTrue(tunnelPort > 0)

            Socket("127.0.0.1", tunnelPort).use { client ->
                client.soTimeout = 5000
                val out = client.getOutputStream()
                val inp = client.getInputStream()
                out.write("CONNECT target.test:8443 HTTP/1.1\r\nHost: target.test:8443\r\n\r\n".toByteArray())
                out.flush()
                val resp = readHeaders(inp)
                assertTrue(resp.startsWith("HTTP/1.1 200"))
                out.write("HI".toByteArray(Charsets.US_ASCII))
                out.flush()
                assertEquals("HI", String(readExact(inp, 2), Charsets.US_ASCII))
            }

            serverTask.get(5, TimeUnit.SECONDS)
            assertEquals("target.test", capturedHost.get())
            assertEquals(8443, capturedPort.get())
        }
    }

    @Test
    fun `tunnel injects Proxy-Authorization Basic header for HTTP proxy CONNECT`() {
        val capturedHeaders = AtomicReference<String>()
        val expectedAuth = "Basic " + Base64.getEncoder().encodeToString("user1:pass1".toByteArray(Charsets.UTF_8))

        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { mockHttpProxy ->
            val proxyTask = executor.submit {
                mockHttpProxy.accept().use { s ->
                    s.soTimeout = 5000
                    val inp = s.getInputStream()
                    val out = s.getOutputStream()
                    val headers = readHeaders(inp)
                    capturedHeaders.set(headers)
                    out.write("HTTP/1.1 200 Connection Established\r\n\r\n".toByteArray())
                    out.flush()
                    val msg = readExact(inp, 5)
                    out.write(msg)
                    out.flush()
                }
            }

            val proxy = ProxyServer(
                id = "http1",
                name = "Test HTTP Auth",
                type = ProxyType.HTTP,
                host = "127.0.0.1",
                port = mockHttpProxy.localPort,
                username = "user1",
                password = "pass1",
                bypassRules = ""
            )
            ProxyManager.updateActiveSettings(
                ProxySettings(
                    enabled = true,
                    servers = listOf(proxy),
                    activeProxyId = proxy.id,
                    globalBypassRules = ""
                )
            )
            val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
            assertTrue(tunnelPort > 0)

            Socket("127.0.0.1", tunnelPort).use { client ->
                client.soTimeout = 5000
                val out = client.getOutputStream()
                val inp = client.getInputStream()
                out.write("CONNECT secure.example:443 HTTP/1.1\r\nHost: secure.example:443\r\n\r\n".toByteArray())
                out.flush()
                assertTrue(readHeaders(inp).startsWith("HTTP/1.1 200"))
                out.write("HELLO".toByteArray(Charsets.US_ASCII))
                out.flush()
                assertEquals("HELLO", String(readExact(inp, 5), Charsets.US_ASCII))
            }

            proxyTask.get(5, TimeUnit.SECONDS)
            assertTrue(
                "Missing expected auth header in:\n${capturedHeaders.get()}",
                capturedHeaders.get().contains("Proxy-Authorization: $expectedAuth", ignoreCase = true)
            )
        }
    }

    @Test
    fun `plain HTTP forwarding rewrites absolute URI and strips proxy headers for direct origin`() {
        val capturedRequest = AtomicReference<String>()

        ServerSocket(0, 8, InetAddress.getByName("127.0.0.1")).use { origin ->
            val originTask = executor.submit {
                origin.accept().use { s ->
                    s.soTimeout = 5000
                    val inp = s.getInputStream()
                    val out = s.getOutputStream()
                    capturedRequest.set(readHeaders(inp))
                    val body = "origin-ok".toByteArray(Charsets.UTF_8)
                    out.write(
                        ("HTTP/1.1 200 OK\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n")
                            .toByteArray(Charsets.US_ASCII) + body
                    )
                    out.flush()
                }
            }

            val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
            assertTrue(tunnelPort > 0)

            Socket("127.0.0.1", tunnelPort).use { client ->
                client.soTimeout = 5000
                val out = client.getOutputStream()
                val inp = client.getInputStream()
                val req = "GET http://127.0.0.1:${origin.localPort}/hello?x=1 HTTP/1.1\r\n" +
                    "Host: 127.0.0.1:${origin.localPort}\r\n" +
                    "Proxy-Connection: keep-alive\r\n" +
                    "Proxy-Authorization: Basic c2VjcmV0\r\n\r\n"
                out.write(req.toByteArray(Charsets.US_ASCII))
                out.flush()
                val resp = String(inp.readBytes(), Charsets.UTF_8)
                assertTrue(resp.contains("200 OK"))
                assertTrue(resp.endsWith("origin-ok"))
            }

            originTask.get(5, TimeUnit.SECONDS)
            val sent = capturedRequest.get()
            assertTrue("Expected origin-form GET line, got: $sent", sent.startsWith("GET /hello?x=1 HTTP/1.1\r\n"))
            assertFalse(sent.contains("Proxy-Connection:", ignoreCase = true))
            assertFalse(sent.contains("Proxy-Authorization:", ignoreCase = true))
        }
    }

    @Test
    fun `tunnel blocks self-loop requests with 403`() {
        val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
        assertTrue(tunnelPort > 0)

        Socket("127.0.0.1", tunnelPort).use { client ->
            client.soTimeout = 5000
            val out = client.getOutputStream()
            val inp = client.getInputStream()
            out.write("CONNECT 127.0.0.1:$tunnelPort HTTP/1.1\r\nHost: 127.0.0.1:$tunnelPort\r\n\r\n".toByteArray())
            out.flush()
            val resp = readHeaders(inp)
            assertTrue("Expected 403 for self-loop, got: $resp", resp.startsWith("HTTP/1.1 403"))
        }
    }

    @Test
    fun `tunnel blocks DNS-sinkholed domain with 403 without falling back to OS DNS`() {
        DatagramSocket(0, InetAddress.getByName("127.0.0.1")).use { dnsSocket ->
            dnsSocket.soTimeout = 5000
            val dnsTask = executor.submit {
                repeat(2) {
                    val buf = ByteArray(1500)
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        dnsSocket.receive(pkt)
                    } catch (_: Exception) {
                        return@submit
                    }
                    val req = pkt.data.copyOf(pkt.length)
                    val resp = buildSinkholeIpv4Response(req)
                    dnsSocket.send(DatagramPacket(resp, resp.size, pkt.address, pkt.port))
                }
            }

            val customDns = CustomDnsValidator
                .parseAndValidate("Sinkhole", "127.0.0.1:${dnsSocket.localPort}", forceDoh = false)
                .getOrThrow()
            WebViewDnsResolver.updateActiveConfig(enabled = true, provider = DnsProvider.CLOUDFLARE, customDns = customDns)

            val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
            assertTrue(tunnelPort > 0)
            assertTrue(ProxyManager.activeWebViewRoutingLabel().contains("Sinkhole"))

            Socket("127.0.0.1", tunnelPort).use { client ->
                client.soTimeout = 5000
                val out = client.getOutputStream()
                val inp = client.getInputStream()
                out.write("CONNECT blocked.example.test:443 HTTP/1.1\r\nHost: blocked.example.test:443\r\n\r\n".toByteArray())
                out.flush()
                val resp = readHeaders(inp)
                assertTrue("Expected 403 for sinkholed domain, got: $resp", resp.startsWith("HTTP/1.1 403"))
            }

            WebViewDnsResolver.onNetworkChanged()
            dnsSocket.close()
            runCatching { dnsTask.get(2, TimeUnit.SECONDS) }
        }
    }

    private fun readHeaders(inp: InputStream): String {
        val out = ByteArrayOutputStream()
        var state = 0
        while (true) {
            val b = inp.read()
            if (b == -1) break
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return String(out.toByteArray(), Charsets.ISO_8859_1)
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    private fun readExact(inp: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var off = 0
        while (off < count) {
            val n = inp.read(buf, off, count - off)
            if (n <= 0) error("Unexpected EOF at $off/$count")
            off += n
        }
        return buf
    }

    private fun readNullTerminated(inp: InputStream): String {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = inp.read()
            if (b <= 0) break
            out.write(b)
        }
        return String(out.toByteArray(), Charsets.US_ASCII)
    }

    private fun buildSinkholeIpv4Response(query: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        // Transaction ID
        out.write(query[0].toInt() and 0xFF)
        out.write(query[1].toInt() and 0xFF)
        // Flags: standard response, no error (0x8180)
        out.write(0x81)
        out.write(0x80)
        // QDCOUNT=1, ANCOUNT=1, NSCOUNT=0, ARCOUNT=0
        out.write(byteArrayOf(0, 1, 0, 1, 0, 0, 0, 0))
        // Copy Question section
        var idx = 12
        while (idx < query.size && query[idx].toInt() != 0) {
            val len = query[idx].toInt() and 0xFF
            out.write(query, idx, len + 1)
            idx += len + 1
        }
        out.write(0)
        val qtype = ((query[idx + 1].toInt() and 0xFF) shl 8) or (query[idx + 2].toInt() and 0xFF)
        out.write(query, idx + 1, 4) // QTYPE + QCLASS

        if (qtype == 1) {
            // Answer: pointer to name at offset 12, A record, IN, TTL=60, 0.0.0.0
            out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 0, 0, 0, 0))
        } else {
            // Answer: pointer to name at offset 12, AAAA record, IN, TTL=60, ::
            out.write(byteArrayOf(0xC0.toByte(), 0x0C, 0, 28, 0, 1, 0, 0, 0, 60, 0, 16))
            out.write(ByteArray(16))
        }
        return out.toByteArray()
    }
}
