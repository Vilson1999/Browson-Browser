package com.example.dns

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.Dns
import okhttp3.Headers.Companion.toHeaders
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.IDN
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URLConnection
import java.net.UnknownHostException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class DnsBlockedException(val hostname: String, message: String) : UnknownHostException(message)

data class DnsWireResult(
    val rcode: Int,
    val isTruncated: Boolean,
    val addresses: List<InetAddress>,
    val minTtlSeconds: Int,
    val isBlockedSinkhole: Boolean
) {
    val isNxDomain: Boolean
        get() = rcode == 3
}

private data class CachedDnsEntry(
    val addresses: List<InetAddress>,
    val isBlocked: Boolean,
    val expiresAtMs: Long
)

object DnsWireCodec {
    const val TYPE_A = 1
    const val TYPE_AAAA = 28
    private const val CLASS_IN = 1

    fun buildQuery(hostname: String, recordType: Int = TYPE_A, queryId: Int = 1): ByteArray {
        val asciiHost = IDN.toASCII(hostname.trim().trimEnd('.'))
        if (asciiHost.isBlank()) throw IllegalArgumentException("Empty hostname")
        val labels = asciiHost.split('.')
        val out = ArrayList<Byte>(64)

        // 12-byte DNS Header
        out.add(((queryId ushr 8) and 0xFF).toByte())
        out.add((queryId and 0xFF).toByte())
        out.add(0x01) // Flags high: standard query, RD=1
        out.add(0x00) // Flags low
        out.add(0x00) // QDCOUNT high
        out.add(0x01) // QDCOUNT low = 1
        out.add(0x00); out.add(0x00) // ANCOUNT
        out.add(0x00); out.add(0x00) // NSCOUNT
        out.add(0x00); out.add(0x00) // ARCOUNT

        for (label in labels) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            if (bytes.isEmpty() || bytes.size > 63) {
                throw IllegalArgumentException("Invalid DNS label: $label")
            }
            out.add(bytes.size.toByte())
            for (b in bytes) out.add(b)
        }
        out.add(0x00) // Root label

        // QTYPE & QCLASS
        out.add(((recordType ushr 8) and 0xFF).toByte())
        out.add((recordType and 0xFF).toByte())
        out.add(((CLASS_IN ushr 8) and 0xFF).toByte())
        out.add((CLASS_IN and 0xFF).toByte())

        return out.toByteArray()
    }

    fun parseResponse(data: ByteArray): DnsWireResult {
        if (data.size < 12) throw IOException("DNS response too short (${data.size} bytes)")

        val flags = u16(data, 2)
        val isTruncated = (flags and 0x0200) != 0
        val rcode = flags and 0x0F
        val qdCount = u16(data, 4)
        val anCount = u16(data, 6)

        var offset = 12
        for (i in 0 until qdCount) {
            offset = skipName(data, offset)
            if (offset + 4 > data.size) throw IOException("Truncated DNS question")
            offset += 4
        }

        val addresses = mutableListOf<InetAddress>()
        var minTtl = 300
        var hasSinkhole = false

        for (i in 0 until anCount) {
            if (offset >= data.size) break
            offset = skipName(data, offset)
            if (offset + 10 > data.size) break

            val rrType = u16(data, offset)
            val ttl = u32(data, offset + 4)
            val rdLength = u16(data, offset + 8)
            offset += 10

            if (offset + rdLength > data.size) break

            if ((rrType == TYPE_A && rdLength == 4) || (rrType == TYPE_AAAA && rdLength == 16)) {
                val addrBytes = data.copyOfRange(offset, offset + rdLength)
                val addr = InetAddress.getByAddress(addrBytes)
                if (addr.isAnyLocalAddress) {
                    hasSinkhole = true
                } else {
                    addresses.add(addr)
                    if (ttl in 1 until minTtl) {
                        minTtl = ttl
                    }
                }
            }
            offset += rdLength
        }

        val blocked = rcode == 3 || (hasSinkhole && addresses.isEmpty())
        return DnsWireResult(
            rcode = rcode,
            isTruncated = isTruncated,
            addresses = addresses,
            minTtlSeconds = minTtl.coerceIn(30, 3600),
            isBlockedSinkhole = blocked
        )
    }

    private fun skipName(data: ByteArray, startOffset: Int): Int {
        var offset = startOffset
        var jumps = 0
        while (offset < data.size) {
            val len = data[offset].toInt() and 0xFF
            if (len == 0) return offset + 1
            if ((len and 0xC0) == 0xC0) {
                if (offset + 1 >= data.size) throw IOException("Truncated DNS name pointer")
                return offset + 2
            }
            offset += 1 + len
            jumps++
            if (jumps > 128) throw IOException("DNS name loop")
        }
        throw IOException("Malformed DNS name")
    }

    private fun u16(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
    }

    private fun u32(data: ByteArray, offset: Int): Int {
        return ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
    }
}

object BrowserDnsEngine {
    private const val TAG = "BrowserDnsEngine"
    private const val PREFS_NAME = "browson_dns_prefs"
    private const val KEY_PROVIDER = "dns_provider"
    private const val KEY_CUSTOM_SERVERS = "custom_dns_servers_json"
    private const val KEY_ACTIVE_CUSTOM_ID = "active_custom_dns_id"

    const val GOOGLE_DOH_URL = "https://dns.google/dns-query"
    const val CLOUDFLARE_DOH_URL = "https://cloudflare-dns.com/dns-query"

    private val DNS_MESSAGE_MEDIA_TYPE = "application/dns-message".toMediaType()
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )
    private val IPV6_CHARS_REGEX = Regex("^[0-9a-fA-F:]+$")
    private val HOSTNAME_CHARS_REGEX = Regex("^[a-zA-Z0-9.-]+$")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val queryIdSeq = AtomicInteger(1)
    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(DnsSettingsState())
    val state: StateFlow<DnsSettingsState> = _state.asStateFlow()

    // Bootstrap DNS for DoH servers themselves so DoH lookups never recurse or leak to ISP DNS for Google/Cloudflare
    private val bootstrapDns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return when {
                hostname.equals("dns.google", ignoreCase = true) -> listOf(
                    InetAddress.getByAddress(byteArrayOf(8, 8, 8, 8)),
                    InetAddress.getByAddress(byteArrayOf(8, 8, 4, 4))
                )
                hostname.equals("cloudflare-dns.com", ignoreCase = true) -> listOf(
                    InetAddress.getByAddress(byteArrayOf(1, 1, 1, 1)),
                    InetAddress.getByAddress(byteArrayOf(1, 0, 0, 1))
                )
                else -> Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    private val dohHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(bootstrapDns)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    // Active OkHttp DNS implementation used by WebView request interceptor
    val okHttpDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            return resolveHostname(hostname)
        }
    }

    private val webViewHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(okHttpDns)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private val subresourceHttpClient: OkHttpClient by lazy {
        webViewHttpClient.newBuilder()
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun init(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        val p = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p

        val savedProvider = p.getString(KEY_PROVIDER, DnsProviderType.SYSTEM.name)
            ?.let { runCatching { DnsProviderType.valueOf(it) }.getOrNull() }
            ?: DnsProviderType.SYSTEM

        val savedServers = deserializeCustomServers(p.getString(KEY_CUSTOM_SERVERS, null))
        val savedCustomId = p.getString(KEY_ACTIVE_CUSTOM_ID, null)
            ?.takeIf { id -> savedServers.any { it.id == id } }
            ?: savedServers.firstOrNull()?.id

        _state.update {
            it.copy(
                selectedProvider = savedProvider,
                customServers = savedServers,
                activeCustomServerId = savedCustomId
            )
        }
    }

    fun selectProvider(provider: DnsProviderType) {
        prefs?.edit()?.putString(KEY_PROVIDER, provider.name)?.apply()
        clearCaches()
        _state.update {
            it.copy(
                selectedProvider = provider,
                lastTestStatus = null
            )
        }
    }

    fun parseCustomDnsEndpoint(rawInput: String): Result<Pair<String, CustomDnsProtocol>> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter a DoH URL or DNS IP address"))
        }
        if (trimmed.any { it.isWhitespace() }) {
            return Result.failure(IllegalArgumentException("DNS address cannot contain spaces"))
        }

        val lower = trimmed.lowercase()
        if (lower.startsWith("http://")) {
            return Result.failure(IllegalArgumentException("DNS-over-HTTPS URL must start with https://"))
        }

        if (lower.startsWith("https://")) {
            val parsed = trimmed.toHttpUrlOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid HTTPS DoH URL"))
            if (parsed.host.isBlank()) {
                return Result.failure(IllegalArgumentException("Invalid DoH hostname"))
            }
            return Result.success(parsed.toString() to CustomDnsProtocol.DOH)
        }

        // Raw IPv4 literal
        if (IPV4_REGEX.matches(trimmed)) {
            return Result.success(trimmed to CustomDnsProtocol.PLAIN_IP)
        }

        // Raw IPv6 literal (e.g. 2606:4700:4700::1111 or [2606:4700:4700::1111])
        val unbracketed = trimmed.removePrefix("[").removeSuffix("]")
        if (unbracketed.contains(":") && IPV6_CHARS_REGEX.matches(unbracketed)) {
            val validIp6 = runCatching { InetAddress.getByName(unbracketed) }.isSuccess
            if (validIp6) {
                return Result.success(unbracketed to CustomDnsProtocol.PLAIN_IP)
            }
            return Result.failure(IllegalArgumentException("Invalid IPv6 DNS address"))
        }

        // Domain or domain/path without scheme -> normalize to https://.../dns-query
        val hostPart = trimmed.substringBefore("/")
        if (hostPart.contains(".") && HOSTNAME_CHARS_REGEX.matches(hostPart) && !hostPart.startsWith(".") && !hostPart.endsWith(".")) {
            val normalizedUrl = if (trimmed.contains("/")) {
                "https://$trimmed"
            } else {
                "https://$trimmed/dns-query"
            }
            val parsed = normalizedUrl.toHttpUrlOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid DoH endpoint"))
            return Result.success(parsed.toString() to CustomDnsProtocol.DOH)
        }

        return Result.failure(
            IllegalArgumentException("Enter an https:// DoH URL (e.g. https://dns.quad9.net/dns-query) or IP (e.g. 9.9.9.9)")
        )
    }

    fun addCustomDnsServer(name: String, rawEndpoint: String, selectImmediately: Boolean = true): Result<CustomDnsServer> {
        val parsed = parseCustomDnsEndpoint(rawEndpoint).getOrElse { return Result.failure(it) }
        val (normalizedEndpoint, protocol) = parsed
        val cleanName = name.trim().ifBlank {
            if (protocol == CustomDnsProtocol.DOH) {
                normalizedEndpoint.toHttpUrlOrNull()?.host ?: "Custom DoH"
            } else {
                "Custom DNS ($normalizedEndpoint)"
            }
        }

        val server = CustomDnsServer(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            endpoint = normalizedEndpoint,
            protocol = protocol
        )

        val updatedList = _state.value.customServers + server
        persistCustomServers(updatedList, if (selectImmediately) server.id else _state.value.activeCustomServerId)
        if (selectImmediately) {
            prefs?.edit()?.putString(KEY_PROVIDER, DnsProviderType.CUSTOM.name)?.apply()
        }
        clearCaches()

        _state.update {
            it.copy(
                customServers = updatedList,
                activeCustomServerId = if (selectImmediately) server.id else it.activeCustomServerId,
                selectedProvider = if (selectImmediately) DnsProviderType.CUSTOM else it.selectedProvider,
                lastTestStatus = null
            )
        }
        return Result.success(server)
    }

    fun selectCustomDnsServer(serverId: String) {
        val exists = _state.value.customServers.any { it.id == serverId }
        if (!exists) return
        prefs?.edit()
            ?.putString(KEY_ACTIVE_CUSTOM_ID, serverId)
            ?.putString(KEY_PROVIDER, DnsProviderType.CUSTOM.name)
            ?.apply()
        clearCaches()
        _state.update {
            it.copy(
                activeCustomServerId = serverId,
                selectedProvider = DnsProviderType.CUSTOM,
                lastTestStatus = null
            )
        }
    }

    fun removeCustomDnsServer(serverId: String) {
        val current = _state.value
        val updated = current.customServers.filterNot { it.id == serverId }
        val nextActiveId = if (current.activeCustomServerId == serverId) {
            updated.firstOrNull()?.id
        } else {
            current.activeCustomServerId
        }
        val nextProvider = if (current.selectedProvider == DnsProviderType.CUSTOM && nextActiveId == null) {
            DnsProviderType.SYSTEM
        } else {
            current.selectedProvider
        }

        persistCustomServers(updated, nextActiveId)
        prefs?.edit()?.putString(KEY_PROVIDER, nextProvider.name)?.apply()
        clearCaches()
        _state.update {
            it.copy(
                customServers = updated,
                activeCustomServerId = nextActiveId,
                selectedProvider = nextProvider,
                lastTestStatus = null
            )
        }
    }

    fun testActiveDns(testHost: String = "example.com") {
        _state.update { it.copy(isTesting = true, lastTestStatus = "Testing $testHost...") }
        scope.launch {
            val startMs = System.currentTimeMillis()
            val current = _state.value
            val result = runCatching {
                when (current.selectedProvider) {
                    DnsProviderType.SYSTEM -> Dns.SYSTEM.lookup(testHost)
                    DnsProviderType.GOOGLE -> queryDoh(GOOGLE_DOH_URL, testHost)
                    DnsProviderType.CLOUDFLARE -> queryDoh(CLOUDFLARE_DOH_URL, testHost)
                    DnsProviderType.CUSTOM -> {
                        val srv = current.activeCustomServer
                            ?: throw IllegalStateException("No custom DNS server selected")
                        when (srv.protocol) {
                            CustomDnsProtocol.DOH -> queryDoh(srv.endpoint, testHost)
                            CustomDnsProtocol.PLAIN_IP -> queryPlainDnsServer(srv.endpoint, testHost)
                        }
                    }
                }
            }
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val statusMsg = result.fold(
                onSuccess = { addrs ->
                    val firstIp = addrs.firstOrNull()?.hostAddress ?: "OK"
                    "Verified (${elapsed}ms) • $testHost → $firstIp"
                },
                onFailure = { err ->
                    "DNS test failed: ${err.message ?: "Unreachable"}"
                }
            )
            _state.update { it.copy(isTesting = false, lastTestStatus = statusMsg) }
        }
    }

    fun clearCaches() {
        dnsCache.clear()
        runCatching { webViewHttpClient.connectionPool.evictAll() }
    }

    /**
     * Resolves a hostname using the configured DNS provider (Google DoH, Cloudflare DoH,
     * Custom DoH/IP, or System fallback).
     */
    fun resolveHostname(hostname: String): List<InetAddress> {
        val cleanHost = hostname.trim().lowercase()
        if (cleanHost.isEmpty()) throw UnknownHostException("Empty host")

        // Numeric IP literals don't need DNS resolution
        if (IPV4_REGEX.matches(cleanHost) || (cleanHost.contains(":") && IPV6_CHARS_REGEX.matches(cleanHost))) {
            return listOf(InetAddress.getByName(cleanHost))
        }
        if (cleanHost == "localhost") {
            return listOf(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        }

        val current = _state.value
        if (!current.isCustomDnsActiveInWebView) {
            return Dns.SYSTEM.lookup(cleanHost)
        }

        val cacheKey = "${current.selectedProvider.name}:${current.activeCustomServerId.orEmpty()}:$cleanHost"
        val now = System.currentTimeMillis()
        dnsCache[cacheKey]?.let { cached ->
            if (cached.expiresAtMs > now) {
                if (cached.isBlocked) {
                    throw DnsBlockedException(cleanHost, "Blocked by DNS ($cleanHost)")
                }
                return cached.addresses
            } else {
                dnsCache.remove(cacheKey)
            }
        }

        val resolved = try {
            when (current.selectedProvider) {
                DnsProviderType.SYSTEM -> Dns.SYSTEM.lookup(cleanHost)
                DnsProviderType.GOOGLE -> queryDohWithCache(cacheKey, GOOGLE_DOH_URL, cleanHost)
                DnsProviderType.CLOUDFLARE -> queryDohWithCache(cacheKey, CLOUDFLARE_DOH_URL, cleanHost)
                DnsProviderType.CUSTOM -> {
                    val custom = current.activeCustomServer
                    if (custom == null) {
                        Dns.SYSTEM.lookup(cleanHost)
                    } else {
                        when (custom.protocol) {
                            CustomDnsProtocol.DOH -> queryDohWithCache(cacheKey, custom.endpoint, cleanHost)
                            CustomDnsProtocol.PLAIN_IP -> queryPlainWithCache(cacheKey, custom.endpoint, cleanHost)
                        }
                    }
                }
            }
        } catch (blocked: DnsBlockedException) {
            _state.update { it.copy(dnsBlockedCount = it.dnsBlockedCount + 1) }
            throw blocked
        } catch (e: Exception) {
            Log.w(TAG, "Custom DNS lookup failed for $cleanHost, falling back to system DNS: ${e.message}")
            Dns.SYSTEM.lookup(cleanHost)
        }

        _state.update {
            it.copy(
                dnsQueriesResolved = it.dnsQueriesResolved + 1,
                lastResolvedHost = cleanHost
            )
        }
        return resolved
    }

    /**
     * Intercepts WebView HTTP/HTTPS GET & HEAD requests when a custom/built-in DNS provider
     * is selected so all WebView traffic resolves through the selected DNS.
     * Returns null when System Default DNS is selected or for non-interceptable requests (e.g. POST with body).
     */
    fun interceptWebRequest(
        request: WebResourceRequest,
        isPrivateSession: Boolean,
        acceptCookies: Boolean,
        onMainFrameRedirect: ((String) -> Unit)? = null
    ): WebResourceResponse? {
        if (!_state.value.isCustomDnsActiveInWebView) return null

        val uri = request.url ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null

        val method = request.method?.uppercase() ?: "GET"
        // WebResourceRequest does not expose request bodies for POST/PUT/PATCH
        if (method != "GET" && method != "HEAD") return null

        val headersMap = request.requestHeaders ?: emptyMap()
        if (headersMap.entries.any {
                it.key.equals("Upgrade", ignoreCase = true) && it.value.equals("websocket", ignoreCase = true)
            }
        ) {
            return null
        }

        val urlString = uri.toString()
        val reqBuilder = Request.Builder().url(urlString)
        if (method == "HEAD") reqBuilder.head() else reqBuilder.get()

        headersMap.forEach { (key, value) ->
            if (!key.equals("Host", ignoreCase = true) &&
                !key.equals("Accept-Encoding", ignoreCase = true) &&
                !key.equals("Content-Length", ignoreCase = true) &&
                !key.equals("Connection", ignoreCase = true)
            ) {
                reqBuilder.header(key, value)
            }
        }

        if (acceptCookies && !isPrivateSession) {
            val cookie = runCatching { CookieManager.getInstance().getCookie(urlString) }.getOrNull()
            if (!cookie.isNullOrBlank() && headersMap.keys.none { it.equals("Cookie", ignoreCase = true) }) {
                reqBuilder.header("Cookie", cookie)
            }
        }

        val client = if (request.isForMainFrame && onMainFrameRedirect != null) {
            webViewHttpClient
        } else {
            subresourceHttpClient
        }

        return try {
            val response = client.newCall(reqBuilder.build()).execute()
            if (request.isForMainFrame && response.isRedirect && onMainFrameRedirect != null) {
                val location = response.header("Location")
                val resolvedTarget = location?.let { response.request.url.resolve(it)?.toString() }
                response.close()
                if (!resolvedTarget.isNullOrBlank() &&
                    !resolvedTarget.equals(urlString, ignoreCase = true) &&
                    (resolvedTarget.startsWith("http://", ignoreCase = true) ||
                        resolvedTarget.startsWith("https://", ignoreCase = true))
                ) {
                    onMainFrameRedirect(resolvedTarget)
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        ByteArrayInputStream(ByteArray(0))
                    )
                }
                return null
            }
            buildWebResourceResponse(urlString, method, response, acceptCookies && !isPrivateSession)
        } catch (blocked: DnsBlockedException) {
            if (request.isForMainFrame) {
                val html = buildBlockedPageHtml(blocked.hostname, _state.value.activeProviderLabel)
                WebResourceResponse(
                    "text/html",
                    "UTF-8",
                    403,
                    "Blocked by DNS",
                    mapOf("Content-Type" to "text/html; charset=utf-8"),
                    ByteArrayInputStream(html.toByteArray(Charsets.UTF_8))
                )
            } else {
                WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    ByteArrayInputStream(ByteArray(0))
                )
            }
        } catch (e: Exception) {
            Log.d(TAG, "WebView DNS intercept fallback for $urlString: ${e.message}")
            null
        }
    }

    private fun buildWebResourceResponse(
        urlString: String,
        method: String,
        response: Response,
        syncCookies: Boolean
    ): WebResourceResponse {
        if (syncCookies) {
            val setCookies = response.headers("Set-Cookie")
            if (setCookies.isNotEmpty()) {
                runCatching {
                    val cm = CookieManager.getInstance()
                    setCookies.forEach { cookie -> cm.setCookie(urlString, cookie) }
                }
            }
        }

        val statusCode = response.code.coerceIn(100, 599)
        val reasonPhrase = response.message.ifBlank { defaultHttpReason(statusCode) }

        val contentTypeHeader = response.header("Content-Type")
        var mimeType = contentTypeHeader?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() }
            ?: URLConnection.guessContentTypeFromName(urlString)
            ?: "application/octet-stream"
        val encoding = contentTypeHeader
            ?.split(';')
            ?.firstOrNull { it.trim().startsWith("charset=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim()
            ?.removeSurrounding("\"")
            ?.ifBlank { null }
            ?: "UTF-8"

        // Normalize MIME type if server returned a malformed token
        if (!mimeType.contains("/")) {
            mimeType = "text/plain"
        }

        val responseHeaders = linkedMapOf<String, String>()
        for (i in 0 until response.headers.size) {
            val name = response.headers.name(i)
            val value = response.headers.value(i)
            if (!name.equals("Content-Encoding", ignoreCase = true) &&
                !name.equals("Content-Length", ignoreCase = true) &&
                !name.equals("Transfer-Encoding", ignoreCase = true)
            ) {
                responseHeaders[name] = value
            }
        }

        if (method == "HEAD" || statusCode == 204 || statusCode == 304 || statusCode in 300..399) {
            response.close()
            return WebResourceResponse(
                mimeType,
                encoding,
                statusCode,
                reasonPhrase,
                responseHeaders,
                ByteArrayInputStream(ByteArray(0))
            )
        }

        val bodyStream = response.body?.byteStream()
        if (bodyStream == null) {
            response.close()
            return WebResourceResponse(
                mimeType,
                encoding,
                statusCode,
                reasonPhrase,
                responseHeaders,
                ByteArrayInputStream(ByteArray(0))
            )
        }

        val closingStream: InputStream = object : FilterInputStream(bodyStream) {
            override fun close() {
                try {
                    super.close()
                } finally {
                    response.close()
                }
            }
        }

        return WebResourceResponse(
            mimeType,
            encoding,
            statusCode,
            reasonPhrase,
            responseHeaders,
            closingStream
        )
    }

    private fun queryDohWithCache(cacheKey: String, dohUrl: String, hostname: String): List<InetAddress> {
        val result = queryDohWire(dohUrl, hostname, DnsWireCodec.TYPE_A).let { first ->
            if (!first.isBlockedSinkhole && first.addresses.isEmpty() && first.rcode == 0) {
                queryDohWire(dohUrl, hostname, DnsWireCodec.TYPE_AAAA)
            } else {
                first
            }
        }
        return cacheAndReturn(cacheKey, hostname, result)
    }

    private fun queryPlainWithCache(cacheKey: String, dnsIp: String, hostname: String): List<InetAddress> {
        val result = queryPlainWire(dnsIp, hostname, DnsWireCodec.TYPE_A).let { first ->
            if (!first.isBlockedSinkhole && first.addresses.isEmpty() && first.rcode == 0) {
                queryPlainWire(dnsIp, hostname, DnsWireCodec.TYPE_AAAA)
            } else {
                first
            }
        }
        return cacheAndReturn(cacheKey, hostname, result)
    }

    private fun cacheAndReturn(cacheKey: String, hostname: String, result: DnsWireResult): List<InetAddress> {
        val expiresAt = System.currentTimeMillis() + (result.minTtlSeconds * 1000L)
        if (result.isBlockedSinkhole) {
            dnsCache[cacheKey] = CachedDnsEntry(emptyList(), isBlocked = true, expiresAtMs = expiresAt)
            throw DnsBlockedException(hostname, "Domain blocked by DNS: $hostname")
        }
        if (result.addresses.isEmpty()) {
            throw UnknownHostException("No DNS records for $hostname (rcode=${result.rcode})")
        }
        dnsCache[cacheKey] = CachedDnsEntry(result.addresses, isBlocked = false, expiresAtMs = expiresAt)
        return result.addresses
    }

    fun queryDoh(dohUrl: String, hostname: String): List<InetAddress> {
        val first = queryDohWire(dohUrl, hostname, DnsWireCodec.TYPE_A)
        if (first.isBlockedSinkhole) {
            throw DnsBlockedException(hostname, "Domain blocked by DNS: $hostname")
        }
        if (first.addresses.isNotEmpty()) return first.addresses
        val second = queryDohWire(dohUrl, hostname, DnsWireCodec.TYPE_AAAA)
        if (second.isBlockedSinkhole) {
            throw DnsBlockedException(hostname, "Domain blocked by DNS: $hostname")
        }
        if (second.addresses.isEmpty()) {
            throw UnknownHostException("No DNS records for $hostname")
        }
        return second.addresses
    }

    fun queryPlainDnsServer(dnsIp: String, hostname: String): List<InetAddress> {
        val first = queryPlainWire(dnsIp, hostname, DnsWireCodec.TYPE_A)
        if (first.isBlockedSinkhole) {
            throw DnsBlockedException(hostname, "Domain blocked by DNS: $hostname")
        }
        if (first.addresses.isNotEmpty()) return first.addresses
        val second = queryPlainWire(dnsIp, hostname, DnsWireCodec.TYPE_AAAA)
        if (second.isBlockedSinkhole) {
            throw DnsBlockedException(hostname, "Domain blocked by DNS: $hostname")
        }
        if (second.addresses.isEmpty()) {
            throw UnknownHostException("No DNS records for $hostname")
        }
        return second.addresses
    }

    private fun queryDohWire(dohUrl: String, hostname: String, recordType: Int): DnsWireResult {
        val queryBytes = DnsWireCodec.buildQuery(
            hostname = hostname,
            recordType = recordType,
            queryId = queryIdSeq.getAndIncrement() and 0xFFFF
        )
        val request = Request.Builder()
            .url(dohUrl)
            .header("Accept", "application/dns-message")
            .post(queryBytes.toRequestBody(DNS_MESSAGE_MEDIA_TYPE))
            .build()

        dohHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("DoH HTTP ${response.code}")
            }
            val bytes = response.body?.bytes() ?: throw IOException("Empty DoH body")
            return DnsWireCodec.parseResponse(bytes)
        }
    }

    private fun queryPlainWire(dnsIp: String, hostname: String, recordType: Int): DnsWireResult {
        val queryBytes = DnsWireCodec.buildQuery(
            hostname = hostname,
            recordType = recordType,
            queryId = queryIdSeq.getAndIncrement() and 0xFFFF
        )
        val serverAddr = InetAddress.getByName(dnsIp)
        val udpResult = DatagramSocket().use { socket ->
            socket.soTimeout = 3500
            val outPacket = DatagramPacket(queryBytes, queryBytes.size, serverAddr, 53)
            socket.send(outPacket)
            val buf = ByteArray(1500)
            val inPacket = DatagramPacket(buf, buf.size)
            socket.receive(inPacket)
            DnsWireCodec.parseResponse(buf.copyOf(inPacket.length))
        }
        if (!udpResult.isTruncated) {
            return udpResult
        }

        // Fallback to TCP port 53 when UDP response is truncated
        Socket().use { tcpSocket ->
            tcpSocket.connect(InetSocketAddress(serverAddr, 53), 3500)
            tcpSocket.soTimeout = 3500
            val out = DataOutputStream(tcpSocket.getOutputStream())
            out.writeShort(queryBytes.size)
            out.write(queryBytes)
            out.flush()

            val inp = DataInputStream(tcpSocket.getInputStream())
            val len = inp.readUnsignedShort()
            val respBytes = ByteArray(len)
            inp.readFully(respBytes)
            return DnsWireCodec.parseResponse(respBytes)
        }
    }

    private fun buildBlockedPageHtml(host: String, providerLabel: String): String {
        val safeHost = host.replace("<", "&lt;").replace(">", "&gt;")
        val safeProvider = providerLabel.replace("<", "&lt;").replace(">", "&gt;")
        return """
            <!DOCTYPE html>
            <html>
            <head>
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>Blocked by Private DNS</title>
                <style>
                    body { font-family: sans-serif; padding: 32px 20px; background: #0f172a; color: #f8fafc; }
                    .card { max-width: 440px; margin: 40px auto; background: #1e293b; border-radius: 16px; padding: 24px; border: 1px solid #334155; }
                    h2 { margin-top: 0; color: #38bdf8; font-size: 20px; }
                    p { color: #cbd5e1; font-size: 14px; line-height: 1.5; }
                    code { background: #0f172a; padding: 3px 6px; border-radius: 6px; color: #f87171; }
                </style>
            </head>
            <body>
                <div class="card">
                    <h2>Blocked by Private DNS</h2>
                    <p><code>$safeHost</code> was blocked or could not be resolved by <strong>$safeProvider</strong>.</p>
                </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun defaultHttpReason(code: Int): String = when (code) {
        200 -> "OK"
        201 -> "Created"
        204 -> "No Content"
        206 -> "Partial Content"
        301 -> "Moved Permanently"
        302 -> "Found"
        304 -> "Not Modified"
        307 -> "Temporary Redirect"
        308 -> "Permanent Redirect"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        403 -> "Forbidden"
        404 -> "Not Found"
        429 -> "Too Many Requests"
        500 -> "Internal Server Error"
        502 -> "Bad Gateway"
        503 -> "Service Unavailable"
        else -> "OK"
    }

    private fun persistCustomServers(servers: List<CustomDnsServer>, activeId: String?) {
        val arr = JSONArray()
        servers.forEach { srv ->
            arr.put(
                JSONObject().apply {
                    put("id", srv.id)
                    put("name", srv.name)
                    put("endpoint", srv.endpoint)
                    put("protocol", srv.protocol.name)
                }
            )
        }
        prefs?.edit()
            ?.putString(KEY_CUSTOM_SERVERS, arr.toString())
            ?.putString(KEY_ACTIVE_CUSTOM_ID, activeId)
            ?.apply()
    }

    private fun deserializeCustomServers(rawJson: String?): List<CustomDnsServer> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val endpoint = obj.optString("endpoint").takeIf { it.isNotBlank() } ?: continue
                    val protocol = runCatching {
                        CustomDnsProtocol.valueOf(obj.optString("protocol"))
                    }.getOrDefault(CustomDnsProtocol.DOH)
                    add(CustomDnsServer(id = id, name = name, endpoint = endpoint, protocol = protocol))
                }
            }
        }.getOrDefault(emptyList())
    }
}
