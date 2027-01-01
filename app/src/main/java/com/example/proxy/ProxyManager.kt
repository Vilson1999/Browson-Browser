package com.example.proxy

import com.example.debug.BrowsonLog

import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.OkHttpClient
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

object ProxyManager {
    private const val TAG = "ProxyManager"
    private const val CONNECT_TEST_TARGET_HOST = "example.com"
    private const val CONNECT_TEST_TARGET_PORT = 443
    private const val DEFAULT_TIMEOUT_MS = 6_000
    private const val MAX_AUTO_PROXY_AUTH_RETRIES = 2

    @Volatile
    private var activeSettings: ProxySettings = ProxySettings()

    @Volatile
    private var isIncognitoModeActive: Boolean = false

    @Volatile
    private var webViewOverrideApplied: Boolean = false

    @Volatile
    private var lastAppliedWebViewRuleKey: String? = null

    @Volatile
    private var cachedProxyClientKey: String? = null

    @Volatile
    private var cachedDohClientKey: String? = null

    @Volatile
    private var cachedDownloadClient: OkHttpClient? = null

    @Volatile
    private var cachedSuggestionClient: OkHttpClient? = null

    @Volatile
    private var cachedDohClient: OkHttpClient? = null

    @Volatile
    private var installedAuthenticatorActive: Boolean = false

    private val proxyHostIpCache = ConcurrentHashMap<String, Pair<Long, Set<String>>>()
    private val lastProbeResults = ConcurrentHashMap<String, ProxyConnectionResult>()
    private val proxyAuthRetryCounter = AtomicInteger(0)
    @Volatile
    private var proxyAuthRetryKey: String? = null

    fun currentSettings(): ProxySettings = activeSettings

    fun isIncognitoActive(): Boolean = isIncognitoModeActive

    fun lastProbeResult(serverId: String): ProxyConnectionResult? = lastProbeResults[serverId]

    fun shouldProxyApply(settings: ProxySettings = activeSettings): Boolean {
        if (!settings.enabled || settings.activeServer == null) return false
        return if (settings.incognitoOnly) isIncognitoModeActive else true
    }

    fun activeProxyForWebView(): ProxyServer? {
        val s = activeSettings
        return if (shouldProxyApply(s)) s.activeServer else null
    }

    internal fun cacheProxyIp(normalizedProxyHost: String, ip: String) {
        if (normalizedProxyHost.isBlank() || ip.isBlank()) return
        val existing = proxyHostIpCache[normalizedProxyHost]?.second.orEmpty()
        proxyHostIpCache[normalizedProxyHost] = System.currentTimeMillis() to (existing + ip.lowercase(Locale.US))
    }

    internal fun isCachedProxyIp(normalizedProxyHost: String, ip: String): Boolean {
        if (normalizedProxyHost.isBlank() || ip.isBlank()) return false
        return ip.lowercase(Locale.US) in proxyHostIpCache[normalizedProxyHost]?.second.orEmpty()
    }

    fun activeWebViewRoutingLabel(): String {
        val s = activeSettings
        val proxy = if (shouldProxyApply(s)) s.activeServer?.takeIf { it.type.requiresEndpoint } else null
        val dnsCfg = com.example.network.WebViewDnsResolver.currentActiveConfig()
        val tunnelOn = WebViewLocalTunnelProxy.isRunning
        return when {
            proxy != null && tunnelOn -> {
                val auth = if (proxy.hasAuth && proxy.type.supportsAuth) " + Auth" else ""
                "WebView Tunnel • ${proxy.type.label}$auth"
            }
            proxy != null -> "Proxy • ${proxy.type.label}"
            dnsCfg.enabled && tunnelOn -> {
                val label = dnsCfg.effectiveCustomDns?.name ?: dnsCfg.effectiveProvider.label
                "WebView Tunnel • DNS ($label)"
            }
            dnsCfg.enabled -> "DNS (${dnsCfg.effectiveCustomDns?.name ?: dnsCfg.effectiveProvider.label})"
            else -> "Direct (OS DNS)"
        }
    }

    fun notifyDnsConfigChanged() {
        val settings = activeSettings
        val targetKey = buildWebViewRuleKey(settings)
        if (targetKey != lastAppliedWebViewRuleKey ||
            (shouldUseLocalTunnel(settings) && !webViewOverrideApplied)
        ) {
            applyWebViewProxyOverride(settings)
        }
    }

    private fun shouldUseLocalTunnel(settings: ProxySettings = activeSettings): Boolean {
        val proxy = if (shouldProxyApply(settings)) settings.activeServer else null
        if (proxy != null && proxy.type.requiresEndpoint) return true
        return com.example.network.WebViewDnsResolver.currentActiveConfig().enabled
    }

    fun matchesProxyAuthChallenge(challengeHost: String?): ProxyServer? {
        val server = activeProxyForWebView() ?: return null
        if (!server.type.requiresEndpoint || !server.hasAuth) return null
        val target = normalizeChallengeHost(challengeHost)
        if (target.isEmpty()) return null
        val serverHost = normalizeChallengeHost(server.host)
        if (target == serverHost) return server
        val cachedIps = proxyHostIpCache[serverHost]?.second.orEmpty()
        return if (target in cachedIps) server else null
    }

    internal fun normalizeChallengeHost(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var value = raw.trim().lowercase(Locale.US)
        val schemeIdx = value.indexOf("://")
        if (schemeIdx >= 0) {
            value = value.substring(schemeIdx + 3)
        }
        value = value.substringBefore('/').substringBefore('?').substringBefore('#')
        if (value.startsWith("[")) {
            val close = value.indexOf(']')
            if (close > 1) {
                value = value.substring(1, close)
            }
        } else if (value.count { it == ':' } == 1) {
            value = value.substringBefore(':')
        }
        return value.trimEnd('.')
    }

    fun shouldAutoProceedProxyAuth(server: ProxyServer): Boolean {
        val key = "${server.id}|${server.host}|${server.port}|${server.username}|${server.password.hashCode()}"
        synchronized(this) {
            if (proxyAuthRetryKey != key) {
                proxyAuthRetryKey = key
                proxyAuthRetryCounter.set(0)
            }
            return proxyAuthRetryCounter.incrementAndGet() <= MAX_AUTO_PROXY_AUTH_RETRIES
        }
    }

    fun resetProxyAuthRetries() {
        synchronized(this) {
            proxyAuthRetryCounter.set(0)
        }
    }

    fun updateIncognitoModeActive(isIncognito: Boolean) {
        if (isIncognitoModeActive == isIncognito) return
        val wasEffective = shouldProxyApply(activeSettings)
        isIncognitoModeActive = isIncognito
        val isEffective = shouldProxyApply(activeSettings)
        if (wasEffective != isEffective) {
            invalidateDerivedClients()
            resetProxyAuthRetries()
            installSocksAuthenticatorIfNeeded(activeSettings)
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
            invalidateDerivedClients()
            resetProxyAuthRetries()
            cachedProxyClientKey = clientKey
            cachedDohClientKey = clientKey
        }
        installSocksAuthenticatorIfNeeded(settings)
        val targetRuleKey = buildWebViewRuleKey(settings)
        if (wasEffective != isEffective ||
            targetRuleKey != lastAppliedWebViewRuleKey ||
            (isEffective && !webViewOverrideApplied)
        ) {
            applyWebViewProxyOverride(settings)
        }
    }

    /**
     * Re-applies the active WebView proxy override if it was configured before WebView
     * finished initializing or if a previous override attempt failed.
     */
    fun ensureWebViewProxyApplied() {
        val settings = activeSettings
        val needsTunnel = shouldUseLocalTunnel(settings)
        val targetKey = buildWebViewRuleKey(settings)
        if (needsTunnel) {
            if (!webViewOverrideApplied ||
                !WebViewLocalTunnelProxy.isRunning ||
                lastAppliedWebViewRuleKey != targetKey
            ) {
                applyWebViewProxyOverride(settings)
            }
        } else if (webViewOverrideApplied || WebViewLocalTunnelProxy.isRunning) {
            applyWebViewProxyOverride(settings)
        }
    }

    private fun invalidateDerivedClients() {
        cachedDownloadClient = null
        cachedSuggestionClient = null
        cachedDohClient = null
        cachedDohClientKey = null
    }

    private fun buildWebViewRuleKey(settings: ProxySettings): String? {
        val server = if (shouldProxyApply(settings)) settings.activeServer else null
        val dnsCfg = com.example.network.WebViewDnsResolver.currentActiveConfig()
        val hasProxy = server != null && server.type.requiresEndpoint
        if (!hasProxy && !dnsCfg.enabled) return null
        return listOf(
            if (hasProxy) server!!.webViewRule() else "dns-only",
            if (hasProxy) server!!.hasAuth else false,
            dnsCfg.enabled,
            dnsCfg.effectiveProvider.id,
            dnsCfg.effectiveCustomDns?.id.orEmpty(),
            dnsCfg.effectiveCustomDns?.address.orEmpty(),
            ProxyValidator.normalizeBypassRules(settings.globalBypassRules),
            if (hasProxy) ProxyValidator.normalizeBypassRules(server!!.bypassRules) else "",
            settings.directFallback,
            WebViewLocalTunnelProxy.port
        ).joinToString("|")
    }

    private fun runOnMainIfPossible(block: () -> Unit) {
        val mainLooper = runCatching { Looper.getMainLooper() }.getOrNull()
        if (mainLooper != null && Looper.myLooper() != mainLooper) {
            Handler(mainLooper).post(block)
        } else {
            block()
        }
    }

    fun applyWebViewProxyOverride(
        settings: ProxySettings = activeSettings,
        onComplete: ((Boolean) -> Unit)? = null
    ) {
        runOnMainIfPossible {
            runCatching {
                val supported = WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
                if (!supported) {
                    webViewOverrideApplied = false
                    lastAppliedWebViewRuleKey = null
                    onComplete?.invoke(false)
                    return@runCatching
                }
                val controller = ProxyController.getInstance()
                val server = if (shouldProxyApply(settings)) settings.activeServer else null
                val hasUpstreamProxy = server != null && server.type.requiresEndpoint
                val dnsCfg = com.example.network.WebViewDnsResolver.currentActiveConfig()
                val needsTunnel = hasUpstreamProxy || dnsCfg.enabled

                if (!needsTunnel) {
                    WebViewLocalTunnelProxy.stop()
                    if (webViewOverrideApplied || lastAppliedWebViewRuleKey != null || server?.type == ProxyType.DIRECT) {
                        controller.clearProxyOverride(
                            { it.run() },
                            {
                                webViewOverrideApplied = false
                                lastAppliedWebViewRuleKey = null
                                onComplete?.invoke(true)
                            }
                        )
                    } else {
                        onComplete?.invoke(true)
                    }
                    return@runCatching
                }

                // Route all WebView traffic through the loopback HTTP/CONNECT tunnel so custom
                // DoH/DoT/UDP DNS and authenticated HTTP/HTTPS/SOCKS4/4a/5/5h work natively.
                val tunnelPort = WebViewLocalTunnelProxy.startIfNeeded()
                val tunnelRule = WebViewLocalTunnelProxy.localProxyRule()
                if (tunnelPort <= 0 || tunnelRule == null) {
                    // Fallback to direct ProxyController rule only if loopback bind failed.
                    if (!hasUpstreamProxy) {
                        webViewOverrideApplied = false
                        lastAppliedWebViewRuleKey = null
                        onComplete?.invoke(false)
                        return@runCatching
                    }
                    val fallbackBuilder = ProxyConfig.Builder().addProxyRule(server!!.webViewRule())
                    addCommonBypassRules(fallbackBuilder, settings, server)
                    if (settings.directFallback) fallbackBuilder.addDirect()
                    val fallbackKey = buildWebViewRuleKey(settings)
                    controller.setProxyOverride(
                        fallbackBuilder.build(),
                        { it.run() },
                        {
                            webViewOverrideApplied = true
                            lastAppliedWebViewRuleKey = fallbackKey
                            onComplete?.invoke(true)
                        }
                    )
                    return@runCatching
                }

                val builder = ProxyConfig.Builder().addProxyRule(tunnelRule)
                // Always bypass loopback/local addresses; when DNS is OFF also pass user bypass
                // rules to Chromium directly. When DNS is ON, WebViewLocalTunnelProxy applies
                // bypass rules to the upstream proxy while keeping Browson DNS active.
                if (dnsCfg.enabled) {
                    listOf("localhost", "127.0.0.1", "::1", "<local>").forEach { rule ->
                        runCatching { builder.addBypassRule(rule) }
                    }
                } else {
                    addCommonBypassRules(builder, settings, server)
                }

                val ruleKey = buildWebViewRuleKey(settings)
                controller.setProxyOverride(
                    builder.build(),
                    { it.run() },
                    {
                        webViewOverrideApplied = true
                        lastAppliedWebViewRuleKey = ruleKey
                        onComplete?.invoke(true)
                    }
                )
            }.onFailure { err ->
                webViewOverrideApplied = false
                runCatching { Log.w(TAG, "Failed to apply WebView proxy override: ${err.message}") }
                onComplete?.invoke(false)
            }
        }
    }

    private fun addCommonBypassRules(
        builder: ProxyConfig.Builder,
        settings: ProxySettings,
        server: ProxyServer?
    ) {
        val combinedBypass = buildSet {
            add("localhost")
            add("127.0.0.1")
            add("::1")
            add("<local>")
            addAll(ProxyValidator.parseBypassList(settings.globalBypassRules))
            if (server != null) addAll(ProxyValidator.parseBypassList(server.bypassRules))
        }
        combinedBypass.forEach { rule ->
            runCatching { builder.addBypassRule(rule) }
                .onFailure { runCatching { Log.w(TAG, "Ignored unsupported WebView bypass rule '$rule': ${it.message}") } }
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
        val key = buildClientCacheKey(s)
        val cached = if (forDownloads) cachedDownloadClient else cachedSuggestionClient
        if (cached != null && cachedProxyClientKey == key) {
            return cached
        }
        val derived = buildDerivedOkHttpClient(
            base = base,
            server = server,
            globalBypassRules = s.globalBypassRules,
            directFallback = s.directFallback,
            isDohClient = false
        )
        cachedProxyClientKey = key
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
        if (cached != null && cachedDohClientKey == key) {
            return cached
        }
        val derived = buildDerivedOkHttpClient(
            base = base,
            server = server,
            globalBypassRules = s.globalBypassRules,
            directFallback = s.directFallback,
            isDohClient = true
        )
        cachedDohClientKey = key
        cachedDohClient = derived
        return derived
    }

    private fun buildDerivedOkHttpClient(
        base: OkHttpClient,
        server: ProxyServer,
        globalBypassRules: String,
        directFallback: Boolean,
        isDohClient: Boolean
    ): OkHttpClient {
        val proxyType = when (server.type) {
            ProxyType.SOCKS4, ProxyType.SOCKS4A, ProxyType.SOCKS5, ProxyType.SOCKS5H -> Proxy.Type.SOCKS
            ProxyType.HTTP, ProxyType.HTTPS -> Proxy.Type.HTTP
            ProxyType.DIRECT -> Proxy.Type.DIRECT
        }
        val proxyHostClean = normalizeChallengeHost(server.host)
        val proxyAddress = InetSocketAddress.createUnresolved(server.host, server.port)
        val javaProxy = Proxy(proxyType, proxyAddress)
        val bypassPatterns = (ProxyValidator.parseBypassList(globalBypassRules) +
            ProxyValidator.parseBypassList(server.bypassRules))
            .map { it.lowercase(Locale.US) }

        val selector = object : ProxySelector() {
            override fun select(uri: URI?): MutableList<Proxy> {
                val host = uri?.host?.lowercase(Locale.US).orEmpty()
                val port = uri?.port ?: -1
                if (host.isEmpty() || shouldBypassHost(host, bypassPatterns, port)) {
                    return mutableListOf(Proxy.NO_PROXY)
                }
                return if (directFallback) {
                    mutableListOf(javaProxy, Proxy.NO_PROXY)
                } else {
                    mutableListOf(javaProxy)
                }
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                runCatching { Log.d(TAG, "Proxy connectFailed for ${uri?.host}: ${ioe?.message}") }
            }
        }

        // Prevent deadlock when DoH client needs to resolve the proxy server's own hostname
        // and avoid leaking built-in DoH provider hostnames to OS DNS when proxying.
        val baseDns = base.dns
        val proxySafeDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val clean = normalizeChallengeHost(hostname)
                if (isDohClient && proxyType != Proxy.Type.DIRECT) {
                    val staticAddrs = com.example.network.WebViewDnsResolver.staticBootstrapAddresses(clean)
                    if (staticAddrs.isNotEmpty()) return staticAddrs
                }
                if (clean == proxyHostClean || (isDohClient && proxyType != Proxy.Type.DIRECT)) {
                    val addrs = runCatching { Dns.SYSTEM.lookup(clean) }.getOrNull().orEmpty()
                    if (addrs.isNotEmpty()) {
                        if (clean == proxyHostClean) {
                            proxyHostIpCache[proxyHostClean] = System.currentTimeMillis() to
                                addrs.mapNotNull { it.hostAddress?.lowercase(Locale.US) }.toSet()
                        }
                        return addrs
                    }
                    if (clean == proxyHostClean) {
                        throw UnknownHostException("Unable to resolve proxy host $hostname")
                    }
                }
                return baseDns.lookup(hostname)
            }
        }

        // For non-DoH OkHttp clients using SOCKS4/4a/5/5h, route through our local loopback
        // HTTP/CONNECT tunnel when running so remote DNS and RFC 1929 auth work identically.
        val useLocalTunnelForSocks = !isDohClient &&
            proxyType == Proxy.Type.SOCKS &&
            WebViewLocalTunnelProxy.isRunning &&
            WebViewLocalTunnelProxy.port > 0
        val effectiveProxy = if (useLocalTunnelForSocks) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", WebViewLocalTunnelProxy.port))
        } else {
            javaProxy
        }
        val effectiveSelector = if (useLocalTunnelForSocks) {
            object : ProxySelector() {
                override fun select(uri: URI?): MutableList<Proxy> {
                    val host = uri?.host?.lowercase(Locale.US).orEmpty()
                    val port = uri?.port ?: -1
                    if (host.isEmpty() || shouldBypassHost(host, bypassPatterns, port)) {
                        return mutableListOf(Proxy.NO_PROXY)
                    }
                    return mutableListOf(effectiveProxy)
                }

                override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                    runCatching { Log.d(TAG, "Tunnel proxy connectFailed for ${uri?.host}: ${ioe?.message}") }
                }
            }
        } else {
            selector
        }

        val builder = base.newBuilder()
            .proxySelector(effectiveSelector)
            .dns(proxySafeDns)

        // Wrap TCP socket in TLS when speaking to an HTTPS proxy server itself.
        if (server.type == ProxyType.HTTPS) {
            builder.socketFactory(TlsProxySocketFactory(server.host, server.port))
        }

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

    /**
     * SocketFactory that upgrades only connections destined for the configured HTTPS proxy
     * endpoint to TLS with proper SNI and hostname verification, leaving direct/bypassed
     * connections as plain TCP.
     */
    private class TlsProxySocketFactory(
        private val proxyHost: String,
        private val proxyPort: Int
    ) : SocketFactory() {
        private val sslFactory: SSLSocketFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
        private val normalizedProxyHost = normalizeChallengeHost(proxyHost)

        private fun isProxyEndpoint(address: InetAddress?, hostHint: String?, port: Int): Boolean {
            if (port != proxyPort) return false
            val targetHost = normalizeChallengeHost(address?.hostName ?: hostHint)
            val targetIp = normalizeChallengeHost(address?.hostAddress)
            if (targetHost == normalizedProxyHost || (targetIp.isNotEmpty() && targetIp == normalizedProxyHost)) return true
            val cachedIps = proxyHostIpCache[normalizedProxyHost]?.second.orEmpty()
            return targetIp.isNotEmpty() && targetIp in cachedIps
        }

        override fun createSocket(): Socket = TlsUpgradingProxySocket(proxyHost, proxyPort, sslFactory, ::isProxyEndpoint)

        override fun createSocket(host: String?, port: Int): Socket {
            val raw = Socket(host, port)
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            return if (isProxyEndpoint(addr, host, port)) upgradeToTls(raw, proxyHost, proxyPort, sslFactory) else raw
        }

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket {
            val raw = Socket(host, port, localHost, localPort)
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull()
            return if (isProxyEndpoint(addr, host, port)) upgradeToTls(raw, proxyHost, proxyPort, sslFactory) else raw
        }

        override fun createSocket(host: InetAddress?, port: Int): Socket {
            val raw = Socket(host, port)
            return if (isProxyEndpoint(host, host?.hostName, port)) upgradeToTls(raw, proxyHost, proxyPort, sslFactory) else raw
        }

        override fun createSocket(address: InetAddress?, port: Int, localAddress: InetAddress?, localPort: Int): Socket {
            val raw = Socket(address, port, localAddress, localPort)
            return if (isProxyEndpoint(address, address?.hostName, port)) upgradeToTls(raw, proxyHost, proxyPort, sslFactory) else raw
        }

        private class TlsUpgradingProxySocket(
            private val proxyHost: String,
            private val proxyPort: Int,
            private val sslFactory: SSLSocketFactory,
            private val matchesProxy: (InetAddress?, String?, Int) -> Boolean
        ) : Socket() {
            @Volatile
            private var delegate: Socket? = null

            override fun connect(endpoint: SocketAddress?) {
                connect(endpoint, 0)
            }

            override fun connect(endpoint: SocketAddress?, timeout: Int) {
                val raw = Socket()
                raw.connect(endpoint, timeout)
                val inet = endpoint as? InetSocketAddress
                delegate = if (inet != null && matchesProxy(inet.address, inet.hostString, inet.port)) {
                    upgradeToTls(raw, proxyHost, proxyPort, sslFactory)
                } else {
                    raw
                }
            }

            private fun active(): Socket = delegate ?: throw IOException("Socket is not connected")

            override fun getInputStream(): InputStream = active().getInputStream()
            override fun getOutputStream(): OutputStream = active().getOutputStream()
            override fun setSoTimeout(timeout: Int) {
                delegate?.soTimeout = timeout
            }
            override fun getSoTimeout(): Int = delegate?.soTimeout ?: 0
            override fun isConnected(): Boolean = delegate?.isConnected == true
            override fun isClosed(): Boolean = delegate?.isClosed == true
            override fun getInetAddress(): InetAddress? = delegate?.inetAddress
            override fun getLocalAddress(): InetAddress = delegate?.localAddress ?: super.getLocalAddress()
            override fun getPort(): Int = delegate?.port ?: 0
            override fun getLocalPort(): Int = delegate?.localPort ?: -1
            override fun getRemoteSocketAddress(): SocketAddress? = delegate?.remoteSocketAddress
            override fun getLocalSocketAddress(): SocketAddress? = delegate?.localSocketAddress
            override fun setTcpNoDelay(on: Boolean) {
                delegate?.tcpNoDelay = on
            }
            override fun getTcpNoDelay(): Boolean = delegate?.tcpNoDelay ?: false
            override fun shutdownInput() { delegate?.shutdownInput() }
            override fun shutdownOutput() { delegate?.shutdownOutput() }
            override fun close() {
                runCatching { delegate?.close() }
                runCatching { super.close() }
            }
        }
    }

    private fun upgradeToTls(
        rawSocket: Socket,
        host: String,
        port: Int,
        sslFactory: SSLSocketFactory
    ): SSLSocket {
        val ssl = sslFactory.createSocket(rawSocket, host, port, true) as SSLSocket
        runCatching {
            val params: SSLParameters = ssl.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            ssl.sslParameters = params
        }
        ssl.startHandshake()
        return ssl
    }

    internal fun shouldBypassHost(host: String, patterns: List<String>, port: Int = -1): Boolean {
        val cleanHost = normalizeChallengeHost(host)
        if (cleanHost.isEmpty()) return true
        if (cleanHost == "localhost" || cleanHost == "127.0.0.1" || cleanHost == "::1" || cleanHost.endsWith(".localhost")) {
            return true
        }
        val hostAddr by lazy { parseIpBytes(cleanHost) }
        return patterns.any { rawPattern ->
            val pattern = rawPattern.trim().lowercase(Locale.US)
            if (pattern.isEmpty()) return@any false
            if (pattern == "<local>") return@any !cleanHost.contains('.')

            // CIDR rule: e.g. 10.0.0.0/8, 192.168.0.0/16, fc00::/7
            if (pattern.contains('/')) {
                val addr = hostAddr ?: return@any false
                return@any matchesCidr(addr, pattern)
            }

            // Optional port constraint on rule: example.com:8080
            val (patternHost, patternPort) = splitPatternHostPort(pattern)
            if (patternPort != null && port > 0 && patternPort != port) return@any false

            when {
                patternHost.startsWith("*.") -> {
                    val suffix = patternHost.removePrefix("*") // ".example.com"
                    cleanHost.endsWith(suffix) || cleanHost == patternHost.removePrefix("*.")
                }
                patternHost.startsWith(".") -> {
                    cleanHost.endsWith(patternHost) || cleanHost == patternHost.removePrefix(".")
                }
                patternHost.endsWith(".*") -> {
                    val prefix = patternHost.removeSuffix("*") // "192.168."
                    cleanHost.startsWith(prefix)
                }
                patternHost.contains('*') -> {
                    val regex = Regex(
                        "^" + Regex.escape(patternHost).replace("\\*", ".*") + "$",
                        RegexOption.IGNORE_CASE
                    )
                    regex.matches(cleanHost)
                }
                else -> cleanHost == patternHost || cleanHost.endsWith(".$patternHost")
            }
        }
    }

    private fun splitPatternHostPort(pattern: String): Pair<String, Int?> {
        if (pattern.startsWith("[")) {
            val close = pattern.indexOf(']')
            if (close > 1) {
                val host = pattern.substring(1, close)
                val rest = pattern.substring(close + 1)
                val port = if (rest.startsWith(":")) rest.drop(1).toIntOrNull() else null
                return host to port
            }
        }
        val colonCount = pattern.count { it == ':' }
        if (colonCount == 1) {
            val port = pattern.substringAfter(':').toIntOrNull()
            if (port != null) {
                return pattern.substringBefore(':') to port
            }
        }
        return pattern to null
    }

    private fun parseIpBytes(raw: String): ByteArray? {
        val bare = raw.trim().removePrefix("[").removeSuffix("]")
        val looksLikeV4 = bare.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))
        val looksLikeV6 = bare.contains(':')
        if (!looksLikeV4 && !looksLikeV6) return null
        return runCatching { InetAddress.getByName(bare).address }.getOrNull()
    }

    private fun matchesCidr(targetBytes: ByteArray, cidr: String): Boolean {
        val slash = cidr.indexOf('/')
        if (slash <= 0 || slash >= cidr.length - 1) return false
        val networkStr = cidr.substring(0, slash)
        val prefixLen = cidr.substring(slash + 1).toIntOrNull() ?: return false
        val netBytes = parseIpBytes(networkStr) ?: return false
        if (netBytes.size != targetBytes.size) return false
        val maxBits = netBytes.size * 8
        if (prefixLen !in 0..maxBits) return false
        var bitsRemaining = prefixLen
        var idx = 0
        while (bitsRemaining > 0 && idx < netBytes.size) {
            val mask = if (bitsRemaining >= 8) 0xFF else ((0xFF shl (8 - bitsRemaining)) and 0xFF)
            if ((targetBytes[idx].toInt() and mask) != (netBytes[idx].toInt() and mask)) {
                return false
            }
            bitsRemaining -= 8
            idx++
        }
        return true
    }

    private fun installSocksAuthenticatorIfNeeded(settings: ProxySettings) {
        val server = if (shouldProxyApply(settings)) settings.activeServer else null
        val needsSocksAuth = server != null &&
            (server.type == ProxyType.SOCKS5 || server.type == ProxyType.SOCKS5H) &&
            server.hasAuth
        if (needsSocksAuth) {
            runCatching {
                java.net.Authenticator.setDefault(object : java.net.Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication? {
                        if (!shouldProxyApply(activeSettings)) return null
                        val active = activeSettings.activeServer ?: return null
                        if (!active.hasAuth || (active.type != ProxyType.SOCKS5 && active.type != ProxyType.SOCKS5H)) {
                            return null
                        }
                        val reqHost = normalizeChallengeHost(requestingHost)
                        val serverHost = normalizeChallengeHost(active.host)
                        val cachedIps = proxyHostIpCache[serverHost]?.second.orEmpty()
                        val hostMatches = reqHost == serverHost || reqHost in cachedIps
                        val emptyHostPortMatch = reqHost.isEmpty() && requestingPort == active.port
                        return if (hostMatches || emptyHostPortMatch) {
                            PasswordAuthentication(active.username, active.password.toCharArray())
                        } else {
                            null
                        }
                    }
                })
                installedAuthenticatorActive = true
            }
        } else if (installedAuthenticatorActive) {
            runCatching { java.net.Authenticator.setDefault(null) }
            installedAuthenticatorActive = false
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
            return ProxyConnectionResult(isConnected = true, latencyMs = 0L).also {
                lastProbeResults[server.id] = it
            }
        }
        val started = System.currentTimeMillis()
        var socket: Socket? = null
        val result = try {
            val raw = Socket()
            socket = raw
            raw.connect(InetSocketAddress(server.host, server.port), timeoutMs)
            raw.soTimeout = timeoutMs

            // Cache resolved proxy IP for auth challenge matching.
            raw.inetAddress?.hostAddress?.lowercase(Locale.US)?.let { resolvedIp ->
                proxyHostIpCache[normalizeChallengeHost(server.host)] =
                    System.currentTimeMillis() to setOf(resolvedIp)
            }

            val probe = when (server.type) {
                ProxyType.HTTP -> probeHttpProxy(raw, server, timeoutMs)
                ProxyType.HTTPS -> {
                    val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    val ssl = upgradeToTls(raw, server.host, server.port, factory)
                    socket = ssl
                    ssl.soTimeout = timeoutMs
                    probeHttpProxy(ssl, server, timeoutMs)
                }
                ProxyType.SOCKS4, ProxyType.SOCKS4A -> probeSocks4Proxy(raw, server)
                ProxyType.SOCKS5, ProxyType.SOCKS5H -> probeSocks5Proxy(raw, server)
                ProxyType.DIRECT -> ProxyConnectionResult(true, 0L)
            }
            val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
            probe.copy(latencyMs = elapsed)
        } catch (_: UnknownHostException) {
            ProxyConnectionResult(false, errorMessage = "Proxy host not found: ${server.host}")
        } catch (_: SocketTimeoutException) {
            ProxyConnectionResult(false, errorMessage = "${server.name} timed out")
        } catch (e: Exception) {
            val detail = e.message?.takeIf { it.isNotBlank() } ?: "Connection failed"
            ProxyConnectionResult(false, errorMessage = "${server.name}: $detail")
        } finally {
            runCatching { socket?.close() }
        }
        lastProbeResults[server.id] = result
        return result
    }

    private fun buildProxyAuthHeader(server: ProxyServer): String {
        if (!server.hasAuth) return ""
        val rawCreds = "${server.username}:${server.password}".toByteArray(Charsets.UTF_8)
        val encoded = Base64.getEncoder().encodeToString(rawCreds)
        return "Proxy-Authorization: Basic $encoded\r\n"
    }

    private fun probeHttpProxy(socket: Socket, server: ProxyServer, timeoutMs: Int): ProxyConnectionResult {
        val out = socket.getOutputStream()
        val authHeader = buildProxyAuthHeader(server)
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
            code == 407 -> ProxyConnectionResult(
                false,
                errorMessage = "${server.name}: Proxy authentication required or invalid credentials (407)"
            )
            // Some forward HTTP proxies forbid CONNECT tunneling on port 443; verify HTTP GET forwarding.
            code == 403 || code == 405 || code == 501 -> probeHttpProxyGetFallback(server, timeoutMs, code)
            code > 0 -> ProxyConnectionResult(false, errorMessage = "${server.name}: Proxy returned HTTP $code")
            else -> ProxyConnectionResult(false, errorMessage = "${server.name}: Unexpected proxy response")
        }
    }

    private fun probeHttpProxyGetFallback(
        server: ProxyServer,
        timeoutMs: Int,
        originalConnectCode: Int
    ): ProxyConnectionResult {
        var fallbackSocket: Socket? = null
        return try {
            val raw = Socket()
            fallbackSocket = raw
            raw.connect(InetSocketAddress(server.host, server.port), timeoutMs)
            raw.soTimeout = timeoutMs
            val active = if (server.type == ProxyType.HTTPS) {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                upgradeToTls(raw, server.host, server.port, factory).also { fallbackSocket = it }
            } else {
                raw
            }
            val authHeader = buildProxyAuthHeader(server)
            val req = buildString {
                append("GET http://$CONNECT_TEST_TARGET_HOST/ HTTP/1.1\r\n")
                append("Host: $CONNECT_TEST_TARGET_HOST\r\n")
                append(authHeader)
                append("Proxy-Connection: close\r\n")
                append("Connection: close\r\n\r\n")
            }
            active.getOutputStream().apply {
                write(req.toByteArray(Charsets.US_ASCII))
                flush()
            }
            val reader = BufferedReader(InputStreamReader(active.getInputStream(), Charsets.US_ASCII))
            val statusLine = reader.readLine()?.trim().orEmpty()
            val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
            when {
                code in 200..399 -> ProxyConnectionResult(true)
                code == 407 -> ProxyConnectionResult(
                    false,
                    errorMessage = "${server.name}: Proxy authentication required (407)"
                )
                else -> ProxyConnectionResult(
                    false,
                    errorMessage = "${server.name}: Proxy rejected CONNECT ($originalConnectCode) and HTTP GET ($code)"
                )
            }
        } catch (e: Exception) {
            BrowsonLog.d("ProxyManager") { "HTTP fallback probe failed: ${e::class.java.simpleName}" }
            ProxyConnectionResult(false, errorMessage = "${server.name}: Proxy returned HTTP $originalConnectCode")
        } finally {
            runCatching { fallbackSocket?.close() }
        }
    }

    private fun probeSocks4Proxy(socket: Socket, server: ProxyServer): ProxyConnectionResult {
        val out: OutputStream = socket.getOutputStream()
        val input: InputStream = socket.getInputStream()

        val use4a = server.type == ProxyType.SOCKS4A
        val ipBytes = if (use4a) {
            byteArrayOf(0, 0, 0, 1)
        } else {
            val resolved = runCatching {
                InetAddress.getAllByName(CONNECT_TEST_TARGET_HOST)
                    .firstOrNull { it is Inet4Address }?.address
            }.getOrNull() ?: return ProxyConnectionResult(
                false,
                errorMessage = "${server.name}: Local DNS failed for SOCKS4 test — try SOCKS4a"
            )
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
        return when (status) {
            0x5A -> ProxyConnectionResult(true)
            0x5B -> ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS4 request rejected or failed")
            0x5C -> ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS4 identd unreachable")
            0x5D -> ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS4 user ID rejected")
            else -> ProxyConnectionResult(false, errorMessage = "${server.name}: SOCKS4 rejected (code 0x${status.toString(16)})")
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
        // Drain bound address bytes cleanly according to ATYP.
        if (rep == 0x00) {
            when (replyHead[3].toInt() and 0xFF) {
                0x01 -> readFully(input, ByteArray(6), 0, 6) // IPv4 + port
                0x04 -> readFully(input, ByteArray(18), 0, 18) // IPv6 + port
                0x03 -> {
                    val lenByte = ByteArray(1)
                    if (readFully(input, lenByte, 0, 1) == 1) {
                        val toRead = (lenByte[0].toInt() and 0xFF) + 2
                        readFully(input, ByteArray(toRead), 0, toRead)
                    }
                }
            }
            return ProxyConnectionResult(true)
        }
        val reason = when (rep) {
            0x01 -> "General SOCKS failure"
            0x02 -> "Connection not allowed by ruleset"
            0x03 -> "Network unreachable"
            0x04 -> "Host unreachable"
            0x05 -> "Connection refused"
            0x06 -> "TTL expired"
            0x07 -> "Command not supported"
            0x08 -> "Address type not supported"
            else -> "SOCKS5 error (code $rep)"
        }
        return ProxyConnectionResult(false, errorMessage = "${server.name}: $reason")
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
