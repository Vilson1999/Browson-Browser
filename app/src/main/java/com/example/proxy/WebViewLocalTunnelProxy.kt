package com.example.proxy

import com.example.debug.BrowsonLog
import com.example.network.WebViewDnsResolver
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.UnknownHostException
import java.util.Base64
import java.util.Locale
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Lightweight in-process loopback HTTP/HTTPS-CONNECT proxy (`127.0.0.1:0`) that makes
 * custom DNS (DoH / DoT / UDP+TCP) and every proxy protocol (HTTP, HTTPS, SOCKS4/4a,
 * SOCKS5/5h with RFC 1929 auth) work natively inside Android WebView without MITM or
 * extra permissions.
 *
 * End-to-end TLS stays untouched inside Chromium WebView: for HTTPS/WSS/HTTP2 traffic,
 * this proxy only establishes a raw TCP pipe after resolving DNS or negotiating the
 * configured upstream proxy handshake.
 */
object WebViewLocalTunnelProxy {
    private const val TAG = "WebViewLocalTunnel"
    private const val HANDSHAKE_TIMEOUT_MS = 10_000
    private const val CONNECT_TIMEOUT_MS = 8_000
    private const val RELAY_BUFFER_BYTES = 16 * 1024
    private const val MAX_HEADER_BYTES = 64 * 1024
    private const val MAX_POOL_THREADS = 256

    private val running = AtomicBoolean(false)
    private val lifecycleLock = Any()
    private val activeTunnels = AtomicInteger(0)
    private val totalRequests = AtomicLong(0L)
    private val blockedRequests = AtomicLong(0L)
    private val dnsResolvedCount = AtomicLong(0L)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var listenPort: Int = -1

    @Volatile
    private var acceptThread: Thread? = null

    private val workerExecutor = ThreadPoolExecutor(
        4,
        MAX_POOL_THREADS,
        30L,
        TimeUnit.SECONDS,
        SynchronousQueue(),
        { runnable ->
            Thread(runnable, "browson-tunnel-worker").apply { isDaemon = true }
        },
        ThreadPoolExecutor.AbortPolicy()
    ).apply {
        allowCoreThreadTimeOut(true)
    }

    val isRunning: Boolean
        get() = running.get() && listenPort > 0 && serverSocket?.isClosed == false

    val port: Int
        get() = listenPort

    fun localProxyRule(): String? {
        val p = listenPort
        return if (isRunning && p > 0) "http://127.0.0.1:$p" else null
    }

    fun activeTunnelCount(): Int = activeTunnels.get()
    fun totalRequestCount(): Long = totalRequests.get()
    fun blockedRequestCount(): Long = blockedRequests.get()
    fun dnsResolvedCount(): Long = dnsResolvedCount.get()

    /**
     * Starts the loopback proxy on `127.0.0.1` with an OS-assigned ephemeral port if not running.
     * Returns the bound port, or `-1` on failure.
     */
    fun startIfNeeded(): Int {
        if (isRunning) return listenPort
        synchronized(lifecycleLock) {
            if (isRunning) return listenPort
            return runCatching {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 128)
                val boundPort = ss.localPort
                serverSocket = ss
                listenPort = boundPort
                running.set(true)
                val thread = Thread({ acceptLoop(ss) }, "browson-tunnel-accept").apply {
                    isDaemon = true
                }
                acceptThread = thread
                thread.start()
                boundPort
            }.onFailure { err ->
                stop()
                BrowsonLog.d(TAG) { "Failed to start local tunnel proxy: ${err.message}" }
            }.getOrDefault(-1)
        }
    }

    fun stop() {
        synchronized(lifecycleLock) {
            running.set(false)
            val ss = serverSocket
            serverSocket = null
            listenPort = -1
            runCatching { ss?.close() }
            acceptThread = null
        }
    }

    private fun acceptLoop(ss: ServerSocket) {
        while (running.get() && !ss.isClosed) {
            val client = try {
                ss.accept()
            } catch (_: IOException) {
                break
            }
            if (!running.get()) {
                runCatching { client.close() }
                break
            }
            try {
                workerExecutor.execute { handleClient(client) }
            } catch (_: Throwable) {
                runCatching {
                    writeSimpleHttpError(client.getOutputStream(), 503, "Service Unavailable", "Tunnel busy")
                }
                runCatching { client.close() }
            }
        }
    }

    private fun handleClient(client: Socket) {
        totalRequests.incrementAndGet()
        activeTunnels.incrementAndGet()
        try {
            client.tcpNoDelay = true
            client.soTimeout = HANDSHAKE_TIMEOUT_MS
            val clientIn = client.getInputStream()
            val clientOut = client.getOutputStream()

            val headerBytes = readHttpHeaderBlock(clientIn) ?: return
            val headerText = String(headerBytes, Charsets.ISO_8859_1)
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull()?.trim().orEmpty()
            if (requestLine.isEmpty()) return

            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeSimpleHttpError(clientOut, 400, "Bad Request", "Malformed proxy request")
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val targetRaw = parts[1]
            val httpVersion = if (parts.size >= 3 && parts[2].startsWith("HTTP/")) parts[2] else "HTTP/1.1"
            val headers = lines.drop(1).filter { it.isNotEmpty() }

            if (method == "CONNECT") {
                handleConnect(client, clientIn, clientOut, targetRaw)
            } else {
                handlePlainHttp(client, clientIn, clientOut, method, targetRaw, httpVersion, headers)
            }
        } catch (_: BlockedDomainException) {
            // Response already written before throwing
        } catch (err: Exception) {
            runCatching {
                val msg = err.message?.take(120) ?: "Bad gateway"
                writeSimpleHttpError(client.getOutputStream(), 502, "Bad Gateway", msg)
            }
        } finally {
            activeTunnels.decrementAndGet()
            runCatching { client.close() }
        }
    }

    private fun handleConnect(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        targetRaw: String
    ) {
        val (targetHost, targetPort) = parseAuthority(targetRaw, defaultPort = 443)
            ?: run {
                writeSimpleHttpError(clientOut, 400, "Bad Request", "Invalid CONNECT target")
                return
            }
        if (isSelfLoopTarget(targetHost, targetPort)) {
            blockedRequests.incrementAndGet()
            writeSimpleHttpError(clientOut, 403, "Forbidden", "Loopback proxy loop blocked")
            return
        }

        val upstream = try {
            openUpstreamConnection(
                targetHost = targetHost,
                targetPort = targetPort,
                sendHttpConnectHandshake = true
            )
        } catch (blocked: BlockedDomainException) {
            blockedRequests.incrementAndGet()
            writeSimpleHttpError(clientOut, 403, "Forbidden", blocked.message ?: "Blocked by DNS")
            throw blocked
        }

        upstream.use { remote ->
            remote.tcpNoDelay = true
            clientOut.write("HTTP/1.1 200 Connection Established\r\nProxy-Agent: Browson-Tunnel/2.0\r\n\r\n".toByteArray(Charsets.US_ASCII))
            clientOut.flush()

            // Disable read timeout during active duplex tunnel (WebSockets / HTTP2 / SSE).
            runCatching { client.soTimeout = 0 }
            runCatching { remote.soTimeout = 0 }

            relayDuplex(clientIn, clientOut, remote.getInputStream(), remote.getOutputStream())
        }
    }

    private fun handlePlainHttp(
        client: Socket,
        clientIn: InputStream,
        clientOut: OutputStream,
        method: String,
        targetRaw: String,
        httpVersion: String,
        headers: List<String>
    ) {
        val uri = runCatching { URI(targetRaw) }.getOrNull()
        val scheme = uri?.scheme?.lowercase(Locale.US)
        val (targetHost, targetPort, originPath) = if (scheme == "http" && !uri.host.isNullOrBlank()) {
            val host = uri.host.removePrefix("[").removeSuffix("]")
            val port = if (uri.port in 1..65535) uri.port else 80
            val path = buildString {
                append(uri.rawPath?.takeIf { it.isNotEmpty() } ?: "/")
                if (!uri.rawQuery.isNullOrEmpty()) append('?').append(uri.rawQuery)
            }
            Triple(host, port, path)
        } else {
            val hostHeader = headers.firstOrNull { it.startsWith("Host:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                .orEmpty()
            val (host, port) = parseAuthority(hostHeader, defaultPort = 80) ?: run {
                writeSimpleHttpError(clientOut, 400, "Bad Request", "Missing Host header")
                return
            }
            val path = if (targetRaw.startsWith("/")) targetRaw else "/$targetRaw"
            Triple(host, port, path)
        }

        if (isSelfLoopTarget(targetHost, targetPort)) {
            blockedRequests.incrementAndGet()
            writeSimpleHttpError(clientOut, 403, "Forbidden", "Loopback proxy loop blocked")
            return
        }

        val settings = ProxyManager.currentSettings()
        val activeProxy = if (ProxyManager.shouldProxyApply(settings)) settings.activeServer else null
        val bypassPatterns = if (activeProxy != null) {
            (ProxyValidator.parseBypassList(settings.globalBypassRules) +
                ProxyValidator.parseBypassList(activeProxy.bypassRules))
        } else {
            emptyList()
        }
        val shouldBypassProxy = activeProxy == null ||
            !activeProxy.type.requiresEndpoint ||
            ProxyManager.shouldBypassHost(targetHost, bypassPatterns, targetPort)

        val forwardToHttpProxy = !shouldBypassProxy &&
            (activeProxy!!.type == ProxyType.HTTP || activeProxy.type == ProxyType.HTTPS)

        val upstream = try {
            if (forwardToHttpProxy) {
                openHttpProxyRawSocket(activeProxy!!, settings.directFallback, targetHost, targetPort)
            } else {
                openUpstreamConnection(
                    targetHost = targetHost,
                    targetPort = targetPort,
                    sendHttpConnectHandshake = false
                )
            }
        } catch (blocked: BlockedDomainException) {
            blockedRequests.incrementAndGet()
            writeSimpleHttpError(clientOut, 403, "Forbidden", blocked.message ?: "Blocked by DNS")
            throw blocked
        }

        upstream.use { remote ->
            remote.tcpNoDelay = true
            val usingUpstreamHttpProxy = forwardToHttpProxy && isSocketConnectedToProxy(remote, activeProxy!!)
            val out = remote.getOutputStream()

            val rewrittenRequest = buildString {
                if (usingUpstreamHttpProxy) {
                    val absoluteUri = if (scheme == "http") targetRaw else {
                        val formattedHost = if (targetHost.contains(':')) "[$targetHost]" else targetHost
                        val portPart = if (targetPort == 80) "" else ":$targetPort"
                        "http://$formattedHost$portPart$originPath"
                    }
                    append("$method $absoluteUri $httpVersion\r\n")
                } else {
                    append("$method $originPath $httpVersion\r\n")
                }
                var hasConnection = false
                var hasProxyAuth = false
                for (h in headers) {
                    val lower = h.lowercase(Locale.US)
                    if (lower.startsWith("proxy-connection:")) continue
                    if (!usingUpstreamHttpProxy && lower.startsWith("proxy-authorization:")) continue
                    if (lower.startsWith("proxy-authorization:")) hasProxyAuth = true
                    if (lower.startsWith("connection:")) {
                        hasConnection = true
                        append("Connection: close\r\n")
                        continue
                    }
                    append(h).append("\r\n")
                }
                if (!hasConnection) {
                    append("Connection: close\r\n")
                }
                if (usingUpstreamHttpProxy && activeProxy!!.hasAuth && !hasProxyAuth) {
                    val rawCreds = "${activeProxy.username}:${activeProxy.password}".toByteArray(Charsets.UTF_8)
                    val encoded = Base64.getEncoder().encodeToString(rawCreds)
                    append("Proxy-Authorization: Basic $encoded\r\n")
                }
                append("\r\n")
            }

            out.write(rewrittenRequest.toByteArray(Charsets.ISO_8859_1))
            out.flush()

            // Forward request body (Content-Length / chunked) and stream full response back cleanly.
            runCatching { client.soTimeout = 0 }
            runCatching { remote.soTimeout = 0 }

            val contentLength = headers.firstOrNull { it.startsWith("Content-Length:", ignoreCase = true) }
                ?.substringAfter(':')
                ?.trim()
                ?.toLongOrNull() ?: 0L
            val isChunked = headers.any {
                it.startsWith("Transfer-Encoding:", ignoreCase = true) &&
                    it.contains("chunked", ignoreCase = true)
            }
            if (isChunked) {
                relayChunkedBody(clientIn, out)
            } else if (contentLength > 0L) {
                relayFixedBytes(clientIn, out, contentLength)
            }
            runCatching { out.flush() }
            copyStream(remote.getInputStream(), clientOut)
        }
    }

    private fun isSocketConnectedToProxy(socket: Socket, proxy: ProxyServer): Boolean {
        val remotePort = socket.port
        if (remotePort != proxy.port) return false
        val proxyHostNorm = ProxyManager.normalizeChallengeHost(proxy.host)
        val socketHostNorm = ProxyManager.normalizeChallengeHost(socket.inetAddress?.hostName)
        val socketIpNorm = ProxyManager.normalizeChallengeHost(socket.inetAddress?.hostAddress)
        return socketHostNorm == proxyHostNorm ||
            socketIpNorm == proxyHostNorm ||
            ProxyManager.isCachedProxyIp(proxyHostNorm, socketIpNorm)
    }

    private fun openHttpProxyRawSocket(
        proxy: ProxyServer,
        directFallback: Boolean,
        targetHost: String,
        targetPort: Int
    ): Socket {
        return try {
            connectToProxySocket(proxy)
        } catch (err: IOException) {
            if (directFallback) {
                openDirectWithDns(targetHost, targetPort)
            } else {
                throw err
            }
        }
    }

    /**
     * Opens a TCP socket to [targetHost]:[targetPort] according to active Proxy & DNS settings.
     */
    internal fun openUpstreamConnection(
        targetHost: String,
        targetPort: Int,
        sendHttpConnectHandshake: Boolean
    ): Socket {
        val settings = ProxyManager.currentSettings()
        val activeProxy = if (ProxyManager.shouldProxyApply(settings)) settings.activeServer else null
        val bypassPatterns = if (activeProxy != null) {
            (ProxyValidator.parseBypassList(settings.globalBypassRules) +
                ProxyValidator.parseBypassList(activeProxy.bypassRules))
        } else {
            emptyList()
        }
        val shouldBypass = activeProxy == null ||
            !activeProxy.type.requiresEndpoint ||
            ProxyManager.shouldBypassHost(targetHost, bypassPatterns, targetPort)

        if (shouldBypass) {
            return openDirectWithDns(targetHost, targetPort)
        }

        val proxy = activeProxy!!
        return try {
            when (proxy.type) {
                ProxyType.HTTP, ProxyType.HTTPS -> {
                    val sock = connectToProxySocket(proxy)
                    if (sendHttpConnectHandshake) {
                        performHttpConnectHandshake(sock, proxy, targetHost, targetPort)
                    }
                    sock
                }
                ProxyType.SOCKS4 -> {
                    val resolvedIp = resolveIpv4ForSocks4(targetHost)
                    val sock = connectToProxySocket(proxy)
                    performSocks4Handshake(sock, proxy, targetHost, targetPort, resolvedIp, use4a = false)
                    sock
                }
                ProxyType.SOCKS4A -> {
                    val sock = connectToProxySocket(proxy)
                    performSocks4Handshake(sock, proxy, targetHost, targetPort, ipv4 = null, use4a = true)
                    sock
                }
                ProxyType.SOCKS5 -> {
                    val resolvedAddr = resolveAddressForSocks5(targetHost)
                    val sock = connectToProxySocket(proxy)
                    performSocks5Handshake(sock, proxy, targetHost, targetPort, resolvedAddr, remoteDns = false)
                    sock
                }
                ProxyType.SOCKS5H -> {
                    val sock = connectToProxySocket(proxy)
                    performSocks5Handshake(sock, proxy, targetHost, targetPort, resolvedAddr = null, remoteDns = true)
                    sock
                }
                ProxyType.DIRECT -> openDirectWithDns(targetHost, targetPort)
            }
        } catch (blocked: BlockedDomainException) {
            throw blocked
        } catch (err: Exception) {
            if (settings.directFallback) {
                BrowsonLog.d(TAG) { "Proxy ${proxy.name} failed for $targetHost:$targetPort, falling back direct: ${err.message}" }
                openDirectWithDns(targetHost, targetPort)
            } else {
                throw err
            }
        }
    }

    private fun connectToProxySocket(proxy: ProxyServer): Socket {
        val proxyHostClean = ProxyManager.normalizeChallengeHost(proxy.host)
        val proxyAddrs = resolveProxyEndpointAddresses(proxyHostClean)
        var lastError: Exception? = null
        for (addr in proxyAddrs) {
            var raw: Socket? = null
            try {
                raw = Socket()
                raw.tcpNoDelay = true
                raw.connect(InetSocketAddress(addr, proxy.port), CONNECT_TIMEOUT_MS)
                raw.soTimeout = HANDSHAKE_TIMEOUT_MS
                addr.hostAddress?.lowercase(Locale.US)?.let { ip ->
                    ProxyManager.cacheProxyIp(proxyHostClean, ip)
                }
                return if (proxy.type == ProxyType.HTTPS) {
                    val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
                    val ssl = sslFactory.createSocket(raw, proxy.host, proxy.port, true) as SSLSocket
                    runCatching {
                        val params: SSLParameters = ssl.sslParameters
                        params.endpointIdentificationAlgorithm = "HTTPS"
                        ssl.sslParameters = params
                    }
                    ssl.soTimeout = HANDSHAKE_TIMEOUT_MS
                    ssl.startHandshake()
                    ssl
                } else {
                    raw
                }
            } catch (e: Exception) {
                lastError = e
                runCatching { raw?.close() }
            }
        }
        throw lastError ?: UnknownHostException("Unable to reach proxy ${proxy.host}:${proxy.port}")
    }

    private fun resolveProxyEndpointAddresses(proxyHostClean: String): List<InetAddress> {
        val literal = runCatching {
            val bare = proxyHostClean.removePrefix("[").removeSuffix("]")
            if (WebViewDnsResolver.isIpLiteralHost(bare)) listOf(InetAddress.getByName(bare)) else emptyList()
        }.getOrDefault(emptyList())
        if (literal.isNotEmpty()) return literal
        val systemAddrs = runCatching { InetAddress.getAllByName(proxyHostClean).toList() }.getOrDefault(emptyList())
        if (systemAddrs.isNotEmpty()) return systemAddrs
        val dnsCfg = WebViewDnsResolver.currentActiveConfig()
        val dohRes = runCatching {
            WebViewDnsResolver.resolveHost(proxyHostClean, dnsCfg.effectiveProvider, dnsCfg.effectiveCustomDns)
        }.getOrNull()
        val dohAddrs = dohRes?.ips?.mapNotNull { runCatching { InetAddress.getByName(it) }.getOrNull() }.orEmpty()
        if (dohAddrs.isNotEmpty()) return dohAddrs
        throw UnknownHostException("Unable to resolve proxy host $proxyHostClean")
    }

    private fun openDirectWithDns(targetHost: String, targetPort: Int): Socket {
        val addresses = resolveTargetAddresses(targetHost)
        var lastError: Exception? = null
        for (addr in addresses) {
            val sock = Socket()
            try {
                sock.tcpNoDelay = true
                sock.connect(InetSocketAddress(addr, targetPort), CONNECT_TIMEOUT_MS)
                sock.soTimeout = HANDSHAKE_TIMEOUT_MS
                return sock
            } catch (e: Exception) {
                lastError = e
                runCatching { sock.close() }
            }
        }
        throw lastError ?: UnknownHostException("Unable to connect to $targetHost:$targetPort")
    }

    private fun resolveTargetAddresses(targetHost: String): List<InetAddress> {
        val clean = ProxyManager.normalizeChallengeHost(targetHost)
        if (WebViewDnsResolver.isIpLiteralHost(clean)) {
            return listOf(InetAddress.getByName(clean))
        }
        val dnsCfg = WebViewDnsResolver.currentActiveConfig()
        if (!dnsCfg.enabled || clean == "localhost" || clean.endsWith(".localhost") || clean.endsWith(".local")) {
            return InetAddress.getAllByName(clean).toList()
        }
        val result = WebViewDnsResolver.resolveHost(clean, dnsCfg.effectiveProvider, dnsCfg.effectiveCustomDns)
        if (result.isBlocked) {
            val label = dnsCfg.effectiveCustomDns?.name ?: dnsCfg.effectiveProvider.label
            throw BlockedDomainException("Blocked by DNS ($label): $clean")
        }
        if (result.ips.isNotEmpty()) {
            val addrs = result.ips.mapNotNull { ip -> runCatching { InetAddress.getByName(ip) }.getOrNull() }
            if (addrs.isNotEmpty()) {
                dnsResolvedCount.incrementAndGet()
                return addrs
            }
        }
        // Only fall back to OS DNS on transport errors (never when explicitly blocked or authoritative NXDOMAIN).
        if (result.rcode == 3 || result.rcode == 5) {
            throw UnknownHostException("Domain not found: $clean")
        }
        return InetAddress.getAllByName(clean).toList()
    }

    private fun resolveIpv4ForSocks4(targetHost: String): ByteArray {
        val addrs = resolveTargetAddresses(targetHost)
        val v4 = addrs.firstOrNull { it is Inet4Address }?.address
        return v4 ?: throw UnknownHostException("No IPv4 address for $targetHost (try SOCKS4a)")
    }

    private fun resolveAddressForSocks5(targetHost: String): InetAddress {
        val addrs = resolveTargetAddresses(targetHost)
        return addrs.firstOrNull { it is Inet4Address }
            ?: addrs.firstOrNull { it is Inet6Address }
            ?: throw UnknownHostException("Unable to resolve $targetHost")
    }

    private fun performHttpConnectHandshake(
        sock: Socket,
        proxy: ProxyServer,
        targetHost: String,
        targetPort: Int
    ) {
        val formattedHost = if (targetHost.contains(':')) "[$targetHost]" else targetHost
        val out = sock.getOutputStream()
        val req = buildString {
            append("CONNECT $formattedHost:$targetPort HTTP/1.1\r\n")
            append("Host: $formattedHost:$targetPort\r\n")
            if (proxy.hasAuth) {
                val rawCreds = "${proxy.username}:${proxy.password}".toByteArray(Charsets.UTF_8)
                val encoded = Base64.getEncoder().encodeToString(rawCreds)
                append("Proxy-Authorization: Basic $encoded\r\n")
            }
            append("Proxy-Connection: keep-alive\r\n\r\n")
        }
        out.write(req.toByteArray(Charsets.US_ASCII))
        out.flush()

        val respHeaderBytes = readHttpHeaderBlock(sock.getInputStream())
            ?: throw IOException("Empty reply from proxy ${proxy.name}")
        val statusLine = String(respHeaderBytes, Charsets.ISO_8859_1).lineSequence().firstOrNull().orEmpty()
        val code = statusLine.split(' ').getOrNull(1)?.toIntOrNull() ?: 0
        if (code !in 200..299) {
            runCatching { sock.close() }
            if (code == 407) {
                throw IOException("Proxy auth rejected (407) by ${proxy.name}")
            }
            throw IOException("Proxy ${proxy.name} rejected CONNECT with HTTP $code")
        }
    }

    private fun performSocks4Handshake(
        sock: Socket,
        proxy: ProxyServer,
        targetHost: String,
        targetPort: Int,
        ipv4: ByteArray?,
        use4a: Boolean
    ) {
        val out = sock.getOutputStream()
        val input = sock.getInputStream()
        out.write(0x04) // VER
        out.write(0x01) // CMD CONNECT
        out.write((targetPort ushr 8) and 0xFF)
        out.write(targetPort and 0xFF)
        out.write(if (use4a) byteArrayOf(0, 0, 0, 1) else ipv4!!)
        out.write(proxy.username.toByteArray(Charsets.UTF_8))
        out.write(0x00)
        if (use4a) {
            out.write(targetHost.toByteArray(Charsets.US_ASCII))
            out.write(0x00)
        }
        out.flush()

        val resp = ByteArray(8)
        if (readFully(input, resp, 8) < 2 || resp[1].toInt() and 0xFF != 0x5A) {
            val code = if (resp.size >= 2) resp[1].toInt() and 0xFF else -1
            runCatching { sock.close() }
            throw IOException("SOCKS4${if (use4a) "a" else ""} connect rejected (0x${code.toString(16)})")
        }
    }

    private fun performSocks5Handshake(
        sock: Socket,
        proxy: ProxyServer,
        targetHost: String,
        targetPort: Int,
        resolvedAddr: InetAddress?,
        remoteDns: Boolean
    ) {
        val out = sock.getOutputStream()
        val input = sock.getInputStream()

        // Greeting: offer no-auth + username/password when credentials exist
        if (proxy.hasAuth) {
            out.write(byteArrayOf(0x05, 0x02, 0x00, 0x02))
        } else {
            out.write(byteArrayOf(0x05, 0x01, 0x00))
        }
        out.flush()

        val methodResp = ByteArray(2)
        if (readFully(input, methodResp, 2) < 2 || methodResp[0] != 0x05.toByte()) {
            runCatching { sock.close() }
            throw IOException("Invalid SOCKS5 greeting from ${proxy.name}")
        }
        val chosen = methodResp[1].toInt() and 0xFF
        if (chosen == 0xFF) {
            runCatching { sock.close() }
            throw IOException("SOCKS5 proxy ${proxy.name} rejected auth methods")
        }
        if (chosen == 0x02) {
            val userBytes = proxy.username.toByteArray(Charsets.UTF_8)
            val passBytes = proxy.password.toByteArray(Charsets.UTF_8)
            if (userBytes.size > 255 || passBytes.size > 255) {
                runCatching { sock.close() }
                throw IOException("SOCKS5 credentials exceed 255 bytes")
            }
            out.write(0x01)
            out.write(userBytes.size)
            out.write(userBytes)
            out.write(passBytes.size)
            out.write(passBytes)
            out.flush()

            val authResp = ByteArray(2)
            if (readFully(input, authResp, 2) < 2 || authResp[1] != 0x00.toByte()) {
                runCatching { sock.close() }
                throw IOException("SOCKS5 authentication failed on ${proxy.name}")
            }
        }

        // CONNECT request
        out.write(0x05)
        out.write(0x01)
        out.write(0x00)
        if (remoteDns || resolvedAddr == null) {
            val bare = targetHost.removePrefix("[").removeSuffix("]")
            val hostBytes = bare.toByteArray(Charsets.US_ASCII)
            if (hostBytes.size > 255) {
                runCatching { sock.close() }
                throw IOException("Hostname too long for SOCKS5")
            }
            out.write(0x03) // DOMAINNAME
            out.write(hostBytes.size)
            out.write(hostBytes)
        } else if (resolvedAddr is Inet4Address) {
            out.write(0x01) // IPv4
            out.write(resolvedAddr.address)
        } else {
            out.write(0x04) // IPv6
            out.write(resolvedAddr.address)
        }
        out.write((targetPort ushr 8) and 0xFF)
        out.write(targetPort and 0xFF)
        out.flush()

        val head = ByteArray(4)
        if (readFully(input, head, 4) < 4 || head[0] != 0x05.toByte()) {
            runCatching { sock.close() }
            throw IOException("Invalid SOCKS5 CONNECT reply from ${proxy.name}")
        }
        val rep = head[1].toInt() and 0xFF
        if (rep != 0x00) {
            runCatching { sock.close() }
            throw IOException("SOCKS5 CONNECT failed (code $rep) on ${proxy.name}")
        }
        // Drain BND.ADDR + BND.PORT
        when (head[3].toInt() and 0xFF) {
            0x01 -> readFully(input, ByteArray(6), 6)
            0x04 -> readFully(input, ByteArray(18), 18)
            0x03 -> {
                val len = ByteArray(1)
                if (readFully(input, len, 1) == 1) {
                    val skip = (len[0].toInt() and 0xFF) + 2
                    readFully(input, ByteArray(skip), skip)
                }
            }
        }
    }

    private fun isSelfLoopTarget(host: String, port: Int): Boolean {
        val local = listenPort
        if (local <= 0 || port != local) return false
        val clean = ProxyManager.normalizeChallengeHost(host)
        return clean == "127.0.0.1" || clean == "localhost" || clean == "::1" || clean == "0.0.0.0"
    }

    internal fun parseAuthority(raw: String, defaultPort: Int): Pair<String, Int>? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("[")) {
            val close = trimmed.indexOf(']')
            if (close <= 1) return null
            val host = trimmed.substring(1, close)
            val rest = trimmed.substring(close + 1)
            val port = if (rest.startsWith(":")) {
                rest.drop(1).toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            } else {
                defaultPort
            }
            return host to port
        }
        val colonCount = trimmed.count { it == ':' }
        return if (colonCount == 1) {
            val host = trimmed.substringBefore(':').trim()
            val port = trimmed.substringAfter(':').trim().toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            if (host.isEmpty()) null else host to port
        } else {
            trimmed to defaultPort
        }
    }

    private fun readHttpHeaderBlock(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(512)
        var state = 0
        while (out.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) return null
            out.write(b)
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray()
                b == '\r'.code -> 1
                else -> 0
            }
        }
        return null
    }

    private fun relayDuplex(
        clientIn: InputStream,
        clientOut: OutputStream,
        remoteIn: InputStream,
        remoteOut: OutputStream
    ) {
        val future = runCatching {
            workerExecutor.submit {
                try {
                    copyStream(clientIn, remoteOut)
                } finally {
                    runCatching { remoteOut.flush() }
                }
            }
        }.getOrNull()
        try {
            copyStream(remoteIn, clientOut)
        } finally {
            runCatching { clientOut.flush() }
            runCatching { future?.cancel(true) }
        }
    }

    private fun copyStream(src: InputStream, dst: OutputStream) {
        val buf = ByteArray(RELAY_BUFFER_BYTES)
        try {
            while (true) {
                val n = src.read(buf)
                if (n <= 0) break
                dst.write(buf, 0, n)
                dst.flush()
            }
        } catch (_: IOException) {
            // Normal socket close / reset during duplex teardown
        }
    }

    private fun relayFixedBytes(src: InputStream, dst: OutputStream, totalBytes: Long) {
        var remaining = totalBytes
        val buf = ByteArray(RELAY_BUFFER_BYTES)
        while (remaining > 0L) {
            val toRead = minOf(remaining, buf.size.toLong()).toInt()
            val n = src.read(buf, 0, toRead)
            if (n <= 0) break
            dst.write(buf, 0, n)
            remaining -= n
        }
    }

    private fun relayChunkedBody(src: InputStream, dst: OutputStream) {
        val lineBuf = ByteArrayOutputStream(64)
        while (true) {
            lineBuf.reset()
            var prev = -1
            while (true) {
                val b = src.read()
                if (b == -1) return
                lineBuf.write(b)
                if (prev == '\r'.code && b == '\n'.code) break
                prev = b
            }
            val sizeLine = String(lineBuf.toByteArray(), Charsets.US_ASCII)
            dst.write(lineBuf.toByteArray())
            val chunkSize = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: return
            if (chunkSize <= 0) {
                // Forward trailing CRLF / optional trailers until blank line
                while (true) {
                    lineBuf.reset()
                    var p = -1
                    while (true) {
                        val b = src.read()
                        if (b == -1) return
                        lineBuf.write(b)
                        if (p == '\r'.code && b == '\n'.code) break
                        p = b
                    }
                    val trailer = lineBuf.toByteArray()
                    dst.write(trailer)
                    if (trailer.size <= 2) return
                }
            }
            relayFixedBytes(src, dst, chunkSize.toLong() + 2L) // chunk payload + CRLF
        }
    }

    private fun readFully(input: InputStream, buffer: ByteArray, length: Int): Int {
        var total = 0
        while (total < length) {
            val n = input.read(buffer, total, length - total)
            if (n <= 0) break
            total += n
        }
        return total
    }

    private fun writeSimpleHttpError(out: OutputStream, code: Int, reason: String, body: String) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: text/plain; charset=utf-8\r\n" +
            "Content-Length: ${bodyBytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bodyBytes)
        out.flush()
    }

    private class BlockedDomainException(message: String) : IOException(message)
}
