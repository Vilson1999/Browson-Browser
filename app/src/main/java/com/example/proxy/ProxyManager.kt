package com.example.proxy

import android.util.Base64
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.OkHttpClient
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Locale
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object ProxyManager {
    private const val CONNECT_TEST_TARGET_HOST = "example.com"
    private const val CONNECT_TEST_TARGET_PORT = 443
    private const val DEFAULT_TIMEOUT_MS = 6_000

    @Volatile
    private var activeSettings: ProxySettings = ProxySettings()

    @Volatile
    private var isIncognitoModeActive: Boolean = false

    @Volatile
    private var webViewOverrideApplied: Boolean = false

    @Volatile
    private var cachedProxyClientKey: String? = null

    @Volatile
    private var cachedDownloadClient: OkHttpClient? = null

    @Volatile
    private var cachedSuggestionClient: OkHttpClient? = null

    @Volatile
    private var cachedDohClient: OkHttpClient? = null

    fun currentSettings(): ProxySettings = activeSettings

    fun isIncognitoActive(): Boolean = isIncognitoModeActive

    fun shouldProxyApply(settings: ProxySettings = activeSettings): Boolean {
        if (!settings.enabled || settings.activeServer == null) return false
        return if (settings.incognitoOnly) isIncognitoModeActive else true
    }

    fun activeProxyForWebView(): ProxyServer? {
        val s = activeSettings
        return if (shouldProxyApply(s)) s.activeServer else null
    }

    fun matchesProxyAuthChallenge(challengeHost: String?): ProxyServer? {
        val server = activeProxyForWebView() ?: return null
        if (!server.type.requiresEndpoint || !server.hasAuth) return null
        val target = challengeHost?.trim()?.lowercase(Locale.US)
            ?.removePrefix("[")?.removeSuffix("]")
            ?.substringBefore(']')
            ?.let { if (it.count { ch -> ch == ':' } == 1) it.substringBefore(':') else it }
            .orEmpty()
        if (target.isEmpty()) return null
        val serverHost = server.host.trim().lowercase(Locale.US)
            .removePrefix("[").removeSuffix("]")
        return if (target == serverHost) server else null
    }

    fun updateIncognitoModeActive(isIncognito: Boolean) {
        if (isIncognitoModeActive == isIncognito) return
        val wasEffective = shouldProxyApply(activeSettings)
        isIncognitoModeActive = isIncognito
        val isEffective = shouldProxyApply(activeSettings)
        if (wasEffective != isEffective) {
            cachedProxyClientKey = null
            cachedDownloadClient = null
            cachedSuggestionClient = null
            cachedDohClient = null
            applyWebViewProxyOverride(activeSettings)
        }
    }

    fun updateActiveSettings(settings: ProxySettings) {
        val previous = activeSettings
        val wasEffective = shouldProxyApply(previous)
        activeSettings = settings
        val isEffective = shouldProxyApply(settings)
        val clientKey = buildClientCacheKey(settings)
        if (clientKey != cachedProxyClientKey) {
            cachedProxyClientKey = clientKey
            cachedDownloadClient = null
            cachedSuggestionClient = null
            cachedDohClient = null
        }
        installSocksAuthenticatorIfNeeded(settings)
        if (wasEffective != isEffective ||
            previous.activeProxyId != settings.activeProxyId ||
            previous.activeServer != settings.activeServer ||
            previous.globalBypassRules != settings.globalBypassRules ||
            previous.directFallback != settings.directFallback ||
            previous.incognitoOnly != settings.incognitoOnly
        ) {
            applyWebViewProxyOverride(settings)
        }
    }

    fun applyWebViewProxyOverride(
        settings: ProxySettings = activeSettings,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        runCatching {
            val supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
            if (!supported) {
                onComplete?.invoke(false)
                return@runCatching
            }
            val controller = ProxyController.getInstance()
            val server = if (shouldProxyApply(settings)) settings.activeServer else null
            if (server == null || !server.type.requiresEndpoint) {
                if (webViewOverrideApplied || server?.type == ProxyType.DIRECT) {
                    controller.clearProxyOverride(
                        { it.run() },
                        {
                            webViewOverrideApplied = false
                            onComplete?.invoke(true)
                        }
                    )
                } else {
                    onComplete?.invoke(true)
                }
                return@runCatching
            }

            val builder = ProxyConfig.Builder()
                .addProxyRule(server.webViewRule())

            val combinedBypass = buildSet {
                add("localhost")
                add("127.0.0.1")
                add("::1")
                add("<local>")
                addAll(ProxyValidator.parseBypassList(settings.globalBypassRules))
                addAll(ProxyValidator.parseBypassList(server.bypassRules))
            }
            combinedBypass.forEach { rule ->
                runCatching { builder.addBypassRule(rule) }
            }
            if (settings.directFallback) {
                builder.addDirect()
            }

            controller.setProxyOverride(
                builder.build(),
                { it.run() },
                {
                    webViewOverrideApplied = true
                    onComplete?.invoke(true)
                }
            )
        }.onFailure {
            onComplete?.invoke(false)
        }
    }

    fun getOkHttpClient(base: OkHttpClient, forDownloads: Boolean): OkHttpClient {
        val s = activeSettings
        val shouldRoute = shouldProxyApply(s) &&
            ((forDownloads && s.routeDownloads) || (!forDownloads && s.routeSuggestions))
        val server = if (shouldRoute) s.activeServer else null
        if (server == null || !server.type.requiresEndpoint) {
            return base
        }
        val cached = if (forDownloads) cachedDownloadClient else cachedSuggestionClient
        if (cached != null && cachedProxyClientKey == buildClientCacheKey(s)) {
            return cached
        }
        val derived = buildDerivedOkHttpClient(base, server, s.globalBypassRules, s.directFallback)
        if (forDownloads) cachedDownloadClient = derived else cachedSuggestionClient = derived
        return derived
    }

    fun getOkHttpClientForDoh(base: OkHttpClient): OkHttpClient {
        val s = activeSettings
        val server = if (shouldProxyApply(s)) s.activeServer else null
        if (server == null || !server.type.requiresEndpoint) {
            return base
        }
        val key = buildClientCacheKey(s)
        val cached = cachedDohClient
        if (cached != null && cachedProxyClientKey == key) {
            return cached
        }
        val derived = buildDerivedOkHttpClient(base, server, s.globalBypassRules, s.directFallback)
        cachedDohClient = derived
        return derived
    }

    private fun buildDerivedOkHttpClient(
        base: OkHttpClient,
        server: ProxyServer,
        globalBypassRules: String,
        directFallback: Boolean
    ): OkHttpClient {
        val proxyType = when (server.type) {
            ProxyType.SOCKS4, ProxyType.SOCKS4A, ProxyType.SOCKS5, ProxyType.SOCKS5H -> Proxy.Type.SOCKS
            ProxyType.HTTP, ProxyType.HTTPS -> Proxy.Type.HTTP
            ProxyType.DIRECT -> Proxy.Type.DIRECT
        }
        val proxyAddress = InetSocketAddress.createUnresolved(server.host, server.port)
        val javaProxy = Proxy(proxyType, proxyAddress)
        val bypassPatterns = (ProxyValidator.parseBypassList(globalBypassRules) +
            ProxyValidator.parseBypassList(server.bypassRules))
            .map { it.lowercase(Locale.US) }

        val selector = object : ProxySelector() {
            override fun select(uri: URI?): MutableList<Proxy> {
                val host = uri?.host?.lowercase(Locale.US).orEmpty()
                if (host.isEmpty() || shouldBypassHost(host, bypassPatterns)) {
                    return mutableListOf(Proxy.NO_PROXY)
                }
                return if (directFallback) {
                    mutableListOf(javaProxy, Proxy.NO_PROXY)
                } else {
                    mutableListOf(javaProxy)
                }
            }

            override fun connectFailed(uri: URI?, sa: java.net.SocketAddress?, ioe: java.io.IOException?) {
                // No-op: OkHttp surfaces connection errors directly to caller.
            }
        }

        val builder = base.newBuilder()
            .proxySelector(selector)

        if (server.hasAuth && (server.type == ProxyType.HTTP || server.type == ProxyType.HTTPS)) {
            val credential = Credentials.basic(server.username, server.password)
            builder.proxyAuthenticator(
                Authenticator { _, response ->
                    if (response.request.header("Proxy-Authorization") != null) {
                        null
                    } else {
                        response.request.newBuilder()
                            .header("Proxy-Authorization", credential)
                            .build()
                    }
                }
            )
        }
        return builder.build()
    }

    private fun shouldBypassHost(host: String, patterns: List<String>): Boolean {
        if (host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "[::1]") {
            return true
        }
        return patterns.any { pattern ->
            when {
                pattern == "<local>" -> !host.contains('.')
                pattern.startsWith("*.") -> host.endsWith(pattern.removePrefix("*")) ||
                    host == pattern.removePrefix("*.")
                else -> host == pattern || host.endsWith(".$pattern")
            }
        }
    }

    private fun installSocksAuthenticatorIfNeeded(settings: ProxySettings) {
        val server = if (settings.enabled) settings.activeServer else null
        if (server != null &&
            (server.type == ProxyType.SOCKS5 || server.type == ProxyType.SOCKS5H) &&
            server.hasAuth
        ) {
            runCatching {
                java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication? {
                        if (!shouldProxyApply(activeSettings)) return null
                        val active = activeSettings.activeServer ?: return null
                        if (!active.hasAuth) return null
                        val reqHost = requestingHost?.trim()?.lowercase(Locale.US).orEmpty()
                        val serverHost = active.host.trim().lowercase(Locale.US)
                        return if (reqHost == serverHost || requestingPort == active.port) {
                            PasswordAuthentication(active.username, active.password.toCharArray())
                        } else {
                            null
                        }
                    }
                })
            }
        }
    }

    private fun buildClientCacheKey(s: ProxySettings): String {
        val srv = s.activeServer
        return listOf(
            s.enabled,
            s.incognitoOnly,
            isIncognitoModeActive,
            s.routeDownloads,
            s.routeSuggestions,
            s.directFallback,
            s.globalBypassRules,
            srv?.id.orEmpty(),
            srv?.type?.name.orEmpty(),
            srv?.host.orEmpty(),
            srv?.port ?: 0,
            srv?.username.orEmpty(),
            srv?.password?.hashCode() ?: 0,
            srv?.bypassRules.orEmpty()
        ).joinToString("|")
    }

    /**
     * Performs a real TCP + proxy protocol handshake against [server].
     * Must be invoked from a background thread (e.g. Dispatchers.IO).
     */
    fun checkProxyConnection(
        server: ProxyServer,
        timeoutMs: Int = DEFAULT_TIMEOUT_MS
    ): ProxyConnectionResult {
        if (!server.type.requiresEndpoint) {
            return ProxyConnectionResult(isConnected = true, latencyMs = 0L)
        }
        val started = System.currentTimeMillis()
        var socket: Socket? = null
        return try {
            val raw = Socket()
            socket = raw
            raw.connect(InetSocketAddress(server.host, server.port), timeoutMs)
            raw.soTimeout = timeoutMs

            val result = when (server.type) {
                ProxyType.HTTP -> probeHttpProxy(raw, server)
                ProxyType.HTTPS -> {
                    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    val ssl = factory.createSocket(raw, server.host, server.port, true) as SSLSocket
                    socket = ssl
                    ssl.soTimeout = timeoutMs
                    ssl.startHandshake()
                    probeHttpProxy(ssl, server)
                }
                ProxyType.SOCKS4, ProxyType.SOCKS4A -> probeSocks4Proxy(raw, server)
                ProxyType.SOCKS5, ProxyType.SOCKS5H -> probeSocks5Proxy(raw, server)
                ProxyType.DIRECT -> ProxyConnectionResult(true, 0L)
            }
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            result.copy(latencyMs = elapsed)
        } catch (_: UnknownHostException) {
            ProxyConnectionResult(false, errorMessage = "Host not found: ${server.host}")
        } catch (_: SocketTimeoutException) {
            ProxyConnectionResult(false, errorMessage = "${server.name} timed out")
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "Connection failed"
            ProxyConnectionResult(false, errorMessage = "${server.name}: $detail")
        } finally {
            runCatching { socket?.close() }
        }
    }

    private fun probeHttpProxy(socket: Socket, server: ProxyServer): ProxyConnectionResult {
        val out = socket.getOutputStream()
        val authHeader = if (server.hasAuth) {
            val rawCreds = "${server.username}:${server.password}".toByteArray(Charsets.UTF_8)
            val encoded = Base64.encodeToString(rawCreds, Base64.NO_WRAP)
            "Proxy-Authorization: Basic $encoded\r\n"
        } else {
            ""
        }
        val req = buildString {
            append("CONNECT $CONNECT_TEST_TARGET_HOST:$CONNECT_TEST_TARGET_PORT HTTP/1.1\r\n")
            append("Host: $CONNECT_TEST_TARGET_HOST:$CONNECT_TEST_TARGET_PORT\r\n")
            append(authHeader)
            append("Proxy-Connection: close\r\n\r\n")
        }
        out.write(req.toByteArray(Charsets.US_ASCII))
        out.flush()

        val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.US_ASCII))
        val statusLine = reader.readLine()?.trim().orEmpty()
        if (!statusLine.startsWith("HTTP/")) {
            return ProxyConnectionResult(false, errorMessage = "${server.name}: Invalid HTTP proxy response")
        }
        val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        return when {
            code in 200..299 -> ProxyConnectionResult(true)
            code == 407 -> ProxyConnectionResult(false, errorMessage = "${server.name}: Proxy authentication required (407)")
            code > 0 -> ProxyConnectionResult(false, errorMessage = "${server.name}: Proxy returned HTTP $code")
            else -> ProxyConnectionResult(false, errorMessage = "${server.name}: Unexpected proxy response")
        }
    }

    private fun probeSocks4Proxy(socket: Socket, server: ProxyServer): ProxyConnectionResult {
        val out: OutputStream = socket.getOutputStream()
        val input: InputStream = socket.getInputStream()

        val use4a = server.type == ProxyType.SOCKS4A
        val ipBytes = if (use4a) {
            byteArrayOf(0, 0, 0, 1)
        } else {
            val resolved = InetAddress.getAllByName(CONNECT_TEST_TARGET_HOST)
                .firstOrNull { it is Inet4Address }?.address
                ?: byteArrayOf(1, 1, 1, 1)
            resolved
        }
        val userBytes = server.username.toByteArray(Charsets.UTF_8)
        out.write(0x04) // SOCKS version 4
        out.write(0x01) // CONNECT command
        out.write((CONNECT_TEST_TARGET_PORT ushr 8) and 0xFF)
        out.write(CONNECT_TEST_TARGET_PORT and 0xFF)
        out.write(ipBytes)
        out.write(userBytes)
        out.write(0x00) // NUL-terminated user ID
        if (use4a) {
            out.write(CONNECT_TEST_TARGET_HOST.toByteArray(Charsets.US_ASCII))
            out.write(0x00)
        }
        out.flush()

        val resp = ByteArray(8)
        val read = readFully(input, resp, 0, 8)
        if (read < 2) {
            return ProxyConnectionResult(false, errorMessage = "${server.name}: Incomplete SOCKS4 reply")
        }
        val status = resp[1].toInt() and 0xFF
        return if (status == 0x5A) {
            ProxyConnectionResult(true)
        } else {
            ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS4 rejected (code 0x${status.toString(16)})")
        }
    }

    private fun probeSocks5Proxy(socket: Socket, server: ProxyServer): ProxyConnectionResult {
        val out: OutputStream = socket.getOutputStream()
        val input: InputStream = socket.getInputStream()

        // Step 1: Greeting
        if (server.hasAuth) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val methodResp = ByteArray(2)
        if (readFully(input, methodResp, 0, 2) < 2 || methodResp[0] != 0x05.toByte()) {
            return ProxyConnectionResult(false, errorMessage = "${server.name}: Invalid SOCKS5 greeting")
        }
        val chosenMethod = methodResp[1].toInt() and 0xFF
        if (chosenMethod == 0xFF) {
            return ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS5 auth method rejected")
        }

        // Step 2: Optional RFC 1929 Username/Password authentication
        if (chosenMethod == 0x02) {
            val userBytes = server.username.toByteArray(Charsets.UTF_8)
            val passBytes = server.password.toByteArray(Charsets.UTF_8)
            if (userBytes.size > 255 || passBytes.size > 255) {
                return ProxyConnectionResult(false, errorMessage = "${server.name}: Credentials too long for SOCKS5")
            }
            out.write(0x01)
            out.write(userBytes.size)
            out.write(userBytes)
            out.write(passBytes.size)
            out.write(passBytes)
            out.flush()

            val authResp = ByteArray(2)
            if (readFully(input, authResp, 0, 2) < 2 || authResp[1] != 0x00.toByte()) {
                return ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS5 authentication failed")
            }
        }

        // Step 3: CONNECT check
        out.write(0x05) // VER
        out.write(0x01) // CMD CONNECT
        out.write(0x00) // RSV
        if (server.type == ProxyType.SOCKS5H) {
            val hostBytes = CONNECT_TEST_TARGET_HOST.toByteArray(Charsets.US_ASCII)
            out.write(0x03) // ATYP DOMAINNAME
            out.write(hostBytes.size)
            out.write(hostBytes)
        } else {
            out.write(0x01) // ATYP IPv4
            out.write(byteArrayOf(1, 1, 1, 1))
        }
        out.write((CONNECT_TEST_TARGET_PORT ushr 8) and 0xFF)
        out.write(CONNECT_TEST_TARGET_PORT and 0xFF)
        out.flush()

        val replyHead = ByteArray(4)
        if (readFully(input, replyHead, 0, 4) < 4 || replyHead[0] != 0x05.toByte()) {
            return ProxyConnectionResult(false, errorMessage = "${server.name}: Invalid SOCKS5 CONNECT reply")
        }
        val rep = replyHead[1].toInt() and 0xFF
        return if (rep == 0x00) {
            ProxyConnectionResult(true)
        } else {
            ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS5 error (code $rep)")
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray, offset: Int, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = input.read(buffer, offset + total, length - total)
            if (n <= 0) break
            total += n
        }
        return total
    }
}
